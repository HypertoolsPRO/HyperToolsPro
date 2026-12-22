package io.github.hypertoolspro.xposed.hook

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Handler
import io.github.hypertoolspro.xposed.ConfigManager

internal class KeepIslandProfiles(
    private val mainHandler: Handler,
    private val enabledKey: String,
    private val prefix: String,
    private val onSceneChanged: (Context) -> Unit,
    private val onBatteryChanged: (Context) -> Unit,
) {
    private var sceneStateReceiverRegistered = false

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var powerConnected = false

    @Volatile
    private var keyguardLocked = false

    private var lastReportedScene: KeepIslandProfileScene? = null

    /**
     * KeyguardManager can briefly report the wrong state while SystemUI is
     * restarting. The cached flag was then never corrected if the device was
     * already unlocked, leaving the always-on-island stuck in the locked scene.
     * Read the live state whenever a profile key is resolved.
     */
    private fun activeProfileScene(): KeepIslandProfileScene {
        val locked = currentKeyguardLocked()
        if (locked && !ConfigManager.getBoolean(PREF_KEY_LOCKED_FOLLOW_DEFAULT, true)) {
            return KeepIslandProfileScene.LOCKED
        }
        if (powerConnected && !ConfigManager.getBoolean(PREF_KEY_CHARGING_FOLLOW_DEFAULT, true)) {
            return KeepIslandProfileScene.CHARGING
        }
        return KeepIslandProfileScene.DEFAULT
    }

    fun profileKey(baseKey: String): String {
        val scene = activeProfileScene()
        if (scene == KeepIslandProfileScene.DEFAULT) return baseKey
        val suffix = if (baseKey == enabledKey) "enabled" else baseKey.removePrefix(prefix)
        return prefix + scene.keyPrefix + suffix
    }

    fun register(context: Context) {
        if (sceneStateReceiverRegistered) return
        sceneStateReceiverRegistered = true
        appContext = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_POWER_CONNECTED -> powerConnected = true
                    Intent.ACTION_POWER_DISCONNECTED -> powerConnected = false
                    Intent.ACTION_BATTERY_CHANGED -> {
                        powerConnected = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
                    }
                    Intent.ACTION_SCREEN_OFF -> keyguardLocked = true
                    Intent.ACTION_USER_PRESENT -> keyguardLocked = false
                    Intent.ACTION_SCREEN_ON -> keyguardLocked = isKeyguardLocked(context)
                    else -> return
                }
                mainHandler.post {
                    notifySceneIfChanged(context)
                    if (intent.action == Intent.ACTION_BATTERY_CHANGED) onBatteryChanged(context)
                }
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        val stickyIntent = if (android.os.Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        powerConnected = stickyIntent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        keyguardLocked = isKeyguardLocked(context)
        lastReportedScene = activeProfileScene()
        // A delayed re-check catches a KeyguardManager state that was still
        // settling when SystemUI restarted in an already-unlocked session.
        mainHandler.postDelayed({ notifySceneIfChanged(context) }, 1_500L)
        mainHandler.postDelayed({ notifySceneIfChanged(context) }, 4_000L)
    }

    private fun notifySceneIfChanged(context: Context) {
        val scene = activeProfileScene()
        if (scene != lastReportedScene) {
            lastReportedScene = scene
            onSceneChanged(context)
        }
    }

    private fun currentKeyguardLocked(): Boolean {
        val context = appContext
        if (context != null) {
            val manager = context.getSystemService(KeyguardManager::class.java)
            if (manager != null) return manager.isKeyguardLocked
        }
        return keyguardLocked
    }

    private fun isKeyguardLocked(context: Context): Boolean =
        context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private enum class KeepIslandProfileScene(val keyPrefix: String) {
        DEFAULT(""),
        CHARGING("charging_"),
        LOCKED("locked_"),
    }

    private companion object {
        private const val PREF_KEY_CHARGING_FOLLOW_DEFAULT =
            "pref_keep_island_charging_follow_default"
        private const val PREF_KEY_LOCKED_FOLLOW_DEFAULT =
            "pref_keep_island_locked_follow_default"
    }
}
