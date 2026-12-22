package com.hyperlyric.status.combinedstatus.model

/** Animation targets, independent of signal strength. */
internal enum class DuoLink(val fan: Float, val hotspot: Float) {
    CELL(0f, 0f), WIFI(1f, 0f), HOTSPOT(0f, 1f)
}

internal enum class DuoCharge(val color: Float, val bolt: Float) {
    OFF(0f, 0f), PLAIN(1f, 0f), BOLT(1f, 1f)
}

/** null means absent, zero is a real connected radio with no signal. */
data class RadioState(
    val wifi: Int? = null,
    val first: Int? = null,
    val second: Int? = null,
    val dataOnSecond: Boolean = false,
    val network: String = "–",
    val wifiHotspot: Boolean = false,
    /** 当前数据卡是否开启了移动数据；关闭后八点分组的上下箭头隐藏。 */
    val dataEnabled: Boolean = true
) {
    internal val duoLink: DuoLink
        get() = when {
            wifi == null -> DuoLink.CELL
            wifiHotspot -> DuoLink.HOTSPOT
            else -> DuoLink.WIFI
        }

    fun rows(mode: SimMode): Pair<Int?, Int?> = when (mode) {
        SimMode.NONE -> null to null
        SimMode.DATA -> (if (dataOnSecond) second ?: first else first ?: second) to null
        SimMode.BOTH -> if (first == null) second to null else first to second
    }
}

data class StatusSnapshot(
    val battery: Int,
    val charging: Boolean = false,
    val saver: Boolean = false,
    val radio: RadioState = RadioState(),
    val performance: Boolean = false,
    val airplane: Boolean = false
) {
    internal fun duoCharge(config: StyleSettings): DuoCharge = when {
        !charging -> DuoCharge.OFF
        config.bolt -> DuoCharge.BOLT
        else -> DuoCharge.PLAIN
    }

    fun batteryTint(config: StyleSettings, normal: Int, charging: Boolean = this.charging): Int = when {
        !config.statusColors -> normal
        charging -> config.chargingColor
        saver -> config.saverColor
        performance -> config.performanceColor
        battery <= config.lowThreshold -> config.lowColor
        else -> normal
    }
}
