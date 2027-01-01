package com.young.gomoku.engine

enum class BookStatus { PROVEN_WIN, UNREFUTED, REFUTED, UNVERIFIED }

enum class BookCategory { WIN, FAVOURED, BALANCED, AVOID }

data class BookCandidate(
    val point: Point,
    val category: BookCategory,
    val statusByProfile: Map<RuleProfile, BookStatus> = emptyMap(),
)

data class OpeningRow(
    val w4: Point,
    val candidates: List<BookCandidate>,
    val statusByProfile: Map<RuleProfile, BookStatus> = emptyMap(),
)

data class Opening(
    val id: String,
    val nameEn: String,
    val nameZh: String,
    val direct: Boolean,
    val b3: Point,
    val minLevel: Difficulty,
    val source: String,
    val rows: List<OpeningRow>,
    val b3StatusByProfile: Map<RuleProfile, BookStatus> = emptyMap(),
    val verifiedProfiles: Set<RuleProfile> = emptySet(),
)

data class BookMove(
    val point: Point,
    val category: BookCategory,
    val status: BookStatus,
)

data class Normalization(
    val transformId: Int,
    val w2: Point,
    val b3: Point,
)

/**
 * Opening book framework: board coordinates are normalized to the H8 / H9 (direct)
 * or H8 / I9 (indirect) orientation before lookup, then the inverse transform is
 * applied to the chosen move. Every article-supplied entry is UNVERIFIED and is
 * excluded from runtime move selection until a solver records a status for the
 * exact rule profile.
 */
object OpeningBook {
    private val inverseTransforms = IntArray(8) { id ->
        (0..7).first { other ->
            val (ax, ay) = applyOffset(id, 1, 2)
            val (bx, by) = applyOffset(other, ax, ay)
            bx == 1 && by == 2
        }
    }

    fun applyOffset(id: Int, x: Int, y: Int): Pair<Int, Int> = when (id) {
        0 -> x to y
        1 -> -y to x
        2 -> -x to -y
        3 -> y to -x
        4 -> -x to y
        5 -> x to -y
        6 -> y to x
        else -> -y to -x
    }

    fun transformPoint(id: Int, point: Point): Point {
        val (x, y) = applyOffset(id, point.col - CENTER, point.row - CENTER)
        return Point(CENTER + y, CENTER + x)
    }

    fun inverseTransformId(id: Int): Int = inverseTransforms[id]

    fun inverseTransformPoint(id: Int, point: Point): Point =
        transformPoint(inverseTransforms[id], point)

    fun normalize(b1: Point, w2: Point, b3: Point): Normalization? {
        if (b1 != Point(CENTER, CENTER)) return null
        val w2dx = w2.col - CENTER
        val w2dy = w2.row - CENTER
        if (maxOf(kotlin.math.abs(w2dx), kotlin.math.abs(w2dy)) != 1) return null
        val b3dx = b3.col - CENTER
        val b3dy = b3.row - CENTER
        if (kotlin.math.abs(b3dx) > 2 || kotlin.math.abs(b3dy) > 2) return null

        val direct = w2dx == 0 || w2dy == 0
        val targetX = if (direct) 0 else 1
        val targetY = 1

        for (id in 0..7) {
            val (tx, ty) = applyOffset(id, w2dx, w2dy)
            if (tx != targetX || ty != targetY) continue
            val (bx, by) = applyOffset(id, b3dx, b3dy)
            val canonical = if (direct) bx >= 0 else bx >= by
            if (!canonical) continue
            return Normalization(id, Point(CENTER + ty, CENTER + tx), Point(CENTER + by, CENTER + bx))
        }
        return null
    }

    fun isSelectable(status: BookStatus?): Boolean =
        status == BookStatus.PROVEN_WIN || status == BookStatus.UNREFUTED

    fun selectableCandidates(row: OpeningRow, profile: RuleProfile): List<BookCandidate> =
        row.candidates
            .filter { isSelectable(it.statusByProfile[profile]) }
            .sortedBy { if (it.statusByProfile[profile] == BookStatus.PROVEN_WIN) 0 else 1 }

    fun selectableB3(openings: List<Opening>, profile: RuleProfile): List<Opening> =
        openings
            .filter { isSelectable(it.b3StatusByProfile[profile]) }
            .sortedBy { if (it.b3StatusByProfile[profile] == BookStatus.PROVEN_WIN) 0 else 1 }

