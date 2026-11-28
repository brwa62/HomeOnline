package com.homeonline.app

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

class HomeApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Hub.init(this)
        AppCompatDelegate.setDefaultNightMode(
            when (Hub.prefs.getInt("theme", 0)) {
                1 -> AppCompatDelegate.MODE_NIGHT_NO
                2 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }
}
