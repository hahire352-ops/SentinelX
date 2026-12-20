package com.sentinelx.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.sentinelx.app.FirewallRule
import com.sentinelx.app.FirewallRuleAction
import com.sentinelx.app.LocalFirewall
import com.sentinelx.app.SentinelUiState
import com.sentinelx.app.VpnConsentInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RuleFilter(val label: String) {
    ALL("All"),
    BLOCK("Blocklist"),
    ALLOW("Allowlist")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FirewallScreen(
    state: SentinelUiState,
    onToggleEnabled: (Boolean) -> Unit,
    onInputChange: (String) -> Unit,
    onEvaluate: (String) -> FirewallEvaluation,
    onPaste: () -> String?,
    onAddRule: (String, FirewallRuleAction, String) -> Boolean,
    onClearRuleError: () -> Unit,
    onEditRule: (String, String, FirewallRuleAction, Boolean, String) -> String?,
    onToggleRule: (String) -> Unit,
    onDeleteRule: (String) -> Unit,
    onClearEvents: (Boolean) -> Unit,
    onDismissBlockedWarning: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val accents = SentinelTheme.accents
    val settings = state.snapshot.settings
    val enabled = settings.firewallEnabled
    val rules = state.snapshot.firewallRules
    val events = state.snapshot.firewallEvents

    var domainInput by remember { mutableStateOf("") }
    var ruleNote by remember { mutableStateOf("") }
    var ruleAction by remember { mutableStateOf(FirewallRuleAction.BLOCK) }
    var ruleFilter by remember { mutableStateOf(RuleFilter.ALL) }
    var historyFilter by remember { mutableStateOf<FirewallDecision?>(null) }
    var editingRule by remember { mutableStateOf<FirewallRule?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }

    val timeFormat = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    val visibleRules = remember(rules, ruleFilter) {
        when (ruleFilter) {
            RuleFilter.ALL -> rules
            RuleFilter.BLOCK -> rules.filter { it.action == FirewallRuleAction.BLOCK }
            RuleFilter.ALLOW -> rules.filter { it.action == FirewallRuleAction.ALLOW }
        }
    }
    val visibleEvents = remember(events, historyFilter) {
        if (historyFilter == null) events else events.filter { it.decision == historyFilter }
    }

    fun openSafeUrl(raw: String) {
        val evaluation = onEvaluate(raw)
        val safeUrl = LocalFirewall.safeNavigationUrl(evaluation)
        if (safeUrl == null) {
            if (evaluation.decision != FirewallDecision.BLOCKED) {
                onShowMessage("Check warnings before opening ${evaluation.host.ifBlank { "this URL" }}")
            }
            return
        }
        val launched = runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safeUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (!launched) {
            onShowMessage("No browser available to open $safeUrl")
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp)
    ) {
        SentinelHeader(subtitle = "Firewall Center · Local Filter")

        // Master Enable / Disable Local Filtering Card
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(
                1.dp,
                if (enabled) accents.shield.copy(alpha = 0.45f) else accents.warning.copy(alpha = 0.4f)
            )
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (enabled) accents.shieldContainer else accents.warningContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (enabled) Icons.Filled.Policy else Icons.Filled.Warning,
                                contentDescription = null,
                                tint = if (enabled) accents.shield else accents.warning,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (enabled) "Local Firewall Active" else "Local Firewall Paused",
                                style = MaterialTheme.typography.titleMedium,
                                color = if (enabled) accents.shield else accents.warning
                            )
                            Text(
                                text = "Filters navigation initiated inside SentinelX only",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggleEnabled,
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = accents.shield,
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("firewall_master_switch")
                    )
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusPill(
                        text = "${rules.count { it.action == FirewallRuleAction.ALLOW }} ALLOW RULES",
                        accent = accents.shield,
                        container = accents.shieldContainer
                    )
                    StatusPill(
                        text = "${rules.count { it.action == FirewallRuleAction.BLOCK }} BLOCK RULES",
                        accent = accents.danger,
                        container = accents.dangerContainer
                    )
                    StatusPill(
                        text = "IN-APP ONLY",
                        accent = accents.cyan,
                        container = accents.cyanContainer
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Persistent Request Totals Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FirewallCounterTile(
                label = "BLOCKED",
                count = settings.firewallTotalBlocked,
                accent = accents.danger,
                testTag = "firewall_total_blocked",
                modifier = Modifier.weight(1f)
            )
            FirewallCounterTile(
                label = "ALLOWED",
                count = settings.firewallTotalAllowed,
                accent = accents.shield,
                testTag = "firewall_total_allowed",
                modifier = Modifier.weight(1f)
            )
            FirewallCounterTile(
                label = "WARNINGS",
                count = settings.firewallTotalWarned,
                accent = accents.warning,
                testTag = "firewall_total_warned",
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(14.dp))

        // Local URL Filter Check & Safe Open Gate
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Check & Open URL Safely", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "Evaluates schemes, spoofing characters, allowlist/blocklist rules, and phishing heuristics before opening a link.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = state.firewallInput,
                    onValueChange = onInputChange,
                    label = { Text("URL or domain to check") },
                    placeholder = { Text("e.g. https://developer.android.com") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onEvaluate(state.firewallInput) }),
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("firewall_url_input")
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onEvaluate(state.firewallInput) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("firewall_test_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.shield,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Filled.Shield, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Check")
                    }
                    OutlinedButton(
                        onClick = { openSafeUrl(state.firewallInput) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("firewall_open_safe_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = null,
                            tint = accents.cyan,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Open", color = accents.cyan)
                    }
                    OutlinedButton(
                        onClick = {
                            val pasted = onPaste()
                            if (!pasted.isNullOrBlank()) {
                                val trimmed = pasted.trim()
                                onInputChange(trimmed)
                                onEvaluate(trimmed)
                            } else {
                                onShowMessage("Clipboard is empty")
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("firewall_paste_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Paste URL", modifier = Modifier.size(18.dp))
                    }
                }

                AnimatedVisibility(visible = state.latestFirewallEvaluation != null, enter = fadeIn()) {
                    state.latestFirewallEvaluation?.let { eval ->
                        val (color, container, icon) = when (eval.decision) {
                            FirewallDecision.ALLOWED -> Triple(accents.shield, accents.shieldContainer, Icons.Filled.GppGood)
                            FirewallDecision.BLOCKED -> Triple(accents.danger, accents.dangerContainer, Icons.Filled.Block)
                            FirewallDecision.WARNED -> Triple(accents.warning, accents.warningContainer, Icons.Filled.Warning)
                            FirewallDecision.BYPASSED -> Triple(accents.cyan, accents.cyanContainer, Icons.Filled.Info)
                        }
                        Spacer(Modifier.height(12.dp))
                        Surface(
                            color = container,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${eval.decision.label.uppercase()} · ${eval.host.ifBlank { "URL" }}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = color,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = eval.reason,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // Add & Manage Firewall Rules Card
        Text(
            text = "DOMAIN RULES (ALLOWLIST / BLOCKLIST)",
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = ruleAction == FirewallRuleAction.BLOCK,
                        onClick = {
                            ruleAction = FirewallRuleAction.BLOCK
                            onClearRuleError()
                        },
                        label = { Text("Block Domain") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.dangerContainer,
                            selectedLabelColor = accents.danger
                        ),
                        modifier = Modifier.testTag("firewall_rule_type_block")
                    )
                    FilterChip(
                        selected = ruleAction == FirewallRuleAction.ALLOW,
                        onClick = {
                            ruleAction = FirewallRuleAction.ALLOW
                            onClearRuleError()
                        },
                        label = { Text("Allow Domain") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.shieldContainer,
                            selectedLabelColor = accents.shield
                        ),
                        modifier = Modifier.testTag("firewall_rule_type_allow")
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = domainInput,
                    onValueChange = {
                        domainInput = it
                        onClearRuleError()
                    },
                    label = { Text("Domain (e.g. suspicious.example)") },
                    singleLine = true,
                    isError = state.firewallRuleError != null,
                    supportingText = state.firewallRuleError?.let { msg ->
                        { Text(msg, color = accents.danger) }
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("firewall_rule_domain_input")
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = ruleNote,
                    onValueChange = { ruleNote = it },
                    label = { Text("Reason / note (optional)") },
                    singleLine = true,
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("firewall_rule_note_input")
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = {
                        val added = onAddRule(domainInput, ruleAction, ruleNote)
                        if (added) {
                            domainInput = ""
                            ruleNote = ""
                        }
                    },
                    enabled = domainInput.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("firewall_add_rule_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (ruleAction == FirewallRuleAction.BLOCK) accents.danger else accents.shield,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Filled.Add, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add ${ruleAction.label} Rule")
                }

                if (rules.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        RuleFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = ruleFilter == filter,
                                onClick = { ruleFilter = filter },
                                label = { Text(filter.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accents.shieldContainer,
                                    selectedLabelColor = accents.shield
                                )
                            )
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = accents.borderSoft)
                    if (visibleRules.isEmpty()) {
                        Text(
                            text = "No rules in ${ruleFilter.label.lowercase()}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else {
                        visibleRules.forEachIndexed { idx, rule ->
                            val isBlock = rule.action == FirewallRuleAction.BLOCK
                            val accent = if (isBlock) accents.danger else accents.shield
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(accent.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isBlock) Icons.Filled.Block else Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rule.domain,
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = buildString {
                                            append(if (isBlock) "Blocklist" else "Allowlist")
                                            if (!rule.enabled) append(" · Paused")
                                            if (rule.note.isNotBlank()) append(" · ${rule.note}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Switch(
                                    checked = rule.enabled,
                                    onCheckedChange = { onToggleRule(rule.id) },
                                    colors = SwitchDefaults.colors(
                                        checkedTrackColor = accent,
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                )
                                IconButton(
                                    onClick = { editingRule = rule },
                                    modifier = Modifier.testTag("firewall_edit_rule_${rule.domain}")
                                ) {
                                    Icon(
                                        Icons.Filled.Edit,
                                        contentDescription = "Edit rule for ${rule.domain}",
                                        tint = accents.cyan,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteRule(rule.id) },
                                    modifier = Modifier.testTag("firewall_delete_rule_${rule.domain}")
                                ) {
                                    Icon(
                                        Icons.Filled.Delete,
                                        contentDescription = "Delete rule for ${rule.domain}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (idx < visibleRules.lastIndex) {
                                HorizontalDivider(color = accents.borderSoft)
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "FIREWALL ACTIVITY HISTORY (${events.size})",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (events.isNotEmpty() || settings.firewallTotalBlocked > 0 || settings.firewallTotalAllowed > 0) {
                TextButton(
                    onClick = { showClearDialog = true },
                    modifier = Modifier.testTag("firewall_clear_events_button")
                ) {
                    Icon(Icons.Filled.DeleteSweep, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Clear", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (events.isEmpty()) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, accents.borderSoft)
            ) {
                Text(
                    text = "No URL checks recorded yet. Test a domain above to populate your local firewall log.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            FlowRow(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(null to "All", FirewallDecision.BLOCKED to "Blocked", FirewallDecision.ALLOWED to "Allowed", FirewallDecision.WARNED to "Warned")
                    .forEach { (decision, label) ->
                        FilterChip(
                            selected = historyFilter == decision,
                            onClick = { historyFilter = decision },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = accents.shieldContainer,
                                selectedLabelColor = accents.shield
                            )
                        )
                    }
            }
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                visibleEvents.take(25).forEach { ev ->
                    val color = when (ev.decision) {
                        FirewallDecision.BLOCKED -> accents.danger
                        FirewallDecision.WARNED -> accents.warning
                        FirewallDecision.ALLOWED -> accents.shield
                        FirewallDecision.BYPASSED -> accents.cyan
                    }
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
                                Text(
                                    text = "${ev.decision.label} · ${ev.host}",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = color,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = timeFormat.format(Date(ev.timestampMillis)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = ev.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        // Honest scope & privacy disclosure
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.28f))
        ) {
            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Filled.Security, null, tint = accents.cyan, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    text = VpnConsentInfo.DISCLOSURE,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    editingRule?.let { target ->
        EditFirewallRuleDialog(
            rule = target,
            onDismiss = { editingRule = null },
            onSave = { domain, action, isEnabled, note ->
                onEditRule(target.id, domain, action, isEnabled, note)
            }
        )
    }

    state.blockedWarningEvaluation?.let { blockedEval ->
        BlockedDomainWarningDialog(
            evaluation = blockedEval,
            onDismiss = onDismissBlockedWarning,
            onEditRule = { matchedRule -> editingRule = matchedRule }
        )
    }

    if (showClearDialog) {
        ClearFirewallHistoryDialog(
            eventCount = events.size,
            onDismiss = { showClearDialog = false },
            onClearHistoryOnly = { onClearEvents(false) },
            onClearAndResetCounters = { onClearEvents(true) }
        )
    }
}

@Composable
private fun FirewallCounterTile(
    label: String,
    count: Int,
    accent: Color,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.testTag(testTag),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "$count",
                style = MaterialTheme.typography.headlineSmall,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
