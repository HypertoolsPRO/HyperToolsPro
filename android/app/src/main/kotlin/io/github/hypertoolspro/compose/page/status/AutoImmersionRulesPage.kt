package io.github.hypertoolspro.compose.page.status

import io.github.hypertoolspro.compose.component.appCheckboxColors
import io.github.hypertoolspro.AppTextUi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dsh.pillmaster.auto.ActivityNames
import io.github.hypertoolspro.compose.component.AppActionTextButton
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.PageSearchField
import io.github.hypertoolspro.compose.component.PageTopBarIconButton
import io.github.hypertoolspro.compose.component.imageVector
import kotlinx.coroutines.launch
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Save
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 原 RulesActivity：列出某个应用 manifest 里的 Activity，勾选=生效，
 * 取消勾选写入 DISABLED；活动样式单独写入 ACT_STYLE，保存后重开应用生效。
 */
@Composable
internal fun AutoImmersionRulesPage(
    packageName: String,
    label: String,
    state: AutoImmersionState,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onSaved: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var loading by remember { mutableStateOf(true) }
    var activities by remember { mutableStateOf<List<String>>(emptyList()) }
    var disabled by remember { mutableStateOf<Set<String>>(emptySet()) }
    var actStyles by remember { mutableStateOf(JSONObject()) }
    var error by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var styleTarget by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }

    LaunchedEffect(packageName) {
        loading = true
        val rules = state.loadActivityRules(packageName)
        if (rules == null) {
            error = AppTextUi.tr("读取活动规则失败")
        } else {
            activities = rules.activities
            val prefix = "$packageName|"
            disabled = rules.disabled
                .asSequence()
                .filter { it.startsWith(prefix) }
                .map { it.substringAfter('|') }
                .toSet()
            actStyles = rules.actStyles
            error = null
        }
        loading = false
    }

    val ordered = remember(activities, actStyles) {
        activities.sortedWith(
            compareByDescending<String> { actStyles.has("$packageName|$it") }
                .thenBy { it }
        )
    }
    val normalizedQuery = query.trim().lowercase()
    val visible = remember(ordered, normalizedQuery) {
        if (normalizedQuery.isEmpty()) {
            ordered
        } else {
            ordered.filter {
                it.lowercase().contains(normalizedQuery) ||
                    ActivityNames.label(it.substringAfterLast('.')).lowercase()
                        .contains(normalizedQuery)
            }
        }
    }

    fun toggle(activity: String) {
        if (saving) return
        disabled = if (activity in disabled) disabled - activity else disabled + activity
    }

    fun save() {
        if (saving || loading) return
        saving = true
        scope.launch {
            val ok = try {
                state.saveActivityDisabled(packageName, activities, disabled)
            } catch (_: Throwable) {
                false
            }
            saving = false
            if (ok) {
                onSaved()
            } else {
                snackbar.showSnackbar(AppTextUi.tr("保存失败：没有 Root 权限或写入失败"))
            }
        }
    }

    DetailPage(
        title = AppTextUi.trFmt("%1\$s · 活动规则", label),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
        topBarContent = {
            PageSearchField(
                label = AppTextUi.tr("搜索 Activity"),
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            )
        },
        actions = {
            PageTopBarIconButton(
                onClick = ::save,
                enabled = !loading && !saving,
            ) {
                Icon(
                    imageVector = MiuixIcons.Symbol.Save.imageVector,
                    contentDescription = AppTextUi.tr("保存"),
                )
            }
        },
    ) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = label,
                    fontSize = MiuixTheme.textStyles.title2.fontSize,
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.onBackground,
                )
                Text(
                    text = packageName,
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Text(
                    text = AppTextUi.trFmt("manifest 共 %1\$s 个 Activity · ", activities.size) +
                        AppTextUi.trFmt("启用 %1\$s 个", (activities.size - disabled.count { it in activities }).coerceAtLeast(0)),
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
        }
        item {
            Text(
                text = AppTextUi.tr("勾选=生效；取消勾选=禁用这条；改动后重开应用生效。"),
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
            )
        }
        if (error != null) {
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = error.orEmpty(),
                        color = MiuixTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                    )
                }
            }
        }
        if (loading) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    InfiniteProgressIndicator()
                }
            }
        } else if (visible.isEmpty()) {
            item {
                Text(
                    text = if (normalizedQuery.isEmpty()) {
                        AppTextUi.tr("这个应用的 manifest 里没有声明 Activity。")
                    } else {
                        AppTextUi.tr("没有匹配的 Activity。")
                    },
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 24.dp),
                )
            }
        } else {
            items(
                items = visible,
                key = { it },
            ) { activity ->
                val checked = activity !in disabled
                val ownStyle = actStyles.optJSONObject("$packageName|$activity")
                    ?.optString("style", "")
                    .orEmpty()
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    insideMargin = PaddingValues(0.dp),
                ) {
                    BasicComponent(
                        onClick = { toggle(activity) },
                        startAction = {
                            Checkbox(colors = appCheckboxColors(),
                                state = if (checked) {
                                    androidx.compose.ui.state.ToggleableState.On
                                } else {
                                    androidx.compose.ui.state.ToggleableState.Off
                                },
                                onClick = { toggle(activity) },
                                enabled = !saving,
                            )
                        },
                        endActions = {
                            AppActionTextButton(
                                text = AppTextUi.tr("样式"),
                                onClick = { styleTarget = activity },
                                enabled = !saving,
                            )
                        },
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    ) {
                        Text(
                            text = ActivityNames.label(activity.substringAfterLast('.')),
                            fontSize = MiuixTheme.textStyles.headline1.fontSize,
                            fontWeight = FontWeight.Medium,
                            color = if (checked) {
                                MiuixTheme.colorScheme.onBackground
                            } else {
                                MiuixTheme.colorScheme.onSurfaceVariantSummary
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = activity,
                            fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (ownStyle.isNotEmpty()) {
                            Text(
                                text = AppTextUi.trFmt("单独样式：%1\$s", autoImmersionStyleLabel(ownStyle)),
                                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                                color = MiuixTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }

    AutoImmersionStyleSheet(
        show = styleTarget != null,
        title = styleTarget?.let {
            AppTextUi.trFmt("%1\$s 的样式", it.substringAfterLast('.'))
        } ?: AppTextUi.tr("活动样式"),
        current = styleTarget?.let { actStyles.optJSONObject("$packageName|$it") },
        isDefault = false,
        followApp = true,
        defaultStyle = "",
        defaultExtras = null,
        onDismiss = { styleTarget = null },
        onSave = { selection, _ ->
            val activity = styleTarget
            styleTarget = null
            if (activity != null) {
                scope.launch {
                    val ok = try {
                        state.setActStyle("$packageName|$activity", selection)
                    } catch (_: Throwable) {
                        false
                    }
                    if (ok) {
                        actStyles = state.snapshot.actStyles
                        snackbar.showSnackbar(AppTextUi.tr("已保存，重开应用生效"))
                    } else {
                        snackbar.showSnackbar(AppTextUi.tr("保存失败：没有 Root 权限或写入失败"))
                    }
                }
            }
        },
    )
}
