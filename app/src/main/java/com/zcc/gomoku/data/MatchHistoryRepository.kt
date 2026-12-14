package com.zcc.gomoku.data

import android.content.Context

/** 历史战绩，最多保留最近 [MAX_RECORDS] 局，新的在前。 */
class MatchHistoryRepository(context: Context) {
    private val preferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun records(): List<MatchRecord> =
        MatchHistoryCodec.decode(preferences.getString(KEY_HISTORY, null))

    /** 追加一条记录并返回更新后的列表。 */
    fun append(record: MatchRecord): List<MatchRecord> {
        val updated = (listOf(record) + records()).take(MAX_RECORDS)
        preferences.edit().putString(KEY_HISTORY, MatchHistoryCodec.encode(updated)).apply()
        return updated
    }

    fun clear() {
        preferences.edit().remove(KEY_HISTORY).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "gomoku_history"
        const val KEY_HISTORY = "matches"
        const val MAX_RECORDS = 50
    }
}
