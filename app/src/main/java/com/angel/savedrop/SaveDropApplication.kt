package com.angel.savedrop

import android.app.Application
import android.content.res.Configuration
import com.angel.savedrop.i18n.AppLanguages
import com.angel.savedrop.performance.DevicePerformance
import com.angel.savedrop.ui.components.MediaThumbnailCacheController
import com.angel.savedrop.ui.components.RemoteImageCacheController

class SaveDropApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLanguages.initialize(this)
        DevicePerformance.initialize(this)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        AppLanguages.configurationChanged(newConfig)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        RemoteImageCacheController.onTrimMemory(level)
        MediaThumbnailCacheController.onTrimMemory(level)
    }

    override fun onLowMemory() {
        super.onLowMemory()
        RemoteImageCacheController.clear()
        MediaThumbnailCacheController.clear()
    }
}
