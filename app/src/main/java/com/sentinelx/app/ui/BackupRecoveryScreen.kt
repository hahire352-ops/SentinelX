package com.sentinelx.app.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.BackupCenterV4
import com.sentinelx.app.BackupKind
import com.sentinelx.app.BackupPreview
import com.sentinelx.app.FirewallRuleAction
import com.sentinelx.app.SENTINEL_APP_VERSION
import com.sentinelx.app.SentinelUiState
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun BackupRecoveryScreen(
    state: SentinelUiState,
    initialTab: Int,
    onClose: () -> Unit,
    onExportEncrypted: (passphrase: String) -> Result<String>,
    onExportFirewallRules: () -> String,
    onExportIncidentsAlerts: () -> String,
    onRestoreBackup: (rawJson: String, replaceExisting: Boolean, passphrase: String?) -> Unit,
    onClearHistory: () -> Unit,
    onCopyText: (label: String, value: String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val accents = SentinelTheme.accents
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }

    // Export state
    var exportPassphrase by remember { mutableStateOf("") }
    var exportConfirmPassphrase by remember { mutableStateOf("") }
    var showExportPass by remember { mutableStateOf(false) }
    var generatedJson by remember { mutableStateOf("") }
    var generatedFileName by remember { mutableStateOf("sentinelx-backup-v4.json") }
    var generatedTitle by remember { mutableStateOf("") }

    // Restore state
    var restoreInput by remember { mutableStateOf("") }
    var restorePassphrase by remember { mutableStateOf("") }
    var showRestorePass by remember { mutableStateOf(false) }
    var decryptedPreview by remember { mutableStateOf<BackupPreview?>(null) }
    var decryptError by remember { mutableStateOf<String?>(null) }
    var showOverwriteDialog by remember { mutableStateOf(false) }
    var showClearHistoryDialog by remember { mutableStateOf(false) }

    val rawValidation = remember(restoreInput) {
        if (restoreInput.isBlank()) null else BackupCenterV4.inspectAndValidate(restoreInput)
    }
    val activePreview = decryptedPreview ?: rawValidation?.getOrNull()

    val saveFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && generatedJson.isNotBlank()) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(generatedJson.toByteArray(Charsets.UTF_8)) }
            }.onSuccess { onShowMessage("Saved $generatedFileName") }
                .onFailure { onShowMessage("Could not save backup file") }
        }
    }

    val openFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            }.onSuccess { text ->
                restoreInput = text
                decryptedPreview = null
                decryptError = null
                onShowMessage("File loaded — review validation below")
            }.onFailure {
                onShowMessage("Could not read selected file")
            }
        }
    }

    val allowCount = state.snapshot.firewallRules.count { it.action == FirewallRuleAction.ALLOW }
    val blockCount = state.snapshot.firewallRules.count { it.action == FirewallRuleAction.BLOCK }
    val tabs = listOf("Export", "Restore", "History", "Guide")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 760.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("backup_center_back")) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to dashboard")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Backup & Recovery", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.width(6.dp))
                        StatusPill("v$SENTINEL_APP_VERSION", accents.shield, accents.shieldContainer)
                    }
                    Text(
                        "AES-256-GCM · Local-only · Zero key export",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    val selected = activeTab == idx
                    Surface(
                        onClick = { activeTab = idx },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) accents.shieldContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (selected) accents.shield else accents.borderSoft),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("backup_tab_${label.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) accents.shield else MaterialTheme.colorScheme.onSurfaceVariant,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            when (activeTab) {
                0 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Surface(
                                color = accents.shieldContainer.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, accents.shield.copy(alpha = 0.35f))
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Filled.Shield, null, tint = accents.shield, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "Local-only backup — no cloud upload claimed. Android Keystore keys, Master PIN hashes, passwords, OTPs, UPI PINs, CVVs, and banking credentials are NEVER exported.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }

                        // Encrypted Vault Backup (AES-256-GCM)
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, accents.border)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.EnhancedEncryption, null, tint = accents.shield, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Encrypted Vault Backup (AES-GCM)", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Text(
                                        "Encrypts safe notes, checklists, firewall rules, incidents, and alerts with PBKDF2WithHmacSHA256 + AES-256-GCM.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedTextField(
                                        value = exportPassphrase,
                                        onValueChange = { exportPassphrase = it },
                                        label = { Text("Backup passphrase (min 8 chars)") },
                                        singleLine = true,
                                        visualTransformation = if (showExportPass) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            IconButton(onClick = { showExportPass = !showExportPass }) {
                                                Icon(
                                                    if (showExportPass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                    contentDescription = "Toggle passphrase visibility"
                                                )
                                            }
                                        },
                                        colors = sentinelTextFieldColors(),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("backup_export_passphrase")
                                    )
                                    OutlinedTextField(
                                        value = exportConfirmPassphrase,
                                        onValueChange = { exportConfirmPassphrase = it },
                                        label = { Text("Confirm backup passphrase") },
                                        singleLine = true,
                                        visualTransformation = if (showExportPass) VisualTransformation.None else PasswordVisualTransformation(),
                                        colors = sentinelTextFieldColors(),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().testTag("backup_export_passphrase_confirm")
                                    )
                                    Button(
                                        onClick = {
                                            if (exportPassphrase.length < 8) {
                                                onShowMessage("Passphrase must be at least 8 characters")
                                            } else if (exportPassphrase != exportConfirmPassphrase) {
                                                onShowMessage("Passphrases do not match")
                                            } else {
                                                onExportEncrypted(exportPassphrase).onSuccess { json ->
                                                    generatedJson = json
                                                    generatedFileName = "sentinelx-encrypted-backup-v4.json"
                                                    generatedTitle = "Encrypted Vault Backup (v4.0 · AES-256-GCM)"
                                                    exportPassphrase = ""
                                                    exportConfirmPassphrase = ""
                                                }.onFailure { err ->
                                                    onShowMessage(err.message ?: "Encryption failed")
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = accents.shield, contentColor = MaterialTheme.colorScheme.onPrimary),
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("backup_create_encrypted_btn")
                                    ) {
                                        Icon(Icons.Filled.EnhancedEncryption, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Create Encrypted Backup")
                                    }
                                }
                            }
                        }

                        // Firewall Rules JSON Export
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, accents.borderSoft)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Policy, null, tint = accents.cyan, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Firewall Allowlist & Blocklist", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Text(
                                        "$allowCount allowed · $blockCount blocked · Includes SHA-256 integrity checksum & file version.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            generatedJson = onExportFirewallRules()
                                            generatedFileName = "sentinelx-firewall-rules-v4.json"
                                            generatedTitle = "Firewall Rules Export (v4.0)"
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("backup_export_firewall_btn")
                                    ) {
                                        Text("Export Firewall Rules JSON", color = accents.cyan)
                                    }
                                }
                            }
                        }

                        // Incidents & Alerts JSON Export
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, accents.borderSoft)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Warning, null, tint = accents.warning, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Security Incidents & Alerts", style = MaterialTheme.typography.titleMedium)
                                    }
                                    Text(
                                        "${state.snapshot.incidents.size} incidents · ${state.snapshot.networkAlerts.size} alerts · Includes SHA-256 checksum & timestamp.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            generatedJson = onExportIncidentsAlerts()
                                            generatedFileName = "sentinelx-incidents-alerts-v4.json"
                                            generatedTitle = "Incidents & Alerts Export (v4.0)"
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, accents.warning.copy(alpha = 0.5f)),
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("backup_export_incidents_btn")
                                    ) {
                                        Text("Export Incidents & Alerts JSON", color = accents.warning)
                                    }
                                }
                            }
                        }

                        // Generated Export Preview & Actions
                        if (generatedJson.isNotBlank()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, accents.shield.copy(alpha = 0.4f))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(generatedTitle, style = MaterialTheme.typography.labelLarge, color = accents.shield)
                                        OutlinedTextField(
                                            value = generatedJson,
                                            onValueChange = {},
                                            readOnly = true,
                                            maxLines = 6,
                                            textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                            colors = sentinelTextFieldColors(),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(
                                                onClick = { saveFileLauncher.launch(generatedFileName) },
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = accents.shield, contentColor = MaterialTheme.colorScheme.onPrimary),
                                                modifier = Modifier.weight(1f).height(48.dp).testTag("backup_save_json_btn")
                                            ) {
                                                Icon(Icons.Filled.Save, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text("Save File")
                                            }
                                            OutlinedButton(
                                                onClick = { onCopyText("backup JSON", generatedJson) },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Icon(Icons.Filled.ContentCopy, contentDescription = "Copy backup JSON", modifier = Modifier.size(18.dp))
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "application/json"
                                                        putExtra(Intent.EXTRA_SUBJECT, generatedTitle)
                                                        putExtra(Intent.EXTRA_TEXT, generatedJson)
                                                    }
                                                    runCatching { context.startActivity(Intent.createChooser(intent, "Share SENTINEL X backup")) }
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.height(48.dp)
                                            ) {
                                                Icon(Icons.Filled.Share, contentDescription = "Share backup JSON", modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Restore Tab
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            Button(
                                onClick = { openFileLauncher.launch(arrayOf("application/json", "text/*")) },
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accents.cyan, contentColor = MaterialTheme.colorScheme.onSecondary),
                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("backup_import_file_btn")
                            ) {
                                Icon(Icons.Filled.FileOpen, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Import Backup File (.json)")
                            }
                        }
                        item {
                            OutlinedTextField(
                                value = restoreInput,
                                onValueChange = {
                                    restoreInput = it
                                    decryptedPreview = null
                                    decryptError = null
                                },
                                label = { Text("Or paste backup JSON here") },
                                minLines = 3,
                                maxLines = 6,
                                textStyle = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                colors = sentinelTextFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("backup_restore_paste_input")
                            )
                        }

                        rawValidation?.onFailure { err ->
                            item {
                                Surface(
                                    color = accents.dangerContainer.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, accents.danger.copy(alpha = 0.5f))
                                ) {
                                    Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Warning, null, tint = accents.danger, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            err.message ?: "Corrupted or unsupported backup file.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = accents.danger
                                        )
                                    }
                                }
                            }
                        }

                        activePreview?.let { preview ->
                            item { BackupPreviewCard(preview = preview, dateFmt = dateFmt) }

                            if (preview.isLockedEncrypted) {
                                item {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.45f))
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = restorePassphrase,
                                                onValueChange = {
                                                    restorePassphrase = it
                                                    decryptError = null
                                                },
                                                label = { Text("Backup passphrase") },
                                                singleLine = true,
                                                visualTransformation = if (showRestorePass) VisualTransformation.None else PasswordVisualTransformation(),
                                                trailingIcon = {
                                                    IconButton(onClick = { showRestorePass = !showRestorePass }) {
                                                        Icon(
                                                            if (showRestorePass) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                                            contentDescription = "Toggle passphrase visibility"
                                                        )
                                                    }
                                                },
                                                colors = sentinelTextFieldColors(),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.fillMaxWidth().testTag("backup_restore_passphrase")
                                            )
                                            decryptError?.let {
                                                Text(it, style = MaterialTheme.typography.bodySmall, color = accents.danger)
                                            }
                                            Button(
                                                onClick = {
                                                    BackupCenterV4.decryptAndPreview(restoreInput, restorePassphrase)
                                                        .onSuccess {
                                                            decryptedPreview = it
                                                            decryptError = null
                                                            onShowMessage("AES-GCM tag verified — preview ready")
                                                        }
                                                        .onFailure { err ->
                                                            decryptError = err.message ?: "Decryption failed."
                                                        }
                                                },
                                                enabled = restorePassphrase.isNotBlank(),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = ButtonDefaults.buttonColors(containerColor = accents.cyan, contentColor = MaterialTheme.colorScheme.onSecondary),
                                                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("backup_decrypt_preview_btn")
                                            ) {
                                                Text("Verify & Preview Contents")
                                            }
                                        }
                                    }
                                }
                            } else {
                                item {
                                    Button(
                                        onClick = { showOverwriteDialog = true },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = accents.shield, contentColor = MaterialTheme.colorScheme.onPrimary),
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("backup_proceed_restore_btn")
                                    ) {
                                        Icon(Icons.Filled.Restore, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Restore Previewed Backup")
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Backup History Tab
                    val history = state.snapshot.backupHistory.sortedByDescending { it.timestampMillis }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (history.isNotEmpty()) {
                            item {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Text("BACKUP HISTORY (${history.size})", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    OutlinedButton(
                                        onClick = { showClearHistoryDialog = true },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Delete, null, tint = accents.danger, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Clear", color = accents.danger)
                                    }
                                }
                            }
                            items(history, key = { it.id }) { rec ->
                                BackupHistoryRow(record = rec, dateFmt = dateFmt)
                            }
                        } else {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, accents.borderSoft)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Filled.History, null, tint = accents.cyan)
                                        Text("No backup activity yet", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Exports and restores created in v4.0 are logged here inside your encrypted vault.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // Recovery Guide Tab
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, accents.border)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Step-by-Step Recovery Instructions", style = MaterialTheme.typography.titleMedium, color = accents.shield)
                                    Text(
                                        "1. Install SENTINEL X on your new device and set a fresh 6-digit Master PIN.\n" +
                                            "2. Open Backup & Recovery v4.0 → Restore tab.\n" +
                                            "3. Tap Import Backup File (.json) or paste your saved JSON.\n" +
                                            "4. Wait for integrity validation (SHA-256 checksum or AES-256-GCM tag).\n" +
                                            "5. For encrypted backups, enter the passphrase you chose during export and verify the preview.\n" +
                                            "6. Choose Merge Safely (recommended) or Replace after reviewing the counts.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, accents.warning.copy(alpha = 0.4f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Strictly Excluded From All Backups", style = MaterialTheme.typography.titleSmall, color = accents.warning)
                                    Text(
                                        "• Android Keystore master encryption keys\n" +
                                            "• Master PIN hashes and salts\n" +
                                            "• Passwords, API keys, card numbers, CVVs\n" +
                                            "• OTPs, UPI PINs, and banking credentials\n\n" +
                                            "Local Storage Notice: SENTINEL X does NOT include cloud backup or silently upload user data.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showOverwriteDialog) {
        OverwriteBackupDialog(
            existingEntriesCount = state.snapshot.entries.size,
            existingRulesCount = state.snapshot.firewallRules.size,
            existingIncidentsCount = state.snapshot.incidents.size,
            existingAlertsCount = state.snapshot.networkAlerts.size,
            onMerge = {
                showOverwriteDialog = false
                onRestoreBackup(restoreInput, false, restorePassphrase.takeIf { it.isNotBlank() })
                restoreInput = ""
                restorePassphrase = ""
                decryptedPreview = null
            },
            onReplace = {
                showOverwriteDialog = false
                onRestoreBackup(restoreInput, true, restorePassphrase.takeIf { it.isNotBlank() })
                restoreInput = ""
                restorePassphrase = ""
                decryptedPreview = null
            },
            onDismiss = { showOverwriteDialog = false }
        )
    }

    if (showClearHistoryDialog) {
        ConfirmSocActionDialog(
            title = "Clear Backup History?",
            body = "Remove all ${state.snapshot.backupHistory.size} backup activity logs? Exported files saved on your device are not affected.",
            confirmLabel = "Clear",
            confirmColor = accents.danger,
            onConfirm = {
                onClearHistory()
                showClearHistoryDialog = false
            },
            onDismiss = { showClearHistoryDialog = false }
        )
    }
}
