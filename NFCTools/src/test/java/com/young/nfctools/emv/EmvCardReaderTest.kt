package com.young.nfctools.emv

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmvCardReaderTest {

    @Test
    fun readsPanAndExpiryAcrossRecords() = runTest {
        val transceiver = happyTransceiver()

        val result = EmvCardReader(transceiver, listOf(TerminalProfile.CN)).read()

        val card = (result as ReadResult.Success).card
        assertEquals("4111111111111111", card.pan)
        assertEquals("12/28", card.expiryMmYy)
        assertEquals(CardBrand.VISA, card.brand)
        assertEquals(CardSource.NFC, card.source)
        assertEquals("A0000000031010", card.aid)
    }

    @Test
    fun probesFallbackAidsWhenPpseFails() = runTest {
        val transceiver = happyTransceiver(ppseWorks = false)

        val result = EmvCardReader(transceiver, listOf(TerminalProfile.CN)).read()

        assertTrue(result is ReadResult.Success)
        // PPSE first, then the UnionPay fallback before the Visa AID that answers.
        assertEquals("00A404000E325041592E5359532E444446303100", transceiver.commands[0])
        assertEquals("00A4040008A00000033301010100", transceiver.commands[1])
    }

    @Test
    fun retriesGpoWithNextTerminalProfile() = runTest {
        val transceiver = ScriptedTransceiver { command ->
            when {
                command.startsWith("00A404000E") -> ok(PPSE)
                command == SELECT_VISA -> ok(FCI_VISA)
                command.startsWith("80A8") && command.contains("0156") -> "6A81"
                command.startsWith("80A8") -> ok(GPO)
                command == READ_SFI1 -> ok(RECORD_PAN)
                command == READ_SFI2 -> ok(RECORD_EXPIRY)
                else -> "6A82"
            }
        }

        val result = EmvCardReader(transceiver).read()

        assertTrue(result is ReadResult.Success)
        val gpos = transceiver.commands.filter { it.startsWith("80A8") }
        assertEquals(2, gpos.size)
        assertTrue(gpos[1].contains("0344"))
        assertEquals(2, transceiver.commands.count { it == SELECT_VISA })
    }

    @Test
    fun missingExpiryIsReportedAsRestricted() = runTest {
        val transceiver = ScriptedTransceiver { command ->
            when {
                command.startsWith("00A404000E") -> ok(PPSE)
                command == SELECT_VISA -> ok(FCI_VISA)
                command.startsWith("80A8") -> ok(GPO_WITHOUT_EXPIRY)
                command == READ_SFI1 -> ok(RECORD_PAN)
                else -> "6A82"
            }
        }

        val result = EmvCardReader(transceiver, listOf(TerminalProfile.CN)).read()

        assertEquals(ReadFailure.RESTRICTED, (result as ReadResult.Failure).reason)
    }

    @Test
    fun failedLuhnIsReportedAsInvalid() = runTest {
        val transceiver = ScriptedTransceiver { command ->
            when {
                command.startsWith("00A404000E") -> ok(PPSE)
                command == SELECT_VISA -> ok(FCI_VISA)
                command.startsWith("80A8") -> ok(GPO)
                command == READ_SFI1 -> ok(RECORD_BAD_LUHN)
                command == READ_SFI2 -> ok(RECORD_EXPIRY)
                else -> "6A82"
            }
        }

        val result = EmvCardReader(transceiver, listOf(TerminalProfile.CN)).read()

        assertEquals(ReadFailure.INVALID_CARD, (result as ReadResult.Failure).reason)
    }

    @Test
    fun tagLostDuringSelectIsReported() = runTest {
        val transceiver = happyTransceiver().apply { failWhen = "00A4040007" }

        val result = EmvCardReader(transceiver, listOf(TerminalProfile.CN)).read()

        assertEquals(ReadFailure.CARD_LOST, (result as ReadResult.Failure).reason)
    }

    @Test
    fun noSelectableApplicationIsReported() = runTest {
        val transceiver = ScriptedTransceiver { "6A82" }

        val result = EmvCardReader(transceiver, listOf(TerminalProfile.CN)).read()

        assertEquals(ReadFailure.NO_PAYMENT_APP, (result as ReadResult.Failure).reason)
    }

    private fun happyTransceiver(ppseWorks: Boolean = true) = ScriptedTransceiver { command ->
        when {
            command.startsWith("00A404000E") -> if (ppseWorks) ok(PPSE) else "6A82"
            command == SELECT_VISA -> ok(FCI_VISA)
            command.startsWith("80A8") -> ok(GPO)
            command == READ_SFI1 -> ok(RECORD_PAN)
            command == READ_SFI2 -> ok(RECORD_EXPIRY)
            else -> "6A82"
        }
    }

    private class ScriptedTransceiver(private val responder: (String) -> String) : Transceiver {
        val commands = mutableListOf<String>()
        var failWhen: String? = null

        override suspend fun transceive(command: ByteArray): ByteArray {
            val hex = command.toHex()
            commands += hex
            failWhen?.let { prefix ->
                if (hex.startsWith(prefix)) throw CardLostException("Card left the field")
            }
            return responder(hex).hexToBytes()
        }
    }

    private companion object {
        const val SELECT_VISA = "00A4040007A000000003101000"
        const val READ_SFI1 = "00B2010C00"
        const val READ_SFI2 = "00B2011400"

        const val PPSE =
            "6F23840E325041592E5359532E4444463031A511BF0C0E610C4F07A0000000031010870101"
        const val FCI_VISA =
            "6F1E8407A0000000031010A513500B56495341204352454449549F38039F1A02"
        const val GPO = "770E8202198094080801010010010101"
        const val GPO_WITHOUT_EXPIRY = "770A82021980940408010100"
        const val RECORD_PAN = "700A5A084111111111111111"
        const val RECORD_BAD_LUHN = "700A5A084111111111111112"
        const val RECORD_EXPIRY = "70065F2403281231"

        fun ok(hex: String): String = hex + "9000"
    }
}
