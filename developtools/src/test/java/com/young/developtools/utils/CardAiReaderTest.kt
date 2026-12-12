package com.young.developtools.utils

import android.graphics.Bitmap
import com.young.developtools.data.CardType
import com.young.ondeviceai.utils.OnDeviceAiReader
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * The card-specific wrapper stayed in :developtools after the engine moved to
 * :ondeviceai; these checks pin the prompt/label mapping and delegation so a
 * refactor cannot silently send the wrong prompt to the model.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CardAiReaderTest {

    private val bitmap = Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
    private val fake = FakeReader()
    private val wrapper = GemmaCardReader(fake)

    @Test
    fun `bank card reads use the bank prompt and label`() = runBlocking {
        fake.reply = "{\"card_number\": \"\"}"

        assertEquals(fake.reply, wrapper.read(bitmap, CardType.BANK_CARD))
        assertEquals(BANK_CARD_AI_PROMPT, fake.prompt)
        assertEquals("BANK_CARD", fake.label)
    }

    @Test
    fun `id card reads use the id prompt and label`() = runBlocking {
        wrapper.read(bitmap, CardType.ID_CARD)

        assertEquals(ID_CARD_AI_PROMPT, fake.prompt)
        assertEquals("ID_CARD", fake.label)
    }

    @Test
    fun `support, model discovery and close delegate to the engine`() {
        fake.supported = true
        fake.model = File("/models/gemma-4-E2B-it.litertlm")

        assertTrue(wrapper.isSupported)
        assertEquals(fake.model, wrapper.installedModel())

        wrapper.close()
        assertTrue(fake.closed)
    }

    @Test
    fun `an unsupported engine stays unavailable`() {
        fake.supported = false
        fake.model = null

        assertFalse(wrapper.isSupported)
        assertNull(wrapper.installedModel())
    }

    private class FakeReader : OnDeviceAiReader {
        var supported = true
        var model: File? = null
        var reply: String? = null
        var prompt: String? = null
        var label: String? = null
        var closed = false

        override val isSupported: Boolean get() = supported

        override fun installedModel(): File? = model

        override suspend fun read(bitmap: Bitmap, prompt: String, label: String): String? {
            this.prompt = prompt
            this.label = label
            return reply
        }

        override fun close() {
            closed = true
        }
    }
}

/**
 * The id-card vision prompt asks for one JSON line, so its reply gate is a
 * schema check rather than the card reader's checksum: the document side must
 * exist, the name must be a plain CJK string, and the number must be 18
 * characters that pass the same area-code validation as a scan.
 */
class IdCardReaderTest {
    @Test
    fun `prompt asks for one JSON line with name and document`() = runTest {
        val prompt = IdCardReader.buildPrompt()
        assertTrue(prompt.contains("\"name\""))
        assertTrue(prompt.contains("\"document\""))
        assertTrue(prompt.contains("front"))
        assertTrue(prompt.contains("back"))
        assertTrue(prompt.contains("18-character identity number"))
    }

    @Test
    fun `schema check accepts a well formed answer`() {
        val reply = """{"name":"林雨桐","document":"front 王小明 male 汉 110101199003074916"}"""
        assertEquals("林雨桐", IdCardReader.checkIdCardReply(reply)?.name)
        assertTrue(requireNotNull(IdCardReader.checkIdCardReply(reply)).document.contains("110101199003074916"))
    }

    @Test
    fun `schema check rejects an empty name`() {
        val reply = """{"name":"","document":"front 王小明 male"}"""
        assertNull(IdCardReader.checkIdCardReply(reply))
    }

    @Test
    fun `schema check rejects a number failing the area code`() {
        val reply = """{"name":"林雨桐","document":"front 999999199003074916"}"""
        assertNull(IdCardReader.checkIdCardReply(reply))
    }
}

/**
 * The driver's licence gate is a shape check on one JSON line: the side, a
 * 18-character number passing the same area-code validation as a scan, a
 * class letter and the two validity windows. Nothing here touches a Bitmap.
 */
class DriverLicenceReaderTest {
    private val valid = """{"side":"front","number":"110101199003074916","class":"C1","from":"2010-05-12","to":"2016-05-12"}"""

    @Test
    fun `schema check reads the licence fields`() {
        val reading = requireNotNull(DriverLicenceReader.checkDriverLicenceReply(valid))
        assertEquals("front", reading.side)
        assertEquals("110101199003074916", reading.number)
        assertEquals("C1", reading.classLetter)
        assertEquals("2010-05-12", reading.validFrom)
        assertEquals("2016-05-12", reading.validTo)
    }

    @Test
    fun `schema check rejects an unknown side`() {
        assertNull(DriverLicenceReader.checkDriverLicenceReply(valid.replace("front", "middle")))
    }

    @Test
    fun `schema check rejects a number failing the area code`() {
        assertNull(DriverLicenceReader.checkDriverLicenceReply(valid.replace("110101", "999999")))
    }

    @Test
    fun `schema check rejects a missing class`() {
        val reply = valid.replace(""class":"C1",", "")
        assertNull(DriverLicenceReader.checkDriverLicenceReply(reply))
    }

    @Test
    fun `schema check rejects a missing validity window`() {
        assertNull(DriverLicenceReader.checkDriverLicenceReply(valid.replace(""from":"2010-05-12",", "")))
    }

    @Test
    fun `schema check rejects prose around the line`() {
        assertNull(DriverLicenceReader.checkDriverLicenceReply("Here you are: " + valid))
    }
}
