package io.github.hypertoolspro.xposed.hook.SystemUI.extensions

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.LruCache
import io.github.hypertoolspro.R
import io.github.hypertoolspro.xposed.ConfigManager
import io.github.hypertoolspro.xposed.diagnostics.profiledHook
import io.github.hypertoolspro.xposed.hook.BaseHook
import io.github.hypertoolspro.xposed.islanddispatch.IslandDispatcher
import io.github.hypertoolspro.xposed.islanddispatch.definition.IslandRequest
import io.github.hypertoolspro.xposed.log
import io.github.hypertoolspro.xposed.logError
import io.github.hypertoolspro.xposed.utils.moduleContext
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Mirrors volume adjustments to the HyperOS island.
 *
 * HyperIsland hooks VolumeDialogControllerImpl; HyperToolsPro intentionally
 * listens to the public volume broadcasts instead. That covers both hardware
 * keys and the system/control-centre volume sliders without hooking private
 * SystemUI volume classes.
 */
object VolumeIslandHook : BaseHook() {
    private const val TAG = "HyperTools[VolumeIsland]"
    private const val MODULE_PACKAGE = "io.github.hypertoolspro"
    private const val PREF_ENABLED = "pref_volume_island"
    private const val PREF_PRIORITY = "pref_island_priority_volume"
    private const val NOTIF_ID = 0x564F4C55
    private const val ISLAND_TIMEOUT_SECONDS = 3
    private const val RECENT_REFRESH_MS = 6_000L
    private const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
    private const val ACTION_RINGER_MODE_CHANGED = "android.media.RINGER_MODE_CHANGED"
    private const val ACTION_INTERRUPTION_FILTER_CHANGED = "android.app.action.INTERRUPTION_FILTER_CHANGED"
    private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"

    private val mainHandler = Handler(Looper.getMainLooper())
    private val volumeBarCache = LruCache<Int, Icon>(24)

    @Volatile private var moduleRef: XposedModule? = null
    @Volatile private var appContext: Context? = null
    @Volatile private var registered = false
    @Volatile private var initialized = false
    private var lastStreamType = -1
    private var lastPercent = -1
    private var lastShownAt = 0L

    override fun getTag() = TAG

