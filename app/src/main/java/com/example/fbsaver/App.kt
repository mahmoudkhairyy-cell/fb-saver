package com.example.fbsaver

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        DownloadService.appCtx = applicationContext
    }
}
