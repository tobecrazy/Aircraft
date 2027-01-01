package com.young.gomoku.engine

/**
 * Bounded VCF / VCT threat search. Both run against their own deadline and node
 * budget; a timeout or cancellation returns null ("not proven").
 */
internal class ThreatSearch(
    private val board: Board,
    private val deadlineNanos: Long,
    private val isCancelled: () -> Boolean,
    private val clock: () -> Long = { System.nanoTime() },
    private val maxNodes: Long = 200_000L,
) {
    var nodes: Long = 0L
        private set
    var timedOut: Boolean = false
        private set

    fun findVcfWinMove(attacker: Stone, depth: Int): Point? = findWinMove(attacker, depth, allowThree = false)

    fun findVctWinMove(attacker: Stone, depth: Int): Point? = findWinMove(attacker, depth, allowThree = true)

    private fun findWinMove(attacker: Stone, depth: Int, allowThree: Boolean): Point? {
        if (depth <= 0 || stopped()) return null
        val immediate = Rules.findImmediateWin(board, attacker)
        if (immediate != null) return immediate
        if (Rules.findImmediateWin(board, attacker.opponent) != null) return null
        for (index in forcingCandidates(attacker, allowThree)) {
            if (stopped()) return null
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            if (!Rules.isLegal(board, row, col, attacker)) continue
            if (attackMoveWins(attacker, index, depth, allowThree)) return Point.ofIndex(index)
        }
        return null
    }

    private fun findWinFromTurn(attacker: Stone, depth: Int, allowThree: Boolean): Boolean {
        if (depth <= 0 || stopped()) return false
        if (Rules.findImmediateWin(board, attacker) != null) return true
        if (Rules.findImmediateWin(board, attacker.opponent) != null) return false
        for (index in forcingCandidates(attacker, allowThree)) {
            if (stopped()) return false
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            if (!Rules.isLegal(board, row, col, attacker)) continue
            if (attackMoveWins(attacker, index, depth, allowThree)) return true
        }
        return false
    }

    private fun attackMoveWins(attacker: Stone, index: Int, depth: Int, allowThree: Boolean): Boolean {
        if (!enterNode()) return false
        val row = index / BOARD_SIZE
        val col = index % BOARD_SIZE
        val defender = attacker.opponent
        board.place(row, col, attacker)
        try {
            if (board.winningLineAt(row, col, attacker) != null) return true
            if (Rules.findImmediateWin(board, defender) != null) return false
            val wins = Rules.findImmediateWins(board, attacker)
            if (wins.size >= 2) return true
            if (wins.size == 1) {
                val block = wins[0]
                if (!Rules.isLegal(board, block.row, block.col, defender)) return true
                board.place(block, defender)
                try {
                    if (board.winningLineAt(block.row, block.col, defender) != null) return false
                    return findWinFromTurn(attacker, depth - 1, allowThree)
                } finally {
                    board.undo()
                }
            }
            if (!allowThree || depth <= 1) return false
            val openFourMoves = findOpenFourMoves(attacker)
            if (openFourMoves.isEmpty()) return false
            val defensePoints = collectDefensePoints(openFourMoves, attacker)
            val counterFours = forcingCandidates(defender, allowThree = false)
            for (point in counterFours) defensePoints.add(Point.ofIndex(point))
            var sawDefense = false
            for (point in defensePoints) {
                if (stopped()) return false
                if (!Rules.isLegal(board, point.row, point.col, defender)) continue
                sawDefense = true
                board.place(point, defender)
                try {
                    if (board.winningLineAt(point.row, point.col, defender) != null) return false
                    if (!findWinFromTurn(attacker, depth - 1, allowThree)) return false
                } finally {
                    board.undo()
                }
            }
            return sawDefense || defensePoints.isEmpty()
        } finally {
            board.undo()
        }
    }

    private fun findOpenFourMoves(attacker: Stone): List<Int> {
        val result = ArrayList<Int>()
        for (index in 0 until CELL_COUNT) {
            if ((index and 15) == 0 && stopped()) return result
            if (board.cells[index] != 0 || board.neighbors[index] == 0) continue
            if (SearchUtils.maxCategory(board, index, attacker) < PatternCategory.FOUR) continue
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            if (!Rules.isLegal(board, row, col, attacker)) continue
            board.place(row, col, attacker)
            val wins = try {
                if (board.winningLineAt(row, col, attacker) != null) 0
                else Rules.findImmediateWins(board, attacker).size
            } finally {
                board.undo()
            }
            if (wins >= 2) result.add(index)
        }
        return result
    }

    private fun collectDefensePoints(openFourMoves: List<Int>, attacker: Stone): LinkedHashSet<Point> {
        val points = LinkedHashSet<Point>()
        for (move in openFourMoves) {
            val row = move / BOARD_SIZE
            val col = move % BOARD_SIZE
            board.place(row, col, attacker)
            try {
                points.add(Point(row, col))
                for (win in Rules.findImmediateWins(board, attacker)) points.add(win)
            } finally {
                board.undo()
            }
        }
        return points
    }

    private fun forcingCandidates(attacker: Stone, allowThree: Boolean): List<Int> {
        val minCategory = if (allowThree) PatternCategory.OPEN_THREE else PatternCategory.FOUR
        val result = ArrayList<Int>()
        for (index in 0 until CELL_COUNT) {
            if ((index and 15) == 0 && stopped()) break
            if (board.cells[index] != 0 || board.neighbors[index] == 0) continue
            if (SearchUtils.maxCategory(board, index, attacker) >= minCategory) result.add(index)
        }
        result.sortByDescending { SearchUtils.pointScore(board, it, attacker) }
        return result
    }

    private fun enterNode(): Boolean {
        nodes++
        if (nodes >= maxNodes) {
            timedOut = true
            return false
        }
        if ((nodes and 31L) == 0L && clock() > deadlineNanos) {
            timedOut = true
            return false
        }
        return true
    }

    private fun stopped(): Boolean {
        if (isCancelled()) {
            timedOut = true
            return true
        }
        if (nodes >= maxNodes || clock() > deadlineNanos) {
            timedOut = true
            return true
        }
        return false
    }
}
