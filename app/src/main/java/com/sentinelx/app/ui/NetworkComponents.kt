package com.sentinelx.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.DnsProviderPreset
import com.sentinelx.app.NetworkAlert
import com.sentinelx.app.NetworkAlertSeverity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DnsSecurityGuideCard(
    selectedProviderId: String,
    savedCustomHostname: String,
    onSaveDnsPreference: (DnsProviderPreset, String) -> String?,
    onCopyHostname: (String) -> Unit,
    onOpenDnsSettings: () -> Unit
) {
    val accents = SentinelTheme.accents
    val savedPreset = remember(selectedProviderId) { DnsProviderPreset.fromId(selectedProviderId) }
    var activePreset by remember(selectedProviderId) { mutableStateOf(savedPreset) }
    var customHost by remember(savedCustomHostname) { mutableStateOf(savedCustomHostname) }
    var customError by remember { mutableStateOf<String?>(null) }

    val effectiveHostname = when (activePreset) {
        DnsProviderPreset.CUSTOM -> customHost.trim()
        DnsProviderPreset.ISP_DEFAULT -> ""
        else -> activePreset.hostname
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Dns, contentDescription = null, tint = accents.cyan, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("DNS Security Guide", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Encrypted DNS (DNS-over-TLS) helps stop local Wi-Fi operators from snooping or tampering with domain lookups. SentinelX never inspects DNS packets.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))

            // Preferred DNS Provider Selector (persisted locally)
            Text(
                text = "PREFERRED DNS PROVIDER",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                DnsProviderPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = activePreset == preset,
                        onClick = {
                            activePreset = preset
                            customError = null
                            if (preset != DnsProviderPreset.CUSTOM) {
                                onSaveDnsPreference(preset, "")
                            }
                        },
                        label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.shieldContainer,
                            selectedLabelColor = accents.shield
                        ),
                        modifier = Modifier.testTag("network_dns_preset_${preset.name.lowercase()}")
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = activePreset.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (activePreset == DnsProviderPreset.CUSTOM) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = customHost,
                    onValueChange = {
                        customHost = it
                        customError = null
                    },
                    label = { Text("Custom Private DNS hostname") },
                    placeholder = { Text("dns.example.com") },
                    singleLine = true,
                    isError = customError != null,
                    supportingText = customError?.let { msg -> { Text(msg, color = accents.danger) } },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("network_dns_custom_input")
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        customError = onSaveDnsPreference(DnsProviderPreset.CUSTOM, customHost)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("network_dns_save_custom"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accents.shield,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Text("Save Custom DNS Provider")
                }
            } else if (effectiveHostname.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = accents.shieldContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.shield.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = effectiveHostname,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = accents.shield,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = "Android Private DNS Setup",
                style = MaterialTheme.typography.labelMedium,
                color = accents.cyan,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "1. Open Settings → Network & internet → Private DNS.\n" +
                    "2. Select Private DNS provider hostname.\n" +
                    "3. Paste your chosen hostname above and tap Save.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (effectiveHostname.isNotBlank()) {
                    OutlinedButton(
                        onClick = { onCopyHostname(effectiveHostname) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("network_dns_copy_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accents.shield.copy(alpha = 0.45f))
                    ) {
                        Icon(Icons.Filled.ContentCopy, null, tint = accents.shield, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy Host", color = accents.shield)
                    }
                }
                OutlinedButton(
                    onClick = onOpenDnsSettings,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("network_dns_settings_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.45f))
                ) {
                    Icon(Icons.Filled.Settings, null, tint = accents.cyan, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Settings", color = accents.cyan)
                }
            }
        }
    }
}

@Composable
fun NetworkAlertCenterSection(
    alerts: List<NetworkAlert>,
    onClearAlerts: () -> Unit
) {
    val accents = SentinelTheme.accents
    val timeFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "NETWORK ALERT CENTER (${alerts.size})",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (alerts.isNotEmpty()) {
            TextButton(
                onClick = onClearAlerts,
                modifier = Modifier.testTag("network_clear_alerts_button")
            ) {
                Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Clear", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    if (alerts.isEmpty()) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Text(
                text = "No network warnings recorded yet. Insecure HTTP links, suspicious domains, and Wi-Fi reminders will appear here.",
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
            alerts.take(20).forEach { alert ->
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
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.titleSmall,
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
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = alert.host,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(2.dp))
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
}

@Composable
fun InsecureHttpWarningDialog(
    url: String,
    host: String,
    onDismiss: () -> Unit,
    onTryHttps: (String) -> Unit,
    onOpenAnyway: (String) -> Unit
) {
    val accents = SentinelTheme.accents
    val httpsUrl = remember(url) {
        if (url.lowercase().startsWith("http://")) "https://" + url.substring(7) else url
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Filled.Warning,
                contentDescription = "Insecure HTTP warning",
                tint = accents.warning,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "Insecure HTTP Link",
                color = accents.warning,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = accents.warningContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.warning.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = host.ifBlank { url },
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = accents.warning,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
                Text(
                    text = "This URL uses unencrypted HTTP instead of HTTPS. Anyone on the same Wi-Fi network could read or alter data sent to this page. Do not enter passwords or banking details.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onDismiss()
                    onTryHttps(httpsUrl)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accents.shield,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("network_http_upgrade_https")
            ) {
                Icon(Icons.Filled.Lock, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Use HTTPS")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onOpenAnyway(url)
                    }
                ) {
                    Text("Open HTTP", color = accents.warning)
                }
                TextButton(onClick = onDismiss) {
                    Text("Cancel")
                }
            }
        }
    )
}
