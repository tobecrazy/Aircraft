package com.young.gomoku.game

import com.young.gomoku.engine.BOARD_SIZE
import com.young.gomoku.engine.Board
import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.ForbiddenReason
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.Move
import com.young.gomoku.engine.Point
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Rules
import com.young.gomoku.engine.Stone

enum class GamePhase { SETUP, PLAYING, PAUSED, FINISHED }

sealed interface PlayOutcome {
    data object Ignored : PlayOutcome
    data object Invalid : PlayOutcome
    data class Forbidden(val reason: ForbiddenReason) : PlayOutcome
    data class Placed(val move: Move, val result: GameResult?) : PlayOutcome
}

sealed interface UndoOutcome {
    data object NotAllowed : UndoOutcome
    data object UndoneDuringAiThinking : UndoOutcome
    data object UndonePair : UndoOutcome
}

data class SavedMove(val row: Int, val col: Int, val stone: Int)

data class GomokuSnapshot(
    val ruleProfile: String,
    val difficulty: String,
    val humanStone: Int,
    val moves: List<SavedMove>,
    val phase: String,
    val currentTurn: Int,
    val undoCount: Int,
    val thinkingBlack: Long,
    val thinkingWhite: Long,
    val activeDurationMs: Long,
    val currentTurnElapsedMs: Long,
    val completedTurnDurations: List<Long>,
    val result: String?,
    val lastPointsDelta: Int?,
    val totalPoints: Int,
    val userPaused: Boolean,
    val gameId: Long,
    val winningLine: List<Int>,
)

/**
 * Pure game session: board, rules, undo rules, monotonic clocks and points.
 * Every mutating method takes [nowMs] from a monotonic clock so tests can
 * drive time deterministically; pauses and background time are excluded.
 */
class GomokuSession {
    var ruleProfile: RuleProfile = RuleProfile.FREESTYLE
        private set
    var difficulty: Difficulty = Difficulty.NORMAL
        private set
    var humanStone: Stone = Stone.BLACK
        private set
    var board: Board = Board(RuleProfile.FREESTYLE)
        private set
    var phase: GamePhase = GamePhase.SETUP
        private set
    var currentTurn: Stone = Stone.BLACK
        private set
    var undoCount: Int = 0
        private set
    var thinkingMsBlack: Long = 0L
        private set
    var thinkingMsWhite: Long = 0L
        private set
    var activeDurationMs: Long = 0L
        private set
    var currentTurnElapsedMs: Long = 0L
        private set
    val completedTurnDurationsMs: MutableList<Long> = ArrayList()
    var result: GameResult? = null
        private set
    var lastPointsDelta: Int? = null
        private set
    var winningLine: List<Point> = emptyList()
        private set
    var totalPoints: Int = 0
        private set
    var userPaused: Boolean = false
        private set
    var appActive: Boolean = true
        private set
    var gameId: Long = 0L
        private set
    var moveVersion: Long = 0L
        private set
    private var lastTickMs: Long = 0L

    fun startGame(
        ruleProfile: RuleProfile,
        difficulty: Difficulty,
        humanStone: Stone,
        nowMs: Long,
        initialPoints: Int,
    ) {
        this.ruleProfile = ruleProfile
        this.difficulty = difficulty
        this.humanStone = humanStone
        board = Board(ruleProfile)
        phase = GamePhase.PLAYING
        currentTurn = Stone.BLACK
        undoCount = 0
        thinkingMsBlack = 0L
        thinkingMsWhite = 0L
        activeDurationMs = 0L
        currentTurnElapsedMs = 0L
        completedTurnDurationsMs.clear()
        result = null
        lastPointsDelta = null
        winningLine = emptyList()
        totalPoints = initialPoints
        userPaused = false
        appActive = true
        gameId++
        moveVersion++
        lastTickMs = nowMs
    }

    fun initializePoints(points: Int) {
        totalPoints = points.coerceAtLeast(0)
    }

    fun tick(nowMs: Long) {
        val delta = (nowMs - lastTickMs).coerceAtLeast(0L)
        lastTickMs = nowMs
        if (phase == GamePhase.PLAYING && !userPaused && appActive) {
            activeDurationMs += delta
            currentTurnElapsedMs += delta
        }
    }

