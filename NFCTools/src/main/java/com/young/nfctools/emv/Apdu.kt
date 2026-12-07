package com.young.nfctools.emv

/** APDU commands used by the read-only contactless flow. */
object Apdu {

    private val SELECT_PPSE = "00A404000E325041592E5359532E444446303100".hexToBytes()

    fun selectPpse(): ByteArray = SELECT_PPSE.copyOf()

    fun selectAid(aid: ByteArray): ByteArray =
        byteArrayOf(0x00, 0xA4.toByte(), 0x04, 0x00, aid.size.toByte()) +
            aid +
            byteArrayOf(0x00)

    /** GPO with the PDOL data already serialized (83 template). */
    fun getProcessingOptions(pdolData: ByteArray): ByteArray {
        val data = byteArrayOf(0x83.toByte(), pdolData.size.toByte()) + pdolData
        return byteArrayOf(0x80.toByte(), 0xA8.toByte(), 0x00, 0x00, data.size.toByte()) +
            data +
            byteArrayOf(0x00)
    }

    fun readRecord(record: Int, sfi: Int): ByteArray =
        byteArrayOf(0x00, 0xB2.toByte(), record.toByte(), ((sfi shl 3) or 0x04).toByte(), 0x00)

    fun getResponse(length: Int): ByteArray =
        byteArrayOf(0x00, 0xC0.toByte(), 0x00, 0x00, length.toByte())
}
