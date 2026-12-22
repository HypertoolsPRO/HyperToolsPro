package io.github.hypertoolspro.compose.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.BuildConfig
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.service.AppRelease
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text

@Composable
internal fun UpdateDialogHost(
    update: AppRelease?,
    onDismiss: () -> Unit,
    onViewUpdate: () -> Unit,
) {
    AppDialog(
        show = update != null,
        title = stringResource(R.string.update_found_title),
        onDismissRequest = onDismiss,
    ) {
        if (update != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.update_current_version, BuildConfig.VERSION_NAME))
                Text(stringResource(R.string.update_latest_version, update.version))
                if (update.notes.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    MarkdownBody(update.notes, maxHeight = 240.dp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AppActionTextButton(
                        text = stringResource(R.string.cancel),
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                    )
                    AppActionButton(
                        onClick = onViewUpdate,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColorsPrimary(),
                    ) {
                        Text(stringResource(R.string.update_view))
                    }
                }
            }
        }
    }
}
