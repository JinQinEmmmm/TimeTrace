package com.timetrace.storage.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * 图片 / 视频缩略图加载器：内存 LruCache（按字节计）+ IO 线程解码。
 */
object ThumbnailLoader {

    private const val MAX_CACHE_BYTES = 24 * 1024 * 1024
    private const val THUMB_SIZE = 128

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    // 限制同时解码的数量，避免列表快速切换时大量解码抢占 CPU / 内存
    private val decodePermits = Semaphore(3)

    private fun cacheKey(item: FileItem): String =
        item.path + "|" + item.lastModified + "|" + item.size

    fun peek(item: FileItem): Bitmap? = cache.get(cacheKey(item))

    fun evict(item: FileItem) {
        cache.remove(cacheKey(item))
    }

    suspend fun load(item: FileItem): Bitmap? {
        val key = cacheKey(item)
        cache.get(key)?.let { return it }
        val bitmap = decodePermits.withPermit {
            cache.get(key)?.let { return@withPermit it }
            withContext(Dispatchers.IO) {
                try {
                    when (item.category) {
                        FileCategory.IMAGE -> decodeImage(item.path)
                        FileCategory.VIDEO -> decodeVideoFrame(item.path)
                        else -> null
                    }
                } catch (e: Exception) {
                    null
                }
            }
        }
        if (bitmap != null) {
            cache.put(key, bitmap)
        }
        return bitmap
    }

    private fun decodeImage(path: String): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / (sample * 2) >= THUMB_SIZE && bounds.outHeight / (sample * 2) >= THUMB_SIZE) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val raw = BitmapFactory.decodeFile(path, options) ?: return null
        return scaleToThumb(raw)
    }

    private fun decodeVideoFrame(path: String): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            val frame = retriever.getFrameAtTime(
                1_000_000L,
                MediaMetadataRetriever.OPTION_CLOSEST_SYNC
            ) ?: return null
            scaleToThumb(frame)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun scaleToThumb(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        if (width <= 0 || height <= 0) return source
        if (width <= THUMB_SIZE && height <= THUMB_SIZE) return source
        val scale = THUMB_SIZE.toFloat() / maxOf(width, height)
        val newWidth = (width * scale).toInt().coerceAtLeast(1)
        val newHeight = (height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, newWidth, newHeight, true)
        if (scaled !== source) {
            source.recycle()
        }
        return scaled
    }
}
