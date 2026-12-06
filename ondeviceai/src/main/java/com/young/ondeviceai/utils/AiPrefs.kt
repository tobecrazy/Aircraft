package com.young.ondeviceai.utils

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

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

    fun getTheme(): String = prefs.getString(KEY_THEME, THEME_GREEN)
        ?.takeIf { it in THEME_IDS }
        ?: THEME_GREEN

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
        const val PREFS_NAME = "aircraft_prefs"
        const val KEY_THEME = "theme"
        const val THEME_GREEN = "green"
        const val THEME_BLUE = "blue"
        const val THEME_PURPLE = "purple"
        const val THEME_YELLOW = "yellow"
        const val THEME_RED = "red"
        const val THEME_DYNAMIC = "dynamic"

        val THEME_IDS = setOf(THEME_GREEN, THEME_BLUE, THEME_PURPLE, THEME_YELLOW, THEME_RED, THEME_DYNAMIC)

        const val KEY_DEVELOPER_OPTIONS_UNLOCKED = "developer_options_unlocked"

        // Host-compatible keys: the model the scanner chose.
        const val KEY_CARD_AI_MODEL = "card_ai_selected_model"
        // Local chat page's own model choice; see getSelectedChatAiModel.
        const val KEY_CHAT_AI_MODEL = "ondeviceai_chat_model"
        // Model file versions that failed to load on every backend.
        const val KEY_CARD_AI_UNLOADABLE = "card_ai_unloadable_models"
        // SHA-256 computed for installed model file versions, keyed by loadKey.
        const val KEY_CARD_AI_DIGESTS = "card_ai_model_digests"
        // Local chat page: sampling settings JSON and saved conversations JSON.
        const val KEY_CHAT_CONFIG = "ondeviceai_chat_config"
        const val KEY_CHAT_HISTORY = "ondeviceai_chat_history"
    }
}