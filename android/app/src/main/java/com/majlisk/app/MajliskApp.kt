package com.majlisk.app

import android.app.Application
import com.majlisk.app.data.Prefs
import com.majlisk.app.data.Sounds

class MajliskApp : Application() {
    override fun onCreate() {
        super.onCreate()
        instance = this
        com.majlisk.app.data.CrashLog.install(this)
        Prefs.init(this)
        Sounds.init(this)
        com.majlisk.app.data.Mutes.onChange = { com.majlisk.app.voice.Voice.refreshMutes() }
        com.majlisk.app.data.Net.start()
        com.majlisk.app.push.Push.createChannel(this)
    }

    companion object {
        lateinit var instance: MajliskApp
            private set
    }
}
