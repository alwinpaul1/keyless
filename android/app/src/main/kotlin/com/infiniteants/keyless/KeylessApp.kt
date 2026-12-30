package com.infiniteants.keyless

import android.app.Application
import com.infiniteants.keyless.data.History
import com.infiniteants.keyless.data.Settings
import com.infiniteants.keyless.speech.Packs
import com.infiniteants.keyless.speech.Speech

class KeylessApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
        History.init(this)
        Packs.init(this)
        Speech.init(this)
    }
}
