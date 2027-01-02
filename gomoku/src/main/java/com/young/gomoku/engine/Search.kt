package com.young.gomoku.engine

import kotlin.random.Random

enum class RandomnessMode { NONE, WEIGHTED_TOP3, NEAR_EQUAL }

data class SearchConfig(
    val difficulty: Difficulty,
    val modelName: String,
    val maxDepth: Int,
    val maxCandidates: Int,
    val timeLimitMs: Long,
    val useVcf: Boolean,
    val vcfDepth: Int,
    val vcfBudgetMs: Long,
    val useVct: Boolean,
    val vctDepth: Int,
    val vctBudgetMs: Long,
    val usePvs: Boolean,
    val randomness: RandomnessMode,
)

object DifficultySettings {
    fun config(difficulty: Difficulty): SearchConfig = when (difficulty) {
        Difficulty.EASY -> SearchConfig(
            difficulty = difficulty,
            modelName = "search",
            maxDepth = 2,
            maxCandidates = 8,
            timeLimitMs = 300,
            useVcf = false,
            vcfDepth = 0,
            vcfBudgetMs = 0,
            useVct = false,
            vctDepth = 0,
            vctBudgetMs = 0,
            usePvs = false,
            randomness = RandomnessMode.WEIGHTED_TOP3,
        )
        Difficulty.NORMAL -> SearchConfig(
            difficulty = difficulty,
            modelName = "search+vcf+vct",
            maxDepth = 6,
            maxCandidates = 14,
            timeLimitMs = 1000,
            useVcf = true,
            vcfDepth = 6,
            vcfBudgetMs = 400,
            useVct = true,
            vctDepth = 4,
            vctBudgetMs = 200,
            usePvs = false,
            randomness = RandomnessMode.NEAR_EQUAL,
        )
        Difficulty.HARD -> SearchConfig(
            difficulty = difficulty,
            modelName = "search-pvs+vcf+vct",
            maxDepth = 12,
            maxCandidates = 20,
            timeLimitMs = 3000,
            useVcf = true,
            vcfDepth = 12,
            vcfBudgetMs = 900,
            useVct = true,
            vctDepth = 8,
            vctBudgetMs = 900,
            usePvs = true,
            randomness = RandomnessMode.NONE,
        )
    }
}

data class SearchResult(
    val move: Point?,
    val depth: Int,
    val nodes: Long,
    val score: Int = 0,
    val provenWin: Boolean = false,
    val timedOut: Boolean = false,
    val elapsedMs: Long = 0L,
    val bookUsed: Boolean = false,
    val engine: String = "search",
)

private const val WIN_SCORE = 10_000_000
private const val INF_SCORE = 50_000_000
private const val WHITE_TURN_KEY = 0x5A5A5A5A5A5A5A5AL
private const val FLAG_EXACT = 0
private const val FLAG_LOWER = 1
private const val FLAG_UPPER = 2
private const val QUIESCENCE_DEPTH = 6

private class SearchStopped : RuntimeException(null, null, false, false)

private data class TTEntry(val depth: Int, val score: Int, val flag: Int, val bestMove: Int)

private data class RootIteration(
    val bestMove: Int,
    val bestScore: Int,
    val scored: List<Pair<Int, Int>>,
)

private class SearchContext(
    val deadlineNanos: Long,
    val isCancelled: () -> Boolean,
    val clock: () -> Long,
) {
    var nodes: Long = 0L
    var timedOut: Boolean = false

    fun visit() {
        nodes++
        if ((nodes and 63L) == 0L) checkpoint()
    }

    fun checkpoint() {
        if (isCancelled()) throw SearchStopped()
        if (clock() > deadlineNanos) {
            timedOut = true
            throw SearchStopped()
        }
    }

    /** Non-throwing deadline probe for setup loops that cannot unwind a search frame. */
    fun expired(): Boolean {
        if (isCancelled()) return true
        if (clock() > deadlineNanos) {
            timedOut = true
            return true
        }
        return false
    }
}

