package io.github.hypertoolspro.xposed

import android.os.Handler
import android.os.Looper
import android.os.Process
import io.github.hypertoolspro.data.IslandMaster

/**
 * SystemUI 内的总开关监听器。
 *
 * 现代灵动岛 Hook 在工厂初始化时一次性安装；关闭总开关后需要重新启动
 * SystemUI 才能卸载旧 Hook。重启后 [HyperToolsModule] 会直接跳过整个
 * SystemUI Hook 初始化，直到总开关再次打开。
 */
internal object IslandMasterWatcher {
    private var registered = false

    fun ensure() {
        synchronized(this) {
            if (registered) return
            registered = true
        }
        ConfigManager.addChangeListener(IslandMaster.PREF_KEY) {
            Handler(Looper.getMainLooper()).postDelayed({
                Process.killProcess(Process.myPid())
            }, 350L)
        }
    }
}
