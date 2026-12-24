package io.github.hypertoolspro.compose.page.settings.extensions

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.PreferenceDropdown
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.compose.data.rememberStringPreference
import io.github.hypertoolspro.compose.service.XposedScopeService
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState

@Composable
internal fun VolumeIslandPage(prefs: FlutterPrefsRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val scopeFailed = stringResource(R.string.ext_scope_failed)
    val restartRequired = stringResource(R.string.restart_scope_app)
    val enabled = rememberBooleanPreference(prefs, KEY_VOLUME_ISLAND, false)
    val priority = rememberStringPreference(
        prefs,
        KEY_VOLUME_ISLAND_PRIORITY,
        VOLUME_PRIORITY_SYSTEM,
    )
    val numberStyle = rememberBooleanPreference(prefs, KEY_VOLUME_ISLAND_NUMBER, false)
    val smallOutline = rememberBooleanPreference(prefs, KEY_VOLUME_ISLAND_SMALL_OUTLINE, false)
    val hideStock = rememberBooleanPreference(prefs, KEY_VOLUME_ISLAND_HIDE_STOCK, false)
    val hideNativeSilentDnd = rememberBooleanPreference(
        prefs,
        KEY_VOLUME_ISLAND_HIDE_NATIVE_SILENT_DND,
        true,
    )
    val stockLandscape = rememberBooleanPreference(
        prefs,
        KEY_VOLUME_ISLAND_STOCK_LANDSCAPE,
        false,
    )
    val panel = rememberBooleanPreference(prefs, KEY_VOLUME_ISLAND_PANEL, false)
    val panelHost = rememberStringPreference(
        prefs,
        KEY_VOLUME_ISLAND_PANEL_HOST,
        VOLUME_PANEL_HOST_ISLAND,
    )
    val ringerOptions = rememberBooleanPreference(
        prefs,
        KEY_VOLUME_ISLAND_RINGER_OPTIONS,
        true,
    )
    val priorityValues = listOf(
        VOLUME_PRIORITY_SYSTEM,
        VOLUME_PRIORITY_LOW,
        VOLUME_PRIORITY_HIGH,
        VOLUME_PRIORITY_TOP,
        VOLUME_PRIORITY_MAX,
    )
    val priorityLabels = listOf(
        stringResource(R.string.follow_system),
        stringResource(R.string.island_priority_low),
        stringResource(R.string.island_priority_high),
        stringResource(R.string.island_priority_top),
        stringResource(R.string.island_priority_volume_max),
    )

    fun show(message: String) {
        scope.launch { snackbar.showSnackbar(message) }
    }

    HookExtensionScaffold(
        title = stringResource(R.string.volume_island),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
        restartPackages = RESTART_SCOPE_ISLAND,
    ) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = stringResource(R.string.volume_island),
                    summary = null,
                    icon = null,
                    checked = enabled.value,
                ) { value ->
                    val granted = !value || XposedScopeService.requestScope(
                        context,
                        listOf(PKG_SYSTEM_UI),
                    ).onFailure { show(it.message ?: scopeFailed) }.isSuccess
                    if (granted) {
                        enabled.value = value
                        prefs.putBoolean(KEY_VOLUME_ISLAND, value)
                        show(restartRequired)
                    }
                }
                PreferenceDropdown(
                    title = stringResource(R.string.island_priority_setting),
                    summary = null,
                    icon = null,
                    items = priorityLabels,
                    selectedIndex = priorityValues.indexOf(priority.value).coerceAtLeast(0),
                    enabled = enabled.value,
                    onSelectedIndexChange = { index ->
                        val value = priorityValues.getOrElse(index) { VOLUME_PRIORITY_SYSTEM }
                        priority.value = value
                        prefs.putString(KEY_VOLUME_ISLAND_PRIORITY, value)
                    },
                )
            }
        }

        if (enabled.value) {
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    PreferenceDropdown(
                        title = stringResource(R.string.volume_island_value_style),
                        summary = null,
                        icon = null,
                        items = listOf(
                            stringResource(R.string.volume_island_bar),
                            stringResource(R.string.volume_island_number),
                        ),
                        selectedIndex = if (numberStyle.value) 1 else 0,
                        onSelectedIndexChange = { index ->
                            val value = index == 1
                            numberStyle.value = value
                            prefs.putBoolean(KEY_VOLUME_ISLAND_NUMBER, value)
                        },
                    )
                    PreferenceSwitch(
                        title = stringResource(R.string.volume_island_small_outline),
                        summary = null,
                        icon = null,
                        checked = smallOutline.value,
                    ) { value ->
                        smallOutline.value = value
                        prefs.putBoolean(KEY_VOLUME_ISLAND_SMALL_OUTLINE, value)
                    }
                    PreferenceSwitch(
                        title = stringResource(R.string.volume_island_hide_stock),
                        summary = null,
                        icon = null,
                        checked = hideStock.value,
                    ) { value ->
                        hideStock.value = value
                        prefs.putBoolean(KEY_VOLUME_ISLAND_HIDE_STOCK, value)
                    }
                    if (hideStock.value) {
                        PreferenceSwitch(
                            title = stringResource(R.string.volume_island_stock_landscape),
                            summary = null,
                            icon = null,
                            checked = stockLandscape.value,
                        ) { value ->
                            stockLandscape.value = value
                            prefs.putBoolean(KEY_VOLUME_ISLAND_STOCK_LANDSCAPE, value)
                        }
                    }
                    PreferenceSwitch(
                        title = stringResource(R.string.volume_island_hide_native_silent_dnd),
                        summary = stringResource(R.string.volume_island_hide_native_silent_dnd_summary),
                        icon = null,
                        checked = hideNativeSilentDnd.value,
                    ) { value ->
                        hideNativeSilentDnd.value = value
                        prefs.putBoolean(KEY_VOLUME_ISLAND_HIDE_NATIVE_SILENT_DND, value)
                    }
                    PreferenceSwitch(
                        title = stringResource(R.string.volume_island_panel),
                        summary = null,
                        icon = null,
                        checked = panel.value,
                    ) { value ->
                        panel.value = value
                        prefs.putBoolean(KEY_VOLUME_ISLAND_PANEL, value)
                    }
                    if (panel.value) {
                        PreferenceDropdown(
                            title = stringResource(R.string.volume_island_panel_host),
                            summary = stringResource(R.string.volume_island_panel_host_summary),
                            icon = null,
                            items = listOf(
                                stringResource(R.string.volume_island_panel_host_island),
                                stringResource(R.string.volume_island_panel_host_system),
                            ),
                            selectedIndex = if (panelHost.value == VOLUME_PANEL_HOST_SYSTEM) 1 else 0,
                            onSelectedIndexChange = { index ->
                                val value = if (index == 1) {
                                    VOLUME_PANEL_HOST_SYSTEM
                                } else {
                                    VOLUME_PANEL_HOST_ISLAND
                                }
                                panelHost.value = value
                                prefs.putString(KEY_VOLUME_ISLAND_PANEL_HOST, value)
                                show(restartRequired)
                            },
                        )
                        if (panelHost.value != VOLUME_PANEL_HOST_SYSTEM) {
                            PreferenceSwitch(
                                title = stringResource(R.string.volume_island_ringer_options),
                                summary = null,
                                icon = null,
                                checked = ringerOptions.value,
                            ) { value ->
                                ringerOptions.value = value
                                prefs.putBoolean(KEY_VOLUME_ISLAND_RINGER_OPTIONS, value)
                            }
                        }
                    }
                }
            }
        }
    }
}
