package com.young.ondeviceai.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CardAiModelCatalogTest {

    /** Read from the module directory, so a typo in the shipped file fails here. */
    private val shipped = File("src/main/assets/modelconfig.json").readText()

    private fun shippedCatalog() = CardAiModelCatalog.parse(shipped)

    @Test
    fun `the shipped config lists the card models in recommendation order`() {
        val catalog = shippedCatalog()

        assertEquals(
            listOf(
                "gemma-4-E4B-it.litertlm",
                "gemma-4-E2B-it.litertlm",
                "LFM3-VL-2B_int4.litertlm",
                "MiniCPM-V-4-int8.litertlm",
                "Qwen3.5-2B-VL_int8.litertlm",
                "gemma-4-12B-it.litertlm",
            ),
            catalog.fileNames,
        )
        assertEquals(
            "https://hf-mirror.com/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
            catalog.models.first().downloadUrl,
        )
        assertEquals(3_486_040_064, catalog.models.first().sizeBytes)
        assertEquals(CardAiModelNote.E4B, catalog.models.first().note)
        assertEquals(CardAiModelNote.MINICPM_V4, catalog.source("MiniCPM-V-4-int8.litertlm")?.note)
        assertEquals(CardAiModelNote.QWEN35_VL, catalog.source("Qwen3.5-2B-VL_int8.litertlm")?.note)
        assertEquals(CardAiModelNote.GEMMA4_12B, catalog.models.last().note)
        assertEquals(6_883_278_368L, catalog.models.last().sizeBytes)
        assertTrue(catalog.models.all { it.sizeBytes > 0 && isModelFileName(it.fileName) })
    }

    @Test
    fun `the shipped config pins a SHA-256 for every model`() {
        val catalog = shippedCatalog()

        assertTrue(catalog.models.all { it.sha256?.length == 64 })
        assertEquals(
            "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
            catalog.source("gemma-4-E2B-it.litertlm")?.sha256,
        )
    }

    @Test
    fun `a malformed hash drops the check instead of the model`() {
        val catalog = CardAiModelCatalog.parse(
            """{"models":[
                 {"fileName":"a.litertlm","repo":"org/name","sizeBytes":1,"sha256":"NOT-HEX"},
                 {"fileName":"b.litertlm","repo":"org/name","sizeBytes":1},
                 {"fileName":"c.litertlm","repo":"org/name","sizeBytes":1,"sha256":"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"}
               ]}"""
        )

        assertEquals(listOf("a.litertlm", "b.litertlm", "c.litertlm"), catalog.fileNames)
        assertNull(catalog.models[0].sha256)
        assertNull(catalog.models[1].sha256)
        assertEquals("a".repeat(64), catalog.models[2].sha256)
    }

    @Test
    fun `the packaged asset holds the same config`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertEquals(shippedCatalog(), CardAiModelCatalog.load(context))
    }

    @Test
    fun `entries missing a file name, repo or size are skipped`() {
        val catalog = CardAiModelCatalog.parse(
            """
            {"models":[
              {"fileName":"ok.litertlm","repo":"org/name","sizeBytes":10},
              {"fileName":"no-repo.litertlm","sizeBytes":10},
              {"repo":"org/name","sizeBytes":10},
              {"fileName":"zero.litertlm","repo":"org/name","sizeBytes":0},
              {"fileName":"deep/repo.litertlm","repo":"a/b/c","sizeBytes":10},
              {"fileName":"../escape.litertlm","repo":"org/name","sizeBytes":10}
            ]}
            """.trimIndent()
        )

        assertEquals(listOf("ok.litertlm"), catalog.fileNames)
        assertEquals(CardAiModelNote.OTHER, catalog.models.single().note)
    }

    @Test
    fun `a repeated file name keeps the first entry`() {
        val catalog = CardAiModelCatalog.parse(
            """{"models":[
                 {"fileName":"a.litertlm","repo":"org/one","sizeBytes":1},
                 {"fileName":"a.litertlm","repo":"org/two","sizeBytes":2}
               ]}"""
        )

        assertEquals(listOf("org/one"), catalog.models.map { it.repoId })
    }

    @Test
    fun `a broken or empty config leaves no models instead of crashing`() {
        assertTrue(CardAiModelCatalog.parse("{not json").models.isEmpty())
        assertTrue(CardAiModelCatalog.parse("{}").models.isEmpty())
        assertEquals(0, CardAiModelCatalog(emptyList()).rank("a.litertlm"))
    }

    @Test
    fun `note keys map to their translations and unknown keys fall back to other`() {
        assertEquals(CardAiModelNote.E4B, CardAiModelNote.fromKey("e4b"))
        assertEquals(CardAiModelNote.MINICPM_V4, CardAiModelNote.fromKey("minicpm-v4"))
        assertEquals(CardAiModelNote.QWEN35_VL, CardAiModelNote.fromKey("qwen3.5-vl"))
        assertEquals(CardAiModelNote.GEMMA4_12B, CardAiModelNote.fromKey("gemma4-12b"))
        assertEquals(CardAiModelNote.OTHER, CardAiModelNote.fromKey("unknown"))
        assertEquals(CardAiModelNote.OTHER, CardAiModelNote.fromKey(null))
    }
}
