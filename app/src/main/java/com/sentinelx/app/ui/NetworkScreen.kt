package com.sentinelx.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.ConnectionType
import com.sentinelx.app.DEFAULT_WIFI_CHECKLIST
import com.sentinelx.app.DnsProviderPreset
import com.sentinelx.app.FirewallDecision
import com.sentinelx.app.FirewallEvaluation
import com.sentinelx.app.FirewallRuleAction
import com.sentinelx.app.LinkVerdictLevel
import com.sentinelx.app.LocalFirewall
import com.sentinelx.app.NetworkInspector
import com.sentinelx.app.NetworkStatus
import com.sentinelx.app.SentinelUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NetworkScreen(
    state: SentinelUiState,
    onLinkInputChange: (String) -> Unit,
    onInspectLink: (String) -> FirewallEvaluation,
    onRecordNetworkCheck: (NetworkStatus) -> Unit,
    onSaveDnsPreference: (DnsProviderPreset, String) -> String?,
    onCopyDnsHostname: (String) -> Unit,
    onClearNetworkAlerts: () -> Unit,
    onQuickAddFirewallRule: (String, FirewallRuleAction) -> Boolean,
    onPaste: () -> String?,
    onClearLinkHistory: () -> Unit,
    onToggleWifiItem: (String) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val accents = SentinelTheme.accents
    val settings = state.snapshot.settings
    var refreshTick by remember { mutableIntStateOf(0) }
    val networkStatus = remember(refreshTick) { NetworkInspector.inspect(context) }
    val timeFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    var pendingHttpWarning by remember { mutableStateOf<Pair<String, String>?>(null) }

    val connIcon = when (networkStatus.connectionType) {
        ConnectionType.WIFI -> Icons.Filled.Wifi
        ConnectionType.CELLULAR -> Icons.Filled.SignalCellularAlt
        ConnectionType.ETHERNET -> Icons.Filled.Router
        ConnectionType.OTHER -> Icons.Filled.Wifi
        ConnectionType.OFFLINE -> Icons.Filled.WifiOff
    }
    val connAccent = when {
        !networkStatus.isConnected -> accents.warning
        networkStatus.isVpnTransportActive -> accents.shield
        networkStatus.connectionType == ConnectionType.WIFI -> accents.cyan
        else -> accents.shield
    }

    val lessons = remember {
        listOf(
            "Public Wi-Fi & Evil Twins" to
                "Attackers can create fake hotspots with familiar café or airport names. Turn off auto-join and avoid logging into banking apps over open networks.",
            "What HTTPS Actually Guarantees" to
                "HTTPS encrypts data in transit between your phone and a site—it does NOT prove the site itself is trustworthy. Phishing pages often use valid HTTPS certificates.",
            "Router & Guest Network Isolation" to
                "Use WPA3 or WPA2-AES, replace the factory router admin password, update firmware regularly, and put visitors or smart-home devices on a separate guest network."
        )
    }
    var expandedLesson by remember { mutableStateOf<Int?>(0) }

    fun launchBrowser(url: String) {
        val lower = url.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) {
            onShowMessage("Blocked unsafe link scheme")
            return
        }
        val opened = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!opened) onShowMessage("No browser available to open $url")
    }

    fun handleOpenWithSecurityChecks(raw: String) {
        val eval = onInspectLink(raw)
        if (eval.decision == FirewallDecision.BLOCKED || eval.isMalformedOrUnsafeScheme) {
            onShowMessage("Blocked: ${eval.reason}")
            return
        }
        val normalized = eval.normalizedUrl ?: return
        if (normalized.lowercase().startsWith("http://")) {
            pendingHttpWarning = normalized to eval.host
            return
        }
        val safeUrl = LocalFirewall.safeNavigationUrl(eval)
        if (safeUrl != null) {
            launchBrowser(safeUrl)
        } else {
            onShowMessage("Review warnings before opening ${eval.host}")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp)
    ) {
        SentinelHeader(subtitle = "Network Security Center")

        // Real ConnectivityManager Connection Status Dashboard
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, connAccent.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(connIcon, contentDescription = null, tint = connAccent, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = if (networkStatus.isConnected) "Online · ${networkStatus.connectionType.label}" else "Offline",
                                style = MaterialTheme.typography.titleLarge,
                                color = connAccent
                            )
                            Text(
                                text = if (networkStatus.isValidated) {
                                    "Internet validated by Android"
                                } else if (networkStatus.isConnected) {
                                    "Connected · limited internet"
                                } else {
                                    "No active network transport"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            refreshTick++
                            val latestStatus = NetworkInspector.inspect(context)
                            onRecordNetworkCheck(latestStatus)
                        },
                        modifier = Modifier.testTag("network_refresh_button")
                    ) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Refresh network status", tint = connAccent)
                    }
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(
                        text = if (networkStatus.isVpnTransportActive) "VPN ACTIVE" else "NO VPN",
                        accent = if (networkStatus.isVpnTransportActive) accents.shield else accents.warning,
                        container = if (networkStatus.isVpnTransportActive) accents.shieldContainer else accents.warningContainer
                    )
                    StatusPill(
                        text = if (networkStatus.isMetered) "METERED" else "UNMETERED",
                        accent = accents.cyan,
                        container = accents.cyanContainer
                    )
                    StatusPill(
                        text = "WI-FI ${state.wifiCheckedCount}/${DEFAULT_WIFI_CHECKLIST.size}",
                        accent = if (state.wifiCheckedCount == DEFAULT_WIFI_CHECKLIST.size) accents.shield else accents.cyan,
                        container = if (state.wifiCheckedCount == DEFAULT_WIFI_CHECKLIST.size) accents.shieldContainer else accents.cyanContainer
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = networkStatus.advisory,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = buildString {
                        append("Last check: ")
                        append(
                            if (settings.lastNetworkCheckMillis > 0L) {
                                timeFormat.format(Date(settings.lastNetworkCheckMillis))
                            } else {
                                "Not checked yet"
                            }
                        )
                        append(" · No packet inspection or real-time monitoring")
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                )
            }
        }

        Spacer(Modifier.height(16.dp))

        // HTTPS Security & Firewall-Integrated Connection Safety Checker
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("HTTPS & Connection Safety", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Checks URL schemes (HTTP vs HTTPS), hostnames, suspicious patterns, and your SENTINEL X Firewall allowlist/blocklist.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.linkInput,
                    onValueChange = onLinkInputChange,
                    label = { Text("Website URL") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onInspectLink(state.linkInput) }),
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("network_url_input")
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onInspectLink(state.linkInput) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("network_verify_url_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.shield,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Filled.Shield, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check")
                    }
                    OutlinedButton(
                        onClick = { handleOpenWithSecurityChecks(state.linkInput) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("network_open_url_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.5f))
                    ) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, tint = accents.cyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Open", color = accents.cyan)
                    }
                    OutlinedButton(
                        onClick = {
                            val pasted = onPaste()
                            if (!pasted.isNullOrBlank()) {
                                val trimmed = pasted.trim()
                                onLinkInputChange(trimmed)
                                onInspectLink(trimmed)
                            } else {
                                onShowMessage("Clipboard is empty")
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("network_paste_url_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Paste URL", modifier = Modifier.size(18.dp))
                    }
                }

                val assessment = state.latestLinkAssessment
                val fwEval = state.latestNetworkFirewallEvaluation
                if (assessment != null || fwEval != null) {
                    val trimmedInput = state.linkInput.trim().lowercase()
                    val isExplicitHttp = trimmedInput.startsWith("http://")
                    val isUnsafeScheme = fwEval?.isMalformedOrUnsafeScheme == true
                    val isHttps = !isUnsafeScheme && !isExplicitHttp && (
                        trimmedInput.startsWith("https://") ||
                            assessment?.scheme.equals("https", ignoreCase = true)
                        )
                    val hostDisplay = fwEval?.host?.ifBlank { assessment?.host.orEmpty() }
                        ?: assessment?.host.orEmpty()

                    val verdictColor = when {
                        fwEval?.decision == FirewallDecision.BLOCKED || assessment?.level == LinkVerdictLevel.HIGH_RISK -> accents.danger
                        isExplicitHttp || fwEval?.decision == FirewallDecision.WARNED || assessment?.level == LinkVerdictLevel.CAUTION -> accents.warning
                        else -> accents.shield
                    }

                    Spacer(Modifier.height(12.dp))
                    Surface(
                        color = verdictColor.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, verdictColor.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                StatusPill(
                                    text = when {
                                        isUnsafeScheme -> "UNSAFE SCHEME"
                                        isExplicitHttp -> "HTTP · INSECURE"
                                        isHttps -> "HTTPS"
                                        else -> "CHECK SCHEME"
                                    },
                                    accent = if (isHttps) accents.shield else if (isUnsafeScheme) accents.danger else accents.warning,
                                    container = if (isHttps) accents.shieldContainer else if (isUnsafeScheme) accents.dangerContainer else accents.warningContainer,
                                    icon = if (isHttps) Icons.Filled.Lock else Icons.Filled.LockOpen
                                )
                                fwEval?.let { eval ->
                                    val fwColor = when (eval.decision) {
                                        FirewallDecision.BLOCKED -> accents.danger
                                        FirewallDecision.ALLOWED -> accents.shield
                                        FirewallDecision.WARNED -> accents.warning
                                        FirewallDecision.BYPASSED -> accents.cyan
                                    }
                                    StatusPill(
                                        text = "FIREWALL: ${eval.decision.label.uppercase()}",
                                        accent = fwColor,
                                        container = fwColor.copy(alpha = 0.16f)
                                    )
                                }
                            }
                            if (hostDisplay.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "Host: $hostDisplay",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            fwEval?.let { eval ->
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = eval.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = verdictColor
                                )
                            }
                            assessment?.reasons?.take(3)?.forEach { reason ->
                                Text(
                                    text = "• $reason",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 3.dp)
                                )
                            }

                            if (!isUnsafeScheme && LocalFirewall.isValidDomain(hostDisplay)) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            val added = onQuickAddFirewallRule(hostDisplay, FirewallRuleAction.BLOCK)
                                            if (added) onInspectLink(state.linkInput)
                                            else onShowMessage("$hostDisplay already in blocklist")
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("network_quick_block_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, accents.danger.copy(alpha = 0.45f))
                                    ) {
                                        Icon(Icons.Filled.Block, null, tint = accents.danger, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Block", color = accents.danger)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val added = onQuickAddFirewallRule(hostDisplay, FirewallRuleAction.ALLOW)
                                            if (added) onInspectLink(state.linkInput)
                                            else onShowMessage("$hostDisplay already in allowlist")
                                        },
                                        modifier = Modifier.weight(1f).height(48.dp).testTag("network_quick_allow_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, accents.shield.copy(alpha = 0.45f))
                                    ) {
                                        Icon(Icons.Filled.CheckCircle, null, tint = accents.shield, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Allow", color = accents.shield)
                                    }
                                }
                            }
                        }
                    }
                }

                if (state.snapshot.linkHistory.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Recent URL checks (${state.snapshot.linkHistory.size})",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TextButton(onClick = onClearLinkHistory) {
                            Text("Clear", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    state.snapshot.linkHistory.take(4).forEach { rec ->
                        Text(
                            "${rec.host} · ${rec.riskScore}/100 (${if (rec.risky) "Caution" else "No flags"})",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = if (rec.risky) accents.warning else accents.shield,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // DNS Security Guide
        DnsSecurityGuideCard(
            selectedProviderId = settings.preferredDnsProvider,
            savedCustomHostname = settings.customDnsHostname,
            onSaveDnsPreference = onSaveDnsPreference,
            onCopyHostname = onCopyDnsHostname,
            onOpenDnsSettings = {
                val opened = NetworkInspector.openPrivateDnsSettings(context)
                if (!opened) onShowMessage("Could not open Android network settings")
            }
        )

        Spacer(Modifier.height(18.dp))

        // Persisted Wi-Fi Security Checklist (6 items)
        val wifiChecked = state.wifiCheckedCount
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "WI-FI SECURITY CHECKLIST",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "$wifiChecked/${DEFAULT_WIFI_CHECKLIST.size}",
                style = MaterialTheme.typography.labelSmall,
                color = if (wifiChecked == DEFAULT_WIFI_CHECKLIST.size) accents.shield else accents.cyan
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
                DEFAULT_WIFI_CHECKLIST.forEachIndexed { idx, item ->
                    val checked = item.id in settings.checkedWifiIds
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleWifiItem(item.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("network_wifi_${item.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggleWifiItem(item.id) },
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
                    if (idx < DEFAULT_WIFI_CHECKLIST.lastIndex) {
                        HorizontalDivider(color = accents.borderSoft, modifier = Modifier.padding(start = 52.dp))
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // Network Alert Center
        NetworkAlertCenterSection(
            alerts = state.snapshot.networkAlerts,
            onClearAlerts = onClearNetworkAlerts
        )

        Spacer(Modifier.height(18.dp))

        // Network Safety Education Cards
        Text(
            text = "NETWORK SAFETY EDUCATION",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            lessons.forEachIndexed { idx, (title, body) ->
                val open = expandedLesson == idx
                Surface(
                    onClick = { expandedLesson = if (open) null else idx },
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, accents.borderSoft)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleSmall,
                                color = accents.cyan,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                contentDescription = if (open) "Collapse" else "Expand",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AnimatedVisibility(visible = open) {
                            Column {
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    body,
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

    pendingHttpWarning?.let { (url, host) ->
        InsecureHttpWarningDialog(
            url = url,
            host = host,
            onDismiss = { pendingHttpWarning = null },
            onTryHttps = { httpsUrl ->
                onLinkInputChange(httpsUrl)
                onInspectLink(httpsUrl)
                launchBrowser(httpsUrl)
            },
            onOpenAnyway = { rawHttp -> launchBrowser(rawHttp) }
        )
    }
}
