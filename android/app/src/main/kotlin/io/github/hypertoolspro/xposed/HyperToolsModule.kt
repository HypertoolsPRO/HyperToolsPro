package io.github.hypertoolspro.xposed

import io.github.hypertoolspro.xposed.hook.AssistantWidgetHook
import io.github.hypertoolspro.xposed.hook.home.PetWidgetLiquidGlassHook
import io.github.hypertoolspro.xposed.hook.SystemUI.DynamicIslandVisibilityHook
import io.github.hypertoolspro.xposed.hook.SystemUI.BackGround.IslandBlurHook
import io.github.hypertoolspro.xposed.hook.SystemUI.outline.IslandOutlineHook
import io.github.hypertoolspro.xposed.hook.SystemUI.geometry.BigIslandMinWidthHook
import io.github.hypertoolspro.xposed.hook.SystemUI.geometry.IslandFixedWidthHook
import io.github.hypertoolspro.xposed.hook.SystemUI.geometry.IslandIconHook
import io.github.hypertoolspro.xposed.hook.SystemUI.geometry.IslandTextSizeHook
import io.github.hypertoolspro.xposed.hook.SystemUI.geometry.IslandTopOffsetHook
import io.github.hypertoolspro.xposed.hook.SystemUI.IslandTransitionVisualHook
import io.github.hypertoolspro.xposed.hook.SystemUI.behavior.IslandSwipeActionHook
import io.github.hypertoolspro.xposed.hook.SystemUI.behavior.SingleIslandDispatchHook
import io.github.hypertoolspro.xposed.hook.SystemUI.behavior.ThreeIslandStyleHook
import io.github.hypertoolspro.xposed.hook.SystemUI.animation.ExpandedCollapseAnimationHook
import io.github.hypertoolspro.xposed.hook.SystemUI.animation.ExpandedLivelyAnimationHook
import io.github.hypertoolspro.xposed.hook.SystemUI.animation.ExpandedPressTiltHook
import io.github.hypertoolspro.xposed.hook.SystemUI.animation.ExpandedLayoutHook
import io.github.hypertoolspro.xposed.hook.SystemUI.animation.ExpandedGestureFollowHook
import io.github.hypertoolspro.xposed.hook.SystemUI.corner.IslandCornerHook
import io.github.hypertoolspro.xposed.hook.SystemUI.corner.IslandOfficialMaterialCornerHook
import io.github.hypertoolspro.xposed.hook.SystemUI.lockscreen.LockscreenNegativePageHook
import io.github.hypertoolspro.xposed.hook.SystemUI.lockscreen.LockscreenWidgetPageHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.SmallIslandIconHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.SmoothIslandHook
import io.github.hypertoolspro.xposed.hook.ActiveIslandDismissHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.BluetoothIslandHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.HeartRateIslandHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.VolumeIslandHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.ChargeIslandHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.MusicIslandSpectrumHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.ScreenshotTempHideHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.HomeAssistantIslandHook
import io.github.hypertoolspro.xposed.hook.Screenshot.ScreenshotSignalHook
import io.github.hypertoolspro.xposed.hook.DownloadHook
import io.github.hypertoolspro.xposed.hook.FocusNotifStatusBarIconHook
import io.github.hypertoolspro.xposed.hook.IslandMiniBarHook
import io.github.hypertoolspro.xposed.hook.NotificationMiniBarHook
import io.github.hypertoolspro.xposed.hook.FocusNotificationCardStyleHook
import io.github.hypertoolspro.xposed.hook.FocusNotificationTextColorHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.FaceUnlockStateHook
import io.github.hypertoolspro.xposed.hook.SystemUI.lockscreen.LockscreenFaceUnlockUiHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.KeyguardUnlockStateHook
import io.github.hypertoolspro.xposed.hook.MediaNotificationTextColorHook
import io.github.hypertoolspro.xposed.hook.PermissionManager.ClipboardToastHook
import io.github.hypertoolspro.xposed.hook.SystemUI.notification.GenericProgressHook
import io.github.hypertoolspro.xposed.hook.SystemUI.notification.proxy.ProxyNotificationActionHook
import io.github.hypertoolspro.xposed.hook.SystemUI.notification.proxy.ProxySourceHeadsUpSuppressHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.WifiTileDisconnectHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.PrivacyDotDisableHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.StatusBarScrollToTopHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.SystemUiEffectLevelHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.BluetoothUnlockToastHook
import io.github.hypertoolspro.xposed.hook.SystemUI.BackGround.IslandBackgroundHook
import io.github.hypertoolspro.xposed.hook.SystemUI.geometry.IslandDimenHook
import io.github.hypertoolspro.xposed.hook.SystemUI.IslandIconColorHook
import io.github.hypertoolspro.xposed.hook.IslandDispatcherHook
import io.github.hypertoolspro.xposed.hook.WeatherBridgeHook
import io.github.hypertoolspro.xposed.hook.SystemUI.outline.IslandOuterGlowHook
import io.github.hypertoolspro.xposed.hook.IslandBurnInDebugHook
import io.github.hypertoolspro.xposed.hook.IslandTextColorHook
import io.github.hypertoolspro.pet.CatIslandHook
import io.github.hypertoolspro.pet.PetSceneForegroundHook
import io.github.hypertoolspro.xposed.hook.KeepIslandHook
import io.github.hypertoolspro.xposed.hook.MarqueeHook
import io.github.hypertoolspro.xposed.hook.SettingsHomeEntryHook
import io.github.hypertoolspro.xposed.hook.TextShadeHook
import io.github.hypertoolspro.xposed.hook.PREF_ALLOW_LOCKSCREEN_AUTO_EXPAND
import io.github.hypertoolspro.xposed.hook.TempHiddenBehaviorHook
import io.github.hypertoolspro.xposed.hook.IslandFontTuningHook
import io.github.hypertoolspro.xposed.hook.IslandTextAlignHook
import io.github.hypertoolspro.xposed.hook.TimerTextColorHook
import io.github.hypertoolspro.xposed.hook.SystemUI.text.TimerWatcherCompatHook
import io.github.hypertoolspro.xposed.hook.StatusBarTextColorHook
import io.github.hypertoolspro.xposed.hook.ScreenRecorder.ScreenRecorderHook
import io.github.hypertoolspro.xposed.hook.SystemUI.toast.ToastUiInterceptHook
import io.github.hypertoolspro.xposed.hook.SystemUI.extensions.UnlockAllFocusHook
import io.github.hypertoolspro.xposed.hook.UnlockFocusAuthHook
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam
import io.github.libxposed.api.XposedModule
import io.github.hypertoolspro.xposed.utils.HookUtils
import io.github.hypertoolspro.xposed.diagnostics.IslandPerformanceMonitor

