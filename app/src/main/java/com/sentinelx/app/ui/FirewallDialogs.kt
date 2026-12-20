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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.FirewallEvaluation
import com.sentinelx.app.FirewallRule
import com.sentinelx.app.FirewallRuleAction

@Composable
fun EditFirewallRuleDialog(
    rule: FirewallRule,
    onDismiss: () -> Unit,
    onSave: (domain: String, action: FirewallRuleAction, enabled: Boolean, note: String) -> String?
) {
    val accents = SentinelTheme.accents
    var domain by remember(rule.id) { mutableStateOf(rule.domain) }
    var action by remember(rule.id) { mutableStateOf(rule.action) }
    var enabled by remember(rule.id) { mutableStateOf(rule.enabled) }
    var note by remember(rule.id) { mutableStateOf(rule.note) }
    var errorText by remember(rule.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Filled.Edit,
                contentDescription = null,
                tint = accents.shield
            )
        },
        title = { Text("Edit Firewall Rule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = action == FirewallRuleAction.BLOCK,
                        onClick = {
                            action = FirewallRuleAction.BLOCK
                            errorText = null
                        },
                        label = { Text("Block") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.dangerContainer,
                            selectedLabelColor = accents.danger
                        ),
                        modifier = Modifier.testTag("firewall_edit_action_block")
                    )
                    FilterChip(
                        selected = action == FirewallRuleAction.ALLOW,
                        onClick = {
                            action = FirewallRuleAction.ALLOW
                            errorText = null
                        },
                        label = { Text("Allow") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.shieldContainer,
                            selectedLabelColor = accents.shield
                        ),
                        modifier = Modifier.testTag("firewall_edit_action_allow")
                    )
                }
                OutlinedTextField(
                    value = domain,
                    onValueChange = {
                        domain = it
                        errorText = null
                    },
                    label = { Text("Domain") },
                    singleLine = true,
                    isError = errorText != null,
                    supportingText = errorText?.let { msg -> { Text(msg, color = accents.danger) } },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("firewall_edit_domain_input")
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Reason / note (optional)") },
                    singleLine = true,
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("firewall_edit_note_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Rule enabled", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = enabled,
                        onCheckedChange = { enabled = it },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = if (action == FirewallRuleAction.BLOCK) accents.danger else accents.shield,
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("firewall_edit_enabled_switch")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val error = onSave(domain, action, enabled, note)
                    if (error == null) onDismiss() else errorText = error
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accents.shield,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("firewall_edit_save_button")
            ) {
                Text("Save Rule")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
fun BlockedDomainWarningDialog(
    evaluation: FirewallEvaluation,
    onDismiss: () -> Unit,
    onEditRule: ((FirewallRule) -> Unit)? = null
) {
    val accents = SentinelTheme.accents
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Filled.Block,
                contentDescription = "Blocked domain warning",
                tint = accents.danger,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "Navigation Blocked",
                color = accents.danger,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = accents.dangerContainer,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.danger.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = evaluation.host.ifBlank { "Invalid URL" },
                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                        color = accents.danger,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
                Text(
                    text = evaluation.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "SentinelX stopped this in-app link request before opening any browser. No traffic was fetched or inspected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accents.danger,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("firewall_blocked_dialog_close")
            ) {
                Text("Keep Blocked")
            }
        },
        dismissButton = {
            val matched = evaluation.matchedRule
            if (matched != null && onEditRule != null) {
                TextButton(
                    onClick = {
                        onDismiss()
                        onEditRule(matched)
                    },
                    modifier = Modifier.testTag("firewall_blocked_dialog_edit")
                ) {
                    Text("Edit Rule")
                }
            }
        }
    )
}

@Composable
fun ClearFirewallHistoryDialog(
    eventCount: Int,
    onDismiss: () -> Unit,
    onClearHistoryOnly: () -> Unit,
    onClearAndResetCounters: () -> Unit
) {
    val accents = SentinelTheme.accents
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        icon = {
            Icon(
                imageVector = Icons.Filled.DeleteSweep,
                contentDescription = null,
                tint = accents.warning
            )
        },
        title = { Text("Clear Firewall History?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "This removes all $eventCount recorded activity entries from your encrypted local vault.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(2.dp))
                OutlinedButton(
                    onClick = {
                        onClearAndResetCounters()
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("firewall_clear_and_reset_button"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.danger.copy(alpha = 0.5f))
                ) {
                    Icon(Icons.Filled.DeleteSweep, null, tint = accents.danger, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear History & Reset Totals", color = accents.danger)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onClearHistoryOnly()
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accents.shield,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier.testTag("firewall_clear_only_button")
            ) {
                Text("Clear History")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
