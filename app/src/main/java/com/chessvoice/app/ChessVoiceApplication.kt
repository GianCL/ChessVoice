package com.chessvoice.app

import android.app.Application
import com.chessvoice.app.ui.ChessVoiceController

class ChessVoiceApplication : Application() {

    private val controllerLock = Any()
    @Volatile
    private var _controller: ChessVoiceController? = null

    val controller: ChessVoiceController
        get() = _controller ?: synchronized(controllerLock) {
            _controller ?: ChessVoiceController(this).also { _controller = it }
        }

    fun controllerOrNull(): ChessVoiceController? = _controller

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        _controller?.onTrimMemory(level)
    }
}
