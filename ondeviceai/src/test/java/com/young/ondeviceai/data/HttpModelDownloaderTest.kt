package com.young.ondeviceai.data

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException
import java.net.InetSocketAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Exercises the real HTTP path against a local server: what hf-mirror does
 * (a redirect is covered by OkHttp itself), a non-success response, a body
 * shorter than its declared length, and coroutine cancellation.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HttpModelDownloaderTest {

    private lateinit var server: HttpServer
    private lateinit var executor: ExecutorService
    private lateinit var target: File

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        executor = Executors.newCachedThreadPool()
        server.executor = executor
        target = File.createTempFile("model", ".litertlm").apply { delete() }
    }

    @After
    fun tearDown() {
        server.stop(0)
        executor.shutdownNow()
        target.delete()
    }

    @Test
    fun `writes the body and reports the bytes and the total`() = runBlocking {
        val body = ByteArray(64 * 1024) { (it % 251).toByte() }
        val url = serve { exchange ->
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.write(body)
        }
        val progress = mutableListOf<Pair<Long, Long>>()

        HttpModelDownloader().download(url, target) { copied, total -> progress += copied to total }

        assertArrayEquals(body, target.readBytes())
        assertEquals(body.size.toLong() to body.size.toLong(), progress.last())
    }

    @Test
    fun `a kept file is resumed with a Range request`() = runBlocking {
        val body = ByteArray(4_096) { (it % 251).toByte() }
        target.writeBytes(body.copyOfRange(0, 1_000))
        val ranges = mutableListOf<String?>()
        val url = serve { exchange ->
            ranges += exchange.requestHeaders["Range"]?.firstOrNull()
            exchange.responseHeaders.add("Content-Range", "bytes 1000-4095/4096")
            exchange.sendResponseHeaders(206, 3_096)
            exchange.responseBody.write(body, 1_000, 3_096)
        }
        val progress = mutableListOf<Pair<Long, Long>>()

        HttpModelDownloader().download(url, target) { copied, total -> progress += copied to total }

        assertEquals(listOf("bytes=1000-"), ranges)
        assertArrayEquals(body, target.readBytes())
        assertEquals(1_000L to 4_096L, progress.first())
        assertEquals(4_096L to 4_096L, progress.last())
    }

    @Test
    fun `a server that ignores Range replaces the kept bytes`() = runBlocking {
        val body = ByteArray(2_048) { 7 }
        target.writeBytes(ByteArray(1_000) { 1 })
        val url = serve { exchange ->
            exchange.sendResponseHeaders(200, body.size.toLong())
            exchange.responseBody.write(body)
        }
        val progress = mutableListOf<Pair<Long, Long>>()

        HttpModelDownloader().download(url, target) { copied, total -> progress += copied to total }

        assertArrayEquals(body, target.readBytes())
        assertEquals(0L to body.size.toLong(), progress.first())
    }

    @Test
    fun `a refused offset restarts the file from zero`() = runBlocking {
        val body = ByteArray(512) { 9 }
        target.writeBytes(ByteArray(4_096) { 1 })
        val ranges = mutableListOf<String?>()
        val url = serve { exchange ->
            val range = exchange.requestHeaders["Range"]?.firstOrNull()
            ranges += range
            if (range != null) {
                exchange.sendResponseHeaders(416, -1)
            } else {
                exchange.sendResponseHeaders(200, body.size.toLong())
                exchange.responseBody.write(body)
            }
        }

        HttpModelDownloader().download(url, target) { _, _ -> }

        assertEquals(listOf("bytes=4096-", null), ranges)
        assertArrayEquals(body, target.readBytes())
    }

    @Test
    fun `a non-success response throws and creates no file`() = runBlocking {
        val url = serve { exchange -> exchange.sendResponseHeaders(404, -1) }

        val error = runCatching { HttpModelDownloader().download(url, target) { _, _ -> } }.exceptionOrNull()

        assertTrue(error is IOException)
        assertFalse(target.exists())
    }

    @Test
    fun `a body shorter than its declared length fails instead of ending as a file`() = runBlocking {
        val url = serve { exchange ->
            exchange.sendResponseHeaders(200, 1_000)
            exchange.responseBody.write(ByteArray(100))
            exchange.responseBody.flush()
        }

        val error = runCatching { HttpModelDownloader().download(url, target) { _, _ -> } }.exceptionOrNull()

        assertTrue(error is IOException)
        assertTrue(target.length() < 1_000)
    }

    @Test
    fun `cancelling the caller stops a running download`() = runBlocking {
        val streaming = CompletableDeferred<Unit>()
        val url = serve { exchange ->
            exchange.sendResponseHeaders(200, 8L shl 20)
            exchange.responseBody.write(ByteArray(4 * 1024))
            exchange.responseBody.flush()
            streaming.complete(Unit)
            // Keep the response open: only cancel() can end this download.
            try {
                Thread.sleep(30_000)
            } catch (_: InterruptedException) {
                // Teardown interrupts the handler.
            }
        }
        val job = launch(Dispatchers.IO) { HttpModelDownloader().download(url, target) { _, _ -> } }

        withTimeout(5_000) { streaming.await() }
        job.cancel()
        // A blocked read ignores coroutine cancellation; the call must be closed instead.
        withTimeout(5_000) { job.join() }

        assertTrue(job.isCancelled)
    }

    /** Starts [server] and returns the model URL; the exchange is closed when the handler returns. */
    private fun serve(handler: (HttpExchange) -> Unit): String {
        server.createContext("/model.litertlm") { exchange -> exchange.use(handler) }
        server.start()
        return "http://127.0.0.1:${server.address.port}/model.litertlm"
    }
}
