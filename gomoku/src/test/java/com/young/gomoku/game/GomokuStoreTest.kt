package com.young.gomoku.game

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Stone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GomokuStoreTest {

    private lateinit var application: Application
    private lateinit var store: PrefsGomokuStore

    @Before
    fun setUp() {
        application = ApplicationProvider.getApplicationContext()
        application.getSharedPreferences(PrefsGomokuStore.PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        store = PrefsGomokuStore(application)
    }

    @Test
    fun defaultsMatchPlan() {
        assertEquals(0, store.loadPoints())
        assertEquals(
            GomokuSettings(
                difficulty = Difficulty.NORMAL,
                ruleProfile = RuleProfile.FREESTYLE,
                humanStone = Stone.BLACK,
                slowMoveAlertEnabled = true,
            ),
            store.loadSettings(),
        )
        assertTrue(store.loadRecords().isEmpty())
    }

    @Test
    fun settingsAndPointsRoundTrip() {
        val settings = GomokuSettings(
            difficulty = Difficulty.HARD,
            ruleProfile = RuleProfile.RENJU,
            humanStone = Stone.WHITE,
            slowMoveAlertEnabled = false,
        )
        store.saveSettings(settings)
        store.savePoints(37)
        assertEquals(settings, store.loadSettings())
        store.saveSettings(settings.copy(undoDisabled = true))
        assertTrue(store.loadSettings().undoDisabled)
        store.saveSettings(settings.copy(useLocalModel = true))
        assertTrue(store.loadSettings().useLocalModel)
        assertEquals(37, store.loadPoints())

        store.savePoints(-5)
        assertEquals(0, store.loadPoints())
    }

    @Test
    fun corruptSettingsFallBackToDefaults() {
        val prefs = application.getSharedPreferences(PrefsGomokuStore.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString("difficulty", "IMPOSSIBLE")
            .putString("rule_profile", "BROKEN")
            .putInt("human_stone", 0)
            .commit()
        val loaded = store.loadSettings()
        assertEquals(Difficulty.NORMAL, loaded.difficulty)
        assertEquals(RuleProfile.FREESTYLE, loaded.ruleProfile)
        assertEquals(Stone.BLACK, loaded.humanStone)
        assertTrue(loaded.slowMoveAlertEnabled)
    }

    @Test
    fun recordsAppendKeepsNewestThirtyAndSurvivesCorruption() {
        for (index in 0 until 55) {
            store.appendRecord(record(index.toLong()))
        }
        val loaded = store.loadRecords()
        assertEquals(30, loaded.size)
        assertEquals(25L, loaded.first().timestampMs)
        assertEquals(54L, loaded.last().timestampMs)

        val prefs = application.getSharedPreferences(PrefsGomokuStore.PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString("records", "{not valid json").commit()
        assertTrue(store.loadRecords().isEmpty())
    }

    @Test
    fun loadRecordsCleansLegacyOverflowAndPersistsTrimmedList() {
        val prefs = application.getSharedPreferences(PrefsGomokuStore.PREFS_NAME, Context.MODE_PRIVATE)
        val legacy = (0 until 40).map { record(it.toLong()) }
        prefs.edit().putString("records", com.google.gson.Gson().toJson(legacy)).commit()

        val loaded = store.loadRecords()
        assertEquals(30, loaded.size)
        assertEquals(10L, loaded.first().timestampMs)
        assertEquals(39L, loaded.last().timestampMs)

        val persisted = prefs.getString("records", null).orEmpty()
        val type = object : com.google.gson.reflect.TypeToken<List<GomokuRecord>>() {}.type
        val stored = com.google.gson.Gson().fromJson<List<GomokuRecord>>(persisted, type)
        assertEquals(30, stored.size)
    }

    @Test
    fun recordsWithMissingOrInvalidFieldsAreDropped() {
        val prefs = application.getSharedPreferences(PrefsGomokuStore.PREFS_NAME, Context.MODE_PRIVATE)
        val valid = """{"timestampMs":1,"difficulty":"NORMAL","ruleProfile":"FREESTYLE","humanStone":"BLACK","result":"BLACK_WIN","moveCount":1,"undoCount":0,"durationMs":1,"humanThinkingMs":0,"aiThinkingMs":0,"pointsDelta":10,"totalPointsAfter":10}"""
        val invalidEnum = """{"timestampMs":2,"difficulty":"IMPOSSIBLE","ruleProfile":"FREESTYLE","humanStone":"BLACK","result":"BLACK_WIN","moveCount":1,"undoCount":0,"durationMs":1,"humanThinkingMs":0,"aiThinkingMs":0,"pointsDelta":10,"totalPointsAfter":10}"""
        val missingField = """{"timestampMs":3,"difficulty":"NORMAL","ruleProfile":"FREESTYLE","humanStone":"BLACK","moveCount":1,"undoCount":0,"durationMs":1,"humanThinkingMs":0,"aiThinkingMs":0,"pointsDelta":10,"totalPointsAfter":10}"""
        prefs.edit().putString("records", "[$valid,$invalidEnum,$missingField]").commit()
        val loaded = store.loadRecords()
        assertEquals(1, loaded.size)
        assertEquals(1L, loaded.first().timestampMs)
    }

    private fun record(timestamp: Long) = GomokuRecord(
        timestampMs = timestamp,
        difficulty = Difficulty.NORMAL,
        ruleProfile = RuleProfile.FREESTYLE,
        humanStone = Stone.BLACK,
        result = GameResult.BLACK_WIN,
        moveCount = 9,
        undoCount = 1,
        durationMs = 12_000L,
        humanThinkingMs = 5_000L,
        aiThinkingMs = 7_000L,
        pointsDelta = 25,
        totalPointsAfter = 25,
    )
}
