package com.mobileprograming.teamproject

import android.app.Application
import com.mobileprograming.teamproject.data.Backend

class TeamProjectApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Backend.init(this)
    }
}
