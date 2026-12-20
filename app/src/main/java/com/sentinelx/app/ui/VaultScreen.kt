package com.sentinelx.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.SecretGenerator
import com.sentinelx.app.SentinelUiState
import com.sentinelx.app.VaultEntry
import com.sentinelx.app.VaultEntryType

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VaultScreen(
    state: SentinelUiState,
    onSearchChange: (String) -> Unit,
    onSelectFilter: (VaultEntryType?) -> Unit,
    onToggleFavoritesOnly: () -> Unit,
    onOpenNewEntry: (VaultEntryType) -> Unit,
    onEditEntry: (VaultEntry) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onCopySecret: (String, String, Boolean) -> Unit,
    onSaveQuickNote: (String) -> Unit,
    onOpenGenerator: () -> Unit,
    onLockOrSetupPin: () -> Unit
) {
    val accents = SentinelTheme.accents
    val entries = state.filteredEntries
    var quickNote by remember { mutableStateOf("") }
    val weakIds = remember(state.auditReport) { state.auditReport.weakEntries.map { it.id }.toSet() }
    val reusedIds = remember(state.auditReport) { state.auditReport.reusedEntries.map { it.id }.toSet() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 96.dp)
    ) {
        item {
            SentinelHeader(
                subtitle = "Encrypted Private Vault",
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onOpenGenerator,
                            modifier = Modifier.testTag("vault_generator_button")
                        ) {
                            Icon(
                                Icons.Filled.AutoAwesome,
                                contentDescription = "Open password generator",
                                tint = accents.cyan
                            )
                        }
                        IconButton(
                            onClick = onLockOrSetupPin,
                            modifier = Modifier.testTag("vault_lock_button")
                        ) {
                            Icon(
                                imageVector = if (state.snapshot.settings.hasPin) Icons.Filled.Lock else Icons.Filled.LockOpen,
                                contentDescription = if (state.snapshot.settings.hasPin) "Lock vault" else "Set Master PIN",
                                tint = if (state.snapshot.settings.hasPin) accents.shield else accents.warning
                            )
                        }
                    }
                }
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = "AES-256-GCM",
                    accent = accents.shield,
                    container = accents.shieldContainer,
                    icon = Icons.Filled.Lock
                )
                StatusPill(
                    text = "${state.snapshot.entries.size} ENTRIES",
                    accent = accents.cyan,
                    container = accents.cyanContainer
                )
                if (state.snapshot.storageBytes > 0L) {
                    StatusPill(
                        text = "${state.snapshot.storageBytes} B",
                        accent = MaterialTheme.colorScheme.onSurfaceVariant,
                        container = MaterialTheme.colorScheme.surface
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        item {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, accents.borderSoft)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Quick private note",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedTextField(
                        value = quickNote,
                        onValueChange = { quickNote = it },
                        placeholder = { Text("Write a note to encrypt with AES-256-GCM…") },
                        minLines = 2,
                        maxLines = 4,
                        colors = sentinelTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("vault_quick_note_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            onSaveQuickNote(quickNote)
                            quickNote = ""
                        },
                        enabled = quickNote.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.shield,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("vault_quick_note_save_button")
                    ) {
                        Icon(Icons.Filled.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Encrypt & Save Note", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        if (state.snapshot.entries.isNotEmpty()) {
            item {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search secrets, domains, tags…") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Filled.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    colors = sentinelTextFieldColors(),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("vault_search_input")
                )
                Spacer(Modifier.height(10.dp))
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.selectedFilter == null && !state.favoritesOnly,
                        onClick = {
                            if (state.favoritesOnly) onToggleFavoritesOnly()
                            onSelectFilter(null)
                        },
                        label = { Text("All") },
                        modifier = Modifier.testTag("vault_filter_all")
                    )
                    FilterChip(
                        selected = state.favoritesOnly,
                        onClick = onToggleFavoritesOnly,
                        label = { Text("Starred") },
                        leadingIcon = {
                            Icon(Icons.Filled.Star, null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.warningContainer,
                            selectedLabelColor = accents.warning,
                            selectedLeadingIconColor = accents.warning
                        )
                    )
                    VaultEntryType.entries.forEach { type ->
                        val (accent, container) = entryTypeAccent(type)
                        FilterChip(
                            selected = state.selectedFilter == type,
                            onClick = { onSelectFilter(type) },
                            label = { Text(type.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = container,
                                selectedLabelColor = accent
                            ),
                            modifier = Modifier.testTag("vault_filter_${type.name.lowercase()}")
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }

        if (state.snapshot.entries.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_vault_empty_1797761126711),
                        contentDescription = "Open obsidian encrypted vault illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(176.dp)
                            .clip(RoundedCornerShape(28.dp))
                    )
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "Your vault is sealed & ready",
                        style = MaterialTheme.typography.headlineMedium,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Every note, password, API key, and card is encrypted on-device with Android Keystore AES-256-GCM before touching storage.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(20.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        VaultEntryType.entries.forEach { type ->
                            val (accent, container) = entryTypeAccent(type)
                            Surface(
                                onClick = { onOpenNewEntry(type) },
                                color = container,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                                modifier = Modifier.testTag("vault_quick_add_${type.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = entryTypeIcon(type),
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "+ ${type.label}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = accent
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = { onOpenNewEntry(VaultEntryType.SECURE_NOTE) },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.shield,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("vault_empty_add_button")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Create Encrypted Note", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        } else if (entries.isEmpty()) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("No matching secrets", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Try clearing filters or searching another keyword.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            items(entries, key = { it.id }) { entry ->
                VaultEntryCard(
                    entry = entry,
                    isWeak = entry.id in weakIds,
                    isReused = entry.id in reusedIds,
                    onEdit = { onEditEntry(entry) },
                    onToggleFavorite = { onToggleFavorite(entry.id) },
                    onCopySecret = onCopySecret,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun VaultEntryCard(
    entry: VaultEntry,
    isWeak: Boolean,
    isReused: Boolean,
    onEdit: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCopySecret: (String, String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val accents = SentinelTheme.accents
    val (accent, container) = entryTypeAccent(entry.type)
    var revealed by remember(entry.id) { mutableStateOf(false) }

    val displaySecret = when {
        entry.secretValue.isBlank() -> "No secret stored"
        revealed -> entry.secretValue
        entry.type == VaultEntryType.SECURE_NOTE -> entry.secretValue.take(48).let {
            if (entry.secretValue.length > 48) "$it…" else "••••••••••••"
        }
        else -> "•".repeat(entry.secretValue.length.coerceIn(8, 18))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .testTag("vault_entry_${entry.id}"),
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            1.dp,
            if (isReused) accents.danger.copy(alpha = 0.45f)
            else if (isWeak) accents.warning.copy(alpha = 0.4f)
            else accents.borderSoft
        )
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(container),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = entryTypeIcon(entry.type),
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (entry.tag.isNotBlank()) {
                            Spacer(Modifier.width(6.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = entry.tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (entry.accountOrIdentifier.isNotBlank()) {
                        Text(
                            text = entry.accountOrIdentifier,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (entry.isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
                        contentDescription = if (entry.isFavorite) "Unstar entry" else "Star entry",
                        tint = if (entry.isFavorite) accents.warning else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (entry.secretValue.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, accents.borderSoft)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (entry.type == VaultEntryType.SECURE_NOTE && !revealed) {
                                "Tap eye to reveal encrypted note"
                            } else {
                                displaySecret
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                            color = if (revealed) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (revealed) 4 else 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { revealed = !revealed }) {
                            Icon(
                                imageVector = if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (revealed) "Hide secret" else "Reveal secret",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onCopySecret(entry.title, entry.secretValue, true) }
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy secret",
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (isReused || isWeak) {
                Spacer(Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Warning,
                        contentDescription = null,
                        tint = if (isReused) accents.danger else accents.warning,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = when {
                            isReused -> "Reused secret — rotate to stay isolated"
                            else -> "Weak entropy (${SecretGenerator.estimateEntropyBits(entry.secretValue).toInt()} bits)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isReused) accents.danger else accents.warning,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onEdit) {
                        Icon(Icons.Filled.Edit, contentDescription = "Edit entry", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}
