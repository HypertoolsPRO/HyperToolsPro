package io.github.hypertoolspro.xposed.hook

import io.github.hypertoolspro.xposed.diagnostics.profiledHook
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam

/**
 * Starts the weather snapshot bridge independently from the Dynamic Island
 * master switch. It runs both in SystemUI (for the pet widget) and in the
 * Xiaomi Weather process (where the provider is guaranteed to be accessible).
 */
internal object WeatherBridgeHook : BaseHook() {
    private const val TAG = "HyperTools[WeatherBridgeHook]"

    @Volatile
    private var hooked = false

    override fun getTag() = TAG

    override fun onInit(module: XposedModule, param: PackageLoadedParam) {
        if (hooked) return
        synchronized(this) {
            if (hooked) return
            hooked = true
        }
        try {
            val method = param.defaultClassLoader
                .loadClass("android.app.Application")
                .getDeclaredMethod("onCreate")
            module.profiledHook("WeatherBridgeHook", method).intercept { chain ->
                val result = chain.proceed()
                (chain.thisObject as? android.app.Application)?.let { app ->
                    XiaomiWeatherBridge.start(app.applicationContext)
                }
                result
            }
            log(module) { "hooked Application.onCreate for weather bridge (${param.packageName})" }
        } catch (e: Throwable) {
            hooked = false
            logError(module, "weather bridge hook failed: ${e.message}")
        }
    }
}
