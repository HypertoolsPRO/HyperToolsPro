package io.github.hypertoolspro.compose.page.status

import io.github.hypertoolspro.compose.component.appCheckboxColors
import io.github.hypertoolspro.AppTextUi
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.compose.component.AppActionButton
import io.github.hypertoolspro.compose.component.AppActionTextButton
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.AppDialog
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.PageSearchField
import io.github.hypertoolspro.compose.component.PageTabRow
import io.github.hypertoolspro.compose.component.PageTopBarIconButton
import io.github.hypertoolspro.compose.component.PreferenceDropdown
import io.github.hypertoolspro.compose.component.PreferenceSwitch
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.component.SettingsAction
import io.github.hypertoolspro.compose.component.imageVector
import io.github.hypertoolspro.compose.data.InstalledAppsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.IcSmallWindow
import top.yukonga.miuix.kmp.icon.symbol.Next
import top.yukonga.miuix.kmp.icon.symbol.Tune
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 自动沉浸规则页面的内存状态；子页面共用同一份快照和写入串行化。 */
@Stable
internal class AutoImmersionState(context: Context) {
    private val store = AutoImmersionStore(context)
    private val loadMutex = Mutex()

    var snapshot by mutableStateOf(AutoImmersionSnapshot())
        private set
    var apps by mutableStateOf<List<AutoImmersionApp>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var appListPermissionRequested by mutableStateOf(false)

    suspend fun refresh(withApps: Boolean = true) {
        loadMutex.withLock {
            loading = true
            try {
                val next = store.loadSnapshot()
                if (next == null) {
                    error = AppTextUi.tr("su 不可用：Root 没授权？")
                    loaded = true
                    return@withLock
                }
                snapshot = next
                if (withApps) apps = store.loadApps(next)
                error = null
                loaded = true
            } catch (_: Throwable) {
                error = AppTextUi.tr("读取自动沉浸规则失败")
                loaded = true
            } finally {
                loading = false
            }
        }
    }

    suspend fun saveRecordSelection(selected: Set<String>): Boolean = operation(withApps = false) {
        store.saveRecordSelection(selected)
    }

    suspend fun saveGlobalStyleAndScope(
        selection: AutoImmersionStyleSelection,
        scope: AutoImmersionGlobalScope,
    ): Boolean = operation(withApps = true) {
        var ok = store.setDefaultStyle(selection)
        if (ok && scope.global != snapshot.global) {
            ok = store.setGlobal(scope.global)
        }
        if (ok && scope.excludeSystem != snapshot.excludeSystem) {
            ok = store.setExcludeSystem(scope.excludeSystem)
        }
        if (ok && scope.landscapeDisable != snapshot.landscapeDisable) {
            ok = store.setLandscapeDisable(scope.landscapeDisable)
        }
        ok
    }

    suspend fun setAppStyle(
        packageName: String,
        selection: AutoImmersionStyleSelection,
    ): Boolean = operation(withApps = false) {
        store.setAppStyle(packageName, selection)
    }

    suspend fun clearOwnStyles(): Boolean = operation(withApps = false) {
        store.clearOwnStyles()
    }

    suspend fun removeApp(packageName: String): Boolean = operation(withApps = true) {
        store.removeApp(packageName)
    }

    suspend fun clearSettings(): Boolean = operation(withApps = true) {
        store.clearSettings()
    }

    suspend fun cleanupAll(): Boolean = operation(withApps = true) {
        store.cleanupAll()
    }

    suspend fun loadActivityRules(packageName: String): AutoImmersionActivityRules? =
        store.loadActivityRules(packageName)

    suspend fun saveActivityDisabled(
        packageName: String,
        activities: List<String>,
        disabledActivities: Set<String>,
    ): Boolean = operation(withApps = false) {
        store.saveActivityDisabled(packageName, activities, disabledActivities)
    }