    override fun onInit(module: XposedModule, param: PackageLoadedParam) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
        }
        moduleRef = module
        listOf(PREF_ENABLED, PREF_PRIORITY).forEach { key ->
            ConfigManager.addChangeListener(key) { onConfigChanged() }
        }
        runCatching {
            val method = param.defaultClassLoader
                .loadClass("android.app.Application")
                .getDeclaredMethod("onCreate")
            module.profiledHook("VolumeIslandHook", method).intercept { chain ->
                val result = chain.proceed()
                val app = chain.thisObject as? android.app.Application
                if (app != null && !registered) initialize(app, module)
                result
            }
            hookVolumeController(module, param.defaultClassLoader)
            log(module) { "hooked Application.onCreate" }
        }.onFailure {
            initialized = false
            logError(module, "hook failed: ${it.message}")
        }
    }

    private fun hookVolumeController(module: XposedModule, classLoader: ClassLoader) {
        runCatching {
            val controller = classLoader.loadClass("com.android.systemui.volume.VolumeDialogControllerImpl")
            val method = controller.declaredMethods.firstOrNull { candidate ->
                candidate.name == "onVolumeChangedW" &&
                    candidate.parameterCount in 2..3 &&
                    candidate.parameterTypes.getOrNull(0) == Int::class.java &&
                    candidate.parameterTypes.getOrNull(1) == Int::class.java
            } ?: return@runCatching
            module.profiledHook("VolumeIslandHook", method).intercept { chain ->
                val result = chain.proceed()
                val stream = chain.args.getOrNull(0) as? Int
                if (stream != null) {
                    mainHandler.post {
                        val context = appContext
                        if (context != null && ConfigManager.getBoolean(PREF_ENABLED, false)) {
                            postVolume(context, stream)
                        }
                    }
                }
                result
            }
            log(module) { "hooked VolumeDialogControllerImpl.onVolumeChangedW" }
        }.onFailure {
            logError(module, "volume controller hook unavailable: ${it.message}")
        }
    }

    private fun initialize(context: Context, module: XposedModule) {
        synchronized(this) {
            if (registered) return
            val app = context.applicationContext ?: context
            appContext = app
            moduleRef = module
            IslandDispatcher.register(app, module)
            val filter = IntentFilter().apply {
                addAction(ACTION_VOLUME_CHANGED)
                addAction(ACTION_RINGER_MODE_CHANGED)
                addAction(ACTION_INTERRUPTION_FILTER_CHANGED)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(volumeReceiver, filter, Context.RECEIVER_EXPORTED)
            } else {
                @Suppress("DEPRECATION")
                app.registerReceiver(volumeReceiver, filter)
            }
            registered = true
            log(module) { "volume receiver registered, enabled=${ConfigManager.getBoolean(PREF_ENABLED, false)}" }
        }
    }

    override fun onConfigChanged() {
        mainHandler.post {
            if (!ConfigManager.getBoolean(PREF_ENABLED, false)) cancelIsland()
        }
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!ConfigManager.getBoolean(PREF_ENABLED, false)) return
            when (intent.action) {
                ACTION_VOLUME_CHANGED -> {
                    val stream = intent.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, AudioManager.STREAM_MUSIC)
                    postVolume(context, stream)
                }
                ACTION_RINGER_MODE_CHANGED,
                ACTION_INTERRUPTION_FILTER_CHANGED,
                -> {
                    // Refresh the label/icon while the island is still on screen.
                    val stream = lastStreamType
                    if (stream >= 0 && SystemClock.uptimeMillis() - lastShownAt <= RECENT_REFRESH_MS) {
                        postVolume(context, stream, forceRefresh = true)
                    }
                }
            }
        }
    }

    private fun postVolume(context: Context, requestedStream: Int, forceRefresh: Boolean = false) {
        val app = context.applicationContext ?: context
        val audioManager = app.getSystemService(AudioManager::class.java) ?: return
        val stream = if (requestedStream in 0..12) requestedStream else AudioManager.STREAM_MUSIC
        val maxVolume = runCatching { audioManager.getStreamMaxVolume(stream) }.getOrDefault(0)
        val minVolume = runCatching { audioManager.getStreamMinVolume(stream) }.getOrDefault(0)
        if (maxVolume <= minVolume) return
        val volume = audioManager.getStreamVolume(stream).coerceIn(minVolume, maxVolume)
        val fraction = (volume - minVolume).toFloat() / (maxVolume - minVolume)
        val percent = (fraction * 100f).roundToInt().coerceIn(0, 100)
        val now = SystemClock.uptimeMillis()
        if (!forceRefresh && stream == lastStreamType && percent == lastPercent &&
            now - lastShownAt < 150L
        ) return

        val notificationManager = app.getSystemService(NotificationManager::class.java)
        val filter = runCatching { notificationManager?.currentInterruptionFilter }.getOrNull() ?: 0
        val dnd = filter != 0 && filter != NotificationManager.INTERRUPTION_FILTER_ALL
        val ringing = audioManager.ringerMode == AudioManager.RINGER_MODE_NORMAL
        val moduleContext = app.moduleContext()
        val stateLabel = when {
            dnd -> moduleContext.getString(R.string.volume_island_dnd)
            ringing -> moduleContext.getString(R.string.volume_island_ringing)
            else -> moduleContext.getString(R.string.volume_island_silent)
        }
        val percentText = moduleContext.getString(R.string.volume_island_percent, percent)
        val ringerIcon = Icon.createWithResource(
            MODULE_PACKAGE,
            when {
                dnd -> R.drawable.ic_volume_island_dnd
                ringing -> R.drawable.ic_volume_island_ringing
                else -> R.drawable.ic_volume_island_silent
            },
        )
        val barIcon = volumeBarIcon(percent)
        val priorityValue = ConfigManager.getString(PREF_PRIORITY, "system")
        val priority = when (priorityValue) {
            "low" -> 0
            "high" -> 2
            "top" -> 3
            "max" -> 3
            else -> 1
        }
        val bypassScene = priorityValue == "max"

        try {
            val posted = IslandDispatcher.post(
                app,
                IslandRequest(
                    title = stateLabel,
                    content = percentText,
                    icon = ringerIcon,
                    focusIcon = ringerIcon,
                    bigIslandLeftImage = barIcon,
                    notifId = NOTIF_ID,
                    timeoutSecs = ISLAND_TIMEOUT_SECONDS,
                    islandPriority = priority,
                    firstFloat = false,
                    enableFloat = false,
                    showNotification = false,
                    preserveStatusBarSmallIcon = false,
                    isOngoing = true,
                    showIslandIcon = true,
                    updatable = true,
                    sourcePackage = "com.android.systemui",
                    sourceChannelId = "volume_island",
                    focusTitle = stateLabel,
                    focusContent = percentText,
                    notificationSilent = true,
                    bypassSceneBehavior = bypassScene,
                ),
            )
            if (posted) {
                lastStreamType = stream
                lastPercent = percent
                lastShownAt = SystemClock.uptimeMillis()
            }
            moduleRef?.let {
                log(it) { "volume stream=$stream volume=$volume/$maxVolume state=$stateLabel priority=$priority posted=$posted" }
            }
        } catch (error: Throwable) {
            moduleRef?.let { logError(it, "post failed: ${error.message}") }
        }
    }

    private fun volumeBarIcon(percent: Int): Icon {
        val key = percent.coerceIn(0, 100)
        return volumeBarCache.get(key) ?: run {
            val bitmap = Bitmap.createBitmap(72, 24, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = Color.WHITE
            paint.alpha = 88
            canvas.drawRoundRect(RectF(3f, 8f, 69f, 16f), 4f, 4f, paint)
            val width = 66f * key / 100f
            if (width > 0f) {
                paint.alpha = 255
                val radius = min(4f, width / 2f)
                canvas.drawRoundRect(RectF(3f, 8f, 3f + width, 16f), radius, radius, paint)
            }
            Icon.createWithBitmap(bitmap).also { volumeBarCache.put(key, it) }
        }
    }

    private fun cancelIsland() {
        val context = appContext ?: return
        mainHandler.post {
            IslandDispatcher.cancel(context, NOTIF_ID)
            lastStreamType = -1
            lastPercent = -1
            lastShownAt = 0L
        }
    }
}