open class SearchEngine {

    open fun search(
        board: Board,
        sideToMove: Stone,
        config: SearchConfig,
        random: Random = Random.Default,
        isCancelled: () -> Boolean = { false },
        clock: () -> Long = { System.nanoTime() },
    ): SearchResult {
        if (sideToMove == Stone.EMPTY) return SearchResult(null, 0, 0)
        val startNanos = clock()
        val elapsedMs = { (clock() - startNanos) / 1_000_000L }
        val work = board.copy()
        val ctx = SearchContext(startNanos + config.timeLimitMs * 1_000_000L, isCancelled, clock)

        val winNow = Rules.findImmediateWin(work, sideToMove)
        if (winNow != null) {
            return SearchResult(winNow, 0, 0, WIN_SCORE, provenWin = true, elapsedMs = elapsedMs(), engine = "win")
        }

        val opponentWins = Rules.findImmediateWins(work, sideToMove.opponent)
        if (opponentWins.isNotEmpty()) {
            val legalBlocks = opponentWins.filter { Rules.isLegal(work, it.row, it.col, sideToMove) }
            if (legalBlocks.isNotEmpty()) {
                val best = legalBlocks.maxByOrNull { SearchUtils.pointScore(work, it.index, sideToMove) } ?: legalBlocks.first()
                return SearchResult(best, 0, 0, 0, elapsedMs = elapsedMs(), engine = "block")
            }
            // The only block is forbidden for Black: the position is lost. Search
            // still returns a legal move below when one exists.
        }

        val openFour = findOpenFourMove(work, sideToMove, ctx)
        if (openFour != null) {
            return SearchResult(
                Point.ofIndex(openFour),
                1,
                0,
                WIN_SCORE - 2,
                provenWin = true,
                elapsedMs = elapsedMs(),
                engine = "open-four",
            )
        }

        if (config.useVcf && !isCancelled()) {
            val deadline = minOf(ctx.deadlineNanos, clock() + config.vcfBudgetMs * 1_000_000L)
            val threat = ThreatSearch(work, deadline, isCancelled, clock)
            val move = threat.findVcfWinMove(sideToMove, config.vcfDepth)
            if (move != null && !threat.timedOut && !isCancelled()) {
                return SearchResult(
                    move,
                    0,
                    threat.nodes,
                    WIN_SCORE - 10,
                    provenWin = true,
                    elapsedMs = elapsedMs(),
                    engine = "vcf",
                )
            }
        }

        if (config.useVct && !isCancelled()) {
            val deadline = minOf(ctx.deadlineNanos, clock() + config.vctBudgetMs * 1_000_000L)
            val threat = ThreatSearch(work, deadline, isCancelled, clock)
            val move = threat.findVctWinMove(sideToMove, config.vctDepth)
            if (move != null && !threat.timedOut && !isCancelled()) {
                return SearchResult(
                    move,
                    0,
                    threat.nodes,
                    WIN_SCORE - 20,
                    provenWin = false,
                    elapsedMs = elapsedMs(),
                    engine = "vct",
                )
            }
        }

        val bookMove = OpeningBook.selectBookMove(work, sideToMove, config.difficulty)
        if (bookMove != null) {
            return SearchResult(
                bookMove.point,
                0,
                0,
                0,
                elapsedMs = elapsedMs(),
                bookUsed = true,
                engine = "book",
            )
        }

        val rootMoves = generateRootMoves(work, sideToMove, config, ctx)
        if (rootMoves.isEmpty()) {
            val fallback = (0 until CELL_COUNT).firstOrNull { index ->
                work.cells[index] == 0 &&
                    Rules.isLegal(work, index / BOARD_SIZE, index % BOARD_SIZE, sideToMove)
            }
            return SearchResult(
                fallback?.let { Point.ofIndex(it) },
                0,
                ctx.nodes,
                -WIN_SCORE,
                timedOut = ctx.timedOut,
                elapsedMs = elapsedMs(),
                engine = "no-move",
            )
        }

        var bestMoveIdx = rootMoves.first()
        var bestScore = 0
        var completedDepth = 0
        var scored: List<Pair<Int, Int>> = listOf(bestMoveIdx to 0)
        val tt = HashMap<Long, TTEntry>()
        val history = Array(2) { IntArray(CELL_COUNT) }
        val killers = Array(64) { IntArray(2) { -1 } }

        for (depth in 1..config.maxDepth) {
            if (isCancelled()) break
            val ordered = ArrayList<Int>(rootMoves.size)
            ordered.add(bestMoveIdx)
            for (move in rootMoves) if (move != bestMoveIdx) ordered.add(move)
            try {
                val iteration = searchRoot(work, sideToMove, depth, ordered, config, ctx, tt, history, killers)
                if (!ctx.timedOut && !isCancelled()) {
                    completedDepth = depth
                    bestMoveIdx = iteration.bestMove
                    bestScore = iteration.bestScore
                    scored = iteration.scored
                    if (bestScore >= WIN_SCORE - 1000 || bestScore <= -WIN_SCORE + 1000) break
                }
            } catch (stopped: SearchStopped) {
                break
            }
        }

        val chosen = when (config.randomness) {
            RandomnessMode.NONE -> bestMoveIdx
            RandomnessMode.NEAR_EQUAL -> chooseNear(scored, bestMoveIdx, 48, random)
            RandomnessMode.WEIGHTED_TOP3 -> chooseWeightedTop3(scored, bestMoveIdx, random)
        }
        return SearchResult(
            move = Point.ofIndex(chosen),
            depth = completedDepth,
            nodes = ctx.nodes,
            score = bestScore,
            provenWin = false,
            timedOut = ctx.timedOut,
            elapsedMs = elapsedMs(),
            bookUsed = false,
            engine = if (config.usePvs) "search-pvs" else "search",
        )
    }

