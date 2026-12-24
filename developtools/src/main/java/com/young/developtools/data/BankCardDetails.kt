package com.young.developtools.data

import com.young.foundation.R as FoundationR

import androidx.annotation.StringRes
import com.young.developtools.R
import java.time.YearMonth
import java.util.Locale

/**
 * Card data printed around the number: the expiry date, card-network logo
 * text and the issuing bank's name, parsed from the same on-device OCR text
 * as the number. Like the number it is card data: callers must not log,
 * persist or upload it.
 */
data class BankCardDetails(
    val expiry: CardExpiry? = null,
    /** Networks whose logo text was read on the card; co-branded cards carry two. */
    val printedNetworks: Set<CardNetwork> = emptySet(),
    val issuer: IssuerBank? = null,
) {
    val isEmpty: Boolean
        get() = expiry == null && printedNetworks.isEmpty() && issuer == null
}

/** Printed expiry; a card stays valid through the end of this month. */
data class CardExpiry(val month: Int, val year: Int) {
    /** `MM/YY`, the way cards print it. */
    val formatted: String
        get() = String.format(Locale.ROOT, "%02d/%02d", month, year % 100)

    fun isExpired(today: YearMonth = YearMonth.now()): Boolean =
        YearMonth.of(year, month).isBefore(today)
}

enum class CardNetwork(val brandName: String) {
    UNIONPAY("UnionPay"),
    VISA("Visa"),
    MASTERCARD("Mastercard"),
    AMEX("American Express"),
    JCB("JCB"),
    DISCOVER("Discover"),
    DINERS("Diners Club"),
}

/**
 * Issuing bank. A bank from the built-in table is a [Known] string resource,
 * so its name follows the app locale; any other bank keeps the name exactly
 * as [Printed] on the card.
 */
sealed interface IssuerBank {
    data class Known(@StringRes val nameRes: Int) : IssuerBank

    data class Printed(val name: String) : IssuerBank
}

/**
 * Network implied by the number's IIN. Narrower than [schemeFor], which only
 * picks a length rule: a `60…` domestic debit number is not Discover and a
 * `50…` Maestro number is not Mastercard, so those report no network and
 * leave it to the printed logo.
 */
internal fun issuedNetwork(number: String): CardNetwork? {
    val prefix2 = number.take(2).toIntOrNull() ?: return null
    val prefix3 = number.take(3).toIntOrNull()
    val prefix4 = number.take(4).toIntOrNull()
    return when {
        prefix4 != null && prefix4 in 3528..3589 -> CardNetwork.JCB
        prefix2 == 62 || prefix2 == 81 -> CardNetwork.UNIONPAY
        number.startsWith("4") -> CardNetwork.VISA
        prefix2 in 51..55 || (prefix4 != null && prefix4 in 2221..2720) -> CardNetwork.MASTERCARD
        prefix2 == 34 || prefix2 == 37 -> CardNetwork.AMEX
        prefix2 == 36 || prefix2 == 38 || prefix2 == 39 || (prefix3 != null && prefix3 in 300..305) ->
            CardNetwork.DINERS
        prefix4 == 6011 || prefix2 == 65 || (prefix3 != null && prefix3 in 644..649) -> CardNetwork.DISCOVER
        else -> null
    }
}

/** The number's own network first, then any other logo printed on the card. */
fun cardNetworks(number: String, details: BankCardDetails?): List<CardNetwork> =
    (listOfNotNull(issuedNetwork(number)) + details?.printedNetworks.orEmpty().sortedBy { it.ordinal })
        .distinct()

/** Parses one OCR result. [today] bounds plausible expiry years. */
fun parseBankCardDetails(text: String, today: YearMonth = YearMonth.now()): BankCardDetails {
    if (text.isBlank()) return BankCardDetails()
    val readable = normalizeOcrDigits(text)
    return BankCardDetails(
        expiry = parseCardExpiry(readable, today),
        printedNetworks = parsePrintedNetworks(readable),
        issuer = parseIssuerBank(readable),
    )
}

/**
 * Combines several readings of one card: a value is kept when at least
 * [minVotes] readings agree on it. Ties go to the later expiry, since a card
 * that prints both dates puts "valid from" before "valid thru".
 */
