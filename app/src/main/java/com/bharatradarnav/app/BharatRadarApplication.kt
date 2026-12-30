package com.bharatradarnav.app

import android.app.Application

class BharatRadarApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
