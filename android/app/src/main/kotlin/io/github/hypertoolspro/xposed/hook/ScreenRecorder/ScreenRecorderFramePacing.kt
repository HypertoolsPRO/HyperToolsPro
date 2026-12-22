package io.github.hypertoolspro.xposed.hook.ScreenRecorder

import android.content.Context
import android.graphics.SurfaceTexture
import android.os.Handler
import io.github.hypertoolspro.xposed.diagnostics.profiledHook
import io.github.hypertoolspro.xposed.logDebug
import io.github.hypertoolspro.xposed.logWarn
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.util.Collections
import java.util.WeakHashMap

/**
 * Fixes the Xiaomi screen recorder's frame pacing.
 *
 * The stock renderer draws from a fixed `1000 / fps` millisecond timer instead of
 * following display frame arrivals. That timer drifts against the display vsync,
 * which makes the 90fps option duplicate/drop frames and appear worse than 60fps.
 *
 * This follows the approach of FluffyDiscord/miui-screen-recorder-fps-unlock
 * (GPL-3.0): render on SurfaceTexture frame callbacks, keep a low-rate keepalive
 * for static screens, and present frames using their real frame timestamps.
 * The module's own "recording island" feature uses this hook.
 */
internal object ScreenRecorderFramePacing {
    private const val TAG = "HyperTools[ScreenRecorder]"
    private const val RENDERER_CLASS = "g0.a"
    private const val FRAME_MESSAGE = 1
    private const val KEEP_ALIVE_MS = 100L

    private val states = Collections.synchronizedMap(WeakHashMap<Any, FrameState>())
    private val activeHandlers = Collections.synchronizedSet(
        Collections.newSetFromMap(WeakHashMap<Handler, Boolean>()),
    )
    @Volatile private var installed = false
    @Volatile private var timerHookReady = false
    @Volatile private var contextRef: WeakReference<Context>? = null
    private var handlerField: Field? = null

    private class FrameState {
        var surface: WeakReference<SurfaceTexture>? = null
        var handler: WeakReference<Handler>? = null
        var offsetMs: Long = 0
        var firstPresentationNs: Long = 0
        var lastPresentationNs: Long = 0
    }

    fun install(module: XposedModule, classLoader: ClassLoader, context: Context) {
        contextRef = WeakReference(context.applicationContext ?: context)
        synchronized(this) {
            if (installed) return

            val rendererClass = runCatching { classLoader.loadClass(RENDERER_CLASS) }.getOrNull()
            if (rendererClass == null) {
                module.logWarn(TAG, "frame pacing: renderer class $RENDERER_CLASS not found")
                return
            }
            handlerField = runCatching {
                rendererClass.declaredFields.firstOrNull {
                    Handler::class.java.isAssignableFrom(it.type)
                }?.apply { isAccessible = true }
            }.getOrNull()
            if (handlerField == null) {
                module.logWarn(TAG, "frame pacing: render handler field not found")
                return
            }

            if (!hookRenderTimer(module)) return
            hookFrameCallback(module, rendererClass)
            hookPresentationTime(module, rendererClass)
            installed = true
        }
    }

    private fun hookRenderTimer(module: XposedModule): Boolean {
        val method = runCatching {
            Handler::class.java.getDeclaredMethod(
                "sendEmptyMessageDelayed",
                Integer.TYPE,
                java.lang.Long.TYPE,
            )
        }.getOrNull()
        if (method == null) {
            module.logWarn(TAG, "frame pacing: Handler.sendEmptyMessageDelayed not found")
            return false
        }
        module.profiledHook("IslandGate", method).intercept { chain ->
            val handler = chain.thisObject as? Handler
            val what = chain.args.getOrNull(0) as? Int
            if (
                handler != null &&
                what == FRAME_MESSAGE &&
                activeHandlers.contains(handler)
            ) {
                // The stock loop draws every 1000/fps ms. Replace that reschedule with a
                // low-rate keepalive; real draws are triggered from onFrameAvailable.
                val args = chain.args.toTypedArray()
                args[1] = KEEP_ALIVE_MS
                chain.proceed(args)
            } else {
                chain.proceed()
            }
        }
        timerHookReady = true
        module.logDebug(TAG) { "frame pacing: render timer hook ready" }
        return true
    }

