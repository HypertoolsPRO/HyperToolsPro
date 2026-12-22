package io.github.hypertoolspro.compose.page.status

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.dsh.pillmaster.Cfg
import com.dsh.pillmaster.StatusGestureBridge
import io.github.hypertoolspro.AppTextUi
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.PreferenceDropdown
import io.github.hypertoolspro.compose.component.PreferenceSlider
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Composable
internal fun StatusBarNetworkIconsPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val state = remember { LegacyStatusGestureState(context) }
    val coroutineScope = rememberCoroutineScope()
    val cfg = state.cfg
    val defaults = remember { Cfg() }

    DisposableEffect(Unit) { onDispose { state.flush() } }

    DetailPage(
        title = AppTextUi.tr("网络图标"),
        onBack = {
            state.flush()
            onBack()
        },
    ) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = AppTextUi.tr("启用自定义网速图标"),
                    summary = AppTextUi.tr("开启时打开系统网速图标，关闭时保持官方网速图标"),
                    icon = null,
                    checked = cfg.netEnabled,
                    onCheckedChange = { value ->
                        state.update { it.netEnabled = value }
                        if (value) {
                            coroutineScope.launch(Dispatchers.IO) {
                                StatusGestureBridge.runRoot(
                                    "settings put system status_bar_show_network_speed 1",
                                )
                            }
                        }
                    },
                )
                PreferenceDropdown(
                    title = AppTextUi.tr("样式"),
                    summary = null,
                    icon = null,
                    items = listOf(AppTextUi.tr("默认"), AppTextUi.tr("上下行双排"), AppTextUi.tr("单行")),
                    selectedIndex = (cfg.netStyle - 1).coerceIn(0, 2),
                    onSelectedIndexChange = { value ->
                        state.update { it.netStyle = value + 1 }
                    },
                )
                PreferenceDropdown(
                    title = AppTextUi.tr("指示器图标"),
                    summary = null,
                    icon = null,
                    items = listOf(AppTextUi.tr("无"), AppTextUi.tr("箭头"), AppTextUi.tr("圆点")),
                    selectedIndex = (cfg.netIndicator - 1).coerceIn(0, 2),
                    onSelectedIndexChange = { value ->
                        state.update { it.netIndicator = value + 1 }
                    },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("慢速水平"),
                    icon = null,
                    value = cfg.netLowLevel.toFloat(),
                    valueText = "${cfg.netLowLevel} KB/s",
                    valueRange = 0f..100f,
                    steps = 99,
                    resetVisible = cfg.netLowLevel != defaults.netLowLevel,
                    onReset = {
                        state.update { it.netLowLevel = defaults.netLowLevel }
                    },
                    onValueChange = { value -> state.edit { it.netLowLevel = value.toInt() } },
                    onValueChangeFinished = { state.commit() },
                )
                PreferenceSwitch(
                    title = AppTextUi.tr("网速隐藏 B/s 单位"),
                    summary = AppTextUi.tr("低速单位 B/s 不显示"),
                    icon = null,
                    checked = cfg.netHideUnit,
                    onCheckedChange = { value -> state.update { it.netHideUnit = value } },
                )
                PreferenceDropdown(
                    title = AppTextUi.tr("水平对齐"),
                    summary = null,
                    icon = null,
                    items = listOf(AppTextUi.tr("默认"), AppTextUi.tr("左"), AppTextUi.tr("中"), AppTextUi.tr("右")),
                    selectedIndex = (cfg.netAlign - 1).coerceIn(0, 3),
                    onSelectedIndexChange = { value -> state.update { it.netAlign = value + 1 } },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("粗细"),
                    icon = null,
                    value = cfg.netWeightPct.toFloat(),
                    valueText = "${cfg.netWeightPct}%",
                    valueRange = 0f..100f,
                    steps = 99,
                    resetVisible = cfg.netWeightPct != defaults.netWeightPct,
                    onReset = {
                        state.update { it.netWeightPct = defaults.netWeightPct }
                    },
                    onValueChange = { value -> state.edit { it.netWeightPct = value.toInt() } },
                    onValueChangeFinished = { state.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("网速字体大小"),
                    icon = null,
                    value = cfg.netFontSize.toFloat(),
                    valueText = "${cfg.netFontSize} sp",
                    valueRange = 8f..30f,
                    steps = 21,
                    resetVisible = cfg.netFontSize != defaults.netFontSize,
                    onReset = {
                        state.update { it.netFontSize = defaults.netFontSize }
                    },
                    onValueChange = { value -> state.edit { it.netFontSize = value.toInt() } },
                    onValueChangeFinished = { state.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("固定宽度"),
                    icon = null,
                    value = cfg.netFixedWidth.toFloat(),
                    valueText = "${cfg.netFixedWidth} dp",
                    valueRange = 0f..100f,
                    steps = 99,
                    resetVisible = cfg.netFixedWidth != defaults.netFixedWidth,
                    onReset = {
                        state.update { it.netFixedWidth = defaults.netFixedWidth }
                    },
                    onValueChange = { value -> state.edit { it.netFixedWidth = value.toInt() } },
                    onValueChangeFinished = { state.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("左侧间距"),
                    icon = null,
                    value = cfg.netMarginLeft.toFloat(),
                    valueText = "${cfg.netMarginLeft} dp",
                    valueRange = 0f..30f,
                    steps = 29,
                    resetVisible = cfg.netMarginLeft != defaults.netMarginLeft,
                    onReset = {
                        state.update { it.netMarginLeft = defaults.netMarginLeft }
                    },
                    onValueChange = { value -> state.edit { it.netMarginLeft = value.toInt() } },
                    onValueChangeFinished = { state.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("右侧间距"),
                    icon = null,
                    value = cfg.netMarginRight.toFloat(),
                    valueText = "${cfg.netMarginRight} dp",
                    valueRange = 0f..30f,
                    steps = 29,
                    resetVisible = cfg.netMarginRight != defaults.netMarginRight,
                    onReset = {
                        state.update { it.netMarginRight = defaults.netMarginRight }
                    },
                    onValueChange = { value -> state.edit { it.netMarginRight = value.toInt() } },
                    onValueChangeFinished = { state.commit() },
                )
                PreferenceSlider(
                    title = AppTextUi.tr("上下偏移量"),
                    icon = null,
                    value = cfg.netOffsetY.toFloat(),
                    valueText = "${cfg.netOffsetY} dp",
                    valueRange = 0f..16f,
                    steps = 15,
                    resetVisible = cfg.netOffsetY != defaults.netOffsetY,
                    onReset = {
                        state.update { it.netOffsetY = defaults.netOffsetY }
                    },
                    onValueChange = { value -> state.edit { it.netOffsetY = value.toInt() } },
                    onValueChangeFinished = { state.commit() },
                )
            }
        }
    }
}