fun mergeBankCardDetails(readings: List<BankCardDetails>, minVotes: Int): BankCardDetails {
    val expiry = readings.mapNotNull { it.expiry }
        .groupingBy { it }
        .eachCount()
        .filterValues { it >= minVotes }
        .entries
        .maxWithOrNull(compareBy({ it.value }, { YearMonth.of(it.key.year, it.key.month) }))
        ?.key
    val networks = readings.flatMap { it.printedNetworks }
        .groupingBy { it }
        .eachCount()
        .filterValues { it >= minVotes }
        .keys
    val issuer = readings.mapNotNull { it.issuer }
        .groupingBy { it }
        .eachCount()
        .filterValues { it >= minVotes }
        .entries
        .maxWithOrNull(compareBy({ it.value }, { it.key.rank() }))
        ?.key
    return BankCardDetails(expiry = expiry, printedNetworks = networks, issuer = issuer)
}

/** Ties prefer a table bank, then the longer printed name (a truncated read is shorter). */
private fun IssuerBank.rank(): Int = when (this) {
    is IssuerBank.Known -> Int.MAX_VALUE
    is IssuerBank.Printed -> name.length
}

/**
 * Live-scan merge: frame readings need [LIVE_DETAIL_VOTES] agreeing frames,
 * like the number. [lockPass] is the single Chinese OCR read taken when the
 * number locks; it counts as one more frame for the expiry, and its bank name
 * and logos are accepted alone because the Latin model cannot read Chinese
 * names or the 银联 logo at all.
 */
fun mergeLiveBankCardDetails(frames: List<BankCardDetails>, lockPass: BankCardDetails?): BankCardDetails {
    val voted = mergeBankCardDetails(frames + listOfNotNull(lockPass), LIVE_DETAIL_VOTES)
    return voted.copy(
        printedNetworks = voted.printedNetworks + lockPass?.printedNetworks.orEmpty(),
        issuer = voted.issuer ?: lockPass?.issuer,
    )
}

const val LIVE_DETAIL_VOTES = 2

// Digit slots tolerate the letters ML Kit emits for embossed digits.
private const val EXPIRY_DIGIT = "[0-9OoIlBS]"

/**
 * `MM/YY`, `MM/YYYY` and `YYYY/MM` — mainland Chinese cards print
 * `有效期 2024/12`. Only a slash separates: dashes also join issue dates
 * (`2019-08-15`) and card-number groups. The boolean marks the form that
 * prints the year before the slash.
 */
private val expiryPatterns = listOf(
    Regex(
        """(?<![0-9])($EXPIRY_DIGIT{2})\s?[/\\]\s?($EXPIRY_DIGIT{2}(?:$EXPIRY_DIGIT{2})?)(?![0-9A-Za-z])"""
    ) to false,
    Regex(
        """(?<![0-9])($EXPIRY_DIGIT{4})\s?[/\\]\s?($EXPIRY_DIGIT{2})(?![0-9A-Za-z])"""
    ) to true,
)

private val expiryLabel = Regex("""THRU|THROUGH|EXP|GOOD|VALID|有效|到期""", RegexOption.IGNORE_CASE)
private val startLabel = Regex("""FROM|SINCE|MEMBER|起""", RegexOption.IGNORE_CASE)

/** Characters before a date searched for the label that names it. */
private const val EXPIRY_LABEL_WINDOW = 24

/** Cards are issued for at most about ten years; older readings are noise. */
private const val EXPIRY_YEAR_RANGE = 15

private data class ExpiryMatch(val expiry: CardExpiry, val labelled: Boolean)

/**
 * The card's expiry. A date whose nearest preceding label is "valid from" /
 * "member since" is skipped; a date labelled "valid thru" / "有效期" wins over
 * an unlabelled one; among equals the latest date wins.
 */
internal fun parseCardExpiry(text: String, today: YearMonth = YearMonth.now()): CardExpiry? {
    val matches = mutableListOf<ExpiryMatch>()
    for (line in text.lines()) {
        for ((pattern, yearFirst) in expiryPatterns) {
            for (match in pattern.findAll(line)) {
                val first = match.groupValues[1].mapExpiryDigits() ?: continue
                val second = match.groupValues[2].mapExpiryDigits() ?: continue
                val yearText = if (yearFirst) first else second
                val month = (if (yearFirst) second else first).toIntOrNull() ?: continue
                if (month !in 1..12) continue
                val year = when (yearText.length) {
                    2 -> 2000 + yearText.toInt()
                    else -> yearText.toInt().takeIf { yearText.startsWith("20") } ?: continue
                }
                if (year !in (today.year - EXPIRY_YEAR_RANGE)..(today.year + EXPIRY_YEAR_RANGE)) continue
                val before = line.substring(maxOf(0, match.range.first - EXPIRY_LABEL_WINDOW), match.range.first)
                val expiryAt = expiryLabel.findAll(before).lastOrNull()?.range?.first ?: -1
                val startAt = startLabel.findAll(before).lastOrNull()?.range?.first ?: -1
                if (startAt > expiryAt) continue
                matches += ExpiryMatch(CardExpiry(month, year), labelled = expiryAt >= 0)
            }
        }
    }
    return matches
        .maxWithOrNull(compareBy({ it.labelled }, { YearMonth.of(it.expiry.year, it.expiry.month) }))
        ?.expiry
}

