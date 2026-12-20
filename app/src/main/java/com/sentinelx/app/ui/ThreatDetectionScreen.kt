package com.sentinelx.app.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Phishing
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.FirewallDecision
import com.sentinelx.app.FirewallEvaluation
import com.sentinelx.app.FirewallRuleAction
import com.sentinelx.app.LinkVerdictLevel
import com.sentinelx.app.LocalFirewall
import com.sentinelx.app.NetworkAlertSeverity
import com.sentinelx.app.SentinelUiState
import com.sentinelx.app.ThreatIntelStatus
import com.sentinelx.app.ThreatReportBuilder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThreatDetectionScreen(
    state: SentinelUiState,
    onClose: () -> Unit,
    onUrlChange: (String) -> Unit,
    onAnalyzeUrl: (String) -> FirewallEvaluation,
    onCheckThreatIntel: (String) -> Unit,
    onQuickFirewallRule: (String, FirewallRuleAction) -> Boolean,
    onClearAlerts: () -> Unit,
    onPaste: () -> String?,
    onCopyText: (String, String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onClose)

    val context = LocalContext.current
    val accents = SentinelTheme.accents
    val timeFormat = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()) }

    var severityFilter by remember { mutableStateOf<NetworkAlertSeverity?>(null) }
    var showJsonPreview by remember { mutableStateOf(false) }

    val assessment = state.latestLinkAssessment
    val fwEval = state.latestNetworkFirewallEvaluation
    val intel = state.threatIntelResult
    val alerts = state.snapshot.networkAlerts
    val filteredAlerts = remember(alerts, severityFilter) {
        if (severityFilter == null) alerts else alerts.filter { it.severity == severityFilter }
    }

    val reportJson = remember(assessment, fwEval, intel) {
        assessment?.let { ThreatReportBuilder.buildJsonReport(it, fwEval, intel) }
    }

    val saveJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && reportJson != null) {
            val saved = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { stream ->
                    stream.write(reportJson.toByteArray(Charsets.UTF_8))
                }
                true
            }.getOrDefault(false)
            onShowMessage(if (saved) "Threat report JSON saved" else "Could not write report file")
        }
    }

    val highRiskChecks = state.snapshot.linkHistory.count { it.riskScore >= 45 }
    val cautionChecks = state.snapshot.linkHistory.count { it.riskScore in 1..44 }
    val recommendations = remember(state.snapshot.settings.firewallEnabled, state.snapshot.settings.hasPin, state.snapshot.networkAlerts.size, assessment) {
        buildList {
            if (!state.snapshot.settings.firewallEnabled) {
                add("Re-enable your local Firewall filter to enforce allowlist and blocklist rules.")
            }
            if (!state.snapshot.settings.hasPin) {
                add("Set a 6-digit Master PIN in Safety to protect your encrypted vault and logs.")
            }
            if (assessment != null && assessment.scheme == "http") {
                add("Avoid submitting passwords on unencrypted HTTP websites.")
            }
            if (assessment != null && assessment.flags.any { it.title.contains("Lookalike", true) || it.title.contains("subdomain", true) }) {
                add("Manually type the official domain name instead of clicking suspicious lookalike links.")
            }
            add("Never enter OTP, UPI PIN, CVV, or banking passwords from an unsolicited message link.")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 32.dp)
    ) {
        // Top Header with Back Action
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("threat_center_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back to dashboard",
                    tint = accents.shield
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Threat Detection Center",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Phishing heuristics · Domain analysis · Local alerts",
                    style = MaterialTheme.typography.labelSmall,
                    color = accents.shield
                )
            }
        }

        // Threat Overview KPI Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThreatKpiCard("CHECKS", "${state.snapshot.linkHistory.size}", accents.cyan, Modifier.weight(1f))
            ThreatKpiCard("HIGH RISK", "$highRiskChecks", accents.danger, Modifier.weight(1f))
            ThreatKpiCard("WARNINGS", "$cautionChecks", accents.warning, Modifier.weight(1f))
            ThreatKpiCard("ALERTS", "${alerts.size}", if (alerts.isEmpty()) accents.shield else accents.warning, Modifier.weight(1f))
        }

        Spacer(Modifier.height(10.dp))
        FlowRow(
            modifier = Modifier.padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusPill(
                text = if (state.snapshot.settings.firewallEnabled) "FIREWALL ON" else "FIREWALL PAUSED",
                accent = if (state.snapshot.settings.firewallEnabled) accents.shield else accents.warning,
                container = if (state.snapshot.settings.firewallEnabled) accents.shieldContainer else accents.warningContainer
            )
            StatusPill(
                text = "LIVE INTEL: UNAVAILABLE",
                accent = accents.warning,
                container = accents.warningContainer,
                icon = Icons.Filled.CloudOff
            )
        }

        Spacer(Modifier.height(14.dp))

        // Phishing Detection & Domain Analyzer
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, accents.border)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Phishing, null, tint = accents.shield, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Phishing & Domain Analyzer", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Detects misleading subdomains, lookalike typosquatting, URL shorteners, punycode, suspicious HTTP links, and malformed bypasses offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.linkInput,
                    onValueChange = onUrlChange,
                    label = { Text("Enter URL or domain to analyze") },
                    placeholder = { Text("e.g. https://paypal.com.verify-login.xyz") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onAnalyzeUrl(state.linkInput) }),
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("threat_url_input")
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onAnalyzeUrl(state.linkInput) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("threat_analyze_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.shield,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Filled.Radar, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Analyze URL")
                    }
                    OutlinedButton(
                        onClick = {
                            val pasted = onPaste()
                            if (!pasted.isNullOrBlank()) {
                                val trimmed = pasted.trim()
                                onUrlChange(trimmed)
                                onAnalyzeUrl(trimmed)
                            } else {
                                onShowMessage("Clipboard is empty")
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("threat_paste_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Paste URL", modifier = Modifier.size(18.dp))
                    }
                }

                assessment?.let { result ->
                    val riskColor = when (result.level) {
                        LinkVerdictLevel.HIGH_RISK -> accents.danger
                        LinkVerdictLevel.CAUTION -> accents.warning
                        LinkVerdictLevel.LOW_SIGNALS -> accents.cyan
                    }
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        color = riskColor.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, riskColor.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusPill(
                                    text = "PROTOCOL: ${result.scheme.ifBlank { "UNKNOWN" }.uppercase()}",
                                    accent = if (result.scheme == "https") accents.shield else accents.warning,
                                    container = if (result.scheme == "https") accents.shieldContainer else accents.warningContainer,
                                    icon = if (result.scheme == "https") Icons.Filled.Lock else Icons.Filled.LockOpen
                                )
                                fwEval?.let { fw ->
                                    val fwColor = when (fw.decision) {
                                        FirewallDecision.BLOCKED -> accents.danger
                                        FirewallDecision.ALLOWED -> accents.shield
                                        FirewallDecision.WARNED -> accents.warning
                                        FirewallDecision.BYPASSED -> accents.cyan
                                    }
                                    StatusPill(
                                        text = "FIREWALL: ${fw.decision.label.uppercase()}",
                                        accent = fwColor,
                                        container = fwColor.copy(alpha = 0.16f)
                                    )
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Host: ${result.host.ifBlank { "Invalid hostname" }}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = result.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = riskColor,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${result.riskScore}/100",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = riskColor
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { (result.riskScore / 100f).coerceIn(0.03f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(999.dp)),
                                color = riskColor,
                                trackColor = Color(0x551F382B)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Low risk signals NEVER guarantee a website is safe. Verify the domain independently before signing in.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (result.flags.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                result.flags.forEach { flag ->
                                    Surface(
                                        color = MaterialTheme.colorScheme.surface,
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, riskColor.copy(alpha = 0.25f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 3.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Icon(Icons.Filled.Warning, null, tint = riskColor, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(8.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(flag.title, style = MaterialTheme.typography.labelMedium, color = riskColor)
                                                Text(
                                                    flag.detail,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Text(
                                                text = "+${flag.weight}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                                color = riskColor
                                            )
                                        }
                                    }
                                }
                            }

                            if (LocalFirewall.isValidDomain(result.host)) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val added = onQuickFirewallRule(result.host, FirewallRuleAction.BLOCK)
                                            if (added) onAnalyzeUrl(state.linkInput)
                                            else onShowMessage("${result.host} already in blocklist")
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("threat_quick_block"),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, accents.danger.copy(alpha = 0.45f))
                                    ) {
                                        Icon(Icons.Filled.Block, null, tint = accents.danger, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Block Host", color = accents.danger)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val added = onQuickFirewallRule(result.host, FirewallRuleAction.ALLOW)
                                            if (added) onAnalyzeUrl(state.linkInput)
                                            else onShowMessage("${result.host} already in allowlist")
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("threat_quick_allow"),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, accents.shield.copy(alpha = 0.45f))
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, null, tint = accents.shield, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Allow Host", color = accents.shield)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Optional Live Threat Intelligence Panel
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.CloudOff, null, tint = accents.warning, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Live Threat Intelligence (Optional)", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Only sanitized scheme://hostname origins are ever passed to an optional reputation provider—never query strings, paths, or credentials. No API keys are embedded in this app.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = { onCheckThreatIntel(state.linkInput) },
                    enabled = !state.threatIntelLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("threat_check_intel_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.45f))
                ) {
                    if (state.threatIntelLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = accents.cyan)
                    } else {
                        Text("Check Live Intel Provider Status", color = accents.cyan)
                    }
                }
                intel?.let { result ->
                    Spacer(Modifier.height(10.dp))
                    val color = when (result.status) {
                        ThreatIntelStatus.MALICIOUS -> accents.danger
                        ThreatIntelStatus.SUSPICIOUS, ThreatIntelStatus.UNAVAILABLE -> accents.warning
                        ThreatIntelStatus.ERROR -> accents.danger
                        ThreatIntelStatus.NO_MATCH -> accents.cyan
                    }
                    Surface(
                        color = color.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, color.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(result.status.label, style = MaterialTheme.typography.labelLarge, color = color)
                            if (result.sanitizedTarget.isNotBlank()) {
                                Text(
                                    text = "Sanitized target: ${result.sanitizedTarget}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = result.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Downloadable JSON Security Report
        if (reportJson != null && assessment != null) {
            Spacer(Modifier.height(16.dp))
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, accents.borderSoft)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("JSON Security Report", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Contains scan date, hostname only, risk findings, and explicit limitations. Excludes passwords, query parameters, and private credentials.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val safeName = assessment.host.replace(Regex("""[^a-zA-Z0-9.-]"""), "_").ifBlank { "url" }
                                saveJsonLauncher.launch("sentinelx-report-$safeName.json")
                            },
                            modifier = Modifier.weight(1f).height(48.dp).testTag("threat_save_json_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accents.shield,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Filled.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Save JSON")
                        }
                        OutlinedButton(
                            onClick = {
                                val shared = ThreatReportBuilder.shareJsonReport(context, reportJson, assessment.host)
                                if (!shared) onShowMessage("No share target available")
                            },
                            modifier = Modifier.height(48.dp).testTag("threat_share_json_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share JSON report", modifier = Modifier.size(17.dp))
                        }
                        OutlinedButton(
                            onClick = { onCopyText("JSON threat report", reportJson) },
                            modifier = Modifier.height(48.dp).testTag("threat_copy_json_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = "Copy JSON report", modifier = Modifier.size(17.dp))
                        }
                    }
                    TextButton(
                        onClick = { showJsonPreview = !showJsonPreview },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(if (showJsonPreview) "Hide Preview" else "Preview JSON")
                        Icon(
                            if (showJsonPreview) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    AnimatedVisibility(visible = showJsonPreview) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, accents.borderSoft),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = reportJson,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = accents.shield,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Alert Center with Severity Filters
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "ALERT CENTER (${alerts.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (alerts.isNotEmpty()) {
                TextButton(
                    onClick = onClearAlerts,
                    modifier = Modifier.testTag("threat_clear_alerts_button")
                ) {
                    Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        FlowRow(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                null to "All",
                NetworkAlertSeverity.HIGH to "High",
                NetworkAlertSeverity.WARNING to "Warning",
                NetworkAlertSeverity.INFO to "Info"
            ).forEach { (sev, label) ->
                FilterChip(
                    selected = severityFilter == sev,
                    onClick = { severityFilter = sev },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = accents.shieldContainer,
                        selectedLabelColor = accents.shield
                    ),
                    modifier = Modifier.testTag("threat_alert_filter_${label.lowercase()}")
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        if (filteredAlerts.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, accents.borderSoft)
            ) {
                Text(
                    text = if (alerts.isEmpty()) "No local threat alerts recorded yet." else "No alerts match this severity filter.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filteredAlerts.take(25).forEach { alert ->
                    val accent = when (alert.severity) {
                        NetworkAlertSeverity.CRITICAL, NetworkAlertSeverity.HIGH -> accents.danger
                        NetworkAlertSeverity.WARNING, NetworkAlertSeverity.MEDIUM -> accents.warning
                        NetworkAlertSeverity.INFO -> accents.cyan
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f))
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "${alert.severity.label.uppercase()} · ${alert.title}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = timeFormat.format(Date(alert.timestampMillis)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (alert.host.isNotBlank()) {
                                Text(
                                    text = alert.host,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Text(
                                text = alert.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Security Recommendations & Honest Limits
        Text(
            text = "RECOMMENDATIONS",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recommendations.forEach { rec ->
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Filled.Shield, null, tint = accents.shield, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(rec, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    text = "Notice: SentinelX performs offline heuristic checks and local rule filtering only—it is not real-time antivirus and never scans other apps or private network traffic.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                )
            }
        }
    }
}

@Composable
private fun ThreatKpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(2.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold)
        }
    }
}
