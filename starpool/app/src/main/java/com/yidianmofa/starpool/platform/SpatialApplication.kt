package com.yidianmofa.starpool.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.yidianmofa.starpool.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