/**
 * 模块主入口，继承 XposedModule。
 * 框架在各目标进程加载时回调 [onPackageLoaded]，由此分发到各子 Hook。
 */
class HyperToolsModule : XposedModule() {

    private var configManagerInitialized = false
    private var legacyProcessName: String = ""

    override fun onModuleLoaded(param: ModuleLoadedParam) {
        legacyProcessName = param.processName
        // 旧「状态栏与手势栏」代码通过经典 API 兼容层注册 Hook，
        // 需要一个真正的 XposedInterface 作为框架实例。
        com.dsh.pillmaster.HookInit.bindFramework(this)
    }

    override fun onSystemServerStarting(param: SystemServerStartingParam) {
        com.dsh.pillmaster.HookInit.bindFramework(this)
        com.dsh.pillmaster.HookInit.dispatch("android", "system", param.classLoader)
    }

    override fun onPackageReady(param: PackageReadyParam) {
        // system_server 由 onSystemServerStarting 单独处理，避免重复安装 Hook。
        if (param.packageName == "android" || param.packageName == "system") return
        com.dsh.pillmaster.HookInit.bindFramework(this)
        val process = legacyProcessName.ifBlank { param.packageName }
        com.dsh.pillmaster.HookInit.dispatch(param.packageName, process, param.classLoader)
    }

