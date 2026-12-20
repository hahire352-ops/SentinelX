package com.sentinelx.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.DEFAULT_DEVICE_CHECKLIST
import com.sentinelx.app.DEFAULT_PERMISSION_GUIDES
import com.sentinelx.app.DeviceSecurityInspector
import com.sentinelx.app.DeviceSecurityReportBuilder
import com.sentinelx.app.DeviceSecurityStatus
import com.sentinelx.app.NetworkAlertSeverity
import com.sentinelx.app.PermissionScanner
import com.sentinelx.app.SENTINEL_APP_VERSION
import com.sentinelx.app.SentinelUiState
import com.sentinelx.app.SocSeverity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DeviceProtectionScreen(
    state: SentinelUiState,
    initialTab: Int,
    onClose: () -> Unit,
    onRunDeviceCheck: (DeviceSecurityStatus) -> Unit,
    onToggleDeviceChecklistItem: (String) -> Unit,
    onTogglePermissionReviewed: (String) -> Unit,
    onToggleUpdateReminder: (Boolean) -> Unit,
    onTestBiometricPrompt: () -> Unit,
    onAddManualAlert: (title: String, detail: String, severity: NetworkAlertSeverity) -> Unit,
    onToggleAlertResolved: (String) -> Unit,
    onClearAlerts: () -> Unit,
    onOpenSafetyControls: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val accents = SentinelTheme.accents
    val settings = state.snapshot.settings
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var showAddWarningDialog by remember { mutableStateOf(false) }
    var showClearAlertsDialog by remember { mutableStateOf(false) }

    val deviceStatus = remember(refreshTick) { DeviceSecurityInspector.inspect(context) }
    val checklistDone = DEFAULT_DEVICE_CHECKLIST.count { it.id in settings.checkedDeviceIds }
    val permsDone = DEFAULT_PERMISSION_GUIDES.count { it.id in settings.reviewedPermissionIds }
    val lastCheckText = if (settings.lastDeviceCheckAtMillis > 0L) {
        dateFmt.format(Date(settings.lastDeviceCheckAtMillis))
    } else {
        "Not run yet"
    }

    val jsonReportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val json = DeviceSecurityReportBuilder.buildJsonReport(
                    status = deviceStatus,
                    snapshot = state.snapshot,
                    deviceChecklistTotal = DEFAULT_DEVICE_CHECKLIST.size,
                    permissionGuideTotal = DEFAULT_PERMISSION_GUIDES.size
                )
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }.onSuccess { onShowMessage("Device JSON report saved") }
                .onFailure { onShowMessage("Could not save JSON report") }
        }
    }

    val pdfReportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    DeviceSecurityReportBuilder.writePdfReport(
                        outputStream = out,
                        status = deviceStatus,
                        snapshot = state.snapshot,
                        deviceChecklistTotal = DEFAULT_DEVICE_CHECKLIST.size,
                        permissionGuideTotal = DEFAULT_PERMISSION_GUIDES.size
                    )
                }
            }.onSuccess { onShowMessage("Printable PDF device report saved") }
                .onFailure { onShowMessage("Could not export PDF report") }
        }
    }

    val tabs = listOf("Overview", "Permissions", "Privacy", "Alerts")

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
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("device_protection_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to dashboard"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Device Protection", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.width(6.dp))
                        StatusPill("v$SENTINEL_APP_VERSION", accents.shield, accents.shieldContainer)
                    }
                    Text(
                        "Android hygiene, permissions, lock & privacy",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { jsonReportLauncher.launch("sentinelx-device-report-v3.json") },
                    modifier = Modifier.testTag("device_export_json_icon")
                ) {
                    Icon(Icons.Filled.Description, contentDescription = "Export device JSON report", tint = accents.cyan)
                }
                IconButton(
                    onClick = { pdfReportLauncher.launch("sentinelx-device-report-v3.pdf") },
                    modifier = Modifier.testTag("device_export_pdf_icon")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export printable device PDF report", tint = accents.shield)
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabs.forEachIndexed { idx, label ->
                    val selected = activeTab == idx
                    Surface(
                        onClick = { activeTab = idx },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) accents.shieldContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (selected) accents.shield else accents.borderSoft),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("device_tab_${label.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = label,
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
                        // Device info card
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, accents.border)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.PhoneAndroid, null, tint = accents.shield, modifier = Modifier.size(22.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Text(deviceStatus.deviceModel, style = MaterialTheme.typography.titleMedium)
                                        }
                                        IconButton(onClick = { refreshTick++ }) {
                                            Icon(Icons.Filled.Refresh, contentDescription = "Refresh device info", tint = accents.cyan)
                                        }
                                    }
                                    SocHealthRow("Android Version", "${deviceStatus.androidVersion} (API ${deviceStatus.apiLevel})", accents.cyan)
                                    SocHealthRow("Security Patch", deviceStatus.securityPatch, accents.shield)
                                    SocHealthRow("Last Security Check", lastCheckText, if (settings.lastDeviceCheckAtMillis > 0L) accents.shield else accents.warning)
                                    SocHealthRow("App Security Status", if (settings.hasPin) "PIN + AES-256-GCM" else "Add Master PIN", if (settings.hasPin) accents.shield else accents.warning, "Local URL Filter: ${if (settings.firewallEnabled) "ON" else "PAUSED"}")
                                    Spacer(Modifier.height(4.dp))
                                    Button(
                                        onClick = {
                                            refreshTick++
                                            onRunDeviceCheck(DeviceSecurityInspector.inspect(context))
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = accents.shield, contentColor = MaterialTheme.colorScheme.onPrimary),
                                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("device_run_check_button")
                                    ) {
                                        Icon(Icons.Filled.Security, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Run Device Security Check")
                                    }
                                    Text(
                                        "Informational only — no antivirus, hidden monitoring, or system-wide firewall claim.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Screen lock & BiometricPrompt card
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, if (deviceStatus.isScreenLockSecure) accents.shield.copy(alpha = 0.45f) else accents.warning.copy(alpha = 0.55f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Lock, null, tint = if (deviceStatus.isScreenLockSecure) accents.shield else accents.warning, modifier = Modifier.size(20.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Text("Screen Lock & Biometrics", style = MaterialTheme.typography.titleMedium)
                                    }
                                    SocHealthRow(
                                        "OS Screen Lock",
                                        if (deviceStatus.isScreenLockSecure) "Secured" else "Not Enabled",
                                        if (deviceStatus.isScreenLockSecure) accents.shield else accents.danger
                                    )
                                    SocHealthRow(
                                        "BiometricPrompt",
                                        if (deviceStatus.biometricStatus.isReady) "Ready" else "Unavailable",
                                        if (deviceStatus.biometricStatus.isReady) accents.shield else accents.warning,
                                        deviceStatus.biometricStatus.label
                                    )
                                    Text(
                                        "Use a 6+ digit device PIN or passphrase paired with fingerprint/face unlock. SENTINEL X never creates or stores plaintext PINs.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                if (!PermissionScanner.openSecuritySettings(context)) {
                                                    onShowMessage("Unable to open security settings")
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("device_open_lock_settings")
                                        ) {
                                            Text("Lock Settings", maxLines = 1)
                                        }
                                        Button(
                                            onClick = onTestBiometricPrompt,
                                            enabled = deviceStatus.biometricStatus.isReady,
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = accents.cyan, contentColor = MaterialTheme.colorScheme.onSecondary),
                                            modifier = Modifier.weight(1f).height(48.dp).testTag("device_test_biometric")
                                        ) {
                                            Icon(Icons.Filled.Fingerprint, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Test Bio", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }

                        // App & Device Security Checklist
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, accents.borderSoft)
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("APP & DEVICE CHECKLIST", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("$checklistDone/${DEFAULT_DEVICE_CHECKLIST.size} done", style = MaterialTheme.typography.labelSmall, color = accents.shield)
                                    }
                                    LinearProgressIndicator(
                                        progress = { checklistDone.toFloat() / DEFAULT_DEVICE_CHECKLIST.size.toFloat() },
                                        color = accents.shield,
                                        trackColor = accents.borderSoft,
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp))
                                    )
                                    DEFAULT_DEVICE_CHECKLIST.forEach { item ->
                                        val checked = item.id in settings.checkedDeviceIds
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onToggleDeviceChecklistItem(item.id) }
                                                .padding(vertical = 4.dp)
                                                .testTag("device_check_${item.id}"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Checkbox(
                                                checked = checked,
                                                onCheckedChange = { onToggleDeviceChecklistItem(item.id) },
                                                colors = CheckboxDefaults.colors(checkedColor = accents.shield, checkmarkColor = MaterialTheme.colorScheme.onPrimary)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                                                Text(item.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Android Update Reminders", style = MaterialTheme.typography.titleSmall)
                                            Text("Keep monthly patches current", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(
                                            checked = settings.updateReminderEnabled,
                                            onCheckedChange = onToggleUpdateReminder,
                                            colors = SwitchDefaults.colors(checkedTrackColor = accents.shield, checkedThumbColor = MaterialTheme.colorScheme.onPrimary)
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { PermissionScanner.openUnknownAppsSettings(context) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(48.dp)
                                        ) {
                                            Text("Unknown Apps", maxLines = 1)
                                        }
                                        OutlinedButton(
                                            onClick = { PermissionScanner.openUpdateSettings(context) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).height(48.dp)
                                        ) {
                                            Icon(Icons.Filled.SystemUpdate, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Updates", maxLines = 1)
                                        }
                                    }
                                }
                            }
                        }

                        // Report Export Row
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { jsonReportLauncher.launch("sentinelx-device-report-v3.json") },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("device_report_json_btn")
                                ) {
                                    Icon(Icons.Filled.Description, null, tint = accents.cyan, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("JSON Report", color = accents.cyan)
                                }
                                Button(
                                    onClick = { pdfReportLauncher.launch("sentinelx-device-report-v3.pdf") },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accents.shield, contentColor = MaterialTheme.colorScheme.onPrimary),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("device_report_pdf_btn")
                                ) {
                                    Icon(Icons.Filled.PictureAsPdf, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("PDF Report")
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // App Permission Review Tab
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Surface(
                                color = accents.cyanContainer.copy(alpha = 0.45f),
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    "Manual review only ($permsDone/${DEFAULT_PERMISSION_GUIDES.size} reviewed). SENTINEL X never silently collects installed-app lists or monitors app permissions in the background.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { PermissionScanner.openPrivacySettings(context) },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accents.shield, contentColor = MaterialTheme.colorScheme.onPrimary),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text("Privacy Hub", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { PermissionScanner.openAppSettings(context) },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Text("All Apps", maxLines = 1)
                                }
                            }
                        }
                        items(DEFAULT_PERMISSION_GUIDES, key = { it.id }) { guide ->
                            PermissionGuideCard(
                                guide = guide,
                                reviewed = guide.id in settings.reviewedPermissionIds,
                                onToggleReviewed = { onTogglePermissionReviewed(guide.id) },
                                onOpenSettings = { PermissionScanner.openPrivacySettings(context) }
                            )
                        }
                        item {
                            OutlinedButton(
                                onClick = { PermissionScanner.openSentinelPermissions(context) },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, accents.border),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("Review SENTINEL X's Own Permissions")
                            }
                        }
                    }
                }

                2 -> {
                    // Privacy Protection Tab
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            PrivacyGuidanceCard(
                                icon = Icons.Filled.Mic,
                                title = "Camera & Microphone Privacy",
                                detail = "Watch Android's green status-bar privacy indicator. Disable camera and mic quick-access tiles when you are not in a call or scanning a QR code.",
                                actionLabel = "Open Android Privacy Settings",
                                accent = accents.shield,
                                onAction = { PermissionScanner.openPrivacySettings(context) }
                            )
                        }
                        item {
                            PrivacyGuidanceCard(
                                icon = Icons.Filled.LocationOn,
                                title = "Location Permission Review",
                                detail = "Switch shopping, weather, and social apps to 'Approximate' location or 'Don't allow'. Reserve precise background location strictly for navigation tools.",
                                actionLabel = "Review App Permissions",
                                accent = accents.cyan,
                                onAction = { PermissionScanner.openAppSettings(context) }
                            )
                        }
                        item {
                            PrivacyGuidanceCard(
                                icon = Icons.Filled.ContentPaste,
                                title = "Clipboard Privacy",
                                detail = "Never leave passwords, recovery phrases, or OTPs on the clipboard. SENTINEL X auto-clears copied secrets after ${settings.clipboardClearSeconds}s (configurable in Safety Controls).",
                                actionLabel = "Adjust Clipboard Timer in Safety",
                                accent = accents.note,
                                onAction = onOpenSafetyControls
                            )
                        }
                        item {
                            PrivacyGuidanceCard(
                                icon = Icons.Filled.NotificationsActive,
                                title = "Secure Notification Settings",
                                detail = "Set lock-screen notifications to 'Show sensitive content only when unlocked' so OTP codes, bank alerts, and private messages stay hidden from bystanders.",
                                actionLabel = "Open Notification Settings",
                                accent = accents.warning,
                                onAction = { PermissionScanner.openNotificationSettings(context) }
                            )
                        }
                    }
                }

                3 -> {
                    // Security Alerts Tab
                    val alerts = state.snapshot.networkAlerts.sortedByDescending { it.timestampMillis }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { showAddWarningDialog = true },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accents.shield, contentColor = MaterialTheme.colorScheme.onPrimary),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("device_add_warning_button")
                                ) {
                                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Log Warning")
                                }
                                if (alerts.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = { showClearAlertsDialog = true },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, accents.danger.copy(alpha = 0.5f)),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = "Clear alerts", tint = accents.danger, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                        if (alerts.isEmpty()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, accents.borderSoft)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, null, tint = accents.shield)
                                        Spacer(Modifier.height(6.dp))
                                        Text("No security alerts logged", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Record manual warnings (suspicious calls, permission changes, or unknown prompts) here.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(alerts, key = { it.id }) { alert ->
                                val mappedSev = when (alert.severity) {
                                    NetworkAlertSeverity.CRITICAL -> SocSeverity.CRITICAL
                                    NetworkAlertSeverity.HIGH -> SocSeverity.HIGH
                                    NetworkAlertSeverity.WARNING, NetworkAlertSeverity.MEDIUM -> SocSeverity.MEDIUM
                                    NetworkAlertSeverity.INFO -> SocSeverity.LOW
                                }
                                val color = if (alert.resolved) accents.shield else socSeverityColor(mappedSev)
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                if (alert.resolved) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                                null,
                                                tint = color,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            StatusPill(mappedSev.label.uppercase(), color, color.copy(alpha = 0.14f))
                                            if (alert.resolved) {
                                                StatusPill("RESOLVED", accents.shield, accents.shieldContainer)
                                            }
                                            Spacer(Modifier.weight(1f))
                                            Text(dateFmt.format(Date(alert.timestampMillis)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(alert.title, style = MaterialTheme.typography.titleSmall)
                                        if (alert.detail.isNotBlank()) {
                                            Text(alert.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        OutlinedButton(
                                            onClick = { onToggleAlertResolved(alert.id) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth().height(48.dp)
                                        ) {
                                            Text(if (alert.resolved) "Reopen Warning" else "Mark Resolved")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddWarningDialog) {
        ManualDeviceWarningDialog(
            onDismiss = { showAddWarningDialog = false },
            onSave = { title, detail, severity ->
                onAddManualAlert(title, detail, severity)
                showAddWarningDialog = false
            }
        )
    }

    if (showClearAlertsDialog) {
        ConfirmSocActionDialog(
            title = "Clear All Security Alerts?",
            body = "Remove all ${state.snapshot.networkAlerts.size} recorded alerts from this device?",
            confirmLabel = "Clear All",
            confirmColor = accents.danger,
            onConfirm = {
                onClearAlerts()
                showClearAlertsDialog = false
            },
            onDismiss = { showClearAlertsDialog = false }
        )
    }
}
