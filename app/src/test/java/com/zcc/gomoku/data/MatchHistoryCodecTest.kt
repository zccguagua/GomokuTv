package com.zcc.gomoku.data

import com.zcc.gomoku.model.AiLevel
import com.zcc.gomoku.model.GameMode
import com.zcc.gomoku.model.Stone
import org.junit.Assert.assertEquals
import org.junit.Test

class MatchHistoryCodecTest {
    private val aiGame = MatchRecord(
        GameMode.VS_AI, AiLevel.EASY, false, Stone.BLACK, 21, 65_000L, 1_700_000_000_000L
    )
    private val humanGame = MatchRecord(
        GameMode.VS_HUMAN, AiLevel.MEDIUM, false, Stone.WHITE, 40, 300_000L, 1_700_000_100_000L
    )
    private val drawGame = MatchRecord(
        GameMode.VS_HUMAN, AiLevel.EASY, false, Stone.EMPTY, 225, 900_000L, 1_700_000_200_000L
    )

    @Test
    fun roundTripKeepsOrder() {
        val records = listOf(aiGame, humanGame, drawGame)
        assertEquals(records, MatchHistoryCodec.decode(MatchHistoryCodec.encode(records)))
    }

    @Test
    fun emptyInputDecodesToEmptyList() {
        assertEquals(emptyList<MatchRecord>(), MatchHistoryCodec.decode(null))
        assertEquals(emptyList<MatchRecord>(), MatchHistoryCodec.decode(""))
    }

    @Test
    fun skipsMalformedLines() {
        val raw = listOf(
            MatchHistoryCodec.encodeRecord(aiGame),
            "broken",
            "VS_AI|HARD|1|9|10|20|30",
            MatchHistoryCodec.encodeRecord(drawGame),
        ).joinToString("\n")

        val decoded = MatchHistoryCodec.decode(raw)
        assertEquals(2, decoded.size)
        assertEquals(aiGame, decoded[0])
        assertEquals(drawGame, decoded[1])
    }
}