    override fun onPackageLoaded(param: PackageLoadedParam) {
        initializeConfigManager()
        log { "onPackageLoaded: pkg=${param.packageName}" }

        // 灵动岛总开关关闭时，SystemUI 侧整套现代 Hook 都不再初始化；
        // 总开关本身由 watcher 监听，下次开启会自动重启 SystemUI 重新装载。
        if (param.packageName == "com.android.systemui") {
            com.dsh.pillmaster.HookInit.setIslandMasterEnabled(ConfigManager.isIslandMasterEnabled())
            // The pet widget weather source must keep working even when the
            // Dynamic Island master switch is off.
            WeatherBridgeHook.init(this, param)
            IslandMasterWatcher.ensure()
            if (!ConfigManager.isIslandMasterEnabled()) {
                log { "island master switch is off; skip SystemUI hooks" }
                return
            }
        }

        when (param.packageName) {
            // The Xiaomi Weather provider is the authoritative source for the pet
            // widget. Query it in its own process as well as from SystemUI.
            "com.miui.weather2" -> WeatherBridgeHook.init(this, param)

            "com.android.systemui" -> {
                IslandPerformanceMonitor.init(this, param)
                SystemUiEffectLevelHook.init(this, param)
                HookUtils.initializeLoaderDiagnostics(this, param.defaultClassLoader)
                // 以下功能在启动时就安装 Hook，开关变化由 HookFeatureGate 实时放行/旁路。
                FaceUnlockStateHook.init(this, param)
                KeyguardUnlockStateHook.init(this, param)
                LockscreenFaceUnlockUiHook.init(this, param)
                if (LockscreenWidgetPageHook.isNegativePageEnabled()) {
                    LockscreenNegativePageHook.init(this, param)
                }
                IslandDispatcherHook.init(this, param)
                GenericProgressHook.init(this, param)
                ProxyNotificationActionHook.init(this, param)
                ProxySourceHeadsUpSuppressHook.init(this, param)
                ActiveIslandDismissHook.init(this, param)
                TimerWatcherCompatHook.init(this, param)
                MarqueeHook.init(this, param)
                IslandTextSizeHook.init(this, param)
                BigIslandMinWidthHook.init(this, param)
                IslandFixedWidthHook.init(this, param)
                IslandIconHook.init(this, param)
                IslandIconColorHook.init(this, param)
                UnlockAllFocusHook.init(this, param)
                FocusNotifStatusBarIconHook.init(this, param)
                IslandMiniBarHook.init(this, param)
                NotificationMiniBarHook.init(this, param)
                IslandOuterGlowHook.init(this, param)
                IslandBurnInDebugHook.init(this, param)
                IslandBackgroundHook.init(this, param)
                IslandBlurHook.init(this, param)
                IslandTransitionVisualHook.init(this, param)
                ExpandedCollapseAnimationHook.init(this, param)
                ExpandedLivelyAnimationHook.init(this, param)
                ExpandedPressTiltHook.init(this, param)
                ExpandedLayoutHook.init(this, param)
                ExpandedGestureFollowHook.init(this, param)
                IslandCornerHook.init(this, param)
                IslandOfficialMaterialCornerHook.init(this, param)
                StatusBarTextColorHook.init(this, param)
                IslandTextColorHook.init(this, param)
                TimerTextColorHook.init(this, param)
                IslandFontTuningHook.init(this, param)
                IslandTextAlignHook.init(this, param)
                FocusNotificationTextColorHook.init(this, param)
                FocusNotificationCardStyleHook.init(this, param)
                MediaNotificationTextColorHook.init(this, param)
                TextShadeHook.init(this, param)
                IslandDimenHook.init(this, param)
                IslandTopOffsetHook.init(this, param)
                IslandOutlineHook.init(this, param)
                if (ConfigManager.getBoolean("pref_temp_hide_behavior_enabled", false) ||
                    ConfigManager.getBoolean(PREF_ALLOW_LOCKSCREEN_AUTO_EXPAND, false)
                ) {
                    TempHiddenBehaviorHook.init(this, param)
                }
                // Hook 拓展：截屏时隐藏超级岛（执行端）。
                // 始终 init（只为注册配置监听），装不装 Hook 由它自己按开关决定：
                // 开关关着时一个 Hook 都不注入，打开时再当场补装，省掉一次 SystemUI 重启。
                ScreenshotTempHideHook.init(this, param)
                SmoothIslandHook.init(this, param)
                SmallIslandIconHook.init(this, param)
                ToastUiInterceptHook.init(this, param)
                DynamicIslandVisibilityHook.init(this, param)
                IslandSwipeActionHook.init(this, param)
                SingleIslandDispatchHook.init(this, param)
                ThreeIslandStyleHook.init(this, param)
                KeepIslandHook.init(this, param)
                CatIslandHook.init(this, param)
                PetSceneForegroundHook.init(this, param)
                StatusBarScrollToTopHook.init(this, param)
                WifiTileDisconnectHook.init(this, param)
                PrivacyDotDisableHook.init(this, param)
                BluetoothUnlockToastHook.init(this, param)
                BluetoothIslandHook.init(this, param)
                HeartRateIslandHook.init(this, param)
                VolumeIslandHook.init(this, param)
                ChargeIslandHook.init(this, param)
                MusicIslandSpectrumHook.init(this, param)
                // Home Assistant 拓展：不建后台服务，只注入 SystemUI；启用与否在 Hook 内部按配置判断，
                // 因此总开关无需重启 SystemUI。
                HomeAssistantIslandHook.init(this, param)
            }

            "miui.systemui.plugin" ->
                HookUtils.discoverPluginLoader(this, param.defaultClassLoader)

            "com.android.providers.downloads" ->
                DownloadHook.init(this, param)

            "com.xiaomi.xmsf" ->
                UnlockFocusAuthHook.init(this, param)

            "com.android.settings" ->
                SettingsHomeEntryHook.init(this, param)

            "com.miui.screenrecorder" ->
                if (ConfigManager.getBoolean("pref_screen_recorder_island", false)) {
                    ScreenRecorderHook.init(this, param)
                }

            // Hook 拓展：截屏时隐藏超级岛（信号源）。
            // 开关判断放在 Hook 内部：init 本身只注册配置监听，未开启时不注入任何 Hook。
            "com.miui.screenshot" ->
                ScreenshotSignalHook.init(this, param)

            "com.miui.securitycenter" ->
                ClipboardToastHook.init(this, param)

            "com.milink.service" ->
                if (LockscreenWidgetPageHook.isDeviceCenterMode()) {
                    LockscreenNegativePageHook.init(this, param)
                }

            "com.miui.home" -> PetWidgetLiquidGlassHook.init(this, param)

            "com.miui.personalassistant" ->
                if (legacyProcessName == "com.miui.personalassistant") {
                    AssistantWidgetHook.init(this, param)
                }

        }
    }

    private fun initializeConfigManager() {
        if (!configManagerInitialized) {
            ConfigManager.init(this)
            configManagerInitialized = true
        }
    }
}
