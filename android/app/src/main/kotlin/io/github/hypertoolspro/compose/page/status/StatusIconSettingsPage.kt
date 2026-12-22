package io.github.hypertoolspro.compose.page.status

import io.github.hypertoolspro.AppTextUi
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.cyzah.circular.framework.device.RootShell
import com.dsh.pillmaster.auto.HyperBarCombinedConfigBridge
import com.dsh.pillmaster.auto.StatusIconPreviewScene
import com.dsh.pillmaster.auto.StatusIconPreviewView
import com.dsh.pillmaster.auto.StatusIconStylePreviewView
import com.hyperlyric.status.combinedstatus.model.CombinedStyle
import com.hyperlyric.status.combinedstatus.model.RingStyle
import com.hyperlyric.status.combinedstatus.model.SimMode
import com.hyperlyric.status.combinedstatus.model.StyleSettings
import com.hyperlyric.status.combinedstatus.model.isCircular
import io.github.hypertoolspro.compose.component.AppActionButton
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.AppDialog
import io.github.hypertoolspro.compose.component.ColorPaletteDialog
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.PreferenceDropdown
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.component.SettingsAction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 旧版状态图标设置页的 Compose/Miuix 实现。
 *
 * 数据读取、归一化、颜色补全与下发都在新文件里完成；调用方只需要提供返回动作。
 */
@Composable
internal fun StatusIconSettingsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = remember(context) { StatusIconSettingsState(context) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val batteryPlugged = rememberBatteryPlugged()
    val darkBackground = MiuixTheme.colorScheme.background.luminance() < 0.5f

    var colorTarget by remember { mutableStateOf<StatusIconColorTarget?>(null) }
    var resetDialog by remember { mutableStateOf(false) }
    var reloadDialog by remember { mutableStateOf(false) }
    var tuneGroup by remember { mutableStateOf(StatusIconTuneGroup.SIZE) }

    LaunchedEffect(state) { state.load() }
    DisposableEffect(state) { onDispose { state.commitPending() } }

    val styleLabel = statusIconStyleName(state.config.style, state.config.ringStyle)

    DetailPage(
        title = AppTextUi.tr("状态图标"),
        onBack = {
            state.commitPending()
            onBack()
        },
        snackbarHost = { SnackbarHost(snackbar) },
        topBarContent = {
            StatusIconPreviewCard(
                state = state,
                darkBackground = darkBackground,
                batteryPlugged = batteryPlugged,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
        },
    ) {
        item {
            StatusIconPreviewOptionsCard(state = state)
        }

        if (state.loading) {
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = AppTextUi.tr("正在读取状态图标配置…"),
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        } else {
            item { SectionTitle(AppTextUi.tr("排列方式")) }
            item {
                StatusIconStyleCard(
                    state = state,
                    styleLabel = styleLabel,
                    darkBackground = darkBackground,
                    batteryPlugged = batteryPlugged,
                )
            }

            item { SectionTitle(AppTextUi.tr("外观")) }
            item {
                StatusIconAppearanceCard(state = state)
            }

            item { SectionTitle(AppTextUi.tr("各部位微调")) }
            item {
                StatusIconTuningCard(
                    state = state,
                    group = tuneGroup,
                    onGroupChange = { tuneGroup = it },
                )
            }

            item { SectionTitle(AppTextUi.tr("状态颜色")) }
            item {
                StatusIconColorsCard(
                    state = state,
                    onPickColor = { colorTarget = it },
                )
            }

            item { SectionTitle(AppTextUi.tr("显示位置")) }
            item {
                StatusIconLocationCard(state = state)
            }

            item { SectionTitle(AppTextUi.tr("保存与恢复")) }
            item {
                StatusIconActionsCard(
                    onSave = {
                        val json = state.persistCurrentNow()
                        scope.launch {
                            val written = withContext(Dispatchers.IO) {
                                HyperBarCombinedConfigBridge.writeRootConfigFile(json)
                            }
                            snackbar.showSnackbar(
                                if (written) {
                                    AppTextUi.tr("已保存并即时下发")
                                } else {
                                    AppTextUi.tr("已写入应用配置并广播，但写入系统配置文件失败")
                                },
                            )
                        }
                    },
                    onReset = { resetDialog = true },
                )
            }

            item { SectionTitle(AppTextUi.tr("高级")) }
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsAction(
                        title = AppTextUi.tr("重载状态图标引擎"),
                        summary = AppTextUi.tr("结束并重启 SystemUI，仅首次安装或图标未生效时使用"),
                        icon = null,
                        onClick = { reloadDialog = true },
                    )
                }
            }
        }
    }

    colorTarget?.let { target ->
        ColorPaletteDialog(
            show = true,
            title = target.title,
            initialColor = Color(target.read(state.active)),
            onDismiss = { colorTarget = null },
            onSave = { color ->
                val argb = color.toArgb()
                state.editActive { target.write(it, argb) }
                colorTarget = null
            },
        )
    }

    AppDialog(
        show = resetDialog,
        title = AppTextUi.tr("恢复当前样式默认参数"),
        summary = AppTextUi.trFmt("只重置当前样式（%1\$s）的参数，其他样式、全局开关和当前引擎开关都会保留。", styleLabel),
        onDismissRequest = { resetDialog = false },
    ) {
        StatusIconDialogButtons(
            confirmText = AppTextUi.tr("恢复当前样式"),
            onCancel = { resetDialog = false },
            onConfirm = {
                resetDialog = false
                state.resetCurrentStyle()
                scope.launch { snackbar.showSnackbar(AppTextUi.tr("已恢复当前样式默认参数")) }
            },
        )
    }

    AppDialog(
        show = reloadDialog,
        title = AppTextUi.tr("重载 SystemUI"),
        summary = AppTextUi.tr("这是危险操作：会强制结束系统界面进程，屏幕会短暂闪烁。仅在首次安装或状态图标未生效时使用。"),
        onDismissRequest = { reloadDialog = false },
    ) {
        StatusIconDialogButtons(
            confirmText = AppTextUi.tr("确认重载"),
            onCancel = { reloadDialog = false },
            onConfirm = {
                reloadDialog = false
                scope.launch {
                    val ok = withContext(Dispatchers.IO) { reloadSystemUi() }
                    snackbar.showSnackbar(
                        if (ok) AppTextUi.tr("已请求重载状态图标引擎") else AppTextUi.tr("重载失败，请检查 Root 权限"),
                    )
                }
            },
        )
    }
}

