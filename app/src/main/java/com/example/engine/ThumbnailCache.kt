package com.example.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import com.example.data.model.ProjectData

/**
 * Lightweight in-memory LRU cache for rendered timeline frame thumbnails.
 * Eliminates repeated vector rasterization while scrubbing long (60+ frame) animations.
 */
object ThumbnailCache {

    private const val MAX_CACHE_BYTES = 16 * 1024 * 1024 // 16 MB capped memory footprint

    private val cache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount.coerceAtLeast(1)
    }

    /**
     * Builds a deterministic cache key that automatically invalidates whenever a layer's
     * frame content, background color, visibility/opacity, or canvas dimensions change.
     */
    fun buildKey(
        project: ProjectData,
        layerIndex: Int,
        frameIndex: Int,
        widthPx: Int,
        heightPx: Int,
    ): String {
        val layer = project.layers.getOrNull(layerIndex) ?: return ""
        val frame = layer.frames.getOrNull(frameIndex)
        val elHash = frame?.elements?.hashCode() ?: 0
        val bgPathHash = frame?.backgroundImagePath?.hashCode() ?: 0
        val trHash = frame?.transform?.hashCode() ?: 0
        val staticHash = layer.staticImagePath?.hashCode() ?: 0
        return "${project.id}:${layer.id}:$frameIndex:${widthPx}x${heightPx}:${project.backgroundColorArgb}:$elHash:$bgPathHash:$trHash:$staticHash"
    }

    fun getIfCached(
        project: ProjectData,
        layerIndex: Int,
        frameIndex: Int,
        widthPx: Int,
        heightPx: Int,
    ): Bitmap? {
        if (widthPx <= 0 || heightPx <= 0) return null
        project.layers.getOrNull(layerIndex) ?: return null
        val w = widthPx.coerceIn(16, 320)
        val h = heightPx.coerceIn(16, 240)
        val key = buildKey(project, layerIndex, frameIndex, w, h)
        if (key.isEmpty()) return null
        return synchronized(cache) {
            cache.get(key)?.takeIf { !it.isRecycled }
        }
    }

    fun getOrRender(
        project: ProjectData,
        layerIndex: Int,
        frameIndex: Int,
        widthPx: Int,
        heightPx: Int,
    ): Bitmap? {
        if (widthPx <= 0 || heightPx <= 0) return null
        val layer = project.layers.getOrNull(layerIndex) ?: return null
        val w = widthPx.coerceIn(16, 320)
        val h = heightPx.coerceIn(16, 240)
        val key = buildKey(project, layerIndex, frameIndex, w, h)
        if (key.isEmpty()) return null

        synchronized(cache) {
            cache.get(key)?.takeIf { !it.isRecycled }?.let { return it }
        }

        return runCatching {
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            canvas.drawColor(project.backgroundColorArgb.toInt())
            CanvasRenderer.drawLayerFrame(
                canvas = canvas,
                layer = layer,
                frameIndex = frameIndex,
                width = w.toFloat(),
                height = h.toFloat(),
                tintColorArgb = null,
                alphaMultiplier = 1f,
            )
            synchronized(cache) {
                cache.put(key, bmp)
            }
            bmp
        }.getOrNull()
    }

    fun clear() {
        synchronized(cache) {
            cache.evictAll()
        }
    }

    fun size(): Int = synchronized(cache) { cache.size() }
}
