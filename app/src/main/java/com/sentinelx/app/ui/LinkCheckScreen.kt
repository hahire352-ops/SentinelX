package com.sentinelx.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.LinkAssessment
import com.sentinelx.app.LinkVerdictLevel
import com.sentinelx.app.SentinelUiState

@Composable
fun LinkCheckScreen(
    state: SentinelUiState,
    onInputChange: (String) -> Unit,
    onInspect: (String) -> Unit,
    onPaste: () -> String?,
    onClearHistory: () -> Unit
) {
    val accents = SentinelTheme.accents

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp)
    ) {
        SentinelHeader(subtitle = "Link Safety Check")

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(20.dp),
            border = BorderStroke(1.dp, accents.borderSoft)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "Paste a suspicious URL",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Checked completely offline using phishing heuristics. Links are never opened or fetched.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = state.linkInput,
                    onValueChange = onInputChange,
                    label = { Text("Website URL") },
                    placeholder = { Text("e.g. https://verify-account.example") },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(onSearch = { onInspect(state.linkInput) }),
                    trailingIcon = {
                        if (state.linkInput.isNotEmpty()) {
                            IconButton(
                                onClick = { onInputChange("") },
                                modifier = Modifier.testTag("link_clear_button")
                            ) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear URL")
                            }
                        }
                    },
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("link_url_input")
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { onInspect(state.linkInput) },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("link_check_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.cyan,
                            contentColor = MaterialTheme.colorScheme.onSecondary
                        )
                    ) {
                        Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Inspect link", style = MaterialTheme.typography.labelLarge)
                    }
                    OutlinedButton(
                        onClick = {
                            val pasted = onPaste()
                            if (!pasted.isNullOrBlank()) {
                                onInputChange(pasted.trim())
                                onInspect(pasted.trim())
                            } else {
                                onInputChange("")
                                onInspect("")
                            }
                        },
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("link_paste_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, accents.border)
                    ) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Paste and check", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paste")
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = state.latestLinkAssessment != null,
            enter = fadeIn() + slideInVertically { it / 5 }
        ) {
            state.latestLinkAssessment?.let { assessment ->
                Spacer(Modifier.height(14.dp))
                AssessmentCard(assessment)
            }
        }

        Spacer(Modifier.height(16.dp))

        // Critical UPI/OTP warning callout
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            color = accents.warningContainer.copy(alpha = 0.7f),
            shape = RoundedCornerShape(16.dp),
            border = BorderStroke(1.dp, accents.warning.copy(alpha = 0.35f))
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = Icons.Filled.Info,
                    contentDescription = null,
                    tint = accents.warning,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Never enter your UPI PIN, OTP, card PIN, or banking password after opening a link from an SMS, email, or chat message.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        if (state.snapshot.linkHistory.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "CHECK HISTORY (${state.snapshot.linkHistory.size})",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                TextButton(
                    onClick = onClearHistory,
                    modifier = Modifier.testTag("link_clear_history_button")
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
                state.snapshot.linkHistory.forEach { rec ->
                    val color = when {
                        rec.riskScore >= 45 -> accents.danger
                        rec.risky -> accents.warning
                        else -> accents.shield
                    }
                    Surface(
                        onClick = { onInspect(rec.rawUrl) },
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, accents.borderSoft)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(color.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${rec.riskScore}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.host,
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFamily),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = rec.label,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AssessmentCard(assessment: LinkAssessment) {
    val accents = SentinelTheme.accents
    val (color, container, icon) = when (assessment.level) {
        LinkVerdictLevel.HIGH_RISK -> Triple(accents.danger, accents.dangerContainer, Icons.Filled.Error)
        LinkVerdictLevel.CAUTION -> Triple(accents.warning, accents.warningContainer, Icons.Filled.Warning)
        LinkVerdictLevel.LOW_SIGNALS -> Triple(accents.shield, accents.shieldContainer, Icons.Filled.CheckCircle)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .testTag("link_assessment_card"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(58.dp)) {
                    CircularProgressIndicator(
                        progress = { (assessment.riskScore / 100f).coerceAtLeast(0.06f) },
                        modifier = Modifier.size(58.dp),
                        color = color,
                        trackColor = accents.borderSoft,
                        strokeWidth = 5.dp
                    )
                    Text(
                        text = "${assessment.riskScore}",
                        style = MaterialTheme.typography.titleMedium,
                        color = color,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    StatusPill(
                        text = "RISK SCORE",
                        accent = color,
                        container = container,
                        icon = icon
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = assessment.label,
                        style = MaterialTheme.typography.titleLarge,
                        color = color
                    )
                }
            }

            if (assessment.host.isNotBlank()) {
                Spacer(Modifier.height(14.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.borderSoft)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AnatomyRow("SCHEME", assessment.scheme.uppercase())
                        AnatomyRow("HOST", assessment.host)
                        AnatomyRow("PATH", assessment.path)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            if (assessment.flags.isEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Shield,
                        null,
                        tint = accents.shield,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "No heuristic flags triggered on scheme, host, or path.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                assessment.flags.forEachIndexed { idx, flag ->
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = flag.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            if (flag.weight > 0) {
                                Text(
                                    text = "+${flag.weight}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = flag.detail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (idx < assessment.flags.lastIndex) {
                        HorizontalDivider(color = accents.borderSoft)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            Text(
                text = "Offline heuristics only — cannot guarantee a site is safe or malicious.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun AnatomyRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(62.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}
