package com.young.gomoku.engine

const val BOARD_SIZE = 15
const val CELL_COUNT = BOARD_SIZE * BOARD_SIZE
const val CENTER = 7

enum class Stone(val value: Int) {
    EMPTY(0),
    BLACK(1),
    WHITE(2);

    val opponent: Stone
        get() = when (this) {
            BLACK -> WHITE
            WHITE -> BLACK
            EMPTY -> EMPTY
        }

    companion object {
        fun fromValue(value: Int): Stone = when (value) {
            1 -> BLACK
            2 -> WHITE
            else -> EMPTY
        }
    }
}

data class Point(val row: Int, val col: Int) {
    val index: Int get() = row * BOARD_SIZE + col

    fun isValid(): Boolean = row in 0 until BOARD_SIZE && col in 0 until BOARD_SIZE

    fun coordinate(): String = "${('A'.code + col).toChar()}${row + 1}"

    companion object {
        fun ofIndex(index: Int): Point = Point(index / BOARD_SIZE, index % BOARD_SIZE)

        fun parse(coordinate: String): Point {
            val text = coordinate.trim().uppercase()
            require(text.length >= 2) { "Invalid coordinate: $coordinate" }
            val col = text[0] - 'A'
            val row = text.substring(1).toInt() - 1
            require(col in 0 until BOARD_SIZE && row in 0 until BOARD_SIZE) {
                "Coordinate out of range: $coordinate"
            }
            return Point(row, col)
        }
    }
}

data class Move(val row: Int, val col: Int, val stone: Stone) {
    val point: Point get() = Point(row, col)
}

enum class RuleProfile { FREESTYLE, RENJU }

enum class Difficulty { EASY, NORMAL, HARD }

enum class GameResult { BLACK_WIN, WHITE_WIN, DRAW }

object Directions {
    val DR = intArrayOf(0, 1, 1, 1)
    val DC = intArrayOf(1, 0, 1, -1)
}
