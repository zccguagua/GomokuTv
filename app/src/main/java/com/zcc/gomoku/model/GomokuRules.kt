package com.zcc.gomoku.model

/**
 * 纯规则函数：坐标换算、五连判定、平局判定。
 * 不持状态，便于单元测试，也供 AI 复用。
 */
object GomokuRules {
    private val DIRECTIONS = arrayOf(
        intArrayOf(0, 1),   // 横
        intArrayOf(1, 0),   // 竖
        intArrayOf(1, 1),   // 主对角
        intArrayOf(1, -1),  // 副对角
    )

    fun index(row: Int, col: Int): Int = row * SIZE + col

    fun rowOf(index: Int): Int = index / SIZE

    fun colOf(index: Int): Int = index % SIZE

    fun isFull(board: IntArray): Boolean = board.all { it != Stone.EMPTY }

    /** 在 index 落 stone 后是否形成五连（含长连）。 */
    fun isWinningMove(board: IntArray, index: Int, stone: Int): Boolean =
        winningLine(board, index, stone) != null

    /**
     * 返回经过 index 的连续同色线的所有下标（长度 >= 5），否则返回 null。
     * 只检查横、竖、两条对角线。
     */
    fun winningLine(board: IntArray, index: Int, stone: Int): IntArray? {
        if (index !in 0 until CELL_COUNT || board[index] != stone) return null
        val row = rowOf(index)
        val col = colOf(index)
        for (dir in DIRECTIONS) {
            val dr = dir[0]
            val dc = dir[1]

            // 回溯到该方向连续段的起点
            var r = row
            var c = col
            while (inBounds(r - dr, c - dc) && board[index(r - dr, c - dc)] == stone) {
                r -= dr
                c -= dc
            }

            // 从起点沿正方向收集
            val cells = ArrayList<Int>()
            while (inBounds(r, c) && board[index(r, c)] == stone) {
                cells.add(index(r, c))
                r += dr
                c += dc
            }

            if (cells.size >= 5) return cells.toIntArray()
        }
        return null
    }

    private fun inBounds(row: Int, col: Int): Boolean =
        row in 0 until SIZE && col in 0 until SIZE
}
