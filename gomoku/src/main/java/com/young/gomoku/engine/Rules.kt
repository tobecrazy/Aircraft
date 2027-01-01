package com.young.gomoku.engine

enum class ForbiddenReason { NONE, OVERLINE, DOUBLE_FOUR, DOUBLE_THREE }

object Rules {
    private const val MAX_THREE_RECURSION = 8

    fun isLegal(board: Board, row: Int, col: Int, stone: Stone): Boolean {
        if (stone == Stone.EMPTY || !board.isEmpty(row, col)) return false
        if (board.ruleProfile == RuleProfile.RENJU && stone == Stone.BLACK) {
            return forbiddenReason(board, row, col) == ForbiddenReason.NONE
        }
        return true
    }

    /**
     * Renju forbidden-move detection for Black at (row, col), following the
     * RIF order: exact five wins, then overline, double-four, double-three.
     * The stone is placed and removed around the check.
     */
    fun forbiddenReason(board: Board, row: Int, col: Int, depth: Int = 0): ForbiddenReason {
        if (board.ruleProfile != RuleProfile.RENJU || !Point(row, col).isValid()) return ForbiddenReason.NONE
        if (!board.isEmpty(row, col)) return ForbiddenReason.NONE
        board.place(row, col, Stone.BLACK)
        try {
            if (hasExactFiveAnyDirection(board, row, col, Stone.BLACK)) return ForbiddenReason.NONE
            if (hasOverlineAnyDirection(board, row, col, Stone.BLACK)) return ForbiddenReason.OVERLINE

            var fourCount = 0
            for (dir in 0..3) {
                fourCount += countFoursInDirection(board, row, col, dir)
                if (fourCount >= 2) return ForbiddenReason.DOUBLE_FOUR
            }

            var threeCount = 0
            for (dir in 0..3) {
                threeCount += countRealThreesInDirection(board, row, col, dir, depth)
                if (threeCount >= 2) return ForbiddenReason.DOUBLE_THREE
            }
            return ForbiddenReason.NONE
        } finally {
            board.undo()
        }
    }

    /** True when placing [stone] at (row, col) would complete a legal five. */
    fun wouldWinAt(board: Board, row: Int, col: Int, stone: Stone): Boolean {
        if (stone == Stone.EMPTY || !Point(row, col).isValid() || !board.isEmpty(row, col)) return false
        val own = stone.value
        for (dir in 0..3) {
            val dr = Directions.DR[dir]
            val dc = Directions.DC[dir]
            var length = 1
            var r = row + dr
            var c = col + dc
            while (r in 0 until BOARD_SIZE && c in 0 until BOARD_SIZE && board.cellAt(r, c) == own) {
                length++
                r += dr
                c += dc
            }
            r = row - dr
            c = col - dc
            while (r in 0 until BOARD_SIZE && c in 0 until BOARD_SIZE && board.cellAt(r, c) == own) {
                length++
                r -= dr
                c -= dc
            }
            val wins = when {
                board.ruleProfile == RuleProfile.FREESTYLE -> length >= 5
                stone == Stone.WHITE -> length >= 5
                else -> length == 5
            }
            if (wins) return true
        }
        return false
    }

    fun findImmediateWins(board: Board, stone: Stone): List<Point> {
        if (stone == Stone.EMPTY) return emptyList()
        val result = ArrayList<Point>()
        for (index in 0 until CELL_COUNT) {
            if (board.cells[index] != 0 || board.neighbors[index] == 0) continue
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            if (wouldWinAt(board, row, col, stone)) result.add(Point(row, col))
        }
        return result
    }

    fun findImmediateWin(board: Board, stone: Stone): Point? =
        findImmediateWins(board, stone).firstOrNull()

    fun hasExactFiveAnyDirection(board: Board, row: Int, col: Int, stone: Stone): Boolean {
        for (dir in 0..3) {
            if (runLength(board, row, col, dir, stone) == 5) return true
        }
        return false
    }

    fun hasOverlineAnyDirection(board: Board, row: Int, col: Int, stone: Stone): Boolean {
        for (dir in 0..3) {
            if (runLength(board, row, col, dir, stone) >= 6) return true
        }
        return false
    }

    fun hasFiveAnyDirection(board: Board, row: Int, col: Int, stone: Stone): Boolean {
        for (dir in 0..3) {
            val length = runLength(board, row, col, dir, stone)
            val wins = if (board.ruleProfile == RuleProfile.FREESTYLE || stone == Stone.WHITE) {
                length >= 5
            } else {
                length == 5
            }
            if (wins) return true
        }
        return false
    }

    fun runLength(board: Board, row: Int, col: Int, dir: Int, stone: Stone): Int {
        val own = stone.value
        val dr = Directions.DR[dir]
        val dc = Directions.DC[dir]
        var count = 1
        var r = row + dr
        var c = col + dc
        while (r in 0 until BOARD_SIZE && c in 0 until BOARD_SIZE && board.cellAt(r, c) == own) {
            count++
            r += dr
            c += dc
        }
        r = row - dr
        c = col - dc
        while (r in 0 until BOARD_SIZE && c in 0 until BOARD_SIZE && board.cellAt(r, c) == own) {
            count++
            r -= dr
            c -= dc
        }
        return count
    }

