package com.example.core

import android.graphics.Bitmap
import android.util.LruCache

data class MemoryTelemetry(
    val usedHeapMb: Int,
    val maxHeapMb: Int,
    val thumbnailCacheKb: Int,
) {
    val usageFraction: Float get() = if (maxHeapMb > 0) usedHeapMb.toFloat() / maxHeapMb.toFloat() else 0f
}

object NexoraMemoryManager {
    private val maxCacheKb: Int by lazy {
        val maxMemoryKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        (maxMemoryKb / 12).coerceIn(4 * 1024, 32 * 1024)
    }

    private val thumbnailCache: LruCache<String, Bitmap> by lazy {
        object : LruCache<String, Bitmap>(maxCacheKb) {
            override fun sizeOf(key: String, value: Bitmap): Int {
                return (value.byteCount / 1024).coerceAtLeast(1)
            }
        }
    }

    fun putThumbnail(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            thumbnailCache.put(key, bitmap)
        }
    }

    fun getThumbnail(key: String): Bitmap? {
        val bmp = thumbnailCache.get(key)
        return if (bmp != null && !bmp.isRecycled) bmp else null
    }

    fun trimCache(aggressive: Boolean = false) {
        if (aggressive) {
            thumbnailCache.evictAll()
            NexoraLogger.i("Memory", "Evicted all cached thumbnails on memory pressure")
        } else {
            thumbnailCache.trimToSize(maxCacheKb / 2)
            NexoraLogger.d("Memory", "Trimmed thumbnail LRU cache to 50%")
        }
    }

    fun telemetry(): MemoryTelemetry {
        val rt = Runtime.getRuntime()
        val used = ((rt.totalMemory() - rt.freeMemory()) / (1024L * 1024L)).toInt()
        val max = (rt.maxMemory() / (1024L * 1024L)).toInt()
        return MemoryTelemetry(
            usedHeapMb = used.coerceAtLeast(1),
            maxHeapMb = max.coerceAtLeast(1),
            thumbnailCacheKb = thumbnailCache.size(),
        )
    }
}
