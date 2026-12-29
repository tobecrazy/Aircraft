package com.young.aircraft.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import com.young.aircraft.utils.CrashReporter
import java.io.File
import java.util.UUID
import com.young.foundation.ui.theme.AIRCRAFT_PREFS_NAME
import com.young.foundation.ui.theme.AIRCRAFT_THEME_KEY
import com.young.foundation.ui.theme.AircraftThemeIds
import com.young.foundation.ui.theme.readAircraftTheme

class SettingsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val legacyPrefs: SharedPreferences =
        PreferenceManager.getDefaultSharedPreferences(appContext)

    init {
        migrateLegacySettingsIfNeeded()
    }

    fun getTheme(): String = readAircraftTheme(prefs)

    fun setTheme(theme: String) {
        require(theme in THEME_IDS) { "unknown theme: $theme" }
        prefs.edit { putString(KEY_THEME, theme) }
    }

    fun getDifficulty(): GameDifficulty {
        return GameDifficulty.fromPersistedValue(prefs.getString(KEY_DIFFICULTY, GameDifficulty.NORMAL.persistedValue))
    }

    fun setDifficulty(difficulty: GameDifficulty) {
        prefs.edit { putString(KEY_DIFFICULTY, difficulty.persistedValue) }
    }

    fun isBackgroundSoundEnabled(): Boolean = prefs.getBoolean(KEY_BACKGROUND_SOUND, true)

    fun setBackgroundSoundEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_BACKGROUND_SOUND, enabled) }
    }

    fun isCombatSoundEnabled(): Boolean = prefs.getBoolean(KEY_COMBAT_SOUND, true)

    fun setCombatSoundEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_COMBAT_SOUND, enabled) }
    }

    fun getBgmFormat(): String =
        prefs.getString(KEY_BGM_FORMAT, BGM_FORMAT_MP3) ?: BGM_FORMAT_MP3

    fun setBgmFormat(value: String) {
        val normalized = if (value == BGM_FORMAT_OGG) BGM_FORMAT_OGG else BGM_FORMAT_MP3
        prefs.edit { putString(KEY_BGM_FORMAT, normalized) }
    }

    fun isHitShakeEffectEnabled(): Boolean = prefs.getBoolean(KEY_HIT_SHAKE_EFFECT, true)

    fun setHitShakeEffectEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_HIT_SHAKE_EFFECT, enabled) }
    }

    fun isStoryEnabled(): Boolean = prefs.getBoolean(KEY_STORY_ENABLED, true)

    fun setStoryEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_STORY_ENABLED, enabled) }
    }

    fun isInvincibleModeEnabled(): Boolean = prefs.getBoolean(KEY_INVINCIBLE_MODE, false)

    fun setInvincibleModeEnabled(enabled: Boolean) {
        prefs.edit { putBoolean(KEY_INVINCIBLE_MODE, enabled) }
    }

    fun isDeveloperOptionsUnlocked(): Boolean =
        prefs.getBoolean(KEY_DEVELOPER_OPTIONS_UNLOCKED, false)

    fun setDeveloperOptionsUnlocked(unlocked: Boolean) {
        prefs.edit { putBoolean(KEY_DEVELOPER_OPTIONS_UNLOCKED, unlocked) }
    }

    fun acceptedPolicyVersion(): Int = prefs.getInt(KEY_POLICY_ACCEPTED_VERSION, 0)

    /** True only when the stored acceptance covers the policy text currently shipped. */
    fun isPrivacyPolicyAccepted(): Boolean =
        acceptedPolicyVersion() >= AircraftConstants.PrivacyPolicy.POLICY_VERSION

    fun setPrivacyPolicyAccepted(accepted: Boolean) {
        prefs.edit {
            if (accepted) {
                putInt(KEY_POLICY_ACCEPTED_VERSION, AircraftConstants.PrivacyPolicy.POLICY_VERSION)
            } else {
                remove(KEY_POLICY_ACCEPTED_VERSION)
            }
        }
    }

    fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)

    fun setOnboardingCompleted(completed: Boolean) {
        prefs.edit { putBoolean(KEY_ONBOARDING_COMPLETED, completed) }
    }

    fun isTutorialVideoShown(): Boolean = prefs.getBoolean(KEY_TUTORIAL_VIDEO_SHOWN, false)

    fun setTutorialVideoShown(shown: Boolean) {
        prefs.edit { putBoolean(KEY_TUTORIAL_VIDEO_SHOWN, shown) }
    }

    fun isPuzzleGuideCompleted(): Boolean = prefs.getBoolean(KEY_PUZZLE_GUIDE_COMPLETED, false)

    fun setPuzzleGuideCompleted(completed: Boolean) {
        prefs.edit { putBoolean(KEY_PUZZLE_GUIDE_COMPLETED, completed) }
    }

    fun getOrCreateInstallId(): String {
        prefs.getString(KEY_INSTALL_ID, null)?.let { return it }
        val generatedId = UUID.randomUUID().toString()
        prefs.edit { putString(KEY_INSTALL_ID, generatedId) }
        return generatedId
    }

    fun clearCachedGameData() {
        appContext.getSharedPreferences(PUZZLE_IMAGE_CACHE_PREFS, Context.MODE_PRIVATE)
            .edit {
                clear()
            }

        appContext.cacheDir.listFiles()?.forEach { file ->
            runCatching { file.deleteRecursively() }
                .onFailure { CrashReporter.record(it, "settings_step" to "delete_cache_file") }
        }
    }

    fun getCachedGameDataSizeBytes(): Long {
        return appContext.cacheDir.sizeInBytes() + databaseFilesSizeBytes()
    }

    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs.unregisterOnSharedPreferenceChangeListener(listener)
    }

    private fun migrateLegacySettingsIfNeeded() {
        if (prefs.getBoolean(KEY_LEGACY_SETTINGS_MIGRATED, false)) {
            return
        }

        prefs.edit {
            if (!prefs.contains(KEY_DIFFICULTY) && legacyPrefs.contains(KEY_DIFFICULTY)) {
                putString(
                    KEY_DIFFICULTY,
                    legacyPrefs.getString(KEY_DIFFICULTY, GameDifficulty.NORMAL.persistedValue)
                )
            }
            if (!prefs.contains(KEY_BACKGROUND_SOUND) && legacyPrefs.contains(KEY_BACKGROUND_SOUND)) {
                putBoolean(KEY_BACKGROUND_SOUND, legacyPrefs.getBoolean(KEY_BACKGROUND_SOUND, true))
            }
            if (!prefs.contains(KEY_COMBAT_SOUND) && legacyPrefs.contains(KEY_COMBAT_SOUND)) {
                putBoolean(KEY_COMBAT_SOUND, legacyPrefs.getBoolean(KEY_COMBAT_SOUND, true))
            }
            if (!prefs.contains(KEY_HIT_SHAKE_EFFECT) && legacyPrefs.contains(KEY_HIT_SHAKE_EFFECT)) {
                putBoolean(KEY_HIT_SHAKE_EFFECT, legacyPrefs.getBoolean(KEY_HIT_SHAKE_EFFECT, true))
            }
            if (!prefs.contains(KEY_INVINCIBLE_MODE) && legacyPrefs.contains(KEY_INVINCIBLE_MODE)) {
                putBoolean(KEY_INVINCIBLE_MODE, legacyPrefs.getBoolean(KEY_INVINCIBLE_MODE, false))
            }
            putBoolean(KEY_LEGACY_SETTINGS_MIGRATED, true)
        }
    }

    private fun databaseFilesSizeBytes(): Long {
        return listOf(
            appContext.getDatabasePath(DATABASE_NAME),
            appContext.getDatabasePath("$DATABASE_NAME-wal"),
            appContext.getDatabasePath("$DATABASE_NAME-shm")
        ).sumOf { it.sizeInBytes() }
    }

    private fun File.sizeInBytes(): Long {
        if (!exists()) return 0L
        if (isFile) return length()
        return listFiles()?.sumOf { it.sizeInBytes() } ?: 0L
    }

    companion object {
        const val PREFS_NAME = AIRCRAFT_PREFS_NAME
        const val KEY_THEME = AIRCRAFT_THEME_KEY
        const val THEME_GREEN = AircraftThemeIds.GREEN
        const val THEME_BLUE = AircraftThemeIds.BLUE
        const val THEME_PURPLE = AircraftThemeIds.PURPLE
        const val THEME_YELLOW = AircraftThemeIds.YELLOW
        const val THEME_RED = AircraftThemeIds.RED
        const val THEME_DYNAMIC = AircraftThemeIds.DYNAMIC

        /** Every selectable accent; getTheme/setTheme validate against this one list. */
        val THEME_IDS = AircraftThemeIds.ALL
        const val KEY_DIFFICULTY = "difficulty"
        const val KEY_BACKGROUND_SOUND = "background_sound"
        const val KEY_COMBAT_SOUND = "combat_sound"
        const val KEY_BGM_FORMAT = "bgm_format"
        const val BGM_FORMAT_MP3 = "mp3"
        const val BGM_FORMAT_OGG = "ogg"
        const val KEY_HIT_SHAKE_EFFECT = "hit_shake_effect"
        const val KEY_STORY_ENABLED = "story_enabled"
        const val KEY_INVINCIBLE_MODE = "invincible_mode"
        const val KEY_DEVELOPER_OPTIONS_UNLOCKED = "developer_options_unlocked"
        const val KEY_POLICY_ACCEPTED_VERSION = "privacy_policy_accepted_version"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        const val KEY_TUTORIAL_VIDEO_SHOWN = "tutorial_video_shown"
        const val KEY_PUZZLE_GUIDE_COMPLETED = "puzzle_guide_completed"
        const val KEY_INSTALL_ID = "install_id"
        private const val PUZZLE_IMAGE_CACHE_PREFS = "puzzle_image_cache"
        private const val DATABASE_NAME = "aircraft_game.db"
        private const val KEY_LEGACY_SETTINGS_MIGRATED = "legacy_settings_migrated"
    }
}
