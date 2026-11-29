package com.islet.app

import android.app.Application
import com.islet.app.data.Prefs
import com.islet.app.island.IslandController

class IsletApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        IslandController.init(this)
    }
}
