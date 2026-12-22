package io.github.hypertoolspro.compose.page.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.compose.component.imageVector
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.PageSearchField
import io.github.hypertoolspro.compose.component.DetailGridPage
import io.github.hypertoolspro.compose.component.PageTopBarIconButton
import io.github.hypertoolspro.compose.component.uiGlassBackdrop
import io.github.hypertoolspro.compose.theme.uiGlassPopupVisuals
import io.github.hypertoolspro.compose.data.ConfigPreset
import io.github.hypertoolspro.compose.data.ConfigSectionGroups
import io.github.hypertoolspro.compose.data.InstalledAppsRepository
import io.github.hypertoolspro.compose.data.FlutterPrefsRepository
import io.github.hypertoolspro.compose.data.PresetStore
import io.github.hypertoolspro.compose.data.parseAppConfigLeafId
import java.util.UUID
import kotlin.math.ceil
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassIconDropdownMenu
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.glassPopupAnchor
import top.yukonga.miuix.kmp.glass.glassPopupAnchorContent
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 屏幕短边达到该值即按宽屏（平板 / 折叠屏展开 / 桌面模式）处理，手机维持现状。 */
private val PresetWideScreenMinWidth = 600.dp

/** 宽屏基准列数：竖屏 3 列、横屏 4 列（单卡约为手机单卡 180dp 的 1.4~1.7 倍）。 */
private const val PresetWidePortraitColumns = 3
private const val PresetWideLandscapeColumns = 4

/** 宽屏下单卡宽度上限，超过就继续增列（超宽窗口 / 桌面模式不会出现超宽卡片）。 */
private val PresetWideCardMaxWidth = 480.dp

/** 手机端网格列规则：内容宽度自适应，从 128dp 起分列（保持原有显示效果）。 */
private val PresetPhoneColumns = GridCells.Adaptive(minSize = 128.dp)

/** 预设网格列数。 */
private fun presetGridColumns(widthDp: Int, heightDp: Int): GridCells {
    if (minOf(widthDp, heightDp).dp < PresetWideScreenMinWidth) return PresetPhoneColumns
    val base = if (widthDp < heightDp) PresetWidePortraitColumns else PresetWideLandscapeColumns
    val needed = ceil((widthDp - 32) / PresetWideCardMaxWidth.value).toInt()
    return GridCells.Fixed(maxOf(base, needed))
}

/**
 * 本地配置预设页面。
 *
 * 预设只保存在本机 [PresetStore] 中，可新建、修改内容、复制、删除和按分节应用到本机。
 * 不再提供云端列表、上传或联网导入；顶部只有搜索框，卡片按创建时间倒序。
 */
