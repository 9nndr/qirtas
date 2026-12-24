package com.anir.qirtas

import android.app.Application
import com.anir.qirtas.data.Prefs
import com.anir.qirtas.data.Recents

class QirtasApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Recents.init(this)
    }
}
