package com.young.gomoku.ui

import android.app.Application
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.young.gomoku.ai.DisabledGomokuModelAdvisor
import com.young.gomoku.ai.GomokuModelAdvisor
import com.young.gomoku.ai.OnDeviceGomokuAdvisor
import com.young.gomoku.engine.BOARD_SIZE
import com.young.gomoku.engine.Board
import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.DifficultySettings
import com.young.gomoku.engine.ForbiddenReason
import com.young.gomoku.engine.ModelMoveSelector
import com.young.gomoku.engine.Point
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Rules
import com.young.gomoku.engine.SearchEngine
import com.young.gomoku.engine.SearchResult
import com.young.gomoku.engine.Stone
import com.young.gomoku.game.GamePhase
import com.young.gomoku.game.GomokuRecord
import com.young.gomoku.game.GomokuSession
import com.young.gomoku.game.GomokuSettings
import com.young.gomoku.game.GomokuSnapshot
import com.young.gomoku.game.GomokuStore
import com.young.gomoku.game.PlayOutcome
import com.young.gomoku.game.PrefsGomokuStore
import com.young.gomoku.game.UndoOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicLong
import kotlin.random.Random

class GomokuViewModel(
    application: Application,
    private val savedStateHandle: SavedStateHandle,
    private val store: GomokuStore,
    private val clock: () -> Long,
    private val searchDispatcher: CoroutineDispatcher,
    private val searchEngine: SearchEngine,
    private val random: Random,
    private val autoStartTicker: Boolean,
    private val modelAdvisor: GomokuModelAdvisor = DisabledGomokuModelAdvisor,
) : AndroidViewModel(application) {

    constructor(application: Application, savedStateHandle: SavedStateHandle) : this(
        application = application,
        savedStateHandle = savedStateHandle,
        store = PrefsGomokuStore(application),
        clock = { SystemClock.elapsedRealtime() },
        searchDispatcher = Dispatchers.Default,
        searchEngine = SearchEngine(),
        random = Random.Default,
        autoStartTicker = true,
        modelAdvisor = OnDeviceGomokuAdvisor(application),
    )

    private val gson = Gson()
    private val session = GomokuSession()
    private val requestCounter = AtomicLong(0L)
    private var aiJob: Job? = null
    private var aiThinking: Boolean = false
    private var tickerJob: Job? = null
    private var settings: GomokuSettings
    private var recordedGameId: Long = -1L
    private var searchDepth: Int = 0
    private var searchNodes: Long = 0L
    private var searchEngineName: String? = null
    private var localModelName: String? = null
    private var cachedForbiddenVersion: Long = -1L
    private var cachedForbidden: Map<Int, ForbiddenReason> = emptyMap()

    private val _state: MutableStateFlow<GomokuUiState>
    val state: StateFlow<GomokuUiState>

    init {
        settings = store.loadSettings()
        val points = store.loadPoints()
        session.initializePoints(points)
        val restored = savedStateHandle.get<String>(KEY_SNAPSHOT)?.let { json ->
            runCatching { gson.fromJson(json, GomokuSnapshot::class.java) }.getOrNull()
        }?.let { snapshot ->
            session.restore(snapshot, clock())
        } == true
        if (!restored) {
            session.leaveGame(clock())
        }
        _state = MutableStateFlow(buildState())
        state = _state.asStateFlow()
        if (restored && session.phase == GamePhase.FINISHED) {
            recordedGameId = session.gameId
        }
        if (autoStartTicker) {
            tickerJob = viewModelScope.launch {
                while (isActive) {
                    delay(TICK_INTERVAL_MS)
                    if (session.phase == GamePhase.PLAYING || session.phase == GamePhase.PAUSED) {
                        session.tick(clock())
                        publish(persist = false)
                    }
                }
            }
        }
        if (session.phase == GamePhase.PLAYING && !session.userPaused && session.currentTurn != session.humanStone) {
            launchAiSearch()
        }
        if (modelAdvisor.isSupported) {
            // Resolve the installed model off the main thread so the first AI
            // turn can use it; until then the search engine label is shown.
            viewModelScope.launch {
                localModelName = withContext(searchDispatcher) { modelAdvisor.installedModelName() }
                publish(persist = false)
            }
        }
    }

    fun onSelectDifficulty(difficulty: Difficulty) {
        if (session.phase != GamePhase.SETUP) return
        settings = settings.copy(difficulty = difficulty)
        store.saveSettings(settings)
        publish()
    }

    fun onSelectRule(ruleProfile: RuleProfile) {
        if (session.phase != GamePhase.SETUP) return
        settings = settings.copy(ruleProfile = ruleProfile)
        store.saveSettings(settings)
        publish()
    }

    fun onSelectHumanStone(stone: Stone) {
        if (session.phase != GamePhase.SETUP || stone == Stone.EMPTY) return
        settings = settings.copy(humanStone = stone)
        store.saveSettings(settings)
        publish()
    }

    fun onToggleSlowAlert(enabled: Boolean) {
        settings = settings.copy(slowMoveAlertEnabled = enabled)
        store.saveSettings(settings)
        publish()
    }

    fun onToggleUndoDisabled(disabled: Boolean) {
        if (session.phase != GamePhase.SETUP) return
        settings = settings.copy(undoDisabled = disabled)
        store.saveSettings(settings)
        publish()
    }

    fun onToggleLocalModel(enabled: Boolean) {
        if (session.phase != GamePhase.SETUP) return
        settings = settings.copy(useLocalModel = enabled)
        store.saveSettings(settings)
        publish()
    }

    fun startNewGame() {
        cancelAiSearch()
        searchDepth = 0
        searchNodes = 0L
        searchEngineName = null
        recordedGameId = -1L
        session.startGame(
            ruleProfile = settings.ruleProfile,
            difficulty = settings.difficulty,
            humanStone = settings.humanStone,
            nowMs = clock(),
            initialPoints = store.loadPoints(),
        )
        cachedForbiddenVersion = -1L
        publish()
        if (session.currentTurn != session.humanStone) launchAiSearch()
    }

    fun onCellTap(row: Int, col: Int) {
        if (session.phase != GamePhase.PLAYING || session.userPaused) return
        if (session.currentTurn != session.humanStone) return
        if (row !in 0 until BOARD_SIZE || col !in 0 until BOARD_SIZE) return
        if (!session.board.isEmpty(row, col)) return
        val outcome = session.playHuman(row, col, clock())
        if (outcome is PlayOutcome.Placed || outcome is PlayOutcome.Forbidden) {
            cachedForbiddenVersion = -1L
        }
        handleFinishedIfNeeded()
        publish()
        if (session.phase == GamePhase.PLAYING && session.currentTurn != session.humanStone) {
            launchAiSearch()
        }
    }

    fun onUndo() {
        if (settings.undoDisabled) return
        val outcome = session.undo(clock())
        if (outcome == UndoOutcome.NotAllowed) return
        cancelAiSearch()
        cachedForbiddenVersion = -1L
        publish()
    }

    fun onRestart() {
        startNewGame()
    }

    fun onResign() {
        if (session.phase != GamePhase.PLAYING && session.phase != GamePhase.PAUSED) return
        cancelAiSearch()
        session.resign(clock())
        handleFinishedIfNeeded()
        publish()
    }

    fun onPauseGame() {
        if (session.phase != GamePhase.PLAYING) return
        cancelAiSearch()
        session.setUserPaused(true, clock())
        publish()
    }

    fun onResumeGame() {
        if (session.phase != GamePhase.PAUSED) return
        session.setUserPaused(false, clock())
        publish()
        if (session.phase == GamePhase.PLAYING && session.currentTurn != session.humanStone) {
            launchAiSearch()
        }
    }

    fun onBackToSetup() {
        cancelAiSearch()
        searchDepth = 0
        searchNodes = 0L
        searchEngineName = null
        session.leaveGame(clock())
        cachedForbiddenVersion = -1L
        publish()
    }

    fun onAppBackground() {
        cancelAiSearch()
        session.setAppActive(false, clock())
        publish(persist = true)
    }

    fun onAppForeground() {
        session.setAppActive(true, clock())
        publish(persist = true)
        if (session.phase == GamePhase.PLAYING && !session.userPaused && session.currentTurn != session.humanStone) {
            launchAiSearch()
        }
    }

    private fun launchAiSearch() {
        if (session.phase != GamePhase.PLAYING || session.userPaused || !session.appActive) return
        if (session.currentTurn == session.humanStone) return
        if (aiJob?.isActive == true) return
        val expectedGameId = session.gameId
        val expectedVersion = session.moveVersion
        val side = session.currentTurn
        val difficulty = session.difficulty
        val ruleProfile = session.ruleProfile
        val boardCopy = session.board.copy()
        val token = requestCounter.incrementAndGet()
        val config = DifficultySettings.config(difficulty)
        aiThinking = true
        publish(persist = false)
        aiJob = viewModelScope.launch {
            val result = withContext(searchDispatcher) {
                // The LLM only plays when the user opted in; the search engine
                // is far stronger, so it stays the default opponent.
                val useModel = settings.useLocalModel && localModelName != null && modelAdvisor.isSupported
                if (useModel) {
                    // Exact forced moves (win / block) bypass the model entirely:
                    // a language model would miss them. The model only picks
                    // among strong candidate points; anything unusable falls
                    // back to the full search.
                    val forced = ModelMoveSelector.findForcedMove(boardCopy, side)
                    if (forced != null) {
                        SearchResult(
                            move = forced,
                            depth = 0,
                            nodes = 0,
                            provenWin = false,
                            engine = TACTICAL_ENGINE,
                        )
                    } else {
                        val candidates = ModelMoveSelector.topCandidates(boardCopy, side)
                        val modelMove = if (candidates.isEmpty()) {
                            null
                        } else {
                            tryModelMove(boardCopy, side, ruleProfile, checkNotNull(localModelName), candidates)
                        }
                        if (modelMove != null && Rules.isLegal(boardCopy, modelMove.row, modelMove.col, side)) {
                            SearchResult(
                                move = modelMove,
                                depth = 0,
                                nodes = 0,
                                provenWin = false,
                                engine = checkNotNull(localModelName),
                            )
                        } else {
                            searchEngine.search(
                                board = boardCopy,
                                sideToMove = side,
                                config = config,
                                random = random,
                                isCancelled = { !isActive || requestCounter.get() != token },
                            )
                        }
                    }
                } else {
                    searchEngine.search(
                        board = boardCopy,
                        sideToMove = side,
                        config = config,
                        random = random,
                        isCancelled = { !isActive || requestCounter.get() != token },
                    )
                }
            }
            onAiResult(token, expectedGameId, expectedVersion, side, result)
        }
    }

    /** The model's move, or null on timeout, error or when it cannot answer. */
    private suspend fun tryModelMove(
        board: Board,
        side: Stone,
        ruleProfile: RuleProfile,
        modelName: String,
        candidates: List<Point>,
    ): Point? = try {
        withTimeoutOrNull(MODEL_TIMEOUT_MS) {
            modelAdvisor.suggestMove(board, side, ruleProfile, modelName, candidates)
        }
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: Exception) {
        null
    }

    private fun onAiResult(
        token: Long,
        expectedGameId: Long,
        expectedVersion: Long,
        side: Stone,
        result: SearchResult,
    ) {
        if (token != requestCounter.get()) return
        if (session.gameId != expectedGameId || session.moveVersion != expectedVersion) return
        if (session.phase != GamePhase.PLAYING || session.userPaused) return
        if (session.currentTurn != side) return
        aiJob = null
        aiThinking = false
        searchDepth = result.depth
        searchNodes = result.nodes
        searchEngineName = result.engine
        val move = result.move ?: findAnyLegalMove(side)
        if (move == null) {
            publish()
            return
        }
        val outcome = session.playAi(move.row, move.col, clock())
        if (outcome is PlayOutcome.Invalid) {
            // Defensive: try any legal move rather than leaving the AI stuck.
            val fallback = findAnyLegalMove(side)
            if (fallback != null) session.playAi(fallback.row, fallback.col, clock())
        }
        cachedForbiddenVersion = -1L
        handleFinishedIfNeeded()
        publish()
    }

    private fun findAnyLegalMove(stone: Stone): Point? {
        for (index in 0 until 225) {
            if (session.board.cells[index] != 0) continue
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            if (com.young.gomoku.engine.Rules.isLegal(session.board, row, col, stone)) return Point(row, col)
        }
        return null
    }

    private fun cancelAiSearch() {
        requestCounter.incrementAndGet()
        aiJob?.cancel()
        aiJob = null
        aiThinking = false
    }

    private fun handleFinishedIfNeeded() {
        val result = session.result ?: return
        if (recordedGameId == session.gameId) return
        recordedGameId = session.gameId
        val delta = session.lastPointsDelta ?: 0
        store.savePoints(session.totalPoints)
        val record = GomokuRecord(
            timestampMs = System.currentTimeMillis(),
            difficulty = session.difficulty,
            ruleProfile = session.ruleProfile,
            humanStone = session.humanStone,
            result = result,
            moveCount = session.board.moveCount,
            undoCount = session.undoCount,
            durationMs = session.activeDurationMs,
            humanThinkingMs = session.thinkingMsFor(session.humanStone),
            aiThinkingMs = session.thinkingMsFor(session.humanStone.opponent),
            pointsDelta = delta,
            totalPointsAfter = session.totalPoints,
        )
        store.appendRecord(record)
    }

    private fun forbiddenPointsForBoard(): Map<Int, ForbiddenReason> {
        val activeHumanBlackRenju = session.ruleProfile == RuleProfile.RENJU &&
            session.humanStone == Stone.BLACK &&
            session.phase == GamePhase.PLAYING &&
            !session.userPaused &&
            session.currentTurn == Stone.BLACK
        if (!activeHumanBlackRenju) return emptyMap()
        if (cachedForbiddenVersion == session.moveVersion) return cachedForbidden
        val result = HashMap<Int, ForbiddenReason>()
        val board: Board = session.board
        for (index in 0 until 225) {
            if (board.cells[index] != 0 || board.neighbors[index] == 0) continue
            val reason = com.young.gomoku.engine.Rules.forbiddenReason(board, index / BOARD_SIZE, index % BOARD_SIZE)
            if (reason != ForbiddenReason.NONE) result[index] = reason
        }
        cachedForbiddenVersion = session.moveVersion
        cachedForbidden = result
        return result
    }

    private fun buildState(): GomokuUiState {
        val active = session.phase == GamePhase.PLAYING || session.phase == GamePhase.PAUSED
        val blackMs = session.thinkingMsFor(Stone.BLACK) +
            if (session.currentTurn == Stone.BLACK && active) session.currentTurnElapsedMs else 0L
        val whiteMs = session.thinkingMsFor(Stone.WHITE) +
            if (session.currentTurn == Stone.WHITE && active) session.currentTurnElapsedMs else 0L
        return GomokuUiState(
            phase = session.phase,
            settings = settings,
            ruleProfile = session.ruleProfile,
            difficulty = session.difficulty,
            humanStone = session.humanStone,
            currentTurn = session.currentTurn,
            boardCells = session.board.cells.toList(),
            lastMove = session.board.lastMove()?.point,
            winningLine = session.winningLine,
            forbiddenPoints = forbiddenPointsForBoard(),
            result = session.result,
            aiThinking = aiThinking,
            aiModelName = if (settings.useLocalModel) {
                localModelName ?: DifficultySettings.config(session.difficulty).modelName
            } else {
                DifficultySettings.config(session.difficulty).modelName
            },
            undoAvailable = session.canUndo() && !settings.undoDisabled,
            undoCount = session.undoCount,
            gameDurationMs = session.activeDurationMs,
            blackThinkingMs = blackMs,
            whiteThinkingMs = whiteMs,
            currentTurnElapsedMs = session.currentTurnElapsedMs,
            totalPoints = session.totalPoints,
            lastPointsDelta = session.lastPointsDelta,
            slowMoveLevel = if (settings.slowMoveAlertEnabled) session.slowMoveLevel() else 0,
            searchDepth = searchDepth,
            searchNodes = searchNodes,
            searchEngine = searchEngineName,
        )
    }

    private fun publish(persist: Boolean = true) {
        _state.value = buildState()
        if (persist) {
            if (session.phase == GamePhase.SETUP) {
                savedStateHandle.remove<String>(KEY_SNAPSHOT)
            } else {
                savedStateHandle[KEY_SNAPSHOT] = gson.toJson(session.snapshot())
            }
        }
    }

    override fun onCleared() {
        cancelAiSearch()
        tickerJob?.cancel()
        modelAdvisor.close()
        super.onCleared()
    }

    companion object {
        private const val KEY_SNAPSHOT = "gomoku_snapshot"
        private const val TICK_INTERVAL_MS = 500L
        private const val MODEL_TIMEOUT_MS = 30_000L
        private const val TACTICAL_ENGINE = "tactical"
    }
}
