package com.young.gomoku.ai

import com.young.gomoku.engine.BOARD_SIZE
import com.young.gomoku.engine.Board
import com.young.gomoku.engine.Point
import com.young.gomoku.engine.RuleProfile
import com.young.gomoku.engine.Rules
import com.young.gomoku.engine.Stone

/**
 * Optional on-device language model that can choose the AI's move. When no
 * local model is installed the game falls back to the built-in search engine.
 */
interface GomokuModelAdvisor {
    /** False when this device cannot run on-device models at all. */
    val isSupported: Boolean

    /** Installed chat model file name, or null when none is usable. */
    fun installedModelName(): String?

    /**
     * Asks the model for a legal move among [candidates]. Returns null when
     * the model cannot answer; the caller then falls back to the search engine.
     */
    suspend fun suggestMove(
        board: Board,
        side: Stone,
        ruleProfile: RuleProfile,
        modelName: String,
        candidates: List<Point>,
    ): Point?

    fun close()
}

object DisabledGomokuModelAdvisor : GomokuModelAdvisor {
    override val isSupported: Boolean = false
    override fun installedModelName(): String? = null
    override suspend fun suggestMove(
        board: Board,
        side: Stone,
        ruleProfile: RuleProfile,
        modelName: String,
        candidates: List<Point>,
    ): Point? = null
    override fun close() = Unit
}

private val MOVE_REGEX = Regex("""(?i)(?<![A-Za-z])([A-O])\s*([1-9]|1[0-5])(?![0-9A-Za-z])""")

internal fun buildGomokuPrompt(
    board: Board,
    side: Stone,
    ruleProfile: RuleProfile,
    candidates: List<Point> = emptyList(),
): String {
    val builder = StringBuilder()
    builder.append("You are playing Gomoku (five in a row) as ")
    builder.append(if (side == Stone.BLACK) "Black (X)" else "White (O)")
    builder.append(".\n")
    builder.append(
        if (ruleProfile == RuleProfile.RENJU) {
            "Rules: Renju. Black must make exactly five and may not play overline, double-four or double-three. White wins with five or more.\n"
        } else {
            "Rules: Free-style. Either side wins with five or more in a row.\n"
        }
    )
    builder.append("Board: rows 1-15 top to bottom, columns A-O left to right. X = Black, O = White, . = empty.\n")
    builder.append("   ")
    for (col in 0 until BOARD_SIZE) {
        builder.append(('A' + col)).append(' ')
    }
    builder.append('\n')
    for (row in 0 until BOARD_SIZE) {
        builder.append(row + 1).append(if (row < 9) "  " else " ")
        for (col in 0 until BOARD_SIZE) {
            builder.append(
                when (Stone.fromValue(board.cells[row * BOARD_SIZE + col])) {
                    Stone.BLACK -> 'X'
                    Stone.WHITE -> 'O'
                    Stone.EMPTY -> '.'
                }
            ).append(' ')
        }
        builder.append('\n')
    }
    builder.append("Choose one legal empty point for ")
    builder.append(if (side == Stone.BLACK) "Black" else "White")
    builder.append(".\n")
    if (candidates.isNotEmpty()) {
        builder.append("Consider only these candidate points: ")
        builder.append(candidates.joinToString(", ") { it.coordinate() })
        builder.append(".\n")
    }
    builder.append("First briefly compare the candidates (at most 5 short lines), ")
    builder.append("then output ONLY the coordinate of your chosen point on the last line, for example:\nH8")
    return builder.toString()
}

/**
 * Extracts the chosen coordinate from the model's reply. The instructed answer
 * is the LAST coordinate in the reply (earlier mentions are usually the
 * model's analysis of other points). When [candidates] is non-empty only
 * points from that list are accepted; illegal or occupied points are skipped.
 */
internal fun parseModelMove(
    reply: String?,
    board: Board,
    side: Stone,
    candidates: List<Point> = emptyList(),
): Point? {
    if (reply.isNullOrBlank()) return null
    for (match in MOVE_REGEX.findAll(reply).toList().reversed()) {
        val col = match.groupValues[1].uppercase()[0] - 'A'
        val row = match.groupValues[2].toInt() - 1
        if (row !in 0 until BOARD_SIZE || col !in 0 until BOARD_SIZE) continue
        val point = Point(row, col)
        if (candidates.isNotEmpty() && point !in candidates) continue
        if (!board.isEmpty(row, col)) continue
        if (!Rules.isLegal(board, row, col, side)) continue
        return point
    }
    return null
}
