package com.young.gomoku.ui

import com.young.gomoku.engine.Difficulty
import com.young.gomoku.engine.ForbiddenReason
import com.young.gomoku.engine.GameResult
import com.young.gomoku.engine.Point
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Stone
import com.young.gomoku.game.GamePhase
import com.young.gomoku.game.GomokuSettings

data class GomokuUiState(
    val phase: GamePhase = GamePhase.SETUP,
    val settings: GomokuSettings = GomokuSettings(),
    val ruleProfile: RuleProfile = RuleProfile.FREESTYLE,
    val difficulty: Difficulty = Difficulty.NORMAL,
    val humanStone: Stone = Stone.BLACK,
    val currentTurn: Stone = Stone.BLACK,
    val boardCells: List<Int> = List(225) { 0 },
    val lastMove: Point? = null,
    val winningLine: List<Point> = emptyList(),
    val forbiddenPoints: Map<Int, ForbiddenReason> = emptyMap(),
    val result: GameResult? = null,
    val aiThinking: Boolean = false,
    val aiModelName: String = "",
    val undoAvailable: Boolean = false,
    val undoCount: Int = 0,
    val gameDurationMs: Long = 0L,
    val blackThinkingMs: Long = 0L,
    val whiteThinkingMs: Long = 0L,
    val currentTurnElapsedMs: Long = 0L,
    val totalPoints: Int = 0,
    val lastPointsDelta: Int? = null,
    val slowMoveLevel: Int = 0,
    val searchDepth: Int = 0,
    val searchNodes: Long = 0L,
    val searchEngine: String? = null,
)
