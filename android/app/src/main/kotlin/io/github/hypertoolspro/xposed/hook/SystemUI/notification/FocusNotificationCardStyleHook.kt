package io.github.hypertoolspro.xposed.hook

import android.os.Handler
import android.os.Looper
import io.github.hypertoolspro.xposed.ConfigManager
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam

/**
 * Experimental: make notification-shade focus notification rows use the same material/background
 * effects as normal notification rows.
 *
 * HyperOS keeps two effect maps in NotificationViewEffectHelper. The focus map uses
 * FocusNotification*Effect (a dedicated card material), while normal notifications use
 * NotificationRow*Effect. Swapping the focus map's values for the corresponding row effects makes
 * focus cards inherit the normal card background without touching the island's own content.
 *
 * Switch changes require the notification shade to rebind; restarting SystemUI guarantees it.
 */
internal object FocusNotificationCardStyleHook : BaseHook() {
    private const val TAG = "HyperTools[FocusNotificationCardStyle]"
    const val KEY_MATCH_NORMAL = "pref_focus_notification_match_normal"

    private const val HELPER_CLASS =
        "com.android.systemui.statusbar.notification.style.vieweffect.NotificationViewEffectHelper"
    private const val FOCUS_MAP_FIELD = "focusNotificationEffectsMap"
    private const val ROW_MAP_FIELD = "notificationRowEffectsMap"

    /** Focus effect name -> normal row effect name. */
    private val effectAliases = mapOf(
        "NORMAL" to "NORMAL",
        "NORMAL_FOCUS_CUSTOM_BG" to "NORMAL",
        "GLASS_FOCUS_CUSTOM_BG" to "GLASS",
        "BLUR" to "BLUR",
        "BLUR_FOCUS_ON_KEYGUARD" to "BLUR_ROW_ON_KEYGUARD",
        "GLASS" to "GLASS",
        "GLASS_FOCUS_ON_KEYGUARD" to "GLASS_ROW_ON_KEYGUARD",
        "GLASS_FOCUS_ON_KEYGUARD_LIGHT_WALL_PAPER" to "GLASS_ROW_ON_KEYGUARD_LIGHT_WALL_PAPER",
        "GLASS_FOCUS_FULL_AOD" to "GLASS_ROW_FULL_AOD",
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lock = Any()

    @Volatile private var moduleRef: XposedModule? = null
    @Volatile private var classLoader: ClassLoader? = null
    @Volatile private var focusMap: MutableMap<Any?, Any?>? = null
    @Volatile private var rowEffects: Map<String, Any> = emptyMap()
    @Volatile private var originalValues: Map<Any, Any?> = emptyMap()
    @Volatile private var mapsResolved = false
    @Volatile private var mapResolutionFailed = false

    override fun getTag() = TAG
    override val configChangeKey = KEY_MATCH_NORMAL

    override fun onInit(module: XposedModule, param: PackageLoadedParam) {
        moduleRef = module
        classLoader = param.defaultClassLoader
        // Load and patch immediately when enabled, before the first notification row binds.
        apply(module)
    }

    override fun onConfigChanged() {
        val module = moduleRef ?: return
        mainHandler.post { apply(module) }
    }

    private fun apply(module: XposedModule) {
        synchronized(lock) {
            if (!ConfigManager.getBoolean(KEY_MATCH_NORMAL, false)) {
                restore(module)
                return
            }
            if (!resolveMaps(module)) return
            val map = focusMap ?: return

            if (originalValues.isEmpty()) {
                val saved = linkedMapOf<Any, Any?>()
                for ((key, value) in map) {
                    val name = (key as? Enum<*>)?.name ?: continue
                    val target = effectAliases[name] ?: continue
                    if (rowEffects.containsKey(target)) saved[key as Any] = value
                }
                originalValues = saved
            }

            var changed = 0
            for ((key, _) in originalValues) {
                val name = (key as? Enum<*>)?.name ?: continue
                val target = effectAliases[name]?.let(rowEffects::get) ?: continue
                map[key] = target
                changed++
            }
            if (changed > 0) {
                log(module) { "focus notification cards now use normal row effects ($changed entries)" }
            }
        }
    }

    private fun restore(module: XposedModule) {
        val map = focusMap ?: return
        if (originalValues.isNotEmpty()) {
            map.putAll(originalValues)
            originalValues = emptyMap()
            log(module) { "restored focus notification effects" }
        }
    }

    private fun resolveMaps(module: XposedModule): Boolean {
        if (mapsResolved) return focusMap != null && rowEffects.isNotEmpty()
        if (mapResolutionFailed) return false
        val loader = classLoader ?: return false
        return try {
            val helper = Class.forName(HELPER_CLASS, true, loader)
            val rowField = helper.getDeclaredField(ROW_MAP_FIELD).apply { isAccessible = true }
            val focusField = helper.getDeclaredField(FOCUS_MAP_FIELD).apply { isAccessible = true }
            val rowMap = rowField.get(null) as? Map<*, *>
                ?: error("$ROW_MAP_FIELD is not a map")
            @Suppress("UNCHECKED_CAST")
            val mutableFocusMap = focusField.get(null) as? MutableMap<Any?, Any?>
                ?: error("$FOCUS_MAP_FIELD is not mutable")

            val rows = linkedMapOf<String, Any>()
            for ((key, value) in rowMap) {
                val name = (key as? Enum<*>)?.name ?: continue
                if (value != null) rows[name] = value
            }
            if (rows.isEmpty()) error("$ROW_MAP_FIELD is empty")

            focusMap = mutableFocusMap
            rowEffects = rows
            mapsResolved = true
            true
        } catch (failure: Throwable) {
            mapResolutionFailed = true
            logError(module, "focus notification style hook unavailable: ${failure.message}")
            false
        }
    }
}
