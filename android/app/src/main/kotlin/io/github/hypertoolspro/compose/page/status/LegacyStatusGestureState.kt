package io.github.hypertoolspro.compose.page.status

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dsh.pillmaster.AutoRules
import com.dsh.pillmaster.AutoStatusDelay
import com.dsh.pillmaster.AutoStatusGlobal
import com.dsh.pillmaster.Cfg
import com.dsh.pillmaster.ModuleConfig
import com.dsh.pillmaster.PrefStore
import com.dsh.pillmaster.StatusGestureBridge

/** 旧「状态栏与手势栏」配置的 Compose 状态容器。 */
@Stable
internal class LegacyStatusGestureState(context: Context) {
    private val appContext = context.applicationContext

    var cfg by mutableStateOf(PrefStore.load(appContext))
        private set

    /** 每次修改都替换 cfg 状态对象，确保 Compose 能实时刷新开关与下拉显示。 */
    var revision by mutableIntStateOf(0)
        private set

    private var dirty = false

    fun edit(block: (Cfg) -> Unit) {
        val next = cfg.copy()
        block(next)
        cfg = next
        revision++
        dirty = true
    }

    fun commit() {
        if (dirty) {
            PrefStore.save(appContext, cfg)
            dirty = false
        }
    }

    fun update(block: (Cfg) -> Unit) {
        edit(block)
        commit()
    }

    fun flush() {
        commit()
    }

    fun reload() {
        cfg = PrefStore.load(appContext)
        dirty = false
        revision++
    }

    fun pushCutout() {
        StatusGestureBridge.pushCutout(appContext, cfg)
    }

    fun applyAutoRules(on: Boolean) {
        AutoRules.setEnabled(appContext, on)
        ModuleConfig.write(appContext)
        pushCutout()
        reload()
    }

    fun applyStatusGlobal(on: Boolean) {
        AutoStatusGlobal.set(appContext, on)
        reload()
    }

    fun applyStatusDelay(seconds: Int) {
        AutoStatusDelay.set(appContext, seconds)
        reload()
    }

    fun rootRequest(): Boolean = StatusGestureBridge.requestRoot()

    fun rootRun(command: String): Boolean = StatusGestureBridge.runRoot(command)

    fun rootExec(command: String): String = StatusGestureBridge.execRoot(command)
}
