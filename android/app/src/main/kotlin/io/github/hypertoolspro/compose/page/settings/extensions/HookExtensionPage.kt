package io.github.hypertoolspro.compose.page.settings.extensions

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.SettingsItemMargin
import io.github.hypertoolspro.compose.component.imageVector
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal data class HookAppEntry(
    val detail: HookExtensionDetail,
    @StringRes val title: Int,
    @StringRes val summary: Int,
)

@Composable
internal fun HookExtensionPage(
    onOpenDetail: (HookExtensionDetail) -> Unit,
    onBack: () -> Unit,
) {
    val entries = remember {
        listOf(
            HookAppEntry(
                detail = HookExtensionDetail.AiConfig,
                title = R.string.ai_summary,
                summary = R.string.ai_enabled_summary,
            ),
            HookAppEntry(
                detail = HookExtensionDetail.HomeAssistant,
                title = R.string.ext_home_assistant,
                summary = R.string.ext_home_assistant_summary,
            ),
        )
    }

    HookExtensionScaffold(
        title = stringResource(R.string.hook_extension),
        onBack = onBack,
    ) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                entries.forEach { entry ->
                    HookAppRow(
                        entry = entry,
                        onClick = { onOpenDetail(entry.detail) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun HookAppRow(
    entry: HookAppEntry,
    onClick: () -> Unit,
) {
    BasicComponent(
        endActions = {
            Icon(
                imageVector = MiuixIcons.Symbol.ChevronForward.imageVector,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
            )
        },
        insideMargin = SettingsItemMargin,
        onClick = onClick,
    ) {
        Text(
            text = stringResource(entry.title),
            fontSize = MiuixTheme.textStyles.headline1.fontSize,
            color = MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(entry.summary),
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
