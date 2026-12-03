package com.young.developtools.data

/**
 * Bank-card number parsing over ML Kit OCR text. Pure functions so they stay
 * unit-testable without an Activity or the ML Kit model.
 *
 * On-device only: callers must not persist or upload the result.
 */
enum class BankCardScheme { VISA, MASTERCARD, AMEX, DINERS, DISCOVER, UNIONPAY, UNKNOWN }

data class BankCard(
    val number: String,
    val scheme: BankCardScheme,
    val formatted: String,
) {
    val last4: String get() = number.takeLast(4)
}

fun BankCardScheme.label(): String = when (this) {
    BankCardScheme.VISA -> "Visa"
    BankCardScheme.MASTERCARD -> "Mastercard"
    BankCardScheme.AMEX -> "American Express"
    BankCardScheme.DINERS -> "Diners Club"
    BankCardScheme.DISCOVER -> "Discover"
    BankCardScheme.UNIONPAY -> "UnionPay"
    BankCardScheme.UNKNOWN -> "Unknown"
}

/** Groups in 4, except Amex which prints 4-6-5. */
fun formatBankCardNumber(number: String, scheme: BankCardScheme): String =
    if (scheme == BankCardScheme.AMEX && number.length == 15) {
        "${number.substring(0, 4)} ${number.substring(4, 10)} ${number.substring(10)}"
    } else {
        number.chunked(4).joinToString(" ")
    }

fun schemeFor(number: String): BankCardScheme = when {
    number.startsWith("36") || number.startsWith("38") ||
        number.take(3).toIntOrNull()?.let { it in 300..305 } == true ->
        BankCardScheme.DINERS
    number.startsWith("62") -> BankCardScheme.UNIONPAY
    number.startsWith("4") -> BankCardScheme.VISA
    number.startsWith("5") || number.startsWith("2") -> BankCardScheme.MASTERCARD
    number.startsWith("34") || number.startsWith("37") -> BankCardScheme.AMEX
    number.startsWith("6") -> BankCardScheme.DISCOVER
    else -> BankCardScheme.UNKNOWN
}

fun isLuhnValid(number: String): Boolean {
    if (number.isEmpty() || !number.all { it.isDigit() }) return false
    var sum = 0
    var double = false
    for (i in number.length - 1 downTo 0) {
        var digit = number[i] - '0'
        if (double) {
            digit *= 2
            if (digit > 9) digit -= 9
        }
        sum += digit
        double = !double
    }
    return sum % 10 == 0
}

/** digit, space or dash run; requires at least 12 digits. */
private val digitRun = Regex("""\d[\d \t-]{10,}\d""")

/** Any digit run, with no length floor; used only for diagnostics. */
private val looseDigitRun = Regex("""\d[\d \t-]*""")


/**
 * Folds the characters ML Kit emits for a printed number onto the ASCII the run
 * patterns above expect: full-width forms (the bundled Chinese recognizer's
 * default output) and the Unicode spaces Java's `\s` does not cover. Without
 * this a correctly read number can produce no digit run at all.
 */
internal fun normalizeOcrDigits(text: String): String = buildString(text.length) {
    for (ch in text) {
        when {
            ch in '\uFF01'..'\uFF5E' -> append(ch - 0xFEE0)
            ch == '\u3000' || ch == '\u00A0' || ch == '\u2007' || ch == '\u202F' -> append(' ')
            else -> append(ch)
        }
    }
}

/**
 * Length of the longest digit run in [text] before the 12-digit acceptance
 * floor. A card read as two 8-digit fragments reports 8 here and 0 from
 * [cardNumberRuns], which separates "the number is being read but broken" from
 * "the crop holds no digits at all".
 */
internal fun longestDigitRun(text: String): Int {
    if (text.isBlank()) return 0
    return looseDigitRun.findAll(normalizeOcrDigits(text))
        .maxOfOrNull { run -> run.value.count(Char::isDigit) } ?: 0
}

// Letter-to-digit confusions ML Kit emits inside card numbers: O/l from
// embossed digits, B/S/G/Z from contour confusion. Included in the run pattern
// so a misread inside the number doesn't split it into sub-12-digit fragments.
private val digitConfusions = mapOf(
    'O' to '0', 'o' to '0', 'Q' to '0', 'D' to '0', 'C' to '0', 'U' to '0',
    'l' to '1', 'I' to '1', '|' to '1', 'J' to '1',
    'Z' to '2', 'z' to '2',
    'S' to '5', 's' to '5',
    'B' to '8', 'b' to '6', 'G' to '6',
    'T' to '7',
    'g' to '9', 'q' to '9',
)

