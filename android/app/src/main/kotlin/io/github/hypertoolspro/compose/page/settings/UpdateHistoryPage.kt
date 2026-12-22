package io.github.hypertoolspro.compose.page.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hypertoolspro.BuildConfig
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.imageVector
import io.github.hypertoolspro.compose.component.AppActionButton
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.MarkdownLines
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.service.AppRelease
import io.github.hypertoolspro.compose.service.ReleaseService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * Version history backed by GitHub Releases, modeled after HyperIsland's
 * "更新日志 & 历史版本" page. Every release card has a direct APK download link
 * and expandable release notes.
 */
@Composable
internal fun UpdateHistoryPage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var releases by remember { mutableStateOf<List<AppRelease>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf<Set<String>>(emptySet()) }

    fun reload() {
        if (refreshing) return
        refreshing = true
        if (releases.isEmpty()) loading = true
        failed = false
        scope.launch {
            try {
                val result = ReleaseService.fetchReleases()
                releases = result
                failed = false
                if (expanded.isEmpty()) {
                    expanded = result.firstOrNull()?.let { setOf(it.version) } ?: emptySet()
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                failed = releases.isEmpty()
            } finally {
                loading = false
                refreshing = false
            }
        }
    }

    LaunchedEffect(Unit) { reload() }

    val latest = releases.firstOrNull { !it.prerelease } ?: releases.firstOrNull()
    val hasUpdate = latest != null && ReleaseService.isNewer(latest.version, BuildConfig.VERSION_NAME)

    DetailPage(
        title = stringResource(R.string.update_history_title),
        onBack = onBack,
        actionIcon = MiuixIcons.Symbol.Refresh.imageVector,
        actionDescription = stringResource(R.string.refresh_list),
        onAction = { reload() },
    ) {
        item {
            InstalledVersionCard(
                latest = latest,
                hasUpdate = hasUpdate,
                loading = loading && releases.isEmpty(),
                onDownload = { latest?.let { release -> context.openRelease(release) } },
            )
        }
        item { SectionTitle(stringResource(R.string.update_history_section)) }

        when {
            loading && releases.isEmpty() -> item {
                MessageCard(
                    text = stringResource(R.string.update_history_loading),
                    loading = true,
                )
            }
            failed && releases.isEmpty() -> item {
                MessageCard(
                    text = stringResource(R.string.update_history_failed),
                    actionText = stringResource(R.string.retry),
                    onAction = { reload() },
                )
            }
            releases.isEmpty() -> item {
                MessageCard(
                    text = stringResource(R.string.update_history_empty),
                    actionText = stringResource(R.string.update_history_open_github),
                    onAction = { context.openUrl(RELEASES_URL) },
                )
            }
            else -> items(releases, key = { it.version }) { release ->
                ReleaseCard(
                    release = release,
                    expanded = release.version in expanded,
                    onToggle = {
                        expanded = if (release.version in expanded) {
                            expanded - release.version
                        } else {
                            expanded + release.version
                        }
                    },
                    onDownload = { context.openRelease(release) },
                )
            }
        }

        item {
            Text(
                text = stringResource(R.string.update_history_source),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
                fontSize = 12.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
    }
}

@Composable
private fun InstalledVersionCard(
    latest: AppRelease?,
    hasUpdate: Boolean,
    loading: Boolean,
    onDownload: () -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher),
                contentDescription = null,
                modifier = Modifier.size(46.dp).clip(RoundedCornerShape(13.dp)),
            )
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.onboarding_app_name),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(
                        R.string.update_version_with_code,
                        BuildConfig.VERSION_NAME,
                        BuildConfig.VERSION_CODE,
                    ),
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            Spacer(Modifier.width(12.dp))
            when {
                loading -> CircularProgressIndicator(size = 20.dp)
                hasUpdate && latest != null -> UpdateButton(
                    label = stringResource(R.string.update_download),
                    onClick = onDownload,
                )
                else -> Text(
                    text = stringResource(R.string.update_installed),
                    fontSize = 13.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
    }
}

@Composable
private fun ReleaseCard(
    release: AppRelease,
    expanded: Boolean,
    onToggle: () -> Unit,
    onDownload: () -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp)
                .animateContentSize(animationSpec = tween(durationMillis = 220)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "v${release.version}",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    if (release.date.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = release.date,
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                UpdateButton(
                    label = stringResource(R.string.update_download),
                    onClick = onDownload,
                )
            }
            if (expanded) {
                if (release.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    MarkdownLines(release.notes)
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    AccentTextAction(
                        text = stringResource(R.string.update_collapse),
                        onClick = onToggle,
                    )
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = release.summary.ifBlank { release.title },
                        modifier = Modifier.weight(1f),
                        fontSize = 13.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                    Spacer(Modifier.width(10.dp))
                    AccentTextAction(
                        text = stringResource(R.string.update_expand),
                        onClick = onToggle,
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageCard(
    text: String,
    loading: Boolean = false,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (loading) CircularProgressIndicator(size = 22.dp)
            Text(
                text = text,
                fontSize = 14.sp,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            if (actionText != null && onAction != null) {
                UpdateButton(label = actionText, onClick = onAction)
            }
        }
    }
}

@Composable
private fun UpdateButton(label: String, onClick: () -> Unit) {
    AppActionButton(
        onClick = onClick,
        minWidth = 0.dp,
        minHeight = 34.dp,
        cornerRadius = 12.dp,
        insideMargin = PaddingValues(horizontal = 14.dp, vertical = 7.dp),
        colors = ButtonDefaults.buttonColorsPrimary(),
    ) {
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixTheme.colorScheme.onPrimary,
        )
    }
}

@Composable
private fun AccentTextAction(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = MiuixTheme.colorScheme.primary,
    )
}

private fun Context.openRelease(release: AppRelease) {
    openUrl(release.apkUrl ?: release.pageUrl)
}

private fun Context.openUrl(url: String) {
    try {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: Exception) {
        // No browser/activity available; leave the user on the current page.
    }
}

private const val RELEASES_URL = "https://github.com/HypertoolsPRO/HyperToolsPro/releases"
