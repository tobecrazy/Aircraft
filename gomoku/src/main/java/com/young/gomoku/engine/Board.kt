package com.young.gomoku.engine

import java.util.Random

object BoardGeometry {
    val lines: Array<IntArray>
    val cellLines: Array<IntArray>
    val zobrist: LongArray

    init {
        val built = ArrayList<IntArray>()

        for (row in 0 until BOARD_SIZE) {
            built.add(IntArray(BOARD_SIZE) { col -> row * BOARD_SIZE + col })
        }
        for (col in 0 until BOARD_SIZE) {
            built.add(IntArray(BOARD_SIZE) { row -> row * BOARD_SIZE + col })
        }
        for (row in 0 until BOARD_SIZE) {
            for (col in 0 until BOARD_SIZE) {
                if (row == 0 || col == 0) {
                    val line = ArrayList<Int>()
                    var r = row
                    var c = col
                    while (r < BOARD_SIZE && c < BOARD_SIZE) {
                        line.add(r * BOARD_SIZE + c)
                        r++
                        c++
                    }
                    if (line.size >= 5) built.add(line.toIntArray())
                }
                if (row == 0 || col == BOARD_SIZE - 1) {
                    val line = ArrayList<Int>()
                    var r = row
                    var c = col
                    while (r < BOARD_SIZE && c >= 0) {
                        line.add(r * BOARD_SIZE + c)
                        r++
                        c--
                    }
                    if (line.size >= 5) built.add(line.toIntArray())
                }
            }
        }
        lines = built.toTypedArray()

        val perCell = Array(CELL_COUNT) { ArrayList<Int>(4) }
        for (lineId in lines.indices) {
            for (cell in lines[lineId]) perCell[cell].add(lineId)
        }
        cellLines = Array(CELL_COUNT) { perCell[it].toIntArray() }

        val random = Random(0x5EEDC0DEL)
        zobrist = LongArray(2 * CELL_COUNT) { random.nextLong() }
    }
}

/**
 * 15x15 board with incremental line scores and Zobrist hashing. All mutations
 * happen through [place] / [undo], so the hash and scores always match the stones.
 */
class Board(val ruleProfile: RuleProfile = RuleProfile.FREESTYLE) {
    val cells = IntArray(CELL_COUNT)
    private val history = IntArray(CELL_COUNT)
    private val historyStone = IntArray(CELL_COUNT)
    val neighbors = IntArray(CELL_COUNT)
    var moveCount: Int = 0
        private set
    var hash: Long = 0L
        private set

    private val lineScores = Array(2) { IntArray(BoardGeometry.lines.size) }
    private val totalScores = IntArray(2)

    fun copy(): Board {
        val copy = Board(ruleProfile)
        cells.copyInto(copy.cells)
        history.copyInto(copy.history)
        historyStone.copyInto(copy.historyStone)
        neighbors.copyInto(copy.neighbors)
        copy.moveCount = moveCount
        copy.hash = hash
        for (player in 0..1) {
            lineScores[player].copyInto(copy.lineScores[player])
            copy.totalScores[player] = totalScores[player]
        }
        return copy
    }

    fun clear() {
        cells.fill(0)
        history.fill(0)
        historyStone.fill(0)
        neighbors.fill(0)
        moveCount = 0
        hash = 0L
        for (player in 0..1) {
            lineScores[player].fill(0)
            totalScores[player] = 0
        }
    }

    fun cellAt(index: Int): Int = cells[index]

    fun cellAt(row: Int, col: Int): Int =
        if (row in 0 until BOARD_SIZE && col in 0 until BOARD_SIZE) cells[row * BOARD_SIZE + col] else 2

    fun stoneAt(row: Int, col: Int): Stone =
        if (row in 0 until BOARD_SIZE && col in 0 until BOARD_SIZE) {
            Stone.fromValue(cells[row * BOARD_SIZE + col])
        } else {
            Stone.EMPTY
        }

    fun isEmpty(row: Int, col: Int): Boolean =
        row in 0 until BOARD_SIZE && col in 0 until BOARD_SIZE && cells[row * BOARD_SIZE + col] == 0

    fun place(row: Int, col: Int, stone: Stone): Boolean {
        if (stone == Stone.EMPTY || !isEmpty(row, col)) return false
        val index = row * BOARD_SIZE + col
        cells[index] = stone.value
        history[moveCount] = index
        historyStone[moveCount] = stone.value
        moveCount++
        hash = hash xor BoardGeometry.zobrist[(stone.value - 1) * CELL_COUNT + index]
        updateNeighbors(row, col, +1)
        recomputeCellLines(index)
        return true
    }

