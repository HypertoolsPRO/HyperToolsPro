package io.github.hypertoolspro.compose.page.settings

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.compose.component.imageVector
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppActionButton
import io.github.hypertoolspro.compose.component.AppModalIconButton
import io.github.hypertoolspro.compose.component.AppTextField
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.AppBottomSheet
import io.github.hypertoolspro.compose.component.ConfigSectionTree
import io.github.hypertoolspro.compose.component.LocalAppModalIsTopmost
import io.github.hypertoolspro.compose.data.ConfigPreset
import io.github.hypertoolspro.compose.data.ConfigSection
import io.github.hypertoolspro.compose.data.PresetStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 应用配置 bottom sheet 的层级：详情 → 配置内容 → 全屏编辑。 */
private enum class PresetSheetView { Detail, Content, Editor }

@Composable
internal fun ApplyPresetBottomSheet(
    show: Boolean,
    preset: ConfigPreset,
    onDismiss: () -> Unit,
    onDismissFinished: () -> Unit,
    onDeleteConfirmed: () -> Unit,
    onModifyRequest: (ConfigPreset) -> Unit,
    onCopy: (ConfigPreset) -> Unit,
    onApply: (ConfigPreset, Set<String>) -> Unit,
    onSaveContent: suspend (ConfigPreset) -> Unit,
    onSheetMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var savingContent by remember(preset) { mutableStateOf(false) }

    // 内容视图里保存过的版本。保存只写本地，不会回传给上层。
    var editedPreset by remember(preset) { mutableStateOf<ConfigPreset?>(null) }

    var showDeleteConfirm by remember(preset) { mutableStateOf(false) }

    var view by remember(preset) { mutableStateOf(PresetSheetView.Detail) }
    var savedMessage by remember(preset) { mutableStateOf(false) }
    val draft = remember(preset) { mutableStateMapOf<String, String>() }
    // 选中 / 删除 / 正在全屏编辑的条目（draftRef）。
    var selectedEntry by remember(preset) { mutableStateOf<String?>(null) }
    var deletedKeys by remember(preset) { mutableStateOf(emptySet<String>()) }
    var editingEntry by remember(preset) { mutableStateOf<String?>(null) }
    var editingText by remember(preset) { mutableStateOf("") }

    val effective = editedPreset ?: preset
    val displayPreset = effective
    // 空 JSON / 空配置的分节直接隐藏，不参与展示与应用。
    val includedIds = remember(effective) {
        effective.sections.filterValues { it.length() > 0 }.keys.toList()
    }
    var selectedIds by remember(effective) { mutableStateOf(includedIds.toSet()) }
    // 应用配置也复用新建配置的可展开树，通知 / Toast 的应用级叶子挂在对应分组下。
    val sectionTree by produceState(emptyList<ConfigSection>(), includedIds) {
        value = withContext(Dispatchers.IO) {
            PresetStore.presetSectionTree(context, includedIds.toSet())
        }
    }
    val sectionCounts = remember(effective) {
        effective.sections.mapValues { (id, values) -> appSectionCount(id, values) }
    }
    val createdLabel = remember(displayPreset.createdAt) { formatPresetTime(displayPreset.createdAt) }

    fun openContent() {
        draft.clear()
        effective.sections.forEach { (sectionId, values) ->
            values.keys().forEach { key ->
                draft[draftKey(sectionId, key)] = displayValue(values.opt(key))
            }
        }
        savedMessage = false
        view = PresetSheetView.Content
    }

    AppBottomSheet(
        show = show,
        title = displayPreset.title.ifBlank { stringResource(R.string.preset_page_title) },
        backgroundColor = presetSheetColor(),
        insideMargin = DpSize(12.dp, 0.dp),
        startAction = {
            AppModalIconButton(onClick = onDismiss) {
                Icon(MiuixIcons.Symbol.Close1.imageVector, contentDescription = stringResource(R.string.close))
            }
        },
        endAction = {
            if (view == PresetSheetView.Detail) {
                AppModalIconButton(onClick = { showDeleteConfirm = true }) {
                    Icon(
                        imageVector = MiuixIcons.Symbol.Delete.imageVector,
                        contentDescription = stringResource(R.string.preset_delete),
                        tint = MiuixTheme.colorScheme.error,
                    )
                }
            }
        },
        // 非详情视图下返回 / 点击外部逐级返回，而不是直接关闭整个 bottom sheet。
        onDismissRequest = {
            if (view == PresetSheetView.Detail) onDismiss() else view = PresetSheetView.Detail
        },
        onDismissFinished = onDismissFinished,
    ) {
        // 预测性返回手势会先让 sheet 自身滑出，无法通过 onDismissRequest 拦截；
        // 这里在非详情视图时抢先注册返回处理器，使返回逐级回退。
        ContentBackInterceptor(enabled = show && LocalAppModalIsTopmost.current && view != PresetSheetView.Detail) {
            view = if (view == PresetSheetView.Editor) PresetSheetView.Content else PresetSheetView.Detail
        }
        AnimatedContent(
            targetState = view,
            transitionSpec = {
                if (targetState.ordinal > initialState.ordinal) {
                    (slideInHorizontally { it } + fadeIn(tween(300, easing = FastOutSlowInEasing))) togetherWith
                        (slideOutHorizontally { -it / 3 } + fadeOut(tween(200, easing = FastOutSlowInEasing)))
                } else {
                    (slideInHorizontally { -it / 3 } + fadeIn(tween(300, easing = FastOutSlowInEasing))) togetherWith
                        (slideOutHorizontally { it } + fadeOut(tween(200, easing = FastOutSlowInEasing)))
                }
            },
            modifier = Modifier.fillMaxWidth(),
            label = "presetSheetContent",
        ) { targetView ->
            when (targetView) {
                PresetSheetView.Editor -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 600.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = sheetBottomPadding(16.dp)),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        AppTextField(
                            value = editingText,
                            onValueChange = { editingText = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp),
                            label = editingEntry?.substringAfter('|').orEmpty(),
                            useLabelAsPlaceholder = true,
                            singleLine = false,
                            minLines = 2,
                            colors = presetTextFieldColors(),
                        )
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppActionButton(
                                onClick = {
                                    view = PresetSheetView.Content
                                    editingEntry = null
                                },
                                modifier = Modifier.weight(1f),
                                colors = presetButtonColors(),
                            ) {
                                Text(stringResource(R.string.cancel))
                            }
                            AppActionButton(
                                onClick = {
                                    editingEntry?.let { ref -> draft[ref] = editingText }
                                    view = PresetSheetView.Content
                                    editingEntry = null
                                },
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) {
                                Text(stringResource(R.string.save))
                            }
                        }
                    }
                }
                PresetSheetView.Content -> LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 600.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = sheetBottomPadding(16.dp)),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    effective.sections.filterValues { it.length() > 0 }.forEach { (sectionId, values) ->
                        item(key = "title_$sectionId") {
                            // 与 SmallTitle 同样的字号 / 颜色，仅改为居中。
                            Text(
                                text = configSectionTitle(sectionId),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 28.dp, vertical = 8.dp),
                                style = MiuixTheme.textStyles.subtitle,
                                color = MiuixTheme.colorScheme.onBackgroundVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                        item(key = "card_$sectionId") {
                            AppCard(modifier = Modifier.fillMaxWidth(), colors = presetCardColors()) {
                                Column {
                                    values.keys().forEach { key ->
                                        val draftRef = draftKey(sectionId, key)
                                        if (draftRef in deletedKeys) return@forEach
                                        key(draftRef) {
                                            ContentEntryRow(
                                                entryKey = key,
                                                value = draft[draftRef] ?: displayValue(values.opt(key)),
                                                editable = true,
                                                onSelect = { selectedEntry = draftRef },
                                                onValueChange = { draft[draftRef] = it },
                                            )
                                            AnimatedVisibility(
                                                visible = selectedEntry == draftRef,
                                                enter = fadeIn() + expandVertically(),
                                                exit = fadeOut() + shrinkVertically(),
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(start = 16.dp, end = 16.dp, bottom = 10.dp),
                                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                ) {
                                                    // 浅色沿用 TextButton 默认的 secondaryVariant，深色改用 sheet 背景色，
                                                    // 两种主题下都与卡片形成对比。
                                                    AppActionButton(
                                                        onClick = {
                                                            deletedKeys = deletedKeys + draftRef
                                                            selectedEntry = null
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                        colors = ButtonDefaults.buttonColors(
                                                            color = presetSheetColor(),
                                                            contentColor = MiuixTheme.colorScheme.error,
                                                        ),
                                                    ) {
                                                        Text(stringResource(R.string.preset_delete))
                                                    }
                                                    AppActionButton(
                                                        onClick = {
                                                            editingEntry = draftRef
                                                            editingText = prettyJson(
                                                                draft[draftRef] ?: displayValue(values.opt(key)),
                                                            )
                                                            view = PresetSheetView.Editor
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                        colors = ButtonDefaults.buttonColors(
                                                            color = presetSheetColor(),
                                                            contentColor = MiuixTheme.colorScheme.onBackground,
                                                        ),
                                                    ) {
                                                        Text(stringResource(R.string.preset_edit))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            savedMessage.takeIf { it }?.let {
                                Text(
                                    text = stringResource(R.string.saved),
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AppActionButton(
                                    onClick = { view = PresetSheetView.Detail },
                                    modifier = Modifier.weight(1f),
                                    colors = presetButtonColors(),
                                ) {
                                    Text(stringResource(R.string.back))
                                }
                                AppActionButton(
                                        onClick = {
                                            // 保存只落到本地；同时在 sheet 内留一份，供本页继续编辑。
                                            val updated = buildEdited(effective, draft, deletedKeys)
                                            if (!savingContent) {
                                                savingContent = true
                                                scope.launch {
                                                    try {
                                                        onSaveContent(updated)
                                                        editedPreset = updated
                                                        savedMessage = true
                                                    } catch (e: CancellationException) {
                                                        throw e
                                                    } catch (_: Exception) {
                                                        onSheetMessage(context.getString(R.string.preset_update_failed))
                                                    } finally {
                                                        savingContent = false
                                                    }
                                                }
                                            }
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = ButtonDefaults.buttonColorsPrimary(),
                                    ) {
                                        Text(stringResource(R.string.save))
                                    }
                            }
                        }
                    }
                }
                PresetSheetView.Detail -> {
                    // 详情卡片的条目：左列标签、右列内容；顺序为「介绍 → 时间」。
                    val detailRows = ArrayList<Triple<String, String, Color?>>()
                    if (displayPreset.content.isNotBlank()) {
                        detailRows += Triple(
                            stringResource(R.string.preset_field_description),
                            displayPreset.content,
                            null,
                        )
                    }
                    if (createdLabel.isNotBlank()) {
                        detailRows += Triple(stringResource(R.string.preset_field_time), createdLabel, null)
                    }
                    // 每行整体排版：左侧标签定宽、右侧内容占剩余宽度。
                    // 不能把两侧拆成两列各自 `Arrangement.spacedBy` —— 右侧内容折成多行时两边行高不同，
                    // 下一行的标签会被顶偏（就是「右侧多行时左右错行」）。
                    // 标签宽度取「最宽标签的实测值」，各行内容因此都从同一列起。
                    val detailLabelStyle = MiuixTheme.textStyles.body1
                    val textMeasurer = rememberTextMeasurer()
                    val density = LocalDensity.current
                    val detailLabelWidth = remember(
                        detailRows.joinToString("|") { it.first },
                        detailLabelStyle,
                        density,
                    ) {
                        val widest = detailRows.maxOfOrNull { row ->
                            textMeasurer.measure("${row.first}:", detailLabelStyle).size.width
                        } ?: 0
                        // 留 2dp 余量：测量是精确值，浮点取整后不留缝可能让标签被迫折行。
                        with(density) { widest.toDp() } + 2.dp
                    }

                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 600.dp),
                        contentPadding = PaddingValues(top = 4.dp, bottom = sheetBottomPadding(16.dp)),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item {
                            AppCard(modifier = Modifier.fillMaxWidth(), colors = presetCardColors()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    detailRows.forEach { (label, value, tint) ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.Top,
                                        ) {
                                            Text(
                                                text = "$label:",
                                                modifier = Modifier.width(detailLabelWidth),
                                                style = detailLabelStyle,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                maxLines = 1,
                                            )
                                            Spacer(Modifier.width(16.dp))
                                            Text(
                                                text = value,
                                                modifier = Modifier.weight(1f),
                                                style = detailLabelStyle,
                                                color = tint ?: MiuixTheme.colorScheme.onSurfaceContainer,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (sectionTree.isNotEmpty()) {
                            item {
                                AppCard(modifier = Modifier.fillMaxWidth(), colors = presetCardColors()) {
                                    ConfigSectionTree(
                                        sections = sectionTree,
                                        selectedLeafIds = selectedIds,
                                        onSelectedLeafIdsChange = { selectedIds = it },
                                        counts = sectionCounts,
                                    )
                                }
                            }
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                AppActionButton(
                                    onClick = { onModifyRequest(effective) },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = presetButtonColors(),
                                ) {
                                    Text(stringResource(R.string.preset_modify_config))
                                }
                                if (includedIds.isNotEmpty()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        AppActionButton(
                                            onClick = ::openContent,
                                            modifier = Modifier.weight(1f),
                                            colors = presetButtonColors(),
                                        ) {
                                            Text(stringResource(R.string.preset_edit))
                                        }
                                        AppActionButton(
                                            onClick = { onCopy(effective) },
                                            modifier = Modifier.weight(1f),
                                            colors = presetButtonColors(),
                                        ) {
                                            Text(stringResource(R.string.preset_copy))
                                        }
                                    }
                                }
                                AppActionButton(
                                    onClick = { onApply(effective, selectedIds) },
                                    enabled = selectedIds.isNotEmpty(),
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                ) {
                                    Text(stringResource(R.string.apply))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 确认弹窗由根部弹窗宿主叠在预设面板上方。
    PresetConfirmDialog(
        show = showDeleteConfirm,
        title = stringResource(R.string.preset_confirm_delete_title),
        message = stringResource(R.string.preset_confirm_delete_message),
        onConfirm = {
            showDeleteConfirm = false
            onDeleteConfirmed()
        },
        onDismiss = { showDeleteConfirm = false },
    )

}