private fun String.normalizeOcrDigitConfusions(): String =
    map { digitConfusions[it] ?: it }.joinToString("")

private val CONFUSION_CHARS = digitConfusions.keys.joinToString("")
private val digitRunWithConfusions = Regex(
    """(?<![A-Za-z0-9])[\d$CONFUSION_CHARS][\d$CONFUSION_CHARS \t-]{10,}[\d$CONFUSION_CHARS](?![A-Za-z0-9])"""
)
/** Lengths a scheme actually issues; used to reject windows inside a long blob. */
private val canonicalLengths = mapOf(
    BankCardScheme.VISA to setOf(13, 16, 19),
    BankCardScheme.MASTERCARD to setOf(16),
    BankCardScheme.AMEX to setOf(15),
    BankCardScheme.DINERS to setOf(14, 16, 17, 18, 19),
    BankCardScheme.DISCOVER to setOf(16, 19),
    BankCardScheme.UNIONPAY to setOf(16, 17, 18, 19),
)

/** A window with a valid known-scheme length, or a 16–19 digit unknown IIN. */
private fun looksLikeCard(number: String): Boolean {
    val scheme = schemeFor(number)
    return scheme != BankCardScheme.UNKNOWN && number.length in canonicalLengths.getValue(scheme)
}

private fun hasAcceptedLength(number: String): Boolean =
    when (val scheme = schemeFor(number)) {
        BankCardScheme.UNKNOWN -> number.length in 16..19
        else -> number.length in canonicalLengths.getValue(scheme)
    }

/**
 * Window helper so a long digit run doesn't have to be sliced to exactly one
 * length: e.g. a 20-digit OCR blob may contain the real 16-digit card plus
 * trailing expiry digits; sliding windows of every valid length surface it.
 *
 * Every window is Luhn-validated, but Luhn alone is far too weak here:
 * a 20-digit blob yields many passing windows (12, 14, 16 and 19 digits all
 * passed on "42424242424242429999"), and longest-first then ranks a bogus
 * 19-digit window above the real card. So windows are additionally required to
 * carry a known scheme prefix at a length that scheme issues. Unknown IINs
 * must be read as a complete run and are never recovered from a window.
 */
private fun blobCandidates(digits: String): List<String> {
    if (digits.length < 12) return emptyList()
    val luhnValid = mutableListOf<String>()
    for (len in 12..19) {
        if (digits.length < len) continue
        for (start in 0..digits.length - len) {
            val window = digits.substring(start, start + len)
            if (isLuhnValid(window)) luhnValid += window
        }
    }
    return luhnValid.filter(::looksLikeCard)
}

// Luhn single-digit repair removed: an ambiguous single reading cannot
// distinguish which position was misread. Cross-pass voting is the
// correct path and is handled by voteCardReadings / BankCardRotationConfirmer.

/**
 * Extracts Luhn-valid candidates from horizontal OCR runs. Newlines and
 * unrelated fragments are never joined into a card number.
 */
fun parseBankCards(text: String): List<BankCard> {
    if (text.isBlank()) return emptyList()
    val readable = normalizeOcrDigits(text)
    val rawCandidates = mutableListOf<String>()
    digitRun.findAll(readable).forEach { rawCandidates += it.value.filter(Char::isDigit) }
    // Pass 1: exact digit runs (covers clean OCR).
    val rawValid = mutableListOf<String>()
    rawCandidates.forEach { run ->
        if (run.length in 12..19) {
            if (isLuhnValid(run) && hasAcceptedLength(run)) rawValid += run
        } else if (run.length > 19) {
            // Blob longer than a card: window it; the Luhn gate rejects noise.
            rawValid += blobCandidates(run)
        }
    }
    // Pass 2: the same runs with OCR confusion letters mapped back to digits.
    // Only map confusions in standalone card-like runs, avoiding adjacent labels.
    val normalizedCandidates = mutableListOf<String>()
    digitRunWithConfusions.findAll(readable).forEach {
        val normalized = it.value.normalizeOcrDigitConfusions().filter(Char::isDigit)
        if (normalized.length in 12..19) {
            if (isLuhnValid(normalized) && hasAcceptedLength(normalized)) normalizedCandidates += normalized
        } else if (normalized.length > 19) {
            normalizedCandidates += blobCandidates(normalized)
        }
    }
    val selected = (rawValid + normalizedCandidates)
        .distinct()
        .sortedWith(compareByDescending<String> { looksLikeCard(it) }.thenByDescending { it.length })

    return selected.map { number ->
            val scheme = schemeFor(number)
            BankCard(number = number, scheme = scheme, formatted = formatBankCardNumber(number, scheme))
        }
}

