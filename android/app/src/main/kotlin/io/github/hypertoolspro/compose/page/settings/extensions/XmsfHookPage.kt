package io.github.hypertoolspro.compose.page.settings.extensions

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference

@Composable
internal fun XmsfHookContent(prefs: FlutterPrefsRepository, actions: HookScopeActions) {
    val scopeFailed = stringResource(R.string.ext_scope_failed)
    val restartRequired = stringResource(R.string.restart_scope_app)
    val unlockAuth = rememberBooleanPreference(prefs, KEY_UNLOCK_FOCUS_AUTH, false)

    AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = stringResource(R.string.ext_unlock_auth),
                    summary = stringResource(R.string.ext_unlock_auth_summary),
                    icon = null,
                    checked = unlockAuth.value,
                ) { value ->
                    if (actions.request(value, listOf(PKG_XMSF), scopeFailed)) {
                        unlockAuth.value = value
                        prefs.putBoolean(KEY_UNLOCK_FOCUS_AUTH, value)
                        actions.show(restartRequired)
                    }
                }
            }
}
