package com.zcc.gomoku.data

import com.zcc.gomoku.model.AiLevel
import com.zcc.gomoku.model.GameMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GameStateCodecTest {
    private val sample = GameSnapshot(
        mode = GameMode.VS_AI,
        aiLevel = AiLevel.HARD,
        aiFirst = true,
        elapsedMillis = 125_000L,
        moves = listOf(112, 113, 98, 127),
        updatedAt = 1_700_000_000_000L,
    )

    @Test
    fun roundTrip() {
        assertEquals(sample, GameStateCodec.decode(GameStateCodec.encode(sample)))
    }

    @Test
    fun emptyMovesRoundTrip() {
        val empty = sample.copy(moves = emptyList())
        assertEquals(empty, GameStateCodec.decode(GameStateCodec.encode(empty)))
    }

    @Test
    fun rejectsBrokenInput() {
        assertNull(GameStateCodec.decode(null))
        assertNull(GameStateCodec.decode(""))
        assertNull(GameStateCodec.decode("1|VS_AI|HARD|1|100"))
        assertNull(GameStateCodec.decode("2|VS_AI|HARD|1|100|200|"))
        assertNull(GameStateCodec.decode("1|UNKNOWN|HARD|1|100|200|"))
        assertNull(GameStateCodec.decode("1|VS_AI|UNKNOWN|1|100|200|"))
        assertNull(GameStateCodec.decode("1|VS_AI|HARD|7|100|200|"))
        assertNull(GameStateCodec.decode("1|VS_AI|HARD|1|-5|200|"))
        assertNull(GameStateCodec.decode("1|VS_AI|HARD|1|100|200|1,2,999"))
        assertNull(GameStateCodec.decode("1|VS_AI|HARD|1|100|200|1,1"))
        assertNull(GameStateCodec.decode("1|VS_AI|HARD|1|100|200|1,,2"))
    }
}