/**
 * Fallback parser that bridges small non-digit gaps between digit clusters.
 *
 * Embossed card numbers on patterned backgrounds often lose 1-2 digits to OCR
 * misreads that fall outside the [digitConfusions] map, fragmenting a 19-digit
 * run into e.g. `[8, 6, 3, 1]` clusters. This pass:
 *
 * 1. Walks the normalized text character by character, collecting digit clusters
 *    and the gap characters between them.
 * 2. Treats each gap of at most [MAX_STITCH_GAP] non-digit characters as a
 *    potential bridge: the gap chars are tried as confusion-mapped digits first,
 *    and if they don't map, they are simply dropped (the embossed digit was
 *    unreadable, not misread).
 * 3. When the accumulated digit count reaches a valid card length, extracts
 *    candidates via sliding windows on the joined digit string.
 *
 * The Luhn + scheme-length gate still applies: a stitch that happens to pass
 * Luhn with a known prefix is indistinguishable from a correctly-read number.
 * Unknown IINs are never accepted from stitching — too easy to glue unrelated
 * fragments into a 16-digit Luhn-valid number.
 */
/**
 * Tokenizes [text] into alternating digit-cluster / gap pairs for stitching.
 * Returns token strings; digit tokens contain only `[0-9]`, gap tokens contain
 * the raw non-digit characters between adjacent digit clusters.
 */
private fun tokenizeForStitch(text: String): List<String> {
    val tokens = mutableListOf<String>()
    val current = StringBuilder()
    var inDigits = text.firstOrNull()?.isDigit() == true
    for (ch in text) {
        val isDigit = ch.isDigit()
        if (isDigit == inDigits) {
            current.append(ch)
        } else {
            tokens += current.toString()
            current.clear()
            current.append(ch)
            inDigits = isDigit
        }
    }
    if (current.isNotEmpty()) tokens += current.toString()
    return tokens
}

/**
 * Walks digit/gap tokens and accumulates digit groups bridged across small gaps.
 *
 * Each gap character is handled three ways (all tried):
 * - Confusion-mapped digits are always included.
 * - Unmappable non-whitespace characters produce two variants: one that treats
 *   the character as a misread digit (`?` wildcard) and one that drops it
 *   (the character was noise, not a digit). This handles the fundamental
 *   ambiguity of whether a gap char represents a missing digit or not.
 * - Whitespace and dashes are formatting separators and always dropped.
 */
private fun collectStitchGroups(tokens: List<String>): List<String> {
    val groups = mutableListOf<String>()
    var i = 0
    while (i < tokens.size) {
        if (tokens[i].firstOrNull()?.isDigit() != true) { i++; continue }
        // Track both the "with wildcards" and "without wildcards" variants.
        var withWild = StringBuilder(tokens[i])
        var withoutWild = StringBuilder(tokens[i])
        var posWithWild = tokens[i].length
        var posWithout = tokens[i].length
        var hasUnmappable = false
        var j = i + 1
        while (j + 1 < tokens.size) {
            val gap = tokens[j]
            val nextDigits = tokens[j + 1]
            if (nextDigits.firstOrNull()?.isDigit() != true) break
            if (gap.length > MAX_STITCH_GAP || gap.contains('\n') || gap.contains('\r')) break
            for (ch in gap) {
                val mapped = digitConfusions[ch]
                if (mapped != null) {
                    withWild.append(mapped)
                    withoutWild.append(mapped)
                    posWithWild++
                    posWithout++
                } else if (!ch.isWhitespace() && ch != '-') {
                    hasUnmappable = true
                    withWild.append('?')
                    posWithWild++
                    // withoutWild: drop the char (it's noise)
                }
            }
            withWild.append(nextDigits)
            withoutWild.append(nextDigits)
            posWithWild += nextDigits.length
            posWithout += nextDigits.length
            j += 2
            if (posWithWild > MAX_STITCH_DIGITS) break
        }
        if (posWithout >= MIN_STITCH_DIGITS) groups += withoutWild.toString()
        if (hasUnmappable && posWithWild >= MIN_STITCH_DIGITS) {
            val wildStr = withWild.toString()
            if (wildStr != withoutWild.toString()) groups += wildStr
        }
        i = if (j > i + 1) j else i + 1
    }
    return groups
}