    private data class LineView(val cells: IntArray, val position: Int)

    private fun lineThrough(board: Board, row: Int, col: Int, dir: Int): LineView {
        val dr = Directions.DR[dir]
        val dc = Directions.DC[dir]
        var startR = row
        var startC = col
        while (startR - dr in 0 until BOARD_SIZE && startC - dc in 0 until BOARD_SIZE) {
            startR -= dr
            startC -= dc
        }
        val cells = ArrayList<Int>()
        var r = startR
        var c = startC
        var position = -1
        while (r in 0 until BOARD_SIZE && c in 0 until BOARD_SIZE) {
            if (r == row && c == col) position = cells.size
            cells.add(r * BOARD_SIZE + c)
            r += dr
            c += dc
        }
        return LineView(cells.toIntArray(), position)
    }

    private fun countFoursInDirection(board: Board, row: Int, col: Int, dir: Int): Int {
        val view = lineThrough(board, row, col, dir)
        val line = view.cells
        val p = view.position
        val fourSets = HashSet<Int>()
        for (start in (p - 4)..p) {
            if (start < 0 || start + 5 > line.size) continue
            var emptyCount = 0
            var emptyPos = -1
            var blackCount = 0
            val stones = IntArray(4)
            var valid = true
            for (k in start until start + 5) {
                val value = board.cellAt(line[k])
                when (value) {
                    0 -> {
                        emptyCount++
                        emptyPos = k
                    }
                    1 -> {
                        if (blackCount < 4) stones[blackCount] = line[k]
                        blackCount++
                    }
                    else -> {
                        valid = false
                        break
                    }
                }
            }
            if (!valid || blackCount != 4 || emptyCount != 1) continue
            val emptyCell = line[emptyPos]
            val emptyRow = emptyCell / BOARD_SIZE
            val emptyCol = emptyCell % BOARD_SIZE
            board.place(emptyRow, emptyCol, Stone.BLACK)
            val runLength = runLength(board, emptyRow, emptyCol, dir, Stone.BLACK)
            board.undo()
            if (runLength == 5) {
                fourSets.add(packFour(stones))
            }
        }
        return fourSets.size
    }

    private fun countRealThreesInDirection(
        board: Board,
        row: Int,
        col: Int,
        dir: Int,
        depth: Int,
    ): Int {
        val view = lineThrough(board, row, col, dir)
        val line = view.cells
        val p = view.position
        val threeSets = HashSet<Int>()
        for (q in line.indices) {
            val qCell = line[q]
            if (board.cellAt(qCell) != 0) continue
            val qRow = qCell / BOARD_SIZE
            val qCol = qCell % BOARD_SIZE
            board.place(qRow, qCol, Stone.BLACK)
            val makesFive = hasFiveAnyDirection(board, qRow, qCol, Stone.BLACK)
            val straightFourStones = if (makesFive) null else straightFourContaining(board, line, p)
            board.undo()
            if (makesFive || straightFourStones == null) continue
            if (depth < MAX_THREE_RECURSION && forbiddenReason(board, qRow, qCol, depth + 1) != ForbiddenReason.NONE) {
                continue
            }
            val threeStones = straightFourStones.filter { it != qCell }.toIntArray()
            if (threeStones.size == 3) {
                threeSets.add(packThree(threeStones))
            }
        }
        return threeSets.size
    }

    /** Returns the 4 black cells of an open four in this line that contains [p], or null. */
    private fun straightFourContaining(board: Board, line: IntArray, p: Int): IntArray? {
        for (start in maxOf(0, p - 3)..minOf(p, line.size - 4)) {
            var allBlack = true
            for (k in start until start + 4) {
                if (board.cellAt(line[k]) != 1) {
                    allBlack = false
                    break
                }
            }
            if (!allBlack) continue
            if (start - 1 < 0 || start + 4 >= line.size) continue
            if (board.cellAt(line[start - 1]) != 0 || board.cellAt(line[start + 4]) != 0) continue
            // Both ends must make an exact five, not an overline.
            val leftBeyondBlocked = start - 2 >= 0 && board.cellAt(line[start - 2]) == 1
            val rightBeyondBlocked = start + 5 < line.size && board.cellAt(line[start + 5]) == 1
            if (leftBeyondBlocked || rightBeyondBlocked) continue
            return IntArray(4) { line[start + it] }
        }
        return null
    }

    private fun packFour(stones: IntArray): Int {
        val sorted = stones.sortedArray()
        return (sorted[0] shl 24) or (sorted[1] shl 16) or (sorted[2] shl 8) or sorted[3]
    }

    private fun packThree(stones: IntArray): Int {
        val sorted = stones.sortedArray()
        return (sorted[0] shl 16) or (sorted[1] shl 8) or sorted[2]
    }
}
