package io.github.hypertoolspro.xposed.hook.ScreenRecorder

import android.content.Context
import android.view.WindowManager
import io.github.hypertoolspro.xposed.diagnostics.profiledHook
import io.github.hypertoolspro.xposed.logDebug
import io.github.hypertoolspro.xposed.logWarn
import io.github.libxposed.api.XposedModule
import java.lang.ref.WeakReference

/**
 * Makes the recorder's 120fps option selectable on 120Hz panels.
 *
 * The stock app caps the picker at 90fps on many devices even though the panel and
 * encoder can handle the panel's full refresh rate. The same approach as
 * FluffyDiscord/miui-screen-recorder-fps-unlock (GPL-3.0) extends the frame-rate
 * choices; the 120fps choice then uses the frame-paced renderer.
 */
internal object ScreenRecorderFrameRateUnlock {
    private const val TAG = "HyperTools[ScreenRecorder]"
    private const val INFO_CLASS = "c0.c"
    private const val TARGET_FPS = 120
    private const val TARGET_LABEL = "120"

    @Volatile private var installed = false
    @Volatile private var contextRef: WeakReference<Context>? = null
    @Volatile private var supports120: Boolean? = null

    fun install(module: XposedModule, classLoader: ClassLoader, context: Context) {
        contextRef = WeakReference(context.applicationContext ?: context)
        synchronized(this) {
            if (installed) return
            val infoClass = runCatching { classLoader.loadClass(INFO_CLASS) }.getOrNull()
            if (infoClass == null) {
                module.logWarn(TAG, "120fps unlock: $INFO_CLASS not found")
                return
            }
            val method = runCatching {
                infoClass.getDeclaredMethod("v", Integer.TYPE, Integer.TYPE)
            }.getOrNull()
            if (method == null) {
                module.logWarn(TAG, "120fps unlock: frame-list builder not found")
                return
            }

            module.profiledHook("IslandGate", method).intercept { chain ->
                val maxArg = chain.args.getOrNull(0) as? Int
                val minArg = chain.args.getOrNull(1) as? Int
                var effectiveMax = maxArg
                if (
                    effectiveMax != null &&
                    minArg != null &&
                    effectiveMax < TARGET_FPS &&
                    displaySupportsTarget()
                ) {
                    // CPU whitelists keep the stock picker at 90 even on 120Hz panels.
                    // The display check keeps 120fps hidden on lower-refresh devices.
                    val args = chain.args.toTypedArray()
                    args[0] = TARGET_FPS
                    effectiveMax = TARGET_FPS
                    chain.proceed(args)
                } else {
                    chain.proceed()
                }

                if (
                    effectiveMax != null &&
                    minArg != null &&
                    effectiveMax >= TARGET_FPS &&
                    minArg <= TARGET_FPS
                ) {
                    appendTargetRate(infoClass, module)
                }
            }
            installed = true
            module.logDebug(TAG) { "120fps unlock: hook ready" }
        }
    }

    @Suppress("DEPRECATION")
    private fun displaySupportsTarget(): Boolean {
        supports120?.let { return it }
        val context = contextRef?.get() ?: return false
        val supported = runCatching {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return false
            val rates = wm.defaultDisplay.supportedRefreshRates
            rates.any { it >= TARGET_FPS - 0.5f }
        }.getOrDefault(false)
        supports120 = supported
        return supported
    }

    @Suppress("UNCHECKED_CAST")
    private fun appendTargetRate(infoClass: Class<*>, module: XposedModule) {
        try {
            val labels = infoClass.getDeclaredField("z").apply { isAccessible = true }
                .get(null) as? MutableList<Any?>
            val values = infoClass.getDeclaredField("A").apply { isAccessible = true }
                .get(null) as? MutableList<Any?>
            if (labels == null || values == null || labels.isEmpty()) return
            if (values.any { it?.toString() == TARGET_LABEL }) return

            val ninety = labels.firstOrNull { it?.toString()?.contains("90") == true }?.toString()
            val label = ninety?.replaceFirst("90", TARGET_LABEL) ?: "${TARGET_FPS}fps"
            labels.add(label)
            values.add(TARGET_LABEL)
            module.logDebug(TAG) { "120fps unlock: appended label=$label" }
        } catch (t: Throwable) {
            module.logWarn(TAG, "120fps unlock: append failed: ${t.message}")
        }
    }
}