internal fun parseBankCardsFragmentStitch(text: String): List<BankCard> {
    if (text.isBlank()) return emptyList()
    val readable = normalizeOcrDigits(text)
    val tokens = tokenizeForStitch(readable)
    val groups = collectStitchGroups(tokens)
    val candidates = mutableListOf<String>()
    for (group in groups) {
        val wildcardCount = group.count { it == '?' }
        if (wildcardCount == 0) {
            // No wildcards: simple validation.
            val digits = group.filter(Char::isDigit)
            validateAndCollect(digits, candidates)
            // Also try confusion-mapped version of the whole group.
            val confusionMapped = group.normalizeOcrDigitConfusions().filter(Char::isDigit)
            if (confusionMapped != digits) validateAndCollect(confusionMapped, candidates)
        } else if (wildcardCount <= MAX_WILDCARD_POSITIONS && group.length in 12..19) {
            // Brute-force each wildcard position with digits 0–9.
            // With ≤2 wildcards × 10 digits = ≤100 candidates — fast.
            expandWildcards(group, candidates)
        }
    }
    return candidates.distinct()
        .sortedWith(compareByDescending<String> { it.length })
        .map { number ->
            val scheme = schemeFor(number)
            BankCard(number = number, scheme = scheme, formatted = formatBankCardNumber(number, scheme))
        }
}

/** Validates a digit string and adds it to [out] if it passes all gates. */
private fun validateAndCollect(digits: String, out: MutableList<String>) {
    if (digits.length in 12..19) {
        if (isLuhnValid(digits) && looksLikeCard(digits)) out += digits
    } else if (digits.length > 19) {
        out += blobCandidates(digits)
    }
}

/**
 * Expands `?` wildcards in [template] by trying every digit 0–9 in each
 * wildcard position. Only Luhn-valid candidates with a known scheme are kept.
 */
private fun expandWildcards(template: String, out: MutableList<String>) {
    val positions = template.indices.filter { template[it] == '?' }
    val base = template.toCharArray()
    fun recurse(depth: Int) {
        if (depth == positions.size) {
            val candidate = String(base)
            if (candidate.all(Char::isDigit) && isLuhnValid(candidate) && looksLikeCard(candidate)) {
                out += candidate
            }
            return
        }
        val pos = positions[depth]
        for (d in '0'..'9') {
            base[pos] = d
            recurse(depth + 1)
        }
        base[pos] = '?'
    }
    recurse(0)
}

/** Maximum non-digit characters allowed in a gap between digit clusters. */
private const val MAX_STITCH_GAP = 3

/** Minimum total positions (digits + wildcards) a group must reach. */
private const val MIN_STITCH_DIGITS = 12

/** Maximum total positions to accumulate before stopping (avoid runaway joins). */
private const val MAX_STITCH_DIGITS = 22

/** Maximum wildcard positions to brute-force (keeps the search ≤ 10^N). */
private const val MAX_WILDCARD_POSITIONS = 2

/** First (longest) Luhn-valid card in [text], or null. Live scan uses this. */
fun firstBankCard(text: String): BankCard? = parseBankCards(text).firstOrNull()

/**
 * Extends [cardNumberRuns] with fragment-stitched readings. The stitched
 * readings do NOT require Luhn — they go to the vote path, which applies
 * its own per-position majority and Luhn check. This gives the voter
 * material even when no single pass reads the full number cleanly.
 *
 * Wildcard positions (`?` from unmappable gap characters) are dropped from
 * readings — the vote path needs digit-only strings. The resulting shorter
 * reading still carries the correctly-read digit positions, which is enough
 * for per-position majority voting when multiple passes each drop different
 * positions.
 */
