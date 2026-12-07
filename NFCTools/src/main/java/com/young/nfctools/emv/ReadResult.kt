package com.young.nfctools.emv

import java.io.IOException

/** Transport abstraction so the EMV state machine is testable on the JVM. */
interface Transceiver {
    suspend fun transceive(command: ByteArray): ByteArray
}

/** The card left the field between two APDUs. */
class CardLostException(message: String, cause: Throwable? = null) : IOException(message, cause)

sealed interface ReadResult {
    data class Success(val card: CardInfo) : ReadResult
    data class Failure(val reason: ReadFailure) : ReadResult
}

enum class ReadFailure {
    CARD_LOST,
    NOT_SUPPORTED,
    NO_PAYMENT_APP,
    RESTRICTED,
    INVALID_CARD,
    READ_ERROR,
    TIMEOUT
}