private fun String.mapExpiryDigits(): String? = buildString(length) {
    for (ch in this@mapExpiryDigits) {
        append(
            when (ch) {
                in '0'..'9' -> ch
                'O', 'o' -> '0'
                'I', 'l' -> '1'
                'B' -> '8'
                'S' -> '5'
                else -> return null
            }
        )
    }
}

private val networkPatterns = listOf(
    CardNetwork.UNIONPAY to Regex("""UNION\s?PAY|银联|銀聯""", RegexOption.IGNORE_CASE),
    CardNetwork.VISA to Regex("""(?<![A-Za-z])VISA(?![A-Za-z])""", RegexOption.IGNORE_CASE),
    CardNetwork.MASTERCARD to Regex("""MASTER\s?CARD""", RegexOption.IGNORE_CASE),
    CardNetwork.AMEX to Regex("""AMERICAN\s+EXPRESS|(?<![A-Za-z])AMEX(?![A-Za-z])""", RegexOption.IGNORE_CASE),
    // Case-sensitive: "jcb" inside other words is not the logo.
    CardNetwork.JCB to Regex("""(?<![A-Za-z])JCB(?![A-Za-z])"""),
    CardNetwork.DISCOVER to Regex("""(?<![A-Za-z])DISCOVER(?![A-Za-z])""", RegexOption.IGNORE_CASE),
    CardNetwork.DINERS to Regex("""DINERS\s*CLUB""", RegexOption.IGNORE_CASE),
)

internal fun parsePrintedNetworks(text: String): Set<CardNetwork> =
    networkPatterns.filter { (_, pattern) -> pattern.containsMatchIn(text) }.map { it.first }.toSet()

/**
 * A table bank: [nameRes] is the localized display name; [zh] and [en] are the
 * forms OCR may read off the card, which do not depend on the app locale.
 */
private class KnownBank(@StringRes nameRes: Int, val zh: List<String>, en: List<String>) {
    val bank = IssuerBank.Known(nameRes)
    val en = en.map { it.uppercase(Locale.ROOT) }
}

/**
 * Major issuers in mainland China and Hong Kong. Chinese patterns include the
 * traditional forms Hong Kong cards print; English patterns are matched on
 * upper-cased text with runs of whitespace collapsed.
 */
