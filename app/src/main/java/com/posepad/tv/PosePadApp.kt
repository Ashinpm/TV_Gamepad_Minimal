package com.posepad.tv

import android.app.Application
import com.posepad.tv.adb.AdbClient
import com.posepad.tv.adb.AdbKeyManager
import com.posepad.tv.data.SettingsRepository

class PosePadApp : Application() {
    lateinit var keyManager: AdbKeyManager
        private set
    lateinit var adbClient: AdbClient
        private set
    lateinit var settingsRepository: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        keyManager = AdbKeyManager(this)
        adbClient = AdbClient(keyManager)
        settingsRepository = SettingsRepository(this)
    }
}
