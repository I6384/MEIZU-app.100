package com.meizu.perfcontrol

import android.app.Application

class PerfControlApp : Application() {
    lateinit var controller: PerfController
        private set

    override fun onCreate() {
        super.onCreate()
        controller = PerfController(this)
    }
}