@Composable
internal fun PresetConfigPage(
    prefs: FlutterPrefsRepository,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val configuration = LocalConfiguration.current
    val screenWidthDp = configuration.screenWidthDp
    val screenHeightDp = configuration.screenHeightDp
    val wideScreen = minOf(screenWidthDp, screenHeightDp).dp >= PresetWideScreenMinWidth
    val presetColumns = remember(screenWidthDp, screenHeightDp) {
        presetGridColumns(screenWidthDp, screenHeightDp)
    }
    val snackbarState = remember { SnackbarHostState() }
    var configRevision by remember { mutableIntStateOf(0) }
    DisposableEffect(prefs) {
        val removeListener = prefs.addChangeListener { configRevision++ }
        onDispose { removeListener() }
    }
    val sectionTree by produceState(ConfigSectionGroups, configRevision) {
        value = withContext(Dispatchers.IO) { PresetStore.appConfigSectionTree(context) }
    }
    val sectionCounts by produceState(emptyMap<String, Int>(), configRevision) {
        value = withContext(Dispatchers.IO) { PresetStore.sectionKeyCounts(context) }
    }
    LaunchedEffect(sectionTree) {
        val repository = InstalledAppsRepository(context.applicationContext)
        sectionTree.flatMap { it.leafIds }
            .mapNotNull { parseAppConfigLeafId(it)?.second }.distinct().forEach { packageName ->
                withContext(Dispatchers.IO) { repository.loadIcon(packageName) }
                delay(16)
            }
    }

    var reload by remember { mutableIntStateOf(0) }
    val localPresets by produceState(emptyList<ConfigPreset>(), context, reload) {
        value = withContext(Dispatchers.IO) { PresetStore.loadLocal(context) }
    }
    var savingLocally by remember { mutableStateOf(false) }

    fun <T> runLocalAction(action: () -> T, onComplete: (T) -> Unit) {
        if (savingLocally) return
        savingLocally = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) { action() }
                onComplete(result)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                scope.launch { snackbarState.showSnackbar(context.getString(R.string.preset_update_failed)) }
            } finally {
                savingLocally = false
            }
        }
    }

    fun importFromClipboard() {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = clipboard.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
        if (text.isNullOrBlank()) {
            scope.launch { snackbarState.showSnackbar(context.getString(R.string.preset_import_empty)) }
            return
        }
        runLocalAction(
            action = {
                runCatching { ConfigPreset.fromJson(JSONObject(text)) }.getOrNull()
                    ?.takeIf { it.title.isNotBlank() }
                    ?.let { preset ->
                        val local = preset.copy(
                            id = UUID.randomUUID().toString(),
                            createdAt = System.currentTimeMillis(),
                        )
                        PresetStore.saveLocal(context, local)
                        local
                    }
            },
            onComplete = { local ->
                if (local == null) {
                    scope.launch { snackbarState.showSnackbar(context.getString(R.string.preset_import_failed)) }
                } else {
                    reload++
                    scope.launch {
                        snackbarState.showSnackbar(context.getString(R.string.preset_import_success, local.title))
                    }
                }
            },
        )
    }

    var searchQuery by remember { mutableStateOf("") }
    val keyword = searchQuery.trim()
    var showNewSheet by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var applyTarget by remember { mutableStateOf<ConfigPreset?>(null) }
    var applySheetShown by remember { mutableStateOf(false) }
    var modifyTarget by remember { mutableStateOf<ConfigPreset?>(null) }
    var modifySheetShown by remember { mutableStateOf(false) }
    var appliedCount by remember { mutableStateOf<Int?>(null) }
    var sheetMessage by remember { mutableStateOf<String?>(null) }

    val pagerState = rememberPagerState(pageCount = { 1 })
    val newConfigLabel = stringResource(R.string.preset_new_config)
    val importLabel = stringResource(R.string.import_from_clipboard)
    val resetLabel = stringResource(R.string.preset_reset_config)
    val menuLabel = stringResource(R.string.list_actions)
    val menuAnchor = rememberGlassPopupAnchor()
    var menuExpanded by remember { mutableStateOf(false) }
    val menuEntries = remember(newConfigLabel, importLabel, resetLabel) {
        listOf(
            DropdownEntry(
                items = listOf(
                    DropdownItem(text = newConfigLabel, onClick = { showNewSheet = true }),
                    DropdownItem(text = importLabel, onClick = { importFromClipboard() }),
                    DropdownItem(text = resetLabel, onClick = { showResetDialog = true }),
                ),
            ),
        )
    }

    DetailGridPage(
        title = stringResource(R.string.preset_page_title),
        onBack = onBack,
        pagerState = pagerState,
        columns = presetColumns,
        actions = {
            val hapticFeedback = LocalHapticFeedback.current
            PageTopBarIconButton(
                onClick = {
                    menuExpanded = true
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.ContextClick)
                },
                modifier = Modifier.glassPopupAnchor(
                    anchor = menuAnchor,
                    cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                ),
            ) {
                Icon(
                    MiuixIcons.Symbol.More.imageVector,
                    menuLabel,
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.glassPopupAnchorContent(menuAnchor),
                )
            }
        },
        topBarContent = {
            PageSearchField(
                label = stringResource(R.string.preset_search),
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
            )
        },
        snackbarHost = { SnackbarHost(snackbarState) },
        overlay = {
            GlassIconDropdownMenu(
                show = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                anchor = menuAnchor,
                anchorContent = {
                    Icon(
                        MiuixIcons.Symbol.More.imageVector,
                        menuLabel,
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                },
                entries = menuEntries,
                backdrop = uiGlassBackdrop(),
                visuals = uiGlassPopupVisuals(),
                collapseOnSelection = true,
            )
        },
    ) { _ ->
        val sortedPresets = remember(localPresets) {
            localPresets.sortedByDescending { it.createdAt }
        }
        val filteredPresets = remember(sortedPresets, keyword) {
            if (keyword.isBlank()) sortedPresets else sortedPresets.filter { it.matchesQuery(keyword) }
        }
        val emptyLabel = stringResource(R.string.preset_list_empty)
        val pageItems: LazyGridScope.() -> Unit = {
            items(filteredPresets, key = { it.id }) { preset ->
                PresetConfigCard(
                    preset = preset,
                    wide = wideScreen,
                    onClick = {
                        applyTarget = preset
                        applySheetShown = true
                    },
                )
            }
            if (filteredPresets.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 64.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = emptyLabel,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }
        }
        pageItems
    }

    NewPresetBottomSheet(
        show = showNewSheet,
        sectionTree = sectionTree,
        sectionCounts = sectionCounts,
        onDismiss = { if (!savingLocally) showNewSheet = false },
        onSave = { title, content, author, selectedLeafIds ->
            runLocalAction(
                action = {
                    val preset = ConfigPreset(
                        id = UUID.randomUUID().toString(),
                        title = title,
                        content = content,
                        author = author,
                        createdAt = System.currentTimeMillis(),
                        sections = PresetStore.snapshot(context, selectedLeafIds),
                    )
                    PresetStore.saveLocal(context, preset)
                },
                onComplete = {
                    reload++
                    showNewSheet = false
                },
            )
        },
    )

    ResetConfigDialog(
        show = showResetDialog,
        sections = sectionTree,
        counts = sectionCounts,
        onDismiss = { if (!savingLocally) showResetDialog = false },
        onApply = { selected ->
            runLocalAction(
                action = { PresetStore.reset(context, selected) },
                onComplete = {
                    showResetDialog = false
                    scope.launch { snackbarState.showSnackbar(context.getString(R.string.preset_reset_success)) }
                },
            )
        },
    )

    applyTarget?.let { preset ->
        ApplyPresetBottomSheet(
            show = applySheetShown,
            preset = preset,
            onDismiss = { if (!savingLocally) applySheetShown = false },
            onDismissFinished = {
                applyTarget = null
                appliedCount?.let { count ->
                    appliedCount = null
                    scope.launch {
                        snackbarState.showSnackbar(context.getString(R.string.preset_applied_count, count))
                    }
                }
                sheetMessage?.let { message ->
                    sheetMessage = null
                    scope.launch { snackbarState.showSnackbar(message) }
                }
            },
            onDeleteConfirmed = {
                runLocalAction(
                    action = { PresetStore.deleteLocal(context, preset.id) },
                    onComplete = {
                        reload++
                        applySheetShown = false
                    },
                )
            },
            onModifyRequest = { target ->
                modifyTarget = target
                modifySheetShown = true
                applySheetShown = false
            },
            onCopy = { target ->
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(
                    ClipData.newPlainText(target.title, target.toJson().toString(2)),
                )
                sheetMessage = context.getString(R.string.preset_copy_success)
                applySheetShown = false
            },
            onApply = { effective, selectedSectionIds ->
                runLocalAction(
                    action = {
                        PresetStore.apply(context, effective, selectedSectionIds)
                        effective.sections.filterKeys { it in selectedSectionIds }.values.sumOf { it.length() }
                    },
                    onComplete = { count ->
                        appliedCount = count
                        applySheetShown = false
                    },
                )
            },
            onSaveContent = { updated ->
                withContext(Dispatchers.IO) { PresetStore.updateLocalContent(context, updated) }
                reload++
            },
            onSheetMessage = { message ->
                sheetMessage = message
                applySheetShown = false
            },
        )
    }

    modifyTarget?.let { target ->
        NewPresetBottomSheet(
            show = modifySheetShown,
            sectionTree = sectionTree,
            sectionCounts = sectionCounts,
            initial = target,
            titleRes = R.string.preset_modify_config,
            onDismiss = { if (!savingLocally) modifySheetShown = false },
            onSave = { title, content, author, selectedLeafIds ->
                runLocalAction(
                    action = {
                        PresetStore.saveLocal(
                            context,
                            target.copy(
                                title = title,
                                content = content,
                                author = author,
                                sections = PresetStore.snapshot(context, selectedLeafIds),
                            ),
                        )
                    },
                    onComplete = {
                        reload++
                        modifySheetShown = false
                        scope.launch {
                            snackbarState.showSnackbar(context.getString(R.string.preset_modify_success, title))
                        }
                    },
                )
            },
        )
    }
}

/** 搜索匹配：标题 / 说明 / 作者任一包含关键字即命中（忽略大小写）。 */
private fun ConfigPreset.matchesQuery(keyword: String): Boolean =
    title.contains(keyword, ignoreCase = true) ||
        content.contains(keyword, ignoreCase = true) ||
        author.contains(keyword, ignoreCase = true)
