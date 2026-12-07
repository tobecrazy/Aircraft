package com.young.nfctools.emv

import java.io.IOException

/**
 * Read-only EMV contactless state machine:
 *
 * SELECT PPSE -> pick an ADF (by priority) -> SELECT AID -> GPO -> READ RECORD.
 *
 * PAN and expiry are collected from 5A, 57 / 9F6B and 5F24 in the GPO response
 * and in every AFL record. A read only succeeds when both are present and the
 * PAN passes Luhn; otherwise the issuer is assumed to have restricted access.
 */
class EmvCardReader(
    private val transceiver: Transceiver,
    private val profiles: List<TerminalProfile> = TerminalProfile.DEFAULT_PROFILES
) {

    suspend fun read(): ReadResult {
        val ppse = try {
            transceive(Apdu.selectPpse())
        } catch (lost: CardLostException) {
            return ReadResult.Failure(ReadFailure.CARD_LOST)
        } catch (error: IOException) {
            return ReadResult.Failure(ReadFailure.READ_ERROR)
        }

        val listed = if (ppse.isSuccess) parseAids(ppse.data) else emptyList()
        val candidates = if (listed.isNotEmpty()) listed else FALLBACK_AIDS

        val reads = mutableListOf<CardData>()
        var selectedAny = false
        try {
            for (aid in candidates) {
                val outcome = readApplication(aid)
                selectedAny = selectedAny || outcome.selected
                reads += outcome.data
                if (outcome.data.pan != null && outcome.data.expiry != null) break
            }
        } catch (lost: CardLostException) {
            return ReadResult.Failure(ReadFailure.CARD_LOST)
        } catch (error: IOException) {
            return ReadResult.Failure(ReadFailure.READ_ERROR)
        }

        val complete = reads.firstOrNull {
            it.pan != null && it.expiry != null && Luhn.isValid(requireNotNull(it.pan))
        }
        if (complete != null) {
            val pan = requireNotNull(complete.pan)
            return ReadResult.Success(
                CardInfo(
                    pan = pan,
                    expiry = complete.expiry,
                    brand = CardBrand.fromAid(complete.aidHex) ?: CardBrand.fromPan(pan),
                    aid = complete.aidHex,
                    source = CardSource.NFC
                )
            )
        }

        val withPan = reads.firstOrNull { it.pan != null }
        val reason = when {
            withPan == null -> if (selectedAny) ReadFailure.RESTRICTED else ReadFailure.NO_PAYMENT_APP
            withPan.expiry == null -> ReadFailure.RESTRICTED
            !Luhn.isValid(requireNotNull(withPan.pan)) -> ReadFailure.INVALID_CARD
            else -> ReadFailure.RESTRICTED
        }
        return ReadResult.Failure(reason)
    }

    private suspend fun readApplication(aid: ByteArray): ApplicationRead {
        val data = CardData(aid.toHex())
        val select = transceive(Apdu.selectAid(aid))
        if (!select.isSuccess) return ApplicationRead(data, selected = false)

        val fci = TlvParser.parseOrEmpty(select.data)
        val pdol = TlvParser.findFirst(fci, TAG_PDOL)

        for ((index, profile) in profiles.withIndex()) {
            // A rejected GPO can leave the application unusable; select it again
            // before retrying with the next country/currency profile.
            if (index > 0 && !transceive(Apdu.selectAid(aid)).isSuccess) break

            val pdolData = pdol?.let {
                runCatching { PdolBuilder.build(it, profile) }.getOrNull()
            } ?: ByteArray(0)
            val gpo = transceive(Apdu.getProcessingOptions(pdolData))
            if (!gpo.isSuccess) continue

            val response = TlvParser.parseOrEmpty(gpo.data)
            harvest(response, data)
            extractAfl(response)?.let { readAfl(it, data) }
            // The GPO was accepted, so another country/currency profile would
            // return the same records. Only a rejected GPO is worth retrying.
            break
        }
        return ApplicationRead(data, selected = true)
    }

    private suspend fun readAfl(afl: ByteArray, data: CardData) {
        var index = 0
        while (index + 4 <= afl.size) {
            val sfi = (afl[index].toInt() and 0xF8) ushr 3
            val first = afl[index + 1].toInt() and 0xFF
            val last = afl[index + 2].toInt() and 0xFF
            index += 4
            if (sfi == 0 || first == 0 || last < first) continue
            for (record in first..last) {
                val response = transceive(Apdu.readRecord(record, sfi))
                if (!response.isSuccess) continue
                harvest(TlvParser.parseOrEmpty(response.data), data)
                if (data.pan != null && data.expiry != null) return
            }
        }
    }

    private fun harvest(tlvs: List<Tlv>, data: CardData) {
        if (data.pan == null) {
            TlvParser.findFirst(tlvs, TAG_PAN)?.let { data.pan = decodeBcdDigits(it, 19) }
        }
        if (data.expiry == null) {
            TlvParser.findFirst(tlvs, TAG_EXPIRY)?.let { data.expiry = decodeExpiry(it) }
        }
        if (data.pan == null || data.expiry == null) {
            val track2 = TlvParser.findFirst(tlvs, TAG_TRACK2)
                ?: TlvParser.findFirst(tlvs, TAG_TRACK2_MASTERCARD)
            track2?.let { value ->
                Track2Parser.parse(value)?.let { parsed ->
                    if (data.pan == null) data.pan = parsed.pan
                    if (data.expiry == null) data.expiry = parsed.expiry
                }
            }
        }
    }

    /** ADF names (4F) paired with their 87 priority, lowest priority value first. */
    private fun parseAids(data: ByteArray): List<ByteArray> {
        val entries = mutableListOf<Pair<ByteArray, Int>>()
        TlvParser.walk(TlvParser.parseOrEmpty(data)) { tlv ->
            if (tlv.tag != TAG_APP_TEMPLATE) return@walk
            val children = TlvParser.parseOrEmpty(tlv.value)
            val aid = children.firstOrNull { it.tag == TAG_AID }?.value ?: return@walk
            val priority = children.firstOrNull { it.tag == TAG_PRIORITY }
                ?.value?.firstOrNull()?.toInt()?.and(0xFF) ?: 0xFF
            entries += aid to priority
        }
        return entries.sortedBy { it.second }.map { it.first }
    }

    private fun extractAfl(tlvs: List<Tlv>): ByteArray? {
        TlvParser.findFirst(tlvs, TAG_AFL)?.let { return it }
        // Format 1 GPO: 80 = AIP (2 bytes) followed by the AFL.
        val format1 = TlvParser.findFirst(tlvs, TAG_FORMAT1_GP0_RESPONSE) ?: return null
        return if (format1.size > 2) format1.copyOfRange(2, format1.size) else null
    }

    private fun decodeBcdDigits(value: ByteArray, maxLength: Int): String? {
        val digits = StringBuilder()
        outer@ for (byte in value) {
            for (nibble in intArrayOf((byte.toInt() ushr 4) and 0x0F, byte.toInt() and 0x0F)) {
                when {
                    nibble <= 9 -> digits.append('0' + nibble)
                    nibble == 0x0D || nibble == 0x0F -> break@outer
                    else -> break@outer
                }
            }
        }
        return digits.toString().takeIf { it.length in 12..maxLength }
    }

    private fun decodeExpiry(value: ByteArray): Expiry? {
        if (value.size < 3) return null
        val digits = StringBuilder()
        for (byte in value.copyOfRange(0, 3)) {
            val high = (byte.toInt() ushr 4) and 0x0F
            val low = byte.toInt() and 0x0F
            if (high > 9 || low > 9) return null
            digits.append('0' + high).append('0' + low)
        }
        val month = digits.substring(2, 4).toIntOrNull() ?: return null
        val year = digits.substring(0, 2).toIntOrNull() ?: return null
        if (month !in 1..12) return null
        return Expiry(month = month, year = 2000 + year)
    }

    /** Sends one command and resolves 61xx / 6Cxx status words. */
    private suspend fun transceive(command: ByteArray): ApduResponse {
        var current = command
        var response = parseResponse(transceiver.transceive(current))
        repeat(MAX_SW_FOLLOW_UPS) {
            when {
                response.sw1 == 0x61 -> {
                    response = parseResponse(transceiver.transceive(Apdu.getResponse(response.sw2)))
                }
                response.sw1 == 0x6C -> {
                    current = current.copyOf().also { it[it.lastIndex] = response.sw2.toByte() }
                    response = parseResponse(transceiver.transceive(current))
                }
                else -> return response
            }
        }
        return response
    }

    private fun parseResponse(raw: ByteArray): ApduResponse {
        if (raw.size < 2) throw IOException("Response APDU is shorter than its status word")
        return ApduResponse.parse(raw)
    }

    private data class CardData(val aidHex: String) {
        var pan: String? = null
        var expiry: Expiry? = null
    }

    private data class ApplicationRead(val data: CardData, val selected: Boolean)

    private companion object {
        const val TAG_PAN = 0x5A
        const val TAG_TRACK2 = 0x57
        const val TAG_TRACK2_MASTERCARD = 0x9F6B
        const val TAG_EXPIRY = 0x5F24
        const val TAG_PDOL = 0x9F38
        const val TAG_AFL = 0x94
        const val TAG_FORMAT1_GP0_RESPONSE = 0x80
        const val TAG_APP_TEMPLATE = 0x61
        const val TAG_AID = 0x4F
        const val TAG_PRIORITY = 0x87
        const val MAX_SW_FOLLOW_UPS = 3

        /** Probed only when SELECT PPSE fails; first match wins. */
        val FALLBACK_AIDS = listOf(
            "A000000333010101",
            "A000000333010102",
            "A000000333010103",
            "A0000000031010",
            "A0000000041010",
            "A0000000651010",
            "A00000002501",
            "A0000001523010"
        ).map(String::hexToBytes)
    }
}
