package com.dsh.pillmaster

import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import android.widget.TextView
import com.hyperlyric.status.combinedstatus.hook.CombinedStatusHook
import com.hyperlyric.status.combinedstatus.model.CombinedStatusConfig
import com.hyperlyric.status.combinedstatus.model.CombinedStyle
import com.hyperlyric.status.common.hook.HookBridge
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.Locale

/** 完整 HyperBar combinedstatus 引擎的 SystemUI 入口。 */
object HyperBarEngine {
    private const val ENGINE_FILE = "/data/system/dsh_icon_engine"
    private const val CONFIG_FILE = "/data/system/dsh_hyperbar_config.json"
    @Volatile private var installed = false
    @Volatile private var scheduled = false
    @Volatile private var runtimeCtx: Context? = null
    @Volatile private var runtimeLoader: ClassLoader? = null
    @Volatile private var hook: CombinedStatusHook? = null
    @Volatile private var phoneClockVisible = false
    @Volatile private var hideKeyguardClock = true
    @Volatile private var demoRunning = false
    @Volatile private var demoGeneration = 0
    @Volatile private var nativeClockSeconds = false
    private val nativeClockHandler: Handler by lazy { Handler(Looper.getMainLooper()) }
    private val nativeClockTicker = object : Runnable {
        override fun run() {
            if (!nativeClockSeconds) return
            applyNativeClockText(true)
            nativeClockHandler.postDelayed(this, 1000L - System.currentTimeMillis() % 1000L)
        }
    }

    @JvmStatic fun readSelectedStyle(): Int {
        try {
            val cfg = File(CONFIG_FILE)
            if (cfg.canRead()) {
                val o = JSONObject(cfg.readText())
                if (!o.optBoolean("enabled", false)) return 0
                return when (o.optString("style", "")) {
                    "capsule" -> 1
                    "crescent" -> 2
                    "ios26" -> 3
                    "ring" -> if (o.optString("ringStyle", "") == "apple_duo") 5 else 4
                    else -> 0
                }
            }
        } catch (_: Throwable) {
        }
        return try {
            val f = File(ENGINE_FILE)
            if (!f.canRead()) return 0
            val s = f.readText().trim()
            if (!s.startsWith("hyperbar")) return 0
            val parts = s.split(":")
            val v = if (parts.size > 1) parts[1].toIntOrNull() ?: 0 else 0
            if (v in 1..5) v else 0
        } catch (_: Throwable) {
            0
        }
    }

    private fun systemContext(): Context? {
        var base: Context? = null
        try {
            val app = Class.forName("android.app.ActivityThread")
                .getMethod("currentApplication").invoke(null)
            if (app is Context) base = app
        } catch (_: Throwable) {
        }
        if (base == null) {
            try {
                val at = Class.forName("android.app.ActivityThread")
                    .getMethod("currentActivityThread").invoke(null)
                base = at.javaClass.getMethod("getSystemContext").invoke(at) as? Context
            } catch (_: Throwable) {
            }
        }
        val ctx = base ?: return null
        val scoped = try {
            ctx.createPackageContext("com.android.systemui", 0)
        } catch (_: Throwable) {
            ctx
        }
        android.util.Log.i("HyperBar", "system context=" + scoped.packageName)
        return scoped
    }

    private fun styleFor(v: Int): CombinedStyle = when (v) {
        1 -> CombinedStyle.CAPSULE
        2 -> CombinedStyle.CRESCENT
        3 -> CombinedStyle.IOS26
        else -> CombinedStyle.RING
    }

    private fun readProvider(ctx: Context): String? {
        try {
            val c: Cursor? = ctx.contentResolver.query(
                Uri.parse("content://io.github.hypertoolspro.hyperbar.config/config"),
                null, null, null, null
            )
            try {
                if (c != null && c.moveToFirst()) {
                    val s = c.getString(0)
                    if (!s.isNullOrBlank()) return s
                }
            } finally {
                c?.close()
            }
        } catch (_: Throwable) {
        }
        return null
    }

