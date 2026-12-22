package com.dsh.pillmaster.auto

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import com.hyperlyric.status.combinedstatus.model.CombinedStatusConfig
import com.hyperlyric.status.combinedstatus.model.CombinedStyle
import com.hyperlyric.status.combinedstatus.model.RadioState
import com.hyperlyric.status.combinedstatus.model.StatusSnapshot
import com.hyperlyric.status.combinedstatus.renderer.CombinedStatusDrawable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

private class HqLayer {
    private var bitmap: Bitmap? = null
    private var layerCanvas: Canvas? = null
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)

    fun draw(target: Canvas, d: CombinedStatusDrawable, left: Float, top: Float, w: Float, h: Float) {
        if (w <= 0f || h <= 0f) return
        val bw = maxOf(1, (w * 2f).toInt())
        val bh = maxOf(1, (h * 2f).toInt())
        if (bitmap?.width != bw || bitmap?.height != bh) {
            bitmap?.recycle()
            bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
            layerCanvas = Canvas(bitmap!!)
        }
        val c = layerCanvas ?: return
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        d.setBounds(0, 0, bw, bh)
        d.draw(c)
        target.drawBitmap(bitmap!!, null, RectF(left, top, left + w, top + h), paint)
    }
}

internal enum class PreviewScene(val label: String) {
    DAILY("日常"), CHARGE("充电"), LOW("低电量"), SAVER("省电"), FIVE_GA("5GA"),
    PERFORMANCE("性能"), AIRPLANE("飞行"),
    CARD1_NO_SIGNAL("卡一无信号"), CARD2_NO_SIGNAL("卡二无信号")
}

internal fun sceneSnapshot(scene: PreviewScene): StatusSnapshot {
    val base = RadioState(wifi = 3, first = 4, second = 3, network = "5G")
    return when (scene) {
        PreviewScene.DAILY -> StatusSnapshot(68, radio = base)
        PreviewScene.CHARGE -> StatusSnapshot(42, charging = true, radio = base)
        PreviewScene.LOW -> StatusSnapshot(12, radio = base)
        PreviewScene.SAVER -> StatusSnapshot(68, saver = true, radio = base)
        PreviewScene.FIVE_GA -> StatusSnapshot(72, radio = RadioState(wifi = null, first = 4, second = 3, network = "5GA"))
        PreviewScene.PERFORMANCE -> StatusSnapshot(68, performance = true, radio = base)
        PreviewScene.AIRPLANE -> StatusSnapshot(
            68, radio = RadioState(wifi = null, first = 4, second = 3, network = "–"), airplane = true
        )
        PreviewScene.CARD1_NO_SIGNAL -> StatusSnapshot(
            68, radio = RadioState(wifi = 3, first = 0, second = 3, network = "5G")
        )
        PreviewScene.CARD2_NO_SIGNAL -> StatusSnapshot(
            68, radio = RadioState(wifi = 3, first = 4, second = 0, network = "5G")
        )
    }
}

/** 统一引擎的演示预览，各种样式共用同一个渲染器。 */
internal class UnifiedPreviewView(context: Context) : View(context) {
    private val mini = CombinedStatusDrawable()
    private val large = CombinedStatusDrawable()
    private val miniLayer = HqLayer()
    private val largeLayer = HqLayer()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var config: CombinedStatusConfig? = null
    private var snapshot: StatusSnapshot = sceneSnapshot(PreviewScene.DAILY)
    private var dark: Boolean = true
    private var animStart = 0L
    private var ticking = false
    private var chargeAnimating = false
    private var externalCharging = false

    private val ticker = object : Runnable {
        override fun run() {
            ticking = false
            invalidate()
            if (chargeAnimating && SystemClock.uptimeMillis() - animStart < 2200L) {
                startTicker()
            } else {
                chargeAnimating = false
            }
        }
    }

    private fun startTicker() {
        if (ticking || !isAttachedToWindow) return
        ticking = true
        postDelayed(ticker, 32L)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (chargeAnimating) startTicker()
    }