    private fun searchRoot(
        board: Board,
        side: Stone,
        depth: Int,
        rootMoves: List<Int>,
        config: SearchConfig,
        ctx: SearchContext,
        tt: MutableMap<Long, TTEntry>,
        history: Array<IntArray>,
        killers: Array<IntArray>,
    ): RootIteration {
        var alpha = -INF_SCORE
        val beta = INF_SCORE
        var bestScore = -INF_SCORE
        var bestMove = rootMoves.first()
        val scored = ArrayList<Pair<Int, Int>>(rootMoves.size)
        var first = true
        for (index in rootMoves) {
            ctx.checkpoint()
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            board.place(row, col, side)
            val score = try {
                if (board.winningLineAt(row, col, side) != null) {
                    WIN_SCORE - 1
                } else if (config.usePvs && !first) {
                    val reduced = -negamax(board, side.opponent, depth - 1, -alpha - 1, -alpha, 1, config, ctx, tt, history, killers)
                    if (reduced > alpha) {
                        -negamax(board, side.opponent, depth - 1, -beta, -alpha, 1, config, ctx, tt, history, killers)
                    } else {
                        reduced
                    }
                } else {
                    -negamax(board, side.opponent, depth - 1, -beta, -alpha, 1, config, ctx, tt, history, killers)
                }
            } finally {
                board.undo()
            }
            scored.add(index to score)
            if (score > bestScore) {
                bestScore = score
                bestMove = index
            }
            if (score > alpha) alpha = score
            first = false
        }
        return RootIteration(bestMove, bestScore, scored)
    }

