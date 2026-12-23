package io.github.hypertoolspro.compose.page.settings

import io.github.hypertoolspro.compose.component.appSwitchColors
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.imageVector
import io.github.hypertoolspro.compose.component.AppActionTextButton
import io.github.hypertoolspro.compose.component.AppActionButton
import io.github.hypertoolspro.compose.component.AppTextField
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.AppDialog
import io.github.hypertoolspro.compose.component.ColorPaletteDialog
import io.github.hypertoolspro.compose.component.PageDropdownPreference
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.RestartScopeDialog
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.component.parseHexColor
import io.github.hypertoolspro.compose.component.toArgbHex
import io.github.hypertoolspro.compose.data.DefaultConfigSettings
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.channel.STATUS_BAR_ICON_HIDE
import io.github.hypertoolspro.compose.data.channel.STATUS_BAR_ICON_SHOW
import io.github.hypertoolspro.compose.data.channel.STATUS_BAR_ICON_SYSTEM
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.compose.page.settings.appearance.KEY_FOCUS_NOTIFICATION_MATCH_NORMAL
import io.github.hypertoolspro.compose.page.settings.extensions.DownloadManagerHookContent
import io.github.hypertoolspro.compose.page.settings.extensions.ExtensionSettingsDetail
import io.github.hypertoolspro.compose.page.settings.extensions.RESTART_SCOPE_DOWNLOAD_MANAGER
import io.github.hypertoolspro.compose.page.settings.extensions.RESTART_SCOPE_SCREENSHOT
import io.github.hypertoolspro.compose.page.settings.extensions.RESTART_SCOPE_SYSTEM_UI
import io.github.hypertoolspro.compose.page.settings.extensions.RESTART_SCOPE_XMSF
import io.github.hypertoolspro.compose.page.settings.extensions.ScreenshotHookContent
import io.github.hypertoolspro.compose.page.settings.extensions.SystemUiHookContent
import io.github.hypertoolspro.compose.page.settings.extensions.XmsfHookContent
import io.github.hypertoolspro.compose.page.settings.extensions.rememberHookScopeActions
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference

