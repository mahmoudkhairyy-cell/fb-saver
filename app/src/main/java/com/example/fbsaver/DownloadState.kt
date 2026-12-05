package com.example.fbsaver

import android.os.Handler
import android.os.Looper

/** Tiny shared state between the service (does the work) and the single screen. */
object DownloadState {
    enum class Phase { IDLE, WORKING, DONE, ERROR }

    @Volatile var phase: Phase = Phase.IDLE
    @Volatile var message: String = ""
    @Volatile var progress: Int = -1          // -1 = unknown
    @Volatile var url: String = ""
    @Volatile var savedUri: String? = null

    @Volatile var listener: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())

    fun update(phase: Phase, message: String, progress: Int = -1, url: String = this.url, savedUri: String? = null) {
        this.phase = phase
        this.message = message
        this.progress = progress
        this.url = url
        this.savedUri = savedUri
        main.post { listener?.invoke() }
    }
}
