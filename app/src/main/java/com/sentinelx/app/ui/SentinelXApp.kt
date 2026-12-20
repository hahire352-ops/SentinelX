package com.sentinelx.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Policy
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.SentinelTheme
import com.sentinelx.app.BiometricStatus
import com.sentinelx.app.PinFlowMode
import com.sentinelx.app.SecretGenerator
import com.sentinelx.app.SentinelTab
import com.sentinelx.app.SentinelViewModel
import com.sentinelx.app.VaultEntryType

@Composable
fun SentinelXApp(
    viewModel: SentinelViewModel,
    biometricStatus: BiometricStatus,
    onRequestBiometricUnlock: () -> Unit,
    onTestBiometricPrompt: () -> Unit = {},
    onScreenCaptureBlockedChanged: (Boolean) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val accents = SentinelTheme.accents

    LaunchedEffect(state.snapshot.settings.screenCaptureBlocked) {
        onScreenCaptureBlockedChanged(state.snapshot.settings.screenCaptureBlocked)
    }

    if (state.isLoading) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, accents.border),
                modifier = Modifier.widthIn(max = 360.dp)
            ) {
                Column(
                    modifier = Modifier.padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = "SentinelX shield",
                        tint = accents.shield,
                        modifier = Modifier.size(40.dp)
                    )
                    Text(
                        text = "SENTINEL X",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Initializing local security dashboard…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    CircularProgressIndicator(
                        color = accents.shield,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }
        return
    }

    state.startupError?.let { errorMessage ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, accents.danger.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = "Vault startup error",
                        tint = accents.danger,
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "Local Vault Recovery",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Button(
                        onClick = viewModel::retryStartup,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("startup_error_retry"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accents.shield,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text("Retry")
                    }
                    OutlinedButton(
                        onClick = viewModel::dismissStartupError,
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("startup_error_continue"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accents.border)
                    ) {
                        Text("Open Dashboard Anyway")
                    }
                }
            }
        }
        return
    }

    if (state.isLocked) {
        val canUseBiometrics = biometricStatus.isReady && state.snapshot.settings.biometricUnlockEnabled
        LaunchedEffect(canUseBiometrics) {
            if (canUseBiometrics) onRequestBiometricUnlock()
        }
        PinLockScreen(
            title = "Unlock SentinelX",
            subtitle = "Enter your 6-digit Master PIN to decrypt the vault.",
            errorMessage = state.pinError,
            onComplete = { viewModel.submitUnlockPin(it) },
            onBiometricClick = if (canUseBiometrics) onRequestBiometricUnlock else null
        )
        return
    }

    if (state.pinFlowMode != PinFlowMode.NONE) {
        BackHandler { viewModel.cancelPinFlow() }
        val (title, subtitle) = when (state.pinFlowMode) {
            PinFlowMode.CREATE -> "Create Master PIN" to "Choose a 6-digit PIN derived with PBKDF2WithHmacSHA256."
            PinFlowMode.CONFIRM -> "Confirm Master PIN" to "Re-enter your 6-digit PIN to seal the vault."
            PinFlowMode.VERIFY_TO_REMOVE -> "Verify Master PIN" to "Enter your current PIN to disable lock protection."
            PinFlowMode.NONE -> "" to ""
        }
        PinLockScreen(
            title = title,
            subtitle = subtitle,
            errorMessage = state.pinError,
            onComplete = { viewModel.submitPinFlowDigitEntry(it) },
            onCancel = { viewModel.cancelPinFlow() }
        )
        return
    }

    if (state.showBackupCenter) {
        Box(modifier = Modifier.fillMaxSize()) {
            BackupRecoveryScreen(
                state = state,
                initialTab = state.backupCenterInitialTab,
                onClose = viewModel::closeBackupCenter,
                onExportEncrypted = viewModel::exportEncryptedVaultBackup,
                onExportFirewallRules = viewModel::exportFirewallRulesJson,
                onExportIncidentsAlerts = viewModel::exportIncidentsAlertsJson,
                onRestoreBackup = viewModel::restoreV4Backup,
                onClearHistory = viewModel::clearBackupHistory,
                onCopyText = { label, value -> viewModel.copyToClipboard(label, value, false) },
                onShowMessage = viewModel::showMessage
            )
            state.statusBannerMessage?.let { bannerText ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, accents.shield.copy(alpha = 0.55f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp, vertical = 20.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.CheckCircle, null, tint = accents.shield, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(bannerText, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onBackground)
                    }
                }
            }
        }
        return
    }

    if (state.showDeviceProtection) {
        DeviceProtectionScreen(
            state = state,
            initialTab = state.deviceProtectionInitialTab,
            onClose = viewModel::closeDeviceProtection,
            onRunDeviceCheck = viewModel::runDeviceSecurityCheck,
            onToggleDeviceChecklistItem = viewModel::toggleDeviceChecklistItem,
            onTogglePermissionReviewed = viewModel::togglePermissionReviewed,
            onToggleUpdateReminder = viewModel::toggleUpdateReminder,
            onTestBiometricPrompt = onTestBiometricPrompt,
            onAddManualAlert = viewModel::addManualAlert,
            onToggleAlertResolved = viewModel::toggleAlertResolved,
            onClearAlerts = viewModel::clearNetworkAlerts,
            onOpenSafetyControls = {
                viewModel.closeDeviceProtection()
                viewModel.selectTab(SentinelTab.SAFETY)
            },
            onShowMessage = viewModel::showMessage
        )
        return
    }

    if (state.showSocOpsCenter) {
        SocOperationsScreen(
            state = state,
            initialTab = state.socOpsInitialTab,
            onClose = viewModel::closeSocOpsCenter,
            onAddIncident = viewModel::addIncident,
            onUpdateIncident = viewModel::updateIncident,
            onDeleteIncident = viewModel::deleteIncident,
            onToggleAlertResolved = viewModel::toggleAlertResolved,
            onClearAlerts = viewModel::clearNetworkAlerts,
            onShowMessage = viewModel::showMessage
        )
        return
    }

    if (state.showThreatCenter) {
        ThreatDetectionScreen(
            state = state,
            onClose = { viewModel.setThreatCenterVisible(false) },
            onUrlChange = viewModel::updateLinkInput,
            onAnalyzeUrl = viewModel::inspectLink,
            onCheckThreatIntel = viewModel::checkThreatIntelligence,
            onQuickFirewallRule = { host, action ->
                viewModel.addFirewallRule(host, action, "Added from Threat Detection Center")
            },
            onClearAlerts = viewModel::clearNetworkAlerts,
            onPaste = viewModel::pasteFromClipboard,
            onCopyText = { label, value -> viewModel.copyToClipboard(label, value, false) },
            onShowMessage = viewModel::showMessage
        )
        return
    }

    if (state.selectedTab != SentinelTab.HOME) {
        BackHandler { viewModel.selectTab(SentinelTab.HOME) }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            floatingActionButton = {
                if (state.selectedTab == SentinelTab.VAULT) {
                    FloatingActionButton(
                        onClick = { viewModel.openEditor(defaultType = VaultEntryType.LOGIN) },
                        containerColor = accents.shield,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.testTag("vault_fab_add")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Add encrypted entry")
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    SentinelBottomBar(
                        selectedTab = state.selectedTab,
                        onSelectTab = viewModel::selectTab
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    SentinelNavRail(
                        selectedTab = state.selectedTab,
                        onSelectTab = viewModel::selectTab
                    )
                }

                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 760.dp)
                    ) {
                        when (state.selectedTab) {
                            SentinelTab.HOME -> HomeScreen(
                                state = state,
                                onNavigate = viewModel::selectTab,
                                onRunManualScan = viewModel::runManualSecurityScan,
                                onOpenGenerator = { viewModel.setGeneratorSheetVisible(true) },
                                onOpenBankingGuide = { viewModel.setBankingGuideVisible(true) },
                                onOpenEmergencyGuide = { viewModel.setEmergencySheetVisible(true) },
                                onOpenBackupSheet = { viewModel.openBackupCenter(0) },
                                onOpenThreatCenter = { viewModel.setThreatCenterVisible(true) },
                                onOpenSocOps = { tab -> viewModel.openSocOpsCenter(tab) },
                                onOpenDeviceProtection = { tab -> viewModel.openDeviceProtection(tab) },
                                onLockOrSetupPin = viewModel::lockNow,
                                onShowMessage = viewModel::showMessage
                            )
                            SentinelTab.FIREWALL -> FirewallScreen(
                                state = state,
                                onToggleEnabled = viewModel::toggleFirewallEnabled,
                                onInputChange = viewModel::updateFirewallInput,
                                onEvaluate = viewModel::evaluateUrlWithFirewall,
                                onPaste = viewModel::pasteFromClipboard,
                                onAddRule = viewModel::addFirewallRule,
                                onClearRuleError = viewModel::clearFirewallRuleError,
                                onEditRule = viewModel::editFirewallRule,
                                onToggleRule = viewModel::toggleFirewallRule,
                                onDeleteRule = viewModel::deleteFirewallRule,
                                onClearEvents = viewModel::clearFirewallEvents,
                                onDismissBlockedWarning = viewModel::dismissBlockedWarning,
                                onShowMessage = viewModel::showMessage
                            )
                            SentinelTab.NETWORK -> NetworkScreen(
                                state = state,
                                onLinkInputChange = viewModel::updateLinkInput,
                                onInspectLink = viewModel::inspectLink,
                                onRecordNetworkCheck = viewModel::recordNetworkCheck,
                                onSaveDnsPreference = viewModel::saveDnsPreference,
                                onCopyDnsHostname = { host -> viewModel.copyToClipboard("Private DNS hostname", host, false) },
                                onClearNetworkAlerts = viewModel::clearNetworkAlerts,
                                onQuickAddFirewallRule = { host, action -> viewModel.addFirewallRule(host, action, "Added from Network Center") },
                                onPaste = viewModel::pasteFromClipboard,
                                onClearLinkHistory = viewModel::clearLinkHistory,
                                onToggleWifiItem = viewModel::toggleWifiChecklistItem,
                                onShowMessage = viewModel::showMessage
                            )
                            SentinelTab.VAULT -> VaultScreen(
                                state = state,
                                onSearchChange = viewModel::updateSearchQuery,
                                onSelectFilter = viewModel::selectFilter,
                                onToggleFavoritesOnly = viewModel::toggleFavoritesOnly,
                                onOpenNewEntry = { type -> viewModel.openEditor(defaultType = type) },
                                onEditEntry = { entry -> viewModel.openEditor(entry = entry) },
                                onToggleFavorite = viewModel::toggleFavorite,
                                onCopySecret = viewModel::copyToClipboard,
                                onSaveQuickNote = viewModel::saveQuickNote,
                                onOpenGenerator = { viewModel.setGeneratorSheetVisible(true) },
                                onLockOrSetupPin = viewModel::lockNow
                            )
                            SentinelTab.SAFETY -> SafetyScreen(
                                state = state,
                                onToggleSafetyItem = viewModel::toggleSafetyItem,
                                onToggleTwoFactorAccount = viewModel::toggleTwoFactorAccount,
                                onTogglePrivacyItem = viewModel::togglePrivacyChecklistItem,
                                onToggleUpdateReminder = viewModel::toggleUpdateReminder,
                                onOpenBankingGuide = { viewModel.setBankingGuideVisible(true) },
                                onStartCreatePin = viewModel::startCreatePinFlow,
                                onStartRemovePin = viewModel::startRemovePinFlow,
                                biometricAvailable = biometricStatus.isReady,
                                biometricStatusLabel = biometricStatus.label,
                                onToggleBiometricUnlock = viewModel::toggleBiometricUnlock,
                                onToggleScreenCaptureBlocked = viewModel::toggleScreenCaptureBlocked,
                                onSetAutoLockTimeout = viewModel::setAutoLockTimeout,
                                onSetClipboardClearSeconds = viewModel::setClipboardClearSeconds,
                                onRotateKey = viewModel::rotateEncryptionKey,
                                onPurgeVault = viewModel::purgeVault,
                                onShowMessage = viewModel::showMessage
                            )
                        }

                        val bannerText = when {
                            state.clipboardCountdownSec > 0 ->
                                "Secret copied — auto-clears in ${state.clipboardCountdownSec}s"
                            else -> state.statusBannerMessage
                        }
                        androidx.compose.animation.AnimatedVisibility(
                            visible = bannerText != null,
                            enter = fadeIn() + slideInVertically { it },
                            exit = fadeOut() + slideOutVertically { it },
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 20.dp, vertical = 14.dp)
                        ) {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = RoundedCornerShape(999.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (state.clipboardCountdownSec > 0) {
                                        accents.cyan.copy(alpha = 0.5f)
                                    } else {
                                        accents.shield.copy(alpha = 0.5f)
                                    }
                                ),
                                shadowElevation = 6.dp
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = if (state.clipboardCountdownSec > 0) {
                                            Icons.Filled.Timer
                                        } else {
                                            Icons.Filled.CheckCircle
                                        },
                                        contentDescription = null,
                                        tint = if (state.clipboardCountdownSec > 0) accents.cyan else accents.shield,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = bannerText.orEmpty(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onBackground
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.editorVisible) {
        SecretEditorSheet(
            existingEntry = state.editingEntry,
            defaultType = state.editorDefaultType,
            prefillSecret = state.editorPrefillSecret,
            onDismiss = viewModel::closeEditor,
            onSave = viewModel::saveEntry,
            onDelete = viewModel::deleteEntry,
            onGenerateSecret = { SecretGenerator.generate(state.passwordConfig) }
        )
    }

    if (state.showGeneratorSheet) {
        PasswordGeneratorSheet(
            config = state.passwordConfig,
            generatedSecret = state.generatedSecret,
            onConfigChange = viewModel::updatePasswordConfig,
            onRegenerate = viewModel::regenerateSecret,
            onCopy = { secret -> viewModel.copyToClipboard("generated secret", secret, true) },
            onUseAsLogin = viewModel::useGeneratedSecretInNewLogin,
            onDismiss = { viewModel.setGeneratorSheetVisible(false) }
        )
    }

    if (state.showBankingGuideSheet) {
        BankingSafetySheet(onDismiss = { viewModel.setBankingGuideVisible(false) })
    }

    if (state.showEmergencySheet) {
        EmergencyInstructionsSheet(onDismiss = { viewModel.setEmergencySheetVisible(false) })
    }

    if (state.showBackupSheet) {
        BackupRestoreSheet(
            existingEntriesCount = state.snapshot.entries.size,
            existingRulesCount = state.snapshot.firewallRules.size,
            onGenerateExport = viewModel::exportBackupJson,
            onGenerateFirewallRulesExport = viewModel::exportFirewallRulesJson,
            onValidateBackup = viewModel::validateBackupJson,
            onCopyBackup = { json -> viewModel.copyToClipboard("SentinelX backup", json, false) },
            onRestoreJson = { json, replaceExisting -> viewModel.restoreBackupJson(json, replaceExisting) },
            onShowMessage = viewModel::showMessage,
            onDismiss = { viewModel.setBackupSheetVisible(false) }
        )
    }
}

private fun tabIcons(tab: SentinelTab) = when (tab) {
    SentinelTab.HOME -> Icons.Filled.Shield to Icons.Outlined.Shield
    SentinelTab.FIREWALL -> Icons.Filled.Policy to Icons.Outlined.Policy
    SentinelTab.NETWORK -> Icons.Filled.Wifi to Icons.Outlined.Wifi
    SentinelTab.VAULT -> Icons.Filled.Lock to Icons.Outlined.Lock
    SentinelTab.SAFETY -> Icons.Filled.CheckCircle to Icons.Outlined.CheckCircle
}

@Composable
private fun SentinelBottomBar(
    selectedTab: SentinelTab,
    onSelectTab: (SentinelTab) -> Unit
) {
    val accents = SentinelTheme.accents
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(0.5.dp, accents.borderSoft)
    ) {
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            windowInsets = WindowInsets.navigationBars
        ) {
            SentinelTab.entries.forEach { tab ->
                val (selectedIcon, unselectedIcon) = tabIcons(tab)
                val selected = tab == selectedTab
                NavigationBarItem(
                    selected = selected,
                    onClick = { onSelectTab(tab) },
                    icon = {
                        Icon(
                            imageVector = if (selected) selectedIcon else unselectedIcon,
                            contentDescription = tab.label
                        )
                    },
                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = accents.shield,
                        selectedTextColor = accents.shield,
                        indicatorColor = accents.shieldContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    ),
                    modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
                )
            }
        }
    }
}

@Composable
private fun SentinelNavRail(
    selectedTab: SentinelTab,
    onSelectTab: (SentinelTab) -> Unit
) {
    val accents = SentinelTheme.accents
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        SentinelTab.entries.forEach { tab ->
            val (selectedIcon, unselectedIcon) = tabIcons(tab)
            val selected = tab == selectedTab
            NavigationRailItem(
                selected = selected,
                onClick = { onSelectTab(tab) },
                icon = {
                    Icon(
                        imageVector = if (selected) selectedIcon else unselectedIcon,
                        contentDescription = tab.label
                    )
                },
                label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationRailItemDefaults.colors(
                    selectedIconColor = accents.shield,
                    selectedTextColor = accents.shield,
                    indicatorColor = accents.shieldContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                modifier = Modifier.testTag("rail_tab_${tab.name.lowercase()}")
            )
        }
    }
}
