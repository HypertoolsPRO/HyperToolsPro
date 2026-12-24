package io.github.hypertoolspro.xposed.hook.SystemUI.extensions

import android.app.Dialog
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.media.AudioManager
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewParent
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.AttributeSet
import android.util.LruCache
import android.util.TypedValue
import io.github.hypertoolspro.R
import io.github.hypertoolspro.xposed.ConfigManager
import io.github.hypertoolspro.xposed.diagnostics.profiledHook
import io.github.hypertoolspro.xposed.hook.BaseHook
import io.github.hypertoolspro.xposed.islanddispatch.IslandDispatcher
import io.github.hypertoolspro.xposed.islanddispatch.definition.IslandRequest
import io.github.hypertoolspro.xposed.log
import io.github.hypertoolspro.xposed.logError
import io.github.hypertoolspro.xposed.utils.HookUtils
import io.github.hypertoolspro.xposed.utils.moduleContext
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.util.Collections
import java.util.Locale
import java.util.WeakHashMap
import kotlin.math.abs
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
    private const val PREF_NUMBER_STYLE = "pref_volume_island_number"
    private const val PREF_SMALL_OUTLINE = "pref_volume_island_small_outline"
    private const val PREF_HIDE_STOCK = "pref_volume_island_hide_stock"
    private const val PREF_STOCK_LANDSCAPE = "pref_volume_island_stock_landscape"
    private const val PREF_PANEL = "pref_volume_island_panel"
    private const val PREF_PANEL_HOST = "pref_volume_island_panel_host"
    private const val PANEL_HOST_ISLAND = "island"
    private const val PANEL_HOST_SYSTEM = "system"
    private const val PREF_RINGER_OPTIONS = "pref_volume_island_ringer_options"
    private const val PREF_HIDE_NATIVE_SILENT_DND =
        "pref_volume_island_hide_native_silent_dnd"
    private const val NOTIF_ID = 0x564F4C55
    private const val ISLAND_TIMEOUT_SECONDS = 7
    private const val SHOW_REASON_VOLUME_CHANGED = 1
    private const val MODE_FEEDBACK_DURATION_MS = 2_000L
    private const val BAR_ANIMATION_FRAME_MS = 16L
    private const val BAR_ANIMATION_DURATION_MS = 140L
    private const val ACTION_RINGER_MODE_CHANGED = "android.media.RINGER_MODE_CHANGED"
    private const val ACTION_INTERRUPTION_FILTER_CHANGED = "android.app.action.INTERRUPTION_FILTER_CHANGED"
    private const val ACTION_SILENT_TIMER_OFF =
        "com.android.settings.silentmode.COUNT_DOWN_TURN_OFF"
    private const val PREF_SILENT_TIMER_SECONDS = "slient_last_count_down_time"
    private const val PREF_DND_TIMER_SECONDS = "dnd_last_count_down_time"
    private const val ACTION_CONFIGURATION_CHANGED = "android.intent.action.CONFIGURATION_CHANGED"
    private const val ACTION_PANEL = "io.github.hypertoolspro.action.VOLUME_ISLAND_PANEL"
    private const val EXTRA_PANEL_KIND = "panel_kind"
    private const val EXTRA_PANEL_STREAM = "panel_stream"
    private const val EXTRA_PANEL_SET = "panel_set"
    private const val EXTRA_PANEL_TIMER_DND = "panel_timer_dnd"
    private const val EXTRA_PANEL_TIMER_MINUTES = "panel_timer_minutes"
    private const val PANEL_NATIVE_REQUEST_CODE = 0x56640
    private const val STOCK_VOLUME_PANEL_CLASS = "com.android.systemui.miui.volume.VolumePanelViewController"
    private const val VOLUME_ISLAND_MARKER = "\u200B"
    private const val VOLUME_PANEL_WIDTH_DP = 252f
    private const val VOLUME_DND_GAP_DP = 8f
    private const val VOLUME_ISLAND_ICON_SIZE_DP = 23f
    private const val VOLUME_DND_RIGHT_INSET_DP = 4f
    private const val IMAGE_TEXT_HOLDER_CLASS =
        "miui.systemui.dynamicisland.module.IslandImageTextViewHolder"
    private const val DYNAMIC_ISLAND_WINDOW_CLASS =
        "miui.systemui.dynamicisland.window.DynamicIslandWindowView"
    private const val DYNAMIC_ISLAND_CONTENT_CLASS =
        "miui.systemui.dynamicisland.window.content.DynamicIslandContentView"
    private const val DYNAMIC_ISLAND_BASE_CONTENT_CLASS =
        "miui.systemui.dynamicisland.window.content.DynamicIslandBaseContentView"
    private const val DYNAMIC_ISLAND_BACKGROUND_CLASS =
        "miui.systemui.dynamicisland.DynamicIslandBackgroundView"
    private const val LIGHT_BG_VIEW_CLASS = "com.mi.widget.view.LightBgView"
    private const val DYNAMIC_ISLAND_EXPANDED_CLASS =
        "miui.systemui.dynamicisland.view.DynamicIslandExpandedView"
    private const val DEVICE_NOTIFICATION_LISTENER_CLASS =
        "com.android.systemui.devicenotification.listener.DeviceNotificationListenerImpl"
    private const val ISLAND_TOUCH_RINGER = 1
    private const val ISLAND_TOUCH_DND = 2
    private const val ISLAND_TOUCH_PANEL = 3
    private const val ISLAND_INTERACTION_WINDOW_MS = 15_000L
    private val PANEL_TIMER_MINUTES = intArrayOf(0, 30, 60, 120, 480)
    private const val STOCK_PANEL_VISIBLE_GRACE_MS = 2_500L
    private const val FOCUS_BACKGROUND_HIDDEN_GRACE_MS = 1_000L
    private val NATIVE_SILENT_DND_KINDS = setOf(
        "silent_mode_on",
        "silent_mode_off",
        "disturb_mode_on",
        "disturb_mode_off",
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val volumeBarCache = LruCache<String, Icon>(48)

    @Volatile private var moduleRef: XposedModule? = null
    @Volatile private var appContext: Context? = null
    @Volatile private var baseClassLoader: ClassLoader? = null
    @Volatile private var pluginClassLoader: ClassLoader? = null
    @Volatile private var stockWindowHooked = false
    @Volatile private var stockWindowHookError: Throwable? = null
    @Volatile private var registered = false
    @Volatile private var initialized = false
    private var lastStreamType = -1
    private var lastPercent = -1
    private var lastShownAt = 0L
    @Volatile private var systemPluginContextRef: Context? = null
    private var dndOnDrawableRef: Drawable? = null
    private var dndOffDrawableRef: Drawable? = null
    private var dndOnFallbackDrawableRef: Drawable? = null
    private var dndOffFallbackDrawableRef: Drawable? = null
    @Volatile private var modeFeedback: ModeFeedback? = null
    @Volatile private var lastKnownSilentMode: Boolean? = null
    @Volatile private var lastKnownDndMode: Boolean? = null
    private var modeFeedbackToken = 0L
    private var barAnimationRunnable: Runnable? = null
    private var barAnimationToken = 0L
    private var barAnimationTarget = -1
    private var barAnimationStream = -1
    private var animatedBarPercent = -1f
    private var panelCacheKey: PanelCacheKey? = null
    private var panelCacheViews: RemoteViews? = null

    private data class ModeFeedback(val text: String, val color: String)
    private data class PanelCacheKey(
        val mediaPercent: Int,
        val ringPercent: Int,
        val alarmPercent: Int,
        val silent: Boolean,
        val dnd: Boolean,
        val ringerOptions: Boolean,
    )

    private val stockFieldsByClass: MutableMap<Class<*>, StockFields> =
        Collections.synchronizedMap(WeakHashMap())
    private var hiddenStockWindow: WeakReference<Window>? = null
    private var hiddenStockAlpha = 1f
    private var hiddenStockFlags = 0
    private val hookedStockLoaders: MutableMap<ClassLoader, Boolean> =
        Collections.synchronizedMap(WeakHashMap())
    private val hookedIslandWindows: MutableSet<Class<*>> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
    private val hookedIslandHolders: MutableSet<Class<*>> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
    private val hookedIslandContents: MutableSet<Class<*>> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
    private val hookedExpandedSizeClasses: MutableSet<Class<*>> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
    private val hookedFocusBackgroundClasses: MutableSet<Class<*>> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
    private val backgroundDrawableFields: MutableMap<Class<*>, Field> =
        Collections.synchronizedMap(WeakHashMap())
    private var focusBackgroundSuppression: FocusBackgroundSuppression? = null
    private var focusBackgroundCheckScheduled = false
    private var focusEffectSuppression: FocusEffectSuppression? = null
    private var focusEffectCheckScheduled = false
    private var stockPanelController: WeakReference<Any>? = null
    private var embeddedVolumeController: Any? = null
    private var embeddedVolumePanelHost: WeakReference<View>? = null
    private var embeddedVolumePanelView: WeakReference<View>? = null
    private var embeddedVolumePanelShownHost: WeakReference<View>? = null
    private var embeddedVolumeTouchView: WeakReference<View>? = null
    private var embeddedVolumePanelCreationFailed = false
    private var creatingEmbeddedVolumeController = false
    private var embeddedVolumePanelAttachRetries = 0
    private var forceStockPanelVisibleUntil = 0L
    private var nativePanelSession = false
    private var lastPanelHost: String? = null
    private var volumeIslandArea: WeakReference<View>? = null
    private val hookedNativeSilentDndClasses: MutableSet<Class<*>> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
    private val hookedDeviceNotificationClasses: MutableSet<Class<*>> =
        Collections.synchronizedSet(Collections.newSetFromMap(WeakHashMap()))
    private var islandTouchWindow: WeakReference<View>? = null
    private var islandTouchTarget: WeakReference<View>? = null
    private var islandTouchKind = 0
    private var islandTouchDownX = 0f
    private var islandTouchDownY = 0f
    private var timerTouchWindow: WeakReference<View>? = null
    private var timerTouchRoot: WeakReference<View>? = null
    private var timerTouchDnd = false
    private var timerTouchIndex = -1
    private var timerTouchWatchdog: Runnable? = null
    private var silentTimerSegment = -1
    private var dndTimerSegment = -1
    private var silentTimerEndAt = 0L
    private var dndTimerEndAt = 0L
    private var silentTimerEndRunnable: Runnable? = null
    private var dndTimerEndRunnable: Runnable? = null
    private var silentTimerGeneration = 0L
    private var dndTimerGeneration = 0L
    private class OfficialVolumeShowRequest(
        val stream: Int,
        val flags: Int,
    ) {
        var handled = false
    }

    private val officialVolumeShowRequest = ThreadLocal<OfficialVolumeShowRequest?>()
    private var timerTickerWindow: WeakReference<View>? = null
    private var timerTickerScheduled = false
    private var timerTickerRetries = 0
    private data class FocusBackgroundSuppression(
        val background: WeakReference<View>,
        var panelRoot: WeakReference<View>,
        var originalDrawable: Drawable?,
        val transparentDrawable: Drawable,
        var hiddenSince: Long = 0L,
    )

    private data class HiddenEffectChild(
        val view: WeakReference<View>,
        val originalVisibility: Int,
    )

    private data class HiddenBackground(
        val view: WeakReference<View>,
        val original: Drawable?,
    )

    private data class FocusEffectSuppression(
        val lightBackground: WeakReference<View>,
        var panelRoot: WeakReference<View>,
        val hiddenChildren: MutableList<HiddenEffectChild>,
        val hiddenBackgrounds: MutableList<HiddenBackground>,
        var hiddenSince: Long = 0L,
    )

    private data class PanelColumn(
        val stream: Int,
        val columnId: Int,
        val fillId: Int,
        val iconId: Int,
    )
    private val panelColumns = listOf(
        PanelColumn(
            AudioManager.STREAM_MUSIC,
            R.id.volume_panel_column_media,
            R.id.volume_panel_fill_media,
            R.id.volume_panel_icon_media,
        ),
        PanelColumn(
            AudioManager.STREAM_RING,
            R.id.volume_panel_column_ring,
            R.id.volume_panel_fill_ring,
            R.id.volume_panel_icon_ring,
        ),
        PanelColumn(
            AudioManager.STREAM_ALARM,
            R.id.volume_panel_column_alarm,
            R.id.volume_panel_fill_alarm,
            R.id.volume_panel_icon_alarm,
        ),
    )
    @Volatile private var panelSliderDragging = false
    private var panelTouchWindow: WeakReference<View>? = null
    private var panelTouchRoot: WeakReference<View>? = null
    private var panelTouchStream = -1
    private var panelTouchWatchdog: Runnable? = null

    override fun getTag() = TAG

    override fun onInit(module: XposedModule, param: PackageLoadedParam) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
        }
        moduleRef = module
        baseClassLoader = param.defaultClassLoader
        listOf(
            PREF_ENABLED,
            PREF_PRIORITY,
            PREF_NUMBER_STYLE,
            PREF_SMALL_OUTLINE,
            PREF_HIDE_STOCK,
            PREF_STOCK_LANDSCAPE,
            PREF_PANEL,
            PREF_PANEL_HOST,
            PREF_RINGER_OPTIONS,
        ).forEach { key ->
            ConfigManager.addChangeListener(key) { onConfigChanged() }
        }
        lastPanelHost = panelHost()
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
            hookVolumePanelInflater(module)
            hookClassLoaderDiscovery(module, param.defaultClassLoader)
            hookStockClassLoad(module, param.defaultClassLoader)
            log(module) { "hooked Application.onCreate" }
        }.onFailure {
            initialized = false
            logError(module, "hook failed: ${it.message}")
        }
        runCatching {
            hookPanelExpandedSize(module, param.defaultClassLoader)
            hookFocusBackgroundDrawable(module, param.defaultClassLoader)
            HookUtils.hookDynamicClassLoaders(
                module,
                ClassLoader.getSystemClassLoader(),
            ) { classLoader ->
                hookPanelExpandedSize(module, classLoader)
                hookFocusBackgroundDrawable(module, classLoader)
            }
        }.onFailure {
            logError(module, "panel expanded size hook setup failed: ${it.message}")
        }
        runCatching {
            HookUtils.hookDynamicClassLoaders(
                module,
                ClassLoader.getSystemClassLoader(),
            ) { classLoader -> hookDynamicIslandUi(module, classLoader) }
        }.onFailure {
            logError(module, "dynamic island hook setup failed: ${it.message}")
        }
        runCatching {
            hookDeviceNotificationIsland(module, param.defaultClassLoader)
        }.onFailure {
            logError(module, "device notification island hook failed: ${it.message}")
        }
    }

    /**
     * HyperIsland displays its volume island when the system volume controller
     * dispatches onShowRequested for an actual volume-change UI request. It does
     * not wait for the stock VolumePanelViewController.showH method, which can be
     * skipped in full-screen / embedded volume-panel scenarios.
     */
    private fun hookVolumeController(module: XposedModule, classLoader: ClassLoader) {
        runCatching {
            val controller = classLoader.loadClass("com.android.systemui.volume.VolumeDialogControllerImpl")
            val onVolumeChanged = controller.declaredMethods.firstOrNull { candidate ->
                candidate.name == "onVolumeChangedW" &&
                    candidate.parameterCount in 2..3 &&
                    candidate.parameterTypes.getOrNull(0) == Int::class.java &&
                    candidate.parameterTypes.getOrNull(1) == Int::class.java
            } ?: throw NoSuchMethodException("VolumeDialogControllerImpl.onVolumeChangedW")
            module.profiledHook("VolumeIslandHook", onVolumeChanged).intercept { chain ->
                val stream = chain.args.getOrNull(0) as? Int
                val flags = chain.args.getOrNull(1) as? Int
                if (stream == null || flags == null) return@intercept chain.proceed()
                val previous = officialVolumeShowRequest.get()
                val request = OfficialVolumeShowRequest(stream, flags)
                officialVolumeShowRequest.set(request)
                try {
                    chain.proceed()
                } finally {
                    if (previous == null) {
                        officialVolumeShowRequest.remove()
                    } else {
                        officialVolumeShowRequest.set(previous)
                    }
                }
            }
            val callbacksField = controller.getDeclaredField("mCallbacks")
            val callbacksType = callbacksField.type
            val onShowRequested = runCatching {
                callbacksType.getDeclaredMethod(
                    "onShowRequested",
                    Int::class.javaPrimitiveType,
                    Boolean::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                )
            }.getOrNull() ?: callbacksType.declaredMethods.firstOrNull { candidate ->
                candidate.name == "onShowRequested" &&
                    candidate.parameterCount == 3 &&
                    candidate.parameterTypes.getOrNull(0) == Int::class.java
            }
            if (onShowRequested == null) {
                throw NoSuchMethodException("callbacks.onShowRequested")
            }
            module.profiledHook("VolumeIslandHook", onShowRequested).intercept { chain ->
                val request = officialVolumeShowRequest.get()
                if (request != null &&
                    !request.handled &&
                    (request.flags and AudioManager.FLAG_SHOW_UI) != 0 &&
                    ConfigManager.getBoolean(PREF_ENABLED, false)
                ) {
                    val reason = chain.args.getOrNull(0) as? Int
                    if (reason == SHOW_REASON_VOLUME_CHANGED) {
                        request.handled = true
                        val stream = request.stream
                        mainHandler.post {
                            if (!ConfigManager.getBoolean(PREF_ENABLED, false)) return@post
                            val app = appContext ?: return@post
                            postAnimatedVolume(app, stream)
                        }
                    }
                }
                chain.proceed()
            }
            log(module) { "hooked VolumeDialogControllerImpl volume-show dispatch" }
        }.onFailure {
            logError(module, "volume controller show hook unavailable: ${it.message}")
        }
    }

    private fun hookVolumePanelInflater(module: XposedModule) {
        runCatching {
            val inflate = LayoutInflater::class.java.getMethod(
                "inflate",
                Int::class.javaPrimitiveType,
                ViewGroup::class.java,
                Boolean::class.javaPrimitiveType,
            )
            module.profiledHook("VolumeIslandHook", inflate).intercept { chain ->
                val result = chain.proceed()
                if (chain.args.getOrNull(0) == R.layout.focus_volume_island_panel) {
                    val root = result as? View
                    if (root != null && root.id == R.id.volume_panel_root) {
                        mainHandler.post {
                            runCatching { ensureEmbeddedNativeVolumePanel(root) }
                        }
                    }
                }
                result
            }
            log(module) { "hooked focus volume panel inflater" }
        }.onFailure {
            logError(module, "focus volume panel inflater hook failed: ${it.message}")
        }
    }

    private fun panelHost(): String = PANEL_HOST_ISLAND

    private fun islandPanelMode(): Boolean =
        ConfigManager.getBoolean(PREF_ENABLED, false) &&
            ConfigManager.getBoolean(PREF_PANEL, false) &&
            panelHost() != PANEL_HOST_SYSTEM

    private fun nativeVolumeWindowEnabled(): Boolean =
        ConfigManager.getBoolean(PREF_ENABLED, false) &&
            ConfigManager.getBoolean(PREF_PANEL, false) &&
            panelHost() == PANEL_HOST_SYSTEM

    private fun isStockPanelForcedVisible(): Boolean =
        panelHost() == PANEL_HOST_SYSTEM &&
            SystemClock.uptimeMillis() <= forceStockPanelVisibleUntil

    private fun isStockPanelDialogShowing(): Boolean {
        val controller = stockPanelController?.get() ?: return false
        val fields = stockFieldsFor(controller.javaClass) ?: return false
        val dialog = runCatching {
            val dialogController = fields.dialogController.get(controller) ?: return@runCatching null
            fields.dialog.get(dialogController) as? Dialog
        }.getOrNull() ?: return false
        return dialog.isShowing
    }


    private fun hookFocusBackgroundDrawable(module: XposedModule, classLoader: ClassLoader) {
        val backgroundClass = runCatching {
            classLoader.loadClass(DYNAMIC_ISLAND_BACKGROUND_CLASS)
        }.getOrNull() ?: return
        if (!hookedFocusBackgroundClasses.add(backgroundClass)) return
        val setDrawable = runCatching {
            backgroundClass.getDeclaredMethod("setDrawable", Drawable::class.java)
        }.getOrNull() ?: return
        runCatching {
            module.profiledHook("VolumeIslandHook", setDrawable).intercept { chain ->
                val result = chain.proceed()
                val background = chain.thisObject as? View
                if (background != null) {
                    val suppression = focusBackgroundSuppression
                    if (suppression != null && suppression.background.get() === background) {
                        val panelRoot = suppression.panelRoot.get()
                        if (islandPanelMode() && panelRoot != null &&
                            panelRoot.isShown && panelRoot.isAttachedToWindow
                        ) {
                            val current = readBackgroundDrawable(background)
                            if (current != null &&
                                current !== suppression.transparentDrawable
                            ) {
                                suppression.originalDrawable = current
                            }
                            if (current !== suppression.transparentDrawable) {
                                writeBackgroundDrawable(
                                    background,
                                    suppression.transparentDrawable,
                                )
                            }
                        }
                    }
                }
                result
            }
        }.onFailure {
            logError(module, "focus background hook failed: ${it.message}")
        }
    }

    private fun suppressFocusBackground(panelRoot: View) {
        if (!islandPanelMode()) {
            restoreFocusBackground()
            return
        }
        findDynamicIslandWindow(panelRoot)?.let { scheduleTimerCountdownTicker(it) }
        val background = findFocusBackgroundView(panelRoot) ?: return
        val current = readBackgroundDrawable(background)
        val existing = focusBackgroundSuppression
        if (existing == null || existing.background.get() !== background) {
            restoreFocusBackground()
            val marker = ColorDrawable(Color.TRANSPARENT)
            val suppression = FocusBackgroundSuppression(
                background = WeakReference(background),
                panelRoot = WeakReference(panelRoot),
                originalDrawable = current,
                transparentDrawable = marker,
            )
            focusBackgroundSuppression = suppression
            if (current !== marker) writeBackgroundDrawable(background, marker)
        } else {
            existing.panelRoot = WeakReference(panelRoot)
            existing.hiddenSince = 0L
            if (current != null && current !== existing.transparentDrawable) {
                existing.originalDrawable = current
            }
            if (current !== existing.transparentDrawable) {
                writeBackgroundDrawable(background, existing.transparentDrawable)
            }
        }
        if (!focusBackgroundCheckScheduled) {
            focusBackgroundCheckScheduled = true
            mainHandler.postDelayed(focusBackgroundCheck, 400L)
        }
    }

    private val focusBackgroundCheck = object : Runnable {
        override fun run() {
            val suppression = focusBackgroundSuppression
            if (suppression == null) {
                focusBackgroundCheckScheduled = false
                return
            }
            val background = suppression.background.get()
            if (background == null) {
                restoreFocusBackground()
                return
            }
            val panelRoot = suppression.panelRoot.get()
            val visible = panelRoot != null && panelRoot.isShown &&
                panelRoot.isAttachedToWindow
            if (!islandPanelMode() || !visible) {
                if (suppression.hiddenSince == 0L) {
                    suppression.hiddenSince = SystemClock.uptimeMillis()
                }
                if (!islandPanelMode() ||
                    SystemClock.uptimeMillis() - suppression.hiddenSince >=
                    FOCUS_BACKGROUND_HIDDEN_GRACE_MS
                ) {
                    restoreFocusBackground()
                    return
                }
            } else {
                suppression.hiddenSince = 0L
                val current = readBackgroundDrawable(background)
                if (current != null &&
                    current !== suppression.transparentDrawable
                ) {
                    suppression.originalDrawable = current
                }
                if (current !== suppression.transparentDrawable) {
                    writeBackgroundDrawable(background, suppression.transparentDrawable)
                }
            }
            mainHandler.postDelayed(this, 400L)
        }
    }

    private fun suppressFocusCardEffects(panelRoot: View) {
        if (!islandPanelMode()) {
            restoreFocusCardEffects()
            return
        }
        findDynamicIslandWindow(panelRoot)?.let { scheduleTimerCountdownTicker(it) }
        val lightBackground = findLightBackground(panelRoot)
        if (lightBackground == null) {
            restoreFocusCardEffects()
            return
        }
        val existing = focusEffectSuppression
        if (existing == null || existing.lightBackground.get() !== lightBackground) {
            restoreFocusCardEffects()
            focusEffectSuppression = FocusEffectSuppression(
                lightBackground = WeakReference(lightBackground),
                panelRoot = WeakReference(panelRoot),
                hiddenChildren = ArrayList(),
                hiddenBackgrounds = ArrayList(),
            )
        } else {
            existing.panelRoot = WeakReference(panelRoot)
            existing.hiddenSince = 0L
        }
        val suppression = focusEffectSuppression ?: return
        hideLightBackgroundEffects(lightBackground, suppression)
        hideExpandedBackgrounds(panelRoot, suppression)
        if (!focusEffectCheckScheduled) {
            focusEffectCheckScheduled = true
            mainHandler.postDelayed(focusEffectCheck, 400L)
        }
    }

    private fun findLightBackground(root: View): View? {
        var current: View? = root
        while (current != null) {
            if (current.javaClass.name == LIGHT_BG_VIEW_CLASS) return current
            current = current.parent as? View
        }
        return null
    }

    private fun hideLightBackgroundEffects(
        lightBackground: View,
        suppression: FocusEffectSuppression,
    ) {
        if (lightBackground !is ViewGroup) return
        val count = min(2, lightBackground.childCount)
        for (index in 0 until count) {
            val child = lightBackground.getChildAt(index) ?: continue
            if (child !is TextView) continue
            if (child.visibility == View.VISIBLE) {
                if (suppression.hiddenChildren.none { it.view.get() === child }) {
                    suppression.hiddenChildren += HiddenEffectChild(
                        WeakReference(child),
                        child.visibility,
                    )
                }
                child.visibility = View.INVISIBLE
            }
        }
    }

    private val focusEffectCheck = object : Runnable {
        override fun run() {
            val suppression = focusEffectSuppression
            if (suppression == null) {
                focusEffectCheckScheduled = false
                return
            }
            val lightBackground = suppression.lightBackground.get()
            if (lightBackground == null) {
                restoreFocusCardEffects()
                return
            }
            val panelRoot = suppression.panelRoot.get()
            val visible = panelRoot != null && panelRoot.isShown &&
                panelRoot.isAttachedToWindow
            if (!islandPanelMode() || !visible) {
                if (suppression.hiddenSince == 0L) {
                    suppression.hiddenSince = SystemClock.uptimeMillis()
                }
                if (!islandPanelMode() ||
                    SystemClock.uptimeMillis() - suppression.hiddenSince >=
                    FOCUS_BACKGROUND_HIDDEN_GRACE_MS
                ) {
                    restoreFocusCardEffects()
                    return
                }
            } else {
                suppression.hiddenSince = 0L
                hideLightBackgroundEffects(lightBackground, suppression)
                panelRoot?.let { hideExpandedBackgrounds(it, suppression) }
            }
            mainHandler.postDelayed(this, 400L)
        }
    }

    private fun hideExpandedBackgrounds(
        panelRoot: View,
        suppression: FocusEffectSuppression,
    ) {
        // The focus card can have several nested wrappers between the custom
        // RemoteViews and the island background. Clear their backgrounds while the
        // volume panel is the only visible layer; the panel card itself is below
        // panelRoot and stays untouched.
        var current = panelRoot.parent as? View
        while (current != null) {
            val background = current.background
            if (background != null) {
                if (suppression.hiddenBackgrounds.none { it.view.get() === current }) {
                    suppression.hiddenBackgrounds += HiddenBackground(
                        WeakReference(current),
                        background,
                    )
                }
                current.background = null
            }
            if (current.javaClass.name == DYNAMIC_ISLAND_BACKGROUND_CLASS) break
            current = current.parent as? View
        }
    }

    private fun findAncestorByClass(root: View, className: String): View? {
        var current: View? = root
        while (current != null) {
            if (current.javaClass.name == className) return current
            current = current.parent as? View
        }
        return null
    }

    private fun restoreFocusCardEffects() {
        focusEffectCheckScheduled = false
        mainHandler.removeCallbacks(focusEffectCheck)
        val suppression = focusEffectSuppression ?: return
        focusEffectSuppression = null
        for (childState in suppression.hiddenChildren) {
            val child = childState.view.get() ?: continue
            if (child.visibility == View.INVISIBLE) {
                child.visibility = childState.originalVisibility
            }
        }
        for (backgroundState in suppression.hiddenBackgrounds) {
            val view = backgroundState.view.get() ?: continue
            if (view.background == null) {
                view.background = backgroundState.original
            }
        }
    }

    private fun restoreFocusBackground() {
        focusBackgroundCheckScheduled = false
        mainHandler.removeCallbacks(focusBackgroundCheck)
        val suppression = focusBackgroundSuppression ?: return
        focusBackgroundSuppression = null
        val background = suppression.background.get() ?: return
        val current = readBackgroundDrawable(background)
        if (current === suppression.transparentDrawable) {
            writeBackgroundDrawable(background, suppression.originalDrawable)
        }
    }

    private fun findFocusBackgroundView(root: View): View? {
        var current: View? = root
        while (current != null) {
            if (current.javaClass.name == DYNAMIC_ISLAND_BACKGROUND_CLASS ||
                current.javaClass.simpleName == "DynamicIslandBackgroundView"
            ) {
                return current
            }
            current = current.parent as? View
        }
        return null
    }

    private fun backgroundDrawableField(view: View): Field? {
        val type = view.javaClass
        backgroundDrawableFields[type]?.let { return it }
        var current: Class<*>? = type
        while (current != null) {
            val field = runCatching {
                current.getDeclaredField("drawable").apply { isAccessible = true }
            }.getOrNull()
            if (field != null) {
                backgroundDrawableFields[type] = field
                return field
            }
            current = current.superclass
        }
        return null
    }

    private fun readBackgroundDrawable(view: View): Drawable? = runCatching {
        backgroundDrawableField(view)?.get(view) as? Drawable
    }.getOrNull()

    private fun writeBackgroundDrawable(view: View, drawable: Drawable?) {
        runCatching {
            backgroundDrawableField(view)?.set(view, drawable)
            view.invalidate()
        }
    }

    private fun hookPanelExpandedSize(module: XposedModule, classLoader: ClassLoader) {
        val base = runCatching {
            classLoader.loadClass(DYNAMIC_ISLAND_BASE_CONTENT_CLASS)
        }.getOrNull() ?: return
        if (!hookedExpandedSizeClasses.add(base)) return
        val updateExpandedSize = base.declaredMethods.firstOrNull { method ->
            method.name == "updateExpandedSize" &&
                method.parameterCount == 3 &&
                method.parameterTypes.getOrNull(0) == Int::class.javaPrimitiveType &&
                method.parameterTypes.getOrNull(1) == Int::class.javaPrimitiveType
        } ?: return
        runCatching {
            module.profiledHook("VolumeIslandHook", updateExpandedSize).intercept { chain ->
                val owner = chain.thisObject as? View
                val data = chain.args.getOrNull(2)
                val panelRoot = runCatching { findVolumePanelRoot(owner, data) }.getOrNull()
                if (panelRoot != null) {
                    runCatching { suppressFocusBackground(panelRoot) }
                    runCatching { suppressFocusCardEffects(panelRoot) }
                    runCatching { ensureEmbeddedNativeVolumePanel(panelRoot) }
                } else if (!islandPanelMode()) {
                    runCatching { restoreFocusBackground() }
                    runCatching { restoreFocusCardEffects() }
                }
                val panelHeight = panelRoot?.let {
                    runCatching { expandedPanelHeight(it) }.getOrNull()
                }
                val panelWidth = panelRoot?.let {
                    runCatching { expandedPanelWidth(it) }.getOrNull()
                }
                if (panelHeight != null && chain.args.size > 1) {
                    runCatching { chain.args[1] = panelHeight }
                }
                if (panelWidth != null && chain.args.isNotEmpty()) {
                    runCatching { chain.args[0] = panelWidth }
                }
                val result = chain.proceed()
                if (panelHeight != null && owner != null) {
                    // FocusNotifPreHandler derives the focus card height from the
                    // notification view, not the expand RemoteViews. Keep the expanded
                    // focus card in sync with the 344dp/208dp panel we inflated.
                    runCatching {
                        owner.javaClass
                            .getMethod("setExpandedViewHeight", Int::class.javaPrimitiveType)
                            .invoke(owner, panelHeight)
                    }
                    panelRoot?.let { root ->
                        runCatching {
                            root.layoutParams?.let { params ->
                                if (params.height != panelHeight) {
                                    params.height = panelHeight
                                    root.layoutParams = params
                                    root.requestLayout()
                                }
                            }
                        }
                    }
                }
                if (panelWidth != null && owner != null) {
                    val actualWidth = runCatching {
                        owner.javaClass
                            .getMethod("getExpandedViewWidth")
                            .invoke(owner) as? Int
                    }.getOrNull()
                    if (actualWidth != panelWidth) {
                        runCatching { forceExpandedWidth(owner, data, panelWidth) }
                    }
                }
                result
            }
        }.onFailure {
            logError(module, "panel expanded size hook failed: ${it.message}")
        }
    }

    private fun findVolumePanelRoot(owner: View?, data: Any?): View? {
        val roots = ArrayList<View>()
        data?.let { value ->
            reflectedView(value, "getView")?.let(roots::add)
            reflectedView(value, "getFakeView")?.let(roots::add)
        }
        owner?.let { view ->
            reflectedView(view, "getExpandedView")?.let(roots::add)
            reflectedView(view, "getFakeExpandedView")?.let(roots::add)
        }
        for (root in roots) {
            findVolumePanelRootIn(root)?.let { return it }
        }
        return owner?.let(::findVolumePanelRootIn)
    }

    private fun reflectedView(value: Any, getter: String): View? = runCatching {
        value.javaClass.getMethod(getter).invoke(value) as? View
    }.getOrNull()

    private fun findVolumePanelRootIn(view: View, depth: Int = 0): View? {
        if (depth > 12) return null
        if (view.id == R.id.volume_panel_root &&
            view.findViewById<View>(R.id.volume_panel_columns) != null
        ) {
            return view
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                findVolumePanelRootIn(view.getChildAt(index), depth + 1)?.let { return it }
            }
        }
        return null
    }

    private fun expandedPanelHeight(panelRoot: View): Int {
        val ringerOptions = ConfigManager.getBoolean(PREF_RINGER_OPTIONS, true)
        val heightDp = if (!embeddedVolumePanelCreationFailed) {
            // HyperIsland's embedded native system panel is the 328x403dp
            // control-center presentation.
            403f
        } else if (ringerOptions) {
            344f
        } else {
            208f
        }
        return (heightDp * panelRoot.resources.displayMetrics.density).roundToInt()
    }

    private fun expandedPanelWidth(panelRoot: View): Int {
        val widthDp = if (!embeddedVolumePanelCreationFailed) {
            328f
        } else {
            VOLUME_PANEL_WIDTH_DP
        }
        return (widthDp * panelRoot.resources.displayMetrics.density).roundToInt()
    }

    private fun forceExpandedWidth(owner: View, data: Any?, width: Int) {
        runCatching {
            owner.javaClass
                .getMethod("setExpandedViewWidth", Int::class.javaPrimitiveType)
                .invoke(owner, width)
        }
        val screenWidth = owner.resources.displayMetrics.widthPixels
        val margin = ((screenWidth - width) / 2).coerceAtLeast(0)
        runCatching {
            owner.javaClass
                .getMethod(
                    "setExpandedViewMarginHorizontal",
                    Int::class.javaPrimitiveType,
                )
                .invoke(owner, margin)
        }
        for (getter in listOf("getView", "getFakeView")) {
            val target = reflectedView(data ?: return, getter) ?: continue
            runCatching {
                val params = target.layoutParams ?: return@runCatching
                params.width = width
                target.layoutParams = params
            }
        }
        runCatching { owner.requestLayout() }
    }

    private fun findHostFieldValue(host: Any?, name: String): Any? {
        if (host == null) return null
        var type: Class<*>? = host.javaClass
        while (type != null) {
            val field = runCatching {
                type.getDeclaredField(name).apply { isAccessible = true }
            }.getOrNull()
            if (field != null) return runCatching { field.get(host) }.getOrNull()
            type = type.superclass
        }
        return null
    }

    private fun pointInView(view: View, rawX: Float, rawY: Float): Boolean {
        val rect = android.graphics.Rect()
        return view.getGlobalVisibleRect(rect) && rect.contains(rawX.toInt(), rawY.toInt())
    }

    private fun dispatchNativeTouch(target: View, event: MotionEvent) {
        runCatching {
            val location = IntArray(2)
            target.getLocationOnScreen(location)
            val copy = MotionEvent.obtain(event)
            try {
                copy.setLocation(event.rawX - location[0], event.rawY - location[1])
                target.dispatchTouchEvent(copy)
            } finally {
                copy.recycle()
            }
        }
    }

    private fun setCustomVolumePanelFallback(panelRoot: View) {
        val host = panelRoot.findViewById<View>(R.id.volume_panel_native_host)
        host?.visibility = View.GONE
        panelRoot.findViewById<View>(R.id.volume_panel_card)?.visibility = View.VISIBLE
    }

    private fun ensureEmbeddedNativeVolumePanel(panelRoot: View) {
        if (!ConfigManager.getBoolean(PREF_ENABLED, false)) return
        if (!ConfigManager.getBoolean(PREF_PANEL, false)) return
        if (embeddedVolumePanelCreationFailed) {
            setCustomVolumePanelFallback(panelRoot)
            return
        }
        val host = panelRoot.findViewById<ViewGroup>(R.id.volume_panel_native_host) ?: return
        if (embeddedVolumeController == null) {
            val stock = stockPanelController?.get()
            if (stock == null) {
                if (embeddedVolumePanelAttachRetries < 12) {
                    embeddedVolumePanelAttachRetries++
                    mainHandler.postDelayed(
                        { ensureEmbeddedNativeVolumePanel(panelRoot) },
                        150L,
                    )
                } else {
                    embeddedVolumePanelCreationFailed = true
                    setCustomVolumePanelFallback(panelRoot)
                }
                return
            }
            embeddedVolumePanelAttachRetries = 0
            val contexts = listOf(
                findHostFieldValue(stock, "mContext") as? Context,
                findHostFieldValue(stock, "mSystemUIContext") as? Context,
            )
            val volumeController = findHostFieldValue(stock, "mController")
            val statusBar = findHostFieldValue(stock, "mStatusBarStateController")
            val constructor = stock.javaClass.declaredConstructors.firstOrNull { it.parameterCount == 4 }
            if (contexts.any { it == null } || volumeController == null ||
                statusBar == null || constructor == null
            ) {
                embeddedVolumePanelCreationFailed = true
                setCustomVolumePanelFallback(panelRoot)
                return
            }
            constructor.isAccessible = true
            val args = arrayOf<Any?>(contexts[0], contexts[1], volumeController, statusBar)
            if (constructor.parameterTypes.indices.any { !constructor.parameterTypes[it].isInstance(args[it]) }) {
                embeddedVolumePanelCreationFailed = true
                setCustomVolumePanelFallback(panelRoot)
                return
            }
            creatingEmbeddedVolumeController = true
            val controller = try {
                constructor.newInstance(*args)
            } catch (error: Throwable) {
                embeddedVolumePanelCreationFailed = true
                moduleRef?.let { logError(it, "embedded volume controller failed: ${error.message}") }
                null
            } finally {
                creatingEmbeddedVolumeController = false
            }
            if (controller == null) {
                setCustomVolumePanelFallback(panelRoot)
                return
            }
            val initialized = runCatching {
                controller.javaClass.getMethod("setControlCenterPanel", Boolean::class.javaPrimitiveType)
                    .invoke(controller, true)
                controller.javaClass.getMethod("initController", Boolean::class.javaPrimitiveType)
                    .invoke(controller, false)
                true
            }.getOrElse { error ->
                embeddedVolumePanelCreationFailed = true
                moduleRef?.let { logError(it, "embedded volume controller init failed: ${error.message}") }
                false
            }
            if (!initialized) {
                setCustomVolumePanelFallback(panelRoot)
                return
            }
            embeddedVolumeController = controller
        }
        val controller = embeddedVolumeController ?: return
        val nativeView = findHostFieldValue(controller, "mVolumePanelView") as? View
            ?: findHostFieldValue(controller, "mVolumeView") as? View
        if (nativeView == null) {
            embeddedVolumePanelCreationFailed = true
            setCustomVolumePanelFallback(panelRoot)
            return
        }
        if (nativeView.parent !== host) {
            (nativeView.parent as? ViewGroup)?.removeView(nativeView)
            host.removeAllViews()
            host.addView(
                nativeView,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                ),
            )
        }
        host.visibility = View.VISIBLE
        embeddedVolumePanelHost = WeakReference(host)
        embeddedVolumePanelView = WeakReference(nativeView)
        if (!host.isAttachedToWindow) {
            host.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(view: View) {
                    view.removeOnAttachStateChangeListener(this)
                    mainHandler.post { ensureEmbeddedNativeVolumePanel(panelRoot) }
                }

                override fun onViewDetachedFromWindow(view: View) = Unit
            })
            return
        }
        applyEmbeddedRingerOptions(controller)
        val showOk = if (embeddedVolumePanelShownHost?.get() !== host) {
            embeddedVolumePanelShownHost = WeakReference(host)
            showEmbeddedNativeVolumePanel(controller)
        } else {
            true
        }
        if (showOk) {
            panelRoot.findViewById<View>(R.id.volume_panel_card)?.visibility = View.GONE
        } else {
            embeddedVolumePanelCreationFailed = true
            setCustomVolumePanelFallback(panelRoot)
        }
    }

    private fun applyEmbeddedRingerOptions(controller: Any) {
        if (ConfigManager.getBoolean(PREF_RINGER_OPTIONS, true)) return
        runCatching {
            val ringerLayout = controller.javaClass
                .getMethod("getVolumeRingerModeLayout")
                .invoke(controller) as? View
            ringerLayout?.visibility = View.GONE
        }
    }

    private fun showEmbeddedNativeVolumePanel(controller: Any): Boolean {
        // Match HyperIsland's embedded system-style path: update the native
        // controller's expanded state, then start the MiuiVolumeDialogView's own
        // show transition. Do not call VolumePanelViewController.showH(), which
        // would start the standalone volume window lifecycle.
        val expanded = runCatching {
            controller.javaClass.getMethod(
                "updateExpandedH",
                Boolean::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType,
            ).invoke(controller, true, true, true)
            true
        }.getOrElse { error ->
            moduleRef?.let {
                logError(it, "embedded volume panel update failed: ${error.message}")
            }
            false
        }
        if (!expanded) return false
        val content = runCatching {
            controller.javaClass.getMethod("getVolumeContent")
                .invoke(controller) as? View
        }.getOrNull()
        if (content == null) {
            moduleRef?.let { logError(it, "embedded volume panel content unavailable") }
            return false
        }
        val showOk = runCatching {
            content.javaClass.getMethod("showH", Runnable::class.java).invoke(content, null)
        }.isSuccess
        if (!showOk) {
            moduleRef?.let { logError(it, "embedded volume panel content show failed") }
        }
        return showOk
    }

    private fun hookDynamicIslandUi(module: XposedModule, classLoader: ClassLoader) {
        runCatching {
            val windowClass = classLoader.loadClass(DYNAMIC_ISLAND_WINDOW_CLASS)
            if (hookedIslandWindows.add(windowClass)) {
                val dispatch = windowClass.getMethod("dispatchTouchEvent", MotionEvent::class.java)
                module.profiledHook("VolumeIslandHook", dispatch).intercept { chain ->
                    val event = chain.args.getOrNull(0) as? MotionEvent
                    val window = chain.thisObject as? View
                    if (event != null && window != null && handleIslandTouch(window, event)) {
                        true
                    } else {
                        chain.proceed()
                    }
                }
            }
        }

        runCatching {
            val contentClass = classLoader.loadClass(DYNAMIC_ISLAND_CONTENT_CLASS)
            if (hookedIslandContents.add(contentClass)) {
                val updateNames = setOf(
                    "setCurrentIslandData",
                    "onAttachedToWindow",
                    "showIslandLayout",
                    "updateBigIslandView",
                    "updateBigIslandViewWidth",
                )
                contentClass.declaredMethods
                    .filter { it.name in updateNames }
                    .forEach { method ->
                        module.profiledHook("VolumeIslandHook", method).intercept { chain ->
                            val result = chain.proceed()
                            val content = chain.thisObject as? View
                            if (content != null) {
                                runCatching {
                                    val bigIsland = content.javaClass
                                        .getMethod("getBigIslandView")
                                        .invoke(content) as? View
                                    if (bigIsland != null) applyTwoContainer(bigIsland)
                                }
                                content.post {
                                    runCatching {
                                        val bigIsland = content.javaClass
                                            .getMethod("getBigIslandView")
                                            .invoke(content) as? View
                                        if (bigIsland != null) applyTwoContainer(bigIsland)
                                    }
                                }
                            }
                            result
                        }
                    }
            }
        }

        runCatching {
            val holderClass = classLoader.loadClass(IMAGE_TEXT_HOLDER_CLASS)
            if (hookedIslandHolders.add(holderClass)) {
                holderClass.declaredMethods
                    .filter { method ->
                        (method.name == "bind" || method.name == "updatePartial") &&
                            method.parameterCount == 2
                    }
                    .forEach { method ->
                        module.profiledHook("VolumeIslandHook", method).intercept { chain ->
                            val result = chain.proceed()
                            chain.thisObject?.let { applyTwoContainerToHolder(it) }
                            result
                        }
                    }
            }
        }
    }

    private fun applyTwoContainerToHolder(holder: Any) {
        val root = holderView(holder) ?: return
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { runCatching { applyTwoContainer(root) } }
        } else {
            runCatching { applyTwoContainer(root) }
        }
    }

    private fun holderView(holder: Any): View? {
        var type: Class<*>? = holder.javaClass
        while (type != null) {
            val method = runCatching { type.getDeclaredMethod("getView") }.getOrNull()
            if (method != null) {
                val view = runCatching {
                    method.isAccessible = true
                    method.invoke(holder) as? View
                }.getOrNull()
                if (view != null) return view
            }
            type = type.superclass
        }
        return null
    }

    private fun applyTwoContainer(root: View) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            mainHandler.post { runCatching { applyTwoContainer(root) } }
            return
        }
        val enabled = ConfigManager.getBoolean(PREF_ENABLED, false)
        val clones = ArrayList<View>()
        collectTaggedViews(root, R.id.volume_island_dnd_clone, clones)
        for (clone in clones) {
            val original = clone.getTag(R.id.volume_island_dnd_original) as? View
            if (enabled && original?.let(::findDndMarker) != null) {
                updateDndCloneIcon(clone)
                continue
            }
            restoreDndClone(clone, original)
        }
        if (!enabled) return
        val markers = ArrayList<TextView>()
        collectMarkerTextViews(root, markers)
        for (marker in markers) {
            findBigIslandAncestor(marker)?.let {
                volumeIslandArea = WeakReference(it)
            }
            runCatching { installDndContainer(marker) }
        }
    }

    private fun installDndContainer(marker: TextView) {
        val markerValue = marker.text ?: return
        if (!markerValue.contains(VOLUME_ISLAND_MARKER)) return
        val area = findLeftIslandArea(marker) as? ViewGroup ?: return
        val moduleRoot = directChildContaining(area, marker) as? ViewGroup ?: return
        val textHost = directChildContaining(moduleRoot, marker) ?: return
        val textId = textHost.id
        if (textId == View.NO_ID) return
        val iconContainer = findDndIconContainer(moduleRoot, textHost) ?: return
        val existing = findTaggedView(moduleRoot, R.id.volume_island_dnd_clone)
        if (existing != null) {
            existing.id = textId
            existing.setTag(R.id.volume_island_dnd_original, textHost)
            existing.setTag(R.id.volume_island_ringer_container, iconContainer)
            if (textHost.parent === moduleRoot) moduleRoot.removeView(textHost)
            updateDndCloneIcon(existing)
            moduleRoot.requestLayout()
            return
        }
        val clone = cloneViewHierarchy(iconContainer) ?: return
        val layoutParams = copyLayoutParams(textHost.layoutParams) ?: return
        clone.id = textId
        clone.layoutParams = layoutParams
        clone.visibility = View.VISIBLE
        val density = moduleRoot.resources.displayMetrics.density
        val gap = (VOLUME_DND_GAP_DP * density).roundToInt()
        val rightInset = (VOLUME_DND_RIGHT_INSET_DP * density).roundToInt()
        clone.setPaddingRelative(
            clone.paddingStart + gap,
            clone.paddingTop,
            clone.paddingEnd + rightInset,
            clone.paddingBottom,
        )
        // Keep the second icon inside the left-area boundary so it cannot
        // spill into the camera cutout when the island width is constrained.
        (clone as? ViewGroup)?.let { group ->
            group.clipChildren = true
            group.clipToPadding = true
        }
        clone.setTag(R.id.volume_island_dnd_clone, true)
        clone.setTag(R.id.volume_island_dnd_original, textHost)
        clone.setTag(R.id.volume_island_ringer_container, iconContainer)
        updateDndCloneIcon(clone)
        val index = moduleRoot.indexOfChild(textHost)
        if (index < 0) return
        moduleRoot.addView(clone, index, clone.layoutParams)
        moduleRoot.removeView(textHost)
        moduleRoot.requestLayout()
        moduleRoot.invalidate()
        requestBigIslandWidthUpdate(moduleRoot)
    }

    private fun restoreDndClone(clone: View, original: View?) {
        val parent = clone.parent as? ViewGroup ?: return
        val index = parent.indexOfChild(clone)
        val cloneParams = clone.layoutParams
        val originalParams = original?.layoutParams
        if (cloneParams is ViewGroup.MarginLayoutParams &&
            originalParams is ViewGroup.MarginLayoutParams
        ) {
            originalParams.marginStart = cloneParams.marginStart
            original?.layoutParams = originalParams
        }
        parent.removeView(clone)
        if (original != null && original.parent == null) {
            parent.addView(original, index.coerceAtLeast(0), original.layoutParams)
        }
        clearDndTags(clone)
        parent.requestLayout()
    }

    private fun refreshDndContainerIcons(root: View) {
        val clones = ArrayList<View>()
        collectTaggedViews(root, R.id.volume_island_dnd_clone, clones)
        for (clone in clones) {
            val original = clone.getTag(R.id.volume_island_dnd_original) as? View
            if (original?.let(::findDndMarker) != null) {
                updateDndCloneIcon(clone)
            }
        }
    }

    private fun findDndMarker(root: View): TextView? {
        val markers = ArrayList<TextView>()
        collectMarkerTextViews(root, markers)
        return markers.firstOrNull()
    }

    private fun directChildContaining(parent: ViewGroup, descendant: View): View? {
        var current: View? = descendant
        while (current != null && current.parent !== parent) {
            current = current.parent as? View
        }
        return current
    }

    private fun findDndIconContainer(moduleRoot: ViewGroup, textHost: View): View? {
        for (index in 0 until moduleRoot.childCount) {
            val child = moduleRoot.getChildAt(index)
            if (child === textHost) continue
            if (child.getTag(R.id.volume_island_dnd_clone) != null) continue
            if (findFirstImageView(child) != null) return child
        }
        return null
    }

    private fun findFirstImageView(root: View): ImageView? {
        val images = ArrayList<ImageView>()
        collectImageViews(root, images)
        return images.firstOrNull()
    }

    private fun updateDndCloneIcon(container: View) {
        val app = appContext ?: return
        val module = app.moduleContext()
        val notificationManager = app.getSystemService(NotificationManager::class.java)
        val filter = runCatching { notificationManager?.currentInterruptionFilter }
            .getOrNull() ?: 0
        val dnd = miuiDndMode(app)
            ?: (filter != 0 && filter != NotificationManager.INTERRUPTION_FILTER_ALL)
        val sourceContainer = container.getTag(R.id.volume_island_ringer_container) as? View
        sourceContainer?.let(::resizeVolumeIcon)
        resizeVolumeIcon(container)
        if (sourceContainer != null) syncVolumeIconMargin(sourceContainer, container)
        val sourceImages = ArrayList<ImageView>()
        if (sourceContainer != null) collectImageViews(sourceContainer, sourceImages)
        val targetImages = ArrayList<ImageView>()
        collectImageViews(container, targetImages)
        val activeSource = sourceImages
            .filter { image -> image.visibility == View.VISIBLE && image.drawable != null }
            .maxByOrNull { image ->
                val width = image.drawable?.intrinsicWidth?.coerceAtLeast(0) ?: 0
                val height = image.drawable?.intrinsicHeight?.coerceAtLeast(0) ?: 0
                width * height
            }
        val activeIndex = activeSource?.let { sourceImages.indexOf(it) } ?: 0
        val target = targetImages.getOrNull(activeIndex)
            ?: targetImages.firstOrNull()
            ?: return
        val systemDrawable = if (dnd) {
            dndOnDrawableRef ?: systemPluginDrawable(
                "lottie_disturb_mode_on",
                "miui_statusbar_dnd_mode_on",
            )?.also { dndOnDrawableRef = it }
        } else {
            dndOffDrawableRef ?: systemPluginDrawable(
                "lottie_disturb_mode_off",
                "miui_statusbar_dnd_mode_off",
            )?.also { dndOffDrawableRef = it }
        }
        val drawable = systemDrawable ?: run {
            if (dnd) {
                dndOnFallbackDrawableRef ?: module.getDrawable(
                    R.drawable.ic_volume_island_native_dnd,
                )?.also { dndOnFallbackDrawableRef = it }
            } else {
                dndOffFallbackDrawableRef ?: module.getDrawable(
                    R.drawable.ic_volume_island_native_dnd_off,
                )?.also { dndOffFallbackDrawableRef = it }
            }
        } ?: return
        if (target.drawable !== drawable) {
            if (systemDrawable != null) {
                target.imageTintList = null
                target.colorFilter = null
                target.imageAlpha = 255
            } else if (activeSource != null) {
                target.imageTintList = activeSource.imageTintList
                target.colorFilter = activeSource.colorFilter
                target.imageAlpha = activeSource.imageAlpha
            }
            target.setImageDrawable(drawable)
            target.invalidate()
        }
    }

    private fun systemPluginContext(): Context? {
        systemPluginContextRef?.let { return it }
        val app = appContext ?: return null
        return runCatching {
            app.createPackageContext("miui.systemui.plugin", 0)
        }.getOrNull()?.also { systemPluginContextRef = it }
    }

    private fun pluginDrawableId(context: Context, vararg names: String): Int {
        val resources = context.resources
        val packageName = context.packageName
        for (name in names) {
            val id = runCatching {
                resources.getIdentifier(name, "drawable", packageName)
            }.getOrNull() ?: 0
            if (id != 0) return id
        }
        return 0
    }

    private fun systemPluginIcon(fallbackRes: Int, vararg names: String): Icon {
        val context = systemPluginContext()
        if (context != null) {
            val id = pluginDrawableId(context, *names)
            if (id != 0) {
                runCatching { Icon.createWithResource(context, id) }.getOrNull()?.let { return it }
            }
        }
        return Icon.createWithResource(MODULE_PACKAGE, fallbackRes)
    }

    private fun systemPluginDrawable(vararg names: String): Drawable? {
        val context = systemPluginContext() ?: return null
        val id = pluginDrawableId(context, *names)
        if (id == 0) return null
        return runCatching { context.getDrawable(id) }.getOrNull()
    }

    private fun readModeStates(context: Context): Pair<Boolean, Boolean>? {
        val audioManager = context.getSystemService(AudioManager::class.java)
        val notificationManager = context.getSystemService(NotificationManager::class.java)
        val filter = runCatching {
            notificationManager?.currentInterruptionFilter
        }.getOrNull() ?: 0
        val silent = miuiSilentMode(context)
            ?: audioManager?.let { it.ringerMode != AudioManager.RINGER_MODE_NORMAL }
            ?: return null
        val dnd = miuiDndMode(context)
            ?: (filter != 0 && filter != NotificationManager.INTERRUPTION_FILTER_ALL)
        return silent to dnd
    }

    private fun syncModeFeedbackBaseline(context: Context) {
        val states = readModeStates(context) ?: return
        lastKnownSilentMode = states.first
        lastKnownDndMode = states.second
    }

    private fun updateModeFeedback(context: Context, silent: Boolean, dnd: Boolean) {
        val previousSilent = lastKnownSilentMode
        val previousDnd = lastKnownDndMode
        lastKnownSilentMode = silent
        lastKnownDndMode = dnd
        if (previousSilent == null || previousDnd == null) return
        val silentChanged = previousSilent != silent
        val dndChanged = previousDnd != dnd
        if (!silentChanged && !dndChanged) return
        val feedback = if (silentChanged) {
            ModeFeedback(
                text = systemPluginString(
                    context,
                    if (silent) R.string.volume_island_silent_on else R.string.volume_island_silent_off,
                    if (silent) "miui_silent_mode_on" else "miui_silent_mode_off",
                ),
                color = systemPluginColor(
                    context,
                    if (silent) "miui_dnd_or_silent_mode_on_color" else "miui_dnd_or_silent_mode_off_color",
                    if (silent) "#FA382E" else "#B3FFFFFF",
                ),
            )
        } else {
            ModeFeedback(
                text = systemPluginString(
                    context,
                    if (dnd) R.string.volume_island_dnd_on else R.string.volume_island_dnd_off,
                    if (dnd) "miui_dnd_mode_on" else "miui_dnd_mode_off",
                ),
                color = systemPluginColor(
                    context,
                    if (dnd) "miui_dnd_mode_on_color" else "miui_dnd_or_silent_mode_off_color",
                    if (dnd) "#8370FF" else "#B3FFFFFF",
                ),
            )
        }
        setModeFeedback(feedback)
    }

    private fun setModeFeedback(feedback: ModeFeedback) {
        stopBarAnimation()
        modeFeedback = feedback
        val token = ++modeFeedbackToken
        mainHandler.postDelayed({
            if (modeFeedbackToken != token) return@postDelayed
            modeFeedback = null
            val app = appContext ?: return@postDelayed
            if (!ConfigManager.getBoolean(PREF_ENABLED, false)) return@postDelayed
            val age = SystemClock.uptimeMillis() - lastShownAt
            if (lastShownAt > 0L && age <= ISLAND_TIMEOUT_SECONDS * 1_000L + 1_000L) {
                val stream = lastStreamType.takeIf { it in 0..12 }
                    ?: AudioManager.STREAM_MUSIC
                postVolume(app, stream, forceRefresh = true)
            }
        }, MODE_FEEDBACK_DURATION_MS)
    }

    private fun clearModeFeedback() {
        modeFeedbackToken++
        modeFeedback = null
    }

    private fun systemPluginString(context: Context, fallbackRes: Int, name: String): String {
        val fallback = runCatching {
            context.moduleContext().getString(fallbackRes)
        }.getOrNull() ?: ""
        val plugin = systemPluginContext() ?: return fallback
        val id = plugin.resources.getIdentifier(name, "string", plugin.packageName)
        if (id == 0) return fallback
        return runCatching { plugin.resources.getString(id) }.getOrNull() ?: fallback
    }

    private fun systemPluginColor(context: Context, name: String, fallback: String): String {
        val plugin = systemPluginContext() ?: return fallback
        val id = plugin.resources.getIdentifier(name, "color", plugin.packageName)
        if (id == 0) return fallback
        val color = runCatching { plugin.getColor(id) }.getOrNull() ?: return fallback
        return String.format("#%08X", color)
    }

    private fun pluginLoader(context: Context): ClassLoader? {
        pluginClassLoader?.let { return it }
        val loader = runCatching {
            context.createPackageContext("miui.systemui.plugin", 0).classLoader
        }.getOrNull() ?: return null
        pluginClassLoader = loader
        return loader
    }

    private fun soundModeClass(): Class<*>? {
        return runCatching { Class.forName("android.provider.MiuiSettings\$SoundMode") }.getOrNull()
    }

    private fun miuiSilentMode(context: Context): Boolean? {
        return runCatching {
            val type = soundModeClass() ?: return null
            val method = type.getMethod("isSilenceModeOn", Context::class.java)
            method.invoke(null, context) as? Boolean
        }.getOrNull()
    }

    private fun setMiuiSilentMode(context: Context, silent: Boolean): Boolean {
        return runCatching {
            val type = soundModeClass() ?: return false
            val method = type.getMethod(
                "setSilenceModeOn",
                Context::class.java,
                Boolean::class.javaPrimitiveType,
            )
            method.invoke(null, context, silent)
            true
        }.getOrDefault(false)
    }

    private fun miuiDndMode(context: Context): Boolean? {
        return runCatching {
            val type = soundModeClass() ?: return null
            val method = type.getMethod("isZenModeOn", Context::class.java)
            method.invoke(null, context) as? Boolean
        }.getOrNull()
    }

    private fun setMiuiDndMode(context: Context, enabled: Boolean): Boolean {
        return runCatching {
            val type = soundModeClass() ?: return false
            val method = type.getMethod(
                "setZenModeOn",
                Context::class.java,
                Boolean::class.javaPrimitiveType,
                String::class.java,
            )
            method.invoke(null, context, enabled, "volume_island")
            true
        }.getOrDefault(false)
    }

    private fun setMiuiDndDuration(context: Context, minutes: Int): Boolean {
        val viaVolumeUtil = runCatching {
            val loader = pluginLoader(context) ?: return@runCatching false
            val type = loader.loadClass("com.android.systemui.miui.volume.VolumeUtil")
            type.getMethod(
                "setZenModeForDuration",
                Context::class.java,
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
            ).invoke(null, context, 1, minutes)
            true
        }.getOrDefault(false)
        if (viaVolumeUtil) return true
        return runCatching {
            val type = soundModeClass() ?: return false
            val method = type.getMethod(
                "setZenModeForDuration",
                Context::class.java,
                Int::class.javaPrimitiveType,
                String::class.java,
            )
            method.invoke(null, context, minutes, "volume_island")
            true
        }.getOrDefault(false)
    }

    private fun setMiuiSilentDuration(context: Context, minutes: Int): Boolean {
        return runCatching {
            val loader = pluginLoader(context) ?: return false
            val type = loader.loadClass("com.android.systemui.miui.volume.VolumeUtil")
            type.getMethod("setSystemUICtx", Context::class.java).invoke(null, context)
            val method = type.getMethod(
                "startCountDownSilenceMode",
                Context::class.java,
                Int::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType,
            )
            method.invoke(null, context, minutes, true)
            true
        }.getOrDefault(false)
    }

    private fun requestBigIslandWidthUpdate(view: View) {
        view.post {
            var parent: android.view.ViewParent? = view.parent
            while (parent is View) {
                if (parent.javaClass.name == DYNAMIC_ISLAND_CONTENT_CLASS) {
                    runCatching {
                        val method = parent.javaClass.getMethod("updateBigIslandViewWidth")
                        method.invoke(parent)
                    }
                    return@post
                }
                parent = parent.parent
            }
        }
    }

    private fun syncVolumeIconMargin(source: View, clone: View) {
        val width = measureVolumeIconContainer(source)
        if (width <= 0) return
        val params = clone.layoutParams as? ViewGroup.MarginLayoutParams
        if (params != null && params.marginStart != width) {
            params.marginStart = width
            clone.layoutParams = params
        }
        val previousWidth = source.getTag(R.id.volume_island_icon_target_width) as? Int
        if (previousWidth != width) {
            source.setTag(R.id.volume_island_icon_target_width, width)
            requestBigIslandWidthUpdate(source)
        }
    }

    private fun measureVolumeIconContainer(container: View): Int {
        val context = container.context
        val fallback = (32f * context.resources.displayMetrics.density).roundToInt()
        val plugin = systemPluginContext()
        val flashSize = plugin?.let {
            val id = it.resources.getIdentifier(
                "island_flash_icon_size",
                "dimen",
                it.packageName,
            )
            if (id == 0) fallback else runCatching {
                it.resources.getDimensionPixelSize(id)
            }.getOrDefault(fallback)
        } ?: fallback
        container.measure(
            View.MeasureSpec.makeMeasureSpec(flashSize, View.MeasureSpec.AT_MOST),
            View.MeasureSpec.makeMeasureSpec(flashSize, View.MeasureSpec.AT_MOST),
        )
        return container.measuredWidth
    }

    private fun resizeVolumeIcon(container: View): Boolean {
        val density = container.resources.displayMetrics.density
        val size = (VOLUME_ISLAND_ICON_SIZE_DP * density).roundToInt()
        val images = ArrayList<ImageView>()
        collectImageViews(container, images)
        var changed = false
        for (image in images) {
            if (image.visibility != View.VISIBLE || image.drawable == null) continue
            val params = image.layoutParams ?: continue
            if (params.width != size || params.height != size) {
                params.width = size
                params.height = size
                image.layoutParams = params
                changed = true
            }
        }
        if (changed) container.requestLayout()
        return changed
    }

    private fun collectTaggedViews(root: View, tagKey: Int, out: MutableList<View>) {
        if (root.getTag(tagKey) != null) out += root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                collectTaggedViews(root.getChildAt(index), tagKey, out)
            }
        }
    }

    private fun findTaggedView(root: View, tagKey: Int): View? {
        if (root.getTag(tagKey) != null) return root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                val found = findTaggedView(root.getChildAt(index), tagKey)
                if (found != null) return found
            }
        }
        return null
    }

    private fun clearDndTags(view: View) {
        view.setTag(R.id.volume_island_dnd_clone, null)
        view.setTag(R.id.volume_island_dnd_original, null)
        view.setTag(R.id.volume_island_ringer_container, null)
    }

    private fun cloneViewHierarchy(source: View): View? {
        val clone = instantiateLike(source) ?: fallbackCloneView(source) ?: return null
        copyViewProperties(source, clone)
        if (source is ImageView && clone is ImageView) {
            copyImageViewProperties(source, clone)
        }
        if (source is TextView && clone is TextView) {
            copyTextViewProperties(source, clone)
        }
        if (source is ViewGroup && clone is ViewGroup) {
            for (index in 0 until source.childCount) {
                val child = source.getChildAt(index)
                val childClone = cloneViewHierarchy(child) ?: continue
                clone.addView(childClone, copyLayoutParams(child.layoutParams))
            }
        }
        return clone
    }

    private fun instantiateLike(source: View): View? {
        val type = source.javaClass
        val context = source.context
        val candidates = type.declaredConstructors
            .filter { constructor ->
                constructor.parameterTypes.isNotEmpty() &&
                    constructor.parameterTypes.all { parameter ->
                        parameter == Context::class.java ||
                            parameter == AttributeSet::class.java ||
                            parameter == Int::class.javaPrimitiveType
                    }
            }
            .sortedBy { it.parameterCount }
        for (constructor in candidates) {
            val created = runCatching {
                constructor.isAccessible = true
                val args = Array<Any?>(constructor.parameterCount) { index ->
                    when (constructor.parameterTypes[index]) {
                        Context::class.java -> context
                        Int::class.javaPrimitiveType -> 0
                        else -> null
                    }
                }
                constructor.newInstance(*args) as? View
            }.getOrNull()
            if (created != null) return created
        }
        return null
    }

    private fun fallbackCloneView(source: View): View? {
        return when (source) {
            is ImageView -> ImageView(source.context)
            is ViewGroup -> FrameLayout(source.context)
            else -> View(source.context)
        }
    }

    private fun copyViewProperties(source: View, target: View) {
        target.layoutParams = copyLayoutParams(source.layoutParams)
        target.visibility = source.visibility
        target.alpha = source.alpha
        target.background = copyDrawable(source.background)
        target.setPadding(
            source.paddingLeft,
            source.paddingTop,
            source.paddingRight,
            source.paddingBottom,
        )
        target.minimumWidth = source.minimumWidth
        target.minimumHeight = source.minimumHeight
        target.elevation = source.elevation
        target.clipToOutline = source.clipToOutline
        target.isEnabled = source.isEnabled
        if (source is ViewGroup && target is ViewGroup) {
            target.clipChildren = source.clipChildren
            target.clipToPadding = source.clipToPadding
            target.foreground = copyDrawable(source.foreground)
        }
    }

    private fun copyImageViewProperties(source: ImageView, target: ImageView) {
        target.scaleType = source.scaleType
        target.setImageDrawable(copyDrawable(source.drawable))
        target.imageAlpha = source.imageAlpha
        target.imageTintList = source.imageTintList
        target.imageTintMode = source.imageTintMode
        target.adjustViewBounds = source.adjustViewBounds
        target.cropToPadding = source.cropToPadding
        target.colorFilter = source.colorFilter
        target.maxWidth = source.maxWidth
        target.maxHeight = source.maxHeight
    }

    private fun copyTextViewProperties(source: TextView, target: TextView) {
        target.text = source.text
        target.setTextSize(TypedValue.COMPLEX_UNIT_PX, source.textSize)
        target.setTextColor(source.textColors)
        target.typeface = source.typeface
        target.gravity = source.gravity
        target.includeFontPadding = source.includeFontPadding
        target.maxLines = source.maxLines
        target.ellipsize = source.ellipsize
        target.letterSpacing = source.letterSpacing
        target.textScaleX = source.textScaleX
    }

    private fun copyDrawable(drawable: Drawable?): Drawable? {
        if (drawable == null) return null
        return runCatching {
            drawable.constantState?.newDrawable()?.mutate() ?: drawable
        }.getOrNull()
    }

    private fun copyLayoutParams(
        layoutParams: ViewGroup.LayoutParams?,
    ): ViewGroup.LayoutParams? {
        if (layoutParams == null) return null
        return when (layoutParams) {
            is FrameLayout.LayoutParams -> FrameLayout.LayoutParams(layoutParams)
            is LinearLayout.LayoutParams -> LinearLayout.LayoutParams(layoutParams)
            is ViewGroup.MarginLayoutParams -> ViewGroup.MarginLayoutParams(layoutParams)
            else -> ViewGroup.LayoutParams(layoutParams.width, layoutParams.height)
        }
    }

    private fun clearIslandTouch() {
        islandTouchWindow = null
        islandTouchTarget = null
        islandTouchKind = 0
    }

    private fun isIslandInteractionActive(): Boolean {
        return ConfigManager.getBoolean(PREF_ENABLED, false) &&
            lastShownAt > 0L &&
            SystemClock.uptimeMillis() - lastShownAt <= ISLAND_INTERACTION_WINDOW_MS
    }

    private fun panelColumnForStream(stream: Int): PanelColumn? =
        panelColumns.firstOrNull { it.stream == stream }

    private fun isPanelInExpandedIsland(window: View, panelRoot: View): Boolean {
        val expanded = runCatching {
            window.javaClass.getMethod("getCurrentExpandedState").invoke(window)
        }.getOrNull() as? View ?: return false
        val state = runCatching {
            expanded.javaClass.getMethod("getState").invoke(expanded)
        }.getOrNull() ?: return false
        if (state.javaClass.simpleName != "Expanded") return false
        val fake = runCatching {
            expanded.javaClass.getMethod("getFakeView").invoke(expanded)
        }.getOrNull() as? View
        var parent = panelRoot.parent
        while (parent != null) {
            if (parent === expanded || (fake != null && parent === fake)) return true
            parent = parent.parent
        }
        // The focused view can be rendered by the fake/cross-fade content view while
        // the window still reports the real expanded state. Accept the visible panel
        // when it lives in an expanded island slot and the window state is Expanded.
        var current: View? = panelRoot
        var expandedSlotShown = false
        while (current != null) {
            if (current.javaClass.name == DYNAMIC_ISLAND_EXPANDED_CLASS) {
                if (!current.isShown) return false
                expandedSlotShown = true
            }
            current = current.parent as? View
        }
        return expandedSlotShown
    }

    private fun expandedVolumePanelRoots(window: View): List<View> {
        if (!ConfigManager.getBoolean(PREF_ENABLED, false)) return emptyList()
        val roots = ArrayList<View>()
        collectVolumePanelRoots(window, roots)
        return roots.filter { root ->
            root.isShown && isPanelInExpandedIsland(window, root) &&
                runCatching {
                    root.resources.getResourcePackageName(R.id.volume_panel_root)
                }.getOrNull().let { it == null || it == MODULE_PACKAGE }
        }
    }

    private fun collectVolumePanelRoots(view: View, out: MutableList<View>) {
        if (view.id == R.id.volume_panel_root &&
            view.findViewById<View>(R.id.volume_panel_columns) != null
        ) {
            out += view
            return
        }
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) {
                collectVolumePanelRoots(view.getChildAt(index), out)
            }
        }
    }

    private fun acceptPanelColumnTouch(
        window: View,
        rawX: Float,
        rawY: Float,
    ): PanelColumnTouch? {
        for (root in expandedVolumePanelRoots(window)) {
            for (column in panelColumns) {
                val columnView = root.findViewById<View>(column.columnId) ?: continue
                if (columnView.isShown && isPointInside(columnView, rawX, rawY)) {
                    return PanelColumnTouch(column, root)
                }
            }
        }
        return null
    }

    private fun acceptPanelTimerTouch(
        window: View,
        rawX: Float,
        rawY: Float,
    ): PanelTimerTarget? {
        for (root in expandedVolumePanelRoots(window)) {
            val silent = root.findViewById<View>(R.id.volume_panel_silent_timer)
            if (silent != null && silent.isShown && isPointInside(silent, rawX, rawY)) {
                return PanelTimerTarget(false, silent, root)
            }
            val dnd = root.findViewById<View>(R.id.volume_panel_dnd_timer)
            if (dnd != null && dnd.isShown && isPointInside(dnd, rawX, rawY)) {
                return PanelTimerTarget(true, dnd, root)
            }
        }
        return null
    }

    private fun writeMiuiTimerTotalSeconds(context: Context, dnd: Boolean, seconds: Int) {
        val viaUtil = runCatching {
            val loader = pluginLoader(context) ?: return@runCatching false
            val type = loader.loadClass("com.android.systemui.miui.volume.Util")
            type.getMethod(
                "setLastTotalCountDownTime",
                Context::class.java,
                Int::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType,
            ).invoke(null, context, seconds, dnd)
            true
        }.getOrDefault(false)
        if (viaUtil) return
        val key = if (dnd) PREF_DND_TIMER_SECONDS else PREF_SILENT_TIMER_SECONDS
        runCatching { Settings.System.putInt(context.contentResolver, key, seconds) }
    }

    private fun readMiuiTimerTotalSeconds(context: Context, dnd: Boolean): Int {
        val fromPlugin = runCatching {
            val loader = pluginLoader(context) ?: return@runCatching null
            val type = loader.loadClass("com.android.systemui.miui.volume.Util")
            type.getMethod(
                "getLastTotalCountDownTime",
                Context::class.java,
                Boolean::class.javaPrimitiveType,
            ).invoke(null, context, dnd) as? Int
        }.getOrNull()
        if (fromPlugin != null && fromPlugin > 0) return fromPlugin
        val key = if (dnd) PREF_DND_TIMER_SECONDS else PREF_SILENT_TIMER_SECONDS
        return runCatching {
            Settings.System.getInt(context.contentResolver, key, 0)
        }.getOrDefault(0)
    }

    private fun clearPanelTimerState(dnd: Boolean) {
        cancelPanelTimerEndRunnable(dnd)
        if (dnd) {
            dndTimerGeneration++
            dndTimerEndAt = 0L
            dndTimerSegment = -1
        } else {
            silentTimerGeneration++
            silentTimerEndAt = 0L
            silentTimerSegment = -1
            appContext?.let { context ->
                runCatching {
                    val loader = pluginLoader(context) ?: return@runCatching
                    val type = loader.loadClass("com.android.systemui.miui.volume.VolumeUtil")
                    type.getMethod("stopCountDownSilence", Context::class.java)
                        .invoke(null, context)
                }
            }
        }
    }

    private fun cancelPanelTimerEndRunnable(dnd: Boolean) {
        if (dnd) {
            dndTimerEndRunnable?.let { mainHandler.removeCallbacks(it) }
            dndTimerEndRunnable = null
        } else {
            silentTimerEndRunnable?.let { mainHandler.removeCallbacks(it) }
            silentTimerEndRunnable = null
        }
    }

    private fun schedulePanelTimerEndRunnable(
        context: Context,
        dnd: Boolean,
        minutes: Int,
        endAt: Long,
        generation: Long,
    ) {
        cancelPanelTimerEndRunnable(dnd)
        if (minutes <= 0 || endAt <= 0L) return
        val runnable = object : Runnable {
            override fun run() {
                val currentGeneration = if (dnd) dndTimerGeneration else silentTimerGeneration
                if (currentGeneration != generation) return
                if (dnd) {
                    dndTimerEndAt = 0L
                    dndTimerSegment = -1
                    setMiuiDndMode(context, false)
                } else {
                    silentTimerEndAt = 0L
                    silentTimerSegment = -1
                    setMiuiSilentMode(context, false)
                }
                timerTickerWindow?.get()?.let {
                    scheduleTimerCountdownTicker(it, 0L, restart = true)
                }
            }
        }
        if (dnd) {
            dndTimerEndRunnable = runnable
        } else {
            silentTimerEndRunnable = runnable
        }
        mainHandler.postDelayed(
            runnable,
            (endAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L),
        )
    }

    private fun applyPanelTimer(context: Context, dnd: Boolean, minutes: Int): Boolean {
        stopBarAnimation()
        val seconds = (minutes.coerceAtLeast(0)) * 60
        writeMiuiTimerTotalSeconds(context, dnd, seconds)
        val index = PANEL_TIMER_MINUTES.indexOf(minutes)
        val endAt = if (minutes > 0) {
            SystemClock.elapsedRealtime() + minutes * 60_000L
        } else {
            0L
        }
        if (dnd) {
            dndTimerEndAt = endAt
            dndTimerSegment = if (minutes > 0 && index >= 1) index else -1
        } else {
            silentTimerEndAt = endAt
            silentTimerSegment = if (minutes > 0 && index >= 1) index else -1
        }
        val started = if (dnd) {
            setMiuiDndDuration(context, minutes)
        } else {
            setMiuiSilentDuration(context, minutes)
        }
        moduleRef?.let {
            log(it) {
                "volume timer dnd=$dnd minutes=$minutes endAt=$endAt started=$started"
            }
        }
        val generation = if (dnd) {
            dndTimerGeneration++
            dndTimerGeneration
        } else {
            silentTimerGeneration++
            silentTimerGeneration
        }
        schedulePanelTimerEndRunnable(context, dnd, minutes, endAt, generation)
        return started
    }

    private fun segmentForTotalSeconds(seconds: Int): Int {
        if (seconds <= 0) return -1
        for (index in 1..PANEL_TIMER_MINUTES.lastIndex) {
            if (PANEL_TIMER_MINUTES[index] * 60 == seconds) return index
        }
        return -1
    }

    private fun startPanelTimerTouch(window: View, target: PanelTimerTarget, rawX: Float) {
        stopBarAnimation()
        clearIslandTouch()
        timerTouchWindow = WeakReference(window)
        timerTouchRoot = WeakReference(target.root)
        timerTouchDnd = target.dnd
        timerTouchIndex = -1
        schedulePanelTimerTouchWatchdog(window)
        updatePanelTimerTouch(window, rawX)
    }

    private fun schedulePanelTimerTouchWatchdog(window: View) {
        timerTouchWatchdog?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            if (timerTouchIndex >= 0 && timerTouchWindow?.get() === window) {
                finishPanelTimerTouch(window, applyFinal = false)
            }
        }
        timerTouchWatchdog = runnable
        mainHandler.postDelayed(runnable, 8_000L)
    }

    private fun updatePanelTimerTouch(window: View, rawX: Float) {
        val dnd = timerTouchDnd
        val ids = timerViewIds(dnd)
        val root = timerTouchRoot?.get() ?: return
        val container = root.findViewById<View>(ids.containerId) ?: return
        val rect = Rect()
        if (!container.getGlobalVisibleRect(rect) || rect.width() <= 0) return
        val rawFraction = ((rawX - rect.left) / rect.width().toFloat())
            .coerceIn(0f, 1f)
        val index = (rawFraction * (PANEL_TIMER_MINUTES.size - 1))
            .roundToInt()
            .coerceIn(0, PANEL_TIMER_MINUTES.lastIndex)
        val previous = timerTouchIndex
        timerTouchIndex = index
        val label = timerLabel(window.context, PANEL_TIMER_MINUTES[index])
        for (drawRoot in visibleVolumePanelRoots(window)) {
            renderPanelTimerDrag(drawRoot, dnd, index, rawFraction, label)
        }
        renderPanelTimerDrag(root, dnd, index, rawFraction, label)
        if (previous >= 0 && previous != index) {
            container.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
        }
        schedulePanelTimerTouchWatchdog(window)
    }

    private fun finishPanelTimerTouch(window: View, applyFinal: Boolean) {
        val dnd = timerTouchDnd
        val index = timerTouchIndex
        timerTouchWindow = null
        timerTouchRoot = null
        timerTouchIndex = -1
        timerTouchWatchdog?.let { mainHandler.removeCallbacks(it) }
        timerTouchWatchdog = null
        if (!applyFinal || index !in PANEL_TIMER_MINUTES.indices) {
            refreshVisibleTimerViews(window)
            scheduleTimerCountdownTicker(window, 0L, restart = true)
            return
        }
        val minutes = PANEL_TIMER_MINUTES[index]
        val app = appContext ?: window.context
        applyPanelTimer(app, dnd, minutes)
        val stream = lastStreamType.takeIf { it in 0..12 }
            ?: AudioManager.STREAM_MUSIC
        postVolume(app, stream, forceRefresh = true)
        scheduleTimerCountdownTicker(window, 100L, restart = true)
    }

    private fun timerViewIds(dnd: Boolean): TimerViewIds = if (dnd) {
        TimerViewIds(
            containerId = R.id.volume_panel_dnd_timer,
            trackId = R.id.volume_panel_dnd_timer_track,
            fillId = R.id.volume_panel_dnd_timer_fill,
            ticksId = R.id.volume_panel_dnd_timer_ticks,
            textId = R.id.volume_panel_dnd_timer_text,
            thumbId = R.id.volume_panel_dnd_timer_thumb,
            tooltipId = R.id.volume_panel_dnd_timer_tooltip,
            tooltipTextId = R.id.volume_panel_dnd_timer_tooltip_text,
        )
    } else {
        TimerViewIds(
            containerId = R.id.volume_panel_silent_timer,
            trackId = R.id.volume_panel_silent_timer_track,
            fillId = R.id.volume_panel_silent_timer_fill,
            ticksId = R.id.volume_panel_silent_timer_ticks,
            textId = R.id.volume_panel_silent_timer_text,
            thumbId = R.id.volume_panel_silent_timer_thumb,
            tooltipId = R.id.volume_panel_silent_timer_tooltip,
            tooltipTextId = R.id.volume_panel_silent_timer_tooltip_text,
        )
    }

    private fun findDynamicIslandWindow(view: View): View? {
        var current: View? = view
        while (current != null) {
            if (current.javaClass.name == DYNAMIC_ISLAND_WINDOW_CLASS) return current
            current = current.parent as? View
        }
        return null
    }

    private fun visibleVolumePanelRoots(window: View): List<View> {
        val roots = ArrayList<View>()
        collectVolumePanelRoots(window, roots)
        return roots.filter { root ->
            root.isShown && runCatching {
                root.resources.getResourcePackageName(R.id.volume_panel_root)
            }.getOrNull().let { it == null || it == MODULE_PACKAGE }
        }
    }

    private fun renderPanelTimerIdle(root: View, dnd: Boolean) {
        val ids = timerViewIds(dnd)
        val text = root.findViewById<TextView>(ids.textId) ?: return
        text.visibility = View.VISIBLE
        text.text = panelTimerHint()
        text.setTextColor(Color.WHITE)
        root.findViewById<View>(ids.fillId)?.visibility = View.GONE
        root.findViewById<View>(ids.ticksId)?.visibility = View.GONE
        root.findViewById<View>(ids.thumbId)?.visibility = View.GONE
        root.findViewById<View>(ids.tooltipId)?.visibility = View.GONE
    }

    private fun positionPanelTimerThumb(track: View, thumb: View, fraction: Float) {
        val density = track.resources.displayMetrics.density
        val trackWidth = track.width.takeIf { it > 0 }?.toFloat() ?: (152f * density)
        val thumbWidth = thumb.width.takeIf { it > 0 } ?: (24f * density).roundToInt()
        val thumbHeight = thumb.height.takeIf { it > 0 } ?: (24f * density).roundToInt()
        val params = thumb.layoutParams
        if (params is ViewGroup.MarginLayoutParams && params.leftMargin != 0) {
            params.leftMargin = 0
            thumb.layoutParams = params
        }
        thumb.visibility = View.VISIBLE
        thumb.translationX = trackWidth * fraction.coerceIn(0f, 1f) - thumbWidth / 2f
        thumb.translationY = thumbHeight / 2f
    }

    private fun setPanelTimerFillFraction(track: View, fill: View, fraction: Float) {
        val density = track.resources.displayMetrics.density
        val trackWidth = track.width.takeIf { it > 0 } ?: (152f * density).roundToInt()
        val width = (trackWidth * fraction.coerceIn(0f, 1f)).roundToInt()
        val params = fill.layoutParams
        if (params.width != width) {
            params.width = width
            fill.layoutParams = params
        }
    }

    private fun timerProgressFraction(remainingMs: Long): Float {
        val seconds = ((remainingMs + 999L) / 1_000L).toInt().coerceAtLeast(0)
        val segments = PANEL_TIMER_MINUTES
        val maxSeconds = segments.last() * 60
        if (seconds <= 0) return 0f
        if (seconds >= maxSeconds) return 1f
        val segmentCount = segments.lastIndex
        for (index in 0 until segmentCount) {
            val low = segments[index] * 60
            val high = segments[index + 1] * 60
            if (seconds > low && seconds <= high) {
                val interpolated = (seconds - low).toFloat() / (high - low)
                return (interpolated + index) / segmentCount
            }
        }
        return 0f
    }

    private fun renderPanelTimerActive(root: View, dnd: Boolean, remainingMs: Long) {
        val ids = timerViewIds(dnd)
        val track = root.findViewById<View>(ids.trackId) ?: return
        val text = root.findViewById<TextView>(ids.textId) ?: return
        text.visibility = View.VISIBLE
        text.text = formatTimerRemaining(remainingMs)
        text.setTextColor(Color.argb(0xC4, 0, 0, 0))
        root.findViewById<View>(ids.ticksId)?.visibility = View.GONE
        root.findViewById<View>(ids.thumbId)?.visibility = View.GONE
        root.findViewById<View>(ids.tooltipId)?.visibility = View.GONE
        root.findViewById<View>(ids.fillId)?.let { fill ->
            fill.visibility = View.VISIBLE
            setPanelTimerFillFraction(track, fill, timerProgressFraction(remainingMs))
        }
    }

    private fun renderPanelTimerDrag(
        root: View,
        dnd: Boolean,
        index: Int,
        rawFraction: Float,
        label: String,
    ) {
        val ids = timerViewIds(dnd)
        val track = root.findViewById<View>(ids.trackId) ?: return
        val text = root.findViewById<TextView>(ids.textId) ?: return
        text.visibility = View.VISIBLE
        text.text = label
        text.setTextColor(Color.WHITE)
        root.findViewById<View>(ids.fillId)?.visibility = View.GONE
        root.findViewById<View>(ids.ticksId)?.visibility = View.GONE
        root.findViewById<View>(ids.tooltipId)?.visibility = View.GONE
        root.findViewById<ImageView>(ids.thumbId)?.let { thumb ->
            positionPanelTimerThumb(track, thumb, rawFraction)
        }
    }

    private fun renderPanelTimerState(root: View, dnd: Boolean, state: TimerUiState) {
        if (state.active) {
            renderPanelTimerActive(root, dnd, state.remainingMs)
        } else {
            renderPanelTimerIdle(root, dnd)
        }
    }

    private fun resolveActiveTimerIndex(
        app: Context,
        dnd: Boolean,
        remainMs: Long,
    ): Int {
        var index = segmentForTotalSeconds(readMiuiTimerTotalSeconds(app, dnd))
        if (index !in 1..PANEL_TIMER_MINUTES.lastIndex) {
            index = timerSegmentForRemaining(remainMs)
        }
        if (dnd) {
            dndTimerSegment = index
        } else {
            silentTimerSegment = index
        }
        return index
    }

    private fun resolvePanelTimerState(
        app: Context,
        dnd: Boolean,
        now: Long,
    ): TimerUiState {
        val localEnd = if (dnd) dndTimerEndAt else silentTimerEndAt
        var index = if (dnd) dndTimerSegment else silentTimerSegment
        if (localEnd > 0L) {
            if (now < localEnd) {
                if (index !in 1..PANEL_TIMER_MINUTES.lastIndex) {
                    index = resolveActiveTimerIndex(app, dnd, localEnd - now)
                }
                return TimerUiState(
                    active = true,
                    index = index,
                    remainingMs = (localEnd - now).coerceAtLeast(1L),
                )
            }
            if (dnd) {
                dndTimerEndAt = 0L
                dndTimerSegment = -1
            } else {
                silentTimerEndAt = 0L
                silentTimerSegment = -1
            }
        }
        val remainMs = miuiTimerRemainMillis(app, dnd)
        if (remainMs > 0L) {
            index = resolveActiveTimerIndex(app, dnd, remainMs)
            val endAt = now + remainMs
            if (dnd) {
                dndTimerEndAt = endAt
            } else {
                silentTimerEndAt = endAt
            }
            return TimerUiState(
                active = true,
                index = index,
                remainingMs = remainMs.coerceAtLeast(1L),
            )
        }
        if (dnd) {
            dndTimerSegment = -1
        } else {
            silentTimerSegment = -1
        }
        return TimerUiState(active = false, index = -1)
    }

    private fun refreshVisibleTimerViews(window: View) {
        refreshVisibleTimerViews(window, expandedVolumePanelRoots(window))
    }

    private fun refreshVisibleTimerViews(window: View, roots: List<View>) {
        if (roots.isEmpty()) return
        val app = appContext ?: window.context
        val now = SystemClock.elapsedRealtime()
        val dragging = timerTouchIndex >= 0 && timerTouchWindow?.get() === window
        val silentState = if (!(dragging && !timerTouchDnd)) {
            resolvePanelTimerState(app, dnd = false, now)
        } else {
            null
        }
        val dndState = if (!(dragging && timerTouchDnd)) {
            resolvePanelTimerState(app, dnd = true, now)
        } else {
            null
        }
        for (root in roots) {
            silentState?.let { renderPanelTimerState(root, dnd = false, it) }
            dndState?.let { renderPanelTimerState(root, dnd = true, it) }
        }
    }

    private fun scheduleTimerCountdownTicker(
        window: View,
        delayMs: Long = 300L,
        restart: Boolean = false,
    ) {
        timerTickerWindow = WeakReference(window)
        if (restart) {
            mainHandler.removeCallbacks(timerCountdownTick)
            timerTickerScheduled = false
            timerTickerRetries = 0
        }
        if (timerTickerScheduled) return
        timerTickerRetries = 0
        timerTickerScheduled = true
        mainHandler.postDelayed(timerCountdownTick, delayMs)
    }

    private fun stopTimerCountdownTicker() {
        timerTickerScheduled = false
        mainHandler.removeCallbacks(timerCountdownTick)
        timerTickerWindow = null
        timerTickerRetries = 0
    }

    private val timerCountdownTick = object : Runnable {
        override fun run() {
            timerTickerScheduled = false
            val window = timerTickerWindow?.get() ?: return
            val roots = expandedVolumePanelRoots(window)
            if (roots.isEmpty()) {
                if (timerTickerRetries < 5) {
                    timerTickerRetries++
                    timerTickerScheduled = true
                    mainHandler.postDelayed(this, 300L)
                } else {
                    timerTickerWindow = null
                }
                return
            }
            timerTickerRetries = 0
            refreshVisibleTimerViews(window, roots)
            if (roots.any { it.isShown }) {
                timerTickerScheduled = true
                mainHandler.postDelayed(this, 1_000L)
            } else {
                timerTickerWindow = null
            }
        }
    }

    private fun miuiTimerRemainMillis(context: Context, dnd: Boolean): Long {
        if (!dnd) {
            val direct = runCatching {
                val end = Settings.Secure.getLong(
                    context.contentResolver,
                    "remain_time",
                    0L,
                )
                (end - System.currentTimeMillis()).coerceAtLeast(0L)
            }.getOrDefault(0L)
            if (direct > 0L) return direct
        }
        val loader = pluginLoader(context) ?: return 0L
        val volumeUtil = runCatching {
            loader.loadClass("com.android.systemui.miui.volume.VolumeUtil")
        }.getOrNull() ?: return 0L
        val methodName = if (dnd) "getZenRemainTime" else "caculateSilenceRemainTime"
        return runCatching {
            volumeUtil.getMethod(methodName, Context::class.java)
                .invoke(null, context) as? Long ?: 0L
        }.getOrDefault(0L).coerceAtLeast(0L)
    }

    private fun timerSegmentForRemaining(remainMs: Long): Int {
        val minutes = ((remainMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
        for (index in 1..PANEL_TIMER_MINUTES.lastIndex) {
            if (PANEL_TIMER_MINUTES[index] >= minutes) return index
        }
        return PANEL_TIMER_MINUTES.lastIndex
    }

    private fun formatTimerRemaining(remainMs: Long): String {
        val seconds = ((remainMs + 999L) / 1_000L).coerceAtLeast(0L)
        val hours = seconds / 3600L
        val minutes = (seconds % 3600L) / 60L
        val secs = seconds % 60L
        return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
    }

    private fun panelTimerHint(): String {
        val context = appContext ?: return "Slide to set timer"
        return runCatching {
            context.moduleContext().getString(R.string.volume_panel_timer_hint)
        }.getOrDefault("Slide to set timer")
    }

    private fun timerLabel(context: Context, minutes: Int): String {
        val moduleContext = appContext?.moduleContext() ?: context.moduleContext()
        return when (minutes) {
            0 -> moduleContext.getString(R.string.volume_panel_timer_cancel)
            30 -> moduleContext.getString(R.string.volume_panel_timer_minutes, 30)
            else -> moduleContext.getString(R.string.volume_panel_timer_hours, minutes / 60)
        }
    }

    private fun startPanelColumnTouch(
        window: View,
        touch: PanelColumnTouch,
    ) {
        val column = touch.column
        stopBarAnimation()
        islandTouchWindow = null
        islandTouchTarget = null
        islandTouchKind = 0
        panelTouchWindow = WeakReference(window)
        panelTouchRoot = WeakReference(touch.root)
        panelTouchStream = column.stream
        panelSliderDragging = true
        schedulePanelTouchWatchdog(window)
    }

    private fun schedulePanelTouchWatchdog(window: View) {
        panelTouchWatchdog?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable {
            if (panelTouchStream >= 0 && panelTouchWindow?.get() === window) {
                finishPanelColumnTouch(window, applyFinal = true)
            }
        }
        panelTouchWatchdog = runnable
        mainHandler.postDelayed(runnable, 8_000L)
    }

    private fun updatePanelColumnTouch(window: View, rawY: Float) {
        val stream = panelTouchStream
        if (stream !in 0..12) return
        schedulePanelTouchWatchdog(window)
        val column = panelColumnForStream(stream) ?: return
        val root = panelTouchRoot?.get() ?: return
        val columnView = root.findViewById<View>(column.columnId) ?: return
        val rect = Rect()
        if (!columnView.getGlobalVisibleRect(rect) || rect.height() <= 0) return
        val fraction = ((rect.bottom - rawY) / rect.height().toFloat()).coerceIn(0f, 1f)
        val app = appContext ?: window.context
        val audioManager = app.getSystemService(AudioManager::class.java) ?: return
        val minVolume = runCatching { audioManager.getStreamMinVolume(stream) }.getOrDefault(0)
        val maxVolume = runCatching { audioManager.getStreamMaxVolume(stream) }.getOrDefault(0)
        if (maxVolume <= minVolume) return
        val target = (minVolume + (maxVolume - minVolume) * fraction).roundToInt()
            .coerceIn(minVolume, maxVolume)
        runCatching { audioManager.setStreamVolume(stream, target, 0) }
        val percent = percentForStream(audioManager, stream)
        val silent = miuiSilentMode(app)
            ?: (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL)
        val moduleContext = app.moduleContext()
        val iconRes = panelColumnIcon(stream, panelColumnActive(stream, percent, silent))
        val roots = expandedVolumePanelRoots(window)
        for (drawRoot in roots) {
            runCatching {
                val drawColumn = drawRoot.findViewById<View>(column.columnId) ?: return@runCatching
                val fill = drawRoot.findViewById<View>(column.fillId) ?: return@runCatching
                val icon = drawRoot.findViewById<ImageView>(column.iconId) ?: return@runCatching
                val fillHeight = if (drawColumn.height > 0) {
                    (drawColumn.height * percent / 100f).roundToInt()
                } else {
                    panelColumnHeight(window.context, percent)
                }
                val params = fill.layoutParams
                params.height = fillHeight.coerceAtLeast(0)
                fill.layoutParams = params
                fill.visibility = View.VISIBLE
                icon.setImageDrawable(moduleContext.getDrawable(iconRes))
            }
        }
    }

    private fun finishPanelColumnTouch(window: View, applyFinal: Boolean) {
        val stream = panelTouchStream
        panelTouchWindow = null
        panelTouchRoot = null
        panelTouchStream = -1
        panelSliderDragging = false
        panelTouchWatchdog?.let { mainHandler.removeCallbacks(it) }
        panelTouchWatchdog = null
        if (!applyFinal || stream !in 0..12) return
        val app = appContext ?: window.context
        mainHandler.post {
            postVolume(app, stream, forceRefresh = true)
        }
    }

    private fun handleIslandTouch(window: View, event: MotionEvent): Boolean {
        if (panelTouchStream >= 0 && panelTouchWindow?.get() !== window) {
            panelTouchWindow?.get()?.let { previous ->
                finishPanelColumnTouch(previous, applyFinal = true)
            }
        }
        if (timerTouchIndex >= 0 && timerTouchWindow?.get() !== window) {
            timerTouchWindow?.get()?.let { previous ->
                finishPanelTimerTouch(previous, applyFinal = false)
            }
        }
        if (islandTouchKind != 0 && islandTouchWindow?.get() !== window) {
            clearIslandTouch()
        }
        val nativeHost = embeddedVolumePanelHost?.get()
        if (nativeHost != null && nativeHost.isAttachedToWindow && nativeHost.isShown) {
            val action = event.actionMasked
            if (action == MotionEvent.ACTION_DOWN) {
                embeddedVolumeTouchView = null
                if (!pointInView(nativeHost, event.rawX, event.rawY)) {
                    return false
                }
                val target = embeddedVolumePanelView?.get() ?: return true
                embeddedVolumeTouchView = WeakReference(target)
                dispatchNativeTouch(target, event)
                return true
            }
            val target = embeddedVolumeTouchView?.get()
            if (target != null) {
                dispatchNativeTouch(target, event)
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    embeddedVolumeTouchView = null
                }
                return true
            }
            return false
        }
        embeddedVolumeTouchView = null
        if (timerTouchIndex >= 0 && timerTouchWindow?.get() === window) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    updatePanelTimerTouch(window, event.rawX)
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    updatePanelTimerTouch(window, event.rawX)
                    finishPanelTimerTouch(window, applyFinal = true)
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    finishPanelTimerTouch(window, applyFinal = true)
                    return true
                }
                MotionEvent.ACTION_DOWN -> {
                    finishPanelTimerTouch(window, applyFinal = true)
                }
                else -> return true
            }
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            if (panelTouchStream >= 0) {
                finishPanelColumnTouch(window, applyFinal = true)
            }
            clearIslandTouch()
            val panelColumn = acceptPanelColumnTouch(window, event.rawX, event.rawY)
            if (panelColumn != null) {
                startPanelColumnTouch(window, panelColumn)
                updatePanelColumnTouch(window, event.rawY)
                return true
            }
            val timerTarget = acceptPanelTimerTouch(window, event.rawX, event.rawY)
            if (timerTarget != null) {
                startPanelTimerTouch(window, timerTarget, event.rawX)
                return true
            }
            if (!isIslandInteractionActive()) return false
            val target = findIslandTapTarget(window, event.rawX, event.rawY) ?: return false
            islandTouchWindow = WeakReference(window)
            islandTouchTarget = WeakReference(target.view)
            islandTouchKind = target.kind
            islandTouchDownX = event.rawX
            islandTouchDownY = event.rawY
            return true
        }
        if (panelTouchStream >= 0 && panelTouchWindow?.get() === window) {
            when (event.actionMasked) {
                MotionEvent.ACTION_MOVE -> {
                    updatePanelColumnTouch(window, event.rawY)
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    updatePanelColumnTouch(window, event.rawY)
                    finishPanelColumnTouch(window, applyFinal = true)
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    finishPanelColumnTouch(window, applyFinal = true)
                    return true
                }
                else -> return true
            }
        }
        if (islandTouchKind == 0 || islandTouchWindow?.get() !== window) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_CANCEL -> {
                clearIslandTouch()
                return true
            }
            MotionEvent.ACTION_UP -> {
                val kind = islandTouchKind
                val target = islandTouchTarget?.get()
                val slop = ViewConfiguration.get(window.context).scaledTouchSlop
                val withinSlop = abs(event.rawX - islandTouchDownX) <= slop &&
                    abs(event.rawY - islandTouchDownY) <= slop
                val inside = target != null && isPointInside(target, event.rawX, event.rawY)
                clearIslandTouch()
                if (target != null && inside && withinSlop) {
                    target.performHapticFeedback(
                        android.view.HapticFeedbackConstants.CONFIRM,
                    )
                    triggerIslandStateToggle(window.context, kind)
                    if (kind == ISLAND_TOUCH_DND) {
                        mainHandler.postDelayed(
                            {
                                if (window.isAttachedToWindow) {
                                    runCatching { refreshDndContainerIcons(window) }
                                }
                            },
                            80L,
                        )
                    }
                }
                return true
            }
            else -> return true
        }
    }

    private data class IslandTapTarget(val kind: Int, val view: View)

    private data class PanelTimerTarget(
        val dnd: Boolean,
        val container: View,
        val root: View,
    )

    private data class PanelColumnTouch(
        val column: PanelColumn,
        val root: View,
    )

    private data class TimerViewIds(
        val containerId: Int,
        val trackId: Int,
        val fillId: Int,
        val ticksId: Int,
        val textId: Int,
        val thumbId: Int,
        val tooltipId: Int,
        val tooltipTextId: Int,
    )

    private data class TimerUiState(
        val active: Boolean,
        val index: Int,
        val remainingMs: Long = 0L,
    )

    private fun findIslandTapTarget(window: View, rawX: Float, rawY: Float): IslandTapTarget? {
        val nativePanelTap = nativeVolumeWindowEnabled()
        val clones = ArrayList<View>()
        collectTaggedViews(window, R.id.volume_island_dnd_clone, clones)
        for (clone in clones) {
            if (!clone.isShown) continue
            val original = clone.getTag(R.id.volume_island_dnd_original) as? View ?: continue
            if (findDndMarker(original) == null) continue
            if (isPointInside(clone, rawX, rawY)) {
                return IslandTapTarget(ISLAND_TOUCH_DND, clone)
            }
            val ringer = clone.getTag(R.id.volume_island_ringer_container) as? View
            if (ringer != null && ringer.isShown && isPointInside(ringer, rawX, rawY)) {
                return IslandTapTarget(ISLAND_TOUCH_RINGER, ringer)
            }
            if (nativePanelTap) {
                val bigIsland = findBigIslandAncestor(clone)
                if (bigIsland != null && bigIsland.isShown &&
                    isPointInside(bigIsland, rawX, rawY)
                ) {
                    return IslandTapTarget(ISLAND_TOUCH_PANEL, bigIsland)
                }
            }
        }
        if (nativePanelTap) {
            val area = volumeIslandArea?.get()
            if (area != null && area.isShown && isPointInside(area, rawX, rawY)) {
                return IslandTapTarget(ISLAND_TOUCH_PANEL, area)
            }
            findCurrentBigIsland(window)?.let { bigIsland ->
                if (bigIsland.isShown && isPointInside(bigIsland, rawX, rawY)) {
                    return IslandTapTarget(ISLAND_TOUCH_PANEL, bigIsland)
                }
            }
        }
        return null
    }

    private fun findCurrentBigIsland(window: View): View? {
        val candidates = listOf(
            "getCurrentBigIslandState" to "getBigIslandView",
            "getCurrentTempShowBigIslandState" to "getBigIslandView",
            "getCurrentSmallIslandState" to "getSmallIslandView",
        )
        for ((stateGetter, viewGetter) in candidates) {
            val state = runCatching {
                window.javaClass.getMethod(stateGetter).invoke(window)
            }.getOrNull() ?: continue
            val island = reflectedView(state, viewGetter) ?: continue
            if (island.isShown) return island
        }
        return null
    }

    private fun collectMarkerTextViews(root: View, out: MutableList<TextView>) {
        if (root is TextView) {
            if (root.text?.contains(VOLUME_ISLAND_MARKER) == true) out += root
        }
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                collectMarkerTextViews(root.getChildAt(index), out)
            }
        }
    }

    private fun findBigIslandAncestor(view: View): View? {
        var parent: ViewParent? = view.parent
        while (parent is View) {
            if (parent.javaClass.name.contains("BigIslandView")) return parent
            parent = parent.parent
        }
        return null
    }

    private fun findLeftIslandIcon(bigIsland: View, marker: View): ImageView? {
        val area = findLeftIslandArea(marker)
        if (area != null) {
            val images = ArrayList<ImageView>()
            collectImageViews(area, images)
            images.firstOrNull { it.isShown && it.width > 0 && it.height > 0 }?.let { return it }
        }
        val markerRect = Rect()
        if (!marker.getGlobalVisibleRect(markerRect)) return null
        val images = ArrayList<ImageView>()
        collectImageViews(bigIsland, images)
        return images
            .filter { it.isShown }
            .mapNotNull { image ->
                val rect = Rect()
                if (image.getGlobalVisibleRect(rect) &&
                    rect.centerX() < markerRect.centerX()
                ) {
                    image to abs(rect.centerY() - markerRect.centerY())
                } else {
                    null
                }
            }
            .minByOrNull { it.second }
            ?.first
    }

    private fun findLeftIslandArea(view: View): View? {
        var parent = view.parent
        while (parent is ViewGroup) {
            if (parent is FrameLayout) {
                val container = parent.parent as? LinearLayout
                if (container != null && container.childCount == 3) {
                    val middle = container.getChildAt(1)
                    if (middle is FrameLayout && middle.childCount == 0) {
                        if (container.getChildAt(0) === parent) return parent
                        if (container.getChildAt(2) === parent) return null
                    }
                }
            }
            parent = parent.parent
        }
        return null
    }

    private fun collectImageViews(root: View, out: MutableList<ImageView>) {
        if (root is ImageView) out += root
        if (root is ViewGroup) {
            for (index in 0 until root.childCount) {
                collectImageViews(root.getChildAt(index), out)
            }
        }
    }

    private fun isPointInside(view: View, rawX: Float, rawY: Float): Boolean {
        val rect = Rect()
        return view.getGlobalVisibleRect(rect) &&
            rect.contains(rawX.toInt(), rawY.toInt())
    }

    private fun triggerIslandStateToggle(context: Context, kind: Int) {
        val app = context.applicationContext ?: context
        when (kind) {
            ISLAND_TOUCH_RINGER -> {
                val audio = app.getSystemService(AudioManager::class.java)
                val silent = miuiSilentMode(app)
                    ?: audio?.let { it.ringerMode != AudioManager.RINGER_MODE_NORMAL }
                    ?: return
                val nextSilent = !silent
                if (!nextSilent) clearPanelTimerState(dnd = false)
                if (!setMiuiSilentMode(app, nextSilent)) {
                    audio?.let {
                        runCatching {
                            it.setRingerMode(
                                if (nextSilent) {
                                    AudioManager.RINGER_MODE_SILENT
                                } else {
                                    AudioManager.RINGER_MODE_NORMAL
                                },
                            )
                        }
                    }
                }
            }
            ISLAND_TOUCH_DND -> {
                val notificationManager =
                    app.getSystemService(NotificationManager::class.java)
                val filter = runCatching {
                    notificationManager?.currentInterruptionFilter
                }.getOrNull() ?: 0
                val dnd = miuiDndMode(app)
                    ?: (filter != 0 && filter != NotificationManager.INTERRUPTION_FILTER_ALL)
                val nextDnd = !dnd
                if (!nextDnd) clearPanelTimerState(dnd = true)
                if (!setMiuiDndMode(app, nextDnd)) {
                    notificationManager?.let { manager ->
                        runCatching {
                            manager.setInterruptionFilter(
                                if (nextDnd) {
                                    NotificationManager.INTERRUPTION_FILTER_PRIORITY
                                } else {
                                    NotificationManager.INTERRUPTION_FILTER_ALL
                                },
                            )
                        }.onFailure { error ->
                            moduleRef?.let { logError(it, "DND toggle failed: ${error.message}") }
                        }
                    }
                }
            }
            ISLAND_TOUCH_PANEL -> {
                if (nativeVolumeWindowEnabled()) {
                    showNativeVolumePanel()
                }
                return
            }
        }
        mainHandler.postDelayed(
            {
                val context = appContext ?: return@postDelayed
                val stream = lastStreamType.takeIf { it in 0..12 } ?: AudioManager.STREAM_MUSIC
                postVolume(context, stream, forceRefresh = true)
            },
            60L,
        )
    }

    private fun hookClassLoaderDiscovery(module: XposedModule, base: ClassLoader) {
        val names = listOf(
            "dalvik.system.BaseDexClassLoader",
            "dalvik.system.PathClassLoader",
            "dalvik.system.DexClassLoader",
            "dalvik.system.DelegateLastClassLoader",
        )
        names.forEach { name ->
            runCatching {
                val type = Class.forName(name, false, base)
                type.declaredConstructors.forEach { constructor ->
                    module.profiledHook("VolumeIslandHook", constructor).intercept { chain ->
                        val result = chain.proceed()
                        val loader = chain.thisObject as? ClassLoader
                        if (loader != null) tryHookStockWindowLoader(module, loader)
                        result
                    }
                }
            }
        }
    }

    private fun hookStockClassLoad(module: XposedModule, base: ClassLoader) {
        runCatching {
            val type = Class.forName("dalvik.system.BaseDexClassLoader", false, base)
            val method = type.getDeclaredMethod("findClass", String::class.java)
                .apply { isAccessible = true }
            module.profiledHook("VolumeIslandHook", method).intercept { chain ->
                val className = chain.args.getOrNull(0) as? String
                val result = chain.proceed()
                if (className == STOCK_VOLUME_PANEL_CLASS) {
                    val loader = chain.thisObject as? ClassLoader
                    if (loader != null) tryHookStockWindowLoader(module, loader)
                }
                result
            }
        }
    }

    private fun tryHookStockWindowLoader(module: XposedModule, loader: ClassLoader): Boolean {
        HookUtils.discoverPluginLoader(module, loader)
        if (hookedStockLoaders.containsKey(loader)) return true
        val controller = runCatching { loader.loadClass(STOCK_VOLUME_PANEL_CLASS) }.getOrNull()
            ?: return false
        val definingLoader = controller.classLoader ?: loader
        runCatching { hookDynamicIslandUi(module, definingLoader) }
        runCatching { hookNativeSilentDndIsland(module, definingLoader) }
        if (hookedStockLoaders.containsKey(definingLoader)) return true
        val installed = hookStockVolumeWindow(module, definingLoader)
        if (installed) {
            hookedStockLoaders[definingLoader] = true
            stockWindowHooked = true
            log(module) {
                "stock volume window hooked via discovered ${definingLoader.javaClass.name}"
            }
        }
        return installed
    }

    private fun scheduleStockWindowHook(module: XposedModule, app: Context, attempt: Int) {
        if (stockWindowHooked || attempt > 40) {
            if (!stockWindowHooked) {
                logError(
                    module,
                    "stock volume window hook unavailable after retries: ${stockWindowHookError?.message}",
                )
            }
            return
        }
        val loaders = buildList {
            baseClassLoader?.let(::add)
            runCatching { Thread.currentThread().contextClassLoader }.getOrNull()?.let(::add)
            runCatching { app.classLoader }.getOrNull()?.let(::add)
            (pluginClassLoader ?: runCatching {
                app.createPackageContext("miui.systemui.plugin", 0).classLoader
            }.getOrNull())?.let {
                pluginClassLoader = it
                add(it)
            }
        }.distinct()
        val installed = loaders.any { loader -> tryHookStockWindowLoader(module, loader) }
        if (installed) return
        if (stockWindowHookError == null) {
            stockWindowHookError = ClassNotFoundException(STOCK_VOLUME_PANEL_CLASS)
        }
        mainHandler.postDelayed(
            { scheduleStockWindowHook(module, app, attempt + 1) },
            750L,
        )
    }

    private fun hookDeviceNotificationIsland(module: XposedModule, classLoader: ClassLoader) {
        val type = classLoader.loadClass(DEVICE_NOTIFICATION_LISTENER_CLASS)
        if (!hookedDeviceNotificationClasses.add(type)) return
        val method = type.declaredMethods.firstOrNull { candidate ->
            candidate.name == "setStatus" && candidate.parameterCount == 3
        } ?: return
        module.profiledHook("VolumeIslandHook", method).intercept { chain ->
            val bundle = chain.args.getOrNull(2) as? Bundle
            val suppress = ConfigManager.getBoolean(PREF_ENABLED, false) &&
                ConfigManager.getBoolean(PREF_HIDE_NATIVE_SILENT_DND, true) &&
                bundle?.getString("notifyId") == "vol_island_notify"
            if (suppress) {
                return@intercept null
            }
            chain.proceed()
        }
        log(module) { "device notification volume island suppression installed" }
    }

    private fun hookNativeSilentDndIsland(module: XposedModule, classLoader: ClassLoader) {
        runCatching {
            val controller = classLoader.loadClass(STOCK_VOLUME_PANEL_CLASS)
            if (!hookedNativeSilentDndClasses.add(controller)) return
            val method = controller.declaredMethods.firstOrNull { candidate ->
                candidate.name == "showToastInStatusBar" && candidate.parameterCount == 5
            } ?: return
            module.profiledHook("VolumeIslandHook", method).intercept { chain ->
                val suppress = ConfigManager.getBoolean(PREF_ENABLED, false) &&
                    ConfigManager.getBoolean(PREF_HIDE_NATIVE_SILENT_DND, true)
                val kind = chain.args.getOrNull(2) as? String
                if (suppress && kind in NATIVE_SILENT_DND_KINDS) {
                    return@intercept null
                }
                chain.proceed()
            }
            log(module) {
                "native silent/DND island hook installed on ${controller.simpleName} " +
                    "(${method.name})"
            }
        }.onFailure {
            logError(module, "native silent/DND island hook failed: ${it.message}")
        }
    }

    private fun hookStockVolumeWindow(module: XposedModule, classLoader: ClassLoader): Boolean {
        return runCatching {
            val controller = classLoader.loadClass(
                STOCK_VOLUME_PANEL_CLASS,
            )
            if (stockFieldsFor(controller) == null) {
                throw NoSuchFieldException("volume panel dialog fields")
            }
            val methods = buildList {
                runCatching { controller.getMethod("showH", Int::class.java) }
                    .getOrNull()?.let(::add)
                runCatching {
                    controller.getDeclaredMethod("showVolumePanelH", Int::class.java)
                        .apply { isAccessible = true }
                }.getOrNull()?.let(::add)
            }.distinct()
            methods.forEach { method ->
                module.profiledHook("VolumeIslandHook", method).intercept { chain ->
                    val result = chain.proceed()
                    if (!creatingEmbeddedVolumeController &&
                        chain.thisObject !== embeddedVolumeController
                    ) {
                        chain.thisObject?.let {
                            stockPanelController = WeakReference(it)
                        }
                        applyStockWindowVisibility(chain.thisObject)
                    }
                    result
                }
            }
            runCatching {
                val dismiss = controller.getMethod("dismissH", Int::class.javaPrimitiveType)
                module.profiledHook("VolumeIslandHook", dismiss).intercept { chain ->
                    val result = chain.proceed()
                    nativePanelSession = false
                    result
                }
            }
            runCatching {
                controller.declaredConstructors.forEach { constructor ->
                    module.profiledHook("VolumeIslandHook", constructor).intercept { chain ->
                        val result = chain.proceed()
                        if (!creatingEmbeddedVolumeController) {
                            chain.thisObject?.let {
                                stockPanelController = WeakReference(it)
                            }
                        }
                        result
                    }
                }
            }
            true
        }.getOrElse {
            stockWindowHookError = it
            false
        }
    }

    private fun applyStockWindowVisibility(host: Any?) {
        val window = stockWindowOf(host) ?: return
        val app = appContext ?: return
        if (shouldHideStock(app)) hideStockWindow(window) else restoreHiddenStockWindow(window)
    }

    private data class StockFields(
        val needShowDialog: Field,
        val dialogController: Field,
        val dialog: Field,
    )

    private fun stockFieldsFor(type: Class<*>): StockFields? {
        stockFieldsByClass[type]?.let { return it }
        return runCatching {
            val needShow = type.getDeclaredField("mNeedShowDialog").apply { isAccessible = true }
            val dialogController = type.getDeclaredField("mVolumePanelDialogController")
                .apply { isAccessible = true }
            val dialog = dialogController.type.getDeclaredField("mVolumePanelDialog")
                .apply { isAccessible = true }
            StockFields(needShow, dialogController, dialog).also { stockFieldsByClass[type] = it }
        }.getOrNull()
    }

    private fun stockWindowOf(host: Any?): Window? = runCatching {
        if (host == null) return@runCatching null
        val fields = stockFieldsFor(host.javaClass) ?: return@runCatching null
        if (fields.needShowDialog.getBoolean(host) != true) return@runCatching null
        val dialogController = fields.dialogController.get(host) ?: return@runCatching null
        val dialog = fields.dialog.get(dialogController) as? Dialog ?: return@runCatching null
        dialog.window
    }.getOrNull()

    private fun showNativeVolumePanel(): Boolean {
        if (!nativeVolumeWindowEnabled()) return false
        val controller = stockPanelController?.get()
        if (controller == null) {
            moduleRef?.let { logError(it, "native volume panel controller unavailable") }
            return false
        }
        forceStockPanelVisibleUntil =
            SystemClock.uptimeMillis() + STOCK_PANEL_VISIBLE_GRACE_MS
        // The stock window can have been alpha-hidden on an ordinary volume
        // change. Restore its real visibility before starting a fresh show;
        // otherwise showH can early-return against the hidden window state and
        // leave the expanded content half-laid-out.
        stockWindowOf(controller)?.let { restoreHiddenStockWindow(it) }
        // Initialize the stock panel in its expanded form before its window is
        // attached. Showing first and expanding afterwards lets the collapsed show
        // animation and the expanded layout fight each other.
        runCatching { applyNativeVolumePanelExpanded(controller, force = true) }
        val shown = runCatching {
            controller.javaClass
                .getMethod("showH", Int::class.javaPrimitiveType)
                .invoke(controller, 0)
        }
        if (shown.isFailure) {
            forceStockPanelVisibleUntil = 0L
            nativePanelSession = false
            moduleRef?.let {
                logError(it, "native volume panel show failed: ${shown.exceptionOrNull()?.message}")
            }
            return false
        }
        nativePanelSession = true
        runCatching {
            applyNativeVolumePanelExpanded(controller)
            refreshNativeVolumeWindow(controller)
        }
        // Showing the system dialog can go through its lazy re-init path. The first
        // update can land before the window is inflated, and a later update without
        // the force flag is a no-op because mExpanded is already true, leaving the
        // stock content half-way between its collapsed and expanded layouts. Force
        // a fresh expanded layout after the dialog has been attached.
        mainHandler.postDelayed({
            if (isStockPanelForcedVisible() && nativeVolumeWindowEnabled()) {
                runCatching {
                    applyNativeVolumePanelExpanded(controller, force = true)
                    refreshNativeVolumeWindow(controller)
                }
            }
        }, 350L)
        mainHandler.postDelayed({
            if (isStockPanelForcedVisible() && nativeVolumeWindowEnabled()) {
                runCatching {
                    applyNativeVolumePanelExpanded(controller, force = true)
                    refreshNativeVolumeWindow(controller)
                }
            }
        }, 900L)
        cancelIsland()
        return true
    }

    private fun applyNativeVolumePanelExpanded(controller: Any, force: Boolean = false) {
        controller.javaClass
            .getMethod(
                "updateExpandedH",
                Boolean::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType,
            )
            .invoke(controller, true, false, force)
    }

    private fun refreshNativeVolumeWindow(controller: Any) {
        runCatching {
            controller.javaClass
                .getMethod("updateVolumePanelSize")
                .invoke(controller)
        }
        val window = stockWindowOf(controller) ?: return
        val decor = window.decorView
        decor.requestLayout()
        decor.invalidate()
    }

    private fun shouldHideStock(app: Context): Boolean {
        if (!ConfigManager.getBoolean(PREF_ENABLED, false)) return false
        // In native-window mode the stock panel stays hidden for ordinary volume
        // changes, but an explicit tap on the volume island must be allowed to show
        // and expand it. Keep it visible for the whole native panel session.
        if (isStockPanelForcedVisible() || nativePanelSession) return false
        if (!ConfigManager.getBoolean(PREF_HIDE_STOCK, false)) return false
        val landscape = app.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        return !(ConfigManager.getBoolean(PREF_STOCK_LANDSCAPE, false) && landscape)
    }

    private fun hideStockWindow(window: Window) {
        val current = hiddenStockWindow?.get()
        if (current !== window) {
            restoreHiddenStockWindow()
            val attributes = window.attributes
            hiddenStockAlpha = attributes.alpha
            hiddenStockFlags = attributes.flags
            hiddenStockWindow = WeakReference(window)
        }
        val attributes = window.attributes
        val flags = (attributes.flags and -19) or 16
        if (attributes.alpha != 0f || attributes.flags != flags) {
            attributes.alpha = 0f
            attributes.flags = flags
            window.setAttributes(attributes)
        }
    }

    private fun restoreHiddenStockWindow(window: Window? = hiddenStockWindow?.get()) {
        if (window == null || hiddenStockWindow?.get() !== window) {
            hiddenStockWindow = null
            return
        }
        val attributes = window.attributes
        val flags = (attributes.flags and -19) or (hiddenStockFlags and 18)
        if (attributes.alpha != hiddenStockAlpha || attributes.flags != flags) {
            attributes.alpha = hiddenStockAlpha
            attributes.flags = flags
            window.setAttributes(attributes)
        }
        hiddenStockWindow = null
    }

    private fun updateStockWindowVisibility() {
        val app = appContext ?: return
        val window = hiddenStockWindow?.get() ?: return
        if (shouldHideStock(app)) hideStockWindow(window) else restoreHiddenStockWindow(window)
    }

    private fun initialize(context: Context, module: XposedModule) {
        synchronized(this) {
            if (registered) return
            val app = context.applicationContext ?: context
            appContext = app
            moduleRef = module
            IslandDispatcher.register(app, module)
            val filter = IntentFilter().apply {
                addAction(ACTION_RINGER_MODE_CHANGED)
                addAction(ACTION_INTERRUPTION_FILTER_CHANGED)
                addAction(ACTION_CONFIGURATION_CHANGED)
            }
            if (Build.VERSION.SDK_INT >= 33) {
                app.registerReceiver(volumeReceiver, filter, Context.RECEIVER_EXPORTED)
                app.registerReceiver(
                    panelReceiver,
                    IntentFilter(ACTION_PANEL),
                    Context.RECEIVER_NOT_EXPORTED,
                )
            } else {
                @Suppress("DEPRECATION")
                app.registerReceiver(volumeReceiver, filter)
                @Suppress("DEPRECATION")
                app.registerReceiver(panelReceiver, IntentFilter(ACTION_PANEL))
            }
            registered = true
            syncModeFeedbackBaseline(app)
            log(module) { "volume receiver registered, enabled=${ConfigManager.getBoolean(PREF_ENABLED, false)}" }
            scheduleStockWindowHook(module, app, 0)
        }
    }

    override fun onConfigChanged() {
        mainHandler.post {
            val host = panelHost()
            val previousHost = lastPanelHost
            lastPanelHost = host
            if (previousHost != null && previousHost != host) {
                forceStockPanelVisibleUntil = 0L
                nativePanelSession = false
                stockPanelController?.get()?.let { controller ->
                    runCatching {
                        controller.javaClass
                            .getMethod("dismissH", Int::class.javaPrimitiveType)
                            .invoke(controller, 0)
                    }
                }
                restoreFocusBackground()
                restoreFocusCardEffects()
                cancelIsland()
                return@post
            }
            val enabled = ConfigManager.getBoolean(PREF_ENABLED, false)
            if (!enabled) {
                clearModeFeedback()
                lastKnownSilentMode = null
                lastKnownDndMode = null
                cancelIsland()
            } else {
                appContext?.let { app ->
                    syncModeFeedbackBaseline(app)
                }
            }
            updateStockWindowVisibility()
        }
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val enabled = ConfigManager.getBoolean(PREF_ENABLED, false)
            when (intent.action) {
                ACTION_RINGER_MODE_CHANGED,
                ACTION_INTERRUPTION_FILTER_CHANGED,
                -> {
                    if (!enabled) return
                    val app = context.applicationContext ?: context
                    readModeStates(app)?.let { (silent, dnd) ->
                        updateModeFeedback(app, silent, dnd)
                    }
                }
                ACTION_CONFIGURATION_CHANGED -> mainHandler.post { updateStockWindowVisibility() }
            }
        }
    }

    private val panelReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ACTION_PANEL) return
            if (!ConfigManager.getBoolean(PREF_ENABLED, false)) return
            val app = context.applicationContext ?: context
            val panelKind = intent.getStringExtra(EXTRA_PANEL_KIND)
            if (panelKind == "native") {
                if (nativeVolumeWindowEnabled()) showNativeVolumePanel()
                return
            }
            val audioManager = app.getSystemService(AudioManager::class.java) ?: return
            when (panelKind) {
                "set" -> {
                    val stream = intent.getIntExtra(EXTRA_PANEL_STREAM, AudioManager.STREAM_MUSIC)
                    val percent = intent.getIntExtra(EXTRA_PANEL_SET, -1)
                    if (percent in 0..100 && stream in 0..12) {
                        val maxVolume = runCatching { audioManager.getStreamMaxVolume(stream) }
                            .getOrDefault(0)
                        val minVolume = runCatching { audioManager.getStreamMinVolume(stream) }
                            .getOrDefault(0)
                        if (maxVolume > minVolume) {
                            val target = (minVolume +
                                (maxVolume - minVolume) * percent / 100f).roundToInt()
                                .coerceIn(minVolume, maxVolume)
                            runCatching { audioManager.setStreamVolume(stream, target, 0) }
                            postAnimatedVolume(app, stream)
                        }
                    }
                }
                "toggle_silent" -> {
                    stopBarAnimation()
                    val silent = readModeStates(app)?.first
                        ?: (audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL)
                    if (silent) clearPanelTimerState(dnd = false)
                    if (!setMiuiSilentMode(app, !silent)) {
                        runCatching {
                            audioManager.setRingerMode(
                                if (!silent) {
                                    AudioManager.RINGER_MODE_SILENT
                                } else {
                                    AudioManager.RINGER_MODE_NORMAL
                                },
                            )
                        }
                    }
                    val stream = lastStreamType.takeIf { it in 0..12 }
                        ?: AudioManager.STREAM_MUSIC
                    postVolume(app, stream, forceRefresh = true)
                }
                "toggle_dnd" -> {
                    stopBarAnimation()
                    val dnd = readModeStates(app)?.second ?: false
                    if (dnd) clearPanelTimerState(dnd = true)
                    if (!setMiuiDndMode(app, !dnd)) {
                        val notificationManager =
                            app.getSystemService(NotificationManager::class.java)
                        runCatching {
                            notificationManager?.setInterruptionFilter(
                                if (!dnd) {
                                    NotificationManager.INTERRUPTION_FILTER_PRIORITY
                                } else {
                                    NotificationManager.INTERRUPTION_FILTER_ALL
                                },
                            )
                        }
                    }
                    val stream = lastStreamType.takeIf { it in 0..12 }
                        ?: AudioManager.STREAM_MUSIC
                    postVolume(app, stream, forceRefresh = true)
                }
                "timer" -> {
                    val minutes = intent.getIntExtra(EXTRA_PANEL_TIMER_MINUTES, -1)
                    if (minutes >= 0) {
                        val dnd = intent.getBooleanExtra(EXTRA_PANEL_TIMER_DND, false)
                        applyPanelTimer(app, dnd, minutes)
                        val stream = lastStreamType.takeIf { it in 0..12 }
                            ?: AudioManager.STREAM_MUSIC
                        postVolume(app, stream, forceRefresh = true)
                    }
                }
            }
        }
    }

    private fun panelIntent(
        context: Context,
        code: Int,
        kind: String,
        stream: Int = AudioManager.STREAM_MUSIC,
        setPercent: Int = -1,
        timerDnd: Boolean = false,
        timerMinutes: Int = -1,
    ): PendingIntent {
        val intent = Intent(ACTION_PANEL)
            .setPackage(context.packageName)
            .putExtra(EXTRA_PANEL_KIND, kind)
            .putExtra(EXTRA_PANEL_STREAM, stream)
            .putExtra(EXTRA_PANEL_SET, setPercent)
            .putExtra(EXTRA_PANEL_TIMER_DND, timerDnd)
            .putExtra(EXTRA_PANEL_TIMER_MINUTES, timerMinutes)
        return PendingIntent.getBroadcast(
            context,
            code,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun postAnimatedVolume(context: Context, requestedStream: Int) {
        if (nativePanelSession && !isStockPanelDialogShowing()) {
            nativePanelSession = false
        }
        if (nativePanelSession) return
        if (panelSliderDragging) return
        val app = context.applicationContext ?: context
        val audioManager = app.getSystemService(AudioManager::class.java) ?: return
        val stream = if (requestedStream in 0..12) requestedStream else AudioManager.STREAM_MUSIC
        val maxVolume = runCatching { audioManager.getStreamMaxVolume(stream) }.getOrDefault(0)
        val minVolume = runCatching { audioManager.getStreamMinVolume(stream) }.getOrDefault(0)
        if (maxVolume <= minVolume) return
        val volume = audioManager.getStreamVolume(stream).coerceIn(minVolume, maxVolume)
        val target = (((volume - minVolume).toFloat() / (maxVolume - minVolume)) * 100f)
            .roundToInt().coerceIn(0, 100)
        val numberStyle = ConfigManager.getBoolean(PREF_NUMBER_STYLE, false)
        val hideStock = ConfigManager.getBoolean(PREF_HIDE_STOCK, false)
        val stockLandscape = ConfigManager.getBoolean(PREF_STOCK_LANDSCAPE, false)
        if (numberStyle || modeFeedback != null || (hideStock && stockLandscape &&
                app.resources.configuration.orientation ==
                android.content.res.Configuration.ORIENTATION_LANDSCAPE)
        ) {
            stopBarAnimation()
            postVolume(app, stream, forceRefresh = true)
            return
        }
        if (barAnimationRunnable != null && barAnimationTarget == target &&
            barAnimationStream == stream
        ) {
            return
        }
        stopBarAnimation()
        val now = SystemClock.uptimeMillis()
        val recent = lastShownAt > 0L &&
            now - lastShownAt <= ISLAND_TIMEOUT_SECONDS * 1_000L + 1_000L
        val start = if (recent && stream == lastStreamType && animatedBarPercent >= 0f) {
            animatedBarPercent
        } else {
            target.toFloat()
        }
        if (!recent || stream != lastStreamType || start.roundToInt() == target) {
            animatedBarPercent = target.toFloat()
            postVolume(app, stream, forceRefresh = true)
            return
        }
        val token = ++barAnimationToken
        barAnimationTarget = target
        barAnimationStream = stream
        var lastFramePercent = start.roundToInt()
        postVolume(
            app,
            stream,
            forceRefresh = true,
            barProgressOverride = lastFramePercent,
            reusePanel = true,
        )
        if (barAnimationToken != token) return
        val startAt = SystemClock.uptimeMillis()
        val runnable = object : Runnable {
            override fun run() {
                if (barAnimationToken != token) return
                val elapsed = SystemClock.uptimeMillis() - startAt
                val fraction = (elapsed.toFloat() / BAR_ANIMATION_DURATION_MS).coerceIn(0f, 1f)
                val eased = fraction * fraction * (3f - 2f * fraction)
                val current = start + (target - start) * eased
                animatedBarPercent = current
                if (fraction >= 1f) {
                    barAnimationRunnable = null
                    postVolume(app, stream, forceRefresh = true)
                    return
                }
                val intCurrent = current.roundToInt()
                if (intCurrent != lastFramePercent) {
                    lastFramePercent = intCurrent
                    postVolume(
                        app,
                        stream,
                        forceRefresh = true,
                        barProgressOverride = intCurrent,
                        reusePanel = true,
                    )
                }
                mainHandler.postDelayed(this, BAR_ANIMATION_FRAME_MS)
            }
        }
        barAnimationRunnable = runnable
        mainHandler.postDelayed(runnable, BAR_ANIMATION_FRAME_MS)
    }

    private fun stopBarAnimation() {
        barAnimationRunnable?.let { mainHandler.removeCallbacks(it) }
        barAnimationRunnable = null
        barAnimationToken++
    }

    private fun postVolume(
        context: Context,
        requestedStream: Int,
        forceRefresh: Boolean = false,
        barProgressOverride: Int? = null,
        reusePanel: Boolean = false,
    ) {
        if (nativePanelSession && !isStockPanelDialogShowing()) {
            nativePanelSession = false
        }
        if (nativePanelSession) return
        if (panelSliderDragging) return
        val app = context.applicationContext ?: context
        val audioManager = app.getSystemService(AudioManager::class.java) ?: return
        val stream = if (requestedStream in 0..12) requestedStream else AudioManager.STREAM_MUSIC
        val maxVolume = runCatching { audioManager.getStreamMaxVolume(stream) }.getOrDefault(0)
        val minVolume = runCatching { audioManager.getStreamMinVolume(stream) }.getOrDefault(0)
        if (maxVolume <= minVolume) return
        val volume = audioManager.getStreamVolume(stream).coerceIn(minVolume, maxVolume)
        val fraction = (volume - minVolume).toFloat() / (maxVolume - minVolume)
        val percent = (fraction * 100f).roundToInt().coerceIn(0, 100)
        val numberStyle = ConfigManager.getBoolean(PREF_NUMBER_STYLE, false)
        val smallOutline = ConfigManager.getBoolean(PREF_SMALL_OUTLINE, false)
        val hideStock = ConfigManager.getBoolean(PREF_HIDE_STOCK, false)
        val stockLandscape = ConfigManager.getBoolean(PREF_STOCK_LANDSCAPE, false)
        val panel = ConfigManager.getBoolean(PREF_PANEL, false)
        val panelHostMode = panelHost()
        val useModulePanel = panel && panelHostMode != PANEL_HOST_SYSTEM
        val useSystemPanelWindow = panel && panelHostMode == PANEL_HOST_SYSTEM
        val ringerOptions = ConfigManager.getBoolean(PREF_RINGER_OPTIONS, true)
        if (hideStock && stockLandscape &&
            app.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
        ) {
            // HyperIsland falls back to the stock volume UI in landscape.
            return
        }
        val now = SystemClock.uptimeMillis()
        if (!forceRefresh && stream == lastStreamType && percent == lastPercent &&
            now - lastShownAt < 150L
        ) return
        if (barProgressOverride == null) {
            if (barAnimationRunnable != null) stopBarAnimation()
            animatedBarPercent = percent.toFloat()
        }

        val (silent, dnd) = readModeStates(app) ?: return
        updateModeFeedback(app, silent, dnd)
        val ringing = !silent
        val moduleContext = app.moduleContext()
        val ringingLabel = moduleContext.getString(R.string.volume_island_ringing)
        val silentLabel = moduleContext.getString(R.string.volume_island_silent)
        val dndLabel = moduleContext.getString(R.string.volume_island_dnd)
        val stateLabel = when {
            !ringerOptions -> moduleContext.getString(R.string.volume_island_volume_label)
            dnd -> dndLabel
            ringing -> ringingLabel
            else -> silentLabel
        }
        val percentText = moduleContext.getString(R.string.volume_island_percent, percent)
        val ringerIcon = if (ringing) {
            systemPluginIcon(
                R.drawable.ic_volume_island_native_ringing,
                "lottie_silent_mode_off",
                "miui_statuebar_silent_mode_off",
            )
        } else {
            systemPluginIcon(
                R.drawable.ic_volume_island_native_silent,
                "lottie_silent_mode_on",
                "miui_statusbar_silent_mode_on",
            )
        }
        // The collapsed island bar is horizontal (72x24); the expanded panel
        // uses the full three-column native layout.
        val barIcon = volumeBarIcon(
            (barProgressOverride ?: percent).coerceIn(0, 100),
            false,
            moduleContext,
        )
        val showPercent = numberStyle
        val priorityValue = ConfigManager.getString(PREF_PRIORITY, "system")
        val priority = when (priorityValue) {
            "low" -> 0
            "high" -> 2
            "top" -> 3
            "max" -> 3
            else -> 1
        }
        val bypassScene = priorityValue == "max"
        val currentPanelKey = if (useModulePanel) {
            PanelCacheKey(
                mediaPercent = percentForStream(audioManager, AudioManager.STREAM_MUSIC),
                ringPercent = percentForStream(audioManager, AudioManager.STREAM_RING),
                alarmPercent = percentForStream(audioManager, AudioManager.STREAM_ALARM),
                silent = silent,
                dnd = dnd,
                ringerOptions = ringerOptions,
            )
        } else {
            null
        }
        val panelViews = if (useModulePanel) {
            if (reusePanel && currentPanelKey == panelCacheKey) {
                panelCacheViews
            } else {
                runCatching {
                    buildVolumePanel(
                        app = app,
                        moduleContext = moduleContext,
                        ringerOptions = ringerOptions,
                        audioManager = audioManager,
                    )
                }.getOrNull().also { built ->
                    panelCacheKey = currentPanelKey
                    panelCacheViews = built
                }
            }
        } else {
            panelCacheKey = null
            panelCacheViews = null
            null
        }

        val feedback = modeFeedback
        try {
            val posted = IslandDispatcher.post(
                app,
                IslandRequest(
                    title = stateLabel,
                    content = feedback?.text ?: if (showPercent) percentText else "",
                    bigIslandLeftTitle = VOLUME_ISLAND_MARKER,
                    // The left text slot is replaced at runtime with a second
                    // icon container; the small island and focus card keep
                    // their normal state label/icon.
                    icon = ringerIcon,
                    focusIcon = ringerIcon,
                    bigIslandRightImage = when {
                        feedback != null -> null
                        numberStyle -> null
                        else -> barIcon
                    },
                    highlightColor = feedback?.color,
                    showRightHighlightColor = feedback != null,
                    smallIslandProgressPercent = if (smallOutline) percent else null,
                    notifId = NOTIF_ID,
                    timeoutSecs = if (useModulePanel) 5 else ISLAND_TIMEOUT_SECONDS,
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
                    contentIntent = if (useSystemPanelWindow) {
                        panelIntent(app, PANEL_NATIVE_REQUEST_CODE, "native")
                    } else {
                        null
                    },
                    focusTitle = stateLabel,
                    focusContent = if (showPercent) percentText else "",
                    notificationOnlyAlertOnce = true,
                    notificationSilent = true,
                    bypassSceneBehavior = bypassScene,
                    // HyperIsland passes the volume panel as j72.M
                    // (focusIslandExpandRemoteViews), not as focusRemoteViews.
                    // Passing it as the main focus card makes it a clipped overlay
                    // instead of the island's expanded content.
                    focusIslandExpandRemoteViews = panelViews,
                    islandOnly = !useModulePanel,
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

    private fun volumeBarIcon(percent: Int, vertical: Boolean, context: Context): Icon {
        val value = percent.coerceIn(0, 100)
        val dpi = context.resources.displayMetrics.densityDpi
        val key = "$value:$vertical:$dpi"
        return volumeBarCache.get(key) ?: run {
            Icon.createWithBitmap(volumeBarBitmap(value, vertical, context)).also {
                volumeBarCache.put(key, it)
            }
        }
    }

    private fun volumeBarBitmap(percent: Int, vertical: Boolean, context: Context): Bitmap {
        val value = percent.coerceIn(0, 100)
        val metrics = context.resources.displayMetrics
        val density = metrics.density.coerceAtLeast(1f)
        val widthPx = (if (vertical) 24f else 72f) * density
        val heightPx = (if (vertical) 72f else 24f) * density
        val bitmap = Bitmap.createBitmap(
            widthPx.roundToInt(),
            heightPx.roundToInt(),
            Bitmap.Config.ARGB_8888,
        )
        bitmap.density = metrics.densityDpi
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = Color.WHITE
        paint.alpha = 88
        val d = density
        if (vertical) {
            canvas.drawRoundRect(RectF(8f * d, 3f * d, 16f * d, 69f * d), 4f * d, 4f * d, paint)
            val height = 66f * d * value / 100f
            if (height > 0f) {
                paint.alpha = 255
                val radius = min(4f * d, height / 2f)
                canvas.drawRoundRect(
                    RectF(8f * d, 69f * d - height, 16f * d, 69f * d),
                    radius,
                    radius,
                    paint,
                )
            }
        } else {
            canvas.drawRoundRect(RectF(3f * d, 8f * d, 69f * d, 16f * d), 4f * d, 4f * d, paint)
            val width = 66f * d * value / 100f
            if (width > 0f) {
                paint.alpha = 255
                val radius = min(4f * d, width / 2f)
                canvas.drawRoundRect(
                    RectF(3f * d, 8f * d, 3f * d + width, 16f * d),
                    radius,
                    radius,
                    paint,
                )
            }
        }
        return bitmap
    }

    private fun percentForStream(audioManager: AudioManager, stream: Int): Int {
        val maxVolume = runCatching { audioManager.getStreamMaxVolume(stream) }.getOrDefault(0)
        val minVolume = runCatching { audioManager.getStreamMinVolume(stream) }.getOrDefault(0)
        if (maxVolume <= minVolume) return 0
        val volume = runCatching { audioManager.getStreamVolume(stream) }
            .getOrDefault(minVolume)
            .coerceIn(minVolume, maxVolume)
        return (((volume - minVolume).toFloat() / (maxVolume - minVolume)) * 100f)
            .roundToInt().coerceIn(0, 100)
    }

    private fun panelColumnIcon(stream: Int, active: Boolean): Int = when (stream) {
        AudioManager.STREAM_RING -> if (active) {
            R.drawable.ic_volume_panel_ring_active
        } else {
            R.drawable.ic_volume_panel_ring_muted
        }
        AudioManager.STREAM_ALARM -> if (active) {
            R.drawable.ic_volume_panel_alarm_active
        } else {
            R.drawable.ic_volume_panel_alarm_muted
        }
        else -> if (active) {
            R.drawable.ic_volume_panel_media_active
        } else {
            R.drawable.ic_volume_panel_media_muted
        }
    }

    private fun panelColumnActive(stream: Int, percent: Int, silent: Boolean): Boolean =
        percent > 0 && (stream != AudioManager.STREAM_RING || !silent)

    private fun panelColumnHeight(context: Context, percent: Int): Int {
        val density = context.resources.displayMetrics.density
        return (172f * density * percent.coerceIn(0, 100) / 100f).roundToInt().coerceAtLeast(0)
    }

    private fun panelBandIds(stream: Int): List<Int> = when (stream) {
        AudioManager.STREAM_RING -> listOf(
            R.id.volume_panel_band_ring_0,
            R.id.volume_panel_band_ring_1,
            R.id.volume_panel_band_ring_2,
            R.id.volume_panel_band_ring_3,
            R.id.volume_panel_band_ring_4,
        )
        AudioManager.STREAM_ALARM -> listOf(
            R.id.volume_panel_band_alarm_0,
            R.id.volume_panel_band_alarm_1,
            R.id.volume_panel_band_alarm_2,
            R.id.volume_panel_band_alarm_3,
            R.id.volume_panel_band_alarm_4,
        )
        else -> listOf(
            R.id.volume_panel_band_media_0,
            R.id.volume_panel_band_media_1,
            R.id.volume_panel_band_media_2,
            R.id.volume_panel_band_media_3,
            R.id.volume_panel_band_media_4,
        )
    }

    private fun buildVolumePanel(
        app: Context,
        moduleContext: Context,
        ringerOptions: Boolean,
        audioManager: AudioManager,
    ): RemoteViews? {
        val views = RemoteViews(moduleContext.packageName, R.layout.focus_volume_island_panel)
        val states = readModeStates(app) ?: (false to false)
        val silent = states.first
        val dnd = states.second
        for (column in panelColumns) {
            val percent = percentForStream(audioManager, column.stream)
            views.setViewLayoutHeight(
                column.fillId,
                panelColumnHeight(moduleContext, percent).toFloat(),
                TypedValue.COMPLEX_UNIT_PX,
            )
            views.setImageViewResource(
                column.iconId,
                panelColumnIcon(
                    column.stream,
                    panelColumnActive(column.stream, percent, silent),
                ),
            )
            val bandIds = panelBandIds(column.stream)
            val bandPercents = intArrayOf(100, 75, 50, 25, 0)
            for (index in bandIds.indices) {
                views.setOnClickPendingIntent(
                    bandIds[index],
                    panelIntent(
                        app,
                        0x56400 + column.stream * 5 + index,
                        "set",
                        stream = column.stream,
                        setPercent = bandPercents[index],
                    ),
                )
            }
        }
        views.setViewVisibility(
            R.id.volume_panel_footer,
            if (ringerOptions) View.VISIBLE else View.GONE,
        )
        if (ringerOptions) {
            views.setImageViewResource(
                R.id.volume_panel_silent_bg,
                if (silent) R.drawable.volume_panel_circle_active else R.drawable.volume_panel_circle_idle,
            )
            views.setImageViewResource(
                R.id.volume_panel_silent_icon,
                if (silent) {
                    R.drawable.ic_volume_island_native_silent
                } else {
                    R.drawable.ic_volume_island_native_ringing
                },
            )
            views.setImageViewResource(
                R.id.volume_panel_dnd_bg,
                if (dnd) R.drawable.volume_panel_circle_active else R.drawable.volume_panel_circle_idle,
            )
            views.setImageViewResource(
                R.id.volume_panel_dnd_icon,
                if (dnd) {
                    R.drawable.ic_volume_island_native_dnd
                } else {
                    R.drawable.ic_volume_island_native_dnd_off
                },
            )
            views.setOnClickPendingIntent(
                R.id.volume_panel_silent_button,
                panelIntent(app, 0x56300, "toggle_silent"),
            )
            views.setOnClickPendingIntent(
                R.id.volume_panel_dnd_button,
                panelIntent(app, 0x56301, "toggle_dnd"),
            )
            val timerMinutes = PANEL_TIMER_MINUTES
            val silentBands = intArrayOf(
                R.id.volume_panel_silent_timer_band_0,
                R.id.volume_panel_silent_timer_band_1,
                R.id.volume_panel_silent_timer_band_2,
                R.id.volume_panel_silent_timer_band_3,
                R.id.volume_panel_silent_timer_band_4,
            )
            val dndBands = intArrayOf(
                R.id.volume_panel_dnd_timer_band_0,
                R.id.volume_panel_dnd_timer_band_1,
                R.id.volume_panel_dnd_timer_band_2,
                R.id.volume_panel_dnd_timer_band_3,
                R.id.volume_panel_dnd_timer_band_4,
            )
            for (index in timerMinutes.indices) {
                views.setOnClickPendingIntent(
                    silentBands[index],
                    panelIntent(
                        app,
                        0x56600 + index,
                        "timer",
                        timerMinutes = timerMinutes[index],
                    ),
                )
                views.setOnClickPendingIntent(
                    dndBands[index],
                    panelIntent(
                        app,
                        0x56610 + index,
                        "timer",
                        timerDnd = true,
                        timerMinutes = timerMinutes[index],
                    ),
                )
            }
            applyPanelTimerRemoteState(views, moduleContext)
        }
        val nativeAvailable = !embeddedVolumePanelCreationFailed
        views.setViewVisibility(
            R.id.volume_panel_card,
            if (nativeAvailable) View.GONE else View.VISIBLE,
        )
        views.setViewVisibility(
            R.id.volume_panel_native_host,
            if (nativeAvailable) View.VISIBLE else View.GONE,
        )
        val panelHeightPx = (
            (if (nativeAvailable) {
                403f
            } else if (ringerOptions) {
                344f
            } else {
                208f
            }) * moduleContext.resources.displayMetrics.density
            ).roundToInt()
        views.setViewLayoutHeight(
            R.id.volume_panel_root,
            panelHeightPx.toFloat(),
            TypedValue.COMPLEX_UNIT_PX,
        )
        return views
    }

    private fun applyPanelTimerRemoteState(views: RemoteViews, context: Context) {
        val now = SystemClock.elapsedRealtime()
        val hint = runCatching {
            context.getString(R.string.volume_panel_timer_hint)
        }.getOrDefault("Slide to set timer")
        for (dnd in booleanArrayOf(false, true)) {
            val ids = timerViewIds(dnd)
            val endAt = if (dnd) dndTimerEndAt else silentTimerEndAt
            val rawIndex = if (dnd) dndTimerSegment else silentTimerSegment
            val active = endAt > now && rawIndex in 1..PANEL_TIMER_MINUTES.lastIndex
            val remainingMs = (endAt - now).coerceAtLeast(1L)
            views.setTextViewText(ids.textId, if (active) {
                formatTimerRemaining(remainingMs)
            } else {
                hint
            })
            views.setTextColor(
                ids.textId,
                if (active) Color.argb(0xC4, 0, 0, 0) else Color.WHITE,
            )
            views.setViewVisibility(ids.ticksId, View.GONE)
            views.setViewVisibility(ids.tooltipId, View.GONE)
            views.setViewVisibility(ids.thumbId, View.GONE)
            if (active) {
                val fraction = timerProgressFraction(remainingMs)
                views.setViewVisibility(ids.fillId, View.VISIBLE)
                views.setViewLayoutWidth(
                    ids.fillId,
                    fraction * 152f,
                    TypedValue.COMPLEX_UNIT_DIP,
                )
            } else {
                views.setViewVisibility(ids.fillId, View.GONE)
            }
        }
    }

    private fun cancelPanelTimerTouch() {
        timerTouchWindow = null
        timerTouchRoot = null
        timerTouchIndex = -1
        timerTouchWatchdog?.let { mainHandler.removeCallbacks(it) }
        timerTouchWatchdog = null
    }

    private fun cancelIsland() {
        val context = appContext ?: return
        mainHandler.post {
            cancelPanelTimerTouch()
            stopTimerCountdownTicker()
            stopBarAnimation()
            clearModeFeedback()
            animatedBarPercent = -1f
            panelCacheKey = null
            panelCacheViews = null
            IslandDispatcher.cancel(context, NOTIF_ID)
            lastStreamType = -1
            lastPercent = -1
            lastShownAt = 0L
        }
    }
}
