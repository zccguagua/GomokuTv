package com.zcc.gomoku.model

/**
 * 五子棋 AI。
 *
 * 整体思路：
 * 1. 先做两步「必杀检查」：自己能一手成五就直接下；对手能一手成五就堵。
 * 2. 其余情况在棋子附近的空点里做 negamax + alpha-beta 搜索，
 *    叶子节点按「连续同色棋型 + 开放端」打分（活四 / 冲四 / 活三 / 眠三 …）。
 * 3. 难度只影响搜索深度与时间预算：
 *    简单 = 2 层，中等 = 4 层，困难 = 6 层（带迭代加深，超时则用上一层的结果）。
 *
 * 搜索过程不接触 UI：由 `GomokuView` 放到后台线程执行。
 * 每次调用都会新建一个 [Search]，所以本 object 没有可变状态，可以安全并发调用。
 */
object AiEngine {
    /** 返回 AI 的落子下标；无可用点时返回 -1。 */
    fun chooseMove(board: IntArray, aiStone: Int, level: AiLevel = AiLevel.MEDIUM): Int =
        Search(board, aiStone, level).bestMove()
}

private const val INF = 1_000_000_000
private const val WIN_SCORE = 10_000_000
private const val MAX_PLY = 8

private class Search(
    private val board: IntArray,
    private val aiStone: Int,
    private val level: AiLevel,
) {
    private val human = Stone.opposite(aiStone)

    /** 半径 2 内的棋子计数：> 0 说明该空点在已有棋子附近，可作为候选。 */
    private val neighbors = IntArray(CELL_COUNT)

    /** 每层搜索复用的候选缓冲，避免在递归里反复分配。 */
    private val candIndex = Array(MAX_PLY) { IntArray(CELL_COUNT) }
    private val candScore = Array(MAX_PLY) { IntArray(CELL_COUNT) }

    private var nodes = 0
    private var deadlineNanos = 0L
    private var timedOut = false

    private val random = java.util.Random()

    private val maxDepth: Int
        get() = when (level) {
            AiLevel.EASY -> 2
            AiLevel.MEDIUM -> 4
            AiLevel.HARD -> 6
        }

    private val timeBudgetMs: Long
        get() = when (level) {
            AiLevel.EASY -> 300L
            AiLevel.MEDIUM -> 800L
            AiLevel.HARD -> 1600L
        }

    private val rootLimit: Int
        get() = when (level) {
            AiLevel.EASY -> 8
            AiLevel.MEDIUM -> 12
            AiLevel.HARD -> 16
        }

    private val innerLimit: Int
        get() = when (level) {
            AiLevel.EASY -> 6
            AiLevel.MEDIUM -> 8
            AiLevel.HARD -> 10
        }

    init {
        for (i in 0 until CELL_COUNT) {
            if (board[i] != Stone.EMPTY) bumpNeighbors(i, 1)
        }
    }

    fun bestMove(): Int {
        val candidates = initialCandidates()
        if (candidates.isEmpty()) return -1

        // 1) 自己能一手成五
        for (m in candidates) {
            if (winsAt(m, aiStone)) return m
        }

        // 2) 对手能一手成五：只有一个必堵点就堵；多于一个其实已经防守不住，
        //    直接堵一处，避免再花时间长考。
        var block = -1
        var blockCount = 0
        for (m in candidates) {
            if (winsAt(m, human)) {
                if (blockCount == 0) block = m
                blockCount++
            }
        }
        if (blockCount > 0) return block

        // 简单难度：有一定概率从启发式前几名里随手挑一个，制造可被击败的失误。
        // 必杀/必堵已在上面处理，所以不会因为随机直接送掉五连。
        if (level == AiLevel.EASY && random.nextInt(100) < 30) {
            val n = gather(0, aiStone, 4)
            if (n > 0) return candIndex[0][random.nextInt(n)]
        }

        // 3) 常规搜索
        deadlineNanos = System.nanoTime() + timeBudgetMs * 1_000_000L
        var best = candidates[0]
        var depth = 2
        while (depth <= maxDepth) {
            val move = searchRoot(depth) ?: break
            best = move
            depth += 2
        }
        return best
    }

    /** 根节点搜索；超时返回 null，由调用方沿用上一层的结果。 */
    private fun searchRoot(depth: Int): Int? {
        val count = gather(0, aiStone, rootLimit)
        if (count == 0) return null
        val idx = candIndex[0]

        var alpha = -INF
        var best = idx[0]
        var bestScore = -INF
        for (j in 0 until count) {
            val m = idx[j]
            make(m, aiStone)
            val score = if (GomokuRules.winningLine(board, m, aiStone) != null) {
                WIN_SCORE
            } else {
                -negamax(1, depth - 1, -INF, -alpha, human)
            }
            unmake(m)
            if (timedOut) return null
            if (score > bestScore) {
                bestScore = score
                best = m
            }
            if (score > alpha) alpha = score
        }
        return best
    }

    /**
     * negamax 搜索：返回值是「轮走方 side」视角下的分数。
     * alpha/beta 做剪枝；到达时限时置 [timedOut] 并返回近似分。
     */
    private fun negamax(ply: Int, depth: Int, alpha0: Int, beta0: Int, side: Int): Int {
        nodes++
        if ((nodes and 0x3FF) == 0 && System.nanoTime() >= deadlineNanos) {
            timedOut = true
            return evaluate(side)
        }
        if (depth <= 0) return evaluate(side)

        val count = gather(ply, side, innerLimit)
        if (count == 0) return evaluate(side)
        val idx = candIndex[ply]

        var alpha = alpha0
        var best = -INF
        for (j in 0 until count) {
            val m = idx[j]
            make(m, side)
            val score = if (GomokuRules.winningLine(board, m, side) != null) {
                WIN_SCORE
            } else {
                -negamax(ply + 1, depth - 1, -beta0, -alpha, Stone.opposite(side))
            }
            unmake(m)
            if (timedOut) return best
            if (score > best) best = score
            if (best > alpha) alpha = best
            if (alpha >= beta0) break
        }
        return best
    }

    /** 盘面评估：己方棋型分 − 对方棋型分。 */
    private fun evaluate(side: Int): Int =
        scoreFor(side) - scoreFor(Stone.opposite(side))

    /** 扫描四个方向，按「连续同色段 + 两端是否为空」累计棋型分。 */
    private fun scoreFor(stone: Int): Int {
        var total = 0
        for (dir in DIRECTIONS) {
            val dr = dir[0]
            val dc = dir[1]
            for (r in 0 until SIZE) {
                for (c in 0 until SIZE) {
                    if (board[GomokuRules.index(r, c)] != stone) continue
                    // 只从连续段的起点开始统计，避免重复计算
                    val pr = r - dr
                    val pc = c - dc
                    if (inBounds(pr, pc) && board[GomokuRules.index(pr, pc)] == stone) continue

                    var count = 0
                    var rr = r
                    var cc = c
                    while (inBounds(rr, cc) && board[GomokuRules.index(rr, cc)] == stone) {
                        count++
                        rr += dr
                        cc += dc
                    }
                    var openEnds = 0
                    if (inBounds(pr, pc) && board[GomokuRules.index(pr, pc)] == Stone.EMPTY) openEnds++
                    if (inBounds(rr, cc) && board[GomokuRules.index(rr, cc)] == Stone.EMPTY) openEnds++
                    total += runScore(count, openEnds)
                }
            }
        }
        return total
    }

    /**
     * 候选生成 + 排序：只保留两层棋子的邻接空点，
     * 用「自己下这里的进攻分 × 2 + 对手下这里的防守分」排序，取前 limit 个。
     */
    private fun gather(ply: Int, side: Int, limit: Int): Int {
        val idx = candIndex[ply]
        val scr = candScore[ply]
        val opp = Stone.opposite(side)
        var n = 0
        for (i in 0 until CELL_COUNT) {
            if (board[i] != Stone.EMPTY || neighbors[i] == 0) continue
            idx[n] = i
            scr[n] = pointScore(i, side) * 2 + pointScore(i, opp)
            n++
        }
        val k = if (n < limit) n else limit
        // 部分选择排序：只需要前 k 个，不必整体排序
        for (a in 0 until k) {
            var bestPos = a
            for (b in a + 1 until n) {
                if (scr[b] > scr[bestPos]) bestPos = b
            }
            if (bestPos != a) {
                val ti = idx[a]
                idx[a] = idx[bestPos]
                idx[bestPos] = ti
                val ts = scr[a]
                scr[a] = scr[bestPos]
                scr[bestPos] = ts
            }
        }
        return k
    }

    /** 假设在 index 落 stone，估一下该点的棋型分（用于走法排序）。 */
    private fun pointScore(index: Int, stone: Int): Int {
        val row = GomokuRules.rowOf(index)
        val col = GomokuRules.colOf(index)
        var total = 0
        for (dir in DIRECTIONS) {
            val dr = dir[0]
            val dc = dir[1]
            var count = 1
            var openEnds = 0

            var r = row + dr
            var c = col + dc
            while (inBounds(r, c) && board[GomokuRules.index(r, c)] == stone) {
                count++
                r += dr
                c += dc
            }
            if (inBounds(r, c) && board[GomokuRules.index(r, c)] == Stone.EMPTY) openEnds++

            r = row - dr
            c = col - dc
            while (inBounds(r, c) && board[GomokuRules.index(r, c)] == stone) {
                count++
                r -= dr
                c -= dc
            }
            if (inBounds(r, c) && board[GomokuRules.index(r, c)] == Stone.EMPTY) openEnds++

            total += runScore(count, openEnds)
        }
        return total
    }

    /**
     * 棋型分：活四（两端都空）几乎等于必胜，冲四要一处封堵，
     * 活三需要立即处理，眠三/活二按威胁递减。
     */
    private fun runScore(count: Int, openEnds: Int): Int {
        if (count >= 5) return WIN_SCORE
        if (openEnds == 0) return 0
        return when (count) {
            4 -> if (openEnds >= 2) 500_000 else 40_000
            3 -> if (openEnds >= 2) 20_000 else 1_200
            2 -> if (openEnds >= 2) 600 else 100
            else -> if (openEnds >= 2) 20 else 5
        }
    }

    /** 只在已有棋子附近（半径 2）产生候选；空盘直接下天元。 */
    private fun initialCandidates(): IntArray {
        var anyStone = false
        for (i in 0 until CELL_COUNT) {
            if (board[i] != Stone.EMPTY) {
                anyStone = true
                break
            }
        }
        if (!anyStone) return intArrayOf(GomokuRules.index(SIZE / 2, SIZE / 2))

        var n = 0
        val result = IntArray(CELL_COUNT)
        for (i in 0 until CELL_COUNT) {
            if (board[i] == Stone.EMPTY && neighbors[i] > 0) result[n++] = i
        }
        return if (n == 0) IntArray(0) else result.copyOf(n)
    }

    private fun winsAt(index: Int, stone: Int): Boolean {
        board[index] = stone
        val win = GomokuRules.winningLine(board, index, stone) != null
        board[index] = Stone.EMPTY
        return win
    }

    private fun make(index: Int, stone: Int) {
        board[index] = stone
        bumpNeighbors(index, 1)
    }

    private fun unmake(index: Int) {
        board[index] = Stone.EMPTY
        bumpNeighbors(index, -1)
    }

    private fun bumpNeighbors(index: Int, delta: Int) {
        val row = GomokuRules.rowOf(index)
        val col = GomokuRules.colOf(index)
        for (dr in -2..2) {
            val r = row + dr
            if (r !in 0 until SIZE) continue
            for (dc in -2..2) {
                if (dr == 0 && dc == 0) continue
                val c = col + dc
                if (c !in 0 until SIZE) continue
                neighbors[GomokuRules.index(r, c)] += delta
            }
        }
    }

    private fun inBounds(row: Int, col: Int): Boolean =
        row in 0 until SIZE && col in 0 until SIZE

    private companion object {
        val DIRECTIONS = arrayOf(
            intArrayOf(0, 1),   // 横
            intArrayOf(1, 0),   // 竖
            intArrayOf(1, 1),   // 主对角
            intArrayOf(1, -1),  // 副对角
        )
    }
}
