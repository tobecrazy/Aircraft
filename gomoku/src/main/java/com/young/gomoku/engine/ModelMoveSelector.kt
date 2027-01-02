package com.young.gomoku.engine

/**
 * Exact tactical resolution and candidate generation for the optional
 * on-device model opponent. Language models cannot be trusted with forced
 * sequences, so immediate wins and blocks are resolved here before the model
 * is consulted, and the model only chooses among strong candidate points.
 */
object ModelMoveSelector {

    /** How many candidate points the model may choose from. */
    const val DEFAULT_CANDIDATE_LIMIT = 8

    /**
     * Exact forced move for [side]: an immediate win, otherwise the block of
     * an immediate opponent win (preferring a block that also builds the
     * strongest own shape). Returns null when nothing is forced.
     */
    fun findForcedMove(board: Board, side: Stone): Point? {
        if (side == Stone.EMPTY) return null
        Rules.findImmediateWin(board, side)?.let { return it }
        var best: Point? = null
        var bestScore = Int.MIN_VALUE
        for (block in Rules.findImmediateWins(board, side.opponent)) {
            if (!Rules.isLegal(board, block.row, block.col, side)) continue
            val score = SearchUtils.pointScore(board, block.index, side)
            if (score > bestScore) {
                bestScore = score
                best = block
            }
        }
        return best
    }

    /**
     * Strongest empty neighbour points for [side], ranked by the shared
     * pattern score (own threats weighted slightly above defence, index
     * order breaking ties for determinism). An empty board yields the centre.
     */
    fun topCandidates(
        board: Board,
        side: Stone,
        limit: Int = DEFAULT_CANDIDATE_LIMIT,
    ): List<Point> {
        if (side == Stone.EMPTY || limit <= 0) return emptyList()
        if (board.moveCount == 0) return listOf(Point(CENTER, CENTER))
        data class Scored(val score: Int, val own: Int, val index: Int)
        val scored = ArrayList<Scored>()
        for (index in 0 until CELL_COUNT) {
            if (board.cells[index] != 0 || board.neighbors[index] == 0) continue
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            if (!Rules.isLegal(board, row, col, side)) continue
            val own = SearchUtils.pointScore(board, index, side)
            val defense = SearchUtils.pointScore(board, index, side.opponent)
            scored.add(Scored(own + defense * 9 / 10, own, index))
        }
        return scored
            .sortedWith(
                compareByDescending<Scored> { it.score }
                    .thenByDescending { it.own }
                    .thenBy { it.index }
            )
            .take(limit)
            .map { Point(it.index / BOARD_SIZE, it.index % BOARD_SIZE) }
    }
}
