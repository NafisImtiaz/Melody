package com.melody.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.melody.app.data.scanner.TrackArtworkFetcher
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class MelodyApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(TrackArtworkFetcher.Factory(this@MelodyApplication))
            }
            .respectCacheHeaders(false)
            .build()
    }
}