    private fun negamax(
        board: Board,
        side: Stone,
        depth: Int,
        alphaIn: Int,
        betaIn: Int,
        ply: Int,
        config: SearchConfig,
        ctx: SearchContext,
        tt: MutableMap<Long, TTEntry>,
        history: Array<IntArray>,
        killers: Array<IntArray>,
    ): Int {
        ctx.visit()
        val key = board.hash xor (if (side == Stone.WHITE) WHITE_TURN_KEY else 0L)
        val entry = tt[key]
        var alpha = alphaIn
        var beta = betaIn
        var ttMove = -1
        if (entry != null) {
            ttMove = entry.bestMove
            if (entry.depth >= depth) {
                val ttScore = mateFromTT(entry.score, ply)
                when (entry.flag) {
                    FLAG_EXACT -> return ttScore
                    FLAG_LOWER -> if (ttScore > alpha) alpha = ttScore
                    FLAG_UPPER -> if (ttScore < beta) beta = ttScore
                }
                if (alpha >= beta) return ttScore
            }
        }
        if (depth <= 0) return quiescence(board, side, alpha, beta, ply, QUIESCENCE_DEPTH, ctx)

        val moves = generateMoves(board, side, config, ctx, ply, ttMove, killers, history)
        ctx.checkpoint()
        if (moves.isEmpty()) {
            return if (board.moveCount >= CELL_COUNT) 0 else -WIN_SCORE + ply
        }
        val alphaOrig = alpha
        val betaOrig = beta
        var bestScore = -INF_SCORE
        var bestMove = moves.first()
        var first = true
        var moveIndex = 0
        val kill = if (ply < killers.size) killers[ply] else null
        for (index in moves) {
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            // Late quiet moves only: forcing moves never reach the general list.
            val reduce = config.usePvs && depth >= 3 && moveIndex >= 3 &&
                SearchUtils.maxCategory(board, index, side) < PatternCategory.FOUR &&
                SearchUtils.maxCategory(board, index, side.opponent) < PatternCategory.FOUR
            val childDepth = if (reduce) depth - 2 else depth - 1
            board.place(row, col, side)
            val score = try {
                if (board.winningLineAt(row, col, side) != null) {
                    WIN_SCORE - (ply + 1)
                } else if (config.usePvs && !first) {
                    val reduced = -negamax(board, side.opponent, childDepth, -alpha - 1, -alpha, ply + 1, config, ctx, tt, history, killers)
                    if (reduced > alpha) {
                        -negamax(board, side.opponent, depth - 1, -beta, -alpha, ply + 1, config, ctx, tt, history, killers)
                    } else {
                        reduced
                    }
                } else {
                    -negamax(board, side.opponent, childDepth, -beta, -alpha, ply + 1, config, ctx, tt, history, killers)
                }
            } finally {
                board.undo()
            }
            moveIndex++
            first = false
            if (score > bestScore) {
                bestScore = score
                bestMove = index
            }
            if (score > alpha) alpha = score
            if (alpha >= beta) {
                if (kill != null) {
                    if (kill[0] != index) {
                        kill[1] = kill[0]
                        kill[0] = index
                    }
                }
                history[side.value - 1][index] += depth * depth
                break
            }
        }
        val flag = when {
            bestScore <= alphaOrig -> FLAG_UPPER
            bestScore >= betaOrig -> FLAG_LOWER
            else -> FLAG_EXACT
        }
        if (tt.size < 200_000) tt[key] = TTEntry(depth, mateToTT(bestScore, ply), flag, bestMove)
        return bestScore
    }

    /**
     * Forcing-line resolution at the horizon: an immediate win wins at once,
     * and a five threat by the opponent forces block-only continuation, so a
     * deep open four or double four is no longer missed at the leaf.
     */
    private fun quiescence(
        board: Board,
        side: Stone,
        alphaIn: Int,
        betaIn: Int,
        ply: Int,
        qdepth: Int,
        ctx: SearchContext,
    ): Int {
        ctx.visit()
        val ownWins = Rules.findImmediateWins(board, side)
        if (ownWins.isNotEmpty()) return WIN_SCORE - (ply + 1)
        if (qdepth <= 0) return board.evaluate(side)
        val opponentWins = Rules.findImmediateWins(board, side.opponent)
        if (opponentWins.isEmpty()) return board.evaluate(side)
        val blocks = ArrayList<Int>(opponentWins.size)
        for (point in opponentWins) {
            if (Rules.isLegal(board, point.row, point.col, side)) blocks.add(point.index)
        }
        if (blocks.isEmpty()) return -WIN_SCORE + ply
        var alpha = alphaIn
        var beta = betaIn
        var best = -INF_SCORE
        for (index in blocks) {
            board.place(index / BOARD_SIZE, index % BOARD_SIZE, side)
            val score = try {
                -quiescence(board, side.opponent, -betaIn, -alpha, ply + 1, qdepth - 1, ctx)
            } finally {
                board.undo()
            }
            if (score > best) best = score
            if (score > alpha) alpha = score
            if (alpha >= beta) break
        }
        return best
    }

