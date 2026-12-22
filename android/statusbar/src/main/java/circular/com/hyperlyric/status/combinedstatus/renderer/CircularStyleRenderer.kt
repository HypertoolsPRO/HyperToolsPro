package com.hyperlyric.status.combinedstatus.renderer

import android.graphics.Canvas
import android.graphics.Rect
import com.cyzah.circular.core.graphics.IconPainter
import com.cyzah.circular.core.network.IconState
import com.hyperlyric.status.combinedstatus.model.CombinedStatusConfig
import com.hyperlyric.status.combinedstatus.model.CombinedStyle
import com.hyperlyric.status.combinedstatus.model.StatusSnapshot
import com.hyperlyric.status.combinedstatus.model.SimMode
import com.hyperlyric.status.combinedstatus.model.StyleSettings
import kotlin.math.min

/** Circular 三种排列在 HyperBar 单一宿主内的绘制适配。 */
internal class CircularStyleRenderer {
    private val painter by lazy { IconPainter() }

    private fun stateFor(snapshot: StatusSnapshot, c: StyleSettings): IconState {
        val s = IconState()
        s.battery = snapshot.battery.coerceIn(0, 100)
        s.charging = snapshot.charging
        s.powerSave = snapshot.saver
        s.performanceMode = snapshot.performance
        s.airplane = snapshot.airplane && c.airplaneReplace && c.sim != SimMode.NONE
        s.dataEnabled = if (c.networkLabelAuto) snapshot.radio.network != "–" else c.showNetworkLabel
        val r = snapshot.radio
        s.wifiKnown = true
        s.wifiEnabled = r.wifi != null
        s.wifiConnected = r.wifi != null
        s.wifiLevel = r.wifi ?: -1
        s.mobileKnown = true
        s.simPresent = r.first != null || r.second != null
        s.inService = r.first != null && r.first > 0
        s.mobileLevel = r.first ?: -1
        s.secondaryKnown = true
        s.secondarySimPresent = r.second != null
        s.secondaryInService = r.second != null && r.second > 0
        s.secondaryLevel = r.second ?: -1
        s.mobileSlot = 0
        s.secondarySlot = 1
        s.mobileTechnology = r.network
        return s
    }

    private fun mapFontWeight(v: Int): Int =
        80 + (((v.coerceIn(300, 900) - 300) * 100) / 600)

    fun draw(canvas: Canvas, bounds: Rect, config: CombinedStatusConfig, snapshot: StatusSnapshot, tint: Int, collapse: Float) {
        if (bounds.isEmpty) return
        val style = config.style
        val c = config.active
        painter.setWeightPercent(c.stroke)
        painter.setSignalWeightPercent(c.signalStroke)
        painter.signalScale = c.signalScale / 100f
        painter.setNetworkWeights(c.wifiStroke, mapFontWeight(c.networkWeight))
        painter.setBatteryWeightPercent(mapFontWeight(c.textWeight))
        painter.setBoltWeightPercent(c.boltStroke)
        painter.setBatteryText(c.textScale)
        painter.setAirplaneScale(c.airplaneScale)
        painter.setCentreSizes(c.wifiScale, c.networkScale)
        painter.setShowPercent(c.numbers)
        painter.setSwapContents(c.swap)
        painter.setGroupedDots(style == CombinedStyle.CIRC_GROUPED || style == CombinedStyle.CIRC_GROUPED_EIGHT)
        painter.setEightDotGroups(style == CombinedStyle.CIRC_GROUPED_EIGHT)
        painter.setDataArrowsVisible(snapshot.radio.dataEnabled)
        painter.setCapsuleDual(style == CombinedStyle.CIRC_CAPSULE)
        painter.setCapsuleCentred(style == CombinedStyle.CIRC_CAPSULE)
        painter.setCapsuleAspect(config.aspect(showNetwork = false))
        painter.setStatusColors(c.chargingColor, c.lowColor, c.saverColor, c.performanceColor)
        painter.setMotion(collapse)
        val leftOverflow = config.circularLeftOverflow()
        val rightOverflow = config.circularRightOverflow()
        val contentWidth = 120f + leftOverflow + rightOverflow
        val topOverflow = config.circularTopOverflow()
        val bottomOverflow = config.circularBottomOverflow()
        val contentHeight = 120f + topOverflow + bottomOverflow
        val scale = min(bounds.width() / contentWidth, bounds.height() / contentHeight)
        painter.offsetUnit = 120f / 24f
        painter.timeOffsetX = c.timeOffsetX; painter.timeOffsetY = c.timeOffsetY
        painter.textOffsetX = c.textOffsetX; painter.textOffsetY = c.textOffsetY
        painter.wifiOffsetX = c.wifiOffsetX; painter.wifiOffsetY = c.wifiOffsetY
        painter.signalOffsetX = c.signalOffsetX; painter.signalOffsetY = c.signalOffsetY
        painter.airplaneOffsetX = c.airplaneOffsetX; painter.airplaneOffsetY = c.airplaneOffsetY
        painter.boltOffsetX = c.boltOffsetX; painter.boltOffsetY = c.boltOffsetY
        painter.batteryOffsetX = c.batteryOffsetX
        painter.batteryOffsetY = c.batteryOffsetY
        painter.batteryScale = (c.batteryScale / 100f).coerceIn(0.1f, 1.5f)
        val left = bounds.exactCenterX() - contentWidth * scale / 2f
        val top = bounds.exactCenterY() - contentHeight * scale / 2f
        val save = canvas.save()
        try {
            canvas.translate(left, top)
            canvas.scale(scale, scale)
            canvas.translate(leftOverflow, topOverflow)
            val state = stateFor(snapshot, c)
            if (c.sim == SimMode.NONE || (snapshot.airplane && !c.airplaneReplace)) {
                painter.drawPartMasked(
                    canvas, 0f, 0f, 120f, state, tint, c.statusColors,
                    7 or IconPainter.MASK_HIDE_SIGNALS, 1f
                )
            } else {
                painter.draw(canvas, 0f, 0f, 120f, state, tint, c.statusColors)
            }
        } finally {
            canvas.restoreToCount(save)
        }
    }
}
