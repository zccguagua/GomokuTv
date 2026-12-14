package com.zcc.gomoku.model

/** 对局棋盘：维护棋子、落子历史、当前行棋方与胜负。 */
class GomokuBoard {
    private val cells = IntArray(CELL_COUNT)
    private val history = ArrayList<Move>()

    var currentStone: Int = Stone.BLACK
        private set

    var winner: Int = Stone.EMPTY
        private set

    var winningLine: IntArray? = null
        private set

    val isDraw: Boolean
        get() = winner == Stone.EMPTY && GomokuRules.isFull(cells)

    val isOver: Boolean
        get() = winner != Stone.EMPTY || isDraw

    val moves: List<Move> get() = history
    val lastMove: Move? get() = history.lastOrNull()

    fun stoneAt(index: Int): Int = cells[index]

    fun boardCopy(): IntArray = cells.copyOf()

    /** 落子；越界、已占或对局已结束返回 false。 */
    fun place(index: Int): Boolean {
        if (index !in 0 until CELL_COUNT) return false
        if (isOver) return false
        if (cells[index] != Stone.EMPTY) return false
        cells[index] = currentStone
        history.add(Move(index, currentStone))
        val line = GomokuRules.winningLine(cells, index, currentStone)
        if (line != null) {
            winner = currentStone
            winningLine = line
        } else {
            currentStone = Stone.opposite(currentStone)
        }
        return true
    }

    /** 悔棋：撤销最后一手，返回被撤销的落子；无棋可悔返回 null。 */
    fun undo(): Move? {
        val move = history.removeLastOrNull() ?: return null
        cells[move.index] = Stone.EMPTY
        winner = Stone.EMPTY
        winningLine = null
        currentStone = move.stone
        return move
    }

    fun reset() {
        cells.fill(Stone.EMPTY)
        history.clear()
        currentStone = Stone.BLACK
        winner = Stone.EMPTY
        winningLine = null
    }

    fun isEmpty(): Boolean = history.isEmpty()
}

data class Move(val index: Int, val stone: Int)
