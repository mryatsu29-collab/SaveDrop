package com.angel.savedrop

import android.app.Application
import com.angel.savedrop.performance.DevicePerformance
import com.angel.savedrop.ui.components.MediaThumbnailCacheController
import com.angel.savedrop.ui.components.RemoteImageCacheController

class SaveDropApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DevicePerformance.initialize(this)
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
