package io.github.hypertoolspro.compose.page.status

import io.github.hypertoolspro.AppTextUi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hyperlyric.status.combinedstatus.model.CombinedStyle
import com.hyperlyric.status.combinedstatus.model.StyleSettings
import com.hyperlyric.status.combinedstatus.model.isCircular
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.PreferenceDropdown
import io.github.hypertoolspro.compose.component.PreferenceSlider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

internal enum class StatusIconTuneGroup {
    SIZE, STROKE, POSITION;

    val label: String
        get() = when (this) {
            SIZE -> AppTextUi.tr("大小调节")
            STROKE -> AppTextUi.tr("粗细调节")
            POSITION -> AppTextUi.tr("位置调节")
        }
}

@Composable
internal fun StatusIconTuningCard(
    state: StatusIconSettingsState,
    group: StatusIconTuneGroup,
    onGroupChange: (StatusIconTuneGroup) -> Unit,
) {
    val active = state.active
    val defaults = state.currentDefaults
    val style = state.style
    val circular = style.isCircular
    val commit = state::commitPending

    AppCard(modifier = Modifier.fillMaxWidth()) {
        PreferenceDropdown(
            title = AppTextUi.tr("调节分组"),
            summary = AppTextUi.tr("滑块中间 = 100% / 0dp（当前基础值）"),
            icon = null,
            items = StatusIconTuneGroup.entries.map { it.label },
            selectedIndex = group.ordinal,
            onSelectedIndexChange = { onGroupChange(StatusIconTuneGroup.entries[it]) },
        )
        Text(
            text = AppTextUi.trFmt("当前样式：%1\$s", AppTextUi.tr(style.label)),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )

        when (group) {
            StatusIconTuneGroup.SIZE -> {
                PercentBaselineSlider(
                    title = AppTextUi.tr("蜂窝信号大小"),
                    base = defaults.signalScale,
                    value = active.signalScale,
                    onPreview = { value -> state.previewActive { it.copy(signalScale = value) } },
                    onCommit = commit,
                )
                PercentBaselineSlider(
                    title = AppTextUi.tr("飞行图标大小"),
                    base = defaults.airplaneScale,
                    value = active.airplaneScale,
                    onPreview = { value -> state.previewActive { it.copy(airplaneScale = value) } },
                    onCommit = commit,
                )
                PercentBaselineSlider(
                    title = AppTextUi.tr("Wi-Fi 大小"),
                    base = defaults.wifiScale,
                    value = active.wifiScale,
                    onPreview = { value -> state.previewActive { it.copy(wifiScale = value) } },
                    onCommit = commit,
                )
                PercentBaselineSlider(
                    title = AppTextUi.tr("5G / 网络文字大小"),
                    base = defaults.networkScale,
                    value = active.networkScale,
                    onPreview = { value -> state.previewActive { it.copy(networkScale = value) } },
                    onCommit = commit,
                )
                PercentBaselineSlider(
                    title = AppTextUi.tr("电池图标大小"),
                    base = defaults.batteryScale,
                    value = active.batteryScale,
                    onPreview = { value -> state.previewActive { it.copy(batteryScale = value) } },
                    onCommit = commit,
                )
                PercentBaselineSlider(
                    title = AppTextUi.tr("电量数字大小"),
                    base = defaults.textScale,
                    value = active.textScale,
                    offsetRange = -100..100,
                    limit = 250,
                    onPreview = { value -> state.previewActive { it.copy(textScale = value) } },
                    onCommit = commit,
                )
                if (!circular) {
                    PercentBaselineSlider(
                        title = AppTextUi.tr("充电闪电大小"),
                        base = defaults.boltScale,
                        value = active.boltScale,
                        onPreview = { value -> state.previewActive { it.copy(boltScale = value) } },
                        onCommit = commit,
                    )
                }
                if (style == CombinedStyle.CAPSULE) {
                    PercentBaselineSlider(
                        title = AppTextUi.tr("胶囊时间大小"),
                        base = defaults.clockScale,
                        value = active.clockScale,
                        offsetRange = -100..100,
                        limit = 250,
                        onPreview = { value -> state.previewActive { it.copy(clockScale = value) } },
                        onCommit = commit,
                    )
                }
            }

            StatusIconTuneGroup.STROKE -> {
                if (style != CombinedStyle.IOS26) {
                    PercentBaselineSlider(
                        title = AppTextUi.tr("外圈粗细"),
                        base = defaults.stroke,
                        value = active.stroke,
                        onPreview = { value -> state.previewActive { it.copy(stroke = value) } },
                        onCommit = commit,
                    )
                }
                PercentBaselineSlider(
                    title = AppTextUi.tr("蜂窝信号粗细"),
                    base = defaults.signalStroke,
                    value = active.signalStroke,
                    onPreview = { value -> state.previewActive { it.copy(signalStroke = value) } },
                    onCommit = commit,
                )
                PercentBaselineSlider(
                    title = AppTextUi.tr("Wi-Fi 粗细"),
                    base = defaults.wifiStroke,
                    value = active.wifiStroke,
                    onPreview = { value -> state.previewActive { it.copy(wifiStroke = value) } },
                    onCommit = commit,
                )
                WeightBaselineSlider(
                    title = AppTextUi.tr("5G / 网络字重"),
                    base = defaults.networkWeight,
                    value = active.networkWeight,
                    onPreview = { value -> state.previewActive { it.copy(networkWeight = value) } },
                    onCommit = commit,
                )
                WeightBaselineSlider(
                    title = AppTextUi.tr("电量数字字重"),
                    base = defaults.textWeight,
                    value = active.textWeight,
                    onPreview = { value -> state.previewActive { it.copy(textWeight = value) } },
                    onCommit = commit,
                )
                if (!circular) {
                    PercentBaselineSlider(
                        title = AppTextUi.tr("充电闪电粗细"),
                        base = defaults.boltStroke,
                        value = active.boltStroke,
                        onPreview = { value -> state.previewActive { it.copy(boltStroke = value) } },
                        onCommit = commit,
                    )
                }
                if (style == CombinedStyle.CAPSULE) {
                    WeightBaselineSlider(
                        title = AppTextUi.tr("胶囊时间字重"),
                        base = defaults.clockWeight,
                        value = active.clockWeight,
                        onPreview = { value -> state.previewActive { it.copy(clockWeight = value) } },
                        onCommit = commit,
                    )
                }
            }

            StatusIconTuneGroup.POSITION -> {
                PositionBaselineSlider(
                    title = AppTextUi.tr("电池图标 左右"),
                    base = defaults.batteryOffsetX,
                    value = active.batteryOffsetX,
                    onPreview = { value -> state.previewActive { it.copy(batteryOffsetX = value) } },
                    onCommit = commit,
                )
                PositionBaselineSlider(
                    title = AppTextUi.tr("电池图标 上下"),
                    base = defaults.batteryOffsetY,
                    value = active.batteryOffsetY,
                    onPreview = { value -> state.previewActive { it.copy(batteryOffsetY = value) } },
                    onCommit = commit,
                )
                if (style == CombinedStyle.CAPSULE) {
                    PositionBaselineSlider(
                        title = AppTextUi.tr("时间 左右"),
                        base = defaults.timeOffsetX,
                        value = active.timeOffsetX,
                        onPreview = { value -> state.previewActive { it.copy(timeOffsetX = value) } },
                        onCommit = commit,
                    )
                    PositionBaselineSlider(
                        title = AppTextUi.tr("时间 上下"),
                        base = defaults.timeOffsetY,
                        value = active.timeOffsetY,
                        onPreview = { value -> state.previewActive { it.copy(timeOffsetY = value) } },
                        onCommit = commit,
                    )
                }
                PositionBaselineSlider(
                    title = AppTextUi.tr("电量文字 左右"),
                    base = defaults.textOffsetX,
                    value = active.textOffsetX,
                    onPreview = { value -> state.previewActive { it.copy(textOffsetX = value) } },
                    onCommit = commit,
                )
                PositionBaselineSlider(
                    title = AppTextUi.tr("电量文字 上下"),
                    base = defaults.textOffsetY,
                    value = active.textOffsetY,
                    onPreview = { value -> state.previewActive { it.copy(textOffsetY = value) } },
                    onCommit = commit,
                )
                PositionBaselineSlider(
                    title = AppTextUi.tr("WiFi 图标 左右"),
                    base = defaults.wifiOffsetX,
                    value = active.wifiOffsetX,
                    onPreview = { value -> state.previewActive { it.copy(wifiOffsetX = value) } },
                    onCommit = commit,
                )
                PositionBaselineSlider(
                    title = AppTextUi.tr("WiFi 图标 上下"),
                    base = defaults.wifiOffsetY,
                    value = active.wifiOffsetY,
                    onPreview = { value -> state.previewActive { it.copy(wifiOffsetY = value) } },
                    onCommit = commit,
                )
                PositionBaselineSlider(
                    title = AppTextUi.tr("信号 左右"),
                    base = defaults.signalOffsetX,
                    value = active.signalOffsetX,
                    onPreview = { value -> state.previewActive { it.copy(signalOffsetX = value) } },
                    onCommit = commit,
                )
                PositionBaselineSlider(
                    title = AppTextUi.tr("信号 上下"),
                    base = defaults.signalOffsetY,
                    value = active.signalOffsetY,
                    onPreview = { value -> state.previewActive { it.copy(signalOffsetY = value) } },
                    onCommit = commit,
                )
                PositionBaselineSlider(
                    title = AppTextUi.tr("飞行模式图标 左右"),
                    base = defaults.airplaneOffsetX,
                    value = active.airplaneOffsetX,
                    onPreview = { value -> state.previewActive { it.copy(airplaneOffsetX = value) } },
                    onCommit = commit,
                )
                PositionBaselineSlider(
                    title = AppTextUi.tr("飞行模式图标 上下"),
                    base = defaults.airplaneOffsetY,
                    value = active.airplaneOffsetY,
                    onPreview = { value -> state.previewActive { it.copy(airplaneOffsetY = value) } },
                    onCommit = commit,
                )
                if (!circular) {
                    PositionBaselineSlider(
                        title = AppTextUi.tr("充电闪电 左右"),
                        base = defaults.boltOffsetX,
                        value = active.boltOffsetX,
                        onPreview = { value -> state.previewActive { it.copy(boltOffsetX = value) } },
                        onCommit = commit,
                    )
                    PositionBaselineSlider(
                        title = AppTextUi.tr("充电闪电 上下"),
                        base = defaults.boltOffsetY,
                        value = active.boltOffsetY,
                        onPreview = { value -> state.previewActive { it.copy(boltOffsetY = value) } },
                        onCommit = commit,
                    )
                }
            }
        }
    }
}

