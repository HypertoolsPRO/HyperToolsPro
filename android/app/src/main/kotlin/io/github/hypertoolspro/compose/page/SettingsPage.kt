package io.github.hypertoolspro.compose.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hypertoolspro.compose.component.imageVector
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.CollapsingPage
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.data.IslandMaster
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SettingsActionWithArrow
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AddWindow
import top.yukonga.miuix.kmp.icon.symbol.Ai
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.Messages
import top.yukonga.miuix.kmp.icon.symbol.Notifications
import top.yukonga.miuix.kmp.icon.symbol.Pin
import top.yukonga.miuix.kmp.icon.symbol.SystemPersonalization
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal enum class SettingsDetail {
    Appearance,
    Theme,
    HideBehavior,
    DefaultConfig,
    AiConfig,
    Apps,
    Misc,
    References,
    UpdateHistory,
    BackupRestore,
    FilterRules,
    KeepIsland,
    CatDen,
    MoreIslands,
    HookExtension,
    Onboarding,
    Preset,
    DebugTools,
    /** 状态图标设置（原 HyperBar 设置页）。 */
    StatusIcons,
    /** 手势栏外观（折叠入口）。 */
    GestureAppearance,
    /** 手势栏触摸唤醒与动画（折叠入口）。 */
    GestureTouchAnimation,
    /** 状态栏网络图标（折叠入口）。 */
    StatusNetworkIcons,
    /** 自动沉浸规则（原自动规则 Activity）。 */
    AutoImmersion,
    /** 统一应用名单选择（缺口 / 状态栏隐藏 / 自动记录）。 */
    LegacyAppPicker,
}

@Composable
internal fun SettingsPage(
    prefs: FlutterPrefsRepository,
    onOpenDetail: (SettingsDetail) -> Unit,
    onOpenApps: (Int) -> Unit,
) {
    val islandMaster = rememberBooleanPreference(prefs, IslandMaster.PREF_KEY, IslandMaster.DEFAULT)
    var appCountRevision by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val unregister = prefs.addChangeListener { key ->
            if (key == "pref_generic_whitelist" || key.startsWith("pref_app_config_")) {
                appCountRevision++
            }
        }
        onDispose(unregister)
    }
    val notificationAppCount = remember(appCountRevision) { prefs.enabledAppCount() }
    val toastAppCount = remember(appCountRevision) { prefs.toastEnabledAppCount() }
    CollapsingPage(
        title = stringResource(R.string.nav_island_settings),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IslandAppShortcutCard(
                    title = stringResource(R.string.notification_island_apps),
                    summary = stringResource(R.string.enabled_apps_count, notificationAppCount),
                    icon = MiuixIcons.Symbol.Notifications.imageVector,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenApps(0) },
                )
                IslandAppShortcutCard(
                    title = stringResource(R.string.toast_island_apps),
                    summary = stringResource(R.string.enabled_apps_count, toastAppCount),
                    icon = MiuixIcons.Symbol.Messages.imageVector,
                    modifier = Modifier.weight(1f),
                    onClick = { onOpenApps(1) },
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.island))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = stringResource(R.string.island_master_title),
                    summary = stringResource(R.string.island_master_summary),
                    icon = null,
                    checked = islandMaster.value,
                    onCheckedChange = { enabled ->
                        islandMaster.value = enabled
                        prefs.putBoolean(IslandMaster.PREF_KEY, enabled)
                    },
                )
                SettingsActionWithArrow(stringResource(R.string.island_appearance), MiuixIcons.Symbol.SystemPersonalization.imageVector) {
                    onOpenDetail(SettingsDetail.Appearance)
                }
                SettingsActionWithArrow(stringResource(R.string.ai_summary), MiuixIcons.Symbol.Ai.imageVector) {
                    onOpenDetail(SettingsDetail.AiConfig)
                }
                SettingsActionWithArrow(stringResource(R.string.foreground_rules), MiuixIcons.Symbol.Filter.imageVector) {
                    onOpenDetail(SettingsDetail.FilterRules)
                }
                SettingsActionWithArrow(stringResource(R.string.default_config), MiuixIcons.Symbol.AppSettings.imageVector) {
                    onOpenDetail(SettingsDetail.DefaultConfig)
                }
                SettingsActionWithArrow(stringResource(R.string.hide_behavior), MiuixIcons.Symbol.Tune.imageVector) {
                    onOpenDetail(SettingsDetail.HideBehavior)
                }
                SettingsActionWithArrow(stringResource(R.string.always_on_island), MiuixIcons.Symbol.Pin.imageVector) {
                    onOpenDetail(SettingsDetail.KeepIsland)
                }
            }
        }
        item {
            SectionTitle(stringResource(R.string.settings_extensions))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                SettingsActionWithArrow(stringResource(R.string.more_islands), MiuixIcons.Symbol.AddWindow.imageVector) {
                    onOpenDetail(SettingsDetail.MoreIslands)
                }
                SettingsActionWithArrow(stringResource(R.string.hook_extension), MiuixIcons.Symbol.GridView.imageVector) {
                    onOpenDetail(SettingsDetail.HookExtension)
                }
            }
        }
    }
}

@Composable
private fun IslandAppShortcutCard(
    title: String,
    summary: String,
    icon: ImageVector,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    AppCard(
        modifier = modifier,
        onClick = onClick,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
            Spacer(Modifier.weight(1f))
            Icon(
                imageVector = MiuixIcons.Symbol.ChevronForward.imageVector,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                modifier = Modifier.size(16.dp),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            color = MiuixTheme.colorScheme.onSurface,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = summary,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
