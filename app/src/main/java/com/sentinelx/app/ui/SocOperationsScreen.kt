package com.sentinelx.app.ui

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.IncidentStatus
import com.sentinelx.app.NetworkAlertSeverity
import com.sentinelx.app.SENTINEL_APP_VERSION
import com.sentinelx.app.SecurityIncident
import com.sentinelx.app.SentinelUiState
import com.sentinelx.app.SocEngine
import com.sentinelx.app.SocEventCategory
import com.sentinelx.app.SocSeverity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SocOperationsScreen(
    state: SentinelUiState,
    initialTab: Int,
    onClose: () -> Unit,
    onAddIncident: (title: String, description: String, severity: SocSeverity) -> Boolean,
    onUpdateIncident: (id: String, title: String, description: String, severity: SocSeverity, status: IncidentStatus) -> Boolean,
    onDeleteIncident: (id: String) -> Unit,
    onToggleAlertResolved: (alertId: String) -> Unit,
    onClearAlerts: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val accents = SentinelTheme.accents
    val dateFmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    var incidentStatusFilter by remember { mutableStateOf<IncidentStatus?>(null) }
    var showIncidentEditor by remember { mutableStateOf(false) }
    var editingIncident by remember { mutableStateOf<SecurityIncident?>(null) }
    var deletingIncident by remember { mutableStateOf<SecurityIncident?>(null) }

    var timelineCategory by remember { mutableStateOf<SocEventCategory?>(null) }
    var timelineSeverity by remember { mutableStateOf<SocSeverity?>(null) }

    var alertSearch by remember { mutableStateOf("") }
    var alertSeverityFilter by remember { mutableStateOf<SocSeverity?>(null) }
    var unresolvedOnly by remember { mutableStateOf(false) }
    var showClearAlertsDialog by remember { mutableStateOf(false) }

    val health = remember(state.snapshot) { SocEngine.inspectSystemHealth(context, state.snapshot) }
    val timeline = remember(state.snapshot) { SocEngine.buildTimeline(state.snapshot) }

    val jsonReportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                val report = SocEngine.buildSocJsonReport(state.snapshot, state.auditReport, health)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(report.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onShowMessage("SOC JSON report saved")
            }.onFailure {
                onShowMessage("Could not save JSON report")
            }
        }
    }

    val pdfReportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    SocEngine.writeSocPdfReport(out, state.snapshot, state.auditReport, health)
                }
            }.onSuccess {
                onShowMessage("Printable PDF report saved")
            }.onFailure {
                onShowMessage("Could not export PDF report")
            }
        }
    }

    val tabLabels = listOf("Incidents", "Timeline", "Alerts", "Health")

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
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("soc_ops_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to SOC dashboard"
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("SOC Operations", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.width(6.dp))
                        StatusPill(text = "v$SENTINEL_APP_VERSION", accent = accents.shield, container = accents.shieldContainer)
                    }
                    Text(
                        "Incidents, timeline, alerts & runtime health",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { jsonReportLauncher.launch("sentinelx-soc-report-v2.json") },
                    modifier = Modifier.testTag("soc_ops_export_json")
                ) {
                    Icon(Icons.Filled.Description, contentDescription = "Export JSON report", tint = accents.cyan)
                }
                IconButton(
                    onClick = { pdfReportLauncher.launch("sentinelx-soc-report-v2.pdf") },
                    modifier = Modifier.testTag("soc_ops_export_pdf")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export printable PDF report", tint = accents.shield)
                }
            }

            // Segmented Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                tabLabels.forEachIndexed { idx, label ->
                    val selected = activeTab == idx
                    Surface(
                        onClick = { activeTab = idx },
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) accents.shieldContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (selected) accents.shield else accents.borderSoft),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("soc_ops_tab_${label.lowercase()}")
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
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
                    // Incidents Tab
                    val filteredIncidents = state.snapshot.incidents.filter {
                        incidentStatusFilter == null || it.status == incidentStatusFilter
                    }.sortedByDescending { it.updatedAtMillis }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item {
                            Button(
                                onClick = {
                                    editingIncident = null
                                    showIncidentEditor = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("soc_new_incident_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accents.shield,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Create Security Incident")
                            }
                        }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = incidentStatusFilter == null,
                                        onClick = { incidentStatusFilter = null },
                                        label = { Text("All (${state.snapshot.incidents.size})") },
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                                items(IncidentStatus.entries) { status ->
                                    val count = state.snapshot.incidents.count { it.status == status }
                                    FilterChip(
                                        selected = incidentStatusFilter == status,
                                        onClick = {
                                            incidentStatusFilter = if (incidentStatusFilter == status) null else status
                                        },
                                        label = { Text("${status.label} ($count)") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = accents.shieldContainer,
                                            selectedLabelColor = accents.shield
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }
                        if (filteredIncidents.isEmpty()) {
                            item {
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, accents.borderSoft)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Icon(Icons.Filled.Info, contentDescription = null, tint = accents.shield)
                                        Spacer(Modifier.height(6.dp))
                                        Text("No incidents recorded", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Log suspicious phishing attempts, account lockouts, or device warnings here.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(filteredIncidents, key = { it.id }) { inc ->
                                val sevColor = socSeverityColor(inc.severity)
                                val nextStatus = when (inc.status) {
                                    IncidentStatus.OPEN -> IncidentStatus.INVESTIGATING
                                    IncidentStatus.INVESTIGATING -> IncidentStatus.RESOLVED
                                    IncidentStatus.RESOLVED -> IncidentStatus.OPEN
                                }
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, sevColor.copy(alpha = 0.35f))
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            StatusPill(inc.severity.label.uppercase(), sevColor, sevColor.copy(alpha = 0.14f))
                                            StatusPill(
                                                inc.status.label.uppercase(),
                                                if (inc.status == IncidentStatus.RESOLVED) accents.shield else accents.cyan,
                                                MaterialTheme.colorScheme.surfaceContainerHigh
                                            )
                                            Spacer(Modifier.weight(1f))
                                            Text(
                                                dateFmt.format(Date(inc.updatedAtMillis)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        Text(inc.title, style = MaterialTheme.typography.titleMedium)
                                        if (inc.description.isNotBlank()) {
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                inc.description,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.height(10.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            OutlinedButton(
                                                onClick = {
                                                    onUpdateIncident(inc.id, inc.title, inc.description, inc.severity, nextStatus)
                                                },
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(48.dp)
                                            ) {
                                                Text("Mark ${nextStatus.label}", maxLines = 1)
                                            }
                                            IconButton(
                                                onClick = {
                                                    editingIncident = inc
                                                    showIncidentEditor = true
                                                }
                                            ) {
                                                Icon(Icons.Filled.Edit, contentDescription = "Edit incident", tint = accents.cyan)
                                            }
                                            IconButton(onClick = { deletingIncident = inc }) {
                                                Icon(Icons.Filled.Delete, contentDescription = "Delete incident", tint = accents.danger)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Unified Security Event Timeline
                    val filteredTimeline = timeline.filter { ev ->
                        (timelineCategory == null || ev.category == timelineCategory) &&
                            (timelineSeverity == null || ev.severity == timelineSeverity)
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            Text(
                                "FILTER BY CATEGORY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = timelineCategory == null,
                                        onClick = { timelineCategory = null },
                                        label = { Text("All") },
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                                items(SocEventCategory.entries) { cat ->
                                    FilterChip(
                                        selected = timelineCategory == cat,
                                        onClick = { timelineCategory = if (timelineCategory == cat) null else cat },
                                        label = { Text(cat.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = accents.shieldContainer,
                                            selectedLabelColor = accents.shield
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }
                        item {
                            Text(
                                "FILTER BY SEVERITY",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = timelineSeverity == null,
                                        onClick = { timelineSeverity = null },
                                        label = { Text("All") },
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                                items(SocSeverity.entries) { sev ->
                                    val color = socSeverityColor(sev)
                                    FilterChip(
                                        selected = timelineSeverity == sev,
                                        onClick = { timelineSeverity = if (timelineSeverity == sev) null else sev },
                                        label = { Text(sev.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = color.copy(alpha = 0.2f),
                                            selectedLabelColor = color
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }
                        if (filteredTimeline.isEmpty()) {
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
                                        Icon(Icons.Filled.Timeline, contentDescription = null, tint = accents.cyan)
                                        Spacer(Modifier.height(6.dp))
                                        Text("No matching events", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Firewall checks, URL analyses, alerts, and incidents appear here newest-first.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(filteredTimeline, key = { it.id }) { ev ->
                                val sevColor = socSeverityColor(ev.severity)
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, accents.borderSoft)
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            StatusPill(ev.category.label.uppercase(), accents.cyan, accents.cyanContainer)
                                            StatusPill(ev.severity.label.uppercase(), sevColor, sevColor.copy(alpha = 0.14f))
                                            Spacer(Modifier.weight(1f))
                                            Text(
                                                dateFmt.format(Date(ev.timestampMillis)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(ev.title, style = MaterialTheme.typography.titleSmall)
                                        if (ev.hostOrTarget.isNotBlank()) {
                                            Text(
                                                ev.hostOrTarget,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = accents.shield,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (ev.detail.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                ev.detail,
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

                2 -> {
                    // Security Alerts Tab
                    val filteredAlerts = state.snapshot.networkAlerts.filter { alert ->
                        val mappedSeverity = when (alert.severity) {
                            NetworkAlertSeverity.CRITICAL -> SocSeverity.CRITICAL
                            NetworkAlertSeverity.HIGH -> SocSeverity.HIGH
                            NetworkAlertSeverity.WARNING, NetworkAlertSeverity.MEDIUM -> SocSeverity.MEDIUM
                            NetworkAlertSeverity.INFO -> SocSeverity.LOW
                        }
                        val matchesSev = alertSeverityFilter == null || mappedSeverity == alertSeverityFilter
                        val matchesResolved = !unresolvedOnly || !alert.resolved
                        val q = alertSearch.trim().lowercase()
                        val matchesQ = q.isEmpty() ||
                            alert.title.lowercase().contains(q) ||
                            alert.detail.lowercase().contains(q) ||
                            alert.host.lowercase().contains(q)
                        matchesSev && matchesResolved && matchesQ
                    }.sortedByDescending { it.timestampMillis }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            OutlinedTextField(
                                value = alertSearch,
                                onValueChange = { alertSearch = it },
                                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                                placeholder = { Text("Search alerts or hostnames") },
                                singleLine = true,
                                colors = sentinelTextFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("soc_alert_search_input")
                            )
                        }
                        item {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = unresolvedOnly,
                                        onClick = { unresolvedOnly = !unresolvedOnly },
                                        label = { Text("Unresolved") },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = accents.warningContainer,
                                            selectedLabelColor = accents.warning
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                                items(SocSeverity.entries) { sev ->
                                    val color = socSeverityColor(sev)
                                    FilterChip(
                                        selected = alertSeverityFilter == sev,
                                        onClick = { alertSeverityFilter = if (alertSeverityFilter == sev) null else sev },
                                        label = { Text(sev.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = color.copy(alpha = 0.2f),
                                            selectedLabelColor = color
                                        ),
                                        modifier = Modifier.height(48.dp)
                                    )
                                }
                            }
                        }
                        if (state.snapshot.networkAlerts.isNotEmpty()) {
                            item {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    OutlinedButton(
                                        onClick = { showClearAlertsDialog = true },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.height(48.dp)
                                    ) {
                                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp), tint = accents.danger)
                                        Spacer(Modifier.width(6.dp))
                                        Text("Clear All Alerts", color = accents.danger)
                                    }
                                }
                            }
                        }
                        if (filteredAlerts.isEmpty()) {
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
                                        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = accents.shield)
                                        Spacer(Modifier.height(6.dp))
                                        Text("No matching alerts", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Local URL warnings, blocked domains, and network cautions are logged here.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(filteredAlerts, key = { it.id }) { alert ->
                                val mappedSev = when (alert.severity) {
                                    NetworkAlertSeverity.CRITICAL -> SocSeverity.CRITICAL
                                    NetworkAlertSeverity.HIGH -> SocSeverity.HIGH
                                    NetworkAlertSeverity.WARNING, NetworkAlertSeverity.MEDIUM -> SocSeverity.MEDIUM
                                    NetworkAlertSeverity.INFO -> SocSeverity.LOW
                                }
                                val sevColor = if (alert.resolved) accents.shield else socSeverityColor(mappedSev)
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, sevColor.copy(alpha = 0.35f))
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                if (alert.resolved) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                                                contentDescription = null,
                                                tint = sevColor,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            StatusPill(mappedSev.label.uppercase(), sevColor, sevColor.copy(alpha = 0.14f))
                                            if (alert.resolved) {
                                                StatusPill("RESOLVED", accents.shield, accents.shieldContainer)
                                            }
                                            Spacer(Modifier.weight(1f))
                                            Text(
                                                dateFmt.format(Date(alert.timestampMillis)),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Text(alert.title, style = MaterialTheme.typography.titleSmall)
                                        if (alert.host.isNotBlank()) {
                                            Text(alert.host, style = MaterialTheme.typography.labelSmall, color = accents.cyan)
                                        }
                                        if (alert.detail.isNotBlank()) {
                                            Spacer(Modifier.height(2.dp))
                                            Text(
                                                alert.detail,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(Modifier.height(8.dp))
                                        OutlinedButton(
                                            onClick = { onToggleAlertResolved(alert.id) },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("soc_alert_toggle_${alert.id}")
                                        ) {
                                            Text(if (alert.resolved) "Reopen Alert" else "Mark as Resolved")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    // System Health Tab
                    val lastCheckLabel = if (health.lastSecurityCheckMillis > 0L) {
                        dateFmt.format(Date(health.lastSecurityCheckMillis))
                    } else {
                        "Not run yet"
                    }
                    val storageLabel = if (health.storageAvailableMb >= 0L && health.storageTotalMb > 0L) {
                        "${health.storageAvailableMb} MB free / ${health.storageTotalMb} MB"
                    } else {
                        "Unavailable"
                    }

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
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Filled.HealthAndSafety, contentDescription = null, tint = accents.cyan)
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "App-level runtime metrics (storage, vault, local scans) are separated below from Android OS device indicators. SentinelX cannot inspect kernel integrity or provide real-time antivirus.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }

                        item {
                            Text(
                                "APP RUNTIME HEALTH (LOCAL)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SocHealthRow("Application Version", "v${health.appVersion}", accents.shield)
                                SocHealthRow(
                                    "App-Private Storage",
                                    if (health.storageHealthy) "Available" else "Low Space",
                                    if (health.storageHealthy) accents.shield else accents.warning,
                                    storageLabel
                                )
                                SocHealthRow(
                                    "Encrypted Vault Size",
                                    "${health.vaultSizeBytes} bytes",
                                    accents.cyan,
                                    "Stored locally with AES-256-GCM"
                                )
                                SocHealthRow(
                                    "Last Local Security Check",
                                    lastCheckLabel,
                                    if (health.lastSecurityCheckMillis > 0L) accents.shield else accents.warning
                                )
                            }
                        }

                        item {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "ANDROID OS DEVICE INDICATORS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                SocHealthRow(
                                    "Connectivity Status",
                                    if (health.isOnline) "Online (${health.connectionLabel})" else "Offline",
                                    if (health.isOnline) accents.shield else accents.warning,
                                    "Reported by Android ConnectivityManager"
                                )
                                SocHealthRow(
                                    "VPN Transport",
                                    if (health.isVpnActive) "Active" else "Not Detected",
                                    if (health.isVpnActive) accents.shield else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                SocHealthRow(
                                    "Device Screen Lock",
                                    if (health.isScreenLockSecure) "Secured" else "Not Set",
                                    if (health.isScreenLockSecure) accents.shield else accents.danger
                                )
                                SocHealthRow(
                                    "Android Version & Patch",
                                    "${health.androidVersion} (API ${Build.VERSION.SDK_INT})",
                                    accents.cyan,
                                    "Security patch: ${health.securityPatch}"
                                )
                            }
                        }

                        item {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "SECURITY REPORTS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { jsonReportLauncher.launch("sentinelx-soc-report-v2.json") },
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, accents.cyan.copy(alpha = 0.5f)),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Filled.Description, null, tint = accents.cyan, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export JSON", color = accents.cyan)
                                }
                                Button(
                                    onClick = { pdfReportLauncher.launch("sentinelx-soc-report-v2.pdf") },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = accents.shield,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    modifier = Modifier.weight(1f).height(48.dp)
                                ) {
                                    Icon(Icons.Filled.PictureAsPdf, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export PDF")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showIncidentEditor) {
        IncidentEditorDialog(
            existing = editingIncident,
            onDismiss = {
                showIncidentEditor = false
                editingIncident = null
            },
            onSave = { title, desc, sev, status ->
                val ok = if (editingIncident == null) {
                    onAddIncident(title, desc, sev)
                } else {
                    onUpdateIncident(editingIncident!!.id, title, desc, sev, status)
                }
                if (ok) {
                    showIncidentEditor = false
                    editingIncident = null
                }
            }
        )
    }

    deletingIncident?.let { inc ->
        ConfirmSocActionDialog(
            title = "Delete Incident?",
            body = "Remove \"${inc.title}\" from your local incident history?",
            confirmLabel = "Delete",
            confirmColor = accents.danger,
            onConfirm = {
                onDeleteIncident(inc.id)
                deletingIncident = null
            },
            onDismiss = { deletingIncident = null }
        )
    }

    if (showClearAlertsDialog) {
        ConfirmSocActionDialog(
            title = "Clear All Alerts?",
            body = "This removes all ${state.snapshot.networkAlerts.size} recorded security alerts from this device.",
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
