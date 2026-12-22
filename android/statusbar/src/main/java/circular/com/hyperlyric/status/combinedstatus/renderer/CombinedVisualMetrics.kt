package com.hyperlyric.status.combinedstatus.renderer

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import com.hyperlyric.status.combinedstatus.model.CombinedStatusConfig
import com.hyperlyric.status.combinedstatus.model.CombinedStyle
import com.hyperlyric.status.combinedstatus.model.RadioState
import com.hyperlyric.status.combinedstatus.model.SimMode
import com.hyperlyric.status.combinedstatus.model.RingStyle
import com.hyperlyric.status.combinedstatus.model.StatusSnapshot
import com.hyperlyric.status.combinedstatus.model.StyleSettings
import com.hyperlyric.status.combinedstatus.model.isCircular
import com.hyperlyric.status.combinedstatus.model.VisualBounds

/**
 * Measures the actual drawn content of a style and returns its visual bounds.
 *
 * The measurement is done once per [CombinedStatusConfig] on a transparent bitmap at 1:1
 * design scale. It renders a union of representative states (Wi-Fi/no Wi-Fi, charging/no
 * charging, normal/airplane) so that all possible elements are included. The host container
 * can then be sized from "leftmost/rightmost/topmost/bottommost" instead of hand-written
 * per-style padding.
 */
internal object CombinedVisualMetrics {
    private data class MeasureKey(
        val style: CombinedStyle,
        val active: StyleSettings,
        val ringStyle: RingStyle,
        val clockSeconds: Boolean
    )

    private val measuring = ThreadLocal<Boolean>()
    private val cache = object : LinkedHashMap<MeasureKey, VisualBounds>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<MeasureKey, VisualBounds>?): Boolean = size > 48
    }
    private const val MARGIN = 300f

    fun isMeasuring(): Boolean = measuring.get() == true

    fun bounds(config: CombinedStatusConfig): VisualBounds {
        if (measuring.get() == true) return config.baseVisualBounds()
        if (config.style == CombinedStyle.IOS26) return config.baseVisualBounds()
        val key = MeasureKey(config.style, config.active, config.ringStyle, config.clockSeconds)
        synchronized(cache) { cache[key]?.let { return it } }
        measuring.set(true)
        val result = try {
            measure(config, MARGIN)
        } catch (_: Throwable) {
            config.baseVisualBounds()
        } finally {
            measuring.set(false)
        }
        synchronized(cache) { cache[key] = result }
        return result
    }

    private fun representativeStates(config: CombinedStatusConfig): List<StatusSnapshot> {
        val sim = config.active.sim
        val first = if (sim == SimMode.NONE) null else 4
        val second = if (sim == SimMode.BOTH) 3 else null
        val normal = RadioState(
            wifi = 3,
            first = first,
            second = second,
            dataOnSecond = false,
            network = "5GA",
            wifiHotspot = false,
            dataEnabled = true
        )
        val noWifi = normal.copy(wifi = null)
        val airplane = RadioState(
            wifi = null,
            first = first,
            second = second,
            dataOnSecond = false,
            network = "–",
            wifiHotspot = false,
            dataEnabled = false
        )
        val hotspot = normal.copy(wifiHotspot = true, network = "–")
        return listOf(
            StatusSnapshot(100, charging = false, radio = normal),
            StatusSnapshot(100, charging = true, radio = noWifi),
            StatusSnapshot(100, charging = true, radio = airplane, airplane = true),
            StatusSnapshot(100, charging = true, radio = hotspot)
        )
    }

    private fun measure(config: CombinedStatusConfig, margin: Float): VisualBounds {
        val circular = config.style.isCircular
        val designW: Float
        val designH: Float
        val baseLeft: Float
        val baseRight: Float
        val baseTop: Float
        val baseBottom: Float
        val viewportW: Float
        val viewportH: Float
        if (circular) {
            designW = 120f
            designH = 120f
            baseLeft = config.baseCircularLeftOverflow()
            baseRight = config.baseCircularRightOverflow()
            baseTop = config.baseCircularTopOverflow()
            baseBottom = config.baseCircularBottomOverflow()
            viewportW = 120f
            viewportH = 120f + baseTop + baseBottom
        } else {
            designW = 100f * config.baseAspect(showNetwork = true)
            designH = 100f
            baseLeft = config.baseContentLeftOverflow()
            baseRight = config.baseContentRightOverflow()
            baseTop = config.baseContentTopOverflow()
            baseBottom = config.baseContentBottomOverflow()
            viewportW = designW + baseLeft + baseRight
            viewportH = designH + baseTop + baseBottom
        }

        val width = (viewportW + margin * 2f).toInt().coerceAtLeast(1)
        val height = (viewportH + margin * 2f).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val drawable = CombinedStatusDrawable()
        drawable.setBounds(
            margin.toInt(), margin.toInt(),
            (margin + viewportW).toInt(), (margin + viewportH).toInt()
        )

        val clock = if (config.clockSeconds) "23:59:59" else "23:59"
        for (state in representativeStates(config)) {
            try {
                drawable.update(
                    config, state, Color.WHITE, clock, 0f, false
                )
                drawable.draw(canvas)
            } catch (_: Throwable) {
                // Keep the pixels already drawn; measurement will fall back if nothing was produced.
            }
        }

        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        var minX = Int.MAX_VALUE
        var maxX = -1
        var minY = Int.MAX_VALUE
        var maxY = -1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if ((pixels[row + x] ushr 24) != 0) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX < minX || maxY < minY) {
            bitmap.recycle()
            return config.baseVisualBounds()
        }
        if ((minX <= 1 || minY <= 1 || maxX >= width - 2 || maxY >= height - 2) && margin < 1200f) {
            bitmap.recycle()
            return measure(config, margin * 2f)
        }
        bitmap.recycle()

        // During measurement the draw origin for design (0,0) is:
        //   x = margin + baseLeft (non-circular) / margin (circular)
        //   y = margin + baseTop
        // and one design unit is one pixel.
        val originX = margin + baseLeft
        val originY = margin + baseTop
        // 允许负值：内容没有贴到设计框边缘时，负溢出会把空白也裁掉，
        // 最终容器宽 = maxX - minX，高 = maxY - minY。
        val left = originX - minX
        val right = (maxX + 1) - (originX + designW)
        val top = originY - minY
        val bottom = (maxY + 1) - (originY + designH)
        return VisualBounds(left, right, top, bottom)
    }
}
