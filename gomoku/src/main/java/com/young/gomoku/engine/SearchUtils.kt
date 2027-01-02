package com.young.gomoku.engine

internal object SearchUtils {
    fun encodeAround(board: Board, index: Int, dir: Int, centerStone: Stone): Int {
        val row = index / BOARD_SIZE
        val col = index % BOARD_SIZE
        val dr = Directions.DR[dir]
        val dc = Directions.DC[dir]
        var code = 0
        for (slot in 0..7) {
            val offset = PatternTable.NEIGHBOR_OFFSETS[slot]
            val r = row + dr * offset
            val c = col + dc * offset
            val digit = if (r !in 0 until BOARD_SIZE || c !in 0 until BOARD_SIZE) {
                2
            } else {
                val value = board.cells[r * BOARD_SIZE + c]
                when {
                    value == 0 -> 0
                    value == centerStone.value -> 1
                    else -> 2
                }
            }
            code += digit * PatternTable.POW3[slot]
        }
        return code
    }

    fun maxCategory(board: Board, index: Int, centerStone: Stone): Int {
        var max = PatternCategory.NONE
        for (dir in 0..3) {
            val category = PatternTable.category(encodeAround(board, index, dir, centerStone))
            if (category > max) max = category
        }
        return max
    }

    fun pointScore(board: Board, index: Int, centerStone: Stone): Int {
        var total = 0
        var fours = 0
        var threes = 0
        for (dir in 0..3) {
            val category = PatternTable.category(encodeAround(board, index, dir, centerStone))
            total += PatternTable.scoreForCategory(category)
            if (category >= PatternCategory.FOUR) fours++
            if (category == PatternCategory.OPEN_THREE) threes++
        }
        if (fours >= 2) total += 200_000
        if (fours >= 1 && threes >= 1) total += 100_000
        if (threes >= 2) total += 80_000
        return total
    }

    fun moveOrderingScore(
        board: Board,
        index: Int,
        side: Stone,
        ttMove: Int?,
        killers: IntArray?,
        history: Array<IntArray>,
    ): Int {
        if (ttMove == index) return 10_000_000
        val own = pointScore(board, index, side)
        val defense = pointScore(board, index, side.opponent)
        var score = own + defense * 9 / 10
        if (killers != null && (killers[0] == index || killers[1] == index)) {
            score += 500_000
        }
        score += history[side.value - 1][index] / 8
        // Prefer the centre slightly when shapes are equal.
        val row = index / BOARD_SIZE
        val col = index % BOARD_SIZE
        score += (14 - (kotlin.math.abs(row - CENTER) + kotlin.math.abs(col - CENTER)))
        return score
    }
}
