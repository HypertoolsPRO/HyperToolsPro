package io.github.hypertoolspro.pet

import android.app.ActivityManager
import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import io.github.hypertoolspro.xposed.ConfigManager
import io.github.hypertoolspro.xposed.hook.BaseHook
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam

/**
 * Cheap foreground poll used only while pet scene switching is active.
 *
 * HyperIsland uses a TaskStackListener in its SystemUI module. HyperToolsPro
 * already consumes the top activity through ActivityManager for its scene
 * behavior, so a 400 ms poll avoids adding another privileged system-server
 * hook and keeps this feature inside the existing SystemUI scope.
 */
internal object PetSceneForegroundHook : BaseHook() {
    private const val TAG = "HyperTools[PetScene]"
    private const val APP_PACKAGE = "io.github.hypertoolspro"
    private const val POLL_MS = 400L
    private const val PROBE_MS = 500L

    private val main = Handler(Looper.getMainLooper())
    @Volatile
    private var appContext: Context? = null
    private var probing = false
    private var polling = false
    private var lastPackage: String? = null

    override fun getTag() = TAG

    override fun onInit(module: XposedModule, param: PackageLoadedParam) {
        // In addition to BaseHook's global listener, keyed listeners ensure the
        // shards containing the scene switches are opened even before the pet
        // page has been visited.
        listOf(
            CatDenSettings.SHOW_ON_ISLAND,
            CatDenSettings.DISPLAY_MODE,
            CatDenSettings.AUTO_SWITCH_MODEL,
            CatDenSettings.RANDOM_SWITCH_MODEL,
        ).forEach { key -> ConfigManager.addChangeListener(key) { onConfigChanged() } }
        runCatching { enabled() }
        if (appContext == null) probeContext()
    }

    override fun onConfigChanged() {
        main.post {
            if (appContext != null) sync() else probeContext()
        }
    }

    private fun probeContext() {
        if (appContext != null) {
            sync()
            return
        }
        if (probing) return
        probing = true
        main.postDelayed({
            probing = false
            val context = systemUiContext()
            if (context != null) {
                appContext = context
                sync()
            } else {
                probeContext()
            }
        }, PROBE_MS)
    }

    private fun sync() {
        if (enabled()) start() else stop()
    }

    private fun enabled(): Boolean {
        if (!ConfigManager.isIslandMasterEnabled()) return false
        if (!ConfigManager.getBoolean(CatDenSettings.SHOW_ON_ISLAND, CatDenSettings.SHOW_ON_ISLAND_DEFAULT)) {
            return false
        }
        if (CatDenSettings.displayMode(ConfigManager.getString(CatDenSettings.DISPLAY_MODE)) !=
            CatDenSettings.SEPARATE
        ) return false
        return ConfigManager.getBoolean(CatDenSettings.AUTO_SWITCH_MODEL, false) ||
            ConfigManager.getBoolean(CatDenSettings.RANDOM_SWITCH_MODEL, false)
    }

    private fun start() {
        if (polling) return
        polling = true
        lastPackage = null
        main.removeCallbacks(poller)
        main.post(poller)
    }

    private fun stop() {
        polling = false
        lastPackage = null
        main.removeCallbacks(poller)
    }

    private val poller = object : Runnable {
        override fun run() {
            if (!polling) return
            if (!enabled()) {
                stop()
                return
            }
            val context = appContext
            if (context != null) {
                val packageName = foregroundPackage(context)
                if (packageName.isNotBlank() && packageName != lastPackage) {
                    lastPackage = packageName
                    sendForeground(context, packageName)
                }
            }
            if (polling) main.postDelayed(this, POLL_MS)
        }
    }

    private fun foregroundPackage(context: Context): String {
        val running = runCatching {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                ?: return@runCatching ""
            @Suppress("DEPRECATION")
            val packageName = manager.getRunningTasks(1).firstOrNull()?.topActivity?.packageName.orEmpty()
            if (packageName == "com.android.systemui") "" else packageName
        }.getOrDefault("")
        if (running.isNotBlank()) return running

        // HyperIsland reads ActivityTaskManager's focused root task. Keep the
        // same fallback in case a future SystemUI drops GET_TASKS visibility.
        return runCatching {
            val taskManager = Class.forName("android.app.ActivityTaskManager")
                .getMethod("getService")
                .invoke(null)
            val info = taskManager.javaClass
                .getMethod("getFocusedRootTaskInfo")
                .invoke(taskManager)
            val component = runCatching {
                info?.javaClass?.getMethod("getTopActivity")?.invoke(info) as? android.content.ComponentName
            }.getOrNull() ?: runCatching {
                info?.javaClass?.getField("topActivity")?.get(info) as? android.content.ComponentName
            }.getOrNull()
            val packageName = component?.packageName.orEmpty()
            if (packageName == "com.android.systemui") "" else packageName
        }.getOrDefault("")
    }

    private fun sendForeground(context: Context, packageName: String) {
        runCatching {
            val intent = Intent(PetSceneReceiver.ACTION_FOREGROUND)
                .setClassName(APP_PACKAGE, PetSceneReceiver::class.java.name)
                .putExtra(PetSceneReceiver.EXTRA_FOREGROUND, packageName)
                .addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
            context.sendBroadcast(intent)
        }.onFailure { Log.w(TAG, "Unable to send scene foreground: ${it.message}") }
    }

    private fun systemUiContext(): Context? = runCatching {
        val activityThread = Class.forName("android.app.ActivityThread")
        val application = activityThread.getMethod("currentApplication").invoke(null) as? Application
        application?.applicationContext
    }.getOrNull()
}