    private fun readConfig(ctx: Context, style: CombinedStyle): CombinedStatusConfig {
        try {
            val raw = readProvider(ctx)
            if (raw != null) return CombinedStatusConfig.fromJsonObject(JSONObject(raw)).normalizedSim()
        } catch (_: Throwable) {
        }
        try {
            val f = File(CONFIG_FILE)
            if (f.canRead()) {
                val loaded = CombinedStatusConfig.fromJsonObject(JSONObject(f.readText())).normalizedSim()
                return loaded
            }
        } catch (_: Throwable) {
        }
        return CombinedStatusConfig(enabled = true, style = style)
    }

    private fun readRaw(ctx: Context): String? {
        try {
            val raw = readProvider(ctx)
            if (raw != null) return raw
        } catch (_: Throwable) {
        }
        try {
            val f = File(CONFIG_FILE)
            if (f.canRead()) return f.readText()
        } catch (_: Throwable) {
        }
        return null
    }

    private fun poll(hook: CombinedStatusHook, ctx: Context, loader: ClassLoader, style: CombinedStyle) {
        val handler = Handler(Looper.getMainLooper())
        Thread {
            var last = readRaw(ctx) ?: ""
            while (true) {
                try {
                    Thread.sleep(300L)
                    val raw = readRaw(ctx)
                    if (raw != null && raw != last) {
                        last = raw
                        try {
                            val cfg = CombinedStatusConfig.fromJsonObject(JSONObject(raw))
                            handler.post {
                                try {
                                    syncChargeDemo(cfg)
                                    syncNativeClockSeconds(cfg)
                                    hook.update(ctx, loader, cfg)
                                } catch (_: Throwable) {
                                }
                            }
                        } catch (_: Throwable) {
                        }
                    }
                } catch (_: Throwable) {
                }
            }
        }.apply { isDaemon = true; name = "DshHyperBarConfig"; start() }
    }

    private fun syncNativeClockSeconds(cfg: CombinedStatusConfig) {
        val want = cfg.enabled && cfg.clockSeconds
        if (want == nativeClockSeconds) {
            if (want) applyNativeClockText(true)
            return
        }
        nativeClockSeconds = want
        nativeClockHandler.removeCallbacks(nativeClockTicker)
        if (want) {
            applyNativeClockText(true)
            nativeClockHandler.postDelayed(nativeClockTicker, 1000L - System.currentTimeMillis() % 1000L)
        } else {
            applyNativeClockText(false)
        }
    }

