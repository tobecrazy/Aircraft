package com.young.nfctools.tag

import com.young.foundation.R as FoundationR

import androidx.annotation.StringRes
import androidx.appcompat.app.AppCompatDelegate
import com.young.nfctools.R
import java.util.Locale

/**
 * Text language codes the writer can put on a tag. These are the same four languages the host
 * app offers in its language setting; the module cannot read :app's list, so they are mirrored
 * here and must stay in sync with it.
 */
internal data class TagLanguage(val code: String, @StringRes val labelRes: Int)

internal val TAG_LANGUAGES = listOf(
    TagLanguage("zh-CN", FoundationR.string.nfc_tag_language_zh_cn),
    TagLanguage("zh-TW", FoundationR.string.nfc_tag_language_zh_tw),
    TagLanguage("zh-HK", FoundationR.string.nfc_tag_language_zh_hk),
    TagLanguage("en", FoundationR.string.nfc_tag_language_en)
)

/**
 * The app locale as an NDEF language code. Unknown languages fall back to English, because
 * that is what the app itself displays when no matching resources exist.
 */
internal fun defaultTagLanguage(locale: Locale = Locale.getDefault()): String {
    if (locale.language == "en") return "en"
    if (locale.language == "zh") {
        return when (locale.country) {
            "TW" -> "zh-TW"
            "HK", "MO" -> "zh-HK"
            // A script-only locale (e.g. zh-Hant) still means traditional characters.
            else -> if (locale.script.equals("Hant", ignoreCase = true)) "zh-TW" else "zh-CN"
        }
    }
    return "en"
}

/**
 * Resolves the language for a new draft from the host app's own language setting. The settings
 * screen stores a per-app locale (empty when the user follows the system), so the tag starts in
 * the language the app is displayed in rather than whatever the JVM default happens to be.
 */
internal fun tagLanguageFor(
    appLocaleTags: String,
    systemLocale: Locale = Locale.getDefault()
): String {
    val firstTag = appLocaleTags.substringBefore(',')
    return defaultTagLanguage(if (firstTag.isBlank()) systemLocale else Locale.forLanguageTag(firstTag))
}

/** Reads the app locale the same way the app's language screen does. */
internal fun currentTagLanguage(): String =
    tagLanguageFor(AppCompatDelegate.getApplicationLocales().toLanguageTags())
