package com.sentinelx.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.BackupHistoryRecord
import com.sentinelx.app.BackupPreview
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupPreviewCard(
    preview: BackupPreview,
    dateFmt: SimpleDateFormat
) {
    val accents = SentinelTheme.accents
    val borderColor = when {
        preview.isLockedEncrypted -> accents.cyan.copy(alpha = 0.55f)
        preview.integrityVerified -> accents.shield.copy(alpha = 0.55f)
        else -> accents.warning.copy(alpha = 0.55f)
    }
    val statusText = when {
        preview.isLockedEncrypted -> "LOCKED AES-GCM"
        preview.integrityVerified -> "INTEGRITY VERIFIED"
        else -> "LEGACY UNVERIFIED"
    }
    val statusColor = when {
        preview.isLockedEncrypted -> accents.cyan
        preview.integrityVerified -> accents.shield
        else -> accents.warning
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = when {
                            preview.isEncrypted -> Icons.Filled.Lock
                            preview.integrityVerified -> Icons.Filled.CheckCircle
                            else -> Icons.Filled.Warning
                        },
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(preview.kindLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                }
                StatusPill(statusText, statusColor, statusColor.copy(alpha = 0.14f))
            }

            val createdLabel = if (preview.createdAtMillis > 0L) dateFmt.format(Date(preview.createdAtMillis)) else "Unknown date"
            Text(
                "File v${preview.fileVersion} · App v${preview.appVersion} · Created $createdLabel",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!preview.isLockedEncrypted) {
                val stats = buildList {
                    if (preview.allowRulesCount > 0 || preview.blockRulesCount > 0) {
                        add("${preview.allowRulesCount} allow / ${preview.blockRulesCount} block rules")
                    }
                    if (preview.entriesCount > 0) add("${preview.entriesCount} safe notes")
                    if (preview.incidentsCount > 0) add("${preview.incidentsCount} incidents")
                    if (preview.alertsCount > 0) add("${preview.alertsCount} alerts")
                }
                Text(
                    if (stats.isEmpty()) "0 restorable items detected." else stats.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = accents.shield
                )
                if (preview.sampleTitles.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "PREVIEW ITEMS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        preview.sampleTitles.forEach { sample ->
                            Text(
                                "• $sample",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                }
            }

            preview.warningNote?.let { note ->
                Text(note, style = MaterialTheme.typography.bodySmall, color = accents.warning)
            }
        }
    }
}

@Composable
fun BackupHistoryRow(
    record: BackupHistoryRecord,
    dateFmt: SimpleDateFormat
) {
    val accents = SentinelTheme.accents
    val color = if (record.encrypted) accents.shield else if (record.action == "Restored") accents.cyan else accents.warning
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(record.action.uppercase(), color, color.copy(alpha = 0.14f))
                    if (record.encrypted) {
                        StatusPill("AES-GCM", accents.shield, accents.shieldContainer)
                    }
                }
                Text(
                    "v${record.fileVersion}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(record.kind.label, style = MaterialTheme.typography.titleSmall)
            Text(record.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                dateFmt.format(Date(record.timestampMillis)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
            )
        }
    }
}

@Composable
fun OverwriteBackupDialog(
    existingEntriesCount: Int,
    existingRulesCount: Int,
    existingIncidentsCount: Int,
    existingAlertsCount: Int,
    onMerge: () -> Unit,
    onReplace: () -> Unit,
    onDismiss: () -> Unit
) {
    val accents = SentinelTheme.accents
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Confirm Backup Restore", style = MaterialTheme.typography.titleLarge) },
        text = {
            Text(
                "Current local data: $existingEntriesCount vault entries, $existingRulesCount firewall rules, $existingIncidentsCount incidents, and $existingAlertsCount alerts.\n\nChoose Merge to keep existing data, or Replace to overwrite matching sections with this backup. Your Master PIN and Android Keystore key are never overwritten.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        confirmButton = {
            Button(
                onClick = onMerge,
                colors = ButtonDefaults.buttonColors(containerColor = accents.shield, contentColor = Color.Black),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(48.dp).testTag("backup_confirm_merge")
            ) {
                Text("Merge Safely")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onReplace,
                    border = BorderStroke(1.dp, accents.danger),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp).testTag("backup_confirm_replace")
                ) {
                    Text("Replace", color = accents.danger)
                }
            }
        }
    )
}
