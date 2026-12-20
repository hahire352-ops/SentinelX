package com.sentinelx.app

import android.app.Application
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class SentinelTab(val label: String) {
    HOME("SOC"),
    FIREWALL("Firewall"),
    NETWORK("Network"),
    VAULT("Vault"),
    SAFETY("Safety")
}

enum class PinFlowMode {
    NONE,
    CREATE,
    CONFIRM,
    VERIFY_TO_REMOVE
}

data class SafetyChecklistItem(
    val id: String,
    val title: String,
    val detail: String,
    val group: String
)

data class TwoFactorAccountItem(
    val id: String,
    val name: String,
    val hint: String
)

val DEFAULT_TWO_FACTOR_ACCOUNTS = listOf(
    TwoFactorAccountItem("email", "Email account", "Primary recovery inbox"),
    TwoFactorAccountItem("social", "Social media", "Public identity & DMs"),
    TwoFactorAccountItem("shopping", "Shopping account", "Saved addresses & cards"),
    TwoFactorAccountItem("gaming", "Gaming account", "Purchases & linked wallets"),
    TwoFactorAccountItem("banking", "Banking account", "High-value financial access")
)

val DEFAULT_WIFI_CHECKLIST = listOf(
    SafetyChecklistItem("wifi_wpa3", "Use WPA3 or WPA2-AES at home", "Avoid WEP or open unencrypted home networks.", "Wi-Fi"),
    SafetyChecklistItem("wifi_autojoin", "Disable auto-join for open Wi-Fi", "Prevent connecting to rogue evil-twin hotspots automatically.", "Wi-Fi"),
    SafetyChecklistItem("wifi_router_pw", "Change default router admin password", "Replace factory credentials with a strong unique password.", "Wi-Fi"),
    SafetyChecklistItem("wifi_guest_net", "Isolate visitors on a guest network", "Keep smart-home gadgets and guests off your primary Wi-Fi.", "Wi-Fi"),
    SafetyChecklistItem("wifi_firmware", "Check router firmware updates", "Install vendor security patches regularly to close router flaws.", "Wi-Fi"),
    SafetyChecklistItem("wifi_no_banking", "Avoid banking on public Wi-Fi", "Switch to cellular data or a trusted VPN before sensitive logins.", "Wi-Fi")
)

val DEFAULT_PRIVACY_CHECKLIST = listOf(
    SafetyChecklistItem("priv_no_otp", "Never store OTP, UPI PIN, or CVV", "Keep one-time verification codes out of notes and chats.", "Privacy"),
    SafetyChecklistItem("priv_app_tracking", "Limit background location & mic", "Set sensitive permissions to Only while using the app.", "Privacy"),
    SafetyChecklistItem("priv_lockscreen", "Hide sensitive lock-screen previews", "Prevent OTPs and alerts from appearing on a locked screen.", "Privacy"),
    SafetyChecklistItem("priv_backups", "Review encrypted backups regularly", "Store recovery codes offline away from cloud photo libraries.", "Privacy")
)

val DEFAULT_DEVICE_CHECKLIST = listOf(
    SafetyChecklistItem("dev_unknown_apps", "Disable unknown app installs", "Turn off 'Install unknown apps' for browsers and messaging apps.", "App Safety"),
    SafetyChecklistItem("dev_play_protect", "Keep Google Play Protect active", "Run Play Store > Play Protect scans periodically for risky apps.", "App Safety"),
    SafetyChecklistItem("dev_os_updates", "Check Android security updates", "Install monthly OS and security patches from Settings > System.", "Updates"),
    SafetyChecklistItem("dev_screen_lock", "Enable strong screen lock & biometrics", "Use a 6+ digit PIN or passphrase with fingerprint/face unlock.", "Lock"),
    SafetyChecklistItem("dev_safe_sources", "Install apps only from official stores", "Avoid APKs shared through SMS, email, or chat links.", "App Safety"),
    SafetyChecklistItem("dev_privacy_dots", "Watch camera & mic indicators", "Verify why an app triggers the green privacy dot in the status bar.", "Privacy"),
    SafetyChecklistItem("dev_lock_notifs", "Hide sensitive lock-screen notifications", "Keep OTPs, bank alerts, and messages private while locked.", "Privacy")
)

data class PermissionReviewGuide(
    val id: String,
    val title: String,
    val riskSummary: String,
    val recommendedSetting: String
)

val DEFAULT_PERMISSION_GUIDES = listOf(
    PermissionReviewGuide(
        id = "perm_camera",
        title = "Camera",
        riskSummary = "Allows photos, video calls, and QR scanning. Background access is rarely needed.",
        recommendedSetting = "Use 'Only while using the app' or 'Ask every time'."
    ),
    PermissionReviewGuide(
        id = "perm_mic",
        title = "Microphone",
        riskSummary = "Allows voice calls and audio recording. Revoke from games, calculators, or wallpaper apps.",
        recommendedSetting = "Use 'Only while using the app' and watch the green mic indicator."
    ),
    PermissionReviewGuide(
        id = "perm_location",
        title = "Location",
        riskSummary = "Tracks precise or approximate position. Only maps and ride apps usually need precise access.",
        recommendedSetting = "Choose 'Approximate' or 'Don't allow' unless essential."
    ),
    PermissionReviewGuide(
        id = "perm_contacts",
        title = "Contacts",
        riskSummary = "Exposes phone numbers and emails of everyone you know. Scammers abuse contact harvesting.",
        recommendedSetting = "Allow only for trusted phone, messaging, or email apps."
    )
)

