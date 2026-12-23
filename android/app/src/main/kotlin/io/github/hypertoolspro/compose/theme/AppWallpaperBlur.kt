package io.github.hypertoolspro.compose.theme

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** Downscaled, pre-blurred wallpaper. Returns null when the bitmap cannot be read safely. */
internal suspend fun blurWallpaper(
    image: ImageBitmap,
    radiusDp: Long,
    density: Float,
    screenMaxEdge: Int,
): ImageBitmap? {
    if (radiusDp <= 0L || density <= 0f || screenMaxEdge <= 0) return null
    val source = image.asAndroidBitmap()
    val sourceMaxEdge = max(source.width, source.height).coerceAtLeast(1)
    val targetEdge = min(512, min(screenMaxEdge, sourceMaxEdge)).coerceAtLeast(1)
    val scale = targetEdge.toFloat() / sourceMaxEdge
    val width = max(1, (source.width * scale).roundToInt())
    val height = max(1, (source.height * scale).roundToInt())
    val scaled = if (width == source.width && height == source.height) {
        source
    } else {
        Bitmap.createScaledBitmap(source, width, height, true)
    }
    try {
        val pixels = IntArray(width * height)
        scaled.getPixels(pixels, 0, width, 0, 0, width, height)
        // Two H+V box pairs give roughly a Gaussian sigma close to Android's blur radius.
        val radiusAtTarget = (radiusDp.toFloat() * density * targetEdge / screenMaxEdge * 0.9f)
            .roundToInt()
            .coerceAtLeast(1)
        var blurred = pixels
        repeat(2) {
            currentCoroutineContext().ensureActive()
            blurred = boxBlurPixels(blurred, width, height, radiusAtTarget, horizontal = true)
            currentCoroutineContext().ensureActive()
            blurred = boxBlurPixels(blurred, width, height, radiusAtTarget, horizontal = false)
        }
        return Bitmap.createBitmap(blurred, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
    } finally {
        if (scaled !== source) scaled.recycle()
    }
}
