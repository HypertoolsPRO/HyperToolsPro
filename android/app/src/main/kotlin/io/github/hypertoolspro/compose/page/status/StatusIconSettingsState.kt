package io.github.hypertoolspro.compose.page.status

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dsh.pillmaster.HyperBarConfigStore
import com.dsh.pillmaster.auto.HyperBarCombinedConfigBridge
import com.dsh.pillmaster.auto.StatusIconPreviewScene
import com.hyperlyric.status.combinedstatus.model.CombinedStatusConfig
import com.hyperlyric.status.combinedstatus.model.CombinedStyle
import com.hyperlyric.status.combinedstatus.model.RingStyle
import com.hyperlyric.status.combinedstatus.model.SimMode
import com.hyperlyric.status.combinedstatus.model.StyleSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 状态图标设置页的本地状态。
 *
 * 读取优先级与旧版状态图标设置保持一致：
 * SharedPreferences(hyperbar_combined/config) → /data/system 根文件 → 默认配置。
 * 普通开关/下拉/颜色立即写 prefs 并广播；滑块拖动只更新内存预览，
 * onValueChangeFinished 时才写 prefs 并广播。根文件只由显式“保存”动作写入。
 */
@Stable
internal class StatusIconSettingsState(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(
        HyperBarCombinedConfigBridge.PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    var config by mutableStateOf(
        HyperBarCombinedConfigBridge.defaultConfiguration(DEFAULT_STYLE),
    )
        private set

    var previewScene by mutableStateOf(StatusIconPreviewScene.DAILY)

    /** 根文件读取可能较慢，加载结束前页面先展示预览与加载提示，避免默认配置被误保存。 */
    var loading by mutableStateOf(true)
        private set

    private var hasPendingSliderChange = false

    val style: CombinedStyle
        get() = config.style

    val active: StyleSettings
        get() = config.active

    /** 旧页面的基准值规则：RING/iPhone Duo 用 duoDefaults，胶囊二按交换开关取位置基准。 */
    val currentDefaults: StyleSettings
        get() = when {
            style == CombinedStyle.RING && config.ringStyle == RingStyle.APPLE_DUO ->
                StyleSettings.duoDefaults()

            style == CombinedStyle.CAPSULE ->
                StyleSettings.capsulePositionBaseline(active.swap, active.swapWifiBattery)

            else -> StyleSettings.defaultsFor(style)
        }

    suspend fun load() {
        val loaded = try {
            withContext(Dispatchers.IO) { loadAndMigrate() }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            null
        }
        if (loaded == null) {
            config = HyperBarCombinedConfigBridge.defaultConfiguration(DEFAULT_STYLE)
            HyperBarConfigStore.current = config
            loading = false
            return
        }
        config = loaded.config
        HyperBarConfigStore.current = loaded.config
        loading = false
        if (loaded.persist) persistCurrentNow()
    }

    fun editConfig(block: (CombinedStatusConfig) -> CombinedStatusConfig) {
        commit(block(config))
    }

    fun editActive(block: (StyleSettings) -> StyleSettings) {
        commit(config.edit(style) { block(it) })
    }

    /** 滑块拖动期间的轻量更新：只刷新本地预览，不写盘、不广播。 */
    fun previewActive(block: (StyleSettings) -> StyleSettings) {
        config = config.edit(style) { block(it) }
        hasPendingSliderChange = true
    }

    /** 滑块松手后提交当前值。 */
    fun commitPending() {
        if (!hasPendingSliderChange) return
        commit(config)
    }

    fun chooseStyle(nextStyle: CombinedStyle) {
        var next = config.copy(style = nextStyle).normalizedSim()
        if (nextStyle == CombinedStyle.IOS26 && next.active.sim == SimMode.NONE &&
            !prefs.getBoolean(HyperBarCombinedConfigBridge.PREF_IOS26_SIGNAL_FIX, false)
        ) {
            next = next.edit(CombinedStyle.IOS26) { it.copy(sim = SimMode.BOTH) }
            prefs.edit()
                .putBoolean(HyperBarCombinedConfigBridge.PREF_IOS26_SIGNAL_FIX, true)
                .apply()
        }
        commit(next)
    }

    /**
     * 只重置当前样式的参数，其他样式与全局开关保留。
     * 旧页面这个按钮实际会重建整份 CombinedStatusConfig（所有样式一起丢失），
     * 这里按按钮文案的本意和“尽量不破坏数据”的要求收窄为当前样式。
     */
    fun resetCurrentStyle() {
        commit(config.reset(config.style, config.ringStyle))
    }

    /** 写 prefs + 广播；显式保存时返回值再交给根文件写入。 */
    fun persistCurrentNow(): String {
        val normalized = config.normalizedSim()
        config = normalized
        hasPendingSliderChange = false
        HyperBarConfigStore.current = normalized
        return HyperBarCombinedConfigBridge.persistPrefsAndBroadcast(appContext, normalized)
    }

    private fun commit(next: CombinedStatusConfig) {
        val normalized = next.normalizedSim()
        config = normalized
        hasPendingSliderChange = false
        HyperBarConfigStore.current = normalized
        HyperBarCombinedConfigBridge.persistPrefsAndBroadcast(appContext, normalized)
    }

    private fun loadAndMigrate(): LoadResult {
        var cfg = HyperBarCombinedConfigBridge.readPrefsConfig(appContext)
        if (cfg == null) {
            val fromRoot = HyperBarCombinedConfigBridge.readRootConfig()
            // 旧页面只采用根文件中 enabled 的配置；disabled 时继续走默认回退。
            if (fromRoot != null && fromRoot.enabled) cfg = fromRoot
        }
        if (cfg == null) {
            cfg = HyperBarCombinedConfigBridge.defaultConfiguration(DEFAULT_STYLE)
        }

        var persist = false
        if (!prefs.getBoolean(HyperBarCombinedConfigBridge.PREF_AVOID_ISLAND_RESTORE, false)) {
            cfg = cfg.copy(avoidIsland = true)
            prefs.edit()
                .putBoolean(HyperBarCombinedConfigBridge.PREF_AVOID_ISLAND_RESTORE, true)
                .apply()
            // 旧实现只要 marker 缺失就 saveConfig（prefs/broadcast/根文件）；这里只落 prefs+广播。
            persist = true
        }
        if (cfg.style == CombinedStyle.IOS26 &&
            !prefs.getBoolean(HyperBarCombinedConfigBridge.PREF_IOS26_SIGNAL_FIX, false)
        ) {
            if (cfg.active.sim == SimMode.NONE) {
                cfg = cfg.edit(CombinedStyle.IOS26) { it.copy(sim = SimMode.BOTH) }
                persist = true
            }
            prefs.edit()
                .putBoolean(HyperBarCombinedConfigBridge.PREF_IOS26_SIGNAL_FIX, true)
                .apply()
        }
        return LoadResult(cfg, persist)
    }

    private data class LoadResult(
        val config: CombinedStatusConfig,
        val persist: Boolean,
    )

    private companion object {
        /** 旧页面入口没有 style extra 时 styleForId(0) 落到 CIRC_LAYERED。 */
        val DEFAULT_STYLE = CombinedStyle.CIRC_LAYERED
    }
}