@Composable
internal fun DefaultConfigPage(
    prefs: FlutterPrefsRepository,
    onBack: () -> Unit,
    onOpenExtensionSettings: (ExtensionSettingsDetail) -> Unit,
) {
    var settings by remember { mutableStateOf(prefs.defaultConfigSettings()) }
    var timeoutText by remember { mutableStateOf(settings.timeout.toString()) }
    var showTimeoutDialog by remember { mutableStateOf(false) }
    var showRestartDialog by remember { mutableStateOf(false) }
    val hookActions = rememberHookScopeActions()
    val focusCardMatchNormal = rememberBooleanPreference(
        prefs,
        KEY_FOCUS_NOTIFICATION_MATCH_NORMAL,
        false,
    )
    val restartPackages = remember {
        RESTART_SCOPE_SYSTEM_UI + RESTART_SCOPE_XMSF +
            RESTART_SCOPE_SCREENSHOT + RESTART_SCOPE_DOWNLOAD_MANAGER
    }
    var activeColorTarget by remember { mutableStateOf<DefaultColorTarget?>(null) }
    var selectedColor by remember { mutableStateOf(Color.Red) }
    val glowModes = remember { listOf(GLOW_ON, GLOW_OFF, GLOW_FOLLOW_DYNAMIC) }
    val glowModeLabels = listOf(
        stringResource(R.string.enabled_option),
        stringResource(R.string.disabled_option),
        stringResource(R.string.follow_dynamic_color),
    )
    val marqueeAutoHideValues = remember { listOf("off", "1", "2", "1_override", "2_override") }
    val marqueeAutoHideLabels = listOf(
        stringResource(R.string.disabled_option),
        stringResource(R.string.marquee_once),
        stringResource(R.string.marquee_twice),
        stringResource(R.string.marquee_once_override),
        stringResource(R.string.marquee_twice_override),
    )
    val statusBarIconValues = remember {
        listOf(STATUS_BAR_ICON_SHOW, STATUS_BAR_ICON_HIDE, STATUS_BAR_ICON_SYSTEM)
    }
    val statusBarIconLabels = listOf(
        stringResource(R.string.enabled_option),
        stringResource(R.string.disabled_option),
        stringResource(R.string.follow_system),
    )
    val statusBarIconSummary = stringResource(
        when (settings.statusBarIcon) {
            STATUS_BAR_ICON_SHOW -> R.string.status_bar_icon_subtitle_show
            STATUS_BAR_ICON_HIDE -> R.string.status_bar_icon_subtitle_hide
            else -> R.string.status_bar_icon_subtitle_system
        },
    )

    fun update(value: DefaultConfigSettings) {
        settings = value
        prefs.setDefaultConfigSettings(value)
    }

    DetailPage(
        title = stringResource(R.string.default_config),
        onBack = onBack,
        actionIcon = MiuixIcons.Symbol.Refresh.imageVector,
        actionDescription = stringResource(R.string.restart_scope),
        onAction = { showRestartDialog = true },
        snackbarHost = { SnackbarHost(hookActions.snackbar) },
    ) {
        item {
            SectionTitle(stringResource(R.string.behavior))
            AppCard {
                SwitchPreference(switchColors = appSwitchColors(),
                    checked = settings.firstFloat,
                    onCheckedChange = { update(settings.copy(firstFloat = it)) },
                    title = stringResource(R.string.first_float),
                    summary = stringResource(R.string.first_float_summary),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                )
                SwitchPreference(switchColors = appSwitchColors(),
                    checked = settings.aodText,
                    onCheckedChange = { update(settings.copy(aodText = it)) },
                    title = stringResource(R.string.aod_text),
                    summary = stringResource(R.string.aod_text_summary),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                )
                SwitchPreference(switchColors = appSwitchColors(),
                    checked = settings.enableFloat,
                    onCheckedChange = { update(settings.copy(enableFloat = it)) },
                    title = stringResource(R.string.update_float),
                    summary = stringResource(R.string.update_float_summary),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                )
                SwitchPreference(switchColors = appSwitchColors(),
                    checked = settings.focusNotification,
                    onCheckedChange = { update(settings.copy(focusNotification = it)) },
                    title = stringResource(R.string.focus_notification),
                    summary = stringResource(R.string.focus_notification_summary),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                )
                SwitchPreference(switchColors = appSwitchColors(),
                    checked = focusCardMatchNormal.value,
                    onCheckedChange = {
                        focusCardMatchNormal.value = it
                        prefs.putBoolean(KEY_FOCUS_NOTIFICATION_MATCH_NORMAL, it)
                    },
                    title = stringResource(R.string.focus_notification_match_normal),
                    summary = stringResource(R.string.focus_notification_match_normal_summary),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                )
                SwitchPreference(switchColors = appSwitchColors(),
                    checked = settings.suppressHeadsUp,
                    onCheckedChange = { update(settings.copy(suppressHeadsUp = it)) },
                    title = stringResource(R.string.suppress_heads_up_notification),
                    summary = stringResource(R.string.suppress_heads_up_notification_summary),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                )
                SwitchPreference(switchColors = appSwitchColors(),
                    checked = settings.restoreLockscreen,
                    onCheckedChange = { update(settings.copy(restoreLockscreen = it)) },
                    title = stringResource(R.string.restore_lockscreen),
                    summary = stringResource(R.string.restore_lockscreen_summary),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                )
                ArrowPreference(
                    title = stringResource(R.string.auto_disappear),
                    summary = stringResource(R.string.seconds_value, settings.timeout),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                    onClick = {
                        timeoutText = settings.timeout.toString()
                        showTimeoutDialog = true
                    },
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.appearance))
            AppCard {
                SwitchPreference(switchColors = appSwitchColors(),
                    checked = settings.marquee,
                    onCheckedChange = { update(settings.copy(marquee = it)) },
                    title = stringResource(R.string.marquee_channel),
                    summary = stringResource(R.string.marquee_channel_summary),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                )
                PageDropdownPreference(
                    items = marqueeAutoHideLabels,
                    selectedIndex = marqueeAutoHideValues.indexOf(settings.marqueeAutoHide).coerceAtLeast(0),
                    title = stringResource(R.string.marquee_auto_hide),
                    summary = stringResource(R.string.marquee_auto_hide_summary),
                    enabled = settings.marquee,
                    insideMargin = DEFAULT_ITEM_MARGIN,
                    onSelectedIndexChange = { index ->
                        update(settings.copy(marqueeAutoHide = marqueeAutoHideValues[index]))
                    },
                )
                SwitchPreference(switchColors = appSwitchColors(),
                    checked = settings.dynamicHighlightColor,
                    onCheckedChange = { update(settings.copy(dynamicHighlightColor = it)) },
                    title = stringResource(R.string.dynamic_highlight_color),
                    summary = stringResource(R.string.dynamic_highlight_color_summary),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                )
                SwitchPreference(switchColors = appSwitchColors(),
                    checked = settings.showIslandIcon,
                    onCheckedChange = { update(settings.copy(showIslandIcon = it)) },
                    title = stringResource(R.string.island_icon),
                    summary = stringResource(R.string.island_icon_summary),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                )
                PageDropdownPreference(
                    items = statusBarIconLabels,
                    selectedIndex = statusBarIconValues.indexOf(settings.statusBarIcon).coerceAtLeast(0),
                    title = stringResource(R.string.preserve_small_icon),
                    summary = statusBarIconSummary,
                    insideMargin = DEFAULT_ITEM_MARGIN,
                    onSelectedIndexChange = { index ->
                        update(settings.copy(statusBarIcon = statusBarIconValues[index]))
                    },
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.outer_glow))
            AppCard {
                PageDropdownPreference(
                    items = glowModeLabels,
                    selectedIndex = glowModes.indexOf(settings.outerGlow).coerceAtLeast(0),
                    title = stringResource(R.string.focus_outer_glow),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                    onSelectedIndexChange = { index ->
                        val mode = glowModes[index]
                        update(
                            settings.copy(
                                outerGlow = mode,
                                forceOuterGlow = settings.forceOuterGlow && mode != GLOW_OFF,
                            ),
                        )
                    },
                )
                AnimatedVisibility(visible = settings.outerGlow != GLOW_OFF) {
                    SwitchPreference(switchColors = appSwitchColors(),
                        checked = settings.forceOuterGlow,
                        onCheckedChange = { update(settings.copy(forceOuterGlow = it)) },
                        title = stringResource(R.string.force_outer_glow),
                        summary = stringResource(R.string.force_focus_outer_glow_summary),
                        insideMargin = DEFAULT_ITEM_MARGIN,
                    )
                }
                AnimatedVisibility(visible = settings.outerGlow == GLOW_ON) {
                    ArrowPreference(
                        title = stringResource(R.string.out_effect_color),
                        summary = settings.outEffectColor.takeIf(String::isNotEmpty),
                        insideMargin = DEFAULT_ITEM_MARGIN,
                        onClick = {
                            selectedColor = parseHexColor(settings.outEffectColor)
                            activeColorTarget = DefaultColorTarget.Focus
                        },
                    )
                }
                PageDropdownPreference(
                    items = glowModeLabels,
                    selectedIndex = glowModes.indexOf(settings.islandOuterGlow).coerceAtLeast(0),
                    title = stringResource(R.string.island_outer_glow),
                    insideMargin = DEFAULT_ITEM_MARGIN,
                    onSelectedIndexChange = { index ->
                        val mode = glowModes[index]
                        update(
                            settings.copy(
                                islandOuterGlow = mode,
                                forceIslandOuterGlow = settings.forceIslandOuterGlow && mode != GLOW_OFF,
                            ),
                        )
                    },
                )
                AnimatedVisibility(visible = settings.islandOuterGlow != GLOW_OFF) {
                    SwitchPreference(switchColors = appSwitchColors(),
                        checked = settings.forceIslandOuterGlow,
                        onCheckedChange = { update(settings.copy(forceIslandOuterGlow = it)) },
                        title = stringResource(R.string.force_outer_glow),
                        summary = stringResource(R.string.force_island_outer_glow_summary),
                        insideMargin = DEFAULT_ITEM_MARGIN,
                    )
                }
                AnimatedVisibility(visible = settings.islandOuterGlow == GLOW_ON) {
                    ArrowPreference(
                        title = stringResource(R.string.out_effect_color),
                        summary = settings.islandOuterGlowColor.takeIf(String::isNotEmpty),
                        insideMargin = DEFAULT_ITEM_MARGIN,
                        onClick = {
                            selectedColor = parseHexColor(settings.islandOuterGlowColor)
                            activeColorTarget = DefaultColorTarget.Island
                        },
                    )
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.system_ui))
            SystemUiHookContent(prefs, onOpenExtensionSettings, hookActions)
        }
        item {
            SectionTitle(stringResource(R.string.xmsf))
            XmsfHookContent(prefs, hookActions)
        }
        item {
            SectionTitle(stringResource(R.string.ext_screenshot))
            ScreenshotHookContent(prefs, hookActions)
        }
        item {
            SectionTitle(stringResource(R.string.ext_download_manager))
            DownloadManagerHookContent(prefs, hookActions)
        }
    }

    AppDialog(
        show = showTimeoutDialog,
        title = stringResource(R.string.auto_disappear),
        onDismissRequest = { showTimeoutDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            AppTextField(
                value = timeoutText,
                onValueChange = { raw -> timeoutText = raw.filter(Char::isDigit).take(9) },
                modifier = Modifier.fillMaxWidth(),
                label = stringResource(R.string.seconds),
                useLabelAsPlaceholder = true,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppActionTextButton(
                    text = stringResource(R.string.cancel),
                    onClick = { showTimeoutDialog = false },
                    modifier = Modifier.weight(1f),
                )
                AppActionButton(
                    onClick = {
                        val timeout = timeoutText.toIntOrNull()?.takeIf { it >= 1 }
                            ?: settings.timeout
                        timeoutText = timeout.toString()
                        update(settings.copy(timeout = timeout))
                        showTimeoutDialog = false
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) { Text(stringResource(R.string.save)) }
            }
        }
    }

    ColorPaletteDialog(
        show = activeColorTarget != null,
        title = stringResource(R.string.out_effect_color),
        initialColor = selectedColor,
        onDismiss = { activeColorTarget = null },
        onDelete = {
            when (activeColorTarget) {
                DefaultColorTarget.Focus -> update(settings.copy(outEffectColor = ""))
                DefaultColorTarget.Island -> update(settings.copy(islandOuterGlowColor = ""))
                null -> Unit
            }
            activeColorTarget = null
        },
        onSave = { color ->
            when (activeColorTarget) {
                DefaultColorTarget.Focus -> update(settings.copy(outEffectColor = color.toArgbHex()))
                DefaultColorTarget.Island -> update(settings.copy(islandOuterGlowColor = color.toArgbHex()))
                null -> Unit
            }
            activeColorTarget = null
        },
    )
    RestartScopeDialog(
        show = showRestartDialog,
        onDismiss = { showRestartDialog = false },
        allowedPackages = restartPackages,
        preselectedPackages = restartPackages,
        title = stringResource(R.string.restart_scope),
    )

}

private enum class DefaultColorTarget { Focus, Island }

private val DEFAULT_ITEM_MARGIN = PaddingValues(horizontal = 18.dp, vertical = 14.dp)
private const val GLOW_ON = "on"
private const val GLOW_OFF = "off"
private const val GLOW_FOLLOW_DYNAMIC = "follow_dynamic"
