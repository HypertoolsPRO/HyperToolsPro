package io.github.hypertoolspro.compose.component.keepisland

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppBottomSheet
import io.github.hypertoolspro.compose.component.AppCard
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

internal data class PlaceholderGroup(
    val title: String,
    val items: List<PlaceholderItem>,
)

internal data class PlaceholderItem(
    val label: String,
    val value: String,
)

/** Selector for the built-in placeholders of the keep-alive island content fields. */
@Composable
internal fun KeepIslandPlaceholderSheet(
    show: Boolean,
    groups: List<PlaceholderGroup>,
    onDismiss: () -> Unit,
    onSelect: (PlaceholderItem) -> Unit,
) {
    AppBottomSheet(
        show = show,
        title = stringResource(R.string.keep_island_placeholders),
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.keep_island_placeholders_summary),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .padding(top = 8.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(groups, key = { it.title }) { group ->
                    PlaceholderGroupCard(group, onSelect)
                }
            }
        }
    }
}

@Composable
private fun PlaceholderGroupCard(
    group: PlaceholderGroup,
    onSelect: (PlaceholderItem) -> Unit,
) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        insideMargin = PaddingValues(14.dp),
    ) {
        Text(
            text = group.title,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            fontSize = MiuixTheme.textStyles.subtitle.fontSize,
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            group.items.forEach { placeholder ->
                AppCard(
                    cornerRadius = 10.dp,
                    insideMargin = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    colors = CardDefaults.defaultColors(
                        color = MiuixTheme.colorScheme.surface,
                        contentColor = MiuixTheme.colorScheme.onSurface,
                    ),
                    pressFeedbackType = PressFeedbackType.Sink,
                    onClick = { onSelect(placeholder) },
                ) {
                    Text(
                        text = placeholder.label,
                        fontSize = MiuixTheme.textStyles.body2.fontSize,
                    )
                    Text(
                        text = placeholder.value.removeSurrounding("{", "}"),
                        fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
        }
    }
}
