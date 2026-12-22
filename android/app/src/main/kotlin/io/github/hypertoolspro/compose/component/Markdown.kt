package io.github.hypertoolspro.compose.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/*
 * Minimal Markdown renderer adapted from HyperIsland (GPL-3.0).
 * HyperIsland is a separate third-party project; see THIRD_PARTY_NOTICES.md.
 * Supports headings, bullet lists, bold text, inline code, links and rules.
 */

@Composable
internal fun MarkdownBody(
    source: String,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 240.dp,
) {
    val lines = remember(source) { source.trim().lines() }
    LazyColumn(
        modifier = modifier.fillMaxWidth().heightIn(max = maxHeight),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        items(lines) { rawLine -> MarkdownLine(rawLine.trim()) }
    }
}

@Composable
internal fun MarkdownLines(
    source: String,
    modifier: Modifier = Modifier,
) {
    val lines = remember(source) { source.trim().lines() }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        lines.forEach { line -> MarkdownLine(line.trim()) }
    }
}

@Composable
private fun MarkdownLine(line: String) {
    val heading = HEADING.matchEntire(line)
    when {
        line.isEmpty() -> Spacer(Modifier.height(3.dp))
        HORIZONTAL_RULE.matches(line) -> Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(MiuixTheme.colorScheme.dividerLine),
        )
        heading != null -> {
            val level = heading.groupValues[1].length
            Text(
                text = markdownText(heading.groupValues[2].trim()),
                modifier = Modifier.padding(top = if (level == 1) 4.dp else 0.dp),
                fontSize = when (level) {
                    1 -> 18.sp
                    2 -> 15.5.sp
                    else -> 14.sp
                },
                fontWeight = if (level <= 2) FontWeight.Bold else FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
        }
        line.startsWith("- ") || line.startsWith("* ") -> Text(
            text = markdownText(line.drop(2), prefix = "• "),
            fontSize = 14.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        else -> Text(
            text = markdownText(line),
            fontSize = 14.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

private fun markdownText(source: String, prefix: String = ""): AnnotatedString =
    buildAnnotatedString {
        append(prefix)
        var cursor = 0
        for (match in INLINE_STYLE.findAll(source)) {
            if (match.range.first > cursor) append(source.substring(cursor, match.range.first))
            val bold = match.groupValues[1]
            val code = match.groupValues[2]
            val label = match.groupValues[3]
            val url = match.groupValues[4]
            when {
                bold.isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(bold)
                }
                code.isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) {
                    append(code)
                }
                label.isNotEmpty() && url.isNotEmpty() ->
                    withLink(LinkAnnotation.Url(url)) { append(label) }
                else -> append(match.value)
            }
            cursor = match.range.last + 1
        }
        if (cursor < source.length) append(source.substring(cursor))
    }

private val INLINE_STYLE = Regex("""\*\*(.+?)\*\*|`([^`]+)`|\[([^\]]+)]\(([^)]+)\)""")
private val HORIZONTAL_RULE = Regex("""^(?:-{3,}|\*{3,}|_{3,})$""")
private val HEADING = Regex("""^(#{1,6})\s*(\S.*)$""")
