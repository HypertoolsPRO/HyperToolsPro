package io.github.hypertoolspro.compose.page.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.hypertoolspro.R
import io.github.hypertoolspro.compose.component.AppActionTextButton
import io.github.hypertoolspro.compose.component.AppActionButton
import io.github.hypertoolspro.compose.component.AppCard
import io.github.hypertoolspro.compose.component.AppDialog
import io.github.hypertoolspro.compose.component.DetailPage
import io.github.hypertoolspro.compose.component.SectionTitle
import io.github.hypertoolspro.compose.service.ConfigBackupService
import io.github.hypertoolspro.compose.service.InvalidConfigException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CircularProgressIndicator
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun BackupRestorePage(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarState = remember { SnackbarHostState() }
    var pendingExport by remember { mutableStateOf<String?>(null) }
    var pendingImport by remember { mutableStateOf<String?>(null) }
    var busyAction by remember { mutableStateOf<BackupAction?>(null) }
    var confirmCleanup by remember { mutableStateOf(false) }

    val invalidFormat = stringResource(R.string.backup_error_invalid_format)
    val exportFailed = stringResource(R.string.backup_export_failed)
    val importFailed = stringResource(R.string.backup_import_failed)
    val exported = stringResource(R.string.backup_exported)
    val imported = stringResource(R.string.backup_imported)
    val cleaned = stringResource(R.string.backup_cleaned)
    val cleanFailed = stringResource(R.string.backup_clean_failed)
    val importConfirmTitle = stringResource(R.string.backup_import_confirm_title)
    val importConfirm = stringResource(R.string.backup_import_confirm)

    fun errorText(error: Throwable): String = when (error) {
        is InvalidConfigException -> invalidFormat
        else -> error.message ?: error.toString()
    }

    fun showMessage(message: String) {
        scope.launch { snackbarState.showSnackbar(message) }
    }

    val createDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val json = pendingExport
        pendingExport = null
        if (uri == null || json == null) {
            busyAction = null
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")
                        ?.bufferedWriter(Charsets.UTF_8)
                        ?.use { it.write(json) }
                        ?: error("Cannot open output stream")
                }
            }
            busyAction = null
            showMessage(result.fold({ exported }, { "$exportFailed：${errorText(it)}" }))
        }
    }

    val openDocument = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) {
            busyAction = null
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)
                        ?.use { it.readText() }
                        ?: error("Cannot open input stream")
                }
            }
            busyAction = null
            result.fold(
                onSuccess = { pendingImport = it },
                onFailure = { showMessage("$importFailed：${errorText(it)}") },
            )
        }
    }

    fun exportFile() {
        if (busyAction != null) return
        busyAction = BackupAction.ExportFile
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { ConfigBackupService.exportJson(context) } }
                .onSuccess {
                    pendingExport = it
                    createDocument.launch(backupFileName())
                }
                .onFailure {
                    busyAction = null
                    showMessage("$exportFailed：${errorText(it)}")
                }
        }
    }

    fun importFile() {
        if (busyAction != null) return
        busyAction = BackupAction.ImportFile
        openDocument.launch(arrayOf("application/json", "text/json", "text/plain"))
    }

    fun importPending() {
        val raw = pendingImport ?: return
        pendingImport = null
        if (busyAction != null) return
        busyAction = BackupAction.ImportFile
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { ConfigBackupService.importJson(context, raw) }
            }
            busyAction = null
            showMessage(result.fold({ imported.format(it) }, { "$importFailed：${errorText(it)}" }))
        }
    }

    fun cleanUninstalled() {
        if (busyAction != null) return
        busyAction = BackupAction.CleanUninstalled
        scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) { ConfigBackupService.cleanUninstalled(context) }
            }
            busyAction = null
            showMessage(result.fold({ cleaned.format(it) }, { "$cleanFailed：${errorText(it)}" }))
        }
    }

    DetailPage(
        title = stringResource(R.string.backup_restore),
        onBack = onBack,
        snackbarHost = { SnackbarHost(snackbarState) },
    ) {
        item {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.backup_restore_description),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.config))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                BackupRow(
                    title = stringResource(R.string.backup_export_file),
                    summary = stringResource(R.string.backup_export_file_summary),
                    loading = busyAction == BackupAction.ExportFile,
                    enabled = busyAction == null,
                    onClick = ::exportFile,
                )
                BackupRow(
                    title = stringResource(R.string.backup_import_file),
                    summary = stringResource(R.string.backup_import_file_summary),
                    loading = busyAction == BackupAction.ImportFile,
                    enabled = busyAction == null,
                    onClick = ::importFile,
                )
            }
        }
        item {
            SectionTitle(stringResource(R.string.backup_cleanup_section))
            AppCard(modifier = Modifier.fillMaxWidth()) {
                BackupRow(
                    title = stringResource(R.string.backup_clean_uninstalled),
                    summary = stringResource(R.string.backup_clean_uninstalled_summary),
                    loading = busyAction == BackupAction.CleanUninstalled,
                    enabled = busyAction == null,
                    onClick = { confirmCleanup = true },
                )
            }
        }
    }

    ConfirmActionDialog(
        show = pendingImport != null,
        title = importConfirmTitle,
        message = importConfirm,
        onDismissRequest = { pendingImport = null },
        onConfirm = ::importPending,
    )
    ConfirmActionDialog(
        show = confirmCleanup,
        title = stringResource(R.string.backup_clean_uninstalled),
        message = stringResource(R.string.backup_clean_uninstalled_confirm),
        onDismissRequest = { confirmCleanup = false },
        onConfirm = {
            confirmCleanup = false
            cleanUninstalled()
        },
    )
}

@Composable
private fun ConfirmActionDialog(
    show: Boolean,
    title: String,
    message: String,
    onDismissRequest: () -> Unit,
    onConfirm: () -> Unit,
) {
    AppDialog(
        show = show,
        title = title,
        onDismissRequest = onDismissRequest,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = message,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppActionTextButton(
                    text = stringResource(R.string.cancel),
                    onClick = onDismissRequest,
                    modifier = Modifier.weight(1f),
                )
                AppActionButton(
                    onClick = onConfirm,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColorsPrimary(),
                ) {
                    Text(stringResource(R.string.confirm))
                }
            }
        }
    }
}

@Composable
private fun BackupRow(
    title: String,
    summary: String,
    loading: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    BasicComponent(
        title = title,
        summary = summary,
        enabled = enabled,
        endActions = {
            if (loading) CircularProgressIndicator(size = 20.dp)
        },
        onClick = onClick,
    )
}

private fun backupFileName(): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    return "hypertools_backup_$stamp.json"
}

private enum class BackupAction {
    ExportFile,
    ImportFile,
    CleanUninstalled,
}
