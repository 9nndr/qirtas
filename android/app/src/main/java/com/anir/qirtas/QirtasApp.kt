package com.anir.qirtas

import android.app.Application
import com.anir.qirtas.data.Prefs

class QirtasApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
    }
}
