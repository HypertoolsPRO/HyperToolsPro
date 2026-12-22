package io.github.hypertoolspro.compose.page

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.AddWindow
import top.yukonga.miuix.kmp.icon.symbol.Ai
import top.yukonga.miuix.kmp.icon.symbol.AppSettings
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Pin
import top.yukonga.miuix.kmp.icon.symbol.Smile
import top.yukonga.miuix.kmp.icon.symbol.SystemPersonalization
import top.yukonga.miuix.kmp.icon.symbol.Tune

internal enum class SettingsDetail {
    Appearance,
    Theme,
    HideBehavior,
    DefaultConfig,
    AiConfig,
    Misc,
    Other,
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
) {
    val islandMaster = rememberBooleanPreference(prefs, IslandMaster.PREF_KEY, IslandMaster.DEFAULT)
    CollapsingPage(
        title = stringResource(R.string.nav_settings),
    ) {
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
                SettingsActionWithArrow(stringResource(R.string.cat_den_title), MiuixIcons.Symbol.Smile.imageVector) {
                    onOpenDetail(SettingsDetail.CatDen)
                }
                SettingsActionWithArrow(stringResource(R.string.other), MiuixIcons.Symbol.More.imageVector) {
                    onOpenDetail(SettingsDetail.Other)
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
