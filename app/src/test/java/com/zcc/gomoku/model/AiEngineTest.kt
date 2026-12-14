package com.zcc.gomoku.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiEngineTest {
    private fun idx(r: Int, c: Int) = GomokuRules.index(r, c)

    @Test
    fun emptyBoardPicksCenter() {
        val board = IntArray(CELL_COUNT)
        assertEquals(idx(7, 7), AiEngine.chooseMove(board, Stone.BLACK))
    }

    @Test
    fun takesImmediateWin() {
        val board = IntArray(CELL_COUNT)
        for (c in 3..6) board[idx(7, c)] = Stone.BLACK
        val move = AiEngine.chooseMove(board, Stone.BLACK)
        board[move] = Stone.BLACK
        assertNotNull(GomokuRules.winningLine(board, move, Stone.BLACK))
    }

    @Test
    fun blocksOpponentFour() {
        val board = IntArray(CELL_COUNT)
        for (c in 3..6) board[idx(7, c)] = Stone.WHITE
        val move = AiEngine.chooseMove(board, Stone.BLACK)
        assertTrue(move == idx(7, 2) || move == idx(7, 7))
    }

    @Test
    fun hardLevelAlsoBlocksOpponentFour() {
        val board = IntArray(CELL_COUNT)
        for (c in 3..6) board[idx(7, c)] = Stone.WHITE
        val move = AiEngine.chooseMove(board, Stone.BLACK, AiLevel.HARD)
        assertTrue(move == idx(7, 2) || move == idx(7, 7))
    }

    @Test
    fun picksAnEmptyCellForEveryLevel() {
        val board = IntArray(CELL_COUNT)
        board[idx(7, 7)] = Stone.BLACK
        board[idx(7, 8)] = Stone.WHITE
        for (level in AiLevel.entries) {
            val move = AiEngine.chooseMove(board, Stone.BLACK, level)
            assertTrue(move in 0 until CELL_COUNT)
            assertEquals(Stone.EMPTY, board[move])
        }
    }

    /** 对手活三必须去堵一端（四子连珠已由“必堵检查”覆盖，这里考搜索）。 */
    @Test
    fun hardLevelBlocksOpenThree() {
        val board = IntArray(CELL_COUNT)
        for (c in 5..7) board[idx(7, c)] = Stone.WHITE
        val move = AiEngine.chooseMove(board, Stone.BLACK, AiLevel.HARD)
        assertTrue(
            "expected a block at (7,4) or (7,8), got (${GomokuRules.rowOf(move)},${GomokuRules.colOf(move)})",
            move == idx(7, 4) || move == idx(7, 8)
        )
    }

    /** 困难难度单步耗时须在可接受范围内，不能因为搜索深度卡住遥控器。 */
    @Test
    fun hardLevelFinishesWithinBudget() {
        val board = IntArray(CELL_COUNT)
        board[idx(7, 7)] = Stone.BLACK
        board[idx(7, 8)] = Stone.WHITE
        board[idx(8, 7)] = Stone.BLACK
        board[idx(6, 6)] = Stone.WHITE
        val startedAt = System.nanoTime()
        AiEngine.chooseMove(board, Stone.BLACK, AiLevel.HARD)
        val elapsedMs = (System.nanoTime() - startedAt) / 1_000_000
        println("HARD move took ${elapsedMs}ms")
        assertTrue("HARD move took too long: ${elapsedMs}ms", elapsedMs < 5000)
    }
}
