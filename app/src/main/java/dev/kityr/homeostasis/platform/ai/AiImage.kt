package dev.kityr.homeostasis.platform.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import androidx.core.net.toUri
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.Base64

object AiImage {
    const val MAX_DIM = 1024
    const val JPEG_QUALITY = 85
    const val DATA_URL_PREFIX = "data:image/jpeg;base64,"

    fun scaleDimensions(width: Int, height: Int, maxDim: Int): Pair<Int, Int>? {
        if (width <= 0 || height <= 0 || maxDim <= 0) return null
        var w = width
        var h = height
        if (w > maxDim || h > maxDim) {
            if (w >= h) {
                w = maxDim
                h = (height.toDouble() * maxDim.toDouble() / width.toDouble() + 0.5).toInt()
            } else {
                h = maxDim
                w = (width.toDouble() * maxDim.toDouble() / height.toDouble() + 0.5).toInt()
            }
            if (w < 1) w = 1
            if (h < 1) h = 1
        }
        return w to h
    }

    fun sampleSize(width: Int, height: Int, maxDim: Int): Int {
        if (width <= 0 || height <= 0 || maxDim <= 0) return 1
        var sample = 1
        while (maxOf(width / (sample * 2), height / (sample * 2)) >= maxDim) {
            sample *= 2
        }
        return sample
    }

    fun bitmapToDataUrl(bitmap: Bitmap, maxDim: Int = MAX_DIM): String? {
        val dims = scaleDimensions(bitmap.width, bitmap.height, maxDim) ?: return null
        val (targetW, targetH) = dims
        val scaled = if (targetW != bitmap.width || targetH != bitmap.height) {
            bitmap.scale(targetW, targetH, true)
        } else {
            bitmap
        }
        return try {
            val out = ByteArrayOutputStream()
            if (!scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                return null
            }
            DATA_URL_PREFIX + Base64.getEncoder().encodeToString(out.toByteArray())
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    fun inputToDataUrl(context: Context, input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("data:image/")) return trimmed
        return try {
            when {
                trimmed.startsWith("content://") -> {
                    val uri = trimmed.toUri()
                    decodeFromStream {
                        context.contentResolver.openInputStream(uri)
                    }
                }
                trimmed.startsWith("file://") -> {
                    val path = trimmed.toUri().path ?: return null
                    decodeFromStream { java.io.File(path).inputStream() }
                }
                else -> decodeFromStream { java.io.File(trimmed).inputStream() }
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun decodeFromStream(open: () -> InputStream?): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize(bounds.outWidth, bounds.outHeight, MAX_DIM)
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = open()?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        return try {
            bitmapToDataUrl(decoded)
        } finally {
            decoded.recycle()
        }
    }
}
