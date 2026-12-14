package com.example

import android.app.Application
import android.content.ComponentCallbacks2
import coil.Coil
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import java.io.File

/**
 * پیکربندی متمرکز و محدودکننده مصرف حافظه و کش دیسک Coil (PERF-11):
 * - محدودسازی MemoryCache به حداکثر ۱۸٪ حافظه در دسترس فرآیند
 * - محدودسازی DiskCache به ۳۲ مگابایت در مسیر cacheDir/coil_image_cache
 * - فعال‌سازی allowRgb565 برای تصاویر مات جهت کاهش حدود ۵۰٪ مصرف رم بیت‌مپ
 * - پاک‌سازی کنترل‌شده MemoryCache هنگام فشار حافظه سیستم
 */
class ZarNegarApplication : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { com.example.data.api.NetworkClientProvider.imageClient }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.18)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "coil_image_cache"))
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .allowRgb565(true)
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW
        ) {
            runCatching { Coil.imageLoader(this).memoryCache?.trimMemory(level) }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { Coil.imageLoader(this).memoryCache?.clear() }
    }
}
