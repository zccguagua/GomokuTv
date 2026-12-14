package com.zcc.gomoku.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GomokuBoardTest {
    private fun idx(r: Int, c: Int) = GomokuRules.index(r, c)

    @Test
    fun placesAndAlternatesTurns() {
        val board = GomokuBoard()
        assertTrue(board.place(idx(7, 7)))
        assertEquals(Stone.BLACK, board.stoneAt(idx(7, 7)))
        assertEquals(Stone.WHITE, board.currentStone)
        assertTrue(board.place(idx(7, 8)))
        assertEquals(Stone.BLACK, board.currentStone)
    }

    @Test
    fun rejectsOccupiedCell() {
        val board = GomokuBoard()
        board.place(idx(7, 7))
        assertFalse(board.place(idx(7, 7)))
    }

    @Test
    fun declaresWinnerAndStopsGame() {
        val board = GomokuBoard()
        val blackCols = 3..7
        blackCols.forEachIndexed { i, c ->
            board.place(idx(7, c))
            if (i < blackCols.last - blackCols.first) board.place(idx(0, i))
        }
        assertEquals(Stone.BLACK, board.winner)
        assertTrue(board.isOver)
        assertFalse(board.place(idx(1, 1)))
    }

    @Test
    fun undoRestoresTurnAndCell() {
        val board = GomokuBoard()
        board.place(idx(7, 7))
        board.place(idx(7, 8))
        val undone = board.undo()
        assertEquals(idx(7, 8), undone?.index)
        assertEquals(Stone.EMPTY, board.stoneAt(idx(7, 8)))
        assertEquals(Stone.WHITE, board.currentStone)
        board.undo()
        assertEquals(Stone.BLACK, board.currentStone)
        assertNull(board.undo())
    }
}
