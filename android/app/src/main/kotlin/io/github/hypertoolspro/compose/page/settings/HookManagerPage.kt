package io.github.hypertoolspro.compose.page.settings

import io.github.hypertoolspro.compose.component.appSwitchColors
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.PageSearchField
import io.github.hypertoolspro.compose.component.SettingsItemMargin
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.rememberBooleanPreference
import io.github.hypertoolspro.data.DebugPreferences
import io.github.hypertoolspro.data.HookCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val HookEnabledColor = Color(0xFF34C759)
private val HookDisabledColor = Color(0xFFE5484D)

/**
 * Hook 管理：列出模块里所有顶层 Hook 以及 `*Hook` 子 Hook 安装器，
 * 打开开关即在下次注入时强制停用该 Hook。
 *
 * 顶层 Hook 的名单由 [HookCatalog] 扫 dex 得到，子 Hook 由各安装器检查同一份调试名单；
 * 实际拦截点是 `BaseHook.init` / 子 Hook 的 install 入口。总开关 `pref_debug_mode` 关闭时
 * 整份名单失效。顶部搜索框只做本地过滤（不改名单）。
 */
@Composable
internal fun HookManagerPage(prefs: FlutterPrefsRepository, onBack: () -> Unit) {
    val context = LocalContext.current
    val debugMode = rememberBooleanPreference(
        prefs,
        DebugPreferences.MODE,
        DebugPreferences.DEFAULT_MODE,
    )
    var hooks by remember { mutableStateOf<List<String>?>(null) }
    var disabled by remember { mutableStateOf(readDisabledHooks(prefs)) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val loaded = withContext(Dispatchers.IO) { HookCatalog.load(context) }
        hooks = loaded
        disabled = readDisabledHooks(prefs)
    }

    val hookItems: LazyListScope.() -> Unit = {
        item {
            val list = hooks
            val keyword = query.trim()
            val debugEnabled = debugMode.value
            val disabledSummary = stringResource(R.string.hook_manager_status_disabled)
            AppCard(modifier = Modifier.fillMaxWidth()) {
                when {
                    list == null -> HintText(stringResource(R.string.hook_manager_loading))
                    list.isEmpty() -> HintText(stringResource(R.string.hook_manager_empty))
                    else -> {
                        val filtered = if (keyword.isEmpty()) {
                            list
                        } else {
                            list.filter { it.contains(keyword, ignoreCase = true) }
                        }
                        if (filtered.isEmpty()) {
                            HintText(stringResource(R.string.hook_manager_no_match))
                        } else {
                            filtered.forEach { name ->
                                HookSwitchRow(
                                    name = name,
                                    forceDisabled = name in disabled,
                                    enabled = debugEnabled,
                                    disabledSummary = disabledSummary,
                                    onCheckedChange = { checked ->
                                        disabled = writeDisabledHook(prefs, name, checked)
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    DetailPage(
        title = stringResource(R.string.hook_manager),
        onBack = onBack,
        topBarContent = {
            PageSearchField(
                label = stringResource(R.string.hook_manager_search),
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
            )
        },
    ) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                    Text(
                        text = stringResource(R.string.hook_manager_description),
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    HookStatusLegend(debugEnabled = debugMode.value)
                }
            }
        }
        hookItems()
    }
}

@Composable
private fun HookSwitchRow(
    name: String,
    forceDisabled: Boolean,
    enabled: Boolean,
    disabledSummary: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    val dotColor = when {
        !enabled -> MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.35f)
        forceDisabled -> HookDisabledColor
        else -> HookEnabledColor
    }
    SwitchPreference(switchColors = appSwitchColors(),
        title = name,
        summary = if (enabled && forceDisabled) disabledSummary else null,
        checked = forceDisabled,
        enabled = enabled,
        startAction = { HookStatusDot(dotColor) },
        insideMargin = SettingsItemMargin,
        onCheckedChange = onCheckedChange,
    )
}

@Composable
private fun HookStatusLegend(debugEnabled: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (debugEnabled) {
            LegendItem(
                color = HookEnabledColor,
                label = stringResource(R.string.hook_manager_status_active),
                modifier = Modifier.weight(1f),
            )
            LegendItem(
                color = HookDisabledColor,
                label = stringResource(R.string.hook_manager_status_disabled),
                modifier = Modifier.weight(1f),
            )
        } else {
            LegendItem(
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.35f),
                label = stringResource(R.string.hook_manager_status_debug_off),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun LegendItem(
    color: Color,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, CircleShape),
        )
        Text(
            text = label,
            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

@Composable
private fun HookStatusDot(color: Color) {
    Box(
        modifier = Modifier
            .padding(end = 12.dp)
            .size(10.dp)
            .background(color, CircleShape),
    )
}

@Composable
private fun HintText(text: String) {
    Text(
        text = text,
        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
        fontSize = MiuixTheme.textStyles.body2.fontSize,
        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
    )
}

private fun readDisabledHooks(prefs: FlutterPrefsRepository): Set<String> =
    prefs.getString(DebugPreferences.DISABLED_HOOKS)
        .split(',')
        .asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .toSet()

private fun writeDisabledHook(
    prefs: FlutterPrefsRepository,
    name: String,
    disabled: Boolean,
): Set<String> {
    val next = readDisabledHooks(prefs).toMutableSet()
    if (disabled) next += name else next -= name
    prefs.putString(DebugPreferences.DISABLED_HOOKS, next.sorted().joinToString(","))
    return next
}
