package com.zcc.gomoku.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GomokuRulesTest {
    private fun idx(r: Int, c: Int) = GomokuRules.index(r, c)

    @Test
    fun detectsHorizontalFive() {
        val board = IntArray(CELL_COUNT)
        for (c in 3..7) board[idx(7, c)] = Stone.BLACK
        assertTrue(GomokuRules.isWinningMove(board, idx(7, 5), Stone.BLACK))
        assertEquals(5, GomokuRules.winningLine(board, idx(7, 5), Stone.BLACK)!!.size)
    }

    @Test
    fun detectsVerticalFive() {
        val board = IntArray(CELL_COUNT)
        for (r in 3..7) board[idx(r, 4)] = Stone.WHITE
        assertTrue(GomokuRules.isWinningMove(board, idx(5, 4), Stone.WHITE))
    }

    @Test
    fun detectsDiagonalFive() {
        val board = IntArray(CELL_COUNT)
        for (i in 0..4) board[idx(3 + i, 3 + i)] = Stone.BLACK
        assertTrue(GomokuRules.isWinningMove(board, idx(5, 5), Stone.BLACK))
    }

    @Test
    fun detectsAntiDiagonalFive() {
        val board = IntArray(CELL_COUNT)
        for (i in 0..4) board[idx(3 + i, 11 - i)] = Stone.BLACK
        assertTrue(GomokuRules.isWinningMove(board, idx(5, 9), Stone.BLACK))
    }

    @Test
    fun fourInARowIsNotWin() {
        val board = IntArray(CELL_COUNT)
        for (c in 3..6) board[idx(7, c)] = Stone.BLACK
        assertFalse(GomokuRules.isWinningMove(board, idx(7, 4), Stone.BLACK))
    }

    @Test
    fun fullBoardIsDraw() {
        val board = IntArray(CELL_COUNT) { Stone.BLACK }
        assertTrue(GomokuRules.isFull(board))
    }

    @Test
    fun emptyIndexIsNotWinning() {
        val board = IntArray(CELL_COUNT)
        board[idx(7, 3)] = Stone.BLACK
        assertFalse(GomokuRules.isWinningMove(board, idx(7, 9), Stone.BLACK))
    }
}