    /** Mate scores are ply-relative; shift them so TT entries stay valid at any ply. */
    private fun mateToTT(score: Int, ply: Int): Int = when {
        score >= WIN_SCORE - 1000 -> score + ply
        score <= -(WIN_SCORE - 1000) -> score - ply
        else -> score
    }

    private fun mateFromTT(score: Int, ply: Int): Int = when {
        score >= WIN_SCORE - 1000 -> score - ply
        score <= -(WIN_SCORE - 1000) -> score + ply
        else -> score
    }

    private fun generateMoves(
        board: Board,
        side: Stone,
        config: SearchConfig,
        ctx: SearchContext,
        ply: Int,
        ttMove: Int,
        killers: Array<IntArray>,
        history: Array<IntArray>,
    ): List<Int> {
        val ownWins = Rules.findImmediateWins(board, side)
        if (ownWins.isNotEmpty()) return ownWins.map { it.index }
        val opponentWins = Rules.findImmediateWins(board, side.opponent)
        if (opponentWins.isNotEmpty()) {
            val blocks = ArrayList<Int>()
            for (point in opponentWins) {
                if (Rules.isLegal(board, point.row, point.col, side)) blocks.add(point.index)
            }
            // Empty means the side cannot legally block and loses.
            return blocks
        }
        if (board.moveCount == 0) return listOf(CENTER * BOARD_SIZE + CENTER)
        if (ctx.expired()) return emptyList()
        val raw = ArrayList<Int>()
        for (index in 0 until CELL_COUNT) {
            if ((index and 15) == 0 && ctx.expired()) return emptyList()
            if (board.cells[index] == 0 && board.neighbors[index] > 0) raw.add(index)
        }
        if (raw.isEmpty()) return emptyList()
        val kill = if (ply < killers.size) killers[ply] else null
        val scored = raw.map { index ->
            index to SearchUtils.moveOrderingScore(board, index, side, ttMove, kill, history)
        }.sortedByDescending { it.second }
        val needLegal = board.ruleProfile == RuleProfile.RENJU && side == Stone.BLACK
        val result = ArrayList<Int>(minOf(scored.size, config.maxCandidates))
        for ((index, _) in scored) {
            if (needLegal) {
                if (ctx.expired()) return emptyList()
                if (!Rules.isLegal(board, index / BOARD_SIZE, index % BOARD_SIZE, side)) continue
            }
            result.add(index)
            if (result.size >= config.maxCandidates) break
        }
        return result
    }

