package io.github.hypertoolspro.compose.theme

/**
 * One separable box-blur pass over ARGB pixels.
 *
 * Repeated pairs of passes approximate a Gaussian. The sliding window is O(width * height), so this
 * is cheap enough to run once when the wallpaper or its blur setting changes, instead of running a
 * per-frame RenderEffect.
 */
internal fun boxBlurPixels(
    src: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    horizontal: Boolean,
): IntArray {
    require(width > 0 && height > 0) { "width and height must be positive" }
    require(src.size == width * height) { "pixel array does not match dimensions" }
    if (radius <= 0) return src.copyOf()

    val dst = IntArray(src.size)
    val window = radius * 2 + 1
    if (horizontal) {
        for (y in 0 until height) {
            val row = y * width
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val p = src[row + i.coerceIn(0, width - 1)]
                a += p ushr 24
                r += (p ushr 16) and 0xFF
                g += (p ushr 8) and 0xFF
                b += p and 0xFF
            }
            for (x in 0 until width) {
                dst[row + x] = ((a / window) shl 24) or
                    ((r / window) shl 16) or
                    ((g / window) shl 8) or
                    (b / window)
                val out = src[row + (x - radius).coerceIn(0, width - 1)]
                val into = src[row + (x + radius + 1).coerceIn(0, width - 1)]
                a += (into ushr 24) - (out ushr 24)
                r += ((into ushr 16) and 0xFF) - ((out ushr 16) and 0xFF)
                g += ((into ushr 8) and 0xFF) - ((out ushr 8) and 0xFF)
                b += (into and 0xFF) - (out and 0xFF)
            }
        }
    } else {
        for (x in 0 until width) {
            var a = 0
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val p = src[i.coerceIn(0, height - 1) * width + x]
                a += p ushr 24
                r += (p ushr 16) and 0xFF
                g += (p ushr 8) and 0xFF
                b += p and 0xFF
            }
            for (y in 0 until height) {
                dst[y * width + x] = ((a / window) shl 24) or
                    ((r / window) shl 16) or
                    ((g / window) shl 8) or
                    (b / window)
                val out = src[(y - radius).coerceIn(0, height - 1) * width + x]
                val into = src[(y + radius + 1).coerceIn(0, height - 1) * width + x]
                a += (into ushr 24) - (out ushr 24)
                r += ((into ushr 16) and 0xFF) - ((out ushr 16) and 0xFF)
                g += ((into ushr 8) and 0xFF) - ((out ushr 8) and 0xFF)
                b += (into and 0xFF) - (out and 0xFF)
            }
        }
    }
    return dst
}
