package com.rawi.app

import android.app.Application

class RawiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        Audio.init(this)
    }
}
