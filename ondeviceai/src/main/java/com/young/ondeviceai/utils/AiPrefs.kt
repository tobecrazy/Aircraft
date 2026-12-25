package com.young.ondeviceai.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.young.foundation.ui.theme.AIRCRAFT_PREFS_NAME
import com.young.foundation.ui.theme.AIRCRAFT_THEME_KEY
import com.young.foundation.ui.theme.AircraftThemeIds
import com.young.foundation.ui.theme.readAircraftTheme

/**
 * Prefs accessor for the on-device AI feature. Reads and writes the same
 * `aircraft_prefs` file and keys used before the extraction, so existing
 * model selections, failure records and the developer unlock survive with no
 * migration. Key names mirror the host's SettingsRepository/DevPrefs and are
 * intentionally duplicated because this module cannot depend on them.
 */
class AiPrefs(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getTheme(): String = readAircraftTheme(prefs)

    fun isDeveloperOptionsUnlocked(): Boolean =
        prefs.getBoolean(KEY_DEVELOPER_OPTIONS_UNLOCKED, false)

    fun setDeveloperOptionsUnlocked(unlocked: Boolean) {
        prefs.edit { putBoolean(KEY_DEVELOPER_OPTIONS_UNLOCKED, unlocked) }
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    /** File name of the model the scanner uses, or null for automatic order. */
    fun getSelectedCardAiModel(): String? = prefs.getString(KEY_CARD_AI_MODEL, null)

    fun setSelectedCardAiModel(fileName: String?) {
        prefs.edit { if (fileName == null) remove(KEY_CARD_AI_MODEL) else putString(KEY_CARD_AI_MODEL, fileName) }
    }

    /**
     * The model the chat page loads. Kept apart from the scanner's choice: a
     * text-only model can chat and call tools but cannot read a card, so the two
     * screens must be able to pick different files.
     */
    fun getSelectedChatAiModel(): String? = prefs.getString(KEY_CHAT_AI_MODEL, null)

    fun setSelectedChatAiModel(fileName: String?) {
        prefs.edit { if (fileName == null) remove(KEY_CHAT_AI_MODEL) else putString(KEY_CHAT_AI_MODEL, fileName) }
    }

    /** Model file versions no backend could load, as written by [setUnloadableCardAiModels]. */
    fun getUnloadableCardAiModels(): Set<String> =
        prefs.getStringSet(KEY_CARD_AI_UNLOADABLE, null)?.toSet().orEmpty()

    fun setUnloadableCardAiModels(entries: Set<String>) {
        prefs.edit {
            if (entries.isEmpty()) remove(KEY_CARD_AI_UNLOADABLE) else putStringSet(KEY_CARD_AI_UNLOADABLE, entries)
        }
    }

    /** SHA-256 digests already computed for model file versions, each `"loadKey|digest"`. */
    fun getCardAiModelDigests(): Set<String> =
        prefs.getStringSet(KEY_CARD_AI_DIGESTS, null)?.toSet().orEmpty()

    fun setCardAiModelDigests(entries: Set<String>) {
        prefs.edit {
            if (entries.isEmpty()) remove(KEY_CARD_AI_DIGESTS) else putStringSet(KEY_CARD_AI_DIGESTS, entries)
        }
    }

    /** The pinned build each kept partial download belongs to, each `"fileName|sha256"`. */
    fun getCardAiPartialBuilds(): Set<String> =
        prefs.getStringSet(KEY_CARD_AI_PARTIAL_BUILDS, null)?.toSet().orEmpty()

    fun setCardAiPartialBuilds(entries: Set<String>) {
        prefs.edit {
            if (entries.isEmpty()) remove(KEY_CARD_AI_PARTIAL_BUILDS) else putStringSet(KEY_CARD_AI_PARTIAL_BUILDS, entries)
        }
    }

    /** JSON of the chat sampling settings, or null for the defaults. */
    fun getChatConfig(): String? = prefs.getString(KEY_CHAT_CONFIG, null)

    fun setChatConfig(json: String?) {
        prefs.edit { if (json == null) remove(KEY_CHAT_CONFIG) else putString(KEY_CHAT_CONFIG, json) }
    }

    /** JSON array of the saved chat conversations, or null when empty. */
    fun getChatHistory(): String? = prefs.getString(KEY_CHAT_HISTORY, null)

    fun setChatHistory(json: String?) {
        prefs.edit { if (json == null) remove(KEY_CHAT_HISTORY) else putString(KEY_CHAT_HISTORY, json) }
    }

    companion object {
        // Mirrors SettingsRepository/DevPrefs.
        const val PREFS_NAME = AIRCRAFT_PREFS_NAME
        const val KEY_THEME = AIRCRAFT_THEME_KEY
        const val THEME_GREEN = AircraftThemeIds.GREEN
        const val THEME_BLUE = AircraftThemeIds.BLUE
        const val THEME_PURPLE = AircraftThemeIds.PURPLE
        const val THEME_YELLOW = AircraftThemeIds.YELLOW
        const val THEME_RED = AircraftThemeIds.RED
        const val THEME_DYNAMIC = AircraftThemeIds.DYNAMIC

        val THEME_IDS = AircraftThemeIds.ALL

        const val KEY_DEVELOPER_OPTIONS_UNLOCKED = "developer_options_unlocked"

        // Host-compatible keys: the model the scanner chose.
        const val KEY_CARD_AI_MODEL = "card_ai_selected_model"
        // Local chat page's own model choice; see getSelectedChatAiModel.
        const val KEY_CHAT_AI_MODEL = "ondeviceai_chat_model"
        // Model file versions that failed to load on every backend.
        const val KEY_CARD_AI_UNLOADABLE = "card_ai_unloadable_models"
        // SHA-256 computed for installed model file versions, keyed by loadKey.
        const val KEY_CARD_AI_DIGESTS = "card_ai_model_digests"
        // The pinned build (SHA-256) each kept partial download was started for.
        const val KEY_CARD_AI_PARTIAL_BUILDS = "card_ai_partial_builds"
        // Local chat page: sampling settings JSON and saved conversations JSON.
        const val KEY_CHAT_CONFIG = "ondeviceai_chat_config"
        const val KEY_CHAT_HISTORY = "ondeviceai_chat_history"
    }
}