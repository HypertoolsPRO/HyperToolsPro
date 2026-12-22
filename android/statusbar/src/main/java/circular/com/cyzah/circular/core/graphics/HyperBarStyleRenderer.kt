package com.cyzah.circular.core.graphics

import android.graphics.Canvas
import com.cyzah.circular.core.network.IconState
import com.cyzah.circular.domain.settings.AppearanceSettings
import com.hyperlyric.status.combinedstatus.model.CombinedStatusConfig
import com.hyperlyric.status.combinedstatus.model.CombinedStyle
import com.hyperlyric.status.combinedstatus.model.RadioState
import com.hyperlyric.status.combinedstatus.model.RingStyle
import com.hyperlyric.status.combinedstatus.model.SimMode
import com.hyperlyric.status.combinedstatus.model.StatusSnapshot
import com.cyzah.circular.core.graphics.geometry.CapsuleGeometry
import com.hyperlyric.status.combinedstatus.renderer.CombinedStatusDrawable
import kotlin.math.max

/** HyperBar 的胶囊 / 月弧 / iOS 26 外观，使用 Circular 现有状态数据。 */
internal class HyperBarStyleRenderer {
    private val drawable = CombinedStatusDrawable()

    private fun configFor(
        style: CombinedStyle,
        state: IconState,
        settings: AppearanceSettings?,
        hyperStyle: Int
    ): CombinedStatusConfig {
        val dual = state.dualSim()
        val sim = if (dual) SimMode.BOTH else SimMode.DATA
        val weight = settings?.weight() ?: 100
        val wifiWeight = settings?.wifiWeight() ?: 100
        val textWeight = mappedWeight(settings?.percentWeight() ?: 100)
        val networkWeight = mappedWeight(settings?.technologyWeight() ?: 100)
        val showNetwork = state.centreTechnology().isNotEmpty()
        val ring = if (hyperStyle == 5) RingStyle.APPLE_DUO else RingStyle.CLASSIC
        var config = CombinedStatusConfig(style = style, ringStyle = ring)
        config = config.edit(style, ring) {
            it.copy(
                clock = false,
                showNetworkLabel = showNetwork,
                sim = sim,
                statusColors = settings?.coloured() ?: true,
                numbers = settings?.showPercent() ?: false,
                swap = settings?.swapContents() ?: false,
                stroke = weight,
                signalStroke = weight,
                wifiStroke = wifiWeight,
                networkWeight = networkWeight,
                textWeight = textWeight,
                boltStroke = weight,
                textScale = settings?.percentScale() ?: 100,
                wifiScale = settings?.wifiScale() ?: 100,
                networkScale = settings?.technologyScale() ?: 100,
                lowThreshold = settings?.lowBatteryThreshold() ?: 15,
                chargingColor = settings?.chargeColor() ?: 0xFF18C981.toInt(),
                lowColor = settings?.lowColor() ?: 0xFFFF4B55.toInt(),
                saverColor = settings?.saverColor() ?: 0xFFFFB51B.toInt()
            )
        }
        return config
    }

    private fun mappedWeight(value: Int): Int {
        // Circular uses 20..300 for font/line weight; HyperBar uses 300..900.
        return (300 + (value.coerceIn(20, 300) - 20) * 600 / 280).coerceIn(300, 900)
    }

    private fun radioFor(state: IconState): RadioState {
        val dual = state.dualSim()
        val first = if (dual) state.card1Level() else state.mobileLevel
        val second = if (dual) state.card2Level() else null
        val wifi = if (state.showWifi()) max(0, state.wifiLevel) else null
        return RadioState(
            wifi = wifi,
            first = if (first >= 0 && state.simPresent && !state.airplane) first else 0,
            second = if (dual && second != null && second >= 0 && !state.airplane) second else null,
            dataOnSecond = !state.mobileIsSlot0(),
            network = state.centreTechnology().ifEmpty { state.mobileTechnology }.ifEmpty { "–" },
            dataEnabled = state.dataEnabled
        )
    }

    private fun styleFor(hyperStyle: Int): CombinedStyle? = when (hyperStyle) {
        1 -> CombinedStyle.CAPSULE
        2 -> CombinedStyle.CRESCENT
        3 -> CombinedStyle.IOS26
        4, 5 -> CombinedStyle.RING
        else -> null
    }

    fun aspect(state: IconState, hyperStyle: Int, settings: AppearanceSettings? = null): Float {
        val style = styleFor(hyperStyle) ?: return 1f
        val config = configFor(style, state, settings, hyperStyle)
        val radio = radioFor(state)
        return config.aspect(showNetwork = config.showsNetworkSlot(radio.wifi != null))
    }

    fun reserveWidth(state: IconState, hyperStyle: Int, settings: AppearanceSettings? = null): Float {
        val aspect = aspect(state, hyperStyle, settings)
        val bodyWidth = 120f * aspect
        // Same visible left gap and right shift as the Circular capsule.
        return CapsuleGeometry.reserveWidth(bodyWidth, 1f)
    }

    fun draw(
        painter: IconPainter,
        canvas: Canvas,
        state: IconState,
        tint: Int,
        mask: Int,
        hyperStyle: Int,
        settings: AppearanceSettings?
    ) {
        val style = styleFor(hyperStyle) ?: return
        val config = configFor(style, state, settings, hyperStyle)
        val radio = radioFor(state)
        val snapshot = StatusSnapshot(
            battery = state.battery.coerceIn(0, 100),
            charging = state.charging,
            saver = state.powerSave,
            radio = radio
        )
        drawable.update(
            config,
            snapshot,
            tint,
            clock = "",
            collapseProgress = 0f,
            hideNetwork = (mask and IconPainter.Companion.MASK_HIDE_WIFI) != 0,
            numberProgress = 1f,
            chargeProgress = if (snapshot.charging) 1f else 0f,
            boltProgress = if (snapshot.charging) 1f else 0f
        )
        val save = canvas.save()
        try {
            val width = 120f * aspect(state, hyperStyle, settings)
            val left = when {
                hyperStyle == 2 -> 0f
                painter.capsuleCentred -> 60f - width / 2f
                else -> 120f - width - IconPainter.Companion.CAPSULE_SHIFT_X
            }
            drawable.setBounds(left.toInt(), 0, (left + width).toInt(), 120)
            drawable.draw(canvas)
        } finally {
            canvas.restoreToCount(save)
        }
    }
}
