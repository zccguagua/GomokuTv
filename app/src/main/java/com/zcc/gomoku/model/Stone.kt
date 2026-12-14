package com.zcc.gomoku.model

const val SIZE = 15
const val CELL_COUNT = SIZE * SIZE

object Stone {
    const val EMPTY = 0
    const val BLACK = 1
    const val WHITE = 2

    fun opposite(stone: Int): Int = when (stone) {
        BLACK -> WHITE
        WHITE -> BLACK
        else -> EMPTY
    }
}