val DEFAULT_SAFETY_ITEMS = listOf(
    SafetyChecklistItem(
        id = "android_updates",
        title = "Install Android and security updates",
        detail = "Keep OS security patches current to close known exploits.",
        group = "Device Hygiene"
    ),
    SafetyChecklistItem(
        id = "screen_lock",
        title = "Use a strong phone screen lock",
        detail = "Prefer a 6+ digit PIN or alphanumeric passphrase plus biometrics.",
        group = "Device Hygiene"
    ),
    SafetyChecklistItem(
        id = "trusted_sources",
        title = "Install apps only from trusted sources",
        detail = "Avoid sideloaded APKs sent over messaging apps or SMS links.",
        group = "Device Hygiene"
    ),
    SafetyChecklistItem(
        id = "app_permissions",
        title = "Review app permissions periodically",
        detail = "Revoke SMS, accessibility, mic, or overlay access you don't need.",
        group = "Device Hygiene"
    ),
    SafetyChecklistItem(
        id = "unique_passwords",
        title = "Use a unique password for each account",
        detail = "Never reuse passwords across sites; use the SentinelX generator.",
        group = "Account Defense"
    ),
    SafetyChecklistItem(
        id = "two_factor_auth",
        title = "Turn on two-factor authentication",
        detail = "Enable authenticator-app or passkey 2FA on email and banking.",
        group = "Account Defense"
    ),
    SafetyChecklistItem(
        id = "bank_alerts",
        title = "Enable bank transaction alerts",
        detail = "Get instant SMS/push alerts for debits, logins, and card charges.",
        group = "Banking & UPI Safety"
    ),
    SafetyChecklistItem(
        id = "never_share_otp",
        title = "Never share OTP, UPI PIN or CVV",
        detail = "No bank, courier, or support agent ever needs a verification code.",
        group = "Banking & UPI Safety"
    ),
    SafetyChecklistItem(
        id = "verify_payee",
        title = "Verify payee name and amount before paying",
        detail = "Confirm the recipient handle before approving any UPI collect request.",
        group = "Banking & UPI Safety"
    ),
    SafetyChecklistItem(
        id = "avoid_public_wifi",
        title = "Avoid banking on public Wi-Fi",
        detail = "Use mobile data or a trusted network for financial transactions.",
        group = "Banking & UPI Safety"
    )
)

data class SentinelUiState(
    val isLoading: Boolean = true,
    val isLocked: Boolean = false,
    val startupError: String? = null,
    val selectedTab: SentinelTab = SentinelTab.HOME,
    val snapshot: VaultSnapshot = VaultSnapshot(),
    val searchQuery: String = "",
    val selectedFilter: VaultEntryType? = null,
    val favoritesOnly: Boolean = false,
    val latestLinkAssessment: LinkAssessment? = null,
    val latestNetworkFirewallEvaluation: FirewallEvaluation? = null,
    val linkInput: String = "",
    val firewallInput: String = "",
    val latestFirewallEvaluation: FirewallEvaluation? = null,
    val blockedWarningEvaluation: FirewallEvaluation? = null,
    val firewallRuleError: String? = null,
    val passwordConfig: PasswordConfig = PasswordConfig(),
    val generatedSecret: String = "",
    val clipboardCountdownSec: Int = 0,
    val statusBannerMessage: String? = null,
    val pinFlowMode: PinFlowMode = PinFlowMode.NONE,
    val pendingPin: String = "",
    val pinError: String? = null,
    val auditReport: AuditReport = SecurityAuditor.audit(emptyList(), SecuritySettings()),
    val lastManualScanSummary: String? = null,
    val showGeneratorSheet: Boolean = false,
    val showBankingGuideSheet: Boolean = false,
    val showEmergencySheet: Boolean = false,
    val showBackupSheet: Boolean = false,
    val showThreatCenter: Boolean = false,
    val showSocOpsCenter: Boolean = false,
    val socOpsInitialTab: Int = 0,
    val showDeviceProtection: Boolean = false,
    val deviceProtectionInitialTab: Int = 0,
    val showBackupCenter: Boolean = false,
    val backupCenterInitialTab: Int = 0,
    val threatIntelResult: ThreatIntelResult? = null,
    val threatIntelLoading: Boolean = false,
    val editorVisible: Boolean = false,
    val editingEntry: VaultEntry? = null,
    val editorDefaultType: VaultEntryType = VaultEntryType.LOGIN,
    val editorPrefillSecret: String = ""
) {
    val filteredEntries: List<VaultEntry>
        get() = snapshot.entries.filter { entry ->
            val matchesType = selectedFilter == null || entry.type == selectedFilter
            val matchesFav = !favoritesOnly || entry.isFavorite
            val q = searchQuery.trim().lowercase()
            val matchesQuery = q.isEmpty() ||
                entry.title.lowercase().contains(q) ||
                entry.accountOrIdentifier.lowercase().contains(q) ||
                entry.tag.lowercase().contains(q) ||
                entry.endpointOrExpiry.lowercase().contains(q)
            matchesType && matchesFav && matchesQuery
        }.sortedWith(
            compareByDescending<VaultEntry> { it.isFavorite }
                .thenByDescending { it.updatedAtMillis }
        )

    val safetyCheckedCount: Int
        get() = DEFAULT_SAFETY_ITEMS.count { it.id in snapshot.settings.checkedSafetyIds }

    val wifiCheckedCount: Int
        get() = DEFAULT_WIFI_CHECKLIST.count { it.id in snapshot.settings.checkedWifiIds }

    val privacyCheckedCount: Int
        get() = DEFAULT_PRIVACY_CHECKLIST.count { it.id in snapshot.settings.checkedPrivacyIds }

    val twoFactorCount: Int
        get() = DEFAULT_TWO_FACTOR_ACCOUNTS.count { it.id in snapshot.settings.enabledTwoFactorIds }
}

