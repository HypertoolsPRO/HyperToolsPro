package com.dsh.pillmaster.auto

import android.content.Context
import android.util.AttributeSet
import android.widget.FrameLayout
import com.hyperlyric.status.combinedstatus.model.CombinedStatusConfig

/** 统一预览场景；与旧 internal PreviewScene 一一对应，供 app 模块调用。 */
enum class StatusIconPreviewScene(val label: String) {
    DAILY("日常"),
    CHARGE("充电"),
    LOW("低电量"),
    SAVER("省电"),
    FIVE_GA("5GA"),
    PERFORMANCE("性能"),
    AIRPLANE("飞行"),
    CARD1_NO_SIGNAL("卡一无信号"),
    CARD2_NO_SIGNAL("卡二无信号"),
    ;

    internal fun toLegacyScene(): PreviewScene = when (this) {
        DAILY -> PreviewScene.DAILY
        CHARGE -> PreviewScene.CHARGE
        LOW -> PreviewScene.LOW
        SAVER -> PreviewScene.SAVER
        FIVE_GA -> PreviewScene.FIVE_GA
        PERFORMANCE -> PreviewScene.PERFORMANCE
        AIRPLANE -> PreviewScene.AIRPLANE
        CARD1_NO_SIGNAL -> PreviewScene.CARD1_NO_SIGNAL
        CARD2_NO_SIGNAL -> PreviewScene.CARD2_NO_SIGNAL
    }
}

/**
 * Compose/AndroidView 用的完整预览门面。内部仍使用旧 [CombinedStatusDrawable] 的
 * [UnifiedPreviewView]，不复制任何图标绘制逻辑。
 */
class StatusIconPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
    private val inner = UnifiedPreviewView(context)

    init {
        addView(inner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun show(
        config: CombinedStatusConfig,
        scene: StatusIconPreviewScene,
        darkBackground: Boolean,
    ) {
        inner.show(config, scene.toLegacyScene(), darkBackground)
    }

    fun setCharging(charging: Boolean) {
        inner.setCharging(charging)
    }

    fun playChargeAnimation(startAt: Long) {
        inner.playChargeAnimation(startAt)
    }
}

/**
 * 排列方式卡片用的小预览门面。仍用旧 [StyleThumbView] 的固定高度缩略图逻辑。
 */
class StatusIconStylePreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
) : FrameLayout(context, attrs) {
    private val inner = StyleThumbView(context)

    init {
        addView(inner, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun show(
        config: CombinedStatusConfig,
        darkBackground: Boolean,
        scene: StatusIconPreviewScene = StatusIconPreviewScene.DAILY,
    ) {
        inner.show(config, darkBackground, scene.toLegacyScene())
    }

    fun setCharging(charging: Boolean) {
        inner.setCharging(charging)
    }

    fun playChargeAnimation(startAt: Long) {
        inner.playChargeAnimation(startAt)
    }
}
