package com.young.ondeviceai.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Official mirror of the Hugging Face model hub, reachable from mainland networks. */
internal const val HF_MIRROR_BASE_URL = "https://hf-mirror.com"

/**
 * A `.litertlm` build published under the hub's `litert-community` org. The
 * catalog is ordered by recommendation: the two Gemma 4 vision builds the card
 * prompts were tuned for come first, then LFM3-VL as a smaller alternative.
 */
internal data class CardAiModelSource(
    val fileName: String,
    val repoId: String,
    /** Download size as published by the repo listing; 0 when unknown. */
    val sizeBytes: Long,
) {
    /**
     * The `resolve` path serves the file itself; the `blob` page linked in a
     * browser is HTML and would only produce an unreadable model.
     */
    val downloadUrl: String get() = "$HF_MIRROR_BASE_URL/$repoId/resolve/main/$fileName"
}

/**
 * Copies a model file from [url] into [target], reporting bytes written and the
 * expected total (-1 when unknown). An existing [target] is resumed with a
 * ranged request, and the bytes already there are kept when the transfer fails,
 * so a retry does not start over.
 */
fun interface ModelDownloader {
    suspend fun download(url: String, target: File, onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit)
}

/**
 * [ModelDownloader] over HTTPS. The hub answers with a redirect to its CDN,
 * which OkHttp follows, and it sends a `Content-Length` that OkHttp enforces,
 * so a connection dropped mid-transfer fails the call instead of leaving a
 * truncated model behind.
 *
 * The transfer runs through OkHttp's callback API so cancelling the caller's
 * coroutine can cancel the call: a blocking read is not interrupted by its
 * thread, and only closing the call's socket stops it promptly. A kept file is
 * resumed with `Range`; a server that ignores the header (200) restarts it,
 * and one that rejects the offset (416, the file changed upstream) is asked
 * again from zero.
 */
class HttpModelDownloader(
    private val client: OkHttpClient = SHARED_CLIENT,
) : ModelDownloader {

    override suspend fun download(
        url: String,
        target: File,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        withContext(Dispatchers.IO) {
            val kept = if (target.isFile) target.length() else 0L
            if (kept > 0) {
                try {
                    stream(url, target, kept, onProgress)
                    return@withContext
                } catch (_: RangeNotSatisfiable) {
                    target.delete()
                }
            }
            stream(url, target, 0L, onProgress)
        }
    }

    private suspend fun stream(
        url: String,
        target: File,
        offset: Long,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit,
    ) = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(
            Request.Builder()
                .url(url)
                .apply { if (offset > 0) header("Range", "bytes=$offset-") }
                .build(),
        )
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(
            object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) continuation.resumeWith(Result.failure(e))
                }

                override fun onResponse(call: Call, response: Response) {
                    val failure = try {
                        response.use { write(it, target, offset, onProgress) }
                        null
                    } catch (error: Exception) {
                        error
                    }
                    if (!continuation.isActive) return
                    if (failure == null) {
                        continuation.resumeWith(Result.success(Unit))
                    } else {
                        continuation.resumeWith(Result.failure(failure))
                    }
                }
            },
        )
    }

    private fun write(
        response: Response,
        target: File,
        offset: Long,
        onProgress: (copiedBytes: Long, totalBytes: Long) -> Unit,
    ) {
        if (offset > 0 && response.code == HTTP_RANGE_NOT_SATISFIABLE) throw RangeNotSatisfiable()
        if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
        // 200 after a ranged request: the server ignored it and sent the whole
        // file, so the kept bytes are replaced rather than appended.
        val resuming = offset > 0 && response.code == HTTP_PARTIAL_CONTENT
        val bodyLength = response.body.contentLength()
        val total = when {
            !resuming -> bodyLength
            bodyLength >= 0 -> offset + bodyLength
            else -> -1L
        }
        var copied = if (resuming) offset else 0L
        onProgress(copied, total)
        response.body.byteStream().use { input ->
            FileOutputStream(target, resuming).use { output ->
                val buffer = ByteArray(BUFFER_BYTES)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    copied += read
                    onProgress(copied, total)
                }
            }
        }
    }

    /** The server has nothing at the kept offset: the file changed upstream. */
    private class RangeNotSatisfiable : IOException("HTTP $HTTP_RANGE_NOT_SATISFIABLE")

    private companion object {
        const val BUFFER_BYTES = 1 shl 20
        const val HTTP_PARTIAL_CONTENT = 206
        const val HTTP_RANGE_NOT_SATISFIABLE = 416

        /**
         * One client for the process: [OnDeviceAiModelStore] is built per screen,
         * and OkHttp expects its connection pool to be shared, not copied.
         */
        val SHARED_CLIENT: OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