    fun place(point: Point, stone: Stone): Boolean = place(point.row, point.col, stone)

    fun undo(): Move? {
        if (moveCount == 0) return null
        moveCount--
        val index = history[moveCount]
        val stone = Stone.fromValue(historyStone[moveCount])
        val row = index / BOARD_SIZE
        val col = index % BOARD_SIZE
        cells[index] = 0
        hash = hash xor BoardGeometry.zobrist[(stone.value - 1) * CELL_COUNT + index]
        updateNeighbors(row, col, -1)
        recomputeCellLines(index)
        return Move(row, col, stone)
    }

    fun lastMove(): Move? {
        if (moveCount == 0) return null
        val index = history[moveCount - 1]
        return Move(index / BOARD_SIZE, index % BOARD_SIZE, Stone.fromValue(historyStone[moveCount - 1]))
    }

    fun moveAt(ply: Int): Move {
        val index = history[ply]
        return Move(index / BOARD_SIZE, index % BOARD_SIZE, Stone.fromValue(historyStone[ply]))
    }

    fun moveHistory(): List<Move> = List(moveCount) { moveAt(it) }

    fun scoreFor(stone: Stone): Int = totalScores[stone.value - 1]

    /** Static evaluation from the point of view of [sideToMove]. */
    fun evaluate(sideToMove: Stone): Int {
        if (sideToMove == Stone.EMPTY) return 0
        val opponent = sideToMove.opponent
        return totalScores[sideToMove.value - 1] - totalScores[opponent.value - 1]
    }

    /** Returns the winning stones when the stone just placed at (row, col) wins. */
    fun winningLineAt(row: Int, col: Int, stone: Stone): List<Point>? {
        if (stone == Stone.EMPTY || !Point(row, col).isValid()) return null
        val own = stone.value
        for (dir in 0..3) {
            val dr = Directions.DR[dir]
            val dc = Directions.DC[dir]
            var startR = row
            var startC = col
            while (inBounds(startR - dr, startC - dc) &&
                cells[(startR - dr) * BOARD_SIZE + (startC - dc)] == own
            ) {
                startR -= dr
                startC -= dc
            }
            val points = ArrayList<Point>()
            var r = startR
            var c = startC
            while (inBounds(r, c) && cells[r * BOARD_SIZE + c] == own) {
                points.add(Point(r, c))
                r += dr
                c += dc
            }
            val length = points.size
            val wins = when {
                ruleProfile == RuleProfile.FREESTYLE -> length >= 5
                stone == Stone.WHITE -> length >= 5
                else -> length == 5
            }
            if (wins) return points
        }
        return null
    }

    fun findWinningLine(stone: Stone): List<Point>? {
        if (stone == Stone.EMPTY) return null
        for (index in 0 until CELL_COUNT) {
            if (cells[index] != stone.value) continue
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            val line = winningLineAt(row, col, stone)
            if (line != null) return line
        }
        return null
    }

    private fun inBounds(row: Int, col: Int): Boolean =
        row in 0 until BOARD_SIZE && col in 0 until BOARD_SIZE

    private fun updateNeighbors(row: Int, col: Int, delta: Int) {
        val rowStart = maxOf(0, row - 2)
        val rowEnd = minOf(BOARD_SIZE - 1, row + 2)
        val colStart = maxOf(0, col - 2)
        val colEnd = minOf(BOARD_SIZE - 1, col + 2)
        for (r in rowStart..rowEnd) {
            for (c in colStart..colEnd) {
                neighbors[r * BOARD_SIZE + c] += delta
            }
        }
    }

    private fun recomputeCellLines(index: Int) {
        val affected = BoardGeometry.cellLines[index]
        for (lineId in affected) {
            val line = BoardGeometry.lines[lineId]
            for (player in 1..2) {
                val newScore = scoreLine(line, player)
                totalScores[player - 1] += newScore - lineScores[player - 1][lineId]
                lineScores[player - 1][lineId] = newScore
            }
        }
    }

    private fun scoreLine(line: IntArray, playerValue: Int): Int {
        var total = 0
        for (position in line.indices) {
            if (cells[line[position]] != playerValue) continue
            var code = 0
            for (slot in 0..7) {
                val offset = PatternTable.NEIGHBOR_OFFSETS[slot]
                val neighborPosition = position + offset
                val digit = if (neighborPosition !in line.indices) {
                    2
                } else {
                    val value = cells[line[neighborPosition]]
                    when {
                        value == 0 -> 0
                        value == playerValue -> 1
                        else -> 2
                    }
                }
                code += digit * PatternTable.POW3[slot]
            }
            total += PatternTable.score(code)
        }
        return total
    }
}
