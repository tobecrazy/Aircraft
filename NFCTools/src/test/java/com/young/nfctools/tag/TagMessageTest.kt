package com.young.nfctools.tag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TagMessageTest {

    @Test
    fun linkAndTextBecomeTwoRecords() {
        val message = TagMessage.build(TagDraft(uri = "https://example.com/p/1", text = "hello"))

        assertEquals(2, message.records.size)
        assertEquals("U", String(message.records[0].type))
        assertEquals("T", String(message.records[1].type))
    }

    @Test
    fun textOnlyDraftBuildsOneRecord() {
        val message = TagMessage.build(TagDraft(text = "hello"))

        assertEquals(1, message.records.size)
    }

    @Test
    fun sizePreviewSkipsDraftsThatCannotBeWritten() {
        assertEquals(0, TagMessage.sizeOf(TagDraft()))
        assertEquals(0, TagMessage.sizeOf(TagDraft(uri = "javascript:alert(1)")))
    }

    @Test
    fun sizePreviewGrowsWithTheText() {
        val short = TagMessage.sizeOf(TagDraft(text = "a"))
        val long = TagMessage.sizeOf(TagDraft(text = "a".repeat(50)))

        assertTrue(long > short)
        assertTrue(short > 0)
    }

    @Test
    fun onlyAbsoluteHttpLinksAreWritable() {
        assertTrue(TagMessage.isValidUri("https://example.com/p/1"))
        assertTrue(TagMessage.isValidUri("http://example.com"))
        assertFalse(TagMessage.isValidUri("javascript:alert(1)"))
        assertFalse(TagMessage.isValidUri("example.com/p/1"))
        assertFalse(TagMessage.isValidUri("file:///sdcard/x"))
        assertFalse(TagMessage.isValidUri("https://"))
    }

    @Test
    fun languageIsRestrictedToTheOfferedCodes() {
        assertEquals("zh-CN", TagMessage.normalizeLanguage("ZH-CN"))
        assertEquals("zh-HK", TagMessage.normalizeLanguage(" zh-HK "))
        assertEquals("en", TagMessage.normalizeLanguage(""))
        assertEquals("en", TagMessage.normalizeLanguage("中文"))
        assertEquals("en", TagMessage.normalizeLanguage("fr"))
    }
}
