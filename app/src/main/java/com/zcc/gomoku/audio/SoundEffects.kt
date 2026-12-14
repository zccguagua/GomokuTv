package com.zcc.gomoku.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.Build
import com.zcc.gomoku.R

/**
 * 落子音效 + 胜利音效。
 *
 * 全部是「尽力而为」：设备没有可用音频、资源加载失败时静默跳过，
 * 绝不能让音效问题影响对局。
 */
class SoundEffects(context: Context) {
    private val appContext = context.applicationContext
    private val pool: SoundPool = createPool()
    private val moveId = loadSound(R.raw.ring_play_move)
    private var released = false

    /** 落子（人类和电脑都播）。 */
    fun playMove() = play(moveId)

    /** 五子连珠、对局结束。 */
    fun playVictory() {
        if (released) return
        runCatching {
            MediaPlayer.create(appContext, R.raw.victory_winning)?.let { player ->
                player.setOnCompletionListener { it.release() }
                player.start()
            }
        }
    }

    fun release() {
        if (released) return
        released = true
        runCatching { pool.release() }
    }

    private fun play(id: Int) {
        if (released || id == 0) return
        runCatching { pool.play(id, 1f, 1f, 1, 0, 1f) }
    }

    private fun loadSound(resId: Int): Int =
        runCatching { pool.load(appContext, resId, 1) }.getOrDefault(0)

    private companion object {
        fun createPool(): SoundPool =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                SoundPool.Builder()
                    .setMaxStreams(3)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .build()
            } else {
                @Suppress("DEPRECATION")
                SoundPool(3, AudioManager.STREAM_MUSIC, 0)
            }
    }
}
