package com.young.nfctools.emv

import java.time.YearMonth
import java.util.Locale

enum class CardSource { NFC, OCR }

/** Printed expiry; the card stays valid through the end of this month. */
data class Expiry(val month: Int, val year: Int) {
    val mmYy: String
        get() = String.format(Locale.ROOT, "%02d/%02d", month, year % 100)

    fun isExpired(today: YearMonth = YearMonth.now()): Boolean =
        YearMonth.of(year, month).isBefore(today)
}

enum class CardBrand(val label: String) {
    UNIONPAY("UnionPay"),
    VISA("Visa"),
    MASTERCARD("Mastercard"),
    JCB("JCB"),
    AMEX("American Express"),
    DISCOVER("Discover"),
    DINERS("Diners Club"),
    UNKNOWN("Card");

    companion object {
        /** Brand from the selected ADF name, which is exact when present. */
        fun fromAid(aidHex: String?): CardBrand? = when {
            aidHex == null -> null
            aidHex.startsWith("A000000333") -> UNIONPAY
            aidHex.startsWith("A000000003") -> VISA
            aidHex.startsWith("A000000004") -> MASTERCARD
            aidHex.startsWith("A000000065") -> JCB
            aidHex.startsWith("A000000025") -> AMEX
            aidHex.startsWith("A000000152") -> DISCOVER
            else -> null
        }

        /** Fallback brand from the issuer identification number. */
        fun fromPan(pan: String): CardBrand {
            val prefix2 = pan.take(2).toIntOrNull()
            val prefix4 = pan.take(4).toIntOrNull()
            return when {
                pan.startsWith("62") -> UNIONPAY
                pan.startsWith("4") -> VISA
                prefix2 == 34 || prefix2 == 37 -> AMEX
                prefix2 != null && prefix2 in 51..55 -> MASTERCARD
                prefix4 != null && prefix4 in 2221..2720 -> MASTERCARD
                prefix4 != null && prefix4 in 3528..3589 -> JCB
                pan.startsWith("6011") || pan.startsWith("65") -> DISCOVER
                prefix4 != null && prefix4 in 644..649 -> DISCOVER
                prefix2 == 36 || prefix2 == 38 || prefix2 == 39 -> DINERS
                else -> UNKNOWN
            }
        }
    }
}

/**
 * Card data read from NFC (or mapped from an OCR scan). Like the OCR result it
 * must never be logged, persisted or uploaded; the UI shows it masked until
 * the user asks to reveal it.
 */
data class CardInfo(
    val pan: String,
    val expiry: Expiry?,
    val brand: CardBrand = CardBrand.UNKNOWN,
    val aid: String? = null,
    val source: CardSource = CardSource.NFC
) {
    val panDigits: String
        get() = pan.filter(Char::isDigit)

    val expiryMmYy: String?
        get() = expiry?.mmYy

    /** 4111 **** **** 1111: first and last group visible, middle groups masked. */
    val maskedPan: String
        get() {
            val groups = panDigits.chunked(4)
            if (groups.size <= 2) return panDigits
            return groups.mapIndexed { index, group ->
                if (index == 0 || index == groups.lastIndex) group else "*".repeat(group.length)
            }.joinToString(" ")
        }
}
