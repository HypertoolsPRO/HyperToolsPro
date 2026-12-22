package io.github.hypertoolspro.xposed

import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.StatusBarScrollToTopHook.StatusBarScrollToTopMode

/**
 * 功能开关的运行时门控。
 *
 * 需要支持热重载的 Hook 会在进程启动时就安装，但只有功能开启时才执行。
 * 这里只登记「功能总开关」；Hook 内部的细项配置仍由各自回调实时读取。
 * 不在这里登记的 owner 不受影响，继续受灵动岛总开关控制。
 */
internal object HookFeatureGate {

    private val gates: Map<String, () -> Boolean> = mapOf(
        "FaceUnlockStateHook" to {
            ConfigManager.getBoolean("pref_face_unlock_island", false)
        },
        "KeyguardUnlockStateHook" to {
            ConfigManager.getBoolean("pref_face_unlock_island", false)
        },
        "LockscreenFaceUnlockUiHook" to {
            ConfigManager.getBoolean("pref_hide_lockscreen_face_unlock_icon", false)
        },
        "HyperTools[PrivacyDotDisable]" to {
            ConfigManager.getBoolean("pref_disable_status_bar_privacy_dot", false)
        },
        "BluetoothUnlockToastHook" to {
            ConfigManager.getBoolean("pref_disable_bluetooth_unlock_toast", false)
        },
        "MusicIslandSpectrumHook" to {
            ConfigManager.getBoolean("pref_music_island_spectrum", false)
        },
        "WifiTileDisconnectHook" to {
            ConfigManager.getBoolean("pref_wifi_tile_disconnect_only", false)
        },
        "SettingsHomeEntryHook" to {
            ConfigManager.getBoolean("pref_settings_home_entry", true)
        },
        "ClipboardToastHook" to {
            ConfigManager.getBoolean("pref_clipboard_toast_conversion", false)
        },
        "UnlockAllFocusHook" to {
            ConfigManager.getBoolean("pref_unlock_all_focus", false)
        },
        "UnlockFocusAuthHook" to {
            ConfigManager.getBoolean("pref_unlock_focus_auth", false)
        },
        "HyperTools[StatusBarScrollToTop]" to {
            StatusBarScrollToTopMode.fromStoredValue(
                ConfigManager.getString(
                    StatusBarScrollToTopMode.KEY,
                    StatusBarScrollToTopMode.SYSTEM.storedValue,
                ),
            ) != StatusBarScrollToTopMode.SYSTEM
        },
    )

    fun gateFor(owner: String): (() -> Boolean)? = gates[owner]
}
