package com.young.gomoku.game

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Stone

const val GOMOKU_MAX_RECORDS = 30

data class GomokuSettings(
    val difficulty: Difficulty = Difficulty.NORMAL,
    val ruleProfile: RuleProfile = RuleProfile.FREESTYLE,
    val humanStone: Stone = Stone.BLACK,
    val slowMoveAlertEnabled: Boolean = true,
    val undoDisabled: Boolean = false,
    val useLocalModel: Boolean = false,
)

data class GomokuRecord(
    val timestampMs: Long,
    val difficulty: Difficulty,
    val ruleProfile: RuleProfile,
    val humanStone: Stone,
    val result: GameResult,
    val moveCount: Int,
    val undoCount: Int,
    val durationMs: Long,
    val humanThinkingMs: Long,
    val aiThinkingMs: Long,
    val pointsDelta: Int,
    val totalPointsAfter: Int,
)

interface GomokuStore {
    fun loadPoints(): Int
    fun savePoints(points: Int)
    fun loadSettings(): GomokuSettings
    fun saveSettings(settings: GomokuSettings)
    fun loadRecords(): List<GomokuRecord>
    fun appendRecord(record: GomokuRecord)
}

class PrefsGomokuStore(context: Context) : GomokuStore {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val gson = Gson()

    override fun loadPoints(): Int = prefs.getInt(KEY_POINTS, 0).coerceAtLeast(0)

    override fun savePoints(points: Int) {
        prefs.edit().putInt(KEY_POINTS, points.coerceAtLeast(0)).apply()
    }

    override fun loadSettings(): GomokuSettings {
        val difficulty = runCatching { Difficulty.valueOf(prefs.getString(KEY_DIFFICULTY, null) ?: "") }
            .getOrDefault(Difficulty.NORMAL)
        val rule = runCatching { RuleProfile.valueOf(prefs.getString(KEY_RULE, null) ?: "") }
            .getOrDefault(RuleProfile.FREESTYLE)
        val human = Stone.fromValue(prefs.getInt(KEY_HUMAN_STONE, Stone.BLACK.value))
            .let { if (it == Stone.EMPTY) Stone.BLACK else it }
        return GomokuSettings(
            difficulty = difficulty,
            ruleProfile = rule,
            humanStone = human,
            slowMoveAlertEnabled = prefs.getBoolean(KEY_SLOW_ALERT, true),
            undoDisabled = prefs.getBoolean(KEY_UNDO_DISABLED, false),
            useLocalModel = prefs.getBoolean(KEY_USE_LOCAL_MODEL, false),
        )
    }

    override fun saveSettings(settings: GomokuSettings) {
        prefs.edit()
            .putString(KEY_DIFFICULTY, settings.difficulty.name)
            .putString(KEY_RULE, settings.ruleProfile.name)
            .putInt(KEY_HUMAN_STONE, settings.humanStone.value)
            .putBoolean(KEY_SLOW_ALERT, settings.slowMoveAlertEnabled)
            .putBoolean(KEY_UNDO_DISABLED, settings.undoDisabled)
            .putBoolean(KEY_USE_LOCAL_MODEL, settings.useLocalModel)
            .apply()
    }

    override fun loadRecords(): List<GomokuRecord> {
        val json = prefs.getString(KEY_RECORDS, null) ?: return emptyList()
        val raw = runCatching {
            val type = object : TypeToken<List<GomokuRecord?>>() {}.type
            gson.fromJson<List<GomokuRecord?>>(json, type)
        }.getOrNull() ?: return emptyList()
        val cleaned = raw.filterNotNull().filter(::isValidRecord).takeLast(GOMOKU_MAX_RECORDS)
        if (cleaned.size != raw.size) {
            prefs.edit().putString(KEY_RECORDS, gson.toJson(cleaned)).apply()
        }
        return cleaned
    }

    @Suppress("SENSELESS_COMPARISON")
    private fun isValidRecord(record: GomokuRecord): Boolean =
        record.difficulty != null &&
            record.ruleProfile != null &&
            record.humanStone != null &&
            record.humanStone != Stone.EMPTY &&
            record.result != null

    override fun appendRecord(record: GomokuRecord) {
        val records = (loadRecords() + record).takeLast(GOMOKU_MAX_RECORDS)
        prefs.edit().putString(KEY_RECORDS, gson.toJson(records)).apply()
    }

    companion object {
        const val PREFS_NAME = "gomoku_prefs"
        private const val KEY_POINTS = "points"
        private const val KEY_DIFFICULTY = "difficulty"
        private const val KEY_RULE = "rule_profile"
        private const val KEY_HUMAN_STONE = "human_stone"
        private const val KEY_SLOW_ALERT = "slow_move_alert"
        private const val KEY_UNDO_DISABLED = "undo_disabled"
        private const val KEY_USE_LOCAL_MODEL = "use_local_model"
        private const val KEY_RECORDS = "records"
    }
}
