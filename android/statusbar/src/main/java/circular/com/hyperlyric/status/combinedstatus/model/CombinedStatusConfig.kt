package com.hyperlyric.status.combinedstatus.model

import com.hyperlyric.status.combinedstatus.renderer.CombinedVisualMetrics
import org.json.JSONObject
import kotlin.math.sqrt

/** 2.4.4 调整了八点分组的默认点径；旧配置读取时按版本迁移一次。 */
private const val STYLE_DEFAULTS_VERSION = 2

enum class CombinedStyle(val id: String, val label: String) {
    RING("ring", "圆环"),
    CAPSULE("capsule", "胶囊二"),
    CRESCENT("crescent", "月弧"),
    IOS26("ios26", "iOS 26"),
    CIRC_LAYERED("circle_layered", "双层信号"),
    CIRC_GROUPED("circle_grouped", "四点分组"),
    CIRC_GROUPED_EIGHT("circle_grouped_eight", "八点分组"),
    CIRC_CAPSULE("circle_capsule", "胶囊一")
}

val CombinedStyle.isCircular: Boolean
    get() = this == CombinedStyle.CIRC_LAYERED || this == CombinedStyle.CIRC_GROUPED || this == CombinedStyle.CIRC_GROUPED_EIGHT || this == CombinedStyle.CIRC_CAPSULE

enum class RingStyle(val id: String, val label: String) {
    CLASSIC("classic", "经典"), APPLE_DUO("apple_duo", "iPhone Duo")
}

enum class SimMode(val id: String, val label: String) {
    NONE("none", "隐藏"), DATA("data", "数据卡"), BOTH("both", "双卡")
}

internal object Ios26Metrics {
    const val SCALE = 100f / 96f
    const val SIGNAL_W = 138f * SCALE
    const val NET_W = 128f * SCALE
    const val BATTERY_W = 200f * SCALE
    // Calibrated to HyperOS 4 native status bar icons (20dp boxes with ~2.1-2.5dp built-in side pad,
    // yielding ~4.3-4.5dp ink-to-ink gaps at 13dp icon height).
    const val PAD_LEFT = 5.5f
    const val PAD_RIGHT = 15.0f
    const val GAP = 20.0f

    fun signalWidth(signalScalePct: Int): Float = SIGNAL_W * (signalScalePct / 100f)

    fun networkSlotWidth(wifiScalePct: Int, networkScalePct: Int): Float =
        NET_W * (maxOf(wifiScalePct, networkScalePct) / 100f)

    fun batteryWidth(batteryScalePct: Int): Float = BATTERY_W * (batteryScalePct / 100f)

    fun totalWidth(
        sim: SimMode,
        iconGapPct: Int,
        showNetwork: Boolean = true,
        signalScalePct: Int = 100,
        wifiScalePct: Int = 100,
        networkScalePct: Int = 100,
        batteryScalePct: Int = 100,
        networkSlotWidthOverride: Float? = null
    ): Float {
        val g = iconGapPct / 100f
        val gap = GAP * g
        val sig = if (sim == SimMode.NONE) 0f else signalWidth(signalScalePct) + gap
        val netWidth = networkSlotWidthOverride ?: networkSlotWidth(wifiScalePct, networkScalePct)
        val net = if (showNetwork) netWidth + gap else 0f
        val bat = batteryWidth(batteryScalePct)
        return PAD_LEFT * g + sig + net + bat + PAD_RIGHT
    }
}