class SentinelViewModel(
    application: Application,
    private val vault: SecureVault,
    private val threatIntelProvider: ThreatIntelligenceProvider = UnconfiguredThreatIntelProvider()
) : AndroidViewModel(application) {

    constructor(application: Application) : this(application, SecureVault(application), UnconfiguredThreatIntelProvider())

    private val _uiState = MutableStateFlow(SentinelUiState())
    val uiState: StateFlow<SentinelUiState> = _uiState.asStateFlow()

    private var clipboardJob: Job? = null
    private var statusMessageJob: Job? = null
    private var lastBackgroundedAtMillis: Long = 0L

    init {
        loadInitialVault()
    }

    private fun loadInitialVault() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, startupError = null) }
            val result = withContext(Dispatchers.IO) {
                runCatching { vault.loadVault() }
            }
            val loaded = result.getOrElse { err ->
                val generated = runCatching { SecretGenerator.generate(PasswordConfig()) }.getOrDefault("")
                val fallbackSnapshot = VaultSnapshot()
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        isLocked = false,
                        startupError = err.message ?: "Local vault initialization failed.",
                        snapshot = fallbackSnapshot,
                        generatedSecret = generated,
                        auditReport = SecurityAuditor.audit(emptyList(), fallbackSnapshot.settings)
                    )
                }
                return@launch
            }
            val generated = runCatching { SecretGenerator.generate(PasswordConfig()) }.getOrDefault("")
            val report = SecurityAuditor.audit(loaded.entries, loaded.settings)
            _uiState.update {
                it.copy(
                    isLoading = false,
                    isLocked = loaded.settings.hasPin,
                    startupError = null,
                    snapshot = loaded,
                    generatedSecret = generated,
                    auditReport = report
                )
            }
        }
    }

    fun retryStartup() {
        loadInitialVault()
    }

    fun dismissStartupError() {
        _uiState.update { it.copy(startupError = null, isLoading = false, isLocked = false) }
    }

    fun selectTab(tab: SentinelTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectFilter(type: VaultEntryType?) {
        _uiState.update {
            it.copy(selectedFilter = if (it.selectedFilter == type) null else type)
        }
    }

    fun toggleFavoritesOnly() {
        _uiState.update { it.copy(favoritesOnly = !it.favoritesOnly) }
    }

    fun openEditor(
        entry: VaultEntry? = null,
        defaultType: VaultEntryType = VaultEntryType.LOGIN,
        prefillSecret: String = ""
    ) {
        _uiState.update {
            it.copy(
                editorVisible = true,
                editingEntry = entry,
                editorDefaultType = entry?.type ?: defaultType,
                editorPrefillSecret = prefillSecret
            )
        }
    }

    fun closeEditor() {
        _uiState.update {
            it.copy(editorVisible = false, editingEntry = null, editorPrefillSecret = "")
        }
    }

    fun setGeneratorSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showGeneratorSheet = visible) }
    }

    fun setBankingGuideVisible(visible: Boolean) {
        _uiState.update { it.copy(showBankingGuideSheet = visible) }
    }

    fun setEmergencySheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showEmergencySheet = visible) }
    }

    fun setBackupSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showBackupSheet = visible) }
    }

    fun setThreatCenterVisible(visible: Boolean) {
        _uiState.update { it.copy(showThreatCenter = visible) }
    }

    fun openSocOpsCenter(initialTab: Int = 0) {
        _uiState.update { it.copy(showSocOpsCenter = true, socOpsInitialTab = initialTab.coerceIn(0, 3)) }
    }

    fun closeSocOpsCenter() {
        _uiState.update { it.copy(showSocOpsCenter = false) }
    }

    fun openDeviceProtection(initialTab: Int = 0) {
        _uiState.update { it.copy(showDeviceProtection = true, deviceProtectionInitialTab = initialTab.coerceIn(0, 3)) }
    }

    fun closeDeviceProtection() {
        _uiState.update { it.copy(showDeviceProtection = false) }
    }

    fun openBackupCenter(initialTab: Int = 0) {
        _uiState.update { it.copy(showBackupCenter = true, backupCenterInitialTab = initialTab.coerceIn(0, 3)) }
    }

    fun closeBackupCenter() {
        _uiState.update { it.copy(showBackupCenter = false) }
    }

    fun checkThreatIntelligence(rawUrl: String = _uiState.value.linkInput) {
        val sanitized = ThreatReportBuilder.sanitizeUrlForLookup(rawUrl)
        if (sanitized == null) {
            _uiState.update {
                it.copy(
                    threatIntelLoading = false,
                    threatIntelResult = ThreatIntelResult(
                        providerName = threatIntelProvider.providerName,
                        status = ThreatIntelStatus.ERROR,
                        summary = "Cannot query live threat intelligence for a malformed or unsafe URL. Only valid http:// or https:// hostnames are accepted.",
                        sanitizedTarget = ""
                    )
                )
            }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(threatIntelLoading = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching { threatIntelProvider.lookupOriginOnly(sanitized) }.getOrElse { err ->
                    ThreatIntelResult(
                        providerName = threatIntelProvider.providerName,
                        status = ThreatIntelStatus.ERROR,
                        summary = err.message ?: "Threat intelligence lookup failed.",
                        sanitizedTarget = sanitized
                    )
                }
            }
            _uiState.update { it.copy(threatIntelLoading = false, threatIntelResult = result) }
        }
    }

    fun saveEntry(entry: VaultEntry) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val now = System.currentTimeMillis()
            val updatedEntries = if (current.entries.any { it.id == entry.id }) {
                current.entries.map { if (it.id == entry.id) entry.copy(updatedAtMillis = now) else it }
            } else {
                current.entries + entry.copy(createdAtMillis = now, updatedAtMillis = now)
            }
            val result = withContext(Dispatchers.IO) {
                runCatching { vault.saveSnapshot(current.copy(entries = updatedEntries)) }
            }
            result.onSuccess { saved ->
                applySnapshot(saved)
                closeEditor()
                showTransientStatus("Encrypted & saved to vault")
            }.onFailure {
                showTransientStatus("Could not encrypt & save entry")
            }
        }
    }

    fun saveQuickNote(noteText: String) {
        val clean = noteText.trim()
        if (clean.isEmpty()) return
        val title = clean.lineSequence().firstOrNull()?.take(36)?.trim()
            ?.takeIf { it.isNotEmpty() } ?: "Private Note"
        saveEntry(
            VaultEntry(
                type = VaultEntryType.SECURE_NOTE,
                title = title,
                secretValue = clean,
                tag = "Note"
            )
        )
    }

    fun toggleFavorite(entryId: String) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val updatedEntries = current.entries.map {
                if (it.id == entryId) it.copy(isFavorite = !it.isFavorite) else it
            }
            persistSnapshot(current.copy(entries = updatedEntries))
        }
    }

    fun deleteEntry(entryId: String) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val updatedEntries = current.entries.filterNot { it.id == entryId }
            val result = withContext(Dispatchers.IO) {
                runCatching { vault.saveSnapshot(current.copy(entries = updatedEntries)) }
            }
            result.onSuccess { saved ->
                applySnapshot(saved)
                closeEditor()
                showTransientStatus("Entry shredded from vault")
            }.onFailure {
                showTransientStatus("Could not delete entry")
            }
        }
    }

    fun updateLinkInput(raw: String) {
        _uiState.update {
            it.copy(
                linkInput = raw,
                latestLinkAssessment = if (raw.isBlank()) null else it.latestLinkAssessment,
                latestNetworkFirewallEvaluation = if (raw.isBlank()) null else it.latestNetworkFirewallEvaluation
            )
        }
    }

    fun inspectLink(rawInput: String = _uiState.value.linkInput): FirewallEvaluation {
        val current = _uiState.value.snapshot
        val assessment = LinkChecker.assess(rawInput)
        val fwEvaluation = LocalFirewall.evaluate(
            rawUrl = rawInput,
            enabled = current.settings.firewallEnabled,
            rules = current.firewallRules
        )
        _uiState.update {
            it.copy(
                linkInput = rawInput,
                latestLinkAssessment = assessment,
                latestNetworkFirewallEvaluation = fwEvaluation
            )
        }
        val trimmed = rawInput.trim()
        if (trimmed.isNotBlank()) {
            val hostLabel = fwEvaluation.host.ifBlank { assessment.host }.ifBlank { trimmed.take(40) }
            ScanHistory.save(
                getApplication(),
                "Network HTTPS check",
                "$hostLabel — ${fwEvaluation.decision.label} / ${assessment.label} (risk ${assessment.riskScore}/100)"
            )
            val newAlerts = buildList {
                if (fwEvaluation.isMalformedOrUnsafeScheme) {
                    add(
                        NetworkAlert(
                            title = "Unsafe URL or scheme blocked",
                            detail = fwEvaluation.reason,
                            severity = NetworkAlertSeverity.HIGH,
                            host = hostLabel
                        )
                    )
                } else if (fwEvaluation.decision == FirewallDecision.BLOCKED) {
                    add(
                        NetworkAlert(
                            title = "Blocked domain requested",
                            detail = fwEvaluation.reason,
                            severity = NetworkAlertSeverity.HIGH,
                            host = hostLabel
                        )
                    )
                } else if (trimmed.lowercase().startsWith("http://")) {
                    add(
                        NetworkAlert(
                            title = "Insecure HTTP link detected",
                            detail = "$hostLabel uses unencrypted HTTP. Prefer HTTPS before signing in.",
                            severity = NetworkAlertSeverity.WARNING,
                            host = hostLabel
                        )
                    )
                } else if (assessment.risky) {
                    add(
                        NetworkAlert(
                            title = "Suspicious URL pattern",
                            detail = assessment.flags.firstOrNull()?.title ?: "Review this domain carefully.",
                            severity = NetworkAlertSeverity.WARNING,
                            host = hostLabel
                        )
                    )
                }
            }

            viewModelScope.launch {
                val latest = _uiState.value.snapshot
                val record = LinkCheckRecord(
                    rawUrl = assessment.rawInput,
                    host = hostLabel,
                    label = assessment.label,
                    riskScore = assessment.riskScore,
                    risky = assessment.risky || fwEvaluation.decision == FirewallDecision.BLOCKED
                )
                val updatedHistory = listOf(record) + latest.linkHistory.filterNot {
                    it.rawUrl.equals(record.rawUrl, ignoreCase = true)
                }.take(14)
                val updatedAlerts = (newAlerts + latest.networkAlerts).take(50)
                persistSnapshot(
                    latest.copy(
                        linkHistory = updatedHistory,
                        networkAlerts = updatedAlerts,
                        settings = latest.settings.copy(lastNetworkCheckMillis = System.currentTimeMillis())
                    )
                )
            }
        }
        return fwEvaluation
    }

    fun recordNetworkCheck(status: NetworkStatus) {
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            val alert = when {
                !status.isConnected -> NetworkAlert(
                    title = "Device is offline",
                    detail = "No active internet transport reported by Android.",
                    severity = NetworkAlertSeverity.INFO
                )
                status.connectionType == ConnectionType.WIFI && !status.isVpnTransportActive -> NetworkAlert(
                    title = "Wi-Fi without active VPN",
                    detail = "Avoid banking or sensitive logins on untrusted Wi-Fi networks.",
                    severity = NetworkAlertSeverity.WARNING
                )
                else -> null
            }
            val updatedAlerts = if (alert != null) {
                (listOf(alert) + latest.networkAlerts).take(50)
            } else {
                latest.networkAlerts
            }
            persistSnapshot(
                latest.copy(
                    networkAlerts = updatedAlerts,
                    settings = latest.settings.copy(lastNetworkCheckMillis = System.currentTimeMillis())
                )
            )
            showTransientStatus("Network status checked")
        }
    }

    fun saveDnsPreference(provider: DnsProviderPreset, customHostname: String): String? {
        val cleanHost = if (provider == DnsProviderPreset.CUSTOM) {
            LocalFirewall.normalizeDomain(customHostname)
        } else {
            ""
        }
        if (provider == DnsProviderPreset.CUSTOM && !LocalFirewall.isValidDomain(cleanHost)) {
            return "Enter a valid DNS hostname (e.g. dns.example.com)."
        }
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            persistSnapshot(
                latest.copy(
                    settings = latest.settings.copy(
                        preferredDnsProvider = provider.name,
                        customDnsHostname = cleanHost
                    )
                )
            )
            showTransientStatus("Saved DNS preference: ${provider.label}")
        }
        return null
    }

    fun clearNetworkAlerts() {
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            persistSnapshot(latest.copy(networkAlerts = emptyList()))
            showTransientStatus("Security alert history cleared")
        }
    }

    fun toggleAlertResolved(alertId: String) {
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            val updated = latest.networkAlerts.map { alert ->
                if (alert.id == alertId) alert.copy(resolved = !alert.resolved) else alert
            }
            persistSnapshot(latest.copy(networkAlerts = updated))
        }
    }

    fun addManualAlert(title: String, detail: String, severity: NetworkAlertSeverity) {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            val alert = NetworkAlert(
                title = cleanTitle,
                detail = detail.trim(),
                severity = severity
            )
            persistSnapshot(latest.copy(networkAlerts = (listOf(alert) + latest.networkAlerts).take(50)))
            showTransientStatus("Alert logged")
        }
    }

    // --- Incident Management ---
    fun addIncident(title: String, description: String, severity: SocSeverity): Boolean {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return false
        val now = System.currentTimeMillis()
        val incident = SecurityIncident(
            title = cleanTitle,
            description = description.trim(),
            severity = severity,
            status = IncidentStatus.OPEN,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        ScanHistory.save(getApplication(), "Incident created (${severity.label})", cleanTitle)
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            persistSnapshot(latest.copy(incidents = (listOf(incident) + latest.incidents).take(100)))
            showTransientStatus("Incident logged: $cleanTitle")
        }
        return true
    }

    fun updateIncident(
        id: String,
        title: String,
        description: String,
        severity: SocSeverity,
        status: IncidentStatus
    ): Boolean {
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return false
        val now = System.currentTimeMillis()
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            val updated = latest.incidents.map { inc ->
                if (inc.id == id) {
                    inc.copy(
                        title = cleanTitle,
                        description = description.trim(),
                        severity = severity,
                        status = status,
                        updatedAtMillis = now
                    )
                } else inc
            }
            persistSnapshot(latest.copy(incidents = updated))
            showTransientStatus("Incident updated (${status.label})")
        }
        return true
    }

    fun deleteIncident(id: String) {
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            persistSnapshot(latest.copy(incidents = latest.incidents.filterNot { it.id == id }))
            showTransientStatus("Incident deleted")
        }
    }

    fun clearLinkHistory() {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            persistSnapshot(current.copy(linkHistory = emptyList()))
            showTransientStatus("Link check history cleared")
        }
    }

    fun toggleSafetyItem(itemId: String) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val currentSet = current.settings.checkedSafetyIds
            val updatedSet = if (itemId in currentSet) currentSet - itemId else currentSet + itemId
            val updatedSettings = current.settings.copy(checkedSafetyIds = updatedSet)
            persistSnapshot(current.copy(settings = updatedSettings))
        }
    }

    fun toggleTwoFactorAccount(accountId: String) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val currentSet = current.settings.enabledTwoFactorIds
            val updatedSet = if (accountId in currentSet) currentSet - accountId else currentSet + accountId
            persistSnapshot(current.copy(settings = current.settings.copy(enabledTwoFactorIds = updatedSet)))
        }
    }

    fun toggleWifiChecklistItem(itemId: String) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val currentSet = current.settings.checkedWifiIds
            val updatedSet = if (itemId in currentSet) currentSet - itemId else currentSet + itemId
            persistSnapshot(current.copy(settings = current.settings.copy(checkedWifiIds = updatedSet)))
        }
    }

    fun togglePrivacyChecklistItem(itemId: String) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val currentSet = current.settings.checkedPrivacyIds
            val updatedSet = if (itemId in currentSet) currentSet - itemId else currentSet + itemId
            persistSnapshot(current.copy(settings = current.settings.copy(checkedPrivacyIds = updatedSet)))
        }
    }

    fun toggleDeviceChecklistItem(itemId: String) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val currentSet = current.settings.checkedDeviceIds
            val updatedSet = if (itemId in currentSet) currentSet - itemId else currentSet + itemId
            persistSnapshot(current.copy(settings = current.settings.copy(checkedDeviceIds = updatedSet)))
        }
    }

    fun togglePermissionReviewed(permId: String) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val currentSet = current.settings.reviewedPermissionIds
            val updatedSet = if (permId in currentSet) currentSet - permId else currentSet + permId
            persistSnapshot(current.copy(settings = current.settings.copy(reviewedPermissionIds = updatedSet)))
        }
    }

    fun runDeviceSecurityCheck(status: DeviceSecurityStatus) {
        val now = System.currentTimeMillis()
        val lockText = if (status.isScreenLockSecure) "Screen lock secured" else "Screen lock NOT enabled"
        ScanHistory.save(
            getApplication(),
            "Device Protection Check",
            "${status.deviceModel} · Android ${status.androidVersion} · $lockText"
        )
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            persistSnapshot(latest.copy(settings = latest.settings.copy(lastDeviceCheckAtMillis = now)))
            showTransientStatus("Device security check recorded")
        }
    }

    fun toggleUpdateReminder(enabled: Boolean) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            persistSnapshot(current.copy(settings = current.settings.copy(updateReminderEnabled = enabled)))
            showTransientStatus(if (enabled) "Update reminders enabled" else "Update reminders paused")
        }
    }

    // --- Local Firewall Actions ---
    fun updateFirewallInput(raw: String) {
        _uiState.update {
            it.copy(
                firewallInput = raw,
                latestFirewallEvaluation = if (raw.isBlank()) null else it.latestFirewallEvaluation
            )
        }
    }

    fun clearFirewallRuleError() {
        _uiState.update { it.copy(firewallRuleError = null) }
    }

    fun dismissBlockedWarning() {
        _uiState.update { it.copy(blockedWarningEvaluation = null) }
    }

    fun toggleFirewallEnabled(enabled: Boolean) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            persistSnapshot(current.copy(settings = current.settings.copy(firewallEnabled = enabled)))
            showTransientStatus(
                if (enabled) "Local URL filtering enabled" else "Local URL filtering paused"
            )
        }
    }

    fun addFirewallRule(rawDomain: String, action: FirewallRuleAction, note: String = ""): Boolean {
        val domain = LocalFirewall.normalizeDomain(rawDomain)
        if (!LocalFirewall.isValidDomain(domain)) {
            _uiState.update {
                it.copy(firewallRuleError = "Enter a valid domain name (e.g. example.com) without unsafe schemes or spaces.")
            }
            return false
        }
        val current = _uiState.value.snapshot
        val duplicate = current.firewallRules.any {
            it.domain.equals(domain, ignoreCase = true) && it.action == action
        }
        if (duplicate) {
            _uiState.update {
                it.copy(firewallRuleError = "$domain is already in your ${action.label.lowercase()}list.")
            }
            return false
        }
        _uiState.update { it.copy(firewallRuleError = null) }
        val newRule = FirewallRule(domain = domain, action = action, note = note.trim())
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            val updatedRules = listOf(newRule) + latest.firewallRules
            persistSnapshot(latest.copy(firewallRules = updatedRules))
            showTransientStatus("Added $domain to ${action.label.lowercase()}list")
        }
        return true
    }

    fun editFirewallRule(
        ruleId: String,
        rawDomain: String,
        action: FirewallRuleAction,
        enabled: Boolean,
        note: String
    ): String? {
        val domain = LocalFirewall.normalizeDomain(rawDomain)
        if (!LocalFirewall.isValidDomain(domain)) {
            return "Enter a valid domain name (e.g. example.com)."
        }
        val current = _uiState.value.snapshot
        val duplicate = current.firewallRules.any {
            it.id != ruleId && it.domain.equals(domain, ignoreCase = true) && it.action == action
        }
        if (duplicate) {
            return "$domain already exists in your ${action.label.lowercase()}list."
        }
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            val updated = latest.firewallRules.map { rule ->
                if (rule.id == ruleId) {
                    rule.copy(
                        domain = domain,
                        action = action,
                        enabled = enabled,
                        note = note.trim()
                    )
                } else rule
            }
            persistSnapshot(latest.copy(firewallRules = updated))
            showTransientStatus("Updated rule for $domain")
        }
        return null
    }

    fun toggleFirewallRule(ruleId: String) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val updated = current.firewallRules.map {
                if (it.id == ruleId) it.copy(enabled = !it.enabled) else it
            }
            persistSnapshot(current.copy(firewallRules = updated))
        }
    }

    fun deleteFirewallRule(ruleId: String) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val updated = current.firewallRules.filterNot { it.id == ruleId }
            persistSnapshot(current.copy(firewallRules = updated))
            showTransientStatus("Firewall rule removed")
        }
    }

    fun evaluateUrlWithFirewall(rawUrl: String = _uiState.value.firewallInput): FirewallEvaluation {
        val current = _uiState.value.snapshot
        val evaluation = LocalFirewall.evaluate(
            rawUrl = rawUrl,
            enabled = current.settings.firewallEnabled,
            rules = current.firewallRules
        )
        _uiState.update {
            it.copy(
                firewallInput = rawUrl,
                latestFirewallEvaluation = evaluation,
                blockedWarningEvaluation = if (evaluation.decision == FirewallDecision.BLOCKED) evaluation else null
            )
        }
        if (rawUrl.isNotBlank()) {
            val event = FirewallEvent(
                urlOrDomain = rawUrl.trim(),
                host = evaluation.host.ifBlank { rawUrl.trim() },
                decision = evaluation.decision,
                reason = evaluation.reason
            )
            ScanHistory.save(
                getApplication(),
                "Firewall: ${evaluation.decision.label}",
                "${event.host} — ${evaluation.reason}"
            )
            viewModelScope.launch {
                val latest = _uiState.value.snapshot
                val updatedEvents = listOf(event) + latest.firewallEvents.take(49)
                val updatedSettings = when (evaluation.decision) {
                    FirewallDecision.BLOCKED -> latest.settings.copy(
                        firewallTotalBlocked = latest.settings.firewallTotalBlocked + 1
                    )
                    FirewallDecision.ALLOWED -> latest.settings.copy(
                        firewallTotalAllowed = latest.settings.firewallTotalAllowed + 1
                    )
                    FirewallDecision.WARNED -> latest.settings.copy(
                        firewallTotalWarned = latest.settings.firewallTotalWarned + 1
                    )
                    FirewallDecision.BYPASSED -> latest.settings
                }
                persistSnapshot(
                    latest.copy(
                        settings = updatedSettings,
                        firewallEvents = updatedEvents
                    )
                )
            }
        }
        return evaluation
    }

    fun clearFirewallEvents(resetCounters: Boolean = false) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val updatedSettings = if (resetCounters) {
                current.settings.copy(
                    firewallTotalBlocked = 0,
                    firewallTotalAllowed = 0,
                    firewallTotalWarned = 0
                )
            } else {
                current.settings
            }
            persistSnapshot(
                current.copy(
                    settings = updatedSettings,
                    firewallEvents = emptyList()
                )
            )
            _uiState.update { it.copy(latestFirewallEvaluation = null) }
            showTransientStatus(
                if (resetCounters) "Firewall history & counters cleared"
                else "Firewall history cleared"
            )
        }
    }

    // --- SOC Manual Security Scan & Backup/Restore ---
    fun runManualSecurityScan() {
        val state = _uiState.value
        val device = DeviceSecurityInspector.inspect(getApplication())
        val network = NetworkInspector.inspect(getApplication())
        val audit = SecurityAuditor.audit(state.snapshot.entries, state.snapshot.settings)
        val issues = buildList {
            if (!state.snapshot.settings.hasPin) add("Master PIN unset")
            if (!state.snapshot.settings.screenCaptureBlocked) add("FLAG_SECURE off")
            if (!state.snapshot.settings.firewallEnabled) add("Local filter paused")
            if (!device.isScreenLockSecure) add("OS screen lock off")
            if (audit.reusedEntries.isNotEmpty()) add("${audit.reusedEntries.size} reused secrets")
            if (audit.weakEntries.isNotEmpty()) add("${audit.weakEntries.size} weak secrets")
            if (network.connectionType == ConnectionType.WIFI && !network.isVpnTransportActive) {
                add("Wi-Fi without VPN")
            }
        }
        val summary = if (issues.isEmpty()) {
            "Score ${audit.healthScore}/100 · No local warnings found (offline checks only)."
        } else {
            "Score ${audit.healthScore}/100 · ${issues.size} advisory: ${issues.joinToString(", ")}."
        }
        val now = System.currentTimeMillis()
        ScanHistory.save(getApplication(), "Manual SOC Scan", summary)
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            persistSnapshot(latest.copy(settings = latest.settings.copy(lastManualScanAtMillis = now)))
        }
        _uiState.update { it.copy(auditReport = audit, lastManualScanSummary = summary) }
        showTransientStatus("Manual security scan complete")
    }

    fun exportBackupJson(): String = VaultBackupCodec.exportJson(_uiState.value.snapshot)

    fun exportFirewallRulesJson(): String {
        val current = _uiState.value.snapshot
        val json = BackupCenterV4.exportFirewallRulesJson(current.firewallRules)
        logBackupHistory(
            kind = BackupKind.FIREWALL_RULES,
            action = "Exported",
            summary = "${current.firewallRules.size} firewall rules exported (SHA-256 verified)",
            encrypted = false
        )
        return json
    }

    fun exportIncidentsAlertsJson(): String {
        val current = _uiState.value.snapshot
        val json = BackupCenterV4.exportIncidentsAndAlertsJson(current.incidents, current.networkAlerts)
        logBackupHistory(
            kind = BackupKind.INCIDENTS_ALERTS,
            action = "Exported",
            summary = "${current.incidents.size} incidents & ${current.networkAlerts.size} alerts exported",
            encrypted = false
        )
        return json
    }

    fun exportEncryptedVaultBackup(passphrase: String): Result<String> {
        val current = _uiState.value.snapshot
        val result = BackupCenterV4.exportEncryptedVaultBackup(current, passphrase)
        result.onSuccess {
            val safeNotesCount = current.entries.count { it.type == VaultEntryType.SECURE_NOTE }
            logBackupHistory(
                kind = BackupKind.ENCRYPTED_VAULT,
                action = "Exported",
                summary = "AES-256-GCM ($safeNotesCount notes, ${current.firewallRules.size} rules, ${current.incidents.size} incidents)",
                encrypted = true
            )
            showTransientStatus("Encrypted AES-256-GCM backup created")
        }
        return result
    }

    fun restoreV4Backup(rawJson: String, replaceExisting: Boolean, passphrase: String?) {
        val current = _uiState.value.snapshot
        val result = BackupCenterV4.restoreFromPayload(rawJson, current, replaceExisting, passphrase)
        result.onSuccess { (updated, kind) ->
            val record = BackupHistoryRecord(
                kind = kind,
                action = "Restored",
                fileVersion = BackupCenterV4.FILE_VERSION,
                summary = "${if (replaceExisting) "Replaced" else "Merged"} ${kind.label.lowercase()}",
                encrypted = kind == BackupKind.ENCRYPTED_VAULT
            )
            viewModelScope.launch {
                persistSnapshot(updated.copy(backupHistory = (listOf(record) + updated.backupHistory).take(30)))
                showTransientStatus(
                    if (replaceExisting) "Backup restored (replaced existing data)"
                    else "Backup merged safely"
                )
            }
        }.onFailure { err ->
            showTransientStatus(err.message ?: "Restore failed: invalid or tampered backup")
        }
    }

    fun clearBackupHistory() {
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            persistSnapshot(latest.copy(backupHistory = emptyList()))
            showTransientStatus("Backup history cleared")
        }
    }

    private fun logBackupHistory(kind: BackupKind, action: String, summary: String, encrypted: Boolean) {
        val record = BackupHistoryRecord(
            kind = kind,
            action = action,
            fileVersion = BackupCenterV4.FILE_VERSION,
            summary = summary,
            encrypted = encrypted
        )
        viewModelScope.launch {
            val latest = _uiState.value.snapshot
            persistSnapshot(latest.copy(backupHistory = (listOf(record) + latest.backupHistory).take(30)))
        }
    }

    fun validateBackupJson(rawJson: String): Result<BackupValidationSummary> =
        VaultBackupCodec.validateBackupJson(rawJson)

    fun restoreBackupJson(rawJson: String, replaceExisting: Boolean = false) {
        if (rawJson.isBlank()) {
            showTransientStatus("Paste or import a SentinelX backup JSON first")
            return
        }
        val result = VaultBackupCodec.restoreFromJson(rawJson, _uiState.value.snapshot, replaceExisting)
        result.onSuccess { updated ->
            viewModelScope.launch {
                persistSnapshot(updated)
                _uiState.update { it.copy(showBackupSheet = false) }
                showTransientStatus(
                    if (replaceExisting) "Backup restored (replaced existing data)"
                    else "Backup merged into encrypted vault"
                )
            }
        }.onFailure { err ->
            showTransientStatus(err.message ?: "Invalid backup JSON")
        }
    }

    private suspend fun persistSnapshot(target: VaultSnapshot) {
        val result = withContext(Dispatchers.IO) { runCatching { vault.saveSnapshot(target) } }
        result.onSuccess { saved ->
            applySnapshot(saved)
        }.onFailure {
            showTransientStatus("Could not save changes securely")
        }
    }

    fun updatePasswordConfig(transform: (PasswordConfig) -> PasswordConfig) {
        val newConfig = transform(_uiState.value.passwordConfig)
        val regenerated = SecretGenerator.generate(newConfig)
        _uiState.update { it.copy(passwordConfig = newConfig, generatedSecret = regenerated) }
    }

    fun regenerateSecret() {
        val secret = SecretGenerator.generate(_uiState.value.passwordConfig)
        _uiState.update { it.copy(generatedSecret = secret) }
    }

    fun useGeneratedSecretInNewLogin() {
        val secret = _uiState.value.generatedSecret
        _uiState.update {
            it.copy(
                showGeneratorSheet = false,
                selectedTab = SentinelTab.VAULT,
                editorVisible = true,
                editingEntry = null,
                editorDefaultType = VaultEntryType.LOGIN,
                editorPrefillSecret = secret
            )
        }
    }

    fun copyToClipboard(label: String, value: String, sensitive: Boolean) {
        if (value.isBlank()) return
        val cm = getApplication<Application>()
            .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, value).apply {
            if (sensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                description.extras = PersistableBundle().apply {
                    putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
                }
            }
        }
        cm.setPrimaryClip(clip)

        if (sensitive) {
            val clearAfter = _uiState.value.snapshot.settings.clipboardClearSeconds
            clipboardJob?.cancel()
            clipboardJob = viewModelScope.launch {
                for (remaining in clearAfter downTo 1) {
                    _uiState.update { it.copy(clipboardCountdownSec = remaining) }
                    delay(1000L)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    cm.clearPrimaryClip()
                } else {
                    cm.setPrimaryClip(ClipData.newPlainText("", ""))
                }
                _uiState.update { it.copy(clipboardCountdownSec = 0) }
                showTransientStatus("Clipboard auto-cleared")
            }
        } else {
            showTransientStatus("Copied $label")
        }
    }

    fun pasteFromClipboard(): String? {
        return runCatching {
            val cm = getApplication<Application>()
                .getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = cm.primaryClip ?: return@runCatching null
            if (clip.itemCount == 0) return@runCatching null
            clip.getItemAt(0)?.coerceToText(getApplication())?.toString()
        }.getOrNull()
    }

    fun toggleScreenCaptureBlocked(blocked: Boolean) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            persistSnapshot(current.copy(settings = current.settings.copy(screenCaptureBlocked = blocked)))
            showTransientStatus(
                if (blocked) "Screenshot blocking enabled" else "Screenshot blocking disabled"
            )
        }
    }

    fun toggleBiometricUnlock(enabled: Boolean) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            persistSnapshot(current.copy(settings = current.settings.copy(biometricUnlockEnabled = enabled)))
            showTransientStatus(
                if (enabled) "Biometric unlock enabled" else "Biometric unlock disabled"
            )
        }
    }

    fun onBiometricUnlockSucceeded() {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val updated = if (current.settings.failedPinAttempts > 0) {
                withContext(Dispatchers.IO) {
                    runCatching {
                        vault.saveSnapshot(current.copy(settings = current.settings.copy(failedPinAttempts = 0)))
                    }.getOrDefault(current)
                }
            } else current
            _uiState.update {
                it.copy(
                    snapshot = updated,
                    isLocked = false,
                    pinError = null,
                    auditReport = SecurityAuditor.audit(updated.entries, updated.settings)
                )
            }
        }
    }

    fun setPinError(message: String) {
        _uiState.update { it.copy(pinError = message) }
    }

    fun setAutoLockTimeout(timeout: AutoLockTimeout) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            persistSnapshot(current.copy(settings = current.settings.copy(autoLockTimeout = timeout)))
        }
    }

    fun setClipboardClearSeconds(seconds: Int) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            persistSnapshot(current.copy(settings = current.settings.copy(clipboardClearSeconds = seconds)))
        }
    }

    fun rotateEncryptionKey() {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val saved = withContext(Dispatchers.IO) { vault.rotateMasterKey(current) }
            applySnapshot(saved)
            showTransientStatus("AES-256-GCM key rotated")
        }
    }

    fun purgeVault() {
        viewModelScope.launch {
            val wiped = withContext(Dispatchers.IO) { vault.purgeVault() }
            clipboardJob?.cancel()
            _uiState.update {
                it.copy(
                    snapshot = wiped,
                    isLocked = false,
                    pinFlowMode = PinFlowMode.NONE,
                    pendingPin = "",
                    pinError = null,
                    latestLinkAssessment = null,
                    linkInput = "",
                    auditReport = SecurityAuditor.audit(wiped.entries, wiped.settings)
                )
            }
            showTransientStatus("Vault securely purged")
        }
    }

    fun lockNow() {
        if (_uiState.value.snapshot.settings.hasPin) {
            _uiState.update { it.copy(isLocked = true, pinError = null) }
        } else {
            startCreatePinFlow()
        }
    }

    fun startCreatePinFlow() {
        _uiState.update { it.copy(pinFlowMode = PinFlowMode.CREATE, pendingPin = "", pinError = null) }
    }

    fun startRemovePinFlow() {
        _uiState.update {
            it.copy(pinFlowMode = PinFlowMode.VERIFY_TO_REMOVE, pendingPin = "", pinError = null)
        }
    }

    fun cancelPinFlow() {
        _uiState.update { it.copy(pinFlowMode = PinFlowMode.NONE, pendingPin = "", pinError = null) }
    }

    fun submitUnlockPin(pin: String) {
        viewModelScope.launch {
            val current = _uiState.value.snapshot
            val valid = withContext(Dispatchers.IO) { vault.verifyPin(current.settings, pin) }
            if (valid) {
                val updated = if (current.settings.failedPinAttempts > 0) {
                    withContext(Dispatchers.IO) {
                        runCatching {
                            vault.saveSnapshot(current.copy(settings = current.settings.copy(failedPinAttempts = 0)))
                        }.getOrDefault(current)
                    }
                } else current
                _uiState.update {
                    it.copy(
                        snapshot = updated,
                        isLocked = false,
                        pinError = null,
                        auditReport = SecurityAuditor.audit(updated.entries, updated.settings)
                    )
                }
            } else {
                val attempts = current.settings.failedPinAttempts + 1
                val updated = withContext(Dispatchers.IO) {
                    runCatching {
                        vault.saveSnapshot(current.copy(settings = current.settings.copy(failedPinAttempts = attempts)))
                    }.getOrDefault(current)
                }
                _uiState.update {
                    it.copy(
                        snapshot = updated,
                        pinError = "Incorrect PIN ($attempts failed attempt${if (attempts == 1) "" else "s"})"
                    )
                }
            }
        }
    }

    fun submitPinFlowDigitEntry(pin: String) {
        when (_uiState.value.pinFlowMode) {
            PinFlowMode.CREATE -> {
                _uiState.update {
                    it.copy(pinFlowMode = PinFlowMode.CONFIRM, pendingPin = pin, pinError = null)
                }
            }
            PinFlowMode.CONFIRM -> {
                val expected = _uiState.value.pendingPin
                if (pin != expected) {
                    _uiState.update {
                        it.copy(
                            pinFlowMode = PinFlowMode.CREATE,
                            pendingPin = "",
                            pinError = "PINs did not match. Please try again."
                        )
                    }
                    return
                }
                viewModelScope.launch {
                    val current = _uiState.value.snapshot
                    val updated = withContext(Dispatchers.IO) { vault.setMasterPin(current, pin) }
                    applySnapshot(updated)
                    _uiState.update {
                        it.copy(pinFlowMode = PinFlowMode.NONE, pendingPin = "", pinError = null)
                    }
                    showTransientStatus("Master PIN enabled")
                }
            }
            PinFlowMode.VERIFY_TO_REMOVE -> {
                viewModelScope.launch {
                    val current = _uiState.value.snapshot
                    val valid = withContext(Dispatchers.IO) { vault.verifyPin(current.settings, pin) }
                    if (!valid) {
                        _uiState.update { it.copy(pinError = "Incorrect Master PIN") }
                        return@launch
                    }
                    val updated = withContext(Dispatchers.IO) { vault.clearMasterPin(current) }
                    applySnapshot(updated)
                    _uiState.update {
                        it.copy(pinFlowMode = PinFlowMode.NONE, pendingPin = "", pinError = null)
                    }
                    showTransientStatus("Master PIN removed")
                }
            }
            PinFlowMode.NONE -> Unit
        }
    }

    fun onAppBackgrounded() {
        lastBackgroundedAtMillis = System.currentTimeMillis()
    }

    fun onAppForegrounded() {
        val settings = _uiState.value.snapshot.settings
        if (!settings.hasPin || lastBackgroundedAtMillis == 0L) return
        val timeout = settings.autoLockTimeout
        if (timeout == AutoLockTimeout.NEVER) return
        val elapsedSec = (System.currentTimeMillis() - lastBackgroundedAtMillis) / 1000L
        if (elapsedSec >= timeout.seconds) {
            _uiState.update { it.copy(isLocked = true, pinError = null) }
        }
    }

    private fun applySnapshot(snapshot: VaultSnapshot) {
        val report = SecurityAuditor.audit(snapshot.entries, snapshot.settings)
        _uiState.update { it.copy(snapshot = snapshot, auditReport = report) }
    }

    fun showMessage(message: String) {
        showTransientStatus(message)
    }

    private fun showTransientStatus(message: String) {
        statusMessageJob?.cancel()
        statusMessageJob = viewModelScope.launch {
            _uiState.update { it.copy(statusBannerMessage = message) }
            delay(2600L)
            _uiState.update { it.copy(statusBannerMessage = null) }
        }
    }
}