    fun setUserPaused(paused: Boolean, nowMs: Long) {
        tick(nowMs)
        if (phase == GamePhase.FINISHED || phase == GamePhase.SETUP) return
        userPaused = paused
        phase = if (paused) GamePhase.PAUSED else GamePhase.PLAYING
        lastTickMs = nowMs
    }

    fun setAppActive(active: Boolean, nowMs: Long) {
        tick(nowMs)
        appActive = active
        lastTickMs = nowMs
    }

    fun playHuman(row: Int, col: Int, nowMs: Long): PlayOutcome {
        tick(nowMs)
        if (phase != GamePhase.PLAYING || userPaused || currentTurn != humanStone) {
            return PlayOutcome.Ignored
        }
        if (!Point(row, col).isValid() || !board.isEmpty(row, col)) return PlayOutcome.Invalid
        if (board.ruleProfile == RuleProfile.RENJU && humanStone == Stone.BLACK) {
            val reason = Rules.forbiddenReason(board, row, col)
            if (reason != ForbiddenReason.NONE) {
                finishGame(if (humanStone == Stone.BLACK) GameResult.WHITE_WIN else GameResult.BLACK_WIN, nowMs)
                return PlayOutcome.Forbidden(reason)
            }
        }
        return placeMove(row, col, humanStone, nowMs)
    }

    fun playAi(row: Int, col: Int, nowMs: Long): PlayOutcome {
        tick(nowMs)
        if (phase != GamePhase.PLAYING || userPaused || currentTurn == humanStone) {
            return PlayOutcome.Ignored
        }
        if (!Point(row, col).isValid() || !board.isEmpty(row, col)) return PlayOutcome.Invalid
        if (board.ruleProfile == RuleProfile.RENJU && currentTurn == Stone.BLACK) {
            if (Rules.forbiddenReason(board, row, col) != ForbiddenReason.NONE) {
                return PlayOutcome.Invalid
            }
        }
        return placeMove(row, col, currentTurn, nowMs)
    }

    private fun placeMove(row: Int, col: Int, stone: Stone, nowMs: Long): PlayOutcome {
        tick(nowMs)
        board.place(row, col, stone)
        moveVersion++
        val elapsed = currentTurnElapsedMs
        if (stone == Stone.BLACK) {
            thinkingMsBlack += elapsed
        } else {
            thinkingMsWhite += elapsed
        }
        completedTurnDurationsMs.add(elapsed)
        currentTurnElapsedMs = 0L
        lastTickMs = nowMs
        val line = board.winningLineAt(row, col, stone)
        if (line != null) {
            winningLine = line
            finishGame(if (stone == Stone.BLACK) GameResult.BLACK_WIN else GameResult.WHITE_WIN, nowMs)
            return PlayOutcome.Placed(Move(row, col, stone), result)
        }
        if (board.moveCount >= BOARD_SIZE * BOARD_SIZE) {
            finishGame(GameResult.DRAW, nowMs)
            return PlayOutcome.Placed(Move(row, col, stone), result)
        }
        currentTurn = stone.opponent
        return PlayOutcome.Placed(Move(row, col, stone), null)
    }

    private fun finishGame(gameResult: GameResult, nowMs: Long) {
        if (phase == GamePhase.FINISHED) return
        tick(nowMs)
        result = gameResult
        phase = GamePhase.FINISHED
        userPaused = false
        val delta = PointsCalculator.delta(
            difficulty = difficulty,
            result = gameResult,
            humanStone = humanStone,
            undoCount = undoCount,
            completedTurnDurationsMs = completedTurnDurationsMs,
        )
        lastPointsDelta = delta
        totalPoints = PointsCalculator.apply(totalPoints, delta)
    }

    fun resign(nowMs: Long) {
        if (phase != GamePhase.PLAYING && phase != GamePhase.PAUSED) return
        val loss = if (humanStone == Stone.BLACK) GameResult.WHITE_WIN else GameResult.BLACK_WIN
        finishGame(loss, nowMs)
    }

    fun canUndo(): Boolean {
        if (phase != GamePhase.PLAYING || userPaused) return false
        val last = board.lastMove() ?: return false
        return when {
            last.stone == humanStone && currentTurn != humanStone -> true
            last.stone != humanStone -> {
                if (board.moveCount == 1 && last.stone == Stone.BLACK) {
                    false
                } else {
                    board.moveCount >= 2 && board.moveAt(board.moveCount - 2).stone == humanStone
                }
            }
            else -> false
        }
    }

