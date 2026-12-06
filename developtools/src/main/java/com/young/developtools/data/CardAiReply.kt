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
    // Positions the model says it could not see. They can be voting evidence but
    // never corroboration: a number it admits to guessing is not a verified card.
    val unreadable = json.unreadablePositions(digits.length)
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
    if (card != null && unreadable.isEmpty() &&
        (if (comparable == null) card.scheme != BankCardScheme.UNKNOWN else agreesWithOcr)
    ) {
        return AiBankReading.Verified(card)
    }
    val uncertain = if (comparable == null) {
        digits.indices.toSet()
    } else {
        digits.indices.filter { index ->
            val ocrDigit = comparable.digits[index]
            ocrDigit == null || index in comparable.uncertain || ocrDigit != digits[index]
        }.toSet()
    } + unreadable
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
 * Combines readings of the same card taken from different crops (number-line
 * strip, number band, whole photo). One model read drops or swaps a digit
 * often enough that no single crop is reliable, but the crops fail on
 * different digits:
 *
 * 1. A reading verified on its own ([parseAiBankReply]) wins.
 * 2. Otherwise the most common reading length is voted slot by slot, with the
 *    confident digits of [ocrPartial] as one more voter when it has that
 *    length. If exactly one combination of the observed digits at the
 *    disputed slots passes Luhn with a known scheme, every slot is backed by
 *    at least one reading and the checksum settles the rest: verified.
 * 3. Otherwise the vote, with the disputed slots highlighted, goes to review;
 *    a lone reading falls back to [parseAiBankReply].
 */
internal fun combineAiBankReadings(replies: List<String>, ocrPartial: PartialCardNumber?): AiBankReading? {
    replies.firstNotNullOfOrNull { parseAiBankReply(it, ocrPartial) as? AiBankReading.Verified }?.let { return it }
    val readings = replies.mapNotNull(::replyCardDigits)
    if (readings.isEmpty()) return null
    val byLength = readings.groupBy { it.length }
    val group = byLength.entries
        .maxWith(compareBy<Map.Entry<Int, List<String>>>({ it.value.size }, { it.key }))
        .value
    if (group.size < 2) {
        // No two readings share a length: keep the one whose length its scheme issues, else the longest.
        val best = readings.maxWith(compareBy({ hasIssuedLength(it) }, { it.length }))
        return replies.firstOrNull { replyCardDigits(it) == best }?.let { parseAiBankReply(it, ocrPartial) }
    }
    val length = group.first().length
    val ocrVoter = ocrPartial?.takeIf { it.digits.size == length }
    val slotVotes = (0 until length).map { index ->
        val votes = group.map { it[index] }.toMutableList()
        ocrVoter?.let { partial ->
            val digit = partial.digits[index]
            if (digit != null && index !in partial.uncertain) votes += digit
        }
        votes.groupingBy { it }.eachCount()
    }
    val voted = slotVotes.map { counts -> counts.entries.maxBy { it.value }.key }
    val disputed = slotVotes.indices.filter { slotVotes[it].size > 1 }
    if (disputed.size <= MAX_DISPUTED_SLOTS) {
        val valid = disputedCombinations(voted, disputed, slotVotes)
            .filter { number -> parseBankCards(number).any { it.number == number && it.scheme != BankCardScheme.UNKNOWN } }
        if (valid.size == 1) {
            val number = valid.single()
            return AiBankReading.Verified(BankCard(number, schemeFor(number), formatBankCardNumber(number, schemeFor(number))))
        }
    }
    return AiBankReading.NeedsReview(PartialCardNumber(voted, disputed.toSet()))
}

/** Every number formed by taking any observed digit at each disputed slot (at most 10^3). */
private fun disputedCombinations(
    voted: List<Char>,
    disputed: List<Int>,
    slotVotes: List<Map<Char, Int>>,
): List<String> {
    var numbers = listOf(voted.toCharArray())
    for (slot in disputed) {
        numbers = numbers.flatMap { digits ->
            slotVotes[slot].keys.map { digit -> digits.copyOf().also { it[slot] = digit } }
        }
    }
    return numbers.map(::String)
}

/**
 * 1-based positions the model flagged in "unreadable", mapped to indices inside
 * [length]. Out-of-range values are dropped: a model that miscounts must not
 * shift the whole flag set onto other digits.
 */
private fun JsonObject.unreadablePositions(length: Int): Set<Int> {
    val element = get("unreadable") ?: return emptySet()
    if (!element.isJsonArray) return emptySet()
    return element.asJsonArray.mapNotNull { item ->
        if (!item.isJsonPrimitive) return@mapNotNull null
        val value = runCatching { item.asInt }.getOrNull() ?: return@mapNotNull null
        (value - 1).takeIf { it in 0 until length }
    }.toSet()
}

/** Card-number digits of a reply, or null when it carries no 12–19 digit number. */
private fun replyCardDigits(reply: String): String? {
    val json = replyJson(reply) ?: return null
    return normalizeOcrDigits(json.text("card_number")).filter(Char::isDigit)
        .takeIf { it.length in MIN_CARD_DIGITS..MAX_CARD_DIGITS }
}

private fun hasIssuedLength(number: String): Boolean =
    parseBankCards(number).any { it.number == number && it.scheme != BankCardScheme.UNKNOWN } ||
        (schemeFor(number) == BankCardScheme.UNIONPAY && number.length in 16..19)

/** Redacted summary of a multi-crop combination: reading lengths and the verdict, never digits. */
internal fun aiBankCombineTrace(replies: List<String>, ocrPartial: PartialCardNumber?): String {
    val lengths = replies.map { replyCardDigits(it)?.length ?: 0 }
    val verdict = when (val reading = combineAiBankReadings(replies, ocrPartial)) {
        is AiBankReading.Verified -> "VERIFIED(len=${reading.card.number.length},scheme=${reading.card.scheme.name})"
        is AiBankReading.NeedsReview -> "REVIEW(len=${reading.partial.digits.size},uncertain=${reading.partial.uncertain.size})"
        null -> "REJECTED"
    }
    return "combine views=${replies.size} lengths=$lengths ocr=${ocrPartial?.digits?.size ?: "none"} verdict=$verdict"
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
        append(" unreadable=").append(json?.unreadablePositions(digits.length)?.size ?: 0)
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

/** Bounds the checksum search over disputed slots; more disagreement goes to the user. */
private const val MAX_DISPUTED_SLOTS = 3