    private fun applyNativeClockText(seconds: Boolean) {
        try {
            val ctx = runtimeCtx ?: return
            val loader = runtimeLoader ?: return
            val cls = HookBridge.findClassOrNull(
                "com.android.systemui.statusbar.views.MiuiClock", loader
            ) ?: return
            val skeleton = when {
                DateFormat.is24HourFormat(ctx) && seconds -> "Hms"
                DateFormat.is24HourFormat(ctx) -> "Hm"
                seconds -> "hms"
                else -> "hm"
            }
            val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), skeleton)
            val text = DateFormat.format(pattern, Date()).toString()
            fun walk(v: View, seen: HashSet<Int>) {
                if (!seen.add(System.identityHashCode(v))) return
                if (cls.isInstance(v)) {
                    val tv = v as? TextView
                    if (tv != null && tv.text.toString() != text) {
                        tv.text = text
                        tv.invalidate()
                    }
                }
                if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), seen)
            }
            val seen = HashSet<Int>()
            WindowInspector.getGlobalWindowViews().forEach { walk(it, seen) }
        } catch (_: Throwable) {
        }
    }

    private fun syncChargeDemo(cfg: CombinedStatusConfig) {
        if (!cfg.chargeDemo) cancelChargeDemo()
    }

    private fun cancelChargeDemo() {
        if (!demoRunning) return
        demoRunning = false
        demoGeneration++
        try { hook?.setDemoBattery(null, null) } catch (_: Throwable) {
        }
    }

    @JvmStatic fun playChargeDemo() {
        val h = hook ?: return
        if (demoRunning) return
        demoRunning = true
        val generation = ++demoGeneration
        val start = android.os.SystemClock.uptimeMillis()
        val from = h.currentBatteryLevel()
        val total = 2200L
        val up = 900L
        val hold = 1200L
        val callback = object : android.view.Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (generation != demoGeneration) {
                    h.setDemoBattery(null, null)
                    return
                }
                try {
                    val elapsed = android.os.SystemClock.uptimeMillis() - start
                    if (elapsed >= total) {
                        h.setDemoBattery(null, null)
                        demoRunning = false
                        return
                    }
                    val t: Float = when {
                        elapsed < up -> elapsed.toFloat() / up
                        elapsed < hold -> 1f
                        else -> 1f - (elapsed - hold).toFloat() / (total - hold)
                    }
                    val level = (from + (100 - from) * t).toInt().coerceIn(0, 100)
                    h.setDemoBattery(level, true)
                    android.view.Choreographer.getInstance().postFrameCallback(this)
                } catch (t: Throwable) {
                    h.setDemoBattery(null, null)
                    demoRunning = false
                }
            }
        }
        android.view.Choreographer.getInstance().postFrameCallback(callback)
    }

    private fun isKeyguardClockView(v: View): Boolean {
        var p = v.parent
        while (p is View) {
            val n = p.javaClass.simpleName
            if (n == "MiuiKeyguardStatusBarView" || n == "KeyguardStatusBarView") return true
            p = p.parent
        }
        return false
    }

    /** 通知栏/控制中心头部的大时钟、日期和横屏时钟不是“状态栏左侧时间”，胶囊时间开启时不能隐藏。 */
    private fun isExpandedHeaderClock(v: View): Boolean {
        var cls: Class<*>? = v.javaClass
        while (cls != null) {
            val name = cls.name
            if (name == "com.android.systemui.statusbar.views.MiuiNotificationHeaderClock" ||
                name.endsWith(".MiuiNotificationHeaderClock") ||
                name.endsWith(".StatusBarBigClock")
            ) {
                return true
            }
            cls = cls.superclass
        }
        var parent = v.parent
        while (parent is View) {
            val name = parent.javaClass.simpleName
            if (name == "MiuiNotificationHeaderView" || name == "MiuiNotificationShadeHeader" ||
                name == "NotificationHeaderView" || name == "ShadeHeaderView" ||
                name == "ShadeHeaderContainer" || name == "MiuiQSHeaderView" ||
                name == "ControlCenterHeaderView"
            ) {
                return true
            }
            parent = parent.parent
        }
        return false
    }

    private fun refreshPhoneClocks(loader: ClassLoader) {
        try {
            val cls = HookBridge.findClassOrNull(
                "com.android.systemui.statusbar.views.MiuiClock", loader
            ) ?: return
            val method = cls.getMethod("updateClockVisibility").apply { isAccessible = true }
            fun walk(v: View, seen: HashSet<Int>) {
                val id = System.identityHashCode(v)
                if (!seen.add(id)) return
                if (cls.isInstance(v) && !isExpandedHeaderClock(v)) {
                    val keyguard = isKeyguardClockView(v)
                    if (phoneClockVisible || (keyguard && hideKeyguardClock)) {
                        runCatching { method.invoke(v) }
                        v.visibility = View.GONE
                    } else {
                        // 先恢复被手动 GONE 的状态，再交给系统按锁屏/桌面/息屏状态决定最终可见性。
                        v.visibility = View.VISIBLE
                        runCatching { method.invoke(v) }
                    }
                }
                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) walk(v.getChildAt(i), seen)
                }
            }
            val seen = HashSet<Int>()
            WindowInspector.getGlobalWindowViews().forEach { walk(it, seen) }
        } catch (_: Throwable) {
        }
    }

    private fun installClockHook(loader: ClassLoader) {
        try {
            val cls = HookBridge.findClassOrNull(
                "com.android.systemui.statusbar.views.MiuiClock", loader
            ) ?: return
            HookBridge.hookBeforeSkip(cls, "updateClockVisibility") { target, _ ->
                val view = target as? View
                if (view != null && isExpandedHeaderClock(view)) {
                    return@hookBeforeSkip false
                }
                val keyguard = view != null && isKeyguardClockView(view)
                if (phoneClockVisible || (keyguard && hideKeyguardClock)) {
                    try { view?.visibility = View.GONE } catch (_: Throwable) {}
                    true
                } else {
                    false
                }
            }
        } catch (t: Throwable) {
            android.util.Log.e("HyperBar", "原生时钟隐藏 Hook 安装失败", t)
        }
    }

    private fun currentAppContext(): Context? {
        try {
            val app = Class.forName("android.app.ActivityThread")
                .getMethod("currentApplication").invoke(null)
            if (app is Context && app.packageName == "com.android.systemui") return app
        } catch (_: Throwable) {
        }
        return null
    }

    @JvmStatic fun applyConfigJson(json: String) {
        try {
            val cfg = CombinedStatusConfig.fromJsonObject(JSONObject(json)).normalizedSim()
            val h = hook ?: return
            val ctx = runtimeCtx ?: return
            val loader = runtimeLoader ?: return
            Handler(Looper.getMainLooper()).post {
                try {
                    hideKeyguardClock = cfg.enabled
                    syncChargeDemo(cfg)
                    syncNativeClockSeconds(cfg)
                    h.update(ctx, loader, cfg)
                    refreshPhoneClocks(loader)
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun start(loader: ClassLoader, styleValue: Int, ctx: Context): Boolean {
        if (installed) return true
        try {
            HookBridge.log("HyperBar start context=" + ctx.packageName)
            runtimeCtx = ctx
            runtimeLoader = loader
            installClockHook(loader)
            val h = CombinedStatusHook(
                changed = { android.util.Log.i("HyperBar", "状态已更新") },
                onPhoneClockChanged = { v ->
                    phoneClockVisible = v
                    refreshPhoneClocks(loader)
                },
                onChargeAnimation = { charging ->
                    if (charging) playChargeDemo() else cancelChargeDemo()
                }
            )
            val loaded0 = readConfig(ctx, CombinedStyle.CIRC_LAYERED)
            val style = if (loaded0.enabled || loaded0.style != CombinedStyle.RING) loaded0.style
                        else if (styleValue in 1..3) styleFor(styleValue)
                        else CombinedStyle.CIRC_LAYERED
            val initial = readConfig(ctx, style)
            hideKeyguardClock = initial.enabled
            h.update(ctx, loader, initial)
            hook = h
            refreshPhoneClocks(loader)
            syncChargeDemo(initial)
            syncNativeClockSeconds(initial)
            poll(h, ctx, loader, style)
            installed = true
            HookBridge.log("HyperBar installed")
            return true
        } catch (t: Throwable) {
            HookBridge.logError("HyperBar start failed", t)
            return false
        }
    }

    @JvmStatic fun install(loader: ClassLoader, styleValue: Int): Boolean {
        if (installed || scheduled) return true
        try {
            android.util.Log.i("HyperBar", "完整 HyperBar 状态引擎启动 style=" + styleValue)
            HookBridge.attachBackend(HyperBarHookBackend)
            val now = currentAppContext()
            if (now != null) return start(loader, styleValue, now)
            val appCls = HookBridge.findClassOrNull(
                "com.android.systemui.application.impl.SystemUIApplicationImpl", loader
            ) ?: HookBridge.findClassOrNull("com.android.systemui.SystemUIApplication", loader)
            if (appCls != null) {
                val ok = HookBridge.hookAfter(appCls, "onCreate") { target, _ ->
                    try {
                        val app = target as? Context ?: return@hookAfter
                        start(loader, styleValue, app)
                    } catch (t: Throwable) {
                        HookBridge.logError("HyperBar deferred start failed", t)
                    }
                }
                if (ok) {
                    scheduled = true
                    HookBridge.log("HyperBar delayed until SystemUIApplication.onCreate")
                    return true
                }
            }
            val ctx = currentAppContext() ?: systemContext() ?: run {
                android.util.Log.e("HyperBar", "无法取得 SystemUI Context", null)
                return false
            }
            return start(loader, styleValue, ctx)
        } catch (t: Throwable) {
            android.util.Log.e("HyperBar", "完整 HyperBar 状态引擎安装失败", t)
            return false
        }
    }
}