@Composable
private fun StatusIconPreviewCard(
    state: StatusIconSettingsState,
    darkBackground: Boolean,
    batteryPlugged: Boolean,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier = modifier.fillMaxWidth()) {
        StatusIconPreview(
            state = state,
            darkBackground = darkBackground,
            batteryPlugged = batteryPlugged,
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp),
        )
    }
}

@Composable
private fun StatusIconPreviewOptionsCard(state: StatusIconSettingsState) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        PreferenceSwitch(
            title = AppTextUi.tr("启用状态图标引擎"),
            summary = AppTextUi.tr("关闭后恢复系统原生状态图标"),
            icon = null,
            checked = state.config.enabled,
            enabled = !state.loading,
            onCheckedChange = { enabled ->
                state.editConfig { it.copy(enabled = enabled) }
            },
        )
        PreferenceDropdown(
            title = AppTextUi.tr("预览场景"),
            summary = AppTextUi.tr("预览会随当前配置实时变化"),
            icon = null,
            items = StatusIconPreviewScene.entries.map { AppTextUi.tr(it.label) },
            selectedIndex = state.previewScene.ordinal,
            enabled = !state.loading,
            onSelectedIndexChange = { index ->
                state.previewScene = StatusIconPreviewScene.entries[index]
            },
        )
    }
}

@Composable
private fun StatusIconPreview(
    state: StatusIconSettingsState,
    darkBackground: Boolean,
    batteryPlugged: Boolean,
    modifier: Modifier,
) {
    val lastCharging = remember { mutableStateOf<Boolean?>(null) }
    AndroidView(
        factory = { context -> StatusIconPreviewView(context) },
        update = { view ->
            view.show(state.config, state.previewScene, darkBackground)
            view.setCharging(batteryPlugged)
            val wasCharging = lastCharging.value
            if (batteryPlugged && wasCharging == false) {
                view.playChargeAnimation(SystemClock.uptimeMillis())
            }
            lastCharging.value = batteryPlugged
        },
        modifier = modifier,
    )
}

