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
    }
}