data class CombinedStatusConfig(
    val enabled: Boolean = true,
    val style: CombinedStyle = CombinedStyle.CRESCENT,
    val avoidIsland: Boolean = true,
    val chargeDemo: Boolean = true,
    val clockSeconds: Boolean = false,
    private val profiles: Map<CombinedStyle, StyleSettings> = CombinedStyle.entries.associateWith {
        StyleSettings.defaultsFor(it)
    },
    val ringStyle: RingStyle = RingStyle.CLASSIC,
    private val duoProfile: StyleSettings = StyleSettings.duoDefaults(),
    val styleDefaultsVersion: Int = STYLE_DEFAULTS_VERSION
) {
    val isDuo: Boolean get() = style == CombinedStyle.RING && ringStyle == RingStyle.APPLE_DUO
    val active: StyleSettings get() = if (isDuo) duoProfile else profiles.getValue(style)
    val showTime: Boolean get() = style == CombinedStyle.CAPSULE && active.clock
    val showSeconds: Boolean get() = showTime && clockSeconds
    val batteryInside: Boolean get() = style == CombinedStyle.CAPSULE && !showTime && active.numbers

    // The capsule and Duo are mutually exclusive, so each host needs only one animator.
    internal val collapseTarget: Boolean?
        get() = when {
            isDuo -> !active.showNetworkLabel
            style == CombinedStyle.CAPSULE && active.numbers -> batteryInside
            else -> null
        }

    val maxVerticalScale: Float
        get() = if (style == CombinedStyle.IOS26) {
            val sig = if (active.sim == SimMode.NONE) 100 else active.signalScale
            val net = if (active.showNetworkLabel) active.networkScale else 100
            maxOf(100, sig, active.wifiScale, net, active.batteryScale) / 100f
        } else {
            1f
        }

    fun showsNetworkSlot(hasWifi: Boolean, hideNetworkByIsland: Boolean = false, dataActive: Boolean = true): Boolean =
        !style.isCircular && !hideNetworkByIsland && (hasWifi ||
            (if (active.networkLabelAuto) dataActive else active.showNetworkLabel))

    fun networkLabelVisible(radio: RadioState): Boolean =
        if (active.networkLabelAuto) radio.network != "–" else active.showNetworkLabel

    /** 仅按胶囊/圆环本身宽度定义的基准宽高比。 */
    fun baseAspect(showNetwork: Boolean = true, networkSlotWidthOverride: Float? = null): Float = when {
        style.isCircular -> if (style == CombinedStyle.CIRC_CAPSULE) 2.4f else 1f
        style == CombinedStyle.IOS26 -> Ios26Metrics.totalWidth(
            sim = active.sim,
            iconGapPct = active.iconGap,
            showNetwork = showNetwork,
            signalScalePct = active.signalScale,
            wifiScalePct = active.wifiScale,
            networkScalePct = if (active.showNetworkLabel) active.networkScale else active.wifiScale,
            batteryScalePct = active.batteryScale,
            networkSlotWidthOverride = networkSlotWidthOverride
        ) / 100f
        style != CombinedStyle.CAPSULE -> 1f
        // 胶囊二把电量数字放进胶囊后，时间+数字需要更宽的容器；只增宽容器，不移动内容位置。
        showSeconds && active.swapWifiBattery && active.numbers -> 2.55f
        showSeconds -> 2.12f
        showTime && active.swapWifiBattery && active.numbers -> 2.28f
        showTime || batteryInside -> 1.88f
        else -> 1.28f
    }

    private fun wifiOuterRadius(): Float =
        7.4f + 18f * 2f + 8.2f * (0.75f + 0.25f * active.wifiStroke / 100f) / 2f

    private fun wifiTopK(): Float = 0.88f * active.wifiScale / 100f

    private fun airplaneRadius(): Float = 39.5f * active.airplaneScale / 100f

    private fun iosAirplaneRadius(): Float = 39.5f * (100f / 96f) * active.airplaneScale / 100f

    /** 顶部元素（顶部 WiFi 或月弧顶部网络/数字）超出 100 设计高度时的高度。 */
    internal fun baseContentTopOverflow(): Float {
        val base = when (style) {
            CombinedStyle.CAPSULE, CombinedStyle.RING -> if (active.swapWifiBattery) {
                val y = 16f + active.wifiOffsetY * (100f / 24f)
                (-(y + (25.5f - wifiOuterRadius()) * wifiTopK())).coerceAtLeast(0f)
            } else 0f
            CombinedStyle.CRESCENT -> {
                val y = 19.5f + active.textOffsetY * (100f / 24f)
                val textHalf = 80f * 0.5f * active.textScale / 100f * 0.50f
                val topBase = if (active.swap) (textHalf - y).coerceAtLeast(0f)
                else {
                    val ny = 19.5f + active.wifiOffsetY * (100f / 24f)
                    (-(ny + (25.5f - wifiOuterRadius()) * 0.5f)).coerceAtLeast(0f)
                }
                if (active.sim != SimMode.NONE && active.airplaneReplace) {
                    val planeY = (if (active.sim == SimMode.BOTH) 35f else 34f) +
                        active.airplaneOffsetY * (100f / 24f) - (100f / 24f)
                    maxOf(topBase, airplaneRadius() - planeY)
                } else topBase
            }
            CombinedStyle.IOS26 -> if (active.airplaneReplace && active.sim != SimMode.NONE) {
                val y = 50f + active.airplaneOffsetY * (100f / 24f)
                (iosAirplaneRadius() - y).coerceAtLeast(0f)
            } else 0f
            else -> 0f
        }
        return maxOf(base, shellOverflowYIndex(false), iosBatteryTopOverflow(),
            circularShellTopOverflow())
    }

    /** 底部信号点/飞行图标低于 100 设计高度时的高度。 */
    internal fun baseContentBottomOverflow(): Float {
        val base = when {
            active.sim == SimMode.NONE -> 0f
            style == CombinedStyle.IOS26 -> {
                if (!active.airplaneReplace) 0f
                else {
                    val y = 50f + active.airplaneOffsetY * (100f / 24f)
                    (y + iosAirplaneRadius() - 100f).coerceAtLeast(0f)
                }
            }
            style == CombinedStyle.CRESCENT -> {
                if (!active.airplaneReplace) 0f
                else {
                    val y = (if (active.sim == SimMode.BOTH) 35f else 34f) +
                        active.airplaneOffsetY * (100f / 24f) - (100f / 24f)
                    (y + airplaneRadius() - 100f).coerceAtLeast(0f)
                }
            }
            style == CombinedStyle.CAPSULE || style == CombinedStyle.RING -> {
                val dual = active.sim == SimMode.BOTH
                val radius = (if (dual) 4.55f else 5.45f) * sqrt(active.signalStroke / 100f)
                val y = when (style) {
                    CombinedStyle.CAPSULE -> if (dual) 87f else 92f
                    else -> if (dual) 86f else 91f
                }
                var bottom = y + active.signalOffsetY * (100f / 24f) +
                    (if (dual) 5.9f else 0f) + radius * active.signalScale / 100f
                if (active.airplaneReplace) {
                    val planeY = y + active.airplaneOffsetY * (100f / 24f)
                    bottom = maxOf(bottom, planeY + airplaneRadius())
                }
                (bottom - 100f).coerceAtLeast(0f)
            }
            else -> 0f
        }
        return maxOf(base, shellOverflowYIndex(true), iosBatteryBottomOverflow(),
            circularShellBottomOverflow())
    }

    private fun shellScales(): Boolean {
        return !isDuo && (style == CombinedStyle.CAPSULE || style == CombinedStyle.RING ||
            style == CombinedStyle.CRESCENT)
    }

    private fun shellScale(): Float =
        (active.batteryScale / 100f).coerceIn(0.1f, 1.5f)

    private fun shellDesignWidth(): Float = 100f * baseAspect(showNetwork = true)

    /** 电池外壳在 100 单位设计框内的四条边，含描边。 */
    private fun shellBaseBounds(out: FloatArray) {
        val weight = (active.stroke / 100f).coerceIn(0.1f, 1.5f)
        val rim = if (style == CombinedStyle.CRESCENT) 8.3f else 11f
        val halfStroke = rim * weight / 2f
        val designW = shellDesignWidth()
        when (style) {
            CombinedStyle.CAPSULE -> {
                out[0] = 7f - halfStroke
                out[1] = designW - 7f + halfStroke
                out[2] = 50.5f - 42f - halfStroke
                out[3] = 50.5f + 42f + halfStroke
            }
            CombinedStyle.CRESCENT -> {
                out[0] = 6f - halfStroke
                out[1] = 94f + halfStroke
                out[2] = 6f - halfStroke
                out[3] = 94f + halfStroke
            }
            else -> {
                out[0] = 7f - halfStroke
                out[1] = designW - 7f + halfStroke
                out[2] = 50f - 43f - halfStroke
                out[3] = 50f + 43f + halfStroke
            }
        }
    }

    private fun shellOverflowXIndex(rightSide: Boolean): Float {
        if (!shellScales()) return 0f
        val b = FloatArray(4)
        shellBaseBounds(b)
        val designW = shellDesignWidth()
        val centerX = designW / 2f
        val k = shellScale()
        val offsetX = active.batteryOffsetX * (100f / 24f)
        return if (rightSide) {
            val x = centerX + (b[1] - centerX) * k + offsetX
            (x - designW).coerceAtLeast(0f)
        } else {
            val x = centerX + (b[0] - centerX) * k + offsetX
            (-x).coerceAtLeast(0f)
        }
    }

    private fun shellOverflowYIndex(bottomSide: Boolean): Float {
        if (!shellScales()) return 0f
        val b = FloatArray(4)
        shellBaseBounds(b)
        val k = shellScale()
        val offsetY = active.batteryOffsetY * (100f / 24f)
        return if (bottomSide) {
            val y = 50f + (b[3] - 50f) * k + offsetY
            (y - 100f).coerceAtLeast(0f)
        } else {
            val y = 50f + (b[2] - 50f) * k + offsetY
            (-y).coerceAtLeast(0f)
        }
    }

    /** 顶部/底部元素横向超出胶囊或圆环时，向左/右扩展的设计宽度。 */
    internal fun baseContentLeftOverflow(): Float {
        val baseW = 100f * baseAspect(showNetwork = true)
        var left = shellOverflowXIndex(false)
        if ((style == CombinedStyle.CAPSULE || style == CombinedStyle.RING) && active.swapWifiBattery) {
            val half = wifiOuterRadius() * wifiTopK()
            val center = baseW / 2f + active.wifiOffsetX * (100f / 24f)
            left = maxOf(left, half - center)
        }
        if (style == CombinedStyle.CAPSULE || style == CombinedStyle.RING) {
            if (active.sim != SimMode.NONE) {
                val dual = active.sim == SimMode.BOTH
                val radius = (if (dual) 4.55f else 5.45f) * sqrt(active.signalStroke / 100f)
                val half = (21f + radius) * active.signalScale / 100f
                val center = baseW / 2f + active.signalOffsetX * (100f / 24f)
                left = maxOf(left, half - center)
            }
        }
        if (style == CombinedStyle.CRESCENT && !active.swap) {
            val half = wifiOuterRadius() * 0.5f
            val center = 63f + active.wifiOffsetX * (100f / 24f)
            left = maxOf(left, half - center)
        }
        if (active.sim != SimMode.NONE && active.airplaneReplace &&
            (style == CombinedStyle.CAPSULE || style == CombinedStyle.RING || style == CombinedStyle.CRESCENT)
        ) {
            val center = (if (style == CombinedStyle.CRESCENT)
                (if (active.sim == SimMode.BOTH) 81f else 80f) else baseW / 2f) +
                active.airplaneOffsetX * (100f / 24f) +
                (if (style == CombinedStyle.CRESCENT) 2f * (100f / 24f) else 0f)
            left = maxOf(left, airplaneRadius() - center)
        }
        return left.coerceAtLeast(0f)
    }

    internal fun baseContentRightOverflow(): Float {
        val baseW = 100f * baseAspect(showNetwork = true)
        var right = shellOverflowXIndex(true)
        if ((style == CombinedStyle.CAPSULE || style == CombinedStyle.RING) && active.swapWifiBattery) {
            val half = wifiOuterRadius() * wifiTopK()
            val center = baseW / 2f + active.wifiOffsetX * (100f / 24f)
            right = maxOf(right, center + half - baseW)
        }
        if (style == CombinedStyle.CAPSULE || style == CombinedStyle.RING) {
            if (active.sim != SimMode.NONE) {
                val dual = active.sim == SimMode.BOTH
                val radius = (if (dual) 4.55f else 5.45f) * sqrt(active.signalStroke / 100f)
                val half = (21f + radius) * active.signalScale / 100f
                val center = baseW / 2f + active.signalOffsetX * (100f / 24f)
                right = maxOf(right, center + half - baseW)
            }
        }
        if (style == CombinedStyle.CRESCENT && !active.swap) {
            val half = wifiOuterRadius() * 0.5f
            val center = 63f + active.wifiOffsetX * (100f / 24f)
            right = maxOf(right, center + half - baseW)
        }
        if (active.sim != SimMode.NONE && active.airplaneReplace &&
            (style == CombinedStyle.CAPSULE || style == CombinedStyle.RING || style == CombinedStyle.CRESCENT)
        ) {
            val center = (if (style == CombinedStyle.CRESCENT)
                (if (active.sim == SimMode.BOTH) 81f else 80f) else baseW / 2f) +
                active.airplaneOffsetX * (100f / 24f) +
                (if (style == CombinedStyle.CRESCENT) 2f * (100f / 24f) else 0f)
            right = maxOf(right, center + airplaneRadius() - baseW)
        }
        return right.coerceAtLeast(0f)
    }


    private fun circularShellTopOverflow(): Float {
        if (!style.isCircular) return 0f
        val weight = (active.stroke / 100f).coerceIn(0.1f, 1.5f)
        val halfStroke = 7.5f * weight / 2f
        val y = 58f + ((58f - (50f + halfStroke)) - 58f) * shellScale() +
            active.batteryOffsetY * (120f / 24f)
        return (-y).coerceAtLeast(0f)
    }

    private fun circularShellBottomOverflow(): Float {
        if (!style.isCircular) return 0f
        val weight = (active.stroke / 100f).coerceIn(0.1f, 1.5f)
        val halfStroke = 7.5f * weight / 2f
        val y = 58f + ((58f + (50f + halfStroke)) - 58f) * shellScale() +
            active.batteryOffsetY * (120f / 24f)
        return (y - 120f).coerceAtLeast(0f)
    }

    private fun iosBatteryTopOverflow(): Float {
        if (style != CombinedStyle.IOS26) return 0f
        val k = shellScale()
        val offsetY = active.batteryOffsetY * (100f / 24f)
        return (50f * (k - 1f) - offsetY).coerceAtLeast(0f)
    }

    private fun iosBatteryBottomOverflow(): Float {
        if (style != CombinedStyle.IOS26) return 0f
        val k = shellScale()
        val offsetY = active.batteryOffsetY * (100f / 24f)
        return (50f * (k - 1f) + offsetY).coerceAtLeast(0f)
    }

    private fun circularAirplaneCenterY(): Float = when (style) {
        CombinedStyle.CIRC_LAYERED -> 106.8f
        CombinedStyle.CIRC_GROUPED, CombinedStyle.CIRC_GROUPED_EIGHT -> 58f
        CombinedStyle.CIRC_CAPSULE -> 52f + 3f * (120f / 24f)
        else -> 60f
    } + active.airplaneOffsetY * (120f / 24f)

    private fun circularAirplaneRadius(): Float =
        airplaneRadius() * active.signalScale / 100f

    internal fun baseCircularTopOverflow(): Float {
        val airplane = if (!style.isCircular || active.sim == SimMode.NONE || !active.airplaneReplace) 0f
        else (circularAirplaneRadius() - circularAirplaneCenterY()).coerceAtLeast(0f)
        return maxOf(airplane, circularShellTopOverflow())
    }

    internal fun baseCircularBottomOverflow(): Float {
        val safety = when (style) {
            CombinedStyle.CIRC_GROUPED, CombinedStyle.CIRC_GROUPED_EIGHT, CombinedStyle.CIRC_CAPSULE -> 10f
            else -> 0f
        }
        val airplane = if (!style.isCircular || active.sim == SimMode.NONE || !active.airplaneReplace) 0f
        else (circularAirplaneCenterY() + circularAirplaneRadius() + safety - 120f).coerceAtLeast(0f)
        return maxOf(airplane, circularShellBottomOverflow())
    }

    internal fun baseCircularLeftOverflow(): Float = 0f
    internal fun baseCircularRightOverflow(): Float = 0f

    internal fun baseVisualBounds(): VisualBounds {
        if (style.isCircular) {
            return VisualBounds(
                baseCircularLeftOverflow(), baseCircularRightOverflow(),
                baseCircularTopOverflow(), baseCircularBottomOverflow()
            )
        }
        return VisualBounds(
            baseContentLeftOverflow(), baseContentRightOverflow(),
            baseContentTopOverflow(), baseContentBottomOverflow()
        )
    }

    /**
     * 所有样式的视觉包围盒：左/右/上/下分别由最左、最右、最高、最低的实际绘制内容决定。
     * 测量在 CombinedVisualMetrics 中进行，测量期间会回落到底层手算基准，避免递归。
     */
    fun contentTopOverflow(): Float {
        if (style.isCircular || style == CombinedStyle.IOS26 || CombinedVisualMetrics.isMeasuring()) {
            return baseContentTopOverflow()
        }
        return CombinedVisualMetrics.bounds(this).top
    }

    fun contentBottomOverflow(): Float {
        if (style.isCircular || style == CombinedStyle.IOS26 || CombinedVisualMetrics.isMeasuring()) {
            return baseContentBottomOverflow()
        }
        return CombinedVisualMetrics.bounds(this).bottom
    }

    fun contentLeftOverflow(): Float {
        if (style.isCircular || style == CombinedStyle.IOS26 || CombinedVisualMetrics.isMeasuring()) {
            return baseContentLeftOverflow()
        }
        return CombinedVisualMetrics.bounds(this).left
    }

    fun contentRightOverflow(): Float {
        if (style.isCircular || style == CombinedStyle.IOS26 || CombinedVisualMetrics.isMeasuring()) {
            return baseContentRightOverflow()
        }
        return CombinedVisualMetrics.bounds(this).right
    }

    fun circularTopOverflow(): Float {
        if (!style.isCircular) return 0f
        if (CombinedVisualMetrics.isMeasuring()) return baseCircularTopOverflow()
        return CombinedVisualMetrics.bounds(this).top
    }

    fun circularBottomOverflow(): Float {
        if (!style.isCircular) return 0f
        if (CombinedVisualMetrics.isMeasuring()) return baseCircularBottomOverflow()
        return CombinedVisualMetrics.bounds(this).bottom
    }

    fun circularLeftOverflow(): Float {
        if (!style.isCircular) return 0f
        if (CombinedVisualMetrics.isMeasuring()) return baseCircularLeftOverflow()
        return CombinedVisualMetrics.bounds(this).left
    }

    fun circularRightOverflow(): Float {
        if (!style.isCircular) return 0f
        if (CombinedVisualMetrics.isMeasuring()) return baseCircularRightOverflow()
        return CombinedVisualMetrics.bounds(this).right
    }

    fun contentWidth(): Float =
        100f * baseAspect(showNetwork = true) + contentLeftOverflow() + contentRightOverflow()

    fun contentHeight(): Float = 100f + contentTopOverflow() + contentBottomOverflow()

    /** 整体视觉范围（含超出外轮廓的上下左右元素）对应的宽高比。 */
    fun aspect(showNetwork: Boolean = true, networkSlotWidthOverride: Float? = null): Float {
        if (style.isCircular) {
            if (CombinedVisualMetrics.isMeasuring()) {
                val h = 120f + baseCircularTopOverflow() + baseCircularBottomOverflow()
                return baseAspect(showNetwork, networkSlotWidthOverride) * (120f / h)
            }
            val b = CombinedVisualMetrics.bounds(this)
            return (120f + b.left + b.right) / (120f + b.top + b.bottom)
        }
        val baseW = 100f * baseAspect(showNetwork, networkSlotWidthOverride)
        return (baseW + contentLeftOverflow() + contentRightOverflow()) / contentHeight()
    }

    val aspect: Float get() = aspect(showNetwork = true)

    // Capture the edited style, not the currently selected tab when a delayed callback runs.
    fun edit(
        target: CombinedStyle,
        ring: RingStyle = ringStyle,
        transform: (StyleSettings) -> StyleSettings
    ): CombinedStatusConfig = if (target == CombinedStyle.RING && ring == RingStyle.APPLE_DUO) {
        copy(duoProfile = transform(duoProfile))
    } else {
        copy(profiles = profiles + (target to transform(profiles.getValue(target))))
    }

    /** 无程序化 SIM 模式：始终按实际卡槽自动决定单排/双排/无排。 */
    fun normalizedSim(): CombinedStatusConfig {
        var c = this
        CombinedStyle.entries.forEach { s ->
            if (s != CombinedStyle.RING) c = c.edit(s, RingStyle.CLASSIC) {
                val nextSim = if (it.simAuto) SimMode.BOTH else it.sim
                it.copy(sim = nextSim, airplaneReplace = if (nextSim == SimMode.NONE) false else it.airplaneReplace)
            }
        }
        c = c.edit(CombinedStyle.RING, RingStyle.CLASSIC) {
            val nextSim = if (it.simAuto) SimMode.BOTH else it.sim
            it.copy(sim = nextSim, airplaneReplace = if (nextSim == SimMode.NONE) false else it.airplaneReplace)
        }
        if (ringStyle == RingStyle.APPLE_DUO) c = c.edit(CombinedStyle.RING, RingStyle.APPLE_DUO) {
            val nextSim = if (it.simAuto) SimMode.BOTH else it.sim
            it.copy(sim = nextSim, airplaneReplace = if (nextSim == SimMode.NONE) false else it.airplaneReplace)
        }
        return c
    }

    fun reset(target: CombinedStyle, ring: RingStyle = ringStyle) = edit(target, ring) {
        if (target == CombinedStyle.RING && ring == RingStyle.APPLE_DUO) StyleSettings.duoDefaults()
        else StyleSettings.defaultsFor(target)
    }

    fun toJsonObject() = JSONObject().apply {
        put("enabled", enabled)
        put("style", style.id)
        put("ringStyle", ringStyle.id)
        put("duoProfile", duoProfile.toJsonObject())
        put("avoidIsland", avoidIsland)
        put("chargeDemo", chargeDemo)
        put("clockSeconds", clockSeconds)
        put("styleDefaultsVersion", styleDefaultsVersion)
        put("profiles", JSONObject().apply {
            profiles.forEach { (key, value) -> put(key.id, value.toJsonObject()) }
        })
    }

    companion object {
        fun fromJsonObject(o: JSONObject?): CombinedStatusConfig {
            if (o == null) return CombinedStatusConfig()
            val saved = o.optJSONObject("profiles")
            val savedVersion = o.optInt("styleDefaultsVersion", 0)
            var parsedProfiles = CombinedStyle.entries.associateWith { key ->
                val defaults = StyleSettings.defaultsFor(key)
                // Old releases stored one shared set of fields directly under combinedStatus.
                // For newly added styles like IOS26, ignore legacy root fields so they keep their own defaults.
                val source = if (saved == null) {
                    if (key == CombinedStyle.IOS26) null else o
                } else {
                    saved.optJSONObject(key.id)
                }
                StyleSettings.fromJsonObject(source, defaults)
            }
            // 2.4.3 的八点分组默认点径偏大（signalStroke=100）；2.4.4 起改为 54。
            // 只迁移仍停在旧默认值的配置，用户手动改过的其他值不动。
            if (savedVersion < STYLE_DEFAULTS_VERSION) {
                val eight = parsedProfiles[CombinedStyle.CIRC_GROUPED_EIGHT]
                if (eight != null && eight.signalStroke == 100) {
                    parsedProfiles = parsedProfiles + (CombinedStyle.CIRC_GROUPED_EIGHT to eight.copy(signalStroke = 54))
                }
            }
            return CombinedStatusConfig(
                enabled = o.optBoolean("enabled", true),
                style = CombinedStyle.entries.firstOrNull { it.id == o.optString("style") } ?: CombinedStyle.CRESCENT,
                avoidIsland = o.optBoolean("avoidIsland", true),
                chargeDemo = o.optBoolean("chargeDemo", true),
                clockSeconds = if (o.has("clockSeconds")) o.optBoolean("clockSeconds", false) else {
                    val old = if (saved == null) o.optBoolean("seconds", false)
                    else saved.optJSONObject("capsule")?.optBoolean("seconds", false) ?: false
                    old
                },
                ringStyle = RingStyle.entries.firstOrNull { it.id == o.optString("ringStyle") } ?: RingStyle.CLASSIC,
                duoProfile = StyleSettings.fromJsonObject(o.optJSONObject("duoProfile"), StyleSettings.duoDefaults()),
                profiles = parsedProfiles,
                styleDefaultsVersion = STYLE_DEFAULTS_VERSION
            )
        }
    }
}