internal fun cardNumberRunsWithStitch(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    val base = cardNumberRuns(text)
    val readable = normalizeOcrDigits(text)
    val tokens = tokenizeForStitch(readable)
    val groups = collectStitchGroups(tokens)
    val stitched = groups.mapNotNull { group ->
        val digits = group.filter(Char::isDigit)
        if (digits.length in 12..19) digits else null
    }
    return (base + stitched).distinct()
}

/** Card-length digit runs in one OCR result, before any checksum gate. */
internal fun cardNumberRuns(text: String): List<String> {
    if (text.isBlank()) return emptyList()
    val readable = normalizeOcrDigits(text)
    val runs = mutableListOf<String>()
    digitRun.findAll(readable).forEach { run ->
        val digits = run.value.filter(Char::isDigit)
        if (digits.length in 12..19) runs += digits
    }
    digitRunWithConfusions.findAll(readable).forEach {
        val digits = it.value.normalizeOcrDigitConfusions().filter(Char::isDigit)
        if (digits.length in 12..19) runs += digits
    }
    return runs.distinct()
}

internal data class BankCardTextFragment(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
)

/** Joins digit-like OCR elements only when their boxes form one horizontal run. */
internal fun geometrySupportedCardRuns(fragments: List<BankCardTextFragment>): List<String> {
    val digitLike = fragments
        .filter { fragment ->
            fragment.left < fragment.right && fragment.top < fragment.bottom &&
                fragment.text.any(Char::isDigit) &&
                fragment.text.all { it.isDigit() || it.isWhitespace() || it == '-' || it in digitConfusions }
        }
        .sortedBy { (it.top + it.bottom) / 2f }
    if (digitLike.size < 2) return emptyList()

    // Separate physical rows before sorting by x: an expiry below the PAN
    // can otherwise land between two number fragments and split their run.
    val rows = mutableListOf<MutableList<BankCardTextFragment>>()
    for (fragment in digitLike) {
        val row = rows.lastOrNull()
        if (row != null && onSameCardRow(row.first(), fragment)) {
            row += fragment
        } else {
            rows += mutableListOf(fragment)
        }
    }
    val runs = mutableListOf<String>()
    var group = mutableListOf<BankCardTextFragment>()
    fun flush() {
        if (group.size >= 2) runs += group.joinToString(" ") { it.text }
        group = mutableListOf()
    }
    for (row in rows) {
        flush()
        for (fragment in row.sortedBy { it.left }) {
            val previous = group.lastOrNull()
            if (previous != null) {
                val height = maxOf(previous.bottom - previous.top, fragment.bottom - fragment.top)
                val gap = fragment.left - previous.right
                if (gap !in (-height / 5)..(height * 5 / 4)) flush()
            }
            group += fragment
        }
    }
    flush()
    return runs
}

private fun onSameCardRow(first: BankCardTextFragment, second: BankCardTextFragment): Boolean {
    val height = minOf(first.bottom - first.top, second.bottom - second.top)
    val centerDistance = kotlin.math.abs((first.top + first.bottom) - (second.top + second.bottom)) / 2f
    return centerDistance <= height * 0.45f
}

/**
 * Per-position majority over several readings of one card number, then a Luhn
 * re-check.
 *
 * A 19-digit embossed number is long enough that one substituted glyph fails
 * the checksum and [parseBankCards] throws the whole reading away, even though
 * the passes usually misread *different* positions. A bare per-position
 * majority would also average unrelated runs of the same length into a number
 * no pass ever read, so the repair is fenced in four ways:
 *
 * - readings are clustered by Hamming distance and only the largest cluster is
 *   voted on, so an unrelated run of the same length never takes part;
 * - the cluster needs [MIN_VOTE_READINGS] members, so a couple of mutually
 *   different near misses cannot average into a plausible number;
 * - every position needs a strict majority of the cluster;
 * - the merged number must still pass Luhn and the scheme-length gate.
 */
internal data class BankCardReading(val number: String, val source: String)

internal fun voteCardReadings(readings: List<String>): String? =
    voteBankCardReadings(readings.mapIndexed { index, number -> BankCardReading(number, index.toString()) })

