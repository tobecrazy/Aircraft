package com.young.developtools.data

import java.io.File
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class BenchStoreTest {

    private lateinit var root: File
    private lateinit var store: BenchStore

    @Before
    fun setUp() {
        root = Files.createTempDirectory("bench").toFile()
        store = BenchStore(root)
        store.ensureSkeleton()
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun `truth file reads numbers and the no-card marker`() {
        store.truthFile.appendText("a.jpg\t6228123412341234\nb.jpg\t-\nc.jpg\tnot-a-number\n")
        val truth = store.readTruth()
        assertEquals("6228123412341234", truth["a.jpg"])
        assertTrue(truth.containsKey("b.jpg"))
        assertNull(truth["b.jpg"])
        assertFalse(truth.containsKey("c.jpg"))
    }

    @Test
    fun `images lists supported files only and sorts them`() {
        File(store.imagesDir, "b.png").writeText("x")
        File(store.imagesDir, "a.jpg").writeText("x")
        File(store.imagesDir, "notes.txt").writeText("x")
        assertEquals(listOf("a.jpg", "b.png"), store.images().map { it.name })
    }

    @Test
    fun `report carries verdicts but never the card number`() {
        val number = "6228123412341234"
        val outcomes = listOf(
            BenchOutcome("a.jpg", number, number, 12, 3_000),
            BenchOutcome("b.jpg", number, null, 8, 2_000, "detection"),
        )
        store.writeReport(ScanMetrics.summarize(outcomes), outcomes)
        val report = store.reportFile.readText()
        assertTrue(report.contains("correct=1"))
        assertTrue(report.contains("stage:detection=1"))
        assertTrue(report.contains("a.jpg\tCORRECT"))
        assertFalse(report.contains(number))
    }

    @Test
    fun `purge removes only files older than the retention window`() {
        val old = File(store.imagesDir, "old.jpg").apply { writeText("x") }
        val fresh = File(store.imagesDir, "fresh.jpg").apply { writeText("x") }
        val now = System.currentTimeMillis()
        old.setLastModified(now - BenchStore.MAX_AGE_MS - 60_000)

        assertEquals(1, store.purge(now))
        assertFalse(old.exists())
        assertTrue(fresh.exists())
    }

    @Test
    fun `deleteAll removes the bench folder`() {
        File(store.imagesDir, "a.jpg").writeText("x")
        store.deleteAll()
        assertFalse(root.exists())
    }
}
