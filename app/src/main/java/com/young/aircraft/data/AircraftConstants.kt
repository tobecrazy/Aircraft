package com.young.aircraft.data

import java.util.Locale

/**
 * Create by young on 05/01/2026
 **/
object AircraftConstants {

    object IntentExtras {
        const val START_LEVEL = "start_level"
        const val JET_PLANE_RES = "jet_plane_res"
        const val JET_PLANE_INDEX = "jet_plane_index"
        const val TOTAL_KILLS = "total_kills"
        const val GAME_MODE = "game_mode"
    }

    object Urls {
        const val PROFILE_IMAGE = "https://images.cnblogs.com/cnblogs_com/tobecrazy/432338/o_250810143405_Card.png"
        const val EXAMPLE_IMAGE_PNG = "https://images.cnblogs.com/cnblogs_com/tobecrazy/2504287/o_260505005950_ChatGPT%20Image%20May%204,%202026,%2009_28_05%20PM.png"
        const val EXAMPLE_IMAGE_GIF = "https://images.cnblogs.com/cnblogs_com/tobecrazy/2505855/o_260513081240_789.gif"
        const val EXAMPLE_IMAGE_SVG = "https://github.com/tobecrazy/Aircraft/blob/main/class_diagram.svg?raw=1"
        const val EXAMPLE_LINK = "https://www.cnblogs.com/tobecrazy"
        const val CONTACT_US_QR_CODE = "https://images.cnblogs.com/cnblogs_com/tobecrazy/432338/o_250810143315_qrcode_123.jpg"
    }

    object PrivacyPolicy {
        const val ASSET_ZH = "privacy_policy.html"
        const val ASSET_ZH_HANT = "privacy_policy_zh_hant.html"
        const val ASSET_EN = "privacy_policy_en.html"
        const val ASSET_PREFIX = "file:///android_asset/"
        const val LANG_ZH = "zh"
        val ALL_ASSETS = listOf(ASSET_ZH, ASSET_ZH_HANT, ASSET_EN)
        private val TRADITIONAL_REGIONS = setOf("TW", "HK", "MO")

        /**
         * Bump whenever the policy text changes meaningfully. A stored acceptance older than
         * this re-runs the consent screen at next launch.
         */
        const val POLICY_VERSION = 1

        /**
         * zh-TW / zh-HK / zh-MO (and any explicit zh-Hant tag) read the Traditional asset;
         * plain zh and zh-Hans read the Simplified one; every other language reads English.
         */
        fun assetFor(locale: Locale): String = when {
            locale.language != LANG_ZH -> ASSET_EN
            locale.script == "Hant" ||
                locale.country.uppercase(Locale.ROOT) in TRADITIONAL_REGIONS -> ASSET_ZH_HANT

            else -> ASSET_ZH
        }

        /** Reverse lookup for a loaded asset URL; anything unknown falls back to English. */
        fun assetFromUrl(url: String): String =
            ALL_ASSETS.firstOrNull { url.substringAfterLast('/') == it } ?: ASSET_EN
    }

    object HudLabels {
        const val MISSION = "MISSION"
        const val TIME = "TIME"
        const val HULL = "HULL"
        const val BOSS = "BOSS"
    }

    object HudColors {
        const val PANEL_DARK = "#260D1A17"
        const val PANEL_TIMER = "#2612201D"
        const val PANEL_BOSS = "#26101814"
        const val STROKE_GREEN = "#4D00FF88"
        const val LABEL_GREEN = "#8C8FFFC0"
        const val VALUE_LIGHT = "#D8F7E9"
        const val EMPHASIS_GREEN = "#9BFFCB"
        const val PROGRESS_BAR_BG = "#26FFFFFF"
        const val HEALTH_LOW = "#1BD772"
        const val HEALTH_MID = "#38EC8B"
        const val HEALTH_HIGH = "#7DFFBB"
        const val TIME_CRITICAL = "#4BFF9E"
        const val TIME_WARNING = "#7DFFBB"
        const val TIME_NORMAL = "#D9FFEC"
        const val HULL_LOW = "#59FFAB"
        const val HULL_MID = "#8DFFC6"
        const val SCORE_VALUE = "#D8F7E9"
        const val BOSS_BAR = "#FF5252"
    }
}
