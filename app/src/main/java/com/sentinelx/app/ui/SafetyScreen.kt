package com.sentinelx.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ScreenshotMonitor
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.AlertManager
import com.sentinelx.app.AutoLockTimeout
import com.sentinelx.app.DEFAULT_PRIVACY_CHECKLIST
import com.sentinelx.app.DEFAULT_SAFETY_ITEMS
import com.sentinelx.app.DEFAULT_TWO_FACTOR_ACCOUNTS
import com.sentinelx.app.DeviceSecurityInspector
import com.sentinelx.app.PermissionScanner
import com.sentinelx.app.ReportExporter
import com.sentinelx.app.ScanHistory
import com.sentinelx.app.SentinelUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SafetyScreen(
    state: SentinelUiState,
    onToggleSafetyItem: (String) -> Unit,
    onToggleTwoFactorAccount: (String) -> Unit,
    onTogglePrivacyItem: (String) -> Unit,
    onToggleUpdateReminder: (Boolean) -> Unit,
    onOpenBankingGuide: () -> Unit,
    onStartCreatePin: () -> Unit,
    onStartRemovePin: () -> Unit,
    biometricAvailable: Boolean,
    biometricStatusLabel: String,
    onToggleBiometricUnlock: (Boolean) -> Unit,
    onToggleScreenCaptureBlocked: (Boolean) -> Unit,
    onSetAutoLockTimeout: (AutoLockTimeout) -> Unit,
    onSetClipboardClearSeconds: (Int) -> Unit,
    onRotateKey: () -> Unit,
    onPurgeVault: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val accents = SentinelTheme.accents
    val settings = state.snapshot.settings
    val checkedIds = settings.checkedSafetyIds
    val checkedCount = state.safetyCheckedCount
    val totalCount = DEFAULT_SAFETY_ITEMS.size
    val progress = checkedCount.toFloat() / totalCount.toFloat()

    var refreshTick by remember { mutableIntStateOf(0) }
    val deviceStatus = remember(refreshTick) { DeviceSecurityInspector.inspect(context) }
    val scanHistory = remember(refreshTick, state.snapshot.linkHistory.size) {
        ScanHistory.load(context)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val sent = AlertManager.showAlert(
                context,
                "SENTINEL X",
                "Security reminder: Review your device permissions and updates."
            )
            if (sent) {
                ScanHistory.save(context, "Security alert", "Test notification delivered.")
                refreshTick++
                onShowMessage("Security alert sent")
            }
        } else {
            onShowMessage("Notification permission denied")
        }
    }

    var showRotateConfirm by remember { mutableStateOf(false) }
    var showPurgeConfirm by remember { mutableStateOf(false) }

    val groupedItems = remember { DEFAULT_SAFETY_ITEMS.groupBy { it.group } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp)
    ) {
        SentinelHeader(subtitle = "Safety Checklist & Controls")

        // Checklist progress summary card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Column(modifier = Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "HYGIENE PROGRESS",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "$checkedCount of $totalCount verified",
                            style = MaterialTheme.typography.headlineMedium,
                            color = if (checkedCount == totalCount) accents.shield else MaterialTheme.colorScheme.onBackground
                        )
                    }
                    if (checkedCount == totalCount) {
                        StatusPill(
                            text = "COMPLETE",
                            accent = accents.shield,
                            container = accents.shieldContainer,
                            icon = Icons.Filled.CheckCircle
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = if (checkedCount == totalCount) accents.shield else accents.cyan,
                    trackColor = accents.borderSoft
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Checklist progress is saved inside your encrypted vault.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        groupedItems.forEach { (groupTitle, items) ->
            Text(
                text = groupTitle.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, accents.borderSoft)
            ) {
                Column {
                    items.forEachIndexed { idx, item ->
                        val isChecked = item.id in checkedIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleSafetyItem(item.id) }
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("safety_item_${item.id}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { onToggleSafetyItem(item.id) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = accents.shield,
                                    checkmarkColor = MaterialTheme.colorScheme.onPrimary,
                                    uncheckedColor = accents.border
                                )
                            )
                            Spacer(Modifier.width(4.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (isChecked) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = item.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                                        alpha = if (isChecked) 0.65f else 0.9f
                                    )
                                )
                            }
                        }
                        if (idx < items.lastIndex) {
                            HorizontalDivider(
                                color = accents.borderSoft,
                                modifier = Modifier.padding(start = 52.dp)
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }

        // Banking playbook shortcut
        Box(modifier = Modifier.padding(horizontal = 16.dp)) {
            SentinelActionTile(
                title = "Open Banking & UPI playbook",
                detail = "Step-by-step guidance for suspicious calls, OTPs, and collect requests.",
                icon = Icons.Filled.AccountBalance,
                accent = accents.warning,
                accentContainer = accents.warningContainer,
                testTag = "safety_banking_guide_button",
                onClick = onOpenBankingGuide
            )
        }

        Spacer(Modifier.height(22.dp))

        // Persisted Two-Factor Authentication Tracker
        val twoFaIds = settings.enabledTwoFactorIds
        val twoFaCount = DEFAULT_TWO_FACTOR_ACCOUNTS.count { it.id in twoFaIds }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "TWO-FACTOR AUTHENTICATION",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$twoFaCount/${DEFAULT_TWO_FACTOR_ACCOUNTS.size} enabled",
                style = MaterialTheme.typography.labelSmall,
                color = if (twoFaCount == DEFAULT_TWO_FACTOR_ACCOUNTS.size) accents.shield else accents.cyan
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Track which critical accounts have 2FA turned on. This tracker does not modify external account settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                DEFAULT_TWO_FACTOR_ACCOUNTS.forEachIndexed { idx, account ->
                    val enabled = account.id in twoFaIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleTwoFactorAccount(account.id) }
                            .padding(vertical = 8.dp)
                            .testTag("safety_2fa_${account.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = account.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (enabled) "Marked enabled · ${account.hint}" else "Not marked enabled · ${account.hint}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (enabled) accents.shield else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Switch(
                            checked = enabled,
                            onCheckedChange = { onToggleTwoFactorAccount(account.id) },
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = accents.shield,
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                    }
                    if (idx < DEFAULT_TWO_FACTOR_ACCOUNTS.lastIndex) {
                        HorizontalDivider(color = accents.borderSoft)
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // Privacy Protection Checklist & Software Update Reminder
        val privacyCount = state.privacyCheckedCount
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "PRIVACY PROTECTION CHECKLIST",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$privacyCount/${DEFAULT_PRIVACY_CHECKLIST.size}",
                style = MaterialTheme.typography.labelSmall,
                color = if (privacyCount == DEFAULT_PRIVACY_CHECKLIST.size) accents.shield else accents.cyan
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Column {
                DEFAULT_PRIVACY_CHECKLIST.forEachIndexed { idx, item ->
                    val checked = item.id in settings.checkedPrivacyIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onTogglePrivacyItem(item.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("safety_privacy_${item.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onTogglePrivacyItem(item.id) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = accents.shield,
                                checkmarkColor = MaterialTheme.colorScheme.onPrimary
                            )
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Medium)
                            Text(
                                item.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(color = accents.borderSoft, modifier = Modifier.padding(start = 52.dp))
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Software Update Reminders", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Check Settings > System > Software update monthly.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.updateReminderEnabled,
                        onCheckedChange = onToggleUpdateReminder,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = accents.shield,
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                        )
                    )
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        // Live Android Device Security Status
        Text(
            text = "ANDROID DEVICE STATUS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Filled.PhoneAndroid,
                            contentDescription = null,
                            tint = accents.cyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(deviceStatus.deviceModel, style = MaterialTheme.typography.titleMedium)
                    }
                    IconButton(
                        onClick = {
                            refreshTick++
                            val lockLabel = if (deviceStatus.isScreenLockSecure) {
                                "Screen lock enabled"
                            } else {
                                "Screen lock not set"
                            }
                            ScanHistory.save(
                                context,
                                "Device check",
                                "Android ${deviceStatus.androidVersion} (API ${deviceStatus.apiLevel}) · $lockLabel"
                            )
                            onShowMessage("Device status refreshed")
                        },
                        modifier = Modifier.testTag("safety_refresh_device_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh device status", tint = accents.cyan)
                    }
                }
                Spacer(Modifier.height(8.dp))
                DeviceStatRow("ANDROID", "${deviceStatus.androidVersion} (API ${deviceStatus.apiLevel})")
                DeviceStatRow("SECURITY PATCH", deviceStatus.securityPatch)
                DeviceStatRow(
                    "SCREEN LOCK",
                    if (deviceStatus.isScreenLockSecure) "Secured" else "Not enabled",
                    accent = if (deviceStatus.isScreenLockSecure) accents.shield else accents.warning
                )
                DeviceStatRow(
                    "BIOMETRICS",
                    if (deviceStatus.biometricStatus.isReady) "Ready" else deviceStatus.biometricStatus.label,
                    accent = if (deviceStatus.biometricStatus.isReady) accents.shield else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // App Permission Scanner & Security Alert Notification
        Text(
            text = "PERMISSIONS & ALERTS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.AdminPanelSettings,
                        contentDescription = null,
                        tint = accents.cyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("App Permission Scanner", style = MaterialTheme.typography.titleMedium)
                }
                Text(
                    "Inspect camera, microphone, location, SMS, and overlay permissions granted to installed apps.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = {
                        val opened = PermissionScanner.openAppSettings(context)
                        if (opened) {
                            ScanHistory.save(context, "Permission review", "Opened installed apps settings.")
                            refreshTick++
                        } else {
                            onShowMessage("Unable to open device settings")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("safety_open_app_settings_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.cyan,
                        contentColor = MaterialTheme.colorScheme.onSecondary
                    )
                ) {
                    Icon(Icons.Filled.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Installed App Settings")
                }
                OutlinedButton(
                    onClick = {
                        val opened = PermissionScanner.openSentinelPermissions(context)
                        if (!opened) onShowMessage("Unable to open app details")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("safety_open_sentinel_permissions_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.border)
                ) {
                    Text("Review SENTINEL X Permissions")
                }
                HorizontalDivider(color = accents.borderSoft)
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            !AlertManager.hasNotificationPermission(context)
                        ) {
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            val sent = AlertManager.showAlert(
                                context,
                                "SENTINEL X",
                                "Security reminder: Review your device permissions and updates."
                            )
                            if (sent) {
                                ScanHistory.save(context, "Security alert", "Test notification delivered.")
                                refreshTick++
                                onShowMessage("Security alert sent")
                            } else {
                                onShowMessage("Notifications are disabled in settings")
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("safety_test_alert_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.shield.copy(alpha = 0.5f))
                ) {
                    Icon(
                        Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = accents.shield,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Test Security Alert", color = accents.shield)
                }
                OutlinedButton(
                    onClick = {
                        val shared = ReportExporter.shareReport(context)
                        if (!shared) {
                            onShowMessage("No share target available")
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("safety_share_report_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.note.copy(alpha = 0.5f))
                ) {
                    Icon(
                        Icons.Filled.Share,
                        contentDescription = null,
                        tint = accents.note,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Share Security Report", color = accents.note)
                }
            }
        }

        if (scanHistory.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RECENT SCAN HISTORY (${scanHistory.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = {
                        ScanHistory.clear(context)
                        refreshTick++
                        onShowMessage("Scan history cleared")
                    },
                    modifier = Modifier.testTag("safety_clear_scan_history_button")
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", style = MaterialTheme.typography.labelSmall)
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                scanHistory.take(6).forEach { rec ->
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, accents.borderSoft)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(rec.title, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    rec.time,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                rec.result,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(22.dp))

        Text(
            text = "VAULT DEFENSE CONTROLS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Master PIN row
                ControlRow(
                    icon = Icons.Filled.Pin,
                    accent = if (settings.hasPin) accents.shield else accents.warning,
                    title = "Master PIN Lock",
                    detail = if (settings.hasPin) {
                        "6-digit PBKDF2WithHmacSHA256 seal active"
                    } else {
                        "Not configured — tap to lock vault on launch"
                    },
                    trailing = {
                        TextButton(
                            onClick = {
                                if (settings.hasPin) onStartRemovePin() else onStartCreatePin()
                            },
                            modifier = Modifier.testTag("safety_pin_button")
                        ) {
                            Text(
                                text = if (settings.hasPin) "Remove" else "Enable",
                                color = if (settings.hasPin) accents.danger else accents.shield
                            )
                        }
                    }
                )

                HorizontalDivider(color = accents.borderSoft, modifier = Modifier.padding(vertical = 12.dp))

                // Biometric unlock switch
                ControlRow(
                    icon = Icons.Filled.Fingerprint,
                    accent = if (biometricAvailable && settings.biometricUnlockEnabled) {
                        accents.shield
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    title = "Biometric Unlock",
                    detail = if (biometricAvailable) {
                        "Use fingerprint or face to unlock alongside Master PIN."
                    } else {
                        biometricStatusLabel
                    },
                    trailing = {
                        Switch(
                            checked = biometricAvailable && settings.biometricUnlockEnabled,
                            enabled = biometricAvailable && settings.hasPin,
                            onCheckedChange = onToggleBiometricUnlock,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = accents.shield,
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("safety_biometric_switch")
                        )
                    }
                )

                HorizontalDivider(color = accents.borderSoft, modifier = Modifier.padding(vertical = 12.dp))

                // FLAG_SECURE switch
                ControlRow(
                    icon = Icons.Filled.ScreenshotMonitor,
                    accent = if (settings.screenCaptureBlocked) accents.shield else accents.warning,
                    title = "Block Screenshots (FLAG_SECURE)",
                    detail = "Off by default for preview visibility. Turn on for your phone to block screenshots (blanks streaming previews).",
                    trailing = {
                        Switch(
                            checked = settings.screenCaptureBlocked,
                            onCheckedChange = onToggleScreenCaptureBlocked,
                            colors = SwitchDefaults.colors(
                                checkedTrackColor = accents.shield,
                                checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier.testTag("safety_flag_secure_switch")
                        )
                    }
                )

                HorizontalDivider(color = accents.borderSoft, modifier = Modifier.padding(vertical = 12.dp))

                // Auto-lock timeout
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Lock,
                        contentDescription = null,
                        tint = accents.cyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("Auto-lock timeout", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AutoLockTimeout.entries.forEach { timeout ->
                        FilterChip(
                            selected = settings.autoLockTimeout == timeout,
                            onClick = { onSetAutoLockTimeout(timeout) },
                            label = { Text(timeout.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accents.cyanContainer,
                                selectedLabelColor = accents.cyan
                            )
                        )
                    }
                }

                HorizontalDivider(color = accents.borderSoft, modifier = Modifier.padding(vertical = 12.dp))

                // Clipboard clear timer
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Timer,
                        contentDescription = null,
                        tint = accents.note,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text("Clipboard auto-clear", style = MaterialTheme.typography.titleSmall)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(15, 30, 60).forEach { seconds ->
                        FilterChip(
                            selected = settings.clipboardClearSeconds == seconds,
                            onClick = { onSetClipboardClearSeconds(seconds) },
                            label = { Text("${seconds}s") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accents.noteContainer,
                                selectedLabelColor = accents.note
                            )
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // Key rotation & purge controls
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = { showRotateConfirm = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("safety_rotate_key_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.45f))
            ) {
                Icon(Icons.Filled.Autorenew, null, tint = accents.cyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Rotate AES-256-GCM Key", color = accents.cyan)
            }
            OutlinedButton(
                onClick = { showPurgeConfirm = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("safety_purge_vault_button"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, accents.danger.copy(alpha = 0.45f))
            ) {
                Icon(Icons.Filled.DeleteForever, null, tint = accents.danger, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Purge Vault Data", color = accents.danger)
            }
        }
    }

    if (showRotateConfirm) {
        AlertDialog(
            onDismissRequest = { showRotateConfirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Rotate master key?") },
            text = {
                Text(
                    "SentinelX will generate a new hardware-backed AES-256-GCM key in Android Keystore and re-encrypt your entire vault.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRotateConfirm = false
                        onRotateKey()
                    }
                ) {
                    Text("Rotate", color = accents.cyan)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRotateConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showPurgeConfirm) {
        AlertDialog(
            onDismissRequest = { showPurgeConfirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Purge entire vault?") },
            text = {
                Text(
                    "All encrypted secrets, link check history, checklist progress, and your Master PIN will be shredded permanently.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showPurgeConfirm = false
                        onPurgeVault()
                    }
                ) {
                    Text("Purge Vault", color = accents.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPurgeConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ControlRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    detail: String,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(accent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(19.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        trailing()
    }
}

@Composable
private fun DeviceStatRow(
    label: String,
    value: String,
    accent: Color = MaterialTheme.colorScheme.onBackground
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
            color = accent
        )
    }
}
