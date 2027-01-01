package com.young.gomoku.engine

object PatternCategory {
    const val NONE = 0
    const val CLOSED_TWO = 1
    const val OPEN_TWO = 2
    const val CLOSED_THREE = 3
    const val OPEN_THREE = 4
    const val FOUR = 5
    const val OPEN_FOUR = 6
    const val FIVE = 7
}

/**
 * 9-cell line pattern table: the centre cell is the stone being scored and the
 * 8 neighbours are encoded in base 3 (0 empty, 1 own, 2 opponent/blocker).
 * 3^8 = 6561 entries, precomputed once with the definitions from the plan.
 */
object PatternTable {
    const val SIZE = 6561
    val POW3 = intArrayOf(1, 3, 9, 27, 81, 243, 729, 2187, 6561)
    val NEIGHBOR_OFFSETS = intArrayOf(-4, -3, -2, -1, 1, 2, 3, 4)

    private val categories = IntArray(SIZE) { classify(decode(it)) }
    private val scores = IntArray(SIZE) { scoreForCategory(categories[it]) }

    fun category(code: Int): Int = categories[code]

    fun score(code: Int): Int = scores[code]

    fun scoreForCategory(category: Int): Int = when (category) {
        PatternCategory.FIVE -> 1_000_000
        PatternCategory.OPEN_FOUR -> 100_000
        PatternCategory.FOUR -> 10_000
        PatternCategory.OPEN_THREE -> 8_000
        PatternCategory.CLOSED_THREE -> 800
        PatternCategory.OPEN_TWO -> 500
        PatternCategory.CLOSED_TWO -> 50
        else -> 0
    }

    private fun decode(code: Int): CharArray {
        val chars = CharArray(9)
        var value = code
        for (slot in 0..7) {
            val digit = value % 3
            value /= 3
            chars[4 + NEIGHBOR_OFFSETS[slot]] = when (digit) {
                1 -> '1'
                2 -> '2'
                else -> '0'
            }
        }
        chars[4] = '1'
        return chars
    }

    private fun classify(chars: CharArray): Int {
        if (hasFive(chars)) return PatternCategory.FIVE
        if (isStraightFour(chars)) return PatternCategory.OPEN_FOUR
        if (hasWinningMove(chars)) return PatternCategory.FOUR
        if (canMakeOpenFour(chars)) return PatternCategory.OPEN_THREE
        if (canMakeFour(chars)) return PatternCategory.CLOSED_THREE
        if (canMakeOpenThree(chars)) return PatternCategory.OPEN_TWO
        if (canMakeClosedThree(chars)) return PatternCategory.CLOSED_TWO
        return PatternCategory.NONE
    }

    private fun hasFive(chars: CharArray): Boolean {
        for (start in 0..4) {
            var all = true
            for (offset in 0 until 5) {
                if (chars[start + offset] != '1') {
                    all = false
                    break
                }
            }
            if (all) return true
        }
        return false
    }

    private fun hasOverline(chars: CharArray): Boolean {
        for (start in 0..3) {
            var all = true
            for (offset in 0 until 6) {
                if (chars[start + offset] != '1') {
                    all = false
                    break
                }
            }
            if (all) return true
        }
        return false
    }

    private fun isStraightFour(chars: CharArray): Boolean {
        for (start in 0..3) {
            if (chars[start] == '0' &&
                chars[start + 1] == '1' &&
                chars[start + 2] == '1' &&
                chars[start + 3] == '1' &&
                chars[start + 4] == '1' &&
                chars[start + 5] == '0'
            ) {
                return true
            }
        }
        return false
    }

    private fun hasWinningMove(chars: CharArray): Boolean {
        for (index in chars.indices) {
            if (chars[index] != '0') continue
            chars[index] = '1'
            val wins = hasFive(chars) && !hasOverline(chars)
            chars[index] = '0'
            if (wins) return true
        }
        return false
    }

    private fun canMakeOpenFour(chars: CharArray): Boolean {
        for (index in chars.indices) {
            if (chars[index] != '0') continue
            chars[index] = '1'
            val ok = !hasFive(chars) && !hasOverline(chars) && isStraightFour(chars)
            chars[index] = '0'
            if (ok) return true
        }
        return false
    }

    private fun canMakeFour(chars: CharArray): Boolean {
        for (index in chars.indices) {
            if (chars[index] != '0') continue
            chars[index] = '1'
            val ok = !hasFive(chars) && !hasOverline(chars) && hasWinningMove(chars)
            chars[index] = '0'
            if (ok) return true
        }
        return false
    }

    private fun canMakeOpenThree(chars: CharArray): Boolean {
        for (index in chars.indices) {
            if (chars[index] != '0') continue
            chars[index] = '1'
            val ok = !hasFive(chars) && !hasOverline(chars) && canMakeOpenFour(chars)
            chars[index] = '0'
            if (ok) return true
        }
        return false
    }

    private fun canMakeClosedThree(chars: CharArray): Boolean {
        for (index in chars.indices) {
            if (chars[index] != '0') continue
            chars[index] = '1'
            val ok = !hasFive(chars) && !hasOverline(chars) && canMakeFour(chars)
            chars[index] = '0'
            if (ok) return true
        }
        return false
    }
}
