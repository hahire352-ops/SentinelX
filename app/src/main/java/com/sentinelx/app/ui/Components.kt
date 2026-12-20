package com.sentinelx.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NoteAlt
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.PhoneLocked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SmsFailed
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.PasswordConfig
import com.sentinelx.app.PasswordSecurity
import com.sentinelx.app.SecretGenerator
import com.sentinelx.app.VaultEntry
import com.sentinelx.app.VaultEntryType
import kotlin.math.roundToInt

@Composable
fun SentinelHeader(
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(SentinelTheme.accents.shieldContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = SentinelTheme.accents.shield,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "SENTINEL",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "X",
                    style = MaterialTheme.typography.headlineMedium,
                    color = SentinelTheme.accents.shield,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.2.sp
            )
        }
        trailing?.invoke()
    }
}

@Composable
fun StatusPill(
    text: String,
    accent: Color,
    container: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    Surface(
        modifier = modifier,
        color = container,
        shape = RoundedCornerShape(999.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(Modifier.width(5.dp))
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun SentinelActionTile(
    title: String,
    detail: String,
    icon: ImageVector,
    accent: Color,
    accentContainer: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badge: String? = null
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, SentinelTheme.accents.borderSoft)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(accentContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!badge.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = accentContainer,
                            shape = RoundedCornerShape(999.dp)
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

fun entryTypeIcon(type: VaultEntryType): ImageVector = when (type) {
    VaultEntryType.LOGIN -> Icons.Filled.Password
    VaultEntryType.API_KEY -> Icons.Filled.Key
    VaultEntryType.SECURE_NOTE -> Icons.Filled.NoteAlt
    VaultEntryType.CARD -> Icons.Filled.CreditCard
}

@Composable
fun entryTypeAccent(type: VaultEntryType): Pair<Color, Color> = when (type) {
    VaultEntryType.LOGIN -> SentinelTheme.accents.shield to SentinelTheme.accents.shieldContainer
    VaultEntryType.API_KEY -> SentinelTheme.accents.cyan to SentinelTheme.accents.cyanContainer
    VaultEntryType.SECURE_NOTE -> SentinelTheme.accents.note to SentinelTheme.accents.noteContainer
    VaultEntryType.CARD -> SentinelTheme.accents.warning to SentinelTheme.accents.warningContainer
}

@Composable
fun sentinelTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = SentinelTheme.accents.shield,
    unfocusedBorderColor = SentinelTheme.accents.border,
    focusedLabelColor = SentinelTheme.accents.shield,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = SentinelTheme.accents.shield,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SecretEditorSheet(
    existingEntry: VaultEntry?,
    defaultType: VaultEntryType,
    prefillSecret: String,
    onDismiss: () -> Unit,
    onSave: (VaultEntry) -> Unit,
    onDelete: (String) -> Unit,
    onGenerateSecret: () -> String
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember(existingEntry, defaultType) {
        mutableStateOf(existingEntry?.type ?: defaultType)
    }
    var title by remember(existingEntry) { mutableStateOf(existingEntry?.title.orEmpty()) }
    var identifier by remember(existingEntry) {
        mutableStateOf(existingEntry?.accountOrIdentifier.orEmpty())
    }
    var secret by remember(existingEntry, prefillSecret) {
        mutableStateOf(existingEntry?.secretValue ?: prefillSecret)
    }
    var endpoint by remember(existingEntry) {
        mutableStateOf(existingEntry?.endpointOrExpiry.orEmpty())
    }
    var notes by remember(existingEntry) { mutableStateOf(existingEntry?.notes.orEmpty()) }
    var tag by remember(existingEntry) { mutableStateOf(existingEntry?.tag.orEmpty()) }
    var secretVisible by remember { mutableStateOf(type == VaultEntryType.SECURE_NOTE) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val entropy = remember(secret) { SecretGenerator.estimateEntropyBits(secret) }
    val showStrength = type == VaultEntryType.LOGIN || type == VaultEntryType.API_KEY

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (existingEntry == null) "New Encrypted Entry" else "Edit Entry",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("editor_close_button")
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "Close editor")
                }
            }
            Text(
                text = "Sealed on-device with AES-256-GCM before saving.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(14.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                VaultEntryType.entries.forEach { option ->
                    val selected = type == option
                    FilterChip(
                        selected = selected,
                        onClick = { type = option },
                        label = { Text(option.label) },
                        leadingIcon = {
                            Icon(
                                imageVector = entryTypeIcon(option),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = SentinelTheme.accents.shieldContainer,
                            selectedLabelColor = SentinelTheme.accents.shield,
                            selectedLeadingIconColor = SentinelTheme.accents.shield
                        ),
                        modifier = Modifier.testTag("editor_type_${option.name.lowercase()}")
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            val titleLabel = when (type) {
                VaultEntryType.LOGIN -> "Service or site name"
                VaultEntryType.API_KEY -> "Key name or service"
                VaultEntryType.SECURE_NOTE -> "Note title"
                VaultEntryType.CARD -> "Card label"
            }
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text(titleLabel) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_title_input"),
                colors = sentinelTextFieldColors(),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(Modifier.height(10.dp))

            val idLabel = when (type) {
                VaultEntryType.LOGIN -> "Username or email"
                VaultEntryType.API_KEY -> "Key ID / prefix"
                VaultEntryType.SECURE_NOTE -> "Category (optional)"
                VaultEntryType.CARD -> "Cardholder name"
            }
            OutlinedTextField(
                value = identifier,
                onValueChange = { identifier = it },
                label = { Text(idLabel) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_identifier_input"),
                colors = sentinelTextFieldColors(),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(Modifier.height(10.dp))

            val secretLabel = when (type) {
                VaultEntryType.LOGIN -> "Password"
                VaultEntryType.API_KEY -> "Secret API token"
                VaultEntryType.SECURE_NOTE -> "Encrypted private note"
                VaultEntryType.CARD -> "Card number / last 4 digits"
            }
            OutlinedTextField(
                value = secret,
                onValueChange = { secret = it },
                label = { Text(secretLabel) },
                minLines = if (type == VaultEntryType.SECURE_NOTE) 4 else 1,
                maxLines = if (type == VaultEntryType.SECURE_NOTE) 8 else 2,
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMonoFamily),
                visualTransformation = if (secretVisible || type == VaultEntryType.SECURE_NOTE) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (showStrength) {
                            IconButton(
                                onClick = {
                                    secret = onGenerateSecret()
                                    secretVisible = true
                                },
                                modifier = Modifier.testTag("editor_generate_secret_button")
                            ) {
                                Icon(
                                    Icons.Filled.AutoAwesome,
                                    contentDescription = "Generate strong secret",
                                    tint = SentinelTheme.accents.cyan
                                )
                            }
                        }
                        if (type != VaultEntryType.SECURE_NOTE) {
                            IconButton(onClick = { secretVisible = !secretVisible }) {
                                Icon(
                                    if (secretVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                    contentDescription = if (secretVisible) "Hide secret" else "Show secret"
                                )
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("editor_secret_input"),
                colors = sentinelTextFieldColors(),
                shape = RoundedCornerShape(14.dp)
            )

            if (showStrength && secret.isNotEmpty()) {
                val progress = (entropy / 110.0).toFloat().coerceIn(0.05f, 1f)
                val barColor = when {
                    entropy >= 72 -> SentinelTheme.accents.shield
                    entropy >= 50 -> SentinelTheme.accents.warning
                    else -> SentinelTheme.accents.danger
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = SecretGenerator.strengthLabel(entropy),
                        style = MaterialTheme.typography.labelSmall,
                        color = barColor
                    )
                    Text(
                        text = "${entropy.roundToInt()} bits entropy",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(4.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(999.dp)),
                    color = barColor,
                    trackColor = SentinelTheme.accents.borderSoft
                )
            }

            Spacer(Modifier.height(10.dp))

            val metaLabel = when (type) {
                VaultEntryType.LOGIN -> "Website URL (optional)"
                VaultEntryType.API_KEY -> "Environment (prod, staging)"
                VaultEntryType.SECURE_NOTE -> "Reference label (optional)"
                VaultEntryType.CARD -> "Expiry / CVV note"
            }
            OutlinedTextField(
                value = endpoint,
                onValueChange = { endpoint = it },
                label = { Text(metaLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = sentinelTextFieldColors(),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(Modifier.height(10.dp))

            if (type != VaultEntryType.SECURE_NOTE) {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Encrypted notes (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(14.dp)
                )
                Spacer(Modifier.height(10.dp))
            }

            OutlinedTextField(
                value = tag,
                onValueChange = { tag = it },
                label = { Text("Tag (e.g. Banking, Work, Recovery)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = sentinelTextFieldColors(),
                shape = RoundedCornerShape(14.dp)
            )

            Spacer(Modifier.height(20.dp))

            Button(
                onClick = {
                    val cleanTitle = title.trim().ifBlank { type.label }
                    val updated = (existingEntry ?: VaultEntry(title = cleanTitle)).copy(
                        type = type,
                        title = cleanTitle,
                        accountOrIdentifier = identifier.trim(),
                        secretValue = secret,
                        endpointOrExpiry = endpoint.trim(),
                        notes = notes.trim(),
                        tag = tag.trim()
                    )
                    onSave(updated)
                },
                enabled = title.isNotBlank() || secret.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("editor_save_button"),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SentinelTheme.accents.shield,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Encrypt & Save to Vault", style = MaterialTheme.typography.labelLarge)
            }

            if (existingEntry != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("editor_delete_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SentinelTheme.accents.danger.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = SentinelTheme.accents.danger
                    )
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Shred Entry", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (showDeleteConfirm && existingEntry != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("Shred this secret?") },
            text = {
                Text(
                    "\"${existingEntry.title}\" will be permanently erased from the encrypted vault.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(existingEntry.id)
                    }
                ) {
                    Text("Shred", color = SentinelTheme.accents.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PasswordGeneratorSheet(
    config: PasswordConfig,
    generatedSecret: String,
    onConfigChange: ((PasswordConfig) -> PasswordConfig) -> Unit,
    onRegenerate: () -> Unit,
    onCopy: (String) -> Unit,
    onUseAsLogin: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var testPassword by remember { mutableStateOf("") }
    var testPasswordVisible by remember { mutableStateOf(false) }
    val entropy = remember(generatedSecret) { SecretGenerator.estimateEntropyBits(generatedSecret) }
    val strengthColor = when {
        entropy >= 90 -> SentinelTheme.accents.shield
        entropy >= 65 -> SentinelTheme.accents.cyan
        entropy >= 45 -> SentinelTheme.accents.warning
        else -> SentinelTheme.accents.danger
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Key Generator", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "SecureRandom CSPRNG — offline on-device",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close generator")
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !config.passphraseMode,
                    onClick = { onConfigChange { it.copy(passphraseMode = false) } },
                    label = { Text("Password") },
                    modifier = Modifier.testTag("gen_mode_password")
                )
                FilterChip(
                    selected = config.passphraseMode,
                    onClick = { onConfigChange { it.copy(passphraseMode = true) } },
                    label = { Text("Passphrase") },
                    modifier = Modifier.testTag("gen_mode_passphrase")
                )
            }

            Spacer(Modifier.height(12.dp))

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, strengthColor.copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = generatedSecret,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 18.sp,
                            lineHeight = 25.sp
                        ),
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.testTag("gen_output_text")
                    )
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { (entropy / 120.0).toFloat().coerceIn(0.08f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(999.dp)),
                        color = strengthColor,
                        trackColor = SentinelTheme.accents.borderSoft
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = SecretGenerator.strengthLabel(entropy).uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = strengthColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${entropy.roundToInt()} bits entropy",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { onCopy(generatedSecret) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("gen_copy_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SentinelTheme.accents.shield,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Filled.ContentCopy, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Copy")
                }
                OutlinedButton(
                    onClick = onRegenerate,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("gen_refresh_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Regenerate secret")
                }
            }

            Spacer(Modifier.height(16.dp))

            if (config.passphraseMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Word count", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${config.wordCount} words",
                        style = MaterialTheme.typography.labelMedium,
                        color = SentinelTheme.accents.shield
                    )
                }
                Slider(
                    value = config.wordCount.toFloat(),
                    onValueChange = { value ->
                        onConfigChange { it.copy(wordCount = value.roundToInt()) }
                    },
                    valueRange = 3f..8f,
                    steps = 4,
                    colors = SliderDefaults.colors(
                        thumbColor = SentinelTheme.accents.shield,
                        activeTrackColor = SentinelTheme.accents.shield
                    )
                )
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Length", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${config.length} chars",
                        style = MaterialTheme.typography.labelMedium,
                        color = SentinelTheme.accents.shield
                    )
                }
                Slider(
                    value = config.length.toFloat(),
                    onValueChange = { value ->
                        onConfigChange { it.copy(length = value.roundToInt()) }
                    },
                    valueRange = 10f..48f,
                    colors = SliderDefaults.colors(
                        thumbColor = SentinelTheme.accents.shield,
                        activeTrackColor = SentinelTheme.accents.shield
                    )
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = config.includeUppercase,
                        onClick = { onConfigChange { it.copy(includeUppercase = !it.includeUppercase) } },
                        label = { Text("A–Z") }
                    )
                    FilterChip(
                        selected = config.includeLowercase,
                        onClick = { onConfigChange { it.copy(includeLowercase = !it.includeLowercase) } },
                        label = { Text("a–z") }
                    )
                    FilterChip(
                        selected = config.includeDigits,
                        onClick = { onConfigChange { it.copy(includeDigits = !it.includeDigits) } },
                        label = { Text("0–9") }
                    )
                    FilterChip(
                        selected = config.includeSymbols,
                        onClick = { onConfigChange { it.copy(includeSymbols = !it.includeSymbols) } },
                        label = { Text("!@#") }
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (config.passphraseMode) "Append random number" else "Avoid ambiguous chars (0/O, 1/l)",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = if (config.passphraseMode) config.includeDigits else config.excludeAmbiguous,
                    onCheckedChange = { checked ->
                        if (config.passphraseMode) {
                            onConfigChange { it.copy(includeDigits = checked) }
                        } else {
                            onConfigChange { it.copy(excludeAmbiguous = checked) }
                        }
                    },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = SentinelTheme.accents.shield,
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary
                    )
                )
            }

            Spacer(Modifier.height(14.dp))
            OutlinedButton(
                onClick = onUseAsLogin,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("gen_save_login_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.LockOpen, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Save as Encrypted Login")
            }

            Spacer(Modifier.height(18.dp))
            HorizontalDivider(color = SentinelTheme.accents.borderSoft)
            Spacer(Modifier.height(14.dp))

            Text("Test Password Strength", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Evaluated locally in memory — never stored or sent anywhere.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = testPassword,
                onValueChange = { testPassword = it },
                label = { Text("Enter password to check") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFamily),
                visualTransformation = if (testPasswordVisible) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    IconButton(onClick = { testPasswordVisible = !testPasswordVisible }) {
                        Icon(
                            if (testPasswordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (testPasswordVisible) "Hide password" else "Show password"
                        )
                    }
                },
                colors = sentinelTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gen_strength_test_input")
            )
            if (testPassword.isNotEmpty()) {
                val verdict = PasswordSecurity.checkStrength(testPassword)
                val testEntropy = SecretGenerator.estimateEntropyBits(testPassword)
                val verdictColor = when {
                    verdict.startsWith("Strong") -> SentinelTheme.accents.shield
                    verdict.startsWith("Moderate") -> SentinelTheme.accents.warning
                    else -> SentinelTheme.accents.danger
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "$verdict (${testEntropy.roundToInt()} bits)",
                    style = MaterialTheme.typography.labelMedium,
                    color = verdictColor,
                    modifier = Modifier.testTag("gen_strength_test_verdict")
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BankingSafetySheet(onDismiss: () -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val playbooks = remember {
        listOf(
            Triple(
                "UPI PIN is ONLY for paying",
                "You never need to enter a UPI PIN or scan a QR code to receive money or claim a refund.",
                Icons.Filled.AccountBalance
            ),
            Triple(
                "Zero OTP / CVV sharing",
                "Hang up immediately if a caller asks for an OTP, card CVV, screen-share app, or KYC link.",
                Icons.Filled.SmsFailed
            ),
            Triple(
                "Avoid public Wi-Fi banking",
                "Always switch to mobile data or a trusted private network before approving transfers.",
                Icons.Filled.WifiOff
            ),
            Triple(
                "Freeze fast on suspicion",
                "Keep your bank's official helpline number saved offline and turn off international/online toggles when idle.",
                Icons.Filled.PhoneLocked
            )
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Banking & UPI Safety", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Quick defense playbook for digital payments",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close guide")
                }
            }
            Spacer(Modifier.height(14.dp))
            Surface(
                color = SentinelTheme.accents.warningContainer,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, SentinelTheme.accents.warning.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        null,
                        tint = SentinelTheme.accents.warning,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Never open banking apps or enter a PIN from links received via SMS, WhatsApp, or email.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            playbooks.forEachIndexed { idx, (title, body, icon) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(SentinelTheme.accents.cyanContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = SentinelTheme.accents.cyan,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(3.dp))
                        Text(
                            body,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (idx < playbooks.lastIndex) {
                    HorizontalDivider(color = SentinelTheme.accents.borderSoft)
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SentinelTheme.accents.shield,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text("Got it")
            }
        }
    }
}
