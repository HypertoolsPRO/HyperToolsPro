package io.github.hypertoolspro.compose.page.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.compose.component.imageVector
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppActionButton
import io.github.hypertoolspro.compose.component.AppModalIconButton
import io.github.hypertoolspro.compose.component.AppTextField
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.AppBottomSheet
import io.github.hypertoolspro.compose.component.AppDialog
import io.github.hypertoolspro.compose.component.ConfigSectionTree
import io.github.hypertoolspro.compose.data.ConfigPreset
import io.github.hypertoolspro.compose.data.ConfigSection
import io.github.hypertoolspro.compose.data.PRESET_AUTHOR_MAX
import io.github.hypertoolspro.compose.data.PRESET_CONTENT_MAX
import io.github.hypertoolspro.compose.data.PRESET_TITLE_MAX
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Ok

@Composable
internal fun ResetConfigDialog(
    show: Boolean,
    sections: List<ConfigSection>,
    counts: Map<String, Int>,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit,
) {
    var selected by remember(show) { mutableStateOf(emptySet<String>()) }
    AppDialog(
        show = show,
        title = stringResource(R.string.preset_reset_config),
        onDismissRequest = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.preset_reset_summary))
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 400.dp)) {
                item {
                    ConfigSectionTree(
                        sections = sections,
                        selectedLeafIds = selected,
                        onSelectedLeafIdsChange = { selected = it },
                        counts = counts,
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppActionButton(
                    onClick = { onApply(selected) },
                    enabled = selected.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) { Text(stringResource(R.string.apply)) }
                AppActionButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) { Text(stringResource(R.string.cancel)) }
            }
        }
    }
}

/**
 * 通用确认弹窗：左侧「确认」、右侧「取消」，取消用强调色。
 *
 * 删除与重置都用它，只换标题与说明文案。刻意不强调「确认」，
 * 因为这两个操作都是不可逆的破坏性动作，把强调色留给「取消」更安全。
 *
 * 它由 bottom sheet 的调用方组合在 sheet 之外的同一层，因此是两个独立的
 * 窗口，直接叠在 sheet 之上，不需要嵌进 sheet 的 Dialog 内容里。
 */
@Composable
internal fun PresetConfirmDialog(
    show: Boolean,
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AppDialog(
        show = show,
        title = title,
        summary = message,
        onDismissRequest = onDismiss,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 刻意不传 colors：弹窗背景是 background（浅色为纯白），
            // 用 sheet 里的 presetButtonColors()（浅色也是白）会与背景糊成一片。
            // 默认按钮色 = secondaryVariant，浅 / 深色都能看清。
            AppActionButton(
                onClick = onConfirm,
                modifier = Modifier.weight(1f),
            ) {
                Text(stringResource(R.string.confirm))
            }
            AppActionButton(
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(stringResource(R.string.cancel))
            }
        }
    }
}

/**
 * 新建配置 bottom sheet：顶部配置信息（标题 / 内容 / 作者）+ 配置分类选择树。
 *
 * [initial] 非空即「修改配置」：标题 / 内容 / 作者与已包含的分节都预填该预设，
 * 保存时由调用方用**当前配置的实时值**重新快照选中的分节整体覆盖（而不是新建一条）。
 */
@Composable
internal fun NewPresetBottomSheet(
    show: Boolean,
    sectionTree: List<ConfigSection>,
    sectionCounts: Map<String, Int>,
    onDismiss: () -> Unit,
    onSave: (title: String, content: String, author: String, selectedLeafIds: Set<String>) -> Unit,
    initial: ConfigPreset? = null,
    @StringRes titleRes: Int = R.string.preset_new_config,
) {
    var titleInput by remember(show, initial) { mutableStateOf(initial?.title.orEmpty()) }
    var contentInput by remember(show, initial) { mutableStateOf(initial?.content.orEmpty()) }
    var authorInput by remember(show, initial) { mutableStateOf(initial?.author.orEmpty()) }
    var selectedLeafIds by remember(show, initial, sectionTree) {
        // 新建预设默认覆盖当前全部功能，用户仍可按需取消勾选。
        mutableStateOf(initial?.sections?.keys?.toSet() ?: sectionTree.flatMap { it.leafIds }.toSet())
    }

    val canSave = titleInput.isNotBlank() && selectedLeafIds.isNotEmpty()
    fun save() {
        onSave(titleInput.trim(), contentInput.trim(), authorInput.trim(), selectedLeafIds)
    }

    AppBottomSheet(
        show = show,
        title = stringResource(titleRes),
        backgroundColor = presetSheetColor(),
        insideMargin = DpSize(12.dp, 0.dp),
        startAction = {
            AppModalIconButton(onClick = onDismiss) {
                Icon(MiuixIcons.Symbol.Close1.imageVector, contentDescription = stringResource(R.string.close))
            }
        },
        endAction = {
            AppModalIconButton(onClick = ::save, enabled = canSave) {
                Icon(MiuixIcons.Symbol.Ok.imageVector, contentDescription = stringResource(R.string.save))
            }
        },
        onDismissRequest = onDismiss,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp),
            contentPadding = PaddingValues(top = 4.dp, bottom = sheetBottomPadding(16.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                SmallTitle(stringResource(R.string.preset_info_section))
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppTextField(
                        value = titleInput,
                        onValueChange = { if (it.length <= PRESET_TITLE_MAX) titleInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(R.string.field_title),
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        colors = presetTextFieldColors(),
                    )
                    AppTextField(
                        value = contentInput,
                        onValueChange = { if (it.length <= PRESET_CONTENT_MAX) contentInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(R.string.preset_field_content),
                        useLabelAsPlaceholder = true,
                        singleLine = false,
                        maxLines = 3,
                        colors = presetTextFieldColors(),
                    )
                    AppTextField(
                        value = authorInput,
                        onValueChange = { if (it.length <= PRESET_AUTHOR_MAX) authorInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = stringResource(R.string.preset_field_author),
                        useLabelAsPlaceholder = true,
                        singleLine = true,
                        colors = presetTextFieldColors(),
                    )
                }
            }
            item {
                SmallTitle(stringResource(R.string.config))
                AppCard(modifier = Modifier.fillMaxWidth(), colors = presetCardColors()) {
                    ConfigSectionTree(
                        sections = sectionTree,
                        selectedLeafIds = selectedLeafIds,
                        onSelectedLeafIdsChange = { selectedLeafIds = it },
                        counts = sectionCounts,
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppActionButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        colors = presetButtonColors(),
                    ) {
                        Text(stringResource(R.string.cancel))
                    }
                    AppActionButton(
                        onClick = ::save,
                        enabled = canSave,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(stringResource(R.string.save))
                    }
                }
            }
        }
    }
}

/**
 * 应用配置 bottom sheet：介绍 + 分节多选（显示条数）+ 底部操作。
 *
 * - 上「介绍」下「配置」，中间用分割线隔开；不显示作者。
 * - 本地预设有修改配置 / 编辑 / 复制 / 删除 / 应用。
 * - 「编辑」进入配置内容视图，可改值并保存到本机；「修改配置」用当前配置的值整体覆盖分节。
 */
