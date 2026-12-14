package com.zcc.gomoku.data

import com.zcc.gomoku.model.AiLevel
import com.zcc.gomoku.model.GameMode
import com.zcc.gomoku.model.Stone

/**
 * 一局已结束的对局记录。
 * [winner] 使用 [Stone] 常量：BLACK / WHITE 表示胜方，EMPTY 表示平局。
 */
data class MatchRecord(
    val mode: GameMode,
    val aiLevel: AiLevel,
    val aiFirst: Boolean,
    val winner: Int,
    val moves: Int,
    val durationMillis: Long,
    val finishedAt: Long,
)

/**
 * 历史战绩的文本编解码：一行一条记录，字段用 `|` 分隔，新的记录在前。
 * 单行解析失败就跳过该行，不影响其它记录。
 */
object MatchHistoryCodec {
    private const val FIELD_SEPARATOR = '|'
    private const val LINE_SEPARATOR = '\n'
    private const val FIELD_COUNT = 7

    fun encode(records: List<MatchRecord>): String =
        records.joinToString(LINE_SEPARATOR.toString()) { encodeRecord(it) }

    fun decode(raw: String?): List<MatchRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(LINE_SEPARATOR).mapNotNull { decodeRecord(it) }
    }

    fun encodeRecord(record: MatchRecord): String = listOf(
        record.mode.name,
        record.aiLevel.name,
        if (record.aiFirst) 1 else 0,
        record.winner,
        record.moves,
        record.durationMillis,
        record.finishedAt,
    ).joinToString(FIELD_SEPARATOR.toString())

    fun decodeRecord(line: String): MatchRecord? {
        val parts = line.split(FIELD_SEPARATOR)
        if (parts.size != FIELD_COUNT) return null

        val mode = GameMode.entries.firstOrNull { it.name == parts[0] } ?: return null
        val level = AiLevel.entries.firstOrNull { it.name == parts[1] } ?: return null
        val aiFirst = when (parts[2]) {
            "1" -> true
            "0" -> false
            else -> return null
        }
        val winner = parts[3].toIntOrNull() ?: return null
        if (winner != Stone.BLACK && winner != Stone.WHITE && winner != Stone.EMPTY) return null
        val moves = parts[4].toIntOrNull() ?: return null
        val duration = parts[5].toLongOrNull() ?: return null
        val finishedAt = parts[6].toLongOrNull() ?: return null
        if (moves < 0 || duration < 0L || finishedAt < 0L) return null

        return MatchRecord(mode, level, aiFirst, winner, moves, duration, finishedAt)
    }
}
