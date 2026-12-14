package com.zcc.gomoku.data

import android.content.Context

/** 未完成对局的单槽存档，存在 SharedPreferences 里。 */
class GameStateRepository(context: Context) {
    private val preferences =
        context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)

    fun load(): GameSnapshot? = GameStateCodec.decode(preferences.getString(KEY_STATE, null))

    fun hasSave(): Boolean = load() != null

    fun save(snapshot: GameSnapshot) {
        preferences.edit().putString(KEY_STATE, GameStateCodec.encode(snapshot)).apply()
    }

    fun clear() {
        preferences.edit().remove(KEY_STATE).apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "gomoku_state"
        const val KEY_STATE = "unfinished_game"
    }
}
