package io.github.hypertoolspro.compose.page.status

import io.github.hypertoolspro.compose.component.appCheckboxColors
import io.github.hypertoolspro.AppTextUi
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.dsh.pillmaster.LegacyAppSelection
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.PageSearchField
import io.github.hypertoolspro.compose.component.PageTabRow
import io.github.hypertoolspro.compose.component.PageTopBarIconButton
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SettingsAction
import io.github.hypertoolspro.compose.component.imageVector
import io.github.hypertoolspro.compose.data.InstalledApp
import io.github.hypertoolspro.compose.data.InstalledAppsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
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
import kotlinx.coroutines.CancellationException

internal enum class LegacyAppPickerTarget(
    val selectionTarget: String,
    val title: String,
    val hint: String,
) {
    CUTOUT(
        LegacyAppSelection.TARGET_CUTOUT,
        AppTextUi.tr("屏幕缺口应用"),
        AppTextUi.tr("只对勾选的应用隐藏屏幕缺口；名单为空时不隐藏。"),
    ),
    STATUS(
        LegacyAppSelection.TARGET_STATUS,
        AppTextUi.tr("状态栏隐藏应用"),
        AppTextUi.tr("只对勾选的应用自动隐藏状态栏；名单为空时不隐藏。状态栏名单会自动并入自动规则名单。"),
    ),
}

/**
 * 应用名单选择器，数据仍走旧版 cutout/status 两套契约，
 * 用于屏幕缺口与状态栏隐藏名单。
 */
