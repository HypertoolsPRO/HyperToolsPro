package io.github.hypertoolspro.xposed

/** 调试模式的 Hook 停用判断；BaseHook 与不继承 BaseHook 的子 Hook 安装器共用。 */
internal object DebugHookPolicy {
    fun shouldSkip(name: String): Boolean =
        name.isNotEmpty() && ConfigManager.isDebugModeEnabled() && ConfigManager.isDebugHookDisabled(name)
}
