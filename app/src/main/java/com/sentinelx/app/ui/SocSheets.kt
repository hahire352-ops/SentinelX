package com.sentinelx.app.ui

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Phishing
import androidx.compose.material.icons.automirrored.filled.PhoneMissed
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SentinelTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmergencyInstructionsSheet(onDismiss: () -> Unit) {
    val accents = SentinelTheme.accents
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val playbooks = remember {
        listOf(
            Triple(
                "Suspected UPI / Bank Fraud",
                "1. Call your bank's official helpline immediately to freeze accounts/cards.\n2. Do NOT install remote-support apps.\n3. Report promptly through your country's official cybercrime portal (e.g., 1930 / cybercrime.gov.in in India) with transaction IDs.",
                Icons.Filled.Emergency
            ),
            Triple(
                "Clicked a Phishing Link",
                "1. Close the page immediately and disconnect from untrusted Wi-Fi.\n2. Never enter OTP, UPI PIN, or passwords.\n3. If you entered credentials, change the password immediately from a clean device and enable 2FA.",
                Icons.Filled.Phishing
            ),
            Triple(
                "Compromised Password",
                "1. Change the affected password using a unique generated key.\n2. Sign out of all active sessions on that service.\n3. Turn on authenticator-app 2FA and update any other account that reused that password.",
                Icons.Filled.LockReset
            ),
            Triple(
                "Lost or Stolen Phone",
                "1. Use Find My Device (Android) from another device to lock or erase.\n2. Contact your carrier to suspend the SIM so attackers cannot receive SMS OTPs.\n3. Change your primary email and banking passwords.",
                Icons.AutoMirrored.Filled.PhoneMissed
            )
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 26.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Emergency Instructions", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Rapid response checklists for common incidents",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close emergency sheet")
                }
            }
            Spacer(Modifier.height(14.dp))
            playbooks.forEachIndexed { idx, (title, steps, icon) ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, accents.danger.copy(alpha = 0.28f))
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, tint = accents.danger, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(title, style = MaterialTheme.typography.titleMedium, color = accents.danger)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            steps,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                if (idx < playbooks.lastIndex) Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreSheet(
    existingEntriesCount: Int,
    existingRulesCount: Int,
    onGenerateExport: () -> String,
    onGenerateFirewallRulesExport: () -> String,
    onValidateBackup: (String) -> Result<com.sentinelx.app.BackupValidationSummary>,
    onCopyBackup: (String) -> Unit,
    onRestoreJson: (String, replaceExisting: Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val accents = SentinelTheme.accents
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var exportedJson by remember { mutableStateOf("") }
    var exportedLabel by remember { mutableStateOf("Full backup snapshot") }
    var restoreInput by remember { mutableStateOf("") }
    var showOverwriteConfirm by remember { mutableStateOf(false) }

    val validationResult = remember(restoreInput) {
        if (restoreInput.isBlank()) null else onValidateBackup(restoreInput)
    }

    val saveFileLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(exportedJson.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onShowMessage("Backup file saved")
            }.onFailure {
                onShowMessage("Could not save backup file")
            }
        }
    }

    val openFileLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    .orEmpty()
            }.onSuccess { content ->
                restoreInput = content
                onShowMessage("Backup file loaded — review validation below")
            }.onFailure {
                onShowMessage("Could not read selected backup file")
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Backup & Recovery", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Export full backups or firewall rules locally",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close backup sheet")
                }
            }

            Spacer(Modifier.height(10.dp))
            Surface(
                color = accents.warningContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, accents.warning.copy(alpha = 0.35f))
            ) {
                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Warning, null, tint = accents.warning, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Exported JSON is readable plain text for portable migration. Store it offline and never share publicly. Encryption keys and Master PIN hashes are NEVER exported.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        exportedLabel = "Full backup snapshot"
                        exportedJson = onGenerateExport()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("backup_generate_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.shield,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Full Backup", maxLines = 1)
                }
                OutlinedButton(
                    onClick = {
                        exportedLabel = "Firewall rules backup"
                        exportedJson = onGenerateFirewallRulesExport()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("backup_export_rules_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.5f))
                ) {
                    Text("Rules Only", color = accents.cyan, maxLines = 1)
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val json = exportedJson.ifBlank { onGenerateExport().also { exportedJson = it } }
                        val fileName = if (exportedLabel.contains("rules", ignoreCase = true)) {
                            "sentinelx-firewall-rules.json"
                        } else {
                            "sentinelx-backup-v2.json"
                        }
                        if (json.isNotBlank()) saveFileLauncher.launch(fileName)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("backup_save_file_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Save File")
                }
                OutlinedButton(
                    onClick = {
                        val json = exportedJson.ifBlank { onGenerateExport().also { exportedJson = it } }
                        onCopyBackup(json)
                    },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.ContentCopy, contentDescription = "Copy backup JSON", modifier = Modifier.size(18.dp))
                }
                OutlinedButton(
                    onClick = {
                        val json = exportedJson.ifBlank { onGenerateExport().also { exportedJson = it } }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "SENTINEL X Backup")
                            putExtra(Intent.EXTRA_TEXT, json)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(intent, "Export SentinelX backup"))
                        }
                    },
                    modifier = Modifier.height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = "Share backup JSON", modifier = Modifier.size(18.dp))
                }
            }

            if (exportedJson.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = exportedJson,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(exportedLabel) },
                    maxLines = 5,
                    textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = accents.borderSoft)
            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Import & Restore", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = { openFileLauncher.launch(arrayOf("application/json", "text/*")) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("backup_import_file_button")
                ) {
                    Text("Import File")
                }
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = restoreInput,
                onValueChange = { restoreInput = it },
                label = { Text("Paste SentinelX backup or rules JSON") },
                minLines = 3,
                maxLines = 5,
                textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                colors = sentinelTextFieldColors(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("backup_restore_input")
            )

            validationResult?.let { res ->
                Spacer(Modifier.height(8.dp))
                res.onSuccess { summary ->
                    Surface(
                        color = accents.shieldContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accents.shield.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                            Text("Valid ${summary.format}", style = MaterialTheme.typography.labelLarge, color = accents.shield)
                            val detail = if (summary.isRulesOnly) {
                                "${summary.rulesCount} valid firewall rules detected."
                            } else {
                                "${summary.entriesCount} entries · ${summary.rulesCount} rules · ${summary.incidentsCount} incidents · ${summary.alertsCount} alerts"
                            }
                            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onBackground)
                        }
                    }
                }.onFailure { err ->
                    Surface(
                        color = accents.dangerContainer.copy(alpha = 0.5f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accents.danger.copy(alpha = 0.45f))
                    ) {
                        Text(
                            err.message ?: "Invalid backup JSON format.",
                            style = MaterialTheme.typography.bodySmall,
                            color = accents.danger,
                            modifier = Modifier.fillMaxWidth().padding(12.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Button(
                onClick = {
                    val hasExisting = existingEntriesCount > 0 || existingRulesCount > 0
                    if (hasExisting) {
                        showOverwriteConfirm = true
                    } else {
                        onRestoreJson(restoreInput, false)
                    }
                },
                enabled = validationResult?.isSuccess == true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("backup_restore_button"),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = accents.cyan,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Icon(Icons.Filled.Restore, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Validate & Restore")
            }

            Spacer(Modifier.height(14.dp))
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accents.borderSoft)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    Text("Recovery Instructions", style = MaterialTheme.typography.labelLarge, color = accents.shield)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "1. On a new device, install SentinelX and create a fresh Master PIN.\n2. Open Backup & Recovery and import your saved .json file.\n3. Review the validation preview and choose Merge or Replace.\n4. Delete any unencrypted backup file from shared downloads once restored.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showOverwriteConfirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showOverwriteConfirm = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Existing Data Detected", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "You currently have $existingEntriesCount vault entries and $existingRulesCount firewall rules. Merge safely to keep existing items, or Replace to overwrite them with this backup. Your Master PIN is never overwritten.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOverwriteConfirm = false
                        onRestoreJson(restoreInput, false)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.shield,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Merge")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            showOverwriteConfirm = false
                            onRestoreJson(restoreInput, true)
                        },
                        border = BorderStroke(1.dp, accents.danger),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Replace", color = accents.danger)
                    }
                }
            }
        )
    }
}

