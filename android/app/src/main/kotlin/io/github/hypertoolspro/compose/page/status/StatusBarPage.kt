package io.github.hypertoolspro.compose.page.status

import io.github.hypertoolspro.AppTextUi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.dsh.pillmaster.Cfg
import com.dsh.pillmaster.StatusGestureBridge
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.CollapsingPage
import io.github.hypertoolspro.compose.component.PreferenceSlider
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.component.SettingsActionWithArrow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun StatusBarPage(
    isActive: Boolean,
    legacyRevision: Int,
    onOpenAppPicker: (LegacyAppPickerTarget) -> Unit,
    onOpenStatusIcons: () -> Unit,
    onOpenNetworkIcons: () -> Unit,
) {
    val context = LocalContext.current
    val state = remember { LegacyStatusGestureState(context) }
    val coroutineScope = rememberCoroutineScope()
    val revision = state.revision
    val cfg = state.cfg
    val defaults = remember { Cfg() }
    var refreshKey by remember { mutableIntStateOf(0) }
    var statusHideAppCount by remember { mutableIntStateOf(0) }

    LaunchedEffect(legacyRevision) {
        state.reload()
        refreshKey++
    }
    LaunchedEffect(isActive) {
        if (isActive) {
            state.reload()
            refreshKey++
        }
    }
    LaunchedEffect(isActive, refreshKey) {
        if (isActive) {
            statusHideAppCount = withContext(Dispatchers.IO) {
                val text = StatusGestureBridge.execRoot(
                    "cat /data/system/dsh_auto_statusbar_apps.txt 2>/dev/null",
                )
                text.split('\n').count { it.isNotBlank() }
            }
        }
    }
    DisposableEffect(Unit) { onDispose { state.flush() } }

    val cutoutCount = cfg.cutoutApps.orEmpty().split(',').count { it.isNotBlank() }

    CollapsingPage(title = stringResource(R.string.nav_status)) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                AndroidView(
                    factory = { StatusGestureBridge.createCutoutPreview(it, state.cfg) },
                    update = { StatusGestureBridge.updateCutoutPreview(it, state.cfg) },
                    modifier = Modifier.fillMaxWidth().height(120.dp),
                )
            }
        }
        item { SectionTitle(AppTextUi.tr("屏幕缺口")) }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = AppTextUi.tr("动态隐藏屏幕缺口"),
                    summary = AppTextUi.tr("横屏隐藏屏幕缺口，竖屏恢复屏幕缺口"),
                    icon = null,
                    checked = cfg.hideCutout,
                    onCheckedChange = { value ->
                        state.update { it.hideCutout = value }
                        state.pushCutout()
                    },
                )
                PreferenceSwitch(
                    title = AppTextUi.tr("只对勾选的应用生效"),
                    summary = AppTextUi.tr("开启后只对名单内的前台应用隐藏缺口"),
                    icon = null,
                    checked = cfg.cutoutOnly,
                    onCheckedChange = { value ->
                        state.update { it.cutoutOnly = value }
                        state.pushCutout()
                    },
                )
                if (cfg.cutoutOnly) {
                    SettingsActionWithArrow(
                        title = AppTextUi.tr("选择应用"),
                        summary = if (cutoutCount == 0) AppTextUi.tr("未选择") else AppTextUi.trFmt("已选 %1\$s 个", cutoutCount),
                        icon = null,
                        onClick = { onOpenAppPicker(LegacyAppPickerTarget.CUTOUT) },
                    )
                }
            }
        }

        item { SectionTitle(AppTextUi.tr("状态栏沉浸")) }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = AppTextUi.tr("全局启用"),
                    summary = null,
                    icon = null,
                    checked = cfg.statusBarHideGlobal,
                    onCheckedChange = { value -> state.applyStatusGlobal(value) },
                )
                PreferenceSwitch(
                    title = AppTextUi.tr("触摸/滑动小白条时显示状态栏"),
                    summary = null,
                    icon = null,
                    checked = cfg.statusBarShowOnHandle,
                    onCheckedChange = { value ->
                        state.update { it.statusBarShowOnHandle = value }
                    },
                )
                PreferenceSwitch(
                    title = AppTextUi.tr("新消息/通知时显示状态栏"),
                    summary = null,
                    icon = null,
                    checked = cfg.statusBarShowOnNotify,
                    onCheckedChange = { value ->
                        state.update { it.statusBarShowOnNotify = value }
                    },
                )
                PreferenceSwitch(
                    title = AppTextUi.tr("媒体后台播放时不隐藏状态栏"),
                    summary = null,
                    icon = null,
                    checked = cfg.statusBarKeepOnMedia,
                    onCheckedChange = { value ->
                        state.update { it.statusBarKeepOnMedia = value }
                    },
                )
                if (!cfg.statusBarHideGlobal) {
                    SettingsActionWithArrow(
                        title = AppTextUi.tr("选择应用"),
                        summary = if (statusHideAppCount == 0) AppTextUi.tr("未选择") else AppTextUi.trFmt("已选 %1\$s 个", statusHideAppCount),
                        icon = null,
                        onClick = { onOpenAppPicker(LegacyAppPickerTarget.STATUS) },
                    )
                }
                PreferenceSlider(
                    title = AppTextUi.tr("状态栏隐藏延迟"),
                    icon = null,
                    value = cfg.statusBarHideDelaySec.toFloat(),
                    valueText = AppTextUi.trFmt("%1\$s 秒", cfg.statusBarHideDelaySec),
                    valueRange = 0f..30f,
                    steps = 29,
                    resetVisible = cfg.statusBarHideDelaySec != defaults.statusBarHideDelaySec,
                    onReset = {
                        state.update { it.statusBarHideDelaySec = defaults.statusBarHideDelaySec }
                        state.applyStatusDelay(defaults.statusBarHideDelaySec)
                    },
                    onValueChange = { value ->
                        state.edit { it.statusBarHideDelaySec = value.toInt() }
                    },
                    onValueChangeFinished = {
                        state.commit()
                        state.applyStatusDelay(state.cfg.statusBarHideDelaySec)
                    },
                )
            }
        }

        item { SectionTitle(AppTextUi.tr("5G 开关")) }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = AppTextUi.tr("显示「移动网络」面板里的 5G 开关"),
                    summary = AppTextUi.tr("关闭后立即从面板移除"),
                    icon = null,
                    checked = cfg.fiveGEnabled,
                    onCheckedChange = { value ->
                        state.update { it.fiveGEnabled = value }
                    },
                )
            }
        }

        item { SectionTitle(AppTextUi.tr("小窗")) }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = AppTextUi.tr("强制允许小窗"),
                    summary = AppTextUi.tr("忽略系统黑名单与软件禁用，重启手机生效"),
                    icon = null,
                    checked = cfg.freeformEnabled,
                    onCheckedChange = { value ->
                        state.update { it.freeformEnabled = value }
                        coroutineScope.launch(Dispatchers.IO) {
                            StatusGestureBridge.runRoot(
                                "mkdir -p /data/system 2>/dev/null; echo " +
                                    (if (value) "1" else "0") +
                                    " > /data/system/dsh_freeform; chmod 644 /data/system/dsh_freeform",
                            )
                        }
                    },
                )
            }
        }

        item { SectionTitle(AppTextUi.tr("网络图标")) }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                SettingsActionWithArrow(
                    title = AppTextUi.tr("网络图标"),
                    summary = stringResource(R.string.network_icons_entry_summary),
                    icon = null,
                    onClick = onOpenNetworkIcons,
                )
            }
        }

        item { SectionTitle(AppTextUi.tr("状态图标")) }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                SettingsActionWithArrow(
                    title = AppTextUi.tr("状态图标"),
                    summary = AppTextUi.tr("电量 / 信号 / Wi-Fi 圆环 · 颜色 / 位置 / 偏移"),
                    icon = null,
                    onClick = onOpenStatusIcons,
                )
            }
        }
    }
}
