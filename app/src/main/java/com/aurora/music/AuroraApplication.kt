package com.aurora.music

import android.app.Application
import android.content.Context
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.annotation.ExperimentalCoilApi
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * Aurora Music Application entry point with RAM 4–6 GB & storage optimization:
 * - Caps Coil memory cache strictly to 12% of available app heap (prevents OOM / GC jank on 4–6 GB devices)
 * - Caps Coil disk cache to a user-configurable limit (`maxImageCacheMb`, default 80 MB)
 * - Enables RGB_565 bitmap decoding for opaque album artwork (50% less bitmap RAM)
 * - Cleanly shuts down replaced ImageLoaders and performs disk cache clearing off the Main thread
 */
class AuroraApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        val limitMb = getDiskCacheLimitMb(this)
        return buildImageLoader(this, limitMb)
    }

    companion object {
        private const val PREFS_NAME = "aurora_cache_prefs"
        private const val KEY_MAX_IMAGE_CACHE_MB = "max_image_cache_mb"
        const val DEFAULT_MAX_IMAGE_CACHE_MB = 80
        private const val MIN_CACHE_MB = 32
        private const val MAX_CACHE_MB = 320
        private val cacheIoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun getDiskCacheLimitMb(context: Context): Int {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return prefs.getInt(KEY_MAX_IMAGE_CACHE_MB, DEFAULT_MAX_IMAGE_CACHE_MB)
                .coerceIn(MIN_CACHE_MB, MAX_CACHE_MB)
        }

        fun updateDiskCacheLimitMb(context: Context, limitMb: Int) {
            val clamped = limitMb.coerceIn(MIN_CACHE_MB, MAX_CACHE_MB)
            val appCtx = context.applicationContext
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putInt(KEY_MAX_IMAGE_CACHE_MB, clamped)
                .apply()
            runCatching {
                val previous = Coil.imageLoader(appCtx)
                val replacement = buildImageLoader(appCtx, clamped)
                Coil.setImageLoader(replacement)
                cacheIoScope.launch {
                    runCatching { previous.shutdown() }
                }
            }
        }

        @OptIn(ExperimentalCoilApi::class)
        fun clearImageCache(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                val loader = Coil.imageLoader(appCtx)
                loader.memoryCache?.clear()
                cacheIoScope.launch {
                    runCatching { loader.diskCache?.clear() }
                }
            }
        }

        fun buildImageLoader(context: Context, maxCacheMb: Int): ImageLoader {
            val appCtx = context.applicationContext
            val clampedMb = maxCacheMb.coerceIn(MIN_CACHE_MB, MAX_CACHE_MB)
            val cacheDir = File(appCtx.cacheDir, "aurora_image_cache")
            return ImageLoader.Builder(appCtx)
                .memoryCache {
                    MemoryCache.Builder(appCtx)
                        .maxSizePercent(0.12)
                        .build()
                }
                .diskCache {
                    DiskCache.Builder()
                        .directory(cacheDir)
                        .maxSizeBytes(clampedMb.toLong() * 1024L * 1024L)
                        .build()
                }
                .allowRgb565(true)
                .respectCacheHeaders(false)
                .crossfade(true)
                .build()
        }
    }
}