@Composable
internal fun LegacyAppPickerPage(
    target: LegacyAppPickerTarget,
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val repository = remember(context) { InstalledAppsRepository(context.applicationContext) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var allApps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var canSave by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var permissionRequested by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { reloadKey++ }

    fun requestOrLoad() {
        if (!permissionRequested && repository.needsAppListPermission()) {
            permissionRequested = true
            permissionLauncher.launch(APP_LIST_PERMISSION)
        } else {
            reloadKey++
        }
    }

    LaunchedEffect(Unit) { requestOrLoad() }

    LaunchedEffect(reloadKey, target) {
        if (reloadKey == 0) return@LaunchedEffect
        loading = true
        loadError = null
        try {
            val result = withContext(Dispatchers.IO) {
                val selection = LegacyAppSelection.load(context, target.selectionTarget)
                val apps = repository.loadAllForSelection(forceRefresh = true)
                selection to apps
            }
            val selection = result.first
            val apps = result.second
            if (!selection.success) {
                loadError = selection.error ?: AppTextUi.tr("读取已选应用失败")
            } else {
                // 与旧选择器一致：只让当前仍安装且启用的应用参与保存。
                val installed = apps.asSequence().map { it.packageName }.toSet()
                selected = if (apps.isEmpty()) selection.packages else selection.packages intersect installed
            }
            allApps = apps
            canSave = selection.success && apps.isNotEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            loadError = AppTextUi.tr("读取应用列表失败")
            canSave = false
        } finally {
            loading = false
        }
        if (loadError != null) {
            snackbar.showSnackbar(loadError.orEmpty())
        }
    }

    val userApps = remember(allApps) { allApps.filter { !it.isSystem } }
    val systemApps = remember(allApps) { allApps.filter { it.isSystem } }
    val currentApps = if (category == 0) userApps else systemApps
    val normalizedQuery = query.trim().lowercase()
    val visibleApps = remember(currentApps, selected, normalizedQuery) {
        currentApps
            .filter {
                normalizedQuery.isEmpty() ||
                    it.appName.lowercase().contains(normalizedQuery) ||
                    it.packageName.lowercase().contains(normalizedQuery)
            }
            .sortedWith(
                compareByDescending<InstalledApp> { it.packageName in selected }
                    .thenBy { it.appName.lowercase() },
            )
    }
    val currentSelectedCount = currentApps.count { it.packageName in selected }
    val allCurrentSelected = currentApps.isNotEmpty() && currentSelectedCount == currentApps.size

    fun toggle(pkg: String) {
        selected = if (pkg in selected) selected - pkg else selected + pkg
    }

    fun save() {
        if (saving || !canSave) return
        saving = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                LegacyAppSelection.save(context, target.selectionTarget, selected)
            }
            saving = false
            if (result.success) {
                onSaved(result.message)
            } else {
                snackbar.showSnackbar(result.message.ifBlank { AppTextUi.tr("保存失败") })
            }
        }
    }

    DetailPage(
        title = target.title,
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbar) },
        topBarContent = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PageSearchField(
                    label = AppTextUi.tr("搜索应用或包名"),
                    query = query,
                    onQueryChange = { query = it },
                )
                PageTabRow(
                    tabs = listOf(AppTextUi.tr("用户应用"), AppTextUi.tr("系统应用")),
                    selectedIndex = category,
                    onSelect = { category = it },
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        },
        actions = {
            PageTopBarIconButton(
                onClick = ::save,
                enabled = canSave && !loading && !saving,
            ) {
                Icon(
                    imageVector = MiuixIcons.Symbol.Save.imageVector,
                    contentDescription = AppTextUi.tr("保存"),
                )
            }
        },
    ) {
        item {
            Text(
                text = target.hint,
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        if (loadError != null) {
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    SettingsAction(
                        title = AppTextUi.tr("读取失败"),
                        summary = loadError,
                        icon = null,
                        onClick = { reloadKey++ },
                    )
                }
            }
        }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                PreferenceSwitch(
                    title = AppTextUi.tr("全选"),
                    summary = AppTextUi.trFmt("当前分类 %1\$s / %2\$s 个已选，总计已选 %3\$s 个", currentSelectedCount, currentApps.size, selected.size),
                    icon = null,
                    checked = allCurrentSelected,
                    enabled = canSave && !loading && currentApps.isNotEmpty(),
                    onCheckedChange = { checked ->
                        if (checked) {
                            selected = selected + currentApps.map { it.packageName }
                        } else {
                            selected = selected - currentApps.map { it.packageName }.toSet()
                        }
                    },
                )
                SettingsAction(
                    title = AppTextUi.tr("反选当前分类"),
                    summary = AppTextUi.tr("对当前分类全部应用生效"),
                    icon = null,
                    enabled = canSave && !loading && currentApps.isNotEmpty(),
                    onClick = {
                        val currentPackages = currentApps.map { it.packageName }.toSet()
                        selected = (selected - currentPackages) + (currentPackages - selected)
                    },
                )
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
        } else if (visibleApps.isEmpty()) {
            item {
                Text(
                    text = if (normalizedQuery.isEmpty()) AppTextUi.tr("没有可选应用") else AppTextUi.tr("没有匹配的应用"),
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                )
            }
        }
        items(
            items = visibleApps,
            key = { it.packageName },
        ) { app ->
            SelectableAppRow(
                app = app,
                selected = app.packageName in selected,
                enabled = canSave && !saving,
                repository = repository,
                onToggle = { toggle(app.packageName) },
            )
        }
    }
}

@Composable
private fun SelectableAppRow(
    app: InstalledApp,
    selected: Boolean,
    enabled: Boolean,
    repository: InstalledAppsRepository,
    onToggle: () -> Unit,
) {
    val icon by produceState<ImageBitmap?>(
        initialValue = repository.cachedIcon(app.packageName),
        app.packageName,
    ) {
        value = withContext(Dispatchers.IO) { repository.loadIcon(app.packageName) }
    }

    AppCard(modifier = Modifier.fillMaxWidth()) {
        BasicComponent(
            onClick = { if (enabled) onToggle() },
            startAction = {
                Box(
                    modifier = Modifier.padding(end = 14.dp).size(42.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    icon?.let {
                        Image(
                            bitmap = it,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            },
            endActions = {
                Checkbox(colors = appCheckboxColors(),
                    state = if (selected) ToggleableState.On else ToggleableState.Off,
                    onClick = { if (enabled) onToggle() },
                )
            },
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = app.appName,
                fontSize = MiuixTheme.textStyles.headline1.fontSize,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onBackground,
            )
            Text(
                text = app.packageName,
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val APP_LIST_PERMISSION = "com.android.permission.GET_INSTALLED_APPS"
