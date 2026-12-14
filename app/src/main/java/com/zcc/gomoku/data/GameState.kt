package com.zcc.gomoku.data

import com.zcc.gomoku.model.AiLevel
import com.zcc.gomoku.model.CELL_COUNT
import com.zcc.gomoku.model.GameMode

/**
 * 一局未完成对局的快照。
 *
 * [moves] 只保存落子顺序下标（黑先、双方交替），棋子颜色由序号推出，
 * 恢复时按顺序重放即可重建棋盘，因此不必单独存每手的颜色。
 */
data class GameSnapshot(
    val mode: GameMode,
    val aiLevel: AiLevel,
    val aiFirst: Boolean,
    val elapsedMillis: Long,
    val moves: List<Int>,
    val updatedAt: Long,
)

/**
 * 存档的文本编解码，格式为：
 * `版本|模式|难度|先手|用时|更新时间|落子列表`
 *
 * 落子列表用逗号分隔。解析失败（越界、重复、字段缺失等）一律返回 null，
 * 由调用方当成「无存档」处理，避免坏数据把游戏卡住。
 */
object GameStateCodec {
    private const val VERSION = 1
    private const val FIELD_SEPARATOR = '|'
    private const val MOVE_SEPARATOR = ','
    private const val FIELD_COUNT = 7

    fun encode(snapshot: GameSnapshot): String = buildString {
        append(VERSION).append(FIELD_SEPARATOR)
        append(snapshot.mode.name).append(FIELD_SEPARATOR)
        append(snapshot.aiLevel.name).append(FIELD_SEPARATOR)
        append(if (snapshot.aiFirst) 1 else 0).append(FIELD_SEPARATOR)
        append(snapshot.elapsedMillis).append(FIELD_SEPARATOR)
        append(snapshot.updatedAt).append(FIELD_SEPARATOR)
        append(snapshot.moves.joinToString(MOVE_SEPARATOR.toString()))
    }

    fun decode(raw: String?): GameSnapshot? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split(FIELD_SEPARATOR)
        if (parts.size != FIELD_COUNT) return null
        if (parts[0].toIntOrNull() != VERSION) return null

        val mode = GameMode.entries.firstOrNull { it.name == parts[1] } ?: return null
        val level = AiLevel.entries.firstOrNull { it.name == parts[2] } ?: return null
        val aiFirst = when (parts[3]) {
            "1" -> true
            "0" -> false
            else -> return null
        }
        val elapsed = parts[4].toLongOrNull() ?: return null
        val updatedAt = parts[5].toLongOrNull() ?: return null
        if (elapsed < 0L || updatedAt < 0L) return null

        val moves = parseMoves(parts[6]) ?: return null
        return GameSnapshot(mode, level, aiFirst, elapsed, moves, updatedAt)
    }

    private fun parseMoves(raw: String): List<Int>? {
        if (raw.isBlank()) return emptyList()
        val moves = ArrayList<Int>()
        val seen = HashSet<Int>()
        for (part in raw.split(MOVE_SEPARATOR)) {
            val index = part.toIntOrNull() ?: return null
            if (index !in 0 until CELL_COUNT) return null
            if (!seen.add(index)) return null
            moves.add(index)
        }
        return moves
    }
}