    suspend fun setActStyle(key: String, selection: AutoImmersionStyleSelection): Boolean =
        operation(withApps = false) {
            store.setActStyle(key, selection)
        }

    suspend fun forceStop(packageName: String): Boolean = store.forceStop(packageName)

    suspend fun launchIntent(packageName: String): Intent? = store.launchIntent(packageName)

    private suspend fun operation(withApps: Boolean, block: suspend () -> Boolean): Boolean {
        val ok = block()
        if (ok) refresh(withApps)
        return ok
    }
}

@Composable
internal fun AutoImmersionPage() {
    val context = LocalContext.current
    val state = remember(context) { AutoImmersionState(context) }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var route by remember { mutableStateOf<AutoImmersionRoute>(AutoImmersionRoute.Root) }
    var query by remember { mutableStateOf("") }
    var sortMode by remember { mutableIntStateOf(0) }
    var appCategory by remember { mutableIntStateOf(0) }
    var pendingMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { state.refresh() }
    LaunchedEffect(pendingMessage) {
        val message = pendingMessage ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        pendingMessage = null
    }
    BackHandler(enabled = route != AutoImmersionRoute.Root) {
        route = AutoImmersionRoute.Root
    }

    when (val current = route) {
        AutoImmersionRoute.Root -> AutoImmersionRootPage(
            state = state,
            query = query,
            onQueryChange = { query = it },
            sortMode = sortMode,
            onSortModeChange = { sortMode = it },
            appCategory = appCategory,
            onAppCategoryChange = { appCategory = it },
            snackbar = snackbar,
            onOpenRules = { packageName, label ->
                route = AutoImmersionRoute.Rules(packageName, label)
            },
        )

        is AutoImmersionRoute.Rules -> AutoImmersionRulesPage(
            packageName = current.packageName,
            label = current.label,
            state = state,
            snackbar = snackbar,
            onBack = {
                route = AutoImmersionRoute.Root
                scope.launch { state.refresh(withApps = false) }
            },
            onSaved = {
                route = AutoImmersionRoute.Root
                pendingMessage = AppTextUi.tr("已保存，重开应用生效")
                scope.launch { state.refresh(withApps = false) }
            },
        )
    }
}

private sealed interface AutoImmersionRoute {
    data object Root : AutoImmersionRoute
    data class Rules(val packageName: String, val label: String) : AutoImmersionRoute
}