/** 绝对值滑杆，例如整体高度、iOS26 间距和低电量阈值。 */
@Composable
internal fun StatusIconIntSlider(
    title: String,
    value: Int,
    valueRange: IntRange,
    unit: String,
    defaultValue: Int,
    onPreview: (Int) -> Unit,
    onCommit: () -> Unit,
) {
    PreferenceSlider(
        title = title,
        icon = null,
        value = value.coerceIn(valueRange).toFloat(),
        valueText = "$value$unit",
        valueRange = valueRange.first.toFloat()..valueRange.last.toFloat(),
        steps = (valueRange.last - valueRange.first - 1).coerceAtLeast(0),
        resetVisible = value != defaultValue,
        onReset = {
            onPreview(defaultValue)
            onCommit()
        },
        onValueChange = { raw ->
            onPreview(raw.roundToInt().coerceIn(valueRange))
        },
        onValueChangeFinished = onCommit,
    )
}

@Composable
private fun PercentBaselineSlider(
    title: String,
    base: Int,
    value: Int,
    offsetRange: IntRange = -50..50,
    limit: Int = 150,
    onPreview: (Int) -> Unit,
    onCommit: () -> Unit,
) {
    val offset = ((value - base).toFloat()).roundToInt().coerceIn(offsetRange.first, offsetRange.last)
    PreferenceSlider(
        title = title,
        icon = null,
        value = offset.toFloat(),
        valueText = "${100 + offset}%",
        valueRange = offsetRange.first.toFloat()..offsetRange.last.toFloat(),
        steps = (offsetRange.last - offsetRange.first - 1).coerceAtLeast(0),
        resetVisible = value != base,
        onReset = {
            onPreview(base)
            onCommit()
        },
        onValueChange = { raw ->
            val nextOffset = raw.roundToInt()
            onPreview((base + nextOffset).coerceIn(10, limit))
        },
        onValueChangeFinished = onCommit,
    )
}