internal fun voteBankCardReadings(readings: List<BankCardReading>): String? {
    val filtered = readings.filter { it.number.length in 12..19 }
    // Same-length voting deduplicates by source: the same pass name at
    // different rotations should not inflate vote counts, because the
    // recognizer may read the same wrong digit at every rotation.
    val distinctBySource = filtered.distinctBy { it.source }.map { it.number }
    val sameLengthResult = distinctBySource
        .groupBy { it.length }
        .entries
        .sortedByDescending { it.key }
        .firstNotNullOfOrNull { (_, sameLength) -> voteSameLength(largestCluster(sameLength)) }
    if (sameLengthResult != null) return sameLengthResult
    // Left-aligned voting uses ALL readings (not deduped by source) because
    // the same pass at different rotations may read different-length substrings.
    // The left-aligned voter groups by BIN prefix and needs distinct digit
    // strings, so a pass that reads the same digits at every rotation still
    // collapses to one entry.
    val allDistinctNumbers = filtered.map { it.number }.distinct()
    return voteLeftAligned(allDistinctNumbers)
}

/** The biggest group of readings that differ only in a couple of glyphs. */
private fun largestCluster(readings: List<String>): List<String> {
    val clusters = mutableListOf<MutableList<String>>()
    for (reading in readings) {
        val cluster = clusters.firstOrNull { existing ->
            hammingDistance(existing.first(), reading) <= MAX_VOTE_DISTANCE
        }
        if (cluster != null) cluster += reading else clusters += mutableListOf(reading)
    }
    return clusters.maxByOrNull { it.size }.orEmpty()
}

private fun hammingDistance(left: String, right: String): Int {
    if (left.length != right.length) return Int.MAX_VALUE
    return left.indices.count { left[it] != right[it] }
}

private fun voteSameLength(readings: List<String>): String? {
    if (readings.size < MIN_VOTE_READINGS) return null
    val merged = StringBuilder(readings.first().length)
    for (position in 0 until readings.first().length) {
        val winner = readings.map { it[position] }
            .groupingBy { it }
            .eachCount()
            .entries
            .maxByOrNull { it.value } ?: return null
        if (winner.value * 2 <= readings.size) return null
        merged.append(winner.key)
    }
    val number = merged.toString()
    // The repair may only be a small correction of every reading it came from, which
    // also stops a chained cluster from drifting onto a number none of them is near.
    if (readings.any { hammingDistance(it, number) > MAX_VOTE_DISTANCE }) return null
    if (!isLuhnValid(number) || !hasAcceptedLength(number)) return null
    // Unknown IINs have no prefix to corroborate a voted correction.
    if (schemeFor(number) == BankCardScheme.UNKNOWN && readings.any { it != number }) return null
    return number
}

private const val MIN_VOTE_READINGS = 4

/**
 * Left-aligned cross-length voting. Shorter readings that are prefixes of the
 * card number contribute to leading positions, while only the longest readings
 * determine the trailing digits.
 *
 * Position acceptance rules:
 * - Positions covered by ≥ 3 readings: standard strict majority.
 * - Positions covered by 2 readings: both must agree (unanimity).
 * - Positions covered by 1 reading: accepted only when that single reading's
 *   full length matches the target (the reader saw the complete number once).
 * - Positions with 0 readings: fail.
 */
