package com.oemcluster.pro.renderer

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Offline SAF [Uri] görselleri için bellek güvenli LRU önbellek.
 * DrawScope içinde yalnızca [getCached] senkron okunur (sıfır G/Ç ve sıfır tahsisat).
 */
object StudioBitmapCache {
    private const val MAX_ENTRIES = 16
    private val lock = Any()
    private val cache = object : LinkedHashMap<String, ImageBitmap>(MAX_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean {
            return size > MAX_ENTRIES
        }
    }

    fun getCached(uriString: String): ImageBitmap? {
        if (uriString.isBlank()) return null
        return synchronized(lock) { cache[uriString] }
    }

    fun putCached(uriString: String, bitmap: ImageBitmap) {
        if (uriString.isBlank()) return
        synchronized(lock) {
            cache[uriString] = bitmap
        }
    }

    fun loadFromUri(context: Context, uriString: String, maxDimPx: Int = 1280): ImageBitmap? {
        if (uriString.isBlank()) return null
        getCached(uriString)?.let { return it }
        return runCatching {
            val uri = Uri.parse(uriString)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w <= 0 || h <= 0) return@runCatching null

            var inSample = 1
            while ((w / inSample) > maxDimPx || (h / inSample) > maxDimPx) {
                inSample *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = inSample.coerceAtLeast(1)
            }
            val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return@runCatching null

            val imageBitmap = decoded.asImageBitmap()
            putCached(uriString, imageBitmap)
            imageBitmap
        }.getOrNull()
    }

    suspend fun preloadUris(context: Context, uris: Collection<String>) {
        val missing = uris.filter { it.isNotBlank() && getCached(it) == null }.distinct()
        if (missing.isEmpty()) return
        withContext(Dispatchers.IO) {
            missing.forEach { uri ->
                loadFromUri(context, uri)
            }
        }
    }
}
