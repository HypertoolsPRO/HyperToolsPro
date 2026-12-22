package com.cyzah.circular.core.graphics

/**
 * Preserves the native charging offset while the control-center row is disabled.
 */
class ChargingAlignmentPolicy {
    private var capturedOffset = 0
    private var captured = false

    fun resolve(
        rawOffset: Int,
        charging: Boolean,
        dualRowEnabled: Boolean,
        panelClosed: Boolean
    ): Int {
        if (!charging) {
            clear()
            return rawOffset
        }
        if (dualRowEnabled) {
            // 双排时原来直接按 0 补偿，但我们的胶囊比系统电池宽，
            // 充电时两处宽度差会变大，展开控制中心就会横向错位（看起来是“横跳”）。
            // 这里仍按实际宽度差对齐，避免充电状态下开合时图标跳一下。
            clear()
            return rawOffset
        }
        if (panelClosed && rawOffset != 0) {
            this.capturedOffset = rawOffset
            this.captured = true
        }
        return if (this.captured) this.capturedOffset else 0
    }

    private fun clear() {
        this.capturedOffset = 0
        this.captured = false
    }
}
