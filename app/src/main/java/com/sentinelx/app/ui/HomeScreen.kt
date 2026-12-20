package com.sentinelx.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.AuditSeverity
import com.sentinelx.app.DEFAULT_SAFETY_ITEMS
import com.sentinelx.app.NetworkInspector
import com.sentinelx.app.ReportExporter
import com.sentinelx.app.SentinelTab
import com.sentinelx.app.SentinelUiState

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Timeline
import com.sentinelx.app.IncidentStatus
import com.sentinelx.app.SENTINEL_APP_VERSION
import com.sentinelx.app.SocEngine
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    state: SentinelUiState,
    onNavigate: (SentinelTab) -> Unit,
    onRunManualScan: () -> Unit,
    onOpenGenerator: () -> Unit,
    onOpenBankingGuide: () -> Unit,
    onOpenEmergencyGuide: () -> Unit,
    onOpenBackupSheet: () -> Unit,
    onOpenThreatCenter: () -> Unit,
    onOpenSocOps: (Int) -> Unit,
    onOpenDeviceProtection: (Int) -> Unit,
    onLockOrSetupPin: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val accents = SentinelTheme.accents
    val healthScore = state.auditReport.healthScore
    val totalSafety = DEFAULT_SAFETY_ITEMS.size
    val checkedSafety = state.safetyCheckedCount
    val hasPin = state.snapshot.settings.hasPin
    val firewallOn = state.snapshot.settings.firewallEnabled
    val networkStatus = remember { NetworkInspector.inspect(context) }
    val systemHealth = remember(state.snapshot) { SocEngine.inspectSystemHealth(context, state.snapshot) }
    val timeline = remember(state.snapshot) { SocEngine.buildTimeline(state.snapshot) }
    val openIncidentsCount = state.snapshot.incidents.count { it.status != IncidentStatus.RESOLVED }
    val unresolvedAlertsCount = state.snapshot.networkAlerts.count { !it.resolved }
    val totalChecks = state.snapshot.linkHistory.size +
        state.snapshot.settings.firewallTotalAllowed +
        state.snapshot.settings.firewallTotalBlocked +
        state.snapshot.settings.firewallTotalWarned
    val totalWarnings = unresolvedAlertsCount + state.snapshot.settings.firewallTotalWarned
    val dateFmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    val jsonReportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val report = SocEngine.buildSocJsonReport(state.snapshot, state.auditReport, systemHealth)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(report.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess { onShowMessage("SOC JSON report saved") }
                .onFailure { onShowMessage("Could not save JSON report") }
        }
    }

    val pdfReportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    SocEngine.writeSocPdfReport(out, state.snapshot, state.auditReport, systemHealth)
                }
            }.onSuccess { onShowMessage("Printable PDF report saved") }
                .onFailure { onShowMessage("Could not export PDF report") }
        }
    }

    val statusColor = when {
        healthScore >= 85 -> accents.shield
        healthScore >= 60 -> accents.warning
        else -> accents.danger
    }
    val statusHeadline = when {
        !hasPin -> "Add Master PIN"
        state.auditReport.reusedEntries.isNotEmpty() -> "Review reused keys"
        !firewallOn -> "Local filter paused"
        healthScore >= 85 -> "Shield Active"
        else -> "Attention Needed"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp)
    ) {
        SentinelHeader(
            subtitle = "Security Operations Center · v$SENTINEL_APP_VERSION",
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        text = "v$SENTINEL_APP_VERSION",
                        accent = accents.shield,
                        container = accents.shieldContainer
                    )
                    IconButton(
                        onClick = onLockOrSetupPin,
                        modifier = Modifier.testTag("home_lock_button")
                    ) {
                        Icon(
                            imageVector = if (hasPin) Icons.Filled.Lock else Icons.Filled.LockOpen,
                            contentDescription = if (hasPin) "Lock vault" else "Set Master PIN",
                            tint = if (hasPin) accents.shield else accents.warning
                        )
                    }
                }
            }
        )

        // Hero SOC Posture Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, accents.border),
            color = MaterialTheme.colorScheme.surface
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(id = R.drawable.img_sentinel_hero_1797761126615),
                    contentDescription = "SentinelX geometric obsidian shield backdrop",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(24.dp))
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(
                                    Color(0xF2000000),
                                    Color(0xCC040706),
                                    Color(0x66040706)
                                )
                            )
                        )
                )
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(
                            text = if (firewallOn) "LOCAL FILTER ON" else "FILTER PAUSED",
                            accent = if (firewallOn) accents.shield else accents.warning,
                            container = Color(0xCC05120C),
                            icon = Icons.Filled.VerifiedUser
                        )
                        StatusPill(
                            text = "AES-256-GCM",
                            accent = accents.cyan,
                            container = Color(0xCC05131B)
                        )
                    }

                    Spacer(Modifier.height(16.dp))
                    Text(
                        text = "SOC POSTURE SCORE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "$healthScore",
                            style = MaterialTheme.typography.displaySmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "/100",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 5.dp, start = 2.dp)
                        )
                    }
                    Text(
                        text = statusHeadline,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Offline toolkit — no real-time antivirus or hidden traffic interception.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { (healthScore / 100f).coerceIn(0.05f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = statusColor,
                        trackColor = Color(0x661F382B)
                    )
                    Spacer(Modifier.height(14.dp))
                    Button(
                        onClick = onRunManualScan,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("soc_manual_scan_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.shield,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Run Manual Security Scan", style = MaterialTheme.typography.labelLarge)
                    }
                    state.lastManualScanSummary?.let { summary ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = accents.shield
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // 4 Live SOC v2.0 KPI Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SocMetricTile("CHECKS", "$totalChecks", accents.cyan, Modifier.weight(1f)) {
                onOpenSocOps(1)
            }
            SocMetricTile(
                "BLOCKED",
                "${state.snapshot.settings.firewallTotalBlocked}",
                if (state.snapshot.settings.firewallTotalBlocked > 0) accents.danger else accents.shield,
                Modifier.weight(1f)
            ) {
                onNavigate(SentinelTab.FIREWALL)
            }
            SocMetricTile(
                "WARNINGS",
                "$totalWarnings",
                if (totalWarnings > 0) accents.warning else accents.shield,
                Modifier.weight(1f)
            ) {
                onOpenSocOps(2)
            }
            SocMetricTile(
                "INCIDENTS",
                "$openIncidentsCount",
                if (openIncidentsCount > 0) accents.danger else accents.shield,
                Modifier.weight(1f)
            ) {
                onOpenSocOps(0)
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "MODULE HEALTH INDICATORS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SocModuleDot("FW", firewallOn, if (firewallOn) accents.shield else accents.warning, Modifier.weight(1f)) {
                onNavigate(SentinelTab.FIREWALL)
            }
            SocModuleDot("NET", networkStatus.isConnected, if (networkStatus.isConnected) accents.shield else accents.warning, Modifier.weight(1f)) {
                onNavigate(SentinelTab.NETWORK)
            }
            SocModuleDot("VAULT", hasPin, if (hasPin) accents.shield else accents.warning, Modifier.weight(1f)) {
                onNavigate(SentinelTab.VAULT)
            }
            SocModuleDot("INC", openIncidentsCount == 0, if (openIncidentsCount == 0) accents.shield else accents.danger, Modifier.weight(1f)) {
                onOpenSocOps(0)
            }
            SocModuleDot("SYS", systemHealth.storageHealthy, if (systemHealth.storageHealthy) accents.cyan else accents.warning, Modifier.weight(1f)) {
                onOpenSocOps(3)
            }
        }

        // Recent Security Events (Unified Timeline)
        if (timeline.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "RECENT SECURITY EVENTS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    onClick = { onOpenSocOps(1) },
                    color = Color.Transparent,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "View All",
                        style = MaterialTheme.typography.labelSmall,
                        color = accents.shield,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                timeline.take(3).forEach { ev ->
                    val evColor = socSeverityColor(ev.severity)
                    Surface(
                        onClick = { onOpenSocOps(1) },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accents.borderSoft)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Timeline, null, tint = evColor, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    ev.hostOrTarget.ifBlank { ev.detail },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                            Text(
                                dateFmt.format(Date(ev.timestampMillis)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Alert Center Digest
        if (state.auditReport.findings.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = "ALERT CENTER (${state.auditReport.findings.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.auditReport.findings.take(3).forEach { finding ->
                    val color = when (finding.severity) {
                        AuditSeverity.CRITICAL -> accents.danger
                        AuditSeverity.WARNING -> accents.warning
                        AuditSeverity.INFO -> accents.cyan
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Warning, null, tint = color, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(finding.title, style = MaterialTheme.typography.titleSmall, color = color)
                                Text(
                                    finding.detail,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            text = "SECURITY MODULES",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
        )
        Spacer(Modifier.height(6.dp))

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SentinelActionTile(
                title = "Backup & Recovery Center (v$SENTINEL_APP_VERSION)",
                detail = "AES-256-GCM encrypted backup, firewall & incident exports, preview & history.",
                icon = Icons.Filled.Backup,
                accent = accents.shield,
                accentContainer = accents.shieldContainer,
                badge = "v$SENTINEL_APP_VERSION",
                testTag = "soc_tile_backup_center",
                onClick = onOpenBackupSheet
            )
            SentinelActionTile(
                title = "Mobile Device Protection",
                detail = "Android status, BiometricPrompt check, permissions, privacy & PDF reports.",
                icon = Icons.Filled.PhoneAndroid,
                accent = accents.cyan,
                accentContainer = accents.cyanContainer,
                testTag = "soc_tile_device_protection",
                onClick = { onOpenDeviceProtection(0) }
            )
            SentinelActionTile(
                title = "SOC Operations Center",
                detail = "Incident manager, unified event timeline, alerts, and runtime health.",
                icon = Icons.Filled.Timeline,
                accent = accents.shield,
                accentContainer = accents.shieldContainer,
                badge = if (openIncidentsCount > 0) "$openIncidentsCount open" else null,
                testTag = "soc_tile_ops_center",
                onClick = { onOpenSocOps(0) }
            )
            SentinelActionTile(
                title = "Threat Detection Center",
                detail = "Lookalike & subdomain phishing detection, JSON reports, and alerts.",
                icon = Icons.Filled.Radar,
                accent = accents.danger,
                accentContainer = accents.dangerContainer,
                badge = if (unresolvedAlertsCount > 0) "$unresolvedAlertsCount alerts" else null,
                testTag = "soc_tile_threat_center",
                onClick = onOpenThreatCenter
            )
            SentinelActionTile(
                title = "Firewall Center (Local Filter)",
                detail = "Allowlist, blocklist, pre-navigation URL filter, and event history.",
                icon = Icons.Filled.Policy,
                accent = accents.shield,
                accentContainer = accents.shieldContainer,
                badge = if (firewallOn) "ON" else "OFF",
                testTag = "soc_tile_firewall",
                onClick = { onNavigate(SentinelTab.FIREWALL) }
            )
            SentinelActionTile(
                title = "Network Security & HTTPS",
                detail = "Live connection status, phishing URL detector, and Wi-Fi checklist.",
                icon = Icons.Filled.Wifi,
                accent = accents.cyan,
                accentContainer = accents.cyanContainer,
                testTag = "soc_tile_network",
                onClick = { onNavigate(SentinelTab.NETWORK) }
            )
            SentinelActionTile(
                title = "Privacy Vault & Notes",
                detail = "AES-256-GCM encrypted notes, logins, and API keys stored locally.",
                icon = Icons.Filled.Lock,
                accent = accents.shield,
                accentContainer = accents.shieldContainer,
                badge = if (state.snapshot.entries.isNotEmpty()) "${state.snapshot.entries.size} saved" else null,
                testTag = "soc_tile_vault",
                onClick = { onNavigate(SentinelTab.VAULT) }
            )
            SentinelActionTile(
                title = "Password Strength & Generator",
                detail = "In-memory strength checker and CSPRNG password/passphrase generator.",
                icon = Icons.Filled.AutoAwesome,
                accent = accents.note,
                accentContainer = accents.noteContainer,
                testTag = "soc_tile_generator",
                onClick = onOpenGenerator
            )
            SentinelActionTile(
                title = "Device Security & 2FA",
                detail = "Checklists, OS patch status, permissions guide, and alert tests.",
                icon = Icons.Filled.PhoneAndroid,
                accent = accents.cyan,
                accentContainer = accents.cyanContainer,
                badge = "$checkedSafety/$totalSafety",
                testTag = "soc_tile_safety",
                onClick = { onNavigate(SentinelTab.SAFETY) }
            )
            SentinelActionTile(
                title = "Banking & UPI Safety",
                detail = "Zero-OTP, collect-request, and public Wi-Fi fraud prevention guide.",
                icon = Icons.Filled.AccountBalance,
                accent = accents.warning,
                accentContainer = accents.warningContainer,
                testTag = "soc_tile_banking",
                onClick = onOpenBankingGuide
            )
            SentinelActionTile(
                title = "Emergency Instructions",
                detail = "Step-by-step response for fraud, phishing clicks, or lost phones.",
                icon = Icons.Filled.Emergency,
                accent = accents.danger,
                accentContainer = accents.dangerContainer,
                testTag = "soc_tile_emergency",
                onClick = onOpenEmergencyGuide
            )
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { jsonReportLauncher.launch("sentinelx-soc-report-v2.json") },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("soc_export_json_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.45f))
            ) {
                Icon(Icons.Filled.Description, null, tint = accents.cyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("JSON", color = accents.cyan, maxLines = 1)
            }
            OutlinedButton(
                onClick = { pdfReportLauncher.launch("sentinelx-soc-report-v2.pdf") },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("soc_export_pdf_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accents.shield.copy(alpha = 0.45f))
            ) {
                Icon(Icons.Filled.PictureAsPdf, null, tint = accents.shield, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("PDF", color = accents.shield, maxLines = 1)
            }
            OutlinedButton(
                onClick = onOpenBackupSheet,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("soc_backup_restore_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, accents.border)
            ) {
                Icon(Icons.Filled.Backup, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Backup", maxLines = 1)
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(
            onClick = {
                val shared = ReportExporter.shareReport(context)
                if (!shared) onShowMessage("No share target available")
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(48.dp)
                .testTag("soc_export_report_button"),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Icon(Icons.Filled.Share, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("Share Quick Scan Log")
        }

        Spacer(Modifier.height(16.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Filled.Shield,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Key ID ${state.snapshot.keyFingerprint.ifBlank { "local" }} · Never stores OTP, UPI PIN, or CVV",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
            )
        }
    }
}

@Composable
private fun SocMetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, SentinelTheme.accents.borderSoft)
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(3.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                color = accent,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SocModuleDot(
    label: String,
    healthy: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = accent, fontWeight = FontWeight.Bold)
            Text(
                if (healthy) "OK" else "WARN",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
