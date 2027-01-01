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
     * Asks the model for a legal move. Returns null when the model cannot
     * answer; the caller then falls back to the search engine.
     */
    suspend fun suggestMove(
        board: Board,
        side: Stone,
        ruleProfile: RuleProfile,
        modelName: String,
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
    ): Point? = null

    override fun close() = Unit
}

private val MOVE_REGEX = Regex("""(?i)(?<![A-Za-z])([A-O])\s*([1-9]|1[0-5])(?![0-9A-Za-z])""")

internal fun buildGomokuPrompt(board: Board, side: Stone, ruleProfile: RuleProfile): String {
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
    builder.append(". Reply with only the coordinate, for example H8.")
    return builder.toString()
}

/**
 * Extracts the first legal coordinate from the model's reply. Accepts forms
 * such as "H8", "h8." or "Best move: H8"; illegal or occupied points are skipped.
 */
internal fun parseModelMove(reply: String?, board: Board, side: Stone): Point? {
    if (reply.isNullOrBlank()) return null
    for (match in MOVE_REGEX.findAll(reply)) {
        val col = match.groupValues[1].uppercase()[0] - 'A'
        val row = match.groupValues[2].toInt() - 1
        if (row !in 0 until BOARD_SIZE || col !in 0 until BOARD_SIZE) continue
        if (!board.isEmpty(row, col)) continue
        if (!Rules.isLegal(board, row, col, side)) continue
        return Point(row, col)
    }
    return null
}
