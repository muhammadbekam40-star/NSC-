package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.BackupRecord
import com.example.domain.model.ParseResult
import com.example.domain.model.ValidationReport
import com.example.domain.model.XfbinDocument
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.ShidenAmber
import com.example.ui.theme.ShidenCyan
import com.example.ui.theme.ShidenEmerald
import com.example.ui.theme.ShidenRose
import com.example.ui.theme.ShidenVioletBright

@Composable
fun ConfirmSaveDialog(
    report: ValidationReport,
    editCount: Int,
    onDismiss: () -> Unit,
    onProceedSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Icon(
                imageVector = if (report.isValid) Icons.Rounded.Save else Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = if (report.isValid) ShidenEmerald else ShidenRose,
            )
        },
        title = {
            Text(stringResource(R.string.dialog_save_title))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (report.isValid) {
                        "Semua pemeriksaan struktur lolos. Backup otomatis akan dibuat sebelum menulis file .xfbin baru ($editCount aksi, ${report.modifiedByteCount} byte diubah)."
                    } else {
                        "Validasi gagal! File tidak dapat disimpan untuk mencegah kerusakan data."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                report.checks.forEach { check ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                !check.passed -> Icons.Rounded.ErrorOutline
                                check.isWarningOnly -> Icons.Rounded.WarningAmber
                                else -> Icons.Rounded.CheckCircle
                            },
                            contentDescription = null,
                            tint = when {
                                !check.passed -> ShidenRose
                                check.isWarningOnly -> ShidenAmber
                                else -> ShidenEmerald
                            },
                            modifier = Modifier.size(16.dp).padding(top = 2.dp),
                        )
                        Column {
                            Text(check.name, style = MaterialTheme.typography.labelLarge)
                            Text(
                                check.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onProceedSave,
                enabled = report.isValid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShidenVioletBright,
                    contentColor = Color.White,
                ),
                modifier = Modifier.testTag("dialog_confirm_save_button"),
            ) {
                Text("Pilih Lokasi & Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun ParseErrorDialog(
    error: ParseResult.Failure,
    onDismiss: () -> Unit,
    onOpenReadOnly: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = ShidenRose,
            )
        },
        title = {
            Text(stringResource(R.string.dialog_error_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = error.reason,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Text(
                        text = error.technicalDetail,
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(10.dp),
                    )
                }
                if (error.canOpenReadOnly) {
                    Text(
                        text = "Anda tetap dapat memeriksa isi file dalam mode Read-Only tanpa risiko merusak file asli.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ShidenCyan,
                    )
                }
            }
        },
        confirmButton = {
            if (error.canOpenReadOnly) {
                Button(
                    onClick = onOpenReadOnly,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = ShidenCyan,
                    ),
                    modifier = Modifier.testTag("dialog_open_readonly_button"),
                ) {
                    Text(stringResource(R.string.action_open_readonly))
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
fun RestoreConfirmDialog(
    editCount: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        icon = {
            Icon(
                imageVector = Icons.Rounded.Restore,
                contentDescription = null,
                tint = ShidenAmber,
            )
        },
        title = { Text("Restore Semua Perubahan?") },
        text = {
            Text(
                text = "Seluruh $editCount aksi replace akan dibatalkan dan buffer biner dikembalikan identik 100% ke file asli.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = ShidenAmber,
                    contentColor = MaterialTheme.colorScheme.background,
                ),
                modifier = Modifier.testTag("dialog_confirm_restore_button"),
            ) {
                Text(stringResource(R.string.action_restore_all))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}

@Composable
fun DiagnosticsDialog(
    document: XfbinDocument,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = { Text("Diagnostik File XFBIN") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DiagLine("File", document.fileName)
                DiagLine("Mode Parser", document.parseMode.name)
                DiagLine("Magic Header", "${document.header.magic} (v${document.header.version})")
                DiagLine("Ukuran File", "${document.header.fileSize} byte (${formatByteSize(document.header.fileSize)})")
                DiagLine("Waktu Parsing", "${document.parseDurationMs} ms")
                DiagLine("Region Tak Dikenal", "${document.unrecognizedByteRegions} node (dipertahankan utuh)")
                DiagLine("SHA-256 Asli", document.originalSha256.take(24) + "…")
                if (document.diagnostics.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text("Catatan Parser:", style = MaterialTheme.typography.labelLarge)
                    document.diagnostics.forEach { note ->
                        Text(
                            text = "• $note",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_close))
            }
        },
    )
}

@Composable
private fun DiagLine(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MonoCodeStyle, color = MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupHistorySheet(
    backups: List<BackupRecord>,
    onDismiss: () -> Unit,
    onRestoreBackup: (BackupRecord) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("backup_history_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Rounded.History, contentDescription = null, tint = ShidenCyan)
                Text(stringResource(R.string.dialog_backup_title), style = MaterialTheme.typography.headlineMedium)
            }
            if (backups.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Belum ada backup otomatis. Backup dibuat secara otomatis setiap kali Anda menyimpan file .xfbin hasil edit.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(320.dp),
                ) {
                    items(backups, key = { it.id }) { record ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onRestoreBackup(record) },
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(record.fileName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "${formatTimestamp(record.createdAtMs)} • ${formatByteSize(record.fileSizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        "SHA: ${record.sha256Short} • ${record.editCount} aksi",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ShidenCyan,
                                    )
                                }
                                OutlinedButton(onClick = { onRestoreBackup(record) }) {
                                    Text("Muat")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