    private fun generateRootMoves(
        board: Board,
        side: Stone,
        config: SearchConfig,
        ctx: SearchContext,
    ): List<Int> {
        if (board.moveCount == 0) return listOf(CENTER * BOARD_SIZE + CENTER)
        if (ctx.expired()) return emptyList()
        val raw = ArrayList<Int>()
        for (index in 0 until CELL_COUNT) {
            if ((index and 15) == 0 && ctx.expired()) return emptyList()
            if (board.cells[index] == 0 && board.neighbors[index] > 0) raw.add(index)
        }
        if (raw.isEmpty()) return emptyList()
        val scored = raw.map { index ->
            index to SearchUtils.moveOrderingScore(board, index, side, null, null, Array(2) { IntArray(CELL_COUNT) })
        }.sortedByDescending { it.second }
        val needLegal = board.ruleProfile == RuleProfile.RENJU && side == Stone.BLACK
        val limited = ArrayList<Int>(minOf(scored.size, config.maxCandidates))
        for ((index, _) in scored) {
            if (needLegal) {
                if (ctx.expired()) return emptyList()
                if (!Rules.isLegal(board, index / BOARD_SIZE, index % BOARD_SIZE, side)) continue
            }
            limited.add(index)
            if (limited.size >= config.maxCandidates) break
        }
        val opponentThreats = findOpenFourCreatingMoves(board, side.opponent, ctx)
        if (opponentThreats.isEmpty() || limited.size <= 1) return limited
        val defenses = ArrayList<Int>()
        for (index in limited) {
            if (ctx.expired()) return emptyList()
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            board.place(row, col, side)
            val valid = try {
                when {
                    board.winningLineAt(row, col, side) != null -> true
                    Rules.findImmediateWins(board, side).isNotEmpty() -> true
                    else -> findOpenFourCreatingMoves(board, side.opponent, ctx).isEmpty()
                }
            } finally {
                board.undo()
            }
            if (valid) defenses.add(index)
        }
        return if (defenses.isEmpty()) limited else defenses
    }

    private fun findOpenFourMove(board: Board, side: Stone, ctx: SearchContext): Int? {
        var bestIndex = -1
        var bestScore = Int.MIN_VALUE
        for (index in 0 until CELL_COUNT) {
            if ((index and 15) == 0 && ctx.expired()) return null
            if (board.cells[index] != 0 || board.neighbors[index] == 0) continue
            if (SearchUtils.maxCategory(board, index, side) < PatternCategory.FOUR) continue
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            if (!Rules.isLegal(board, row, col, side)) continue
            board.place(row, col, side)
            val wins = try {
                if (board.winningLineAt(row, col, side) != null) 0
                else Rules.findImmediateWins(board, side).size
            } finally {
                board.undo()
            }
            if (wins >= 2) {
                val score = SearchUtils.pointScore(board, index, side)
                if (score > bestScore) {
                    bestScore = score
                    bestIndex = index
                }
            }
        }
        return if (bestIndex >= 0) bestIndex else null
    }

    private fun findOpenFourCreatingMoves(board: Board, stone: Stone, ctx: SearchContext): List<Int> {
        val result = ArrayList<Int>()
        for (index in 0 until CELL_COUNT) {
            if ((index and 15) == 0 && ctx.expired()) return result
            if (board.cells[index] != 0 || board.neighbors[index] == 0) continue
            if (SearchUtils.maxCategory(board, index, stone) < PatternCategory.FOUR) continue
            val row = index / BOARD_SIZE
            val col = index % BOARD_SIZE
            if (!Rules.isLegal(board, row, col, stone)) continue
            board.place(row, col, stone)
            val wins = try {
                if (board.winningLineAt(row, col, stone) != null) 0
                else Rules.findImmediateWins(board, stone).size
            } finally {
                board.undo()
            }
            if (wins >= 2) result.add(index)
        }
        return result
    }

    private fun chooseNear(
        scored: List<Pair<Int, Int>>,
        fallback: Int,
        tolerance: Int,
        random: Random,
    ): Int {
        if (scored.isEmpty()) return fallback
        val best = scored.maxOf { it.second }
        val near = scored.filter { it.second >= best - tolerance }.map { it.first }
        if (near.isEmpty()) return fallback
        return near[random.nextInt(near.size)]
    }

    private fun chooseWeightedTop3(
        scored: List<Pair<Int, Int>>,
        fallback: Int,
        random: Random,
    ): Int {
        if (scored.isEmpty()) return fallback
        val top = scored.sortedByDescending { it.second }.take(3)
        val weights = intArrayOf(3, 2, 1)
        var total = 0
        for (i in top.indices) total += weights[i]
        var roll = random.nextInt(total)
        for (i in top.indices) {
            roll -= weights[i]
            if (roll < 0) return top[i].first
        }
        return top.first().first
    }
}
