package io.github.hypertoolspro.compose.page.settings

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.component.SettingsActionWithArrow
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.core.service.AppService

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

    DetailPage(title = stringResource(R.string.misc), onBack = onBack) {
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
    }
}

private fun Context.setDesktopIconVisible(visible: Boolean) {
    runCatching { AppService().setDesktopIconVisible(packageManager, packageName, visible) }
}

private const val KEY_SHOW_WELCOME = "pref_show_welcome"
private const val KEY_HIDE_DESKTOP_ICON = "pref_hide_desktop_icon"
private const val KEY_DEBUG_LOG = "pref_debug_log"