    override fun onDetachedFromWindow() {
        ticking = false
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    fun show(cfg: CombinedStatusConfig, scene: PreviewScene, darkBg: Boolean) {
        config = cfg
        snapshot = sceneSnapshot(scene)
        dark = darkBg
        chargeAnimating = false
        invalidate()
    }

    fun setCharging(charging: Boolean) {
        if (externalCharging == charging) return
        externalCharging = charging
        if (!charging) chargeAnimating = false
        invalidate()
    }

    fun playChargeAnimation(startAt: Long) {
        animStart = startAt
        chargeAnimating = true
        invalidate()
        startTicker()
    }

    private fun stateAt(now: Long): StatusSnapshot {
        val base = if (externalCharging) snapshot.copy(charging = true) else snapshot
        if (!chargeAnimating) return base
        val elapsed = now - animStart
        if (elapsed !in 0 until 2200L) return base
        val up = 900f
        val hold = 1200f
        val total = 2200f
        val t = elapsed.toFloat()
        val factor = when {
            t < up -> t / up
            t < hold -> 1f
            else -> 1f - (t - hold) / (total - hold)
        }
        val level = (base.battery + (100 - base.battery) * factor).toInt().coerceIn(0, 100)
        return base.copy(battery = level)
    }

    private fun phaseAt(now: Long): Float {
        if (!chargeAnimating) return 0f
        val elapsed = now - animStart
        if (elapsed !in 0 until 2200L) return 0f
        return ((elapsed % 1800L).toFloat() / 1800f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val bg = if (dark) Color.parseColor("#151A23") else Color.parseColor("#F2F5FA")
        val ink = if (dark) Color.WHITE else Color.parseColor("#111827")
        rect.set(0f, 0f, w, h)
        paint.style = Paint.Style.FILL
        paint.color = bg
        canvas.drawRoundRect(rect, dp(18f), dp(18f), paint)
        paint.color = ink
        paint.textSize = dp(20f)
        paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        val clockPattern = if (config?.clockSeconds == true) "HH:mm:ss" else "HH:mm"
        val time = SimpleDateFormat(clockPattern, Locale.getDefault()).format(Date())
        canvas.drawText(time, dp(18f), dp(30f), paint)
        val cfg = config ?: return
        paint.color = ink
        paint.textSize = dp(11f)
        val now = SystemClock.uptimeMillis()
        val state = stateAt(now)
        val phase = phaseAt(now)

        try {
            val aspect = cfg.aspect(showNetwork = cfg.showsNetworkSlot(state.radio.wifi != null))
            val heightFactor = cfg.active.heightDp.coerceIn(10, 26) / 24f
            // 顶部实际大小缩略状态图标
            val miniH = dp(cfg.active.heightDp.coerceIn(10, 26).toFloat())
            val miniW = min(miniH * aspect, w * 0.44f)
            val miniLeft = w - dp(16f) - miniW
            mini.update(cfg, state, ink, time, 0f)
            mini.chargePhase = phase
            miniLayer.draw(canvas, mini, miniLeft, dp(15f), miniW, miniH)
            // 中央放大演示。紧凑卡片中把有限的竖直空间更多给主预览，
            // 避免卡片变矮后主图标跟着被等比例缩小。
            val compact = h < dp(150f)
            val largeH = min(
                if (compact) h * 0.40f else h * 0.32f,
                78f * resources.displayMetrics.density,
            ) * heightFactor
            val largeW = min(largeH * aspect, w - dp(50f))
            val left = (w - largeW) / 2f
            val top = h * if (compact) 0.40f else 0.30f
            large.update(cfg, state, ink, time, 0f)
            large.chargePhase = phase
            largeLayer.draw(canvas, large, left, top, largeW, largeH)
        } catch (_: Throwable) {
        }
    }
}

/** 排列方式卡片固定预览高度，不跟随“整体高度”滑条变化。 */
private fun stylePreviewHeightDp(style: CombinedStyle): Int = when (style) {
    CombinedStyle.CAPSULE -> 20
    CombinedStyle.CRESCENT -> 19
    CombinedStyle.IOS26 -> 10
    CombinedStyle.CIRC_LAYERED -> 20
    CombinedStyle.CIRC_GROUPED -> 20
    CombinedStyle.CIRC_GROUPED_EIGHT -> 20
    CombinedStyle.CIRC_CAPSULE -> 20
    else -> 19
}

/** 样式选项卡片里的小型预览。 */
internal class StyleThumbView(context: Context) : View(context) {
    private val drawable = CombinedStatusDrawable()
    private val layer = HqLayer()
    private var config: CombinedStatusConfig? = null
    private var dark: Boolean = false
    private var animStart = 0L
    private var ticking = false
    private var chargeAnimating = false
    private var externalCharging = false
    private var snapshot = sceneSnapshot(PreviewScene.DAILY)

    private val ticker = object : Runnable {
        override fun run() {
            ticking = false
            invalidate()
            if (chargeAnimating && SystemClock.uptimeMillis() - animStart < 2200L) {
                startTicker()
            } else {
                chargeAnimating = false
            }
        }
    }

    private fun startTicker() {
        if (ticking || !isAttachedToWindow) return
        ticking = true
        postDelayed(ticker, 32L)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (chargeAnimating) startTicker()
    }

    override fun onDetachedFromWindow() {
        ticking = false
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    fun show(cfg: CombinedStatusConfig, darkBg: Boolean, scene: PreviewScene = PreviewScene.DAILY) {
        config = cfg
        snapshot = sceneSnapshot(scene)
        dark = darkBg
        chargeAnimating = false
        invalidate()
    }

    fun setCharging(charging: Boolean) {
        if (externalCharging == charging) return
        externalCharging = charging
        if (!charging) chargeAnimating = false
        invalidate()
    }

    fun playChargeAnimation(startAt: Long) {
        animStart = startAt
        chargeAnimating = true
        invalidate()
        startTicker()
    }

    private fun stateAt(now: Long): StatusSnapshot {
        val base = if (externalCharging) snapshot.copy(charging = true) else snapshot
        if (!chargeAnimating) return base
        val elapsed = now - animStart
        if (elapsed !in 0 until 2200L) return base
        val up = 900f
        val hold = 1200f
        val total = 2200f
        val t = elapsed.toFloat()
        val factor = when {
            t < up -> t / up
            t < hold -> 1f
            else -> 1f - (t - hold) / (total - hold)
        }
        val level = (base.battery + (100 - base.battery) * factor).toInt().coerceIn(0, 100)
        return base.copy(battery = level)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cfg = config ?: return
        val ink = if (dark) Color.WHITE else Color.parseColor("#111827")
        val now = SystemClock.uptimeMillis()
        val state = stateAt(now)
        val w = width.toFloat()
        val h = height.toFloat()
        try {
            val aspect = cfg.aspect(showNetwork = cfg.showsNetworkSlot(state.radio.wifi != null))
            // 排列方式卡片按各样式指定高度固定预览，不跟随“整体高度”滑条缩放。
            val heightFactor = stylePreviewHeightDp(cfg.style) / 24f
            val hh = min(h * 0.82f, dp(96f)) * heightFactor
            val ww = min(hh * aspect, w)
            val left = (w - ww) / 2f
            val top = (h - hh) / 2f + dp(3f)
            val time = SimpleDateFormat(if (cfg.clockSeconds) "HH:mm:ss" else "HH:mm", Locale.getDefault()).format(Date())
            drawable.update(cfg, state, ink, time, 0f)
            drawable.chargePhase = if (chargeAnimating && now - animStart in 0 until 2200L) {
                ((now - animStart) % 1800L).toFloat() / 1800f
            } else 0f
            layer.draw(canvas, drawable, left, top, ww, hh)
        } catch (_: Throwable) {
        }
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
}
