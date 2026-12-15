package com.yidianmofa.starpool.underwater.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.yidianmofa.starpool.underwater.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(com.yidianmofa.starpool.underwater.v3.OceanAudio15)
        launch(::mainApp)
    }
}
