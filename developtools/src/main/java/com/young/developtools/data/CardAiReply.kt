package com.young.developtools.data

import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Validation of the on-device model's card replies. The model is a fallback
 * reader, not a source of truth: every reply goes through the same Luhn,
 * scheme-length and GB 11643 gates as an OCR reading before it reaches the UI.
 *
 * On-device only: callers must not persist, upload or log the reply.
 */
internal sealed interface AiBankReading {
    /** Checksum-valid and corroborated: shown as a recognized card. */
    data class Verified(val card: BankCard) : AiBankReading

    /** A complete reading the user must check against the card before it is accepted. */
    data class NeedsReview(val partial: PartialCardNumber) : AiBankReading
}

/**
 * Parses the bank-card reply (`{"card_number": "…"}`).
 *
 * A reading is verified when it passes Luhn plus the scheme-length check and
 * either carries a known IIN or agrees with every digit [ocrPartial] read with
 * confidence, matching the gallery rule that an unknown IIN needs two
 * independent readings. Otherwise it is handed to the user for review with the
 * slots OCR disagreed with, or never read, highlighted; with no comparable OCR
 * reading every digit is highlighted.
 */
internal fun parseAiBankReply(reply: String, ocrPartial: PartialCardNumber?): AiBankReading? {
    val json = replyJson(reply) ?: return null
    val digits = normalizeOcrDigits(json.text("card_number")).filter(Char::isDigit)
    if (digits.length !in MIN_CARD_DIGITS..MAX_CARD_DIGITS) return null
    val comparable = ocrPartial?.takeIf { it.digits.size == digits.length }
    val card = parseBankCards(digits).firstOrNull { it.number == digits }
    val ocrConfident = comparable?.let { partial ->
        digits.indices.filter { partial.digits[it] != null && it !in partial.uncertain }
    }.orEmpty()
    // Agreement needs a real second reading: most slots read with confidence,
    // every one of them matching.
    val agreesWithOcr = comparable != null &&
        ocrConfident.size * 2 >= digits.length &&
        ocrConfident.all { comparable.digits[it] == digits[it] }
    if (card != null && (if (comparable == null) card.scheme != BankCardScheme.UNKNOWN else agreesWithOcr)) {
        return AiBankReading.Verified(card)
    }
    val uncertain = if (comparable == null) {
        digits.indices.toSet()
    } else {
        digits.indices.filter { index ->
            val ocrDigit = comparable.digits[index]
            ocrDigit == null || index in comparable.uncertain || ocrDigit != digits[index]
        }.toSet()
    }
    return AiBankReading.NeedsReview(PartialCardNumber(digits.toList(), uncertain))
}

/**
 * Parses a portrait-side reply. The fields are fed through [parseIdCardPortrait]
 * as labelled lines, so the reply must carry a checksum-valid number and the
 * name/ethnicity/address get the same clean-up as an OCR reading; birth date
 * and gender always come from the number.
 */
internal fun parseAiIdPortraitReply(reply: String): IdCardPortrait? {
    val json = replyJson(reply) ?: return null
    val idNumber = json.text("id_number").filter(Char::isLetterOrDigit)
    if (idNumber.isEmpty()) return null
    val lines = listOf(
        "姓名${json.field("name", "姓名")}",
        "性别${json.field("gender", "性别")}",
        "民族${json.field("ethnicity", "民族")}",
        "住址${json.field("address", "住址")}",
        "公民身份号码$idNumber",
    )
    return parseIdCardPortrait(lines.toLabelledOcrLines())
}

/**
 * Parses an emblem-side reply through [parseIdCardEmblem]. The reply must say
 * it is the emblem side: the synthesized labels would otherwise satisfy the
 * parser's side-marker guard on their own.
 */
internal fun parseAiIdEmblemReply(reply: String): IdCardEmblem? {
    val json = replyJson(reply) ?: return null
    if (!json.text("side").equals("emblem", ignoreCase = true)) return null
    val issuer = json.field("issuer", "签发机关")
    val validFrom = json.text("valid_from").trim()
    val validTo = json.text("valid_to").trim()
    val lines = buildList {
        // Only labels with a value: an empty issuer label would make the parser
        // take the next line (the validity) as the issuer.
        if (issuer.isNotEmpty()) add("签发机关$issuer")
        if (validFrom.isNotEmpty()) add("有效期限$validFrom-$validTo")
    }
    if (lines.isEmpty()) return null
    return parseIdCardEmblem(lines.toLabelledOcrLines())
}

/**
 * Redacted summary of a bank-card reply for the debug trace: shape, lengths,
 * checksum and verdict only. Never holds a digit of the reply or of [ocrPartial].
 */
