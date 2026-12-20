package com.sentinelx.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.NetworkAlertSeverity
import com.sentinelx.app.PermissionReviewGuide

fun permissionIcon(id: String): ImageVector = when (id) {
    "perm_camera" -> Icons.Filled.CameraAlt
    "perm_mic" -> Icons.Filled.Mic
    "perm_location" -> Icons.Filled.LocationOn
    else -> Icons.Filled.Contacts
}

@Composable
fun PermissionGuideCard(
    guide: PermissionReviewGuide,
    reviewed: Boolean,
    onToggleReviewed: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val accents = SentinelTheme.accents
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            1.dp,
            if (reviewed) accents.shield.copy(alpha = 0.45f) else accents.borderSoft
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onToggleReviewed() },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = permissionIcon(guide.id),
                    contentDescription = guide.title,
                    tint = if (reviewed) accents.shield else accents.cyan,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(guide.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        if (reviewed) "Manually marked reviewed" else "Pending manual review",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (reviewed) accents.shield else accents.warning
                    )
                }
                Checkbox(
                    checked = reviewed,
                    onCheckedChange = { onToggleReviewed() },
                    colors = CheckboxDefaults.colors(
                        checkedColor = accents.shield,
                        checkmarkColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier.testTag("perm_review_checkbox_${guide.id}")
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                guide.riskSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Recommended: ${guide.recommendedSetting}",
                style = MaterialTheme.typography.labelSmall,
                color = accents.shield
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onOpenSettings,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, accents.border),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text("Open Android Settings to Review")
            }
        }
    }
}

@Composable
fun PrivacyGuidanceCard(
    icon: ImageVector,
    title: String,
    detail: String,
    actionLabel: String? = null,
    accent: Color = SentinelTheme.accents.cyan,
    onAction: (() -> Unit)? = null
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, SentinelTheme.accents.borderSoft)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onAction,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(actionLabel, color = accent)
                }
            }
        }
    }
}

@Composable
fun ManualDeviceWarningDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, detail: String, severity: NetworkAlertSeverity) -> Unit
) {
    val accents = SentinelTheme.accents
    var title by remember { mutableStateOf("") }
    var detail by remember { mutableStateOf("") }
    var selectedSeverity by remember { mutableStateOf(NetworkAlertSeverity.MEDIUM) }
    var error by remember { mutableStateOf<String?>(null) }

    val severities = listOf(
        NetworkAlertSeverity.CRITICAL,
        NetworkAlertSeverity.HIGH,
        NetworkAlertSeverity.MEDIUM,
        NetworkAlertSeverity.INFO
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Log Security Warning", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        error = null
                    },
                    label = { Text("Warning title") },
                    singleLine = true,
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("device_warning_title_input")
                )
                OutlinedTextField(
                    value = detail,
                    onValueChange = { detail = it },
                    label = { Text("Notes (never enter OTP/PIN/passwords)") },
                    minLines = 2,
                    maxLines = 4,
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("device_warning_detail_input")
                )
                Text(
                    "SEVERITY",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(severities) { sev ->
                        val color = when (sev) {
                            NetworkAlertSeverity.CRITICAL -> accents.danger
                            NetworkAlertSeverity.HIGH -> Color(0xFFFF7A45)
                            NetworkAlertSeverity.MEDIUM, NetworkAlertSeverity.WARNING -> accents.warning
                            NetworkAlertSeverity.INFO -> accents.cyan
                        }
                        FilterChip(
                            selected = selectedSeverity == sev,
                            onClick = { selectedSeverity = sev },
                            label = { Text(sev.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = color.copy(alpha = 0.2f),
                                selectedLabelColor = color
                            ),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = accents.danger)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.trim().isEmpty()) {
                        error = "Enter a short warning title."
                    } else {
                        onSave(title.trim(), detail.trim(), selectedSeverity)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accents.shield,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(48.dp).testTag("device_warning_save_button")
            ) {
                Icon(Icons.Filled.CheckCircle, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Log Warning")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Cancel")
            }
        }
    )
}
