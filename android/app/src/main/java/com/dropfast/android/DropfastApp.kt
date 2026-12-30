package com.dropfast.android

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.dropfast.android.data.DropfastStore
import com.dropfast.android.data.InnerTubeClient
import com.dropfast.android.data.SupportAdManager
import com.dropfast.android.data.UpdateCheckJobService

class DropfastApp : Application(), ImageLoaderFactory {
    lateinit var store: DropfastStore
        private set
    lateinit var api: InnerTubeClient
        private set

    override fun onCreate() {
        super.onCreate()
        store = DropfastStore(this)
        api = InnerTubeClient(store)
        SupportAdManager.init(this)
        UpdateCheckJobService.schedule(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .respectCacheHeaders(false)
        .crossfade(false)
        .allowHardware(true)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.22)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("coil_images"))
                .maxSizeBytes(128L * 1024L * 1024L)
                .build()
        }
        .build()
}
