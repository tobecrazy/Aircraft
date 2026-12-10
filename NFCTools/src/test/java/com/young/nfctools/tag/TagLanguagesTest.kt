package com.young.nfctools.tag

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class TagLanguagesTest {

    @Test
    fun englishLocaleSelectsEnglish() {
        assertEquals("en", defaultTagLanguage(Locale.US))
        assertEquals("en", defaultTagLanguage(Locale.UK))
    }

    @Test
    fun chineseLocalesSelectTheirRegion() {
        assertEquals("zh-CN", defaultTagLanguage(Locale.SIMPLIFIED_CHINESE))
        assertEquals("zh-TW", defaultTagLanguage(Locale.TAIWAN))
        assertEquals("zh-HK", defaultTagLanguage(Locale("zh", "HK")))
        assertEquals("zh-HK", defaultTagLanguage(Locale("zh", "MO")))
    }

    @Test
    fun otherLocalesFallBackToEnglish() {
        assertEquals("en", defaultTagLanguage(Locale.FRANCE))
        assertEquals("en", defaultTagLanguage(Locale.JAPAN))
    }

    @Test
    fun scriptOnlyTraditionalChineseSelectsTaiwan() {
        assertEquals("zh-TW", defaultTagLanguage(Locale.forLanguageTag("zh-Hant")))
        assertEquals("zh-CN", defaultTagLanguage(Locale.forLanguageTag("zh-Hans")))
    }

    @Test
    fun appLanguageBeatsTheSystemLanguage() {
        assertEquals("zh-TW", tagLanguageFor("zh-TW", Locale.US))
        assertEquals("en", tagLanguageFor("en", Locale.SIMPLIFIED_CHINESE))
    }

    @Test
    fun followingTheSystemUsesTheSystemLanguage() {
        assertEquals("en", tagLanguageFor("", Locale.US))
        assertEquals("zh-HK", tagLanguageFor("", Locale("zh", "HK")))
    }

    @Test
    fun aMultiLocaleListUsesItsFirstTag() {
        assertEquals("zh-CN", tagLanguageFor("zh-CN,en", Locale.US))
    }

    @Test
    fun unsupportedAppLanguageFallsBackToEnglish() {
        assertEquals("en", tagLanguageFor("fr-FR", Locale.US))
    }
}