private fun voteLeftAligned(readings: List<String>): String? {
    if (readings.size < MIN_ALIGNED_READINGS) return null
    val eligible = readings.filter { it.length >= 6 }
    if (eligible.size < MIN_ALIGNED_READINGS) return null
    // Fuzzy clustering: embossed digits misread the same position differently
    // across passes (e.g. '6' read as '5' or '3'), so an exact BIN match
    // splits readings that belong to the same card into singleton groups.
    // Cluster by prefix Hamming distance ≤ 2 on the common prefix length.
    val group = fuzzyPrefixCluster(eligible)
    if (group.size < MIN_ALIGNED_READINGS) return null
    // Determine the scheme from the per-position majority of the first 6 digits.
    val votedBin = StringBuilder(6)
    for (pos in 0 until 6) {
        val winner = group.map { it[pos] }
            .groupingBy { it }.eachCount()
            .maxByOrNull { it.value } ?: return null
        votedBin.append(winner.key)
    }
    val scheme = schemeFor(votedBin.toString() + "0".repeat(10))
    if (scheme == BankCardScheme.UNKNOWN) return null
    val validLengths = canonicalLengths[scheme] ?: return null
    val maxReading = group.maxOf { it.length }
    // Try each valid length from longest to shortest.
    for (targetLen in validLengths.sortedDescending()) {
        if (targetLen > maxReading + MAX_VOTE_DISTANCE) continue
        val merged = StringBuilder(targetLen)
        var valid = true
        for (pos in 0 until targetLen) {
            val voters = group.filter { it.length > pos }.map { it[pos] }
            if (voters.isEmpty()) { valid = false; break }
            val counts = voters.groupingBy { it }.eachCount()
            val winner = counts.maxByOrNull { it.value } ?: run { valid = false; break }
            when {
                // ≥3 voters: standard strict majority.
                voters.size >= 3 -> if (winner.value * 2 <= voters.size) { valid = false; break }
                // 2 voters: both must agree.
                voters.size == 2 -> if (winner.value < 2) { valid = false; break }
                // 1 voter: accept only if that reading is exactly the target length.
                else -> {
                    val singleReader = group.first { it.length > pos }
                    if (singleReader.length != targetLen) { valid = false; break }
                }
            }
            merged.append(winner.key)
        }
        if (!valid) continue
        val number = merged.toString()
        if (isLuhnValid(number) && hasAcceptedLength(number) &&
            schemeFor(number) != BankCardScheme.UNKNOWN
        ) {
            return number
        }
        // The voted number failed Luhn — common when embossed digits are
        // systematically misread (e.g. '6' as '5'). Try single-digit
        // corrections at each position: if exactly one correction produces
        // a Luhn-valid number with a known scheme, accept it.
        val corrected = singleDigitLuhnRepair(number)
        if (corrected != null) return corrected
    }
    return null
}

/**
 * Groups readings by fuzzy prefix similarity. Two readings are in the same
 * cluster when their prefixes (up to the shorter length) differ in at most
 * [ALIGNED_PREFIX_DISTANCE] positions. Returns the largest cluster.
 */
private fun fuzzyPrefixCluster(readings: List<String>): List<String> {
    val clusters = mutableListOf<MutableList<String>>()
    for (reading in readings) {
        val cluster = clusters.firstOrNull { existing ->
            val ref = existing.first()
            val minLen = minOf(ref.length, reading.length, 8) // compare up to 8 leading digits
            var diff = 0
            for (i in 0 until minLen) {
                if (ref[i] != reading[i]) diff++
                if (diff > ALIGNED_PREFIX_DISTANCE) break
            }
            diff <= ALIGNED_PREFIX_DISTANCE
        }
        if (cluster != null) cluster += reading else clusters += mutableListOf(reading)
    }
    return clusters.maxByOrNull { it.size }.orEmpty()
}

/**
 * Tries changing exactly one digit at a time to find a Luhn-valid card with a
 * known scheme. Returns the corrected number only when exactly one single-digit
 * change produces a valid result — ambiguity (multiple valid corrections)
 * means the readings are too noisy to trust.
 *
 * This handles the case where OCR systematically misreads one embossed digit
 * (e.g. `6` as `5`) and the majority vote preserves the wrong digit.
 * With 10 × N positions checked, this is fast (< 200 checks for a 19-digit card).
 */
private fun singleDigitLuhnRepair(number: String): String? {
    if (number.length !in 12..19 || !number.all(Char::isDigit)) return null
    val candidates = mutableListOf<String>()
    val chars = number.toCharArray()
    for (pos in number.indices) {
        val original = chars[pos]
        for (d in '0'..'9') {
            if (d == original) continue
            chars[pos] = d
            val candidate = String(chars)
            if (isLuhnValid(candidate) && looksLikeCard(candidate)) {
                candidates += candidate
            }
        }
        chars[pos] = original
    }
    // Accept only when exactly one correction works — ambiguity means the
    // readings are too noisy and any "repair" could be wrong.
    return candidates.singleOrNull()
}

private const val MIN_ALIGNED_READINGS = 4
/** Max prefix differences allowed to cluster readings together. */
private const val ALIGNED_PREFIX_DISTANCE = 2

/** Glyphs a cluster may disagree on; a real second number differs in far more. */
private const val MAX_VOTE_DISTANCE = 2