data class StyleSettings(
    val clock: Boolean = true,
    val seconds: Boolean = false,
    val sim: SimMode = SimMode.BOTH,
    val simAuto: Boolean = true,
    val heightDp: Int = 19,
    val iconGap: Int = 100,
    val stroke: Int = 100,
    val signalStroke: Int = 100,
    val wifiStroke: Int = 100,
    val networkWeight: Int = 900,
    val textWeight: Int = 900,
    val boltStroke: Int = 100,
    val clockWeight: Int = 900,
    val signalScale: Int = 100,
    val airplaneScale: Int = 100,
    val airplaneReplace: Boolean = true,
    val wifiScale: Int = 100,
    val networkScale: Int = 100,
    val batteryScale: Int = 100,
    val batteryOffsetX: Int = 0,
    val batteryOffsetY: Int = 0,
    val textScale: Int = 100,
    val boltScale: Int = 100,
    val clockScale: Int = 100,
    val numbers: Boolean = true,
    val showNetworkLabel: Boolean = true,
    val networkLabelAuto: Boolean = true,
    val bolt: Boolean = true,
    val swap: Boolean = false,
    val swapWifiBattery: Boolean = false,
    val swapNetworkSignal: Boolean = false,
    val timeOffsetX: Int = 0,
    val timeOffsetY: Int = 0,
    val textOffsetX: Int = 0,
    val textOffsetY: Int = 0,
    val wifiOffsetX: Int = 0,
    val wifiOffsetY: Int = 0,
    val signalOffsetX: Int = 0,
    val signalOffsetY: Int = 0,
    val airplaneOffsetX: Int = 0,
    val airplaneOffsetY: Int = 0,
    val boltOffsetX: Int = 0,
    val boltOffsetY: Int = 0,
    val statusColors: Boolean = true,
    val chargingColor: Int = 0xFF18C981.toInt(),
    val lowColor: Int = 0xFFFF4B55.toInt(),
    val saverColor: Int = 0xFFFFB51B.toInt(),
    val performanceColor: Int = 0xFF2F80ED.toInt(),
    val lowThreshold: Int = 15,
    val inShade: Boolean = true,
    val onLock: Boolean = true,
    val onAod: Boolean = false
) {
    fun toJsonObject() = JSONObject().apply {
        put("clock", clock)
        put("seconds", seconds)
        put("sim", sim.id)
        put("simAuto", simAuto)
        put("heightDp", heightDp)
        put("iconGap", iconGap)
        put("stroke", stroke)
        put("signalStroke", signalStroke)
        put("wifiStroke", wifiStroke)
        put("networkWeight", networkWeight)
        put("textWeight", textWeight)
        put("boltStroke", boltStroke)
        put("clockWeight", clockWeight)
        put("signalScale", signalScale)
        put("airplaneScale", airplaneScale)
        put("airplaneReplace", airplaneReplace)
        put("wifiScale", wifiScale)
        put("networkScale", networkScale)
        put("batteryScale", batteryScale)
        put("batteryOffsetX", batteryOffsetX)
        put("batteryOffsetY", batteryOffsetY)
        put("textScale", textScale)
        put("boltScale", boltScale)
        put("clockScale", clockScale)
        put("numbers", numbers)
        put("showNetworkLabel", showNetworkLabel)
        put("networkLabelAuto", networkLabelAuto)
        put("bolt", bolt)
        put("swap", swap)
        put("swapWifiBattery", swapWifiBattery)
        put("swapNetworkSignal", swapNetworkSignal)
        put("timeOffsetX", timeOffsetX)
        put("timeOffsetY", timeOffsetY)
        put("textOffsetX", textOffsetX)
        put("textOffsetY", textOffsetY)
        put("wifiOffsetX", wifiOffsetX)
        put("wifiOffsetY", wifiOffsetY)
        put("signalOffsetX", signalOffsetX)
        put("signalOffsetY", signalOffsetY)
        put("airplaneOffsetX", airplaneOffsetX)
        put("airplaneOffsetY", airplaneOffsetY)
        put("boltOffsetX", boltOffsetX)
        put("boltOffsetY", boltOffsetY)
        put("statusColors", statusColors)
        put("chargingColor", chargingColor)
        put("lowColor", lowColor)
        put("saverColor", saverColor)
        put("performanceColor", performanceColor)
        put("lowThreshold", lowThreshold)
        put("inShade", inShade)
        put("onLock", onLock)
        put("onAod", onAod)
    }

    companion object {
        fun normalizeWeight(weight: Int): Int =
            ((weight.coerceIn(300, 900) + 25) / 50) * 50

        fun defaultsFor(style: CombinedStyle): StyleSettings = when (style) {
            CombinedStyle.RING -> StyleSettings(
                clock = true,
                seconds = false,
                sim = SimMode.BOTH,
                simAuto = true,
                heightDp = 19,
                iconGap = 100,
                stroke = 100,
                signalStroke = 100,
                wifiStroke = 100,
                networkWeight = 900,
                textWeight = 900,
                boltStroke = 100,
                clockWeight = 900,
                signalScale = 100,
                airplaneScale = 100,
                airplaneReplace = true,
                wifiScale = 100,
                networkScale = 100,
                batteryScale = 100,
                textScale = 100,
                boltScale = 100,
                clockScale = 100,
                numbers = true,
                showNetworkLabel = true,
                networkLabelAuto = true,
                bolt = true,
                swap = false,
                swapWifiBattery = false,
                timeOffsetX = 0,
                timeOffsetY = 0,
                textOffsetX = 0,
                textOffsetY = 0,
                wifiOffsetX = 0,
                wifiOffsetY = 0,
                signalOffsetX = 0,
                signalOffsetY = 0,
                airplaneOffsetX = 0,
                airplaneOffsetY = 0,
                boltOffsetX = 0,
                boltOffsetY = 0,
                statusColors = true,
                chargingColor = -15152767,
                lowColor = -46251,
                saverColor = -19173,
                performanceColor = -13664019,
                lowThreshold = 15,
                inShade = true,
                onLock = true,
                onAod = false,
            )
            CombinedStyle.CAPSULE -> StyleSettings(
                clock = true,
                seconds = true,
                sim = SimMode.BOTH,
                simAuto = true,
                heightDp = 15,
                iconGap = 100,
                stroke = 78,
                signalStroke = 100,
                wifiStroke = 100,
                networkWeight = 700,
                textWeight = 900,
                boltStroke = 150,
                clockWeight = 900,
                signalScale = 100,
                airplaneScale = 52,
                airplaneReplace = true,
                wifiScale = 114,
                networkScale = 100,
                batteryScale = 106,
                textScale = 112,
                boltScale = 100,
                clockScale = 128,
                numbers = true,
                showNetworkLabel = false,
                networkLabelAuto = false,
                bolt = true,
                swap = true,
                swapWifiBattery = true,
                timeOffsetX = 1,
                timeOffsetY = 0,
                textOffsetX = 4,
                textOffsetY = 0,
                wifiOffsetX = 0,
                wifiOffsetY = -5,
                signalOffsetX = 0,
                signalOffsetY = 1,
                airplaneOffsetX = 0,
                airplaneOffsetY = 1,
                boltOffsetX = 1,
                boltOffsetY = 0,
                statusColors = true,
                chargingColor = -15152767,
                lowColor = -46251,
                saverColor = -19173,
                performanceColor = -13664019,
                lowThreshold = 15,
                inShade = true,
                onLock = true,
                onAod = true,
            )
            CombinedStyle.CRESCENT -> StyleSettings(
                clock = true,
                seconds = false,
                sim = SimMode.BOTH,
                simAuto = true,
                heightDp = 26,
                iconGap = 100,
                stroke = 109,
                signalStroke = 104,
                wifiStroke = 129,
                networkWeight = 800,
                textWeight = 800,
                boltStroke = 109,
                clockWeight = 900,
                signalScale = 100,
                airplaneScale = 24,
                airplaneReplace = true,
                wifiScale = 100,
                networkScale = 100,
                batteryScale = 100,
                textScale = 70,
                boltScale = 100,
                clockScale = 100,
                numbers = true,
                showNetworkLabel = true,
                networkLabelAuto = false,
                bolt = true,
                swap = false,
                swapWifiBattery = false,
                timeOffsetX = 0,
                timeOffsetY = 0,
                textOffsetX = 1,
                textOffsetY = -1,
                wifiOffsetX = 1,
                wifiOffsetY = -1,
                signalOffsetX = 1,
                signalOffsetY = -1,
                airplaneOffsetX = 2,
                airplaneOffsetY = -2,
                boltOffsetX = 0,
                boltOffsetY = 0,
                statusColors = true,
                chargingColor = -15152767,
                lowColor = -46251,
                saverColor = -19173,
                performanceColor = -13664019,
                lowThreshold = 15,
                inShade = true,
                onLock = true,
                onAod = false,
            )
            CombinedStyle.IOS26 -> StyleSettings(
                clock = true,
                seconds = false,
                sim = SimMode.BOTH,
                simAuto = true,
                heightDp = 15,
                iconGap = 99,
                stroke = 100,
                signalStroke = 100,
                wifiStroke = 100,
                networkWeight = 800,
                textWeight = 800,
                boltStroke = 100,
                clockWeight = 800,
                signalScale = 100,
                airplaneScale = 150,
                airplaneReplace = true,
                wifiScale = 100,
                networkScale = 113,
                batteryScale = 100,
                batteryOffsetX = -12,
                batteryOffsetY = 0,
                textScale = 100,
                boltScale = 100,
                clockScale = 100,
                numbers = true,
                showNetworkLabel = false,
                networkLabelAuto = false,
                bolt = true,
                swap = false,
                swapWifiBattery = false,
                timeOffsetX = 0,
                timeOffsetY = 0,
                textOffsetX = 1,
                textOffsetY = 0,
                wifiOffsetX = -13,
                wifiOffsetY = 0,
                signalOffsetX = -14,
                signalOffsetY = 0,
                airplaneOffsetX = -11,
                airplaneOffsetY = 0,
                boltOffsetX = 0,
                boltOffsetY = 0,
                statusColors = true,
                chargingColor = -13318311,
                lowColor = -50384,
                saverColor = -13312,
                performanceColor = -13664019,
                lowThreshold = 20,
                inShade = true,
                onLock = true,
                onAod = true,
            )
            CombinedStyle.CIRC_LAYERED -> StyleSettings(
                clock = true,
                seconds = false,
                sim = SimMode.BOTH,
                simAuto = true,
                heightDp = 26,
                iconGap = 100,
                stroke = 80,
                signalStroke = 119,
                wifiStroke = 100,
                networkWeight = 900,
                textWeight = 900,
                boltStroke = 114,
                clockWeight = 900,
                signalScale = 85,
                airplaneScale = 56,
                airplaneReplace = true,
                wifiScale = 78,
                networkScale = 100,
                batteryScale = 100,
                textScale = 99,
                boltScale = 100,
                clockScale = 100,
                numbers = true,
                showNetworkLabel = true,
                networkLabelAuto = false,
                bolt = true,
                swap = true,
                swapWifiBattery = false,
                timeOffsetX = 0,
                timeOffsetY = 0,
                textOffsetX = 0,
                textOffsetY = 0,
                wifiOffsetX = 0,
                wifiOffsetY = 0,
                signalOffsetX = 0,
                signalOffsetY = 2,
                airplaneOffsetX = 0,
                airplaneOffsetY = 0,
                boltOffsetX = 0,
                boltOffsetY = 0,
                statusColors = true,
                chargingColor = -15152767,
                lowColor = -46251,
                saverColor = -19173,
                performanceColor = -13664019,
                lowThreshold = 15,
                inShade = true,
                onLock = true,
                onAod = false,
            )
            CombinedStyle.CIRC_GROUPED -> StyleSettings(
                clock = true,
                seconds = false,
                sim = SimMode.BOTH,
                simAuto = true,
                heightDp = 26,
                iconGap = 100,
                stroke = 70,
                signalStroke = 73,
                wifiStroke = 100,
                networkWeight = 650,
                textWeight = 650,
                boltStroke = 118,
                clockWeight = 900,
                signalScale = 107,
                airplaneScale = 48,
                airplaneReplace = true,
                wifiScale = 100,
                networkScale = 100,
                batteryScale = 100,
                textScale = 100,
                boltScale = 100,
                clockScale = 100,
                numbers = true,
                showNetworkLabel = true,
                networkLabelAuto = true,
                bolt = true,
                swap = true,
                swapWifiBattery = false,
                timeOffsetX = 0,
                timeOffsetY = 0,
                textOffsetX = 0,
                textOffsetY = 0,
                wifiOffsetX = 0,
                wifiOffsetY = 0,
                signalOffsetX = 0,
                signalOffsetY = -1,
                airplaneOffsetX = 0,
                airplaneOffsetY = 9,
                boltOffsetX = 0,
                boltOffsetY = 0,
                statusColors = true,
                chargingColor = -15152767,
                lowColor = -46251,
                saverColor = -19173,
                performanceColor = -13664019,
                lowThreshold = 20,
                inShade = false,
                onLock = false,
                onAod = true,
            )
            CombinedStyle.CIRC_GROUPED_EIGHT -> StyleSettings(
                clock = true,
                seconds = false,
                sim = SimMode.BOTH,
                simAuto = true,
                heightDp = 26,
                iconGap = 100,
                stroke = 70,
                signalStroke = 54,
                wifiStroke = 100,
                networkWeight = 650,
                textWeight = 650,
                boltStroke = 118,
                clockWeight = 900,
                signalScale = 100,
                airplaneScale = 48,
                airplaneReplace = true,
                wifiScale = 100,
                networkScale = 100,
                batteryScale = 100,
                textScale = 100,
                boltScale = 100,
                clockScale = 100,
                numbers = true,
                showNetworkLabel = true,
                networkLabelAuto = true,
                bolt = true,
                swap = false,
                swapWifiBattery = false,
                timeOffsetX = 0,
                timeOffsetY = 0,
                textOffsetX = 0,
                textOffsetY = 0,
                wifiOffsetX = 0,
                wifiOffsetY = 0,
                signalOffsetX = 0,
                signalOffsetY = 0,
                airplaneOffsetX = 0,
                airplaneOffsetY = 9,
                boltOffsetX = 0,
                boltOffsetY = 0,
                statusColors = true,
                chargingColor = -15152767,
                lowColor = -46251,
                saverColor = -19173,
                performanceColor = -13664019,
                lowThreshold = 20,
                inShade = false,
                onLock = false,
                onAod = true,
            )
            CombinedStyle.CIRC_CAPSULE -> StyleSettings(
                clock = true,
                seconds = false,
                sim = SimMode.BOTH,
                simAuto = true,
                heightDp = 17,
                iconGap = 100,
                stroke = 123,
                signalStroke = 117,
                wifiStroke = 100,
                networkWeight = 750,
                textWeight = 900,
                boltStroke = 104,
                clockWeight = 900,
                signalScale = 100,
                airplaneScale = 63,
                airplaneReplace = true,
                wifiScale = 138,
                networkScale = 118,
                batteryScale = 100,
                textScale = 84,
                boltScale = 107,
                clockScale = 100,
                numbers = true,
                showNetworkLabel = true,
                networkLabelAuto = true,
                bolt = true,
                swap = true,
                swapWifiBattery = false,
                timeOffsetX = 0,
                timeOffsetY = 0,
                textOffsetX = 0,
                textOffsetY = 0,
                wifiOffsetX = 0,
                wifiOffsetY = 0,
                signalOffsetX = 0,
                signalOffsetY = 0,
                airplaneOffsetX = 0,
                airplaneOffsetY = 8,
                boltOffsetX = 0,
                boltOffsetY = 0,
                statusColors = true,
                chargingColor = -15152767,
                lowColor = -46251,
                saverColor = -19173,
                performanceColor = -13664019,
                lowThreshold = 15,
                inShade = true,
                onLock = true,
                onAod = false,
            )
            else -> StyleSettings()
        }

        /**
         * 胶囊二的位置基准，按「交换左右」和「WiFi 与电量数字互换」两个开关的四种组合独立定义。
         */
        fun capsulePositionBaseline(swap: Boolean, swapWifiBattery: Boolean): StyleSettings {
            val base = defaultsFor(CombinedStyle.CAPSULE)
            return when {
                swap && swapWifiBattery -> base
                !swap && swapWifiBattery -> base.copy(
                    timeOffsetX = -2,
                    textOffsetX = 1,
                    boltOffsetX = -2
                )
                swap && !swapWifiBattery -> base.copy(
                    timeOffsetY = 1,
                    textOffsetX = 0,
                    textOffsetY = -3,
                    wifiOffsetY = 1,
                    boltOffsetX = -1,
                    boltOffsetY = -3
                )
                else -> base.copy(
                    timeOffsetX = -2,
                    timeOffsetY = 1,
                    textOffsetX = 0,
                    textOffsetY = -3,
                    wifiOffsetY = 1,
                    boltOffsetX = -1,
                    boltOffsetY = -3
                )
            }
        }

        /** 切换胶囊二「WiFi 与电量数字互换」时，按两个开关的组合基准移动位置。 */
        fun withCapsuleSwapWifiBattery(settings: StyleSettings, swapWifiBattery: Boolean): StyleSettings {
            val oldBase = capsulePositionBaseline(settings.swap, settings.swapWifiBattery)
            val newBase = capsulePositionBaseline(settings.swap, swapWifiBattery)
            return settings.copy(
                swapWifiBattery = swapWifiBattery,
                batteryOffsetX = settings.batteryOffsetX + (newBase.batteryOffsetX - oldBase.batteryOffsetX),
                batteryOffsetY = settings.batteryOffsetY + (newBase.batteryOffsetY - oldBase.batteryOffsetY),
                timeOffsetX = settings.timeOffsetX + (newBase.timeOffsetX - oldBase.timeOffsetX),
                timeOffsetY = settings.timeOffsetY + (newBase.timeOffsetY - oldBase.timeOffsetY),
                textOffsetX = settings.textOffsetX + (newBase.textOffsetX - oldBase.textOffsetX),
                textOffsetY = settings.textOffsetY + (newBase.textOffsetY - oldBase.textOffsetY),
                wifiOffsetX = settings.wifiOffsetX + (newBase.wifiOffsetX - oldBase.wifiOffsetX),
                wifiOffsetY = settings.wifiOffsetY + (newBase.wifiOffsetY - oldBase.wifiOffsetY),
                signalOffsetX = settings.signalOffsetX + (newBase.signalOffsetX - oldBase.signalOffsetX),
                signalOffsetY = settings.signalOffsetY + (newBase.signalOffsetY - oldBase.signalOffsetY),
                airplaneOffsetX = settings.airplaneOffsetX + (newBase.airplaneOffsetX - oldBase.airplaneOffsetX),
                airplaneOffsetY = settings.airplaneOffsetY + (newBase.airplaneOffsetY - oldBase.airplaneOffsetY),
                boltOffsetX = settings.boltOffsetX + (newBase.boltOffsetX - oldBase.boltOffsetX),
                boltOffsetY = settings.boltOffsetY + (newBase.boltOffsetY - oldBase.boltOffsetY)
            )
        }

        /** 切换胶囊二「交换左右」时，按两个开关的组合基准移动位置。 */
        fun withCapsuleSwap(settings: StyleSettings, swap: Boolean): StyleSettings {
            val oldBase = capsulePositionBaseline(settings.swap, settings.swapWifiBattery)
            val newBase = capsulePositionBaseline(swap, settings.swapWifiBattery)
            return settings.copy(
                swap = swap,
                batteryOffsetX = settings.batteryOffsetX + (newBase.batteryOffsetX - oldBase.batteryOffsetX),
                batteryOffsetY = settings.batteryOffsetY + (newBase.batteryOffsetY - oldBase.batteryOffsetY),
                timeOffsetX = settings.timeOffsetX + (newBase.timeOffsetX - oldBase.timeOffsetX),
                timeOffsetY = settings.timeOffsetY + (newBase.timeOffsetY - oldBase.timeOffsetY),
                textOffsetX = settings.textOffsetX + (newBase.textOffsetX - oldBase.textOffsetX),
                textOffsetY = settings.textOffsetY + (newBase.textOffsetY - oldBase.textOffsetY),
                wifiOffsetX = settings.wifiOffsetX + (newBase.wifiOffsetX - oldBase.wifiOffsetX),
                wifiOffsetY = settings.wifiOffsetY + (newBase.wifiOffsetY - oldBase.wifiOffsetY),
                signalOffsetX = settings.signalOffsetX + (newBase.signalOffsetX - oldBase.signalOffsetX),
                signalOffsetY = settings.signalOffsetY + (newBase.signalOffsetY - oldBase.signalOffsetY),
                airplaneOffsetX = settings.airplaneOffsetX + (newBase.airplaneOffsetX - oldBase.airplaneOffsetX),
                airplaneOffsetY = settings.airplaneOffsetY + (newBase.airplaneOffsetY - oldBase.airplaneOffsetY),
                boltOffsetX = settings.boltOffsetX + (newBase.boltOffsetX - oldBase.boltOffsetX),
                boltOffsetY = settings.boltOffsetY + (newBase.boltOffsetY - oldBase.boltOffsetY)
            )
        }

        fun duoDefaults() = StyleSettings(
                clock = true,
                seconds = false,
                sim = SimMode.BOTH,
                simAuto = true,
                heightDp = 24,
                iconGap = 100,
                stroke = 100,
                signalStroke = 100,
                wifiStroke = 100,
                networkWeight = 850,
                textWeight = 900,
                boltStroke = 100,
                clockWeight = 900,
                signalScale = 100,
                airplaneScale = 100,
                airplaneReplace = true,
                wifiScale = 100,
                networkScale = 100,
                batteryScale = 100,
                textScale = 100,
                boltScale = 100,
                clockScale = 100,
                numbers = true,
                showNetworkLabel = true,
                networkLabelAuto = true,
                bolt = true,
                swap = false,
                swapWifiBattery = false,
                timeOffsetX = 0,
                timeOffsetY = 0,
                textOffsetX = 0,
                textOffsetY = 0,
                wifiOffsetX = 0,
                wifiOffsetY = 0,
                signalOffsetX = 0,
                signalOffsetY = 0,
                airplaneOffsetX = 0,
                airplaneOffsetY = 0,
                boltOffsetX = 0,
                boltOffsetY = 0,
                statusColors = true,
                chargingColor = -11083901,
                lowColor = -47807,
                saverColor = -19173,
                performanceColor = -13664019,
                lowThreshold = 20,
                inShade = true,
                onLock = true,
                onAod = false,
        )

        fun fromJsonObject(o: JSONObject?, defaults: StyleSettings = StyleSettings()): StyleSettings {
            val d = defaults
            if (o == null) return d
            val stroke = o.optInt("stroke", d.stroke).coerceIn(10, 150)
            val fallbackStroke = if (stroke != d.stroke) stroke.coerceIn(10, 150) else d.signalStroke
            return StyleSettings(
                clock = o.optBoolean("clock", d.clock),
                seconds = o.optBoolean("seconds", d.seconds),
                sim = SimMode.entries.firstOrNull { it.id == o.optString("sim") } ?: d.sim,
                simAuto = o.optBoolean("simAuto", d.simAuto),
                heightDp = o.optInt("heightDp", d.heightDp).coerceIn(10, 26),
                iconGap = o.optInt("iconGap", d.iconGap).coerceIn(10, 150),
                stroke = stroke,
                signalStroke = if (o.has("signalStroke")) o.optInt("signalStroke", d.signalStroke).coerceIn(10, 150) else fallbackStroke,
                wifiStroke = if (o.has("wifiStroke")) o.optInt("wifiStroke", d.wifiStroke).coerceIn(10, 150) else fallbackStroke,
                networkWeight = normalizeWeight(o.optInt("networkWeight", d.networkWeight)),
                textWeight = normalizeWeight(o.optInt("textWeight", d.textWeight)),
                boltStroke = o.optInt("boltStroke", d.boltStroke).coerceIn(10, 150),
                clockWeight = normalizeWeight(o.optInt("clockWeight", d.clockWeight)),
                signalScale = o.optInt("signalScale", d.signalScale).coerceIn(10, 150),
                airplaneScale = o.optInt("airplaneScale", d.airplaneScale).coerceIn(10, 150),
                airplaneReplace = o.optBoolean("airplaneReplace", d.airplaneReplace),
                wifiScale = o.optInt("wifiScale", d.wifiScale).coerceIn(10, 150),
                networkScale = o.optInt("networkScale", d.networkScale).coerceIn(10, 150),
                batteryScale = o.optInt("batteryScale", d.batteryScale).coerceIn(10, 150),
                batteryOffsetX = o.optInt("batteryOffsetX", d.batteryOffsetX),
                batteryOffsetY = o.optInt("batteryOffsetY", d.batteryOffsetY),
                textScale = o.optInt("textScale", d.textScale).coerceIn(10, 250),
                boltScale = o.optInt("boltScale", d.boltScale).coerceIn(10, 150),
                clockScale = o.optInt("clockScale", d.clockScale).coerceIn(10, 250),
                numbers = o.optBoolean("numbers", d.numbers),
                showNetworkLabel = o.optBoolean("showNetworkLabel", d.showNetworkLabel),
                networkLabelAuto = o.optBoolean("networkLabelAuto", d.networkLabelAuto),
                bolt = o.optBoolean("bolt", d.bolt),
                swap = o.optBoolean("swap", d.swap),
                swapWifiBattery = o.optBoolean("swapWifiBattery", d.swapWifiBattery),
                swapNetworkSignal = o.optBoolean("swapNetworkSignal", d.swapNetworkSignal),
                timeOffsetX = o.optInt("timeOffsetX", d.timeOffsetX),
                timeOffsetY = o.optInt("timeOffsetY", d.timeOffsetY),
                textOffsetX = o.optInt("textOffsetX", d.textOffsetX),
                textOffsetY = o.optInt("textOffsetY", d.textOffsetY),
                wifiOffsetX = o.optInt("wifiOffsetX", d.wifiOffsetX),
                wifiOffsetY = o.optInt("wifiOffsetY", d.wifiOffsetY),
                signalOffsetX = o.optInt("signalOffsetX", d.signalOffsetX),
                signalOffsetY = o.optInt("signalOffsetY", d.signalOffsetY),
                airplaneOffsetX = o.optInt("airplaneOffsetX", d.airplaneOffsetX),
                airplaneOffsetY = o.optInt("airplaneOffsetY", d.airplaneOffsetY),
                boltOffsetX = o.optInt("boltOffsetX", d.boltOffsetX),
                boltOffsetY = o.optInt("boltOffsetY", d.boltOffsetY),
                statusColors = o.optBoolean("statusColors", d.statusColors),
                chargingColor = o.optInt("chargingColor", d.chargingColor) or 0xFF000000.toInt(),
                lowColor = o.optInt("lowColor", d.lowColor) or 0xFF000000.toInt(),
                saverColor = o.optInt("saverColor", d.saverColor) or 0xFF000000.toInt(),
                performanceColor = o.optInt("performanceColor", d.performanceColor) or 0xFF000000.toInt(),
                lowThreshold = o.optInt("lowThreshold", d.lowThreshold).coerceIn(5, 30),
                inShade = o.optBoolean("inShade", d.inShade),
                onLock = o.optBoolean("onLock", d.onLock),
                onAod = o.optBoolean("onAod", d.onAod)
            )
        }
    }
}