@Composable
private fun AutoImmersionRootPage(
    state: AutoImmersionState,
    query: String,
    onQueryChange: (String) -> Unit,
    sortMode: Int,
    onSortModeChange: (Int) -> Unit,
    appCategory: Int,
    onAppCategoryChange: (Int) -> Unit,
    snackbar: SnackbarHostState,
    onOpenRules: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { InstalledAppsRepository(context.applicationContext) }
    val snapshot = state.snapshot
    val allApps = state.apps
    val loading = state.loading
    val loaded = state.loaded
    val loadError = state.error

    var mutating by remember { mutableStateOf(false) }
    var reloadTarget by remember { mutableStateOf<AutoImmersionApp?>(null) }
    var removeTarget by remember { mutableStateOf<AutoImmersionApp?>(null) }
    var styleTarget by remember { mutableStateOf<AutoImmersionApp?>(null) }
    var defaultStyleOpen by remember { mutableStateOf(false) }
    var clearSettingsDialog by remember { mutableStateOf(false) }
    var cleanupDialog by remember { mutableStateOf(false) }
    var followAllDialog by remember { mutableStateOf(false) }

    var hasOverlayPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var overlayRunning by remember { mutableStateOf(AutoImmersionOverlay.isRunning()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        state.appListPermissionRequested = true
        scope.launch { state.refresh() }
    }
    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        hasOverlayPermission = Settings.canDrawOverlays(context)
    }

    LaunchedEffect(Unit) {
        if (!state.appListPermissionRequested && repository.needsAppListPermission()) {
            state.appListPermissionRequested = true
            permissionLauncher.launch(APP_LIST_PERMISSION)
        }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            overlayRunning = AutoImmersionOverlay.isRunning()
            hasOverlayPermission = Settings.canDrawOverlays(context)
        }
    }

    fun perform(message: String, action: suspend () -> Boolean) {
        if (mutating) return
        scope.launch {
            mutating = true
            val ok = try {
                action()
            } catch (_: Throwable) {
                false
            }
            mutating = false
            if (!ok) {
                snackbar.showSnackbar(AppTextUi.tr("操作失败：没有 Root 权限或写入失败"))
            } else if (message.isNotEmpty()) {
                snackbar.showSnackbar(message)
            }
        }
    }

    fun applyRecordSelection(selection: Set<String>, message: String) {
        perform(message) { state.saveRecordSelection(selection) }
    }

    fun reloadApp(app: AutoImmersionApp) {
        if (mutating) return
        scope.launch {
            mutating = true
            val stopped = try {
                state.forceStop(app.packageName)
            } catch (_: Throwable) {
                false
            }
            mutating = false
            if (!stopped) {
                snackbar.showSnackbar(AppTextUi.tr("重载失败：没有 Root 权限"))
                return@launch
            }
            val launch = state.launchIntent(app.packageName)
            if (launch == null) {
                snackbar.showSnackbar(AppTextUi.tr("没有可启动的界面"))
                return@launch
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(launch)
            } catch (t: Throwable) {
                snackbar.showSnackbar(AppTextUi.trFmt("启动失败：%1\$s", t.message))
            }
        }
    }

    fun openOverlaySettings() {
        try {
            overlayLauncher.launch(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}"),
                )
            )
        } catch (t: Throwable) {
            scope.launch { snackbar.showSnackbar(AppTextUi.trFmt("打开权限页失败：%1\$s", t.message)) }
        }
    }

    fun toggleOverlay() {
        try {
            if (overlayRunning) {
                AutoImmersionOverlay.stop(context)
            } else {
                AutoImmersionOverlay.start(context)
            }
            scope.launch {
                delay(300L)
                overlayRunning = AutoImmersionOverlay.isRunning()
            }
        } catch (t: Throwable) {
            scope.launch { snackbar.showSnackbar(AppTextUi.trFmt("悬浮窗操作失败：%1\$s", t.message)) }
        }
    }

    val actStylePackages = remember(snapshot.actStyles) { snapshot.actStylePackages }
    val normalizedQuery = query.trim().lowercase()
    val categoryApps = remember(allApps, appCategory) {
        allApps.filter { if (appCategory == 0) !it.isSystem else it.isSystem }
    }
    val categorySelectedCount = categoryApps.count { it.packageName in snapshot.apps }
    val allCategorySelected = categoryApps.isNotEmpty() && categorySelectedCount == categoryApps.size
    val visibleApps = remember(
        categoryApps,
        normalizedQuery,
        sortMode,
        snapshot.appStyles,
        actStylePackages,
    ) {
        val filtered = if (normalizedQuery.isEmpty()) {
            categoryApps
        } else {
            categoryApps.filter {
                it.label.lowercase().contains(normalizedQuery) ||
                    it.packageName.lowercase().contains(normalizedQuery)
            }
        }
        val byName = compareBy<AutoImmersionApp> { it.label.lowercase() }
        when (sortMode) {
            1 -> filtered.sortedWith(byName)
            2 -> filtered.sortedWith(
                compareByDescending<AutoImmersionApp> { it.activities.size }.then(byName)
            )

            else -> filtered.sortedWith(
                compareBy<AutoImmersionApp> {
                    val own = snapshot.appStyles
                        .optJSONObject(it.packageName)
                        ?.optString("style", "")
                        .orEmpty()
                    when {
                        own.isNotEmpty() -> 0
                        it.packageName in actStylePackages -> 1
                        else -> 2
                    }
                }.then(byName)
            )
        }
    }

    val ownStyleCount = remember(snapshot.appStyles, snapshot.actStyles) {
        var count = snapshot.actStyles.length()
        val keys = snapshot.appStyles.keys()
        while (keys.hasNext()) {
            if (keys.next() != "*") count++
        }
        count
    }
    DetailPage(
        title = AppTextUi.tr("自动沉浸规则"),
        onBack = null,
        customNavigationIcon = {
            PageTopBarIconButton(
                onClick = {
                    if (hasOverlayPermission) toggleOverlay() else openOverlaySettings()
                },
            ) {
                Icon(
                    imageVector = MiuixIcons.Symbol.IcSmallWindow.imageVector,
                    contentDescription = if (overlayRunning) AppTextUi.tr("关闭悬浮窗") else AppTextUi.tr("开启悬浮窗"),
                )
            }
        },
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
                    onQueryChange = onQueryChange,
                )
                PageTabRow(
                    tabs = listOf(AppTextUi.tr("样式优先"), AppTextUi.tr("按名称"), AppTextUi.tr("按活动数")),
                    selectedIndex = sortMode,
                    onSelect = onSortModeChange,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        },
        actions = {
            PageTopBarIconButton(
                onClick = { defaultStyleOpen = true },
            ) {
                Icon(
                    imageVector = MiuixIcons.Symbol.Tune.imageVector,
                    contentDescription = AppTextUi.tr("默认样式"),
                )
            }
        },
    ) {
        if (!loaded && loading) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    InfiniteProgressIndicator()
                }
            }
        }
        if (loadError != null) {
            item {
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = AppTextUi.tr("读取失败"),
                        color = MiuixTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        text = loadError.orEmpty(),
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }

        item { SectionTitle(AppTextUi.tr("应用清单")) }
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = if (snapshot.global) {
                        AppTextUi.trFmt("全局生效中 · 已预选 %1\$s 个应用", snapshot.apps.size)
                    } else {
                        AppTextUi.trFmt("已选 %1\$s 个应用", snapshot.apps.size)
                    },
                    fontSize = MiuixTheme.textStyles.headline1.fontSize,
                    fontWeight = FontWeight.Medium,
                    color = if (allApps.isEmpty()) {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    } else {
                        MiuixTheme.colorScheme.primary
                    },
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
                PreferenceDropdown(
                    title = AppTextUi.tr("应用分类"),
                    summary = AppTextUi.trFmt("当前分类 %1\$s 个应用", categoryApps.size),
                    icon = null,
                    items = listOf(AppTextUi.tr("用户应用"), AppTextUi.tr("系统应用")),
                    selectedIndex = appCategory,
                    enabled = !mutating,
                    onSelectedIndexChange = onAppCategoryChange,
                )
                PreferenceSwitch(
                    title = AppTextUi.tr("全选当前分类"),
                    summary = AppTextUi.trFmt("当前分类 %1\$s / %2\$s 已选，", categorySelectedCount, categoryApps.size) +
                        AppTextUi.trFmt("总计已选 %1\$s 个", snapshot.apps.size),
                    icon = null,
                    checked = allCategorySelected,
                    enabled = !mutating && !loading && categoryApps.isNotEmpty(),
                    onCheckedChange = { checked ->
                        val packages = categoryApps.map { it.packageName }.toSet()
                        applyRecordSelection(
                            if (checked) snapshot.apps + packages else snapshot.apps - packages,
                            if (checked) AppTextUi.tr("已全选当前分类") else AppTextUi.tr("已取消全选当前分类"),
                        )
                    },
                )
                SettingsAction(
                    title = AppTextUi.tr("反选当前分类"),
                    summary = AppTextUi.tr("对当前分类全部应用生效"),
                    icon = null,
                    enabled = !mutating && !loading && categoryApps.isNotEmpty(),
                    onClick = {
                        val packages = categoryApps.map { it.packageName }.toSet()
                        applyRecordSelection(
                            (snapshot.apps - packages) + (packages - snapshot.apps),
                            AppTextUi.tr("已反选当前分类"),
                        )
                    },
                )
                Text(
                    text = if (snapshot.global) {
                        AppTextUi.tr("全局生效中；这里勾选的是自动记录名单，关闭全局后生效。")
                    } else {
                        AppTextUi.tr("只记录勾选的应用；一个都不勾就不会记录任何应用。")
                    },
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    AppActionTextButton(
                        text = AppTextUi.tr("刷新"),
                        onClick = { if (!loading) scope.launch { state.refresh() } },
                        enabled = !loading && !mutating,
                        modifier = Modifier.weight(1f),
                    )
                    AppActionTextButton(
                        text = AppTextUi.tr("清空"),
                        onClick = { clearSettingsDialog = true },
                        enabled = !mutating,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (visibleApps.isEmpty()) {
            item {
                Text(
                    text = when {
                        normalizedQuery.isNotEmpty() -> AppTextUi.tr("没有匹配的应用。")
                        categoryApps.isEmpty() -> AppTextUi.tr("当前分类没有应用。")
                        allApps.isEmpty() -> AppTextUi.tr("没有读取到应用。")
                        else -> AppTextUi.tr("没有可显示的应用。")
                    },
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                )
            }
        } else {
            items(
                items = visibleApps,
                key = { it.packageName },
            ) { app ->
                AutoImmersionAppCard(
                    app = app,
                    snapshot = snapshot,
                    repository = repository,
                    enabled = !mutating,
                    onOpenRules = { onOpenRules(app.packageName, app.label) },
                    onToggleRecord = { checked ->
                        applyRecordSelection(
                            if (checked) snapshot.apps + app.packageName else snapshot.apps - app.packageName,
                            if (checked) AppTextUi.tr("已加入自动记录") else AppTextUi.tr("已移出自动记录"),
                        )
                    },
                    onReload = { reloadTarget = app },
                    onStyle = { styleTarget = app },
                    onDelete = { removeTarget = app },
                )
            }
        }

        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = AppTextUi.tr("清理全部数据"),
                    fontWeight = FontWeight.Medium,
                    color = MiuixTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
                Text(
                    text = AppTextUi.tr("卸载前使用：删除名单、样式、规则和开关文件。"),
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
                )
                AppActionTextButton(
                    text = AppTextUi.tr("清理全部数据（卸载前使用）"),
                    onClick = { cleanupDialog = true },
                    enabled = !mutating,
                    colors = ButtonDefaults.textButtonColors(
                        textColor = MiuixTheme.colorScheme.error,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    AutoImmersionConfirmDialog(
        show = reloadTarget != null,
        title = AppTextUi.tr("重载应用"),
        summary = reloadTarget?.let {
            AppTextUi.trFmt("会强制停止并重新启动「%1\$s」，用来立即应用新规则；未保存的页面状态会丢失。", it.label)
        }.orEmpty(),
        confirmText = AppTextUi.tr("重载"),
        onDismiss = { reloadTarget = null },
        onConfirm = {
            val app = reloadTarget
            reloadTarget = null
            if (app != null) reloadApp(app)
        },
    )
    AutoImmersionConfirmDialog(
        show = removeTarget != null,
        title = AppTextUi.tr("删除应用"),
        summary = removeTarget?.let {
            AppTextUi.trFmt("删除「%1\$s」的自动记录名单、应用样式、活动规则和状态栏自动隐藏？", it.label)
        }.orEmpty(),
        confirmText = AppTextUi.tr("删除"),
        destructive = true,
        onDismiss = { removeTarget = null },
        onConfirm = {
            val app = removeTarget
            removeTarget = null
            if (app != null) {
                perform(AppTextUi.tr("已删除")) { state.removeApp(app.packageName) }
            }
        },
    )
    AutoImmersionConfirmDialog(
        show = clearSettingsDialog,
        title = AppTextUi.tr("清空"),
        summary = AppTextUi.tr("清空已选应用、应用/活动样式和开关？"),
        confirmText = AppTextUi.tr("清空"),
        destructive = true,
        onDismiss = { clearSettingsDialog = false },
        onConfirm = {
            clearSettingsDialog = false
            perform(AppTextUi.tr("已清空")) { state.clearSettings() }
        },
    )
    AutoImmersionConfirmDialog(
        show = cleanupDialog,
        title = AppTextUi.tr("清理全部数据"),
        summary = AppTextUi.tr("删除名单、样式、规则和开关文件。确定？"),
        confirmText = AppTextUi.tr("清理"),
        destructive = true,
        onDismiss = { cleanupDialog = false },
        onConfirm = {
            cleanupDialog = false
            perform(AppTextUi.tr("已清理全部数据")) { state.cleanupAll() }
        },
    )
    AutoImmersionConfirmDialog(
        show = followAllDialog,
        title = AppTextUi.tr("全部改为跟随全局"),
        summary = AppTextUi.trFmt("将清除应用单独样式和活动单独样式（共 %1\$s 项），", ownStyleCount) +
            AppTextUi.trFmt("统一使用全局默认：%1\$s。确定？", autoImmersionStyleLabel(snapshot.defaultStyle)),
        confirmText = AppTextUi.tr("清除"),
        destructive = true,
        onDismiss = { followAllDialog = false },
        onConfirm = {
            followAllDialog = false
            perform(AppTextUi.tr("已改为跟随全局")) { state.clearOwnStyles() }
        },
    )

    AutoImmersionStyleSheet(
        show = styleTarget != null,
        title = styleTarget?.let { AppTextUi.trFmt("%1\$s 的样式", it.label) } ?: AppTextUi.tr("应用样式"),
        current = styleTarget?.let { snapshot.appStyles.optJSONObject(it.packageName) },
        isDefault = false,
        followApp = false,
        defaultStyle = snapshot.defaultStyle,
        defaultExtras = snapshot.appStyles.optJSONObject("*"),
        onDismiss = { styleTarget = null },
        onSave = { selection, _ ->
            val app = styleTarget
            styleTarget = null
            if (app != null) {
                perform(if (selection.style.isEmpty()) AppTextUi.tr("已设为不生效") else AppTextUi.tr("已保存")) {
                    state.setAppStyle(app.packageName, selection)
                }
            }
        },
    )
    AutoImmersionStyleSheet(
        show = defaultStyleOpen,
        title = AppTextUi.tr("默认样式"),
        current = snapshot.appStyles.optJSONObject("*"),
        isDefault = true,
        followApp = false,
        defaultStyle = snapshot.defaultStyle,
        defaultExtras = snapshot.appStyles.optJSONObject("*"),
        scope = AutoImmersionGlobalScope(
            global = snapshot.global,
            excludeSystem = snapshot.excludeSystem,
            landscapeDisable = snapshot.landscapeDisable,
        ),
        ownStyleCount = ownStyleCount,
        onFollowAll = {
            defaultStyleOpen = false
            followAllDialog = true
        },
        onDismiss = { defaultStyleOpen = false },
        onSave = { selection, scope ->
            defaultStyleOpen = false
            if (scope != null) {
                perform(AppTextUi.tr("已保存全局设置")) {
                    state.saveGlobalStyleAndScope(selection, scope)
                }
            }
        },
    )
}

@Composable
private fun AutoImmersionAppCard(
    app: AutoImmersionApp,
    snapshot: AutoImmersionSnapshot,
    repository: InstalledAppsRepository,
    enabled: Boolean,
    onOpenRules: () -> Unit,
    onToggleRecord: (Boolean) -> Unit,
    onReload: () -> Unit,
    onStyle: () -> Unit,
    onDelete: () -> Unit,
) {
    val icon by produceState<ImageBitmap?>(
        initialValue = repository.cachedIcon(app.packageName),
        app.packageName,
    ) {
        value = withContext(Dispatchers.IO) { repository.loadIcon(app.packageName) }
    }
    val own = snapshot.appStyles.optJSONObject(app.packageName)
        ?.optString("style", "")
        .orEmpty()
    val recordSelected = app.packageName in snapshot.apps
    val styleStatus = if (own.isNotEmpty()) {
        AppTextUi.trFmt("单独样式：%1\$s", autoImmersionStyleLabel(own))
    } else {
        AppTextUi.trFmt("跟随全局：%1\$s", autoImmersionStyleLabel(snapshot.defaultStyle))
    }

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(0.dp),
    ) {
        BasicComponent(
            onClick = onOpenRules,
            startAction = {
                Box(
                    modifier = Modifier.padding(end = 14.dp).size(42.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    icon?.let {
                        Image(
                            bitmap = it,
                            contentDescription = null,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            endActions = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(colors = appCheckboxColors(),
                        state = if (recordSelected) ToggleableState.On else ToggleableState.Off,
                        onClick = { if (enabled) onToggleRecord(!recordSelected) },
                        enabled = enabled,
                    )
                    Icon(
                        imageVector = MiuixIcons.Symbol.Next.imageVector,
                        contentDescription = AppTextUi.tr("活动规则"),
                        modifier = Modifier.size(16.dp),
                        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    )
                }
            },
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = app.label,
                fontSize = MiuixTheme.textStyles.headline1.fontSize,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = AppTextUi.trFmt("%1\$s · %2\$s 个活动", app.packageName, app.activities.size),
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (app.activities.isNotEmpty()) {
                Text(
                    text = app.activities.take(3).joinToString(" / ") {
                        it.substringAfterLast('.')
                    },
                    fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = AppTextUi.trFmt("样式：%1\$s", styleStatus),
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = if (own.isNotEmpty()) {
                    MiuixTheme.colorScheme.primary
                } else {
                    MiuixTheme.colorScheme.onSurfaceVariantSummary
                },
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            AppActionTextButton(
                text = AppTextUi.tr("重载"),
                onClick = onReload,
                enabled = enabled,
                modifier = Modifier.weight(1f),
            )
            AppActionTextButton(
                text = AppTextUi.tr("样式"),
                onClick = onStyle,
                enabled = enabled,
                modifier = Modifier.weight(1f),
            )
            AppActionTextButton(
                text = AppTextUi.tr("删除"),
                onClick = onDelete,
                enabled = enabled,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
internal fun AutoImmersionConfirmDialog(
    show: Boolean,
    title: String,
    summary: String,
    confirmText: String,
    destructive: Boolean = false,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppDialog(
        show = show,
        title = title,
        summary = summary,
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppActionTextButton(
                text = AppTextUi.tr("取消"),
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
            )
            AppActionButton(
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
                colors = if (destructive) {
                    ButtonDefaults.buttonColors(
                        color = MiuixTheme.colorScheme.error,
                        contentColor = MiuixTheme.colorScheme.onError,
                    )
                } else {
                    ButtonDefaults.buttonColorsPrimary()
                },
            ) {
                Text(confirmText)
            }
        }
    }
}

private object AutoImmersionOverlay {
    private const val SERVICE = "com.dsh.pillmaster.AutoOverlayService"

    fun isRunning(): Boolean = try {
        Class.forName(SERVICE).getMethod("isRunning").invoke(null) as Boolean
    } catch (_: Throwable) {
        false
    }

    fun start(context: Context) {
        context.startForegroundService(Intent().setClassName(context.packageName, SERVICE))
    }

    fun stop(context: Context) {
        context.stopService(Intent().setClassName(context.packageName, SERVICE))
    }
}

private const val APP_LIST_PERMISSION = "com.android.permission.GET_INSTALLED_APPS"