    fun bookCandidates(
        board: Board,
        sideToMove: Stone,
        difficulty: Difficulty,
    ): List<BookMove> {
        if (difficulty == Difficulty.EASY) return emptyList()
        if (board.moveCount < 2) return emptyList()
        val history = board.moveHistory()
        if (history[0].stone != Stone.BLACK || history[1].stone != Stone.WHITE) return emptyList()
        val b1 = history[0].point
        val w2 = history[1].point
        if (b1 != Point(CENTER, CENTER)) return emptyList()
        val profile = board.ruleProfile
        val direct = w2.col == CENTER || w2.row == CENTER
        if (maxOf(kotlin.math.abs(w2.col - CENTER), kotlin.math.abs(w2.row - CENTER)) != 1) {
            return emptyList()
        }

        if (board.moveCount == 2) {
            if (sideToMove != Stone.BLACK) return emptyList()
            val eligible = selectableB3(
                Openings.all.filter { it.direct == direct && it.minLevel <= difficulty },
                profile,
            )
            if (eligible.isEmpty()) return emptyList()
            val result = LinkedHashMap<Int, BookMove>()
            val targetX = if (direct) 0 else 1
            val targetY = 1
            val w2dx = w2.col - CENTER
            val w2dy = w2.row - CENTER
            for (id in 0..7) {
                val (tx, ty) = applyOffset(id, w2dx, w2dy)
                if (tx != targetX || ty != targetY) continue
                for (opening in eligible) {
                    val point = inverseTransformPoint(id, opening.b3)
                    if (!point.isValid() || !board.isEmpty(point.row, point.col)) continue
                    if (!safetyCheck(board, point, sideToMove)) continue
                    result[point.index] = BookMove(
                        point = point,
                        category = BookCategory.WIN,
                        status = opening.b3StatusByProfile[profile] ?: BookStatus.UNVERIFIED,
                    )
                }
            }
            return result.values.toList()
        }

        val b3 = history[2].point
        if (history[2].stone != Stone.BLACK) return emptyList()
        val norm = normalize(b1, w2, b3) ?: return emptyList()
        val opening = Openings.all.firstOrNull {
            it.direct == direct && it.b3 == norm.b3 && it.verifiedProfiles.contains(profile)
        } ?: return emptyList()

        if (board.moveCount == 3) {
            if (sideToMove != Stone.WHITE) return emptyList()
            val result = ArrayList<BookMove>()
            for (row in opening.rows) {
                val status = row.statusByProfile[profile] ?: continue
                if (!isSelectable(status)) continue
                val point = inverseTransformPoint(norm.transformId, row.w4)
                if (point.isValid() && safetyCheck(board, point, sideToMove)) {
                    result.add(BookMove(point, BookCategory.BALANCED, status))
                }
            }
            return result
        }

        if (board.moveCount == 4) {
            if (sideToMove != Stone.BLACK) return emptyList()
            val w4 = history[3].point
            if (history[3].stone != Stone.WHITE) return emptyList()
            val normalizedW4 = transformPoint(norm.transformId, w4)
            val row = opening.rows.firstOrNull { it.w4 == normalizedW4 } ?: return emptyList()
            return selectableCandidates(row, profile).mapNotNull { candidate ->
                val point = inverseTransformPoint(norm.transformId, candidate.point)
                if (!point.isValid() || !safetyCheck(board, point, sideToMove)) return@mapNotNull null
                BookMove(
                    point = point,
                    category = candidate.category,
                    status = candidate.statusByProfile[profile] ?: BookStatus.UNVERIFIED,
                )
            }
        }
        return emptyList()
    }

    fun selectBookMove(
        board: Board,
        sideToMove: Stone,
        difficulty: Difficulty,
    ): BookMove? = bookCandidates(board, sideToMove, difficulty).firstOrNull()

    fun safetyCheck(board: Board, point: Point, side: Stone): Boolean {
        if (!point.isValid() || !board.isEmpty(point.row, point.col)) return false
        if (!Rules.isLegal(board, point.row, point.col, side)) return false
        val ownWins = Rules.findImmediateWins(board, side)
        if (ownWins.isNotEmpty() && ownWins.none { it == point }) return false
        val opponentWins = Rules.findImmediateWins(board, side.opponent)
        if (opponentWins.isNotEmpty() && opponentWins.none { it == point }) return false
        return true
    }
}
