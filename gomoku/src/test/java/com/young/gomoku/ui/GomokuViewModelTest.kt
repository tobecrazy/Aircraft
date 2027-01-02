package com.young.gomoku.ui

import android.app.Application
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.young.gomoku.ai.DisabledGomokuModelAdvisor
import com.young.gomoku.ai.GomokuModelAdvisor
import com.young.gomoku.engine.Board
import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.ForbiddenReason
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.ModelMoveSelector
import com.young.gomoku.engine.Point
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.SearchConfig
import com.young.gomoku.engine.SearchEngine
import com.young.gomoku.engine.SearchResult
import com.young.gomoku.engine.Stone
import com.young.gomoku.game.GamePhase
import com.young.gomoku.game.GomokuRecord
import com.young.gomoku.game.GomokuSettings
import com.young.gomoku.game.GomokuStore
import com.young.gomoku.game.UndoOutcome
import kotlin.coroutines.CoroutineContext
import kotlin.random.Random
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class GomokuViewModelTest {

    private val mainDispatcher = StandardTestDispatcher()
    private val searchDispatcher = ManualDispatcher()
    private lateinit var application: Application
    private lateinit var store: FakeStore
    private lateinit var engine: FakeEngine
    private var now = 0L

    @Before
    fun setUp() {
        Dispatchers.setMain(mainDispatcher)
        application = ApplicationProvider.getApplicationContext()
        store = FakeStore()
        engine = FakeEngine()
        now = 0L
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(
        handle: SavedStateHandle = SavedStateHandle(),
        modelAdvisor: GomokuModelAdvisor = DisabledGomokuModelAdvisor,
    ) = GomokuViewModel(
        application = application,
        savedStateHandle = handle,
        store = store,
        clock = { now },
        searchDispatcher = searchDispatcher,
        searchEngine = engine,
        random = Random(1),
        autoStartTicker = false,
        modelAdvisor = modelAdvisor,
    )

    private fun runMain() {
        mainDispatcher.scheduler.runCurrent()
    }

    private fun finishAiTurn() {
        runMain()
        assertTrue("expected a queued AI search", searchDispatcher.runNext())
        runMain()
    }

    private fun GomokuViewModel.tapAndConfirm(row: Int, col: Int) {
        onCellTap(row, col)
    }

    @Test
    fun setupSelectionsPersistAndStartWithAiOpeningAsWhite() {
        val viewModel = createViewModel()
        assertEquals(GamePhase.SETUP, viewModel.state.value.phase)

        viewModel.onSelectDifficulty(Difficulty.HARD)
        viewModel.onSelectRule(RuleProfile.RENJU)
        viewModel.onSelectHumanStone(Stone.WHITE)
        viewModel.onToggleSlowAlert(false)
        assertEquals(
            GomokuSettings(
                difficulty = Difficulty.HARD,
                ruleProfile = RuleProfile.RENJU,
                humanStone = Stone.WHITE,
                slowMoveAlertEnabled = false,
            ),
            store.settings,
        )

        engine.enqueue(Point(7, 7))
        viewModel.startNewGame()
        val started = viewModel.state.value
        assertEquals(GamePhase.PLAYING, started.phase)
        assertEquals(RuleProfile.RENJU, started.ruleProfile)
        assertEquals(Difficulty.HARD, started.difficulty)
        assertEquals(Stone.WHITE, started.humanStone)
        assertEquals(Stone.BLACK, started.currentTurn)
        assertTrue(started.aiThinking)
        assertEquals("search-pvs+vcf+vct", started.aiModelName)

        runMain()
        assertEquals(1, searchDispatcher.size)
        assertTrue(engine.calls.isEmpty())
        searchDispatcher.runNext()
        runMain()

        val afterAi = viewModel.state.value
        assertEquals(1, engine.calls.size)
        assertEquals(Stone.BLACK, engine.calls.first().first)
        assertEquals(12, engine.calls.first().second.maxDepth)
        assertEquals(20, engine.calls.first().second.maxCandidates)
        assertEquals(Stone.BLACK.value, afterAi.boardCells[7 * 15 + 7])
        assertEquals(Stone.WHITE, afterAi.currentTurn)
        assertFalse(afterAi.aiThinking)
        assertEquals(2, afterAi.searchDepth)
        assertEquals(123L, afterAi.searchNodes)
        assertEquals("fake", afterAi.searchEngine)
    }

    @Test
    fun tapPlacesStoneImmediatelyAndUndoDuringAiThinkingDropsStaleResult() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.FREESTYLE, Stone.BLACK, true)
        engine.enqueue(Point(0, 0), Point(0, 1))
        val viewModel = createViewModel()
        viewModel.startNewGame()

        viewModel.onCellTap(7, 7)
        val afterHuman = viewModel.state.value
        assertEquals(Stone.BLACK.value, afterHuman.boardCells[7 * 15 + 7])
        assertEquals(Stone.WHITE, afterHuman.currentTurn)
        assertTrue(afterHuman.aiThinking)

        runMain()
        assertEquals(1, searchDispatcher.size)
        // Compute the AI result before undo, then cancel before the main-thread delivery.
        assertTrue(searchDispatcher.runNext())
        viewModel.onUndo()
        runMain()
        val afterUndo = viewModel.state.value
        assertTrue(afterUndo.boardCells.all { it == 0 })
        assertEquals(Stone.BLACK, afterUndo.currentTurn)
        assertEquals(1, afterUndo.undoCount)
        assertFalse(afterUndo.aiThinking)
        assertFalse(afterUndo.undoAvailable)

        // The computed stale result must have been dropped even though search ran.
        assertTrue(viewModel.state.value.boardCells.all { it == 0 })
        assertEquals(Stone.BLACK, viewModel.state.value.currentTurn)
        assertFalse(viewModel.state.value.aiThinking)

        viewModel.tapAndConfirm(7, 7)
        finishAiTurn()
        val afterAi = viewModel.state.value
        assertEquals(Stone.BLACK.value, afterAi.boardCells[7 * 15 + 7])
        assertEquals(Stone.WHITE.value, afterAi.boardCells[0 * 15 + 1])
        assertEquals(0, afterAi.boardCells[0 * 15 + 0])

        viewModel.onUndo()
        val afterPairUndo = viewModel.state.value
        assertTrue(afterPairUndo.boardCells.all { it == 0 })
        assertEquals(Stone.BLACK, afterPairUndo.currentTurn)
        assertEquals(2, afterPairUndo.undoCount)
        assertEquals(UndoOutcome.UndonePair, viewModel.state.value.let { if (it.undoCount == 2) UndoOutcome.UndonePair else UndoOutcome.NotAllowed })
    }

    @Test
    fun renjuForbiddenTapLosesImmediately() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.RENJU, Stone.BLACK, true)
        engine.enqueue(Point(0, 0), Point(0, 1), Point(0, 2), Point(0, 3))
        val viewModel = createViewModel()
        viewModel.startNewGame()

        val humanMoves = listOf(7 to 4, 7 to 6, 7 to 8, 7 to 10)
        for ((row, col) in humanMoves) {
            viewModel.tapAndConfirm(row, col)
            finishAiTurn()
            assertEquals(Stone.BLACK, viewModel.state.value.currentTurn)
        }
        assertEquals(
            ForbiddenReason.DOUBLE_FOUR,
            viewModel.state.value.forbiddenPoints[7 * 15 + 7],
        )

        viewModel.onCellTap(7, 7)

        val finished = viewModel.state.value
        assertEquals(GamePhase.FINISHED, finished.phase)
        assertEquals(GameResult.WHITE_WIN, finished.result)
        assertEquals(0, finished.boardCells[7 * 15 + 7])
        assertEquals(-3, finished.lastPointsDelta)
        assertEquals(0, finished.totalPoints)
        assertEquals(0, store.points)
        assertEquals(1, store.records.size)
        val record = store.records.first()
        assertEquals(RuleProfile.RENJU, record.ruleProfile)
        assertEquals(GameResult.WHITE_WIN, record.result)
        assertEquals(1, store.records.size)
    }

    @Test
    fun backgroundCancelsSearchAndExcludesBackgroundTime() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.FREESTYLE, Stone.BLACK, true)
        engine.enqueue(Point(0, 0), Point(0, 1))
        val viewModel = createViewModel()
        viewModel.startNewGame()

        now = 1_000L
        viewModel.tapAndConfirm(7, 7)
        runMain()
        assertEquals(1, searchDispatcher.size)
        assertTrue(viewModel.state.value.aiThinking)
        // Result is computed before backgrounding, but delivery happens after cancellation.
        assertTrue(searchDispatcher.runNext())

        now = 6_000L
        viewModel.onAppBackground()
        runMain()
        assertFalse(viewModel.state.value.aiThinking)
        assertEquals(6_000L, viewModel.state.value.gameDurationMs)
        assertEquals(0, viewModel.state.value.boardCells[0])
        assertEquals(Stone.BLACK.value, viewModel.state.value.boardCells[7 * 15 + 7])

        now = 16_000L
        viewModel.onAppForeground()
        assertEquals(6_000L, viewModel.state.value.gameDurationMs)
        runMain()
        assertEquals(1, searchDispatcher.size)
        searchDispatcher.runNext()
        runMain()

        val afterAi = viewModel.state.value
        assertEquals(Stone.WHITE.value, afterAi.boardCells[1])
        assertEquals(0, afterAi.boardCells[0])
        assertEquals(Stone.BLACK, afterAi.currentTurn)
        assertEquals(6_000L, afterAi.gameDurationMs)
        assertEquals(1_000L, afterAi.blackThinkingMs)
        assertEquals(5_000L, afterAi.whiteThinkingMs)
    }

    @Test
    fun pauseResumeExcludesPauseTimeAndRestartsAiSearch() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.FREESTYLE, Stone.BLACK, true)
        engine.enqueue(Point(0, 0), Point(0, 1))
        val viewModel = createViewModel()
        viewModel.startNewGame()

        now = 1_000L
        viewModel.tapAndConfirm(7, 7)
        runMain()
        assertTrue(searchDispatcher.runNext())
        now = 3_000L
        viewModel.onPauseGame()
        runMain()
        val paused = viewModel.state.value
        assertEquals(GamePhase.PAUSED, paused.phase)
        assertFalse(paused.aiThinking)
        assertEquals(3_000L, paused.gameDurationMs)
        assertFalse(paused.undoAvailable)

        now = 10_000L
        viewModel.onResumeGame()
        assertEquals(GamePhase.PLAYING, viewModel.state.value.phase)
        assertEquals(3_000L, viewModel.state.value.gameDurationMs)
        runMain()
        assertEquals(1, searchDispatcher.size)

        // The cancelled result from before pause was never applied.
        assertTrue(viewModel.state.value.boardCells.all { it == 0 || it == Stone.BLACK.value })

        // Resumed search applies the second queued move.
        assertTrue(searchDispatcher.runNext())
        runMain()
        val afterAi = viewModel.state.value
        assertEquals(Stone.WHITE.value, afterAi.boardCells[1])
        assertEquals(0, afterAi.boardCells[0])
        assertEquals(3_000L, afterAi.gameDurationMs)
        assertEquals(Stone.BLACK, afterAi.currentTurn)
    }

    @Test
    fun savedStateRestoresGameAfterProcessDeath() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.FREESTYLE, Stone.BLACK, true)
        engine.enqueue(Point(0, 0))
        val handle = SavedStateHandle()
        val viewModel = createViewModel(handle)
        now = 0L
        viewModel.startNewGame()
        now = 1_000L
        viewModel.tapAndConfirm(7, 7)
        finishAiTurn()
        val before = viewModel.state.value
        assertNotNull(handle.get<String>("gomoku_snapshot"))
        assertEquals(1, engine.calls.size)

        now = 50_000L
        val restored = createViewModel(handle)
        val after = restored.state.value
        assertEquals(GamePhase.PLAYING, after.phase)
        assertEquals(before.boardCells, after.boardCells)
        assertEquals(Stone.BLACK, after.currentTurn)
        assertEquals(Stone.BLACK, after.humanStone)
        assertEquals(1_000L, after.gameDurationMs)
        assertFalse(after.aiThinking)
        assertEquals(1, engine.calls.size)
    }

    @Test
    fun resignRecordsOnceAndRestartResetsGame() {
        store.points = 2
        store.settings = GomokuSettings(Difficulty.NORMAL, RuleProfile.FREESTYLE, Stone.BLACK, true)
        val handle = SavedStateHandle()
        val viewModel = createViewModel(handle)
        now = 1_000L
        viewModel.startNewGame()
        now = 2_000L
        viewModel.onResign()
        val finished = viewModel.state.value
        assertEquals(GamePhase.FINISHED, finished.phase)
        assertEquals(GameResult.WHITE_WIN, finished.result)
        assertEquals(-5, finished.lastPointsDelta)
        assertEquals(0, finished.totalPoints)
        assertEquals(0, store.points)
        assertEquals(1, store.records.size)
        val first = store.records.first()
        assertEquals(Difficulty.NORMAL, first.difficulty)
        assertEquals(GameResult.WHITE_WIN, first.result)
        assertEquals(-5, first.pointsDelta)
        assertEquals(0, first.totalPointsAfter)

        viewModel.onResign()
        assertEquals(1, store.records.size)

        viewModel.onRestart()
        val restarted = viewModel.state.value
        assertEquals(GamePhase.PLAYING, restarted.phase)
        assertNull(restarted.result)
        assertNull(restarted.lastPointsDelta)
        assertTrue(restarted.boardCells.all { it == 0 })
        assertEquals(0, restarted.totalPoints)

        viewModel.onResign()
        assertEquals(2, store.records.size)
        assertEquals(0, store.points)

        // Restoring a finished game must not append the record a second time.
        val restored = createViewModel(handle)
        assertEquals(GamePhase.FINISHED, restored.state.value.phase)
        assertEquals(2, store.records.size)
    }

    @Test
    fun disabledUndoSettingPersistsAndBlocksUndo() {
        val viewModel = createViewModel()
        viewModel.onToggleUndoDisabled(true)
        assertEquals(
            GomokuSettings(Difficulty.NORMAL, RuleProfile.FREESTYLE, Stone.BLACK, true, true),
            store.settings,
        )

        engine.enqueue(Point(0, 1))
        viewModel.startNewGame()
        viewModel.tapAndConfirm(7, 7)
        finishAiTurn()

        val afterAi = viewModel.state.value
        assertEquals(Stone.WHITE.value, afterAi.boardCells[0 * 15 + 1])
        assertFalse(afterAi.undoAvailable)
        viewModel.onUndo()
        assertEquals(Stone.WHITE.value, viewModel.state.value.boardCells[0 * 15 + 1])
        assertEquals(0, viewModel.state.value.undoCount)
    }

    @Test
    fun backToSetupClearsSavedSnapshot() {
        val handle = SavedStateHandle()
        val viewModel = createViewModel(handle)
        viewModel.startNewGame()
        assertNotNull(handle.get<String>("gomoku_snapshot"))
        viewModel.onBackToSetup()
        assertEquals(GamePhase.SETUP, viewModel.state.value.phase)
        assertNull(handle.get<String>("gomoku_snapshot"))
    }

    @Test
    fun installedModelChoosesAiMoveWithoutSearch() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.FREESTYLE, Stone.BLACK, true, useLocalModel = true)
        val advisor = FakeModelAdvisor(move = Point(7, 8))
        val viewModel = createViewModel(modelAdvisor = advisor)
        // Drain the init-time model availability check.
        runMain()
        assertTrue(searchDispatcher.runNext())
        runMain()
        assertEquals("gemma-test.litertlm", viewModel.state.value.aiModelName)

        viewModel.startNewGame()
        viewModel.tapAndConfirm(7, 7)
        finishAiTurn()

        val afterAi = viewModel.state.value
        assertEquals(Stone.WHITE.value, afterAi.boardCells[7 * 15 + 8])
        assertEquals(Stone.BLACK, afterAi.currentTurn)
        assertEquals("gemma-test.litertlm", afterAi.searchEngine)
        assertEquals("gemma-test.litertlm", afterAi.aiModelName)
        assertEquals(1, advisor.calls)
        assertTrue(engine.calls.isEmpty())
    }

    @Test
    fun missingOrUnusableModelAnswerFallsBackToSearchEngine() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.FREESTYLE, Stone.BLACK, true, useLocalModel = true)
        engine.enqueue(Point(0, 1))
        val advisor = FakeModelAdvisor(move = null)
        val viewModel = createViewModel(modelAdvisor = advisor)
        runMain()
        assertTrue(searchDispatcher.runNext())
        runMain()

        viewModel.startNewGame()
        viewModel.tapAndConfirm(7, 7)
        finishAiTurn()

        val afterAi = viewModel.state.value
        assertEquals(Stone.WHITE.value, afterAi.boardCells[0 * 15 + 1])
        assertEquals(Stone.BLACK, afterAi.currentTurn)
        assertEquals("fake", afterAi.searchEngine)
        assertEquals("gemma-test.litertlm", afterAi.aiModelName)
        assertEquals(1, advisor.calls)
        assertEquals(1, engine.calls.size)
    }

    @Test
    fun noInstalledModelSkipsAdvisorAndShowsEngineLabel() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.FREESTYLE, Stone.BLACK, true, useLocalModel = true)
        engine.enqueue(Point(0, 1))
        val advisor = FakeModelAdvisor(modelName = null, move = Point(7, 8))
        val viewModel = createViewModel(modelAdvisor = advisor)
        runMain()
        assertTrue(searchDispatcher.runNext())
        runMain()

        viewModel.startNewGame()
        assertEquals("search", viewModel.state.value.aiModelName)
        viewModel.tapAndConfirm(7, 7)
        finishAiTurn()

        val afterAi = viewModel.state.value
        assertEquals("fake", afterAi.searchEngine)
        assertEquals("search", afterAi.aiModelName)
        assertEquals(0, advisor.calls)
        assertEquals(1, engine.calls.size)
    }

    @Test
    fun localModelSettingOffSkipsAdvisorEvenWhenInstalled() {
        engine.enqueue(Point(0, 1))
        val advisor = FakeModelAdvisor(move = Point(7, 8))
        val viewModel = createViewModel(modelAdvisor = advisor)
        // Drain the init-time model availability check.
        runMain()
        assertTrue(searchDispatcher.runNext())
        runMain()
        viewModel.startNewGame()
        viewModel.tapAndConfirm(7, 7)
        finishAiTurn()

        val afterAi = viewModel.state.value
        assertEquals("fake", afterAi.searchEngine)
        assertEquals(0, advisor.calls)
        assertEquals(1, engine.calls.size)
    }

    @Test
    fun forcedBlockBypassesModelAndPlaysTacticalMove() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.FREESTYLE, Stone.BLACK, true, useLocalModel = true)
        val advisor = FakeModelAdvisor(
            moves = listOf(Point(6, 6), Point(6, 7), Point(6, 8)),
        )
        val viewModel = createViewModel(modelAdvisor = advisor)
        // Drain the init-time model availability check.
        runMain()
        assertTrue(searchDispatcher.runNext())
        runMain()
        viewModel.startNewGame()

        // Build an open black four: the AI must block instead of asking the model.
        viewModel.tapAndConfirm(7, 7)
        finishAiTurn()
        viewModel.tapAndConfirm(7, 8)
        finishAiTurn()
        viewModel.tapAndConfirm(7, 9)
        finishAiTurn()
        viewModel.tapAndConfirm(7, 10)
        finishAiTurn()

        val afterAi = viewModel.state.value
        val blocked = afterAi.boardCells[7 * 15 + 6] == Stone.WHITE.value ||
            afterAi.boardCells[7 * 15 + 11] == Stone.WHITE.value
        assertTrue("expected a block at (7,6) or (7,11)", blocked)
        assertEquals(3, advisor.calls)
        assertEquals("tactical", afterAi.searchEngine)
    }

    @Test
    fun localModelTogglePersists() {
        val viewModel = createViewModel()
        viewModel.onToggleLocalModel(true)
        assertTrue(store.settings.useLocalModel)
        viewModel.onToggleLocalModel(false)
        assertFalse(store.settings.useLocalModel)
    }

    @Test
    fun modelReceivesRankedCandidates() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.FREESTYLE, Stone.BLACK, true, useLocalModel = true)
        val advisor = FakeModelAdvisor(move = Point(7, 8))
        val viewModel = createViewModel(modelAdvisor = advisor)
        runMain()
        assertTrue(searchDispatcher.runNext())
        runMain()
        viewModel.startNewGame()
        viewModel.tapAndConfirm(7, 7)
        finishAiTurn()

        val candidates = advisor.candidateLists.single()
        assertTrue(candidates.isNotEmpty())
        assertTrue(candidates.size <= ModelMoveSelector.DEFAULT_CANDIDATE_LIMIT)
        assertTrue(candidates.all { kotlin.math.abs(it.row - 7) <= 2 && kotlin.math.abs(it.col - 7) <= 2 })
        assertTrue(Point(7, 7) !in candidates)
        assertEquals(Stone.WHITE.value, viewModel.state.value.boardCells[7 * 15 + 8])
    }

    @Test
    fun advisorFailureFallsBackToSearchEngine() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.FREESTYLE, Stone.BLACK, true, useLocalModel = true)
        engine.enqueue(Point(0, 1))
        val advisor = FakeModelAdvisor(move = Point(7, 8), failOnSuggest = true)
        val viewModel = createViewModel(modelAdvisor = advisor)
        runMain()
        assertTrue(searchDispatcher.runNext())
        runMain()
        viewModel.startNewGame()
        viewModel.tapAndConfirm(7, 7)
        finishAiTurn()

        val afterAi = viewModel.state.value
        assertEquals(Stone.WHITE.value, afterAi.boardCells[0 * 15 + 1])
        assertEquals("fake", afterAi.searchEngine)
        assertEquals(1, advisor.calls)
        assertEquals(1, engine.calls.size)
    }

    @Test
    fun illegalModelMoveFallsBackToSearchEngine() {
        store.settings = GomokuSettings(Difficulty.EASY, RuleProfile.FREESTYLE, Stone.BLACK, true, useLocalModel = true)
        engine.enqueue(Point(0, 1))
        // H8 is already occupied by the human stone, so the model answer is illegal.
        val advisor = FakeModelAdvisor(move = Point(7, 7))
        val viewModel = createViewModel(modelAdvisor = advisor)
        runMain()
        assertTrue(searchDispatcher.runNext())
        runMain()
        viewModel.startNewGame()
        viewModel.tapAndConfirm(7, 7)
        finishAiTurn()

        val afterAi = viewModel.state.value
        assertEquals(Stone.WHITE.value, afterAi.boardCells[0 * 15 + 1])
        assertEquals("fake", afterAi.searchEngine)
        assertEquals(1, advisor.calls)
        assertEquals(1, engine.calls.size)
    }

    private class FakeModelAdvisor(
        private val modelName: String? = "gemma-test.litertlm",
        private val moves: List<Point?>,
        private val failOnSuggest: Boolean = false,
    ) : GomokuModelAdvisor {
        var calls = 0
            private set
        val candidateLists = mutableListOf<List<Point>>()

        constructor(
            modelName: String? = "gemma-test.litertlm",
            move: Point?,
            failOnSuggest: Boolean = false,
        ) : this(modelName, listOf(move), failOnSuggest)

        override val isSupported: Boolean = true

        override fun installedModelName(): String? = modelName

        override suspend fun suggestMove(
            board: Board,
            side: Stone,
            ruleProfile: RuleProfile,
            modelName: String,
            candidates: List<Point>,
        ): Point? {
            candidateLists.add(candidates)
            val answer = moves.getOrNull(calls)
            calls++
            if (failOnSuggest) throw IllegalStateException("model failed")
            return answer
        }

        override fun close() = Unit
    }

    private class FakeStore(var points: Int = 0) : GomokuStore {
        var settings = GomokuSettings()
        val records = mutableListOf<GomokuRecord>()

        override fun loadPoints(): Int = points

        override fun savePoints(points: Int) {
            this.points = points.coerceAtLeast(0)
        }

        override fun loadSettings(): GomokuSettings = settings

        override fun saveSettings(settings: GomokuSettings) {
            this.settings = settings
        }

        override fun loadRecords(): List<GomokuRecord> = records.toList()

        override fun appendRecord(record: GomokuRecord) {
            records.add(record)
        }
    }

    private class FakeEngine : SearchEngine() {
        private val moves = ArrayDeque<Point>()
        val calls = mutableListOf<Pair<Stone, SearchConfig>>()

        fun enqueue(vararg points: Point) {
            moves.addAll(points)
        }

        override fun search(
            board: Board,
            sideToMove: Stone,
            config: SearchConfig,
            random: Random,
            isCancelled: () -> Boolean,
            clock: () -> Long,
        ): SearchResult {
            calls.add(sideToMove to config)
            val move = moves.removeFirstOrNull() ?: Point(0, 0)
            return SearchResult(
                move = move,
                depth = 2,
                nodes = 123,
                provenWin = false,
                engine = "fake",
            )
        }
    }

    private class ManualDispatcher : CoroutineDispatcher() {
        private val queue = ArrayDeque<Runnable>()

        val size: Int get() = queue.size

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queue.addLast(block)
        }

        fun runNext(): Boolean {
            val task = queue.removeFirstOrNull() ?: return false
            task.run()
            return true
        }
    }
}
