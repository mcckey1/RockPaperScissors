package com.colourmatch.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.core.content.FileProvider
import com.colourmatch.app.colour.ColourMath
import java.io.File
import kotlin.math.roundToInt

object ImageTools {

    /** Decodes a photo (honouring EXIF rotation), scaled so its longest side is at most [maxSide]. */
    fun load(context: Context, uri: Uri, maxSide: Int = 1600): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            // Software bitmaps so we can read pixels back.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val scale = maxSide.toFloat() / maxOf(w, h)
            if (scale < 1f) {
                decoder.setTargetSize((w * scale).roundToInt().coerceAtLeast(1), (h * scale).roundToInt().coerceAtLeast(1))
            }
        }
    }

    /** Main colour of the garment in the photo. */
    fun dominantColour(bitmap: Bitmap): Int {
        val target = 96
        val scale = target.toFloat() / maxOf(bitmap.width, bitmap.height)
        val small = if (scale < 1f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(1),
                (bitmap.height * scale).roundToInt().coerceAtLeast(1),
                true,
            )
        } else {
            bitmap
        }
        val px = IntArray(small.width * small.height)
        small.getPixels(px, 0, small.width, 0, 0, small.width, small.height)
        return ColourMath.dominantColour(px, small.width, small.height)
    }

    /** Median colour of a small square around (x, y), in bitmap pixel coordinates. */
    fun sampleAt(bitmap: Bitmap, x: Float, y: Float): Int {
        val radius = maxOf(3, minOf(bitmap.width, bitmap.height) / 60)
        val cx = x.roundToInt().coerceIn(0, bitmap.width - 1)
        val cy = y.roundToInt().coerceIn(0, bitmap.height - 1)
        val left = (cx - radius).coerceAtLeast(0)
        val top = (cy - radius).coerceAtLeast(0)
        val right = (cx + radius).coerceAtMost(bitmap.width - 1)
        val bottom = (cy + radius).coerceAtMost(bitmap.height - 1)
        val w = right - left + 1
        val h = bottom - top + 1
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, left, top, w, h)
        return ColourMath.medianColour(px)
    }

    /** A fresh file the camera app can write a full-resolution photo into. */
    fun newCameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "photos").apply { mkdirs() }
        // Tidy up photos from earlier sessions; we only need them briefly.
        val dayAgo = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
        dir.listFiles()?.filter { it.lastModified() < dayAgo }?.forEach { it.delete() }
        val file = File(dir, "photo_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }
}