@Composable
private fun WeightBaselineSlider(
    title: String,
    base: Int,
    value: Int,
    onPreview: (Int) -> Unit,
    onCommit: () -> Unit,
) {
    val normalizedBase = StyleSettings.normalizeWeight(base)
    val offset = ((value - base).toFloat() / 50f).roundToInt().coerceIn(-6, 6)
    PreferenceSlider(
        title = title,
        icon = null,
        value = offset.toFloat(),
        valueText = "${100 + offset * 10}%",
        valueRange = -6f..6f,
        steps = 11,
        resetVisible = value != normalizedBase,
        onReset = {
            onPreview(normalizedBase)
            onCommit()
        },
        onValueChange = { raw ->
            val nextOffset = raw.roundToInt()
            onPreview(StyleSettings.normalizeWeight(base + nextOffset * 50))
        },
        onValueChangeFinished = onCommit,
    )
}

@Composable
private fun PositionBaselineSlider(
    title: String,
    base: Int,
    value: Int,
    onPreview: (Int) -> Unit,
    onCommit: () -> Unit,
) {
    val offset = ((value - base).toFloat()).roundToInt().coerceIn(-10, 10)
    val normalizedBase = base.coerceIn(-30, 30)
    PreferenceSlider(
        title = title,
        icon = null,
        value = offset.toFloat(),
        valueText = "${offset}dp",
        valueRange = -10f..10f,
        steps = 19,
        resetVisible = value != normalizedBase,
        onReset = {
            onPreview(normalizedBase)
            onCommit()
        },
        onValueChange = { raw ->
            val nextOffset = raw.roundToInt()
            onPreview((base + nextOffset).coerceIn(-30, 30))
        },
        onValueChangeFinished = onCommit,
    )
}
