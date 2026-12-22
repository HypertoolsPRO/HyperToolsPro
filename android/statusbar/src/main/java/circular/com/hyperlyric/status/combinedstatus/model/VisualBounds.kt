package com.hyperlyric.status.combinedstatus.model

/** 视觉内容相对设计框四边的溢出量：左/右/上/下。 */
data class VisualBounds(
    val left: Float = 0f,
    val right: Float = 0f,
    val top: Float = 0f,
    val bottom: Float = 0f
)
