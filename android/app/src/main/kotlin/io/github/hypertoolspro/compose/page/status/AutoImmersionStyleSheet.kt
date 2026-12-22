package io.github.hypertoolspro.compose.page.status

import io.github.hypertoolspro.AppTextUi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.compose.component.AppActionButton
import io.github.hypertoolspro.compose.component.AppActionTextButton
import io.github.hypertoolspro.compose.component.AppBottomSheet
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.AppTextField
import io.github.hypertoolspro.compose.component.ColorPaletteDialog
import io.github.hypertoolspro.compose.component.PreferenceDropdown
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SettingsAction
import io.github.hypertoolspro.compose.component.parseHexColor
import io.github.hypertoolspro.compose.component.toArgbHex
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 应用 / 活动 / 全局默认样式共用的编辑弹层。
 *
 * 目标 JSON 仍为 {"style", "color", "navColorDisabled", "dialogMode", "popupMode"}；
 * “跟随全局/跟随应用”写入空 style，由数据层删除对应键。dialogMode/popupMode 为 -1
 * 表示跟随上一级，与旧 StyleDialog 保持一致。
 */
@Composable
internal fun AutoImmersionStyleSheet(
    show: Boolean,
    title: String,
    current: JSONObject?,
    isDefault: Boolean,
    followApp: Boolean,
    defaultStyle: String,
    defaultExtras: JSONObject?,
    scope: AutoImmersionGlobalScope? = null,
    ownStyleCount: Int = 0,
    onFollowAll: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (AutoImmersionStyleSelection, AutoImmersionGlobalScope?) -> Unit,
) {
    val seed = "$show|${current?.toString().orEmpty()}|$isDefault|$followApp|$defaultStyle"
    val scopeSeed = "$seed|${scope?.global}|${scope?.excludeSystem}|${scope?.landscapeDisable}"
    val styleValues = if (isDefault) {
        listOf("disabled", "floating", "sf", "view", "color")
    } else {
        listOf("", "disabled", "floating", "sf", "view", "color")
    }
    val firstLabel = when {
        isDefault -> AppTextUi.tr("禁用")
        followApp -> AppTextUi.tr("不设置（跟随应用样式）")
        defaultStyle.isNotEmpty() -> AppTextUi.trFmt("跟随全局（当前 %1\$s）", autoImmersionStyleLabel(defaultStyle))
        else -> AppTextUi.tr("不设置（整个应用不生效）")
    }
    val styleLabels = styleValues.map { value ->
        if (value.isEmpty()) firstLabel else autoImmersionStyleLabel(value)
    }
    val modeValues = if (isDefault) listOf(0, 1, 2, 3) else listOf(-1, 0, 1, 2, 3)
    val modeLabels = if (isDefault) {
        listOf(AppTextUi.tr("禁用"), AppTextUi.tr("视图采样"), AppTextUi.tr("采样取色"), AppTextUi.tr("去除垫高"))
    } else {
        listOf(AppTextUi.tr("跟随全局"), AppTextUi.tr("禁用"), AppTextUi.tr("视图采样"), AppTextUi.tr("采样取色"), AppTextUi.tr("去除垫高"))
    }

    val rawStyle = current?.optString("style", "").orEmpty()
    val initialStyle = when {
        isDefault -> if (rawStyle in styleValues) rawStyle else "sf"
        else -> if (rawStyle in styleValues) rawStyle else ""
    }
    val initialColor = current?.optString("color", "").orEmpty().ifEmpty { "#FFFF0000" }
    val defaultNav = defaultExtras?.optInt("navColorDisabled", 0) ?: 0
    val initialNav = if (current != null && current.has("navColorDisabled")) {
        current.optInt("navColorDisabled", defaultNav)
    } else {
        defaultNav
    }
    val initialDialog = if (isDefault) {
        val value = current?.optInt("dialogMode", 1) ?: 1
        if (value < 0) 0 else value
    } else if (current != null && current.has("dialogMode")) {
        current.optInt("dialogMode", -1)
    } else {
        -1
    }
    val initialPopup = if (isDefault) {
        val value = current?.optInt("popupMode", 1) ?: 1
        if (value < 0) 0 else value
    } else if (current != null && current.has("popupMode")) {
        current.optInt("popupMode", -1)
    } else {
        -1
    }

    var style by remember(seed) { mutableStateOf(initialStyle) }
    var colorInput by remember(seed) { mutableStateOf(initialColor) }
    var navColorDisabled by remember(seed) { mutableStateOf(initialNav) }
    var dialogMode by remember(seed) { mutableStateOf(initialDialog) }
    var popupMode by remember(seed) { mutableStateOf(initialPopup) }
    var showColorPicker by remember(seed) { mutableStateOf(false) }
    var globalEnabled by remember(scopeSeed) { mutableStateOf(scope?.global ?: false) }
    var excludeSystem by remember(scopeSeed) { mutableStateOf(scope?.excludeSystem ?: true) }
    var landscapeDisable by remember(scopeSeed) { mutableStateOf(scope?.landscapeDisable ?: false) }
    val maxContentHeight = (LocalConfiguration.current.screenHeightDp * 0.52f)
        .coerceAtMost(520f)
        .dp

    AppBottomSheet(
        show = show,
        title = title,
        onDismissRequest = onDismiss,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = maxContentHeight),
            contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    PreferenceDropdown(
                        title = AppTextUi.tr("样式"),
                        summary = AppTextUi.tr("应用/活动单独设置优先于全局默认"),
                        icon = null,
                        items = styleLabels,
                        selectedIndex = styleValues.indexOf(style).coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            style = styleValues.getOrElse(index) { "" }
                        },
                    )
                    if (style == "color") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AppTextField(
                                value = colorInput,
                                onValueChange = { colorInput = it },
                                modifier = Modifier.weight(1f),
                                label = "#AARRGGBB",
                                useLabelAsPlaceholder = true,
                                singleLine = true,
                            )
                            AppActionTextButton(
                                text = AppTextUi.tr("取色"),
                                onClick = { showColorPicker = true },
                            )
                        }
                    }
                    PreferenceSwitch(
                        title = AppTextUi.tr("禁用应用导航栏颜色"),
                        summary = AppTextUi.tr("appNavColorDisabled（写入 navColorDisabled）"),
                        icon = null,
                        checked = navColorDisabled == 1,
                        onCheckedChange = { navColorDisabled = if (it) 1 else 0 },
                    )
                    PreferenceDropdown(
                        title = AppTextUi.tr("对话框模式"),
                        summary = if (isDefault) null else AppTextUi.tr("跟随全局时使用默认值"),
                        icon = null,
                        items = modeLabels,
                        selectedIndex = modeValues.indexOf(dialogMode).coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            dialogMode = modeValues.getOrElse(index) { -1 }
                        },
                    )
                    PreferenceDropdown(
                        title = AppTextUi.tr("弹窗模式"),
                        summary = if (isDefault) null else AppTextUi.tr("跟随全局时使用默认值"),
                        icon = null,
                        items = modeLabels,
                        selectedIndex = modeValues.indexOf(popupMode).coerceAtLeast(0),
                        onSelectedIndexChange = { index ->
                            popupMode = modeValues.getOrElse(index) { -1 }
                        },
                    )
                }
            }
            if (isDefault && ownStyleCount > 0 && onFollowAll != null) {
                item {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        SettingsAction(
                            title = AppTextUi.tr("全部改为跟随全局"),
                            summary = AppTextUi.trFmt("清除 %1\$s 个应用/活动单独样式", ownStyleCount),
                            icon = null,
                            onClick = onFollowAll,
                        )
                    }
                }
            }
            if (isDefault && scope != null) {
                item {
                    Text(
                        text = AppTextUi.tr("生效范围"),
                        fontSize = MiuixTheme.textStyles.body1.fontSize,
                        fontWeight = FontWeight.Medium,
                    )
                }
                item {
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        PreferenceSwitch(
                            title = AppTextUi.tr("全局生效"),
                            summary = if (globalEnabled) {
                                AppTextUi.tr("无需勾选应用，所有有 Activity 的应用都会生效")
                            } else {
                                AppTextUi.tr("只对自动记录应用名单生效")
                            },
                            icon = null,
                            checked = globalEnabled,
                            onCheckedChange = { globalEnabled = it },
                        )
                        PreferenceSwitch(
                            title = AppTextUi.tr("全局排除系统应用"),
                            summary = AppTextUi.tr("只在全局生效时可用"),
                            icon = null,
                            checked = excludeSystem,
                            enabled = globalEnabled,
                            onCheckedChange = { excludeSystem = it },
                        )
                        PreferenceSwitch(
                            title = AppTextUi.tr("横屏禁用沉浸规则"),
                            summary = AppTextUi.tr("横屏时不应用自动沉浸"),
                            icon = null,
                            checked = landscapeDisable,
                            onCheckedChange = { landscapeDisable = it },
                        )
                    }
                }
            }
            item {
                Text(
                    text = AppTextUi.tr("采样取色由系统实时取色；视图取色取应用底部约 1dp 颜色；") +
                        AppTextUi.tr("“去除垫高”使用 floating 模式。"),
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppActionTextButton(
                        text = AppTextUi.tr("取消"),
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    AppActionButton(
                        onClick = {
                            val finalStyle = if (isDefault) style.ifEmpty { "sf" } else style
                            val finalColor = normalizeAutoImmersionColor(colorInput) ?: "#FFFF0000"
                            val selection = AutoImmersionStyleSelection(
                                style = finalStyle,
                                color = finalColor,
                                navColorDisabled = navColorDisabled,
                                dialogMode = dialogMode,
                                popupMode = popupMode,
                            )
                            val finalScope = if (isDefault && scope != null) {
                                AutoImmersionGlobalScope(
                                    global = globalEnabled,
                                    excludeSystem = excludeSystem,
                                    landscapeDisable = landscapeDisable,
                                )
                            } else {
                                null
                            }
                            onSave(selection, finalScope)
                        },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(AppTextUi.tr("保存"))
                    }
                }
            }
        }
    }

    if (show && showColorPicker) {
        ColorPaletteDialog(
            show = true,
            title = AppTextUi.tr("选择颜色"),
            initialColor = parseHexColor(colorInput, Color.Red),
            onDismiss = { showColorPicker = false },
            onSave = { color ->
                colorInput = color.toArgbHex()
                showColorPicker = false
            },
        )
    }
}
