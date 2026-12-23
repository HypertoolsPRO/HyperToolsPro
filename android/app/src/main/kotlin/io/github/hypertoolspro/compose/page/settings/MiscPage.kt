package io.github.hypertoolspro.compose.page.settings

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.imageVector
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.RestartScopeDialog
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.component.SettingsActionWithArrow
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.compose.page.settings.extensions.RESTART_SCOPE_SETTINGS
import io.github.hypertoolspro.compose.page.settings.extensions.SystemSettingsHookContent
import io.github.hypertoolspro.compose.page.settings.extensions.rememberHookScopeActions
import io.github.hypertoolspro.core.service.AppService
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh

@Composable
internal fun MiscPage(
    prefs: FlutterPrefsRepository,
    onOpenOnboarding: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val showWelcome = rememberBooleanPreference(prefs, KEY_SHOW_WELCOME, true)
    val hideDesktopIcon = rememberBooleanPreference(prefs, KEY_HIDE_DESKTOP_ICON, false)
    val debugLog = rememberBooleanPreference(prefs, KEY_DEBUG_LOG, false)
    var showRestartDialog by remember { mutableStateOf(false) }
    val hookActions = rememberHookScopeActions()

    DetailPage(
        title = stringResource(R.string.misc),
        onBack = onBack,
        actionIcon = MiuixIcons.Symbol.Refresh.imageVector,
        actionDescription = stringResource(R.string.restart_scope),
        onAction = { showRestartDialog = true },
        snackbarHost = { SnackbarHost(hookActions.snackbar) },
    ) {
        item {
            SectionTitle(stringResource(R.string.misc))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                SettingsActionWithArrow(
                    stringResource(R.string.open_onboarding),
                    summary = stringResource(R.string.open_onboarding_summary),
                ) { onOpenOnboarding() }
                PreferenceSwitch(
                    stringResource(R.string.show_welcome),
                    stringResource(R.string.show_welcome_summary),
                    null,
                    showWelcome.value,
                ) { showWelcome.value = it; prefs.putBoolean(KEY_SHOW_WELCOME, it) }
                PreferenceSwitch(
                    stringResource(R.string.hide_desktop_icon),
                    stringResource(R.string.hide_desktop_icon_summary),
                    null,
                    hideDesktopIcon.value,
                ) {
                    hideDesktopIcon.value = it
                    prefs.putBoolean(KEY_HIDE_DESKTOP_ICON, it)
                    context.setDesktopIconVisible(!it)
                }
                PreferenceSwitch(
                    stringResource(R.string.debug_log),
                    stringResource(R.string.debug_log_summary),
                    null,
                    debugLog.value,
                ) { debugLog.value = it; prefs.putBoolean(KEY_DEBUG_LOG, it) }
            }
        }
        item {
            SectionTitle(stringResource(R.string.system_settings))
            SystemSettingsHookContent(prefs, hookActions)
        }
    }
    RestartScopeDialog(
        show = showRestartDialog,
        onDismiss = { showRestartDialog = false },
        allowedPackages = RESTART_SCOPE_SETTINGS,
        preselectedPackages = RESTART_SCOPE_SETTINGS,
        title = stringResource(R.string.restart_scope),
    )
}

private fun Context.setDesktopIconVisible(visible: Boolean) {
    runCatching { AppService().setDesktopIconVisible(packageManager, packageName, visible) }
}

private const val KEY_SHOW_WELCOME = "pref_show_welcome"
private const val KEY_HIDE_DESKTOP_ICON = "pref_hide_desktop_icon"
private const val KEY_DEBUG_LOG = "pref_debug_log"