private val knownBanks = listOf(
    KnownBank(FoundationR.string.card_scan_bank_icbc, listOf("中国工商银行", "中國工商銀行", "工商银行", "工商銀行"),
        listOf("INDUSTRIAL AND COMMERCIAL BANK OF CHINA", "ICBC")),
    KnownBank(FoundationR.string.card_scan_bank_ccb, listOf("中国建设银行", "中國建設銀行", "建设银行", "建設銀行"),
        listOf("CHINA CONSTRUCTION BANK")),
    KnownBank(FoundationR.string.card_scan_bank_abc, listOf("中国农业银行", "中國農業銀行", "农业银行", "農業銀行"),
        listOf("AGRICULTURAL BANK OF CHINA")),
    KnownBank(FoundationR.string.card_scan_bank_boc, listOf("中国银行", "中國銀行"), listOf("BANK OF CHINA")),
    KnownBank(FoundationR.string.card_scan_bank_bocom, listOf("交通银行", "交通銀行"),
        listOf("BANK OF COMMUNICATIONS", "BANKCOMM")),
    KnownBank(FoundationR.string.card_scan_bank_cmb, listOf("招商银行", "招商銀行"), listOf("CHINA MERCHANTS BANK")),
    KnownBank(FoundationR.string.card_scan_bank_psbc, listOf("中国邮政储蓄银行", "中國郵政儲蓄銀行", "邮政储蓄银行", "邮储银行"),
        listOf("POSTAL SAVINGS BANK OF CHINA", "PSBC")),
    KnownBank(FoundationR.string.card_scan_bank_citic, listOf("中信银行", "中信銀行"), listOf("CITIC BANK")),
    KnownBank(FoundationR.string.card_scan_bank_ceb, listOf("光大银行", "光大銀行"), listOf("EVERBRIGHT BANK")),
    KnownBank(FoundationR.string.card_scan_bank_hxb, listOf("华夏银行", "華夏銀行"), listOf("HUA XIA BANK", "HUAXIA BANK")),
    KnownBank(FoundationR.string.card_scan_bank_cmbc, listOf("民生银行", "民生銀行"), listOf("MINSHENG BANK")),
    KnownBank(FoundationR.string.card_scan_bank_cgb, listOf("广发银行", "廣發銀行"), listOf("GUANGFA BANK")),
    KnownBank(FoundationR.string.card_scan_bank_pab, listOf("平安银行", "平安銀行"), listOf("PING AN BANK", "PINGAN BANK")),
    KnownBank(FoundationR.string.card_scan_bank_cib, listOf("兴业银行", "興業銀行"), listOf("INDUSTRIAL BANK")),
    KnownBank(FoundationR.string.card_scan_bank_spdb, listOf("浦发银行", "浦東發展銀行", "浦东发展银行"),
        listOf("SHANGHAI PUDONG DEVELOPMENT BANK", "SPD BANK")),
    KnownBank(FoundationR.string.card_scan_bank_bob, listOf("北京银行", "北京銀行"), listOf("BANK OF BEIJING")),
    KnownBank(FoundationR.string.card_scan_bank_bosc, listOf("上海银行", "上海銀行"), listOf("BANK OF SHANGHAI")),
    KnownBank(FoundationR.string.card_scan_bank_jsb, listOf("江苏银行", "江蘇銀行"), listOf("BANK OF JIANGSU")),
    KnownBank(FoundationR.string.card_scan_bank_nbcb, listOf("宁波银行", "寧波銀行"), listOf("BANK OF NINGBO")),
    KnownBank(FoundationR.string.card_scan_bank_czb, listOf("浙商银行", "浙商銀行"), listOf("ZHESHANG BANK")),
    KnownBank(FoundationR.string.card_scan_bank_cbhb, listOf("渤海银行", "渤海銀行"), listOf("BOHAI BANK")),
    KnownBank(FoundationR.string.card_scan_bank_hfb, listOf("恒丰银行", "恒豐銀行", "恆豐銀行"), listOf("HENGFENG BANK")),
    KnownBank(FoundationR.string.card_scan_bank_hsbc, listOf("汇丰", "滙豐", "匯豐"), listOf("HSBC")),
    KnownBank(FoundationR.string.card_scan_bank_scb, listOf("渣打"), listOf("STANDARD CHARTERED")),
    KnownBank(FoundationR.string.card_scan_bank_citi, listOf("花旗"), listOf("CITIBANK")),
)

/** Any other "<name>银行" printed on one line; capped so a slogan is not taken for a name. */
private val genericChineseBank = Regex("""[\u4e00-\u9fa5]{2,8}(?:银行|銀行)""")

/**
 * The issuing bank. Known names win, and among them the longest match, so
 * "AGRICULTURAL BANK OF CHINA" is not read as its suffix "BANK OF CHINA".
 * Otherwise a Chinese "…银行" line is taken as printed.
 */
internal fun parseIssuerBank(text: String): IssuerBank? {
    val cjk = text.filterNot(Char::isWhitespace)
    val latin = text.uppercase(Locale.ROOT).replace(Regex("""\s+"""), " ")
    val known = knownBanks.flatMap { known ->
        known.zh.filter { it in cjk }.map { known.bank to it.length * 2 } +
            known.en.filter { latin.containsWord(it) }.map { known.bank to it.length }
    }.maxByOrNull { it.second }?.first
    if (known != null) return known
    return text.lines()
        .firstNotNullOfOrNull { line -> genericChineseBank.find(line.filterNot(Char::isWhitespace))?.value }
        ?.let(IssuerBank::Printed)
}

/** Whole-word containment, so "ICBC" does not match inside a longer token. */
private fun String.containsWord(word: String): Boolean =
    Regex("""(?<![A-Z0-9])${Regex.escape(word)}(?![A-Z0-9])""").containsMatchIn(this)