    fun undo(nowMs: Long): UndoOutcome {
        tick(nowMs)
        if (!canUndo()) return UndoOutcome.NotAllowed
        val last = board.lastMove() ?: return UndoOutcome.NotAllowed
        if (last.stone == humanStone && currentTurn != humanStone) {
            board.undo()
            currentTurn = humanStone
            currentTurnElapsedMs = 0L
            undoCount++
            moveVersion++
            lastTickMs = nowMs
            return UndoOutcome.UndoneDuringAiThinking
        }
        board.undo()
        board.undo()
        currentTurn = humanStone
        currentTurnElapsedMs = 0L
        undoCount++
        moveVersion++
        lastTickMs = nowMs
        return UndoOutcome.UndonePair
    }

    fun thinkingMsFor(stone: Stone): Long {
        val completed = if (stone == Stone.BLACK) thinkingMsBlack else thinkingMsWhite
        return completed
    }

    fun slowMoveLevel(): Int {
        if (phase != GamePhase.PLAYING || userPaused || !appActive || currentTurn != humanStone) return 0
        if (currentTurnElapsedMs < 30_000L) return 0
        return (currentTurnElapsedMs / 30_000L).toInt()
    }

    fun leaveGame(nowMs: Long) {
        tick(nowMs)
        phase = GamePhase.SETUP
        userPaused = false
        appActive = true
        result = null
        lastPointsDelta = null
        winningLine = emptyList()
        currentTurnElapsedMs = 0L
        lastTickMs = nowMs
    }

    fun snapshot(): GomokuSnapshot = GomokuSnapshot(
        ruleProfile = ruleProfile.name,
        difficulty = difficulty.name,
        humanStone = humanStone.value,
        moves = board.moveHistory().map { SavedMove(it.row, it.col, it.stone.value) },
        phase = phase.name,
        currentTurn = currentTurn.value,
        undoCount = undoCount,
        thinkingBlack = thinkingMsBlack,
        thinkingWhite = thinkingMsWhite,
        activeDurationMs = activeDurationMs,
        currentTurnElapsedMs = currentTurnElapsedMs,
        completedTurnDurations = completedTurnDurationsMs.toList(),
        result = result?.name,
        lastPointsDelta = lastPointsDelta,
        totalPoints = totalPoints,
        userPaused = userPaused,
        gameId = gameId,
        winningLine = winningLine.map { it.index },
    )

    fun restore(snapshot: GomokuSnapshot, nowMs: Long): Boolean {
        val rule = runCatching { RuleProfile.valueOf(snapshot.ruleProfile) }.getOrNull() ?: return false
        val diff = runCatching { Difficulty.valueOf(snapshot.difficulty) }.getOrNull() ?: return false
        val human = Stone.fromValue(snapshot.humanStone)
        if (human == Stone.EMPTY) return false
        if (snapshot.winningLine.any { it !in 0 until BOARD_SIZE * BOARD_SIZE }) return false
        val restoredBoard = Board(rule)
        for (move in snapshot.moves) {
            val stone = Stone.fromValue(move.stone)
            if (stone == Stone.EMPTY || !restoredBoard.place(move.row, move.col, stone)) return false
        }
        ruleProfile = rule
        difficulty = diff
        humanStone = human
        board = restoredBoard
        phase = runCatching { GamePhase.valueOf(snapshot.phase) }.getOrDefault(GamePhase.SETUP)
        currentTurn = Stone.fromValue(snapshot.currentTurn).let {
            if (it == Stone.EMPTY) Stone.BLACK else it
        }
        undoCount = snapshot.undoCount
        thinkingMsBlack = snapshot.thinkingBlack
        thinkingMsWhite = snapshot.thinkingWhite
        activeDurationMs = snapshot.activeDurationMs
        currentTurnElapsedMs = snapshot.currentTurnElapsedMs
        completedTurnDurationsMs.clear()
        completedTurnDurationsMs.addAll(snapshot.completedTurnDurations)
        result = snapshot.result?.let { runCatching { GameResult.valueOf(it) }.getOrNull() }
        lastPointsDelta = snapshot.lastPointsDelta
        totalPoints = snapshot.totalPoints
        userPaused = snapshot.userPaused
        appActive = true
        gameId = snapshot.gameId
        moveVersion++
        winningLine = snapshot.winningLine.map { Point.ofIndex(it) }
        lastTickMs = nowMs
        return true
    }
}
