package com.zcc.gomoku

import android.app.Activity
import android.os.Bundle
import android.view.KeyEvent

class MainActivity : Activity() {
    private lateinit var gameView: GomokuView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        gameView = GomokuView(this) { finishAffinity() }
        setContentView(gameView)
        gameView.requestFocus()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN && gameView.handleKey(event.keyCode)) return true
        return super.dispatchKeyEvent(event)
    }

    override fun onPause() {
        super.onPause()
        gameView.onHostPause()
    }

    override fun onResume() {
        super.onResume()
        gameView.onHostResume()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onBackPressed() {
        if (!gameView.handleKey(KeyEvent.KEYCODE_BACK)) super.onBackPressed()
    }
}