    private fun hookFrameCallback(module: XposedModule, rendererClass: Class<*>) {
        val method = runCatching {
            rendererClass.getDeclaredMethod("onFrameAvailable", SurfaceTexture::class.java)
        }.getOrNull()
        if (method == null) {
            module.logWarn(TAG, "frame pacing: onFrameAvailable not found")
            return
        }
        module.profiledHook("IslandGate", method).intercept { chain ->
            if (!timerHookReady) return@intercept chain.proceed()
            val renderer = chain.thisObject
            val surface = chain.args.getOrNull(0) as? SurfaceTexture
            if (renderer != null && surface != null) {
                ensureActive(renderer, surface)
            }
            val result = chain.proceed()
            if (renderer != null) {
                scheduleDraw(renderer)
            }
            result
        }
        module.logDebug(TAG) { "frame pacing: frame callback hook ready" }
    }

    private fun hookPresentationTime(module: XposedModule, rendererClass: Class<*>) {
        val method = runCatching {
            rendererClass.getDeclaredMethod("C", java.lang.Long.TYPE)
        }.getOrNull()
        if (method == null) {
            module.logWarn(TAG, "frame pacing: presentation time method not found")
            return
        }
        module.profiledHook("IslandGate", method).intercept { chain ->
            val renderer = chain.thisObject
            val newPts = if (renderer != null) rewritePresentationTime(renderer) else null
            if (newPts != null) {
                chain.proceed(arrayOf<Any?>(newPts))
            } else {
                chain.proceed()
            }
        }
        module.logDebug(TAG) { "frame pacing: presentation timestamp hook ready" }
    }

    private fun ensureActive(renderer: Any, surface: SurfaceTexture) {
        if (states.containsKey(renderer)) return
        if (!followsScreenFrames(renderer)) return

        val handler = runCatching {
            handlerField?.get(renderer) as? Handler
        }.getOrNull() ?: return
        val offsetMs = fieldLong(renderer, "f") ?: 0L
        val state = FrameState().apply {
            this.surface = WeakReference(surface)
            this.handler = WeakReference(handler)
            this.offsetMs = offsetMs
        }
        states[renderer] = state
        activeHandlers.add(handler)
    }

    private fun followsScreenFrames(renderer: Any): Boolean {
        // g0.a.e is the stock render timer in milliseconds (1000 / fps).
        // 90fps -> 11ms and 120fps -> 8ms. Lower rates stay on the stock path.
        val intervalMs = fieldInt(renderer, "e")
        if (intervalMs in 1..12) return true
        if (intervalMs != null) return false

        val fps = contextRef?.get()?.let { context ->
            runCatching {
                context.getSharedPreferences(
                    "com.miui.screenrecorder_preferences",
                    Context.MODE_PRIVATE,
                ).getString("miui.screenrecorder.frame", null)?.toIntOrNull()
            }.getOrNull()
        }
        return fps != null && fps >= 90
    }

    private fun scheduleDraw(renderer: Any) {
        val state = states[renderer] ?: return
        val handler = state.handler?.get() ?: return
        // Coalesce queued frame messages; the render thread may still be busy.
        handler.removeMessages(FRAME_MESSAGE)
        handler.sendEmptyMessage(FRAME_MESSAGE)
    }

    private fun rewritePresentationTime(renderer: Any): Long? {
        val state = states[renderer] ?: return null
        val handler = state.handler?.get() ?: return null
        if (!activeHandlers.contains(handler)) return null
        val surface = state.surface?.get() ?: return null
        val now = System.nanoTime()
        val surfaceTimestamp = runCatching { surface.timestamp }.getOrDefault(0L)
        synchronized(state) {
            val frameTimestamp = if (surfaceTimestamp > 0 && surfaceTimestamp > state.lastPresentationNs) {
                surfaceTimestamp
            } else {
                // A keepalive redraw has no new SurfaceTexture frame. Advance the
                // presentation clock instead of stamping an old frame with the same time.
                now
            }
            if (state.firstPresentationNs == 0L) state.firstPresentationNs = frameTimestamp
            state.lastPresentationNs = frameTimestamp
            return (frameTimestamp - state.firstPresentationNs) + state.offsetMs * 1_000_000L
        }
    }

    private fun fieldInt(target: Any, name: String): Int? =
        runCatching {
            var clazz: Class<*>? = target.javaClass
            while (clazz != null) {
                try {
                    val field = clazz.getDeclaredField(name).apply { isAccessible = true }
                    return field.getInt(target)
                } catch (_: NoSuchFieldException) {
                    clazz = clazz.superclass
                }
            }
            null
        }.getOrNull()

    private fun fieldLong(target: Any, name: String): Long? =
        runCatching {
            var clazz: Class<*>? = target.javaClass
            while (clazz != null) {
                try {
                    val field = clazz.getDeclaredField(name).apply { isAccessible = true }
                    return field.getLong(target)
                } catch (_: NoSuchFieldException) {
                    clazz = clazz.superclass
                }
            }
            null
        }.getOrNull()
}