@Composable
private fun StatusIconStyleCard(
    state: StatusIconSettingsState,
    styleLabel: String,
    darkBackground: Boolean,
    batteryPlugged: Boolean,
) {
    val styles = remember(state.style) {
        if (state.style == CombinedStyle.RING) {
            listOf(CombinedStyle.RING) + STATUS_ICON_STYLES
        } else {
            STATUS_ICON_STYLES
        }
    }
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = AppTextUi.trFmt("当前样式：%1\$s", styleLabel),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(styles, key = { it.id }) { style ->
                StatusIconStyleOption(
                    state = state,
                    style = style,
                    darkBackground = darkBackground,
                    batteryPlugged = batteryPlugged,
                )
            }
        }
    }
}

@Composable
private fun StatusIconStyleOption(
    state: StatusIconSettingsState,
    style: CombinedStyle,
    darkBackground: Boolean,
    batteryPlugged: Boolean,
) {
    val selected = state.style == style
    val colors = if (selected) {
        CardDefaults.defaultColors(
            color = MiuixTheme.colorScheme.primaryContainer,
            contentColor = MiuixTheme.colorScheme.onPrimaryContainer,
        )
    } else {
        CardDefaults.defaultColors()
    }
    val label = statusIconStyleName(style, state.config.ringStyle)
    val lastCharging = remember { mutableStateOf<Boolean?>(null) }

    AppCard(
        modifier = Modifier.width(136.dp),
        insideMargin = PaddingValues(8.dp),
        colors = colors,
        onClick = {
            if (!selected) state.chooseStyle(style)
        },
    ) {
        AndroidView(
            factory = { context -> StatusIconStylePreviewView(context) },
            update = { view ->
                view.show(state.config.copy(style = style), darkBackground, state.previewScene)
                view.setCharging(batteryPlugged)
                val wasCharging = lastCharging.value
                if (batteryPlugged && wasCharging == false) {
                    view.playChargeAnimation(SystemClock.uptimeMillis())
                }
                lastCharging.value = batteryPlugged
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(72.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            color = if (selected) {
                MiuixTheme.colorScheme.onPrimaryContainer
            } else {
                MiuixTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun StatusIconAppearanceCard(state: StatusIconSettingsState) {
    val active = state.active
    val style = state.style
    val circular = style.isCircular
    val defaults = state.currentDefaults

    AppCard(modifier = Modifier.fillMaxWidth()) {
        if (style == CombinedStyle.CAPSULE) {
            PreferenceSwitch(
                title = AppTextUi.tr("胶囊时间"),
                summary = AppTextUi.tr("显示时隐藏状态栏左侧时间"),
                icon = null,
                checked = active.clock,
                onCheckedChange = { checked ->
                    state.editActive { it.copy(clock = checked) }
                },
            )
            if (active.clock || active.numbers) {
                PreferenceSwitch(
                    title = AppTextUi.tr("交换左右位置"),
                    summary = if (active.clock) AppTextUi.tr("时间与网络互换") else AppTextUi.tr("电量与网络互换"),
                    icon = null,
                    checked = active.swap,
                    onCheckedChange = { checked ->
                        state.editActive { StyleSettings.withCapsuleSwap(it, checked) }
                    },
                )
            }
            PreferenceSwitch(
                title = AppTextUi.tr("WiFi 与电量数字互换位置"),
                summary = AppTextUi.tr("WiFi 移到顶部，电量数字移入胶囊；时间保持在原位置"),
                icon = null,
                checked = active.swapWifiBattery,
                onCheckedChange = { checked ->
                    state.editActive {
                        StyleSettings.withCapsuleSwapWifiBattery(it, checked)
                    }
                },
            )
        }
        if (circular || style == CombinedStyle.CRESCENT) {
            PreferenceSwitch(
                title = AppTextUi.tr("WiFi 与电量数字互换位置"),
                summary = AppTextUi.tr("交换 WiFi 图标与电量数字的位置"),
                icon = null,
                checked = active.swap,
                onCheckedChange = { checked ->
                    state.editActive { it.copy(swap = checked) }
                },
            )
        }

        PreferenceSwitch(
            title = AppTextUi.tr("显示秒数"),
            summary = AppTextUi.tr("所有样式状态栏时间显示秒数"),
            icon = null,
            checked = state.config.clockSeconds,
            onCheckedChange = { checked ->
                state.editConfig { it.copy(clockSeconds = checked) }
            },
        )
        StatusIconIntSlider(
            title = AppTextUi.tr("整体高度"),
            value = active.heightDp,
            valueRange = if (style == CombinedStyle.IOS26) 10..20 else 14..26,
            unit = "dp",
            defaultValue = defaults.heightDp,
            onPreview = { value -> state.previewActive { it.copy(heightDp = value) } },
            onCommit = state::commitPending,
        )
        if (style == CombinedStyle.IOS26) {
            StatusIconIntSlider(
                title = AppTextUi.tr("图标间距"),
                value = active.iconGap,
                valueRange = 10..150,
                unit = "%",
                defaultValue = defaults.iconGap,
                onPreview = { value -> state.previewActive { it.copy(iconGap = value) } },
                onCommit = state::commitPending,
            )
        }

        val networkMode = when {
            active.networkLabelAuto -> AppTextUi.tr("自动")
            active.showNetworkLabel -> AppTextUi.tr("显示")
            else -> AppTextUi.tr("隐藏")
        }
        PreferenceDropdown(
            title = AppTextUi.tr("5G / 网络文字"),
            summary = AppTextUi.tr("自动：仅移动数据开启时显示 5G / 4G"),
            icon = null,
            items = listOf(AppTextUi.tr("自动"), AppTextUi.tr("显示"), AppTextUi.tr("隐藏")),
            selectedIndex = when (networkMode) {
                AppTextUi.tr("自动") -> 0
                AppTextUi.tr("显示") -> 1
                else -> 2
            },
            onSelectedIndexChange = { index ->
                state.editActive {
                    when (index) {
                        0 -> it.copy(networkLabelAuto = true, showNetworkLabel = true)
                        1 -> it.copy(networkLabelAuto = false, showNetworkLabel = true)
                        else -> it.copy(networkLabelAuto = false, showNetworkLabel = false)
                    }
                }
            },
        )
        if (style == CombinedStyle.IOS26) {
            PreferenceSwitch(
                title = AppTextUi.tr("5G / 网络文字与信号图标互换"),
                summary = AppTextUi.tr("交换网络文字与信号图标的左右位置"),
                icon = null,
                checked = active.swapNetworkSignal,
                onCheckedChange = { checked ->
                    state.editActive { it.copy(swapNetworkSignal = checked) }
                },
            )
        }
        PreferenceSwitch(
            title = AppTextUi.tr("电量数字"),
            summary = if (style == CombinedStyle.IOS26) AppTextUi.tr("关闭后以实心胶囊显示") else AppTextUi.tr("关闭后仍以外圈显示"),
            icon = null,
            checked = active.numbers,
            onCheckedChange = { checked ->
                state.editActive { it.copy(numbers = checked) }
            },
        )
        if (!circular) {
            PreferenceSwitch(
                title = AppTextUi.tr("充电闪电"),
                summary = AppTextUi.tr("充电时显示闪电标志"),
                icon = null,
                checked = active.bolt,
                onCheckedChange = { checked ->
                    state.editActive { it.copy(bolt = checked) }
                },
            )
        }
        PreferenceSwitch(
            title = AppTextUi.tr("接通电源动画"),
            summary = AppTextUi.tr("开启后每次接通电源播放一次接入动画，并屏蔽系统充电提示岛；拔掉再接通会再次播放"),
            icon = null,
            checked = state.config.chargeDemo,
            onCheckedChange = { checked ->
                state.editConfig { it.copy(chargeDemo = checked) }
            },
        )

        val replaceAvailable = active.sim != SimMode.NONE
        PreferenceSwitch(
            title = AppTextUi.tr("替换飞行模式图标"),
            summary = if (!replaceAvailable) {
                AppTextUi.tr("信号显示为隐藏，替换已关闭")
            } else {
                AppTextUi.tr("打开：在移动信号位置显示自绘飞机；关闭：恢复系统原飞行图标")
            },
            icon = null,
            checked = active.airplaneReplace && replaceAvailable,
            enabled = replaceAvailable,
            onCheckedChange = { checked ->
                if (replaceAvailable) {
                    state.editActive { it.copy(airplaneReplace = checked) }
                }
            },
        )
        val simMode = when {
            active.simAuto -> AppTextUi.tr("自动")
            active.sim == SimMode.NONE -> AppTextUi.tr("隐藏")
            active.sim == SimMode.DATA -> AppTextUi.tr("数据卡")
            else -> AppTextUi.tr("双卡")
        }
        PreferenceDropdown(
            title = AppTextUi.tr("信号显示"),
            summary = AppTextUi.tr("自动：无卡隐藏 · 单卡单排 · 双卡双排"),
            icon = null,
            items = listOf(AppTextUi.tr("自动"), AppTextUi.tr("隐藏"), AppTextUi.tr("数据卡"), AppTextUi.tr("双卡")),
            selectedIndex = when (simMode) {
                AppTextUi.tr("自动") -> 0
                AppTextUi.tr("隐藏") -> 1
                AppTextUi.tr("数据卡") -> 2
                else -> 3
            },
            onSelectedIndexChange = { index ->
                state.editActive {
                    when (index) {
                        0 -> it.copy(simAuto = true, sim = SimMode.BOTH)
                        1 -> it.copy(
                            simAuto = false,
                            sim = SimMode.NONE,
                            airplaneReplace = false,
                        )

                        2 -> it.copy(simAuto = false, sim = SimMode.DATA)
                        else -> it.copy(simAuto = false, sim = SimMode.BOTH)
                    }
                }
            },
        )
    }
}

@Composable
private fun StatusIconColorsCard(
    state: StatusIconSettingsState,
    onPickColor: (StatusIconColorTarget) -> Unit,
) {
    val active = state.active
    val defaults = state.currentDefaults
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = AppTextUi.tr("平时跟随系统"),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        PreferenceSwitch(
            title = AppTextUi.tr("按电池状态变色"),
            summary = AppTextUi.tr("只改变电量相关颜色"),
            icon = null,
            checked = active.statusColors,
            onCheckedChange = { checked ->
                state.editActive { it.copy(statusColors = checked) }
            },
        )
        if (active.statusColors) {
            StatusIconColorTarget.entries.forEach { target ->
                SettingsAction(
                    title = target.title,
                    summary = "#%08X".format(target.read(active)),
                    icon = null,
                    onClick = { onPickColor(target) },
                )
            }
            StatusIconIntSlider(
                title = AppTextUi.tr("低电量阈值"),
                value = active.lowThreshold,
                valueRange = 5..30,
                unit = "%",
                defaultValue = defaults.lowThreshold,
                onPreview = { value -> state.previewActive { it.copy(lowThreshold = value) } },
                onCommit = state::commitPending,
            )
        }
    }
}

@Composable
private fun StatusIconLocationCard(state: StatusIconSettingsState) {
    val active = state.active
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = AppTextUi.tr("关闭后保留原图标"),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        PreferenceSwitch(
            title = AppTextUi.tr("自动避让超级岛"),
            summary = AppTextUi.tr("超级岛展开时自动精简或暂隐，避免重叠"),
            icon = null,
            checked = state.config.avoidIsland,
            onCheckedChange = { checked ->
                state.editConfig { it.copy(avoidIsland = checked) }
            },
        )
        PreferenceSwitch(
            title = AppTextUi.tr("下拉时保持三合一"),
            summary = AppTextUi.tr("通知栏与控制中心"),
            icon = null,
            checked = active.inShade,
            onCheckedChange = { checked ->
                state.editActive { it.copy(inShade = checked) }
            },
        )
        PreferenceSwitch(
            title = AppTextUi.tr("锁屏显示"),
            summary = AppTextUi.tr("锁屏顶部的系统图标区"),
            icon = null,
            checked = active.onLock,
            onCheckedChange = { checked ->
                state.editActive { it.copy(onLock = checked) }
            },
        )
        PreferenceSwitch(
            title = AppTextUi.tr("息屏显示"),
            summary = AppTextUi.tr("仅在系统息屏界面生效"),
            icon = null,
            checked = active.onAod,
            onCheckedChange = { checked ->
                state.editActive { it.copy(onAod = checked) }
            },
        )
    }
}

@Composable
private fun StatusIconActionsCard(
    onSave: () -> Unit,
    onReset: () -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        AppActionButton(
            onClick = onSave,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            Text(AppTextUi.tr("保存并写入系统配置"))
        }
        Spacer(modifier = Modifier.height(8.dp))
        AppActionButton(
            onClick = onReset,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(AppTextUi.tr("恢复当前样式默认参数"))
        }
    }
}

@Composable
private fun StatusIconDialogButtons(
    confirmText: String,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    androidx.compose.foundation.layout.Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppActionButton(
            onClick = onCancel,
            modifier = Modifier.weight(1f),
        ) {
            Text(AppTextUi.tr("取消"))
        }
        AppActionButton(
            onClick = onConfirm,
            modifier = Modifier.weight(1f),
            colors = ButtonDefaults.buttonColorsPrimary(),
        ) {
            Text(confirmText)
        }
    }
}

@Composable
private fun rememberBatteryPlugged(): Boolean {
    val context = LocalContext.current
    var plugged by remember { mutableStateOf(false) }

    DisposableEffect(context) {
        fun readPlugged(intent: Intent?): Boolean =
            (intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0

        val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        val sticky = if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(null, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(null, filter)
        }
        plugged = readPlugged(sticky)

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                plugged = readPlugged(intent)
            }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            context.registerReceiver(receiver, filter)
        }
        onDispose { context.unregisterReceiver(receiver) }
    }
    return plugged
}

private fun reloadSystemUi(): Boolean {
    return try {
        RootShell.start(
            "killall com.android.systemui 2>/dev/null || pkill -f com.android.systemui 2>/dev/null",
            true,
        ).waitFor() == 0
    } catch (_: Throwable) {
        false
    }
}

private enum class StatusIconColorTarget {
    CHARGING, LOW, SAVER, PERFORMANCE;

    val title: String
        get() = when (this) {
            CHARGING -> AppTextUi.tr("充电")
            LOW -> AppTextUi.tr("低电量")
            SAVER -> AppTextUi.tr("省电模式")
            PERFORMANCE -> AppTextUi.tr("性能模式")
        }

    fun read(settings: StyleSettings): Int = when (this) {
        CHARGING -> settings.chargingColor
        LOW -> settings.lowColor
        SAVER -> settings.saverColor
        PERFORMANCE -> settings.performanceColor
    }

    fun write(settings: StyleSettings, color: Int): StyleSettings = when (this) {
        CHARGING -> settings.copy(chargingColor = color)
        LOW -> settings.copy(lowColor = color)
        SAVER -> settings.copy(saverColor = color)
        PERFORMANCE -> settings.copy(performanceColor = color)
    }
}

private fun statusIconStyleName(style: CombinedStyle, ringStyle: RingStyle): String = when (style) {
    CombinedStyle.RING -> if (ringStyle == RingStyle.APPLE_DUO) {
        AppTextUi.tr("圆环 · iPhone Duo")
    } else {
        AppTextUi.tr(style.label)
    }
    else -> AppTextUi.tr(style.label)
}

private val STATUS_ICON_STYLES = listOf(
    CombinedStyle.CIRC_LAYERED,
    CombinedStyle.CIRC_GROUPED,
    CombinedStyle.CIRC_GROUPED_EIGHT,
    CombinedStyle.CIRC_CAPSULE,
    CombinedStyle.CAPSULE,
    CombinedStyle.CRESCENT,
    CombinedStyle.IOS26,
)