internal fun aiBankReplyTrace(reply: String, ocrPartial: PartialCardNumber?): String {
    val json = replyJson(reply)
    val field = json?.text("card_number").orEmpty()
    val digits = normalizeOcrDigits(field).filter(Char::isDigit)
    val comparable = ocrPartial?.takeIf { it.digits.size == digits.length }
    val verdict = when (val reading = parseAiBankReply(reply, ocrPartial)) {
        is AiBankReading.Verified -> "VERIFIED"
        is AiBankReading.NeedsReview -> "REVIEW(uncertain=${reading.partial.uncertain.size})"
        null -> "REJECTED"
    }
    return buildString {
        append("bank ").append(replyShape(reply, json))
        append(" fieldChars=").append(field.length)
        append(" nonDigits=").append(field.count { !it.isDigit() && !it.isWhitespace() && it != '-' })
        append(" digits=").append(digits.length)
        if (digits.isNotEmpty()) {
            append(" luhn=").append(isLuhnValid(digits))
            append(" scheme=").append(schemeFor(digits).name)
        }
        append(" ocr=")
        when {
            ocrPartial == null -> append("none")
            comparable == null -> append("len${ocrPartial.digits.size}-mismatch")
            else -> {
                val confident = digits.indices.filter {
                    comparable.digits[it] != null && it !in comparable.uncertain
                }
                append("unread").append(comparable.unreadCount)
                append("/doubt").append(comparable.uncertain.size)
                append("/disagree").append(confident.count { comparable.digits[it] != digits[it] })
            }
        }
        append(" verdict=").append(verdict)
    }
}

/**
 * Redacted summary of an ID-card reply: which side the model claimed, which
 * fields it filled, lengths, the GB 11643 check and the parser verdicts.
 * Never holds a character of a field value.
 */
internal fun aiIdReplyTrace(reply: String): String {
    val json = replyJson(reply)
    val idNumber = json?.text("id_number")?.filter(Char::isLetterOrDigit).orEmpty()
    val normalizedId = idNumber.uppercase()
    val portrait = parseAiIdPortraitReply(reply)
    val emblem = if (portrait == null) parseAiIdEmblemReply(reply) else null
    fun filled(key: String) = if (json?.text(key).isNullOrBlank()) "-" else "+"
    return buildString {
        append("id ").append(replyShape(reply, json))
        append(" side=").append(json?.text("side")?.lowercase()?.takeIf { it in ID_SIDES } ?: "?")
        append(" fields=name").append(filled("name"))
            .append("gender").append(filled("gender"))
            .append("eth").append(filled("ethnicity"))
            .append("addr").append(filled("address"))
            .append("issuer").append(filled("issuer"))
            .append("from").append(filled("valid_from"))
            .append("to").append(filled("valid_to"))
        append(" idChars=").append(idNumber.length)
        if (idNumber.isNotEmpty()) append(" idValid=").append(isIdNumberValid(normalizedId))
        append(" verdict=").append(
            when {
                portrait != null -> "PORTRAIT"
                emblem != null -> "EMBLEM(validity=${emblem.validity.isNotBlank()})"
                else -> "REJECTED"
            }
        )
    }
}

/** `json=ok|bad|none`, the reply length and whether text surrounded the object. */
private fun replyShape(reply: String, json: JsonObject?): String {
    val start = reply.indexOf('{')
    val end = reply.lastIndexOf('}')
    val wrapped = start > 0 || (end >= 0 && end < reply.trimEnd().length - 1)
    val state = when {
        json != null -> "ok"
        start >= 0 -> "bad"
        else -> "none"
    }
    return "json=$state chars=${reply.length} wrapped=$wrapped"
}

private val ID_SIDES = setOf("portrait", "emblem", "none")

/** The first JSON object in a reply, tolerating Markdown fences or prose around it. */
private fun replyJson(reply: String): JsonObject? {
    val start = reply.indexOf('{')
    val end = reply.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    return runCatching { JsonParser.parseString(reply.substring(start, end + 1)) }
        .getOrNull()
        ?.takeIf(JsonElement::isJsonObject)
        ?.asJsonObject
}

private fun JsonObject.text(key: String): String {
    val element = get(key) ?: return ""
    return if (element.isJsonPrimitive) element.asString else ""
}

/** A field value with any echoed printed label ("姓名：") removed, so the parser does not cut it away. */
private fun JsonObject.field(key: String, label: String): String =
    text(key).trim().removePrefix(label).trimStart(':', '：', ' ')

private fun List<String>.toLabelledOcrLines(): List<OcrLine> =
    mapIndexed { index, text -> OcrLine(text = text, top = index, bottom = index + 1) }

private const val MIN_CARD_DIGITS = 12
private const val MAX_CARD_DIGITS = 19
