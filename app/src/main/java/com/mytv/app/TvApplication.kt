package com.mytv.app

import android.app.Application
import com.mytv.core.datastore.ConfigWebServer

class TvApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        ConfigWebServer.start(this)
    }
}
