package com.sentinelx.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import kotlin.math.log2

enum class VaultEntryType(val label: String) {
    LOGIN("Login"),
    API_KEY("API Key"),
    SECURE_NOTE("Secure Note"),
    CARD("Card")
}

enum class AutoLockTimeout(val seconds: Int, val label: String) {
    IMMEDIATE(0, "Immediately"),
    THIRTY_SEC(30, "30 seconds"),
    TWO_MIN(120, "2 minutes"),
    FIVE_MIN(300, "5 minutes"),
    NEVER(-1, "Manual only")
}

enum class AuditSeverity {
    CRITICAL,
    WARNING,
    INFO
}

data class VaultEntry(
    val id: String = UUID.randomUUID().toString(),
    val type: VaultEntryType = VaultEntryType.LOGIN,
    val title: String,
    val accountOrIdentifier: String = "",
    val secretValue: String = "",
    val endpointOrExpiry: String = "",
    val notes: String = "",
    val tag: String = "",
    val isFavorite: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class LinkCheckRecord(
    val id: String = UUID.randomUUID().toString(),
    val rawUrl: String,
    val host: String,
    val label: String,
    val riskScore: Int,
    val risky: Boolean,
    val checkedAtMillis: Long = System.currentTimeMillis()
)

data class SecuritySettings(
    val pinHashBase64: String? = null,
    val pinSaltBase64: String? = null,
    val screenCaptureBlocked: Boolean = false,
    val clipboardClearSeconds: Int = 30,
    val autoLockTimeout: AutoLockTimeout = AutoLockTimeout.TWO_MIN,
    val onboardingCompleted: Boolean = false,
    val failedPinAttempts: Int = 0,
    val checkedSafetyIds: Set<String> = emptySet(),
    val enabledTwoFactorIds: Set<String> = emptySet(),
    val checkedWifiIds: Set<String> = emptySet(),
    val checkedPrivacyIds: Set<String> = emptySet(),
    val checkedDeviceIds: Set<String> = emptySet(),
    val reviewedPermissionIds: Set<String> = emptySet(),
    val firewallEnabled: Boolean = true,
    val firewallTotalBlocked: Int = 0,
    val firewallTotalAllowed: Int = 0,
    val firewallTotalWarned: Int = 0,
    val lastNetworkCheckMillis: Long = 0L,
    val lastManualScanAtMillis: Long = 0L,
    val lastDeviceCheckAtMillis: Long = 0L,
    val preferredDnsProvider: String = "CLOUDFLARE",
    val customDnsHostname: String = "",
    val updateReminderEnabled: Boolean = true,
    val biometricUnlockEnabled: Boolean = true
) {
    val hasPin: Boolean get() = !pinHashBase64.isNullOrBlank() && !pinSaltBase64.isNullOrBlank()
}

data class VaultSnapshot(
    val entries: List<VaultEntry> = emptyList(),
    val linkHistory: List<LinkCheckRecord> = emptyList(),
    val firewallRules: List<FirewallRule> = emptyList(),
    val firewallEvents: List<FirewallEvent> = emptyList(),
    val networkAlerts: List<NetworkAlert> = emptyList(),
    val incidents: List<SecurityIncident> = emptyList(),
    val backupHistory: List<BackupHistoryRecord> = emptyList(),
    val settings: SecuritySettings = SecuritySettings(),
    val lastEncryptedAtMillis: Long = 0L,
    val cipherAlgorithm: String = "AES-256-GCM",
    val keyFingerprint: String = "",
    val storageBytes: Long = 0L
)

data class AuditFinding(
    val id: String,
    val entryId: String?,
    val title: String,
    val detail: String,
    val severity: AuditSeverity
)

data class AuditReport(
    val healthScore: Int,
    val totalEntries: Int,
    val strongCount: Int,
    val weakEntries: List<VaultEntry>,
    val reusedEntries: List<VaultEntry>,
    val staleEntries: List<VaultEntry>,
    val findings: List<AuditFinding>
)

data class PasswordConfig(
    val length: Int = 20,
    val includeUppercase: Boolean = true,
    val includeLowercase: Boolean = true,
    val includeDigits: Boolean = true,
    val includeSymbols: Boolean = true,
    val excludeAmbiguous: Boolean = false,
    val passphraseMode: Boolean = false,
    val wordCount: Int = 5,
    val separator: String = "-"
)

interface VaultKeyProvider {
    val keyAlias: String
    val isHardwareKeystore: Boolean
    fun getOrCreateKey(): SecretKey
    fun rotateKey(): SecretKey
}

class AndroidKeyStoreProvider(
    override val keyAlias: String = DEFAULT_KEY_ALIAS
) : VaultKeyProvider {

    override val isHardwareKeystore: Boolean = true

    override fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_NAME).apply { load(null) }
        val existing = keyStore.getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey
        return generateKey()
    }

    override fun rotateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(KEYSTORE_NAME).apply { load(null) }
        if (keyStore.containsAlias(keyAlias)) {
            keyStore.deleteEntry(keyAlias)
        }
        return generateKey()
    }

    private fun generateKey(): SecretKey {
        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            KEYSTORE_NAME
        )
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        const val KEYSTORE_NAME = "AndroidKeyStore"
        const val DEFAULT_KEY_ALIAS = "sentinelx_master_aes256_gcm_v1"
    }
}

/**
 * Hardware-backed encrypted storage engine for SentinelX.
 *
 * Encrypts vault entries, safety checklist state, link check history, and PIN metadata
 * as a single authenticated AES-256-GCM envelope stored in app-private `noBackupFilesDir`.
 */
class SecureVault(
    private val storageFile: File,
    private val keyProvider: VaultKeyProvider = AndroidKeyStoreProvider()
) {
    private val secureRandom = SecureRandom()

    constructor(context: Context) : this(
        storageFile = File(context.noBackupFilesDir, VAULT_FILE_NAME),
        keyProvider = AndroidKeyStoreProvider()
    )

    val isUsingHardwareKeystore: Boolean
        get() = keyProvider.isHardwareKeystore

    fun loadVault(): VaultSnapshot {
        return runCatching {
            val key = keyProvider.getOrCreateKey()
            if (!storageFile.exists() || storageFile.length() == 0L) {
                return@runCatching VaultSnapshot(
                    keyFingerprint = computeFingerprint(),
                    storageBytes = 0L
                )
            }
            val rawEnvelope = storageFile.readBytes()
            val plaintext = decrypt(rawEnvelope, key)
            val json = JSONObject(String(plaintext, Charsets.UTF_8))
            plaintext.fill(0)
            val schemaVersion = json.optInt(KEY_SCHEMA_VERSION, 1)
            VaultSnapshot(
                entries = parseEntries(json.optJSONArray(KEY_ENTRIES)),
                linkHistory = parseLinkHistory(json.optJSONArray(KEY_LINK_HISTORY)),
                firewallRules = parseFirewallRules(json.optJSONArray(KEY_FIREWALL_RULES)),
                firewallEvents = parseFirewallEvents(json.optJSONArray(KEY_FIREWALL_EVENTS)),
                networkAlerts = parseNetworkAlerts(json.optJSONArray(KEY_NETWORK_ALERTS)),
                incidents = parseIncidents(json.optJSONArray(KEY_INCIDENTS)),
                backupHistory = parseBackupHistory(json.optJSONArray(KEY_BACKUP_HISTORY)),
                settings = parseSettings(json.optJSONObject(KEY_SETTINGS), schemaVersion),
                lastEncryptedAtMillis = json.optLong(KEY_LAST_ENCRYPTED_AT, storageFile.lastModified()),
                cipherAlgorithm = "AES-256-GCM",
                keyFingerprint = computeFingerprint(),
                storageBytes = rawEnvelope.size.toLong()
            )
        }.getOrElse {
            VaultSnapshot(
                keyFingerprint = runCatching { computeFingerprint() }.getOrDefault("local"),
                storageBytes = runCatching { storageFile.length() }.getOrDefault(0L)
            )
        }
    }

    fun saveSnapshot(snapshot: VaultSnapshot): VaultSnapshot = saveVault(
        entries = snapshot.entries,
        settings = snapshot.settings,
        linkHistory = snapshot.linkHistory,
        firewallRules = snapshot.firewallRules,
        firewallEvents = snapshot.firewallEvents,
        networkAlerts = snapshot.networkAlerts,
        incidents = snapshot.incidents,
        backupHistory = snapshot.backupHistory
    )

    fun saveVault(
        entries: List<VaultEntry>,
        settings: SecuritySettings,
        linkHistory: List<LinkCheckRecord> = emptyList(),
        firewallRules: List<FirewallRule> = emptyList(),
        firewallEvents: List<FirewallEvent> = emptyList(),
        networkAlerts: List<NetworkAlert> = emptyList(),
        incidents: List<SecurityIncident> = emptyList(),
        backupHistory: List<BackupHistoryRecord> = emptyList()
    ): VaultSnapshot {
        val now = System.currentTimeMillis()
        val key = keyProvider.getOrCreateKey()
        val limitedHistory = linkHistory.take(MAX_LINK_HISTORY)
        val limitedEvents = firewallEvents.take(MAX_FIREWALL_EVENTS)
        val limitedAlerts = networkAlerts.take(MAX_NETWORK_ALERTS)
        val limitedIncidents = incidents.take(MAX_INCIDENTS)
        val limitedBackupHistory = backupHistory.take(MAX_BACKUP_HISTORY)
        val json = JSONObject().apply {
            put(KEY_SCHEMA_VERSION, CURRENT_SCHEMA_VERSION)
            put(KEY_LAST_ENCRYPTED_AT, now)
            put(KEY_ENTRIES, serializeEntries(entries))
            put(KEY_LINK_HISTORY, serializeLinkHistory(limitedHistory))
            put(KEY_FIREWALL_RULES, serializeFirewallRules(firewallRules))
            put(KEY_FIREWALL_EVENTS, serializeFirewallEvents(limitedEvents))
            put(KEY_NETWORK_ALERTS, serializeNetworkAlerts(limitedAlerts))
            put(KEY_INCIDENTS, serializeIncidents(limitedIncidents))
            put(KEY_BACKUP_HISTORY, serializeBackupHistory(limitedBackupHistory))
            put(KEY_SETTINGS, serializeSettings(settings))
        }
        val plaintext = json.toString().toByteArray(Charsets.UTF_8)
        val encryptedEnvelope = encrypt(plaintext, key)
        plaintext.fill(0)
        writeAtomically(encryptedEnvelope)

        return VaultSnapshot(
            entries = entries,
            linkHistory = limitedHistory,
            firewallRules = firewallRules,
            firewallEvents = limitedEvents,
            networkAlerts = limitedAlerts,
            incidents = limitedIncidents,
            backupHistory = limitedBackupHistory,
            settings = settings,
            lastEncryptedAtMillis = now,
            cipherAlgorithm = "AES-256-GCM",
            keyFingerprint = computeFingerprint(),
            storageBytes = encryptedEnvelope.size.toLong()
        )
    }

    fun setMasterPin(current: VaultSnapshot, pin: String): VaultSnapshot {
        require(pin.length in 4..8 && pin.all { it.isDigit() }) {
            "PIN must be 4 to 8 digits."
        }
        val salt = ByteArray(PIN_SALT_BYTES).also { secureRandom.nextBytes(it) }
        val hash = derivePinHash(pin, salt)
        val updatedSettings = current.settings.copy(
            pinHashBase64 = Base64.encodeToString(hash, Base64.NO_WRAP),
            pinSaltBase64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            onboardingCompleted = true,
            failedPinAttempts = 0
        )
        hash.fill(0)
        return saveSnapshot(current.copy(settings = updatedSettings))
    }

    fun clearMasterPin(current: VaultSnapshot): VaultSnapshot {
        val updatedSettings = current.settings.copy(
            pinHashBase64 = null,
            pinSaltBase64 = null,
            failedPinAttempts = 0
        )
        return saveSnapshot(current.copy(settings = updatedSettings))
    }

    fun verifyPin(settings: SecuritySettings, candidatePin: String): Boolean {
        val storedHashB64 = settings.pinHashBase64 ?: return false
        val saltB64 = settings.pinSaltBase64 ?: return false
        return runCatching {
            val expectedHash = Base64.decode(storedHashB64, Base64.NO_WRAP)
            val salt = Base64.decode(saltB64, Base64.NO_WRAP)
            val actualHash = derivePinHash(candidatePin, salt)
            val matches = MessageDigest.isEqual(expectedHash, actualHash)
            actualHash.fill(0)
            expectedHash.fill(0)
            matches
        }.getOrDefault(false)
    }

    fun rotateMasterKey(current: VaultSnapshot): VaultSnapshot {
        keyProvider.rotateKey()
        return saveSnapshot(current)
    }

    fun purgeVault(): VaultSnapshot {
        if (storageFile.exists()) {
            runCatching {
                val randomNoise = ByteArray(storageFile.length().coerceAtLeast(64L).toInt())
                secureRandom.nextBytes(randomNoise)
                storageFile.writeBytes(randomNoise)
            }
            storageFile.delete()
        }
        runCatching { keyProvider.rotateKey() }
        return VaultSnapshot(
            entries = emptyList(),
            linkHistory = emptyList(),
            settings = SecuritySettings(onboardingCompleted = true),
            lastEncryptedAtMillis = 0L,
            cipherAlgorithm = "AES-256-GCM",
            keyFingerprint = computeFingerprint(),
            storageBytes = 0L
        )
    }

    fun encrypt(plaintext: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        return ByteArray(1 + iv.size + ciphertext.size).apply {
            this[0] = iv.size.toByte()
            System.arraycopy(iv, 0, this, 1, iv.size)
            System.arraycopy(ciphertext, 0, this, 1 + iv.size, ciphertext.size)
        }
    }

    fun decrypt(envelope: ByteArray, key: SecretKey): ByteArray {
        require(envelope.size > 1 + GCM_IV_LENGTH_BYTES) { "Invalid encrypted envelope" }
        val ivLength = envelope[0].toInt() and 0xFF
        require(ivLength in 12..16 && envelope.size > 1 + ivLength) { "Malformed IV header" }
        val iv = envelope.copyOfRange(1, 1 + ivLength)
        val ciphertext = envelope.copyOfRange(1 + ivLength, envelope.size)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        val spec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, key, spec)
        return cipher.doFinal(ciphertext)
    }

    private fun derivePinHash(pin: String, salt: ByteArray): ByteArray {
        val chars = pin.toCharArray()
        val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    private fun computeFingerprint(): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("${keyProvider.keyAlias}:${storageFile.name}".toByteArray(Charsets.UTF_8))
        return digest.take(6).joinToString(":") { "%02X".format(it) }
    }

    private fun writeAtomically(bytes: ByteArray) {
        storageFile.parentFile?.mkdirs()
        val tempFile = File(storageFile.parentFile, "${storageFile.name}.tmp")
        tempFile.writeBytes(bytes)
        if (!tempFile.renameTo(storageFile)) {
            storageFile.writeBytes(bytes)
            tempFile.delete()
        }
    }

    private fun serializeEntries(entries: List<VaultEntry>): JSONArray = JSONArray().apply {
        entries.forEach { entry ->
            put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("type", entry.type.name)
                    put("title", entry.title)
                    put("accountOrIdentifier", entry.accountOrIdentifier)
                    put("secretValue", entry.secretValue)
                    put("endpointOrExpiry", entry.endpointOrExpiry)
                    put("notes", entry.notes)
                    put("tag", entry.tag)
                    put("isFavorite", entry.isFavorite)
                    put("createdAtMillis", entry.createdAtMillis)
                    put("updatedAtMillis", entry.updatedAtMillis)
                }
            )
        }
    }

    private fun parseEntries(array: JSONArray?): List<VaultEntry> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val typeName = obj.optString("type", VaultEntryType.LOGIN.name)
                val type = runCatching { VaultEntryType.valueOf(typeName) }
                    .getOrDefault(VaultEntryType.LOGIN)
                add(
                    VaultEntry(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        type = type,
                        title = obj.optString("title"),
                        accountOrIdentifier = obj.optString("accountOrIdentifier"),
                        secretValue = obj.optString("secretValue"),
                        endpointOrExpiry = obj.optString("endpointOrExpiry"),
                        notes = obj.optString("notes"),
                        tag = obj.optString("tag"),
                        isFavorite = obj.optBoolean("isFavorite", false),
                        createdAtMillis = obj.optLong("createdAtMillis", 0L),
                        updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
                    )
                )
            }
        }
    }

    private fun serializeLinkHistory(history: List<LinkCheckRecord>): JSONArray = JSONArray().apply {
        history.forEach { rec ->
            put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("rawUrl", rec.rawUrl)
                    put("host", rec.host)
                    put("label", rec.label)
                    put("riskScore", rec.riskScore)
                    put("risky", rec.risky)
                    put("checkedAtMillis", rec.checkedAtMillis)
                }
            )
        }
    }

    private fun parseLinkHistory(array: JSONArray?): List<LinkCheckRecord> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(
                    LinkCheckRecord(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        rawUrl = obj.optString("rawUrl"),
                        host = obj.optString("host"),
                        label = obj.optString("label"),
                        riskScore = obj.optInt("riskScore", 0),
                        risky = obj.optBoolean("risky", false),
                        checkedAtMillis = obj.optLong("checkedAtMillis", 0L)
                    )
                )
            }
        }
    }

    private fun serializeFirewallRules(rules: List<FirewallRule>): JSONArray = JSONArray().apply {
        rules.forEach { rule ->
            put(
                JSONObject().apply {
                    put("id", rule.id)
                    put("domain", rule.domain)
                    put("action", rule.action.name)
                    put("enabled", rule.enabled)
                    put("note", rule.note)
                    put("createdAtMillis", rule.createdAtMillis)
                }
            )
        }
    }

    private fun parseFirewallRules(array: JSONArray?): List<FirewallRule> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val domain = LocalFirewall.normalizeDomain(obj.optString("domain"))
                if (domain.isBlank()) continue
                val action = runCatching {
                    FirewallRuleAction.valueOf(obj.optString("action", FirewallRuleAction.BLOCK.name))
                }.getOrDefault(FirewallRuleAction.BLOCK)
                add(
                    FirewallRule(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        domain = domain,
                        action = action,
                        enabled = obj.optBoolean("enabled", true),
                        note = obj.optString("note"),
                        createdAtMillis = obj.optLong("createdAtMillis", 0L)
                    )
                )
            }
        }
    }

    private fun serializeFirewallEvents(events: List<FirewallEvent>): JSONArray = JSONArray().apply {
        events.forEach { event ->
            put(
                JSONObject().apply {
                    put("id", event.id)
                    put("urlOrDomain", event.urlOrDomain)
                    put("host", event.host)
                    put("decision", event.decision.name)
                    put("reason", event.reason)
                    put("timestampMillis", event.timestampMillis)
                }
            )
        }
    }

    private fun parseFirewallEvents(array: JSONArray?): List<FirewallEvent> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val decision = runCatching {
                    FirewallDecision.valueOf(obj.optString("decision", FirewallDecision.WARNED.name))
                }.getOrDefault(FirewallDecision.WARNED)
                add(
                    FirewallEvent(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        urlOrDomain = obj.optString("urlOrDomain"),
                        host = obj.optString("host"),
                        decision = decision,
                        reason = obj.optString("reason"),
                        timestampMillis = obj.optLong("timestampMillis", 0L)
                    )
                )
            }
        }
    }

    private fun serializeNetworkAlerts(alerts: List<NetworkAlert>): JSONArray = JSONArray().apply {
        alerts.forEach { alert ->
            put(
                JSONObject().apply {
                    put("id", alert.id)
                    put("title", alert.title)
                    put("detail", alert.detail)
                    put("severity", alert.severity.name)
                    put("host", alert.host)
                    put("timestampMillis", alert.timestampMillis)
                    put("resolved", alert.resolved)
                }
            )
        }
    }

    private fun parseNetworkAlerts(array: JSONArray?): List<NetworkAlert> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val severity = runCatching {
                    NetworkAlertSeverity.valueOf(obj.optString("severity", NetworkAlertSeverity.WARNING.name))
                }.getOrDefault(NetworkAlertSeverity.WARNING)
                add(
                    NetworkAlert(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        title = obj.optString("title"),
                        detail = obj.optString("detail"),
                        severity = severity,
                        host = obj.optString("host"),
                        timestampMillis = obj.optLong("timestampMillis", 0L),
                        resolved = obj.optBoolean("resolved", false)
                    )
                )
            }
        }
    }

    private fun serializeIncidents(incidents: List<SecurityIncident>): JSONArray = JSONArray().apply {
        incidents.forEach { inc ->
            put(
                JSONObject().apply {
                    put("id", inc.id)
                    put("title", inc.title)
                    put("description", inc.description)
                    put("severity", inc.severity.name)
                    put("status", inc.status.name)
                    put("createdAtMillis", inc.createdAtMillis)
                    put("updatedAtMillis", inc.updatedAtMillis)
                }
            )
        }
    }

    private fun parseIncidents(array: JSONArray?): List<SecurityIncident> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                add(
                    SecurityIncident(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        title = obj.optString("title").ifBlank { "Untitled Incident" },
                        description = obj.optString("description"),
                        severity = SocSeverity.fromName(obj.optString("severity", SocSeverity.MEDIUM.name)),
                        status = IncidentStatus.fromName(obj.optString("status", IncidentStatus.OPEN.name)),
                        createdAtMillis = obj.optLong("createdAtMillis", 0L),
                        updatedAtMillis = obj.optLong("updatedAtMillis", 0L)
                    )
                )
            }
        }
    }

    private fun serializeBackupHistory(records: List<BackupHistoryRecord>): JSONArray = JSONArray().apply {
        records.forEach { rec ->
            put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("kind", rec.kind.name)
                    put("action", rec.action)
                    put("fileVersion", rec.fileVersion)
                    put("summary", rec.summary)
                    put("timestampMillis", rec.timestampMillis)
                    put("encrypted", rec.encrypted)
                }
            )
        }
    }

    private fun parseBackupHistory(array: JSONArray?): List<BackupHistoryRecord> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val kind = runCatching { BackupKind.valueOf(obj.optString("kind", BackupKind.PORTABLE_SAFE.name)) }
                    .getOrDefault(BackupKind.PORTABLE_SAFE)
                add(
                    BackupHistoryRecord(
                        id = obj.optString("id", UUID.randomUUID().toString()),
                        kind = kind,
                        action = obj.optString("action", "Exported"),
                        fileVersion = obj.optString("fileVersion", BackupCenterV4.FILE_VERSION),
                        summary = obj.optString("summary"),
                        timestampMillis = obj.optLong("timestampMillis", 0L),
                        encrypted = obj.optBoolean("encrypted", false)
                    )
                )
            }
        }
    }

    private fun serializeSettings(settings: SecuritySettings): JSONObject = JSONObject().apply {
        put("pinHashBase64", settings.pinHashBase64 ?: JSONObject.NULL)
        put("pinSaltBase64", settings.pinSaltBase64 ?: JSONObject.NULL)
        put("screenCaptureBlocked", settings.screenCaptureBlocked)
        put("clipboardClearSeconds", settings.clipboardClearSeconds)
        put("autoLockTimeout", settings.autoLockTimeout.name)
        put("onboardingCompleted", settings.onboardingCompleted)
        put("failedPinAttempts", settings.failedPinAttempts)
        put("checkedSafetyIds", JSONArray(settings.checkedSafetyIds.toList()))
        put("enabledTwoFactorIds", JSONArray(settings.enabledTwoFactorIds.toList()))
        put("checkedWifiIds", JSONArray(settings.checkedWifiIds.toList()))
        put("checkedPrivacyIds", JSONArray(settings.checkedPrivacyIds.toList()))
        put("checkedDeviceIds", JSONArray(settings.checkedDeviceIds.toList()))
        put("reviewedPermissionIds", JSONArray(settings.reviewedPermissionIds.toList()))
        put("firewallEnabled", settings.firewallEnabled)
        put("firewallTotalBlocked", settings.firewallTotalBlocked)
        put("firewallTotalAllowed", settings.firewallTotalAllowed)
        put("firewallTotalWarned", settings.firewallTotalWarned)
        put("lastNetworkCheckMillis", settings.lastNetworkCheckMillis)
        put("lastManualScanAtMillis", settings.lastManualScanAtMillis)
        put("lastDeviceCheckAtMillis", settings.lastDeviceCheckAtMillis)
        put("preferredDnsProvider", settings.preferredDnsProvider)
        put("customDnsHostname", settings.customDnsHostname)
        put("updateReminderEnabled", settings.updateReminderEnabled)
        put("biometricUnlockEnabled", settings.biometricUnlockEnabled)
    }

    private fun parseSettings(obj: JSONObject?, schemaVersion: Int = CURRENT_SCHEMA_VERSION): SecuritySettings {
        if (obj == null) return SecuritySettings()
        val timeoutName = obj.optString("autoLockTimeout", AutoLockTimeout.TWO_MIN.name)
        val timeout = runCatching { AutoLockTimeout.valueOf(timeoutName) }
            .getOrDefault(AutoLockTimeout.TWO_MIN)

        fun readSet(key: String): Set<String> {
            val arr = obj.optJSONArray(key) ?: return emptySet()
            return buildSet {
                for (i in 0 until arr.length()) {
                    val value = arr.optString(i)
                    if (value.isNotBlank()) add(value)
                }
            }
        }

        // One-time migration from schema < 4: disable FLAG_SECURE by default so
        // streaming emulator previews do not render a completely black window.
        val screenCaptureBlocked = if (schemaVersion < 4) {
            false
        } else {
            obj.optBoolean("screenCaptureBlocked", false)
        }

        return SecuritySettings(
            pinHashBase64 = if (obj.isNull("pinHashBase64")) null else obj.optString("pinHashBase64"),
            pinSaltBase64 = if (obj.isNull("pinSaltBase64")) null else obj.optString("pinSaltBase64"),
            screenCaptureBlocked = screenCaptureBlocked,
            clipboardClearSeconds = obj.optInt("clipboardClearSeconds", 30),
            autoLockTimeout = timeout,
            onboardingCompleted = obj.optBoolean("onboardingCompleted", false),
            failedPinAttempts = obj.optInt("failedPinAttempts", 0),
            checkedSafetyIds = readSet("checkedSafetyIds"),
            enabledTwoFactorIds = readSet("enabledTwoFactorIds"),
            checkedWifiIds = readSet("checkedWifiIds"),
            checkedPrivacyIds = readSet("checkedPrivacyIds"),
            checkedDeviceIds = readSet("checkedDeviceIds"),
            reviewedPermissionIds = readSet("reviewedPermissionIds"),
            firewallEnabled = obj.optBoolean("firewallEnabled", true),
            firewallTotalBlocked = obj.optInt("firewallTotalBlocked", 0).coerceAtLeast(0),
            firewallTotalAllowed = obj.optInt("firewallTotalAllowed", 0).coerceAtLeast(0),
            firewallTotalWarned = obj.optInt("firewallTotalWarned", 0).coerceAtLeast(0),
            lastNetworkCheckMillis = obj.optLong("lastNetworkCheckMillis", 0L).coerceAtLeast(0L),
            lastManualScanAtMillis = obj.optLong("lastManualScanAtMillis", 0L).coerceAtLeast(0L),
            lastDeviceCheckAtMillis = obj.optLong("lastDeviceCheckAtMillis", 0L).coerceAtLeast(0L),
            preferredDnsProvider = obj.optString("preferredDnsProvider", "CLOUDFLARE"),
            customDnsHostname = obj.optString("customDnsHostname", ""),
            updateReminderEnabled = obj.optBoolean("updateReminderEnabled", true),
            biometricUnlockEnabled = obj.optBoolean("biometricUnlockEnabled", true)
        )
    }

    companion object {
        const val VAULT_FILE_NAME = "sentinelx_vault.enc"
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val PBKDF2_ITERATIONS = 120_000
        private const val PBKDF2_KEY_BITS = 256
        private const val PIN_SALT_BYTES = 16
        private const val CURRENT_SCHEMA_VERSION = 4
        private const val MAX_LINK_HISTORY = 15
        private const val MAX_FIREWALL_EVENTS = 50
        private const val MAX_NETWORK_ALERTS = 50
        private const val MAX_INCIDENTS = 100
        private const val MAX_BACKUP_HISTORY = 30
        private const val KEY_SCHEMA_VERSION = "schemaVersion"
        private const val KEY_LAST_ENCRYPTED_AT = "lastEncryptedAt"
        private const val KEY_ENTRIES = "entries"
        private const val KEY_LINK_HISTORY = "linkHistory"
        private const val KEY_FIREWALL_RULES = "firewallRules"
        private const val KEY_FIREWALL_EVENTS = "firewallEvents"
        private const val KEY_NETWORK_ALERTS = "networkAlerts"
        private const val KEY_INCIDENTS = "incidents"
        private const val KEY_BACKUP_HISTORY = "backupHistory"
        private const val KEY_SETTINGS = "settings"
        private const val QUICK_NOTE_ID = "sentinelx_quick_note"

        fun save(context: Context, note: String): Boolean {
            return runCatching {
                val vault = SecureVault(context)
                val current = vault.loadVault()
                val now = System.currentTimeMillis()
                val existing = current.entries.find { it.id == QUICK_NOTE_ID }
                val updatedEntries = if (note.isBlank()) {
                    current.entries.filterNot { it.id == QUICK_NOTE_ID }
                } else {
                    val entry = (existing ?: VaultEntry(
                        id = QUICK_NOTE_ID,
                        type = VaultEntryType.SECURE_NOTE,
                        title = "Private Note",
                        tag = "Note",
                        createdAtMillis = now
                    )).copy(secretValue = note, updatedAtMillis = now)
                    current.entries.filterNot { it.id == QUICK_NOTE_ID } + entry
                }
                vault.saveSnapshot(current.copy(entries = updatedEntries))
                true
            }.getOrDefault(false)
        }

        fun load(context: Context): String? {
            return runCatching {
                val vault = SecureVault(context)
                vault.loadVault().entries.find { it.id == QUICK_NOTE_ID }?.secretValue ?: ""
            }.getOrNull()
        }
    }
}

object SecretGenerator {
    private val random = SecureRandom()
    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val UPPER_FULL = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
    private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
    private const val LOWER_FULL = "abcdefghijklmnopqrstuvwxyz"
    private const val DIGITS = "23456789"
    private const val DIGITS_FULL = "0123456789"
    private const val SYMBOLS = "!@#$%^&*()-_=+[]{}:;<>?"

    private val WORDLIST = listOf(
        "anchor", "apex", "atlas", "aurora", "beacon", "binary", "boulder", "bridge",
        "carbon", "castle", "cedar", "cipher", "cobalt", "comet", "compass", "copper",
        "cortex", "crater", "crest", "crystal", "delta", "drift", "eclipse", "ember",
        "falcon", "fathom", "flint", "forge", "frost", "galaxy", "garnet", "glacier",
        "granite", "harbor", "horizon", "indigo", "iron", "ivory", "jasper", "kernel",
        "lantern", "ledger", "lumen", "magnet", "marble", "matrix", "meadow", "meridian",
        "meteor", "nebula", "nickel", "nimbus", "nexus", "obsidian", "onyx", "orbit",
        "origin", "osprey", "oxide", "palace", "prism", "pulse", "quartz", "radar",
        "raven", "relic", "ridge", "ripple", "river", "rover", "saffron", "sentinel",
        "shadow", "shield", "signal", "silver", "slate", "solar", "sonar", "spark",
        "sphere", "spire", "static", "strata", "summit", "tensor", "timber", "titan",
        "torque", "trench", "tundra", "vapor", "vector", "velvet", "vertex", "vortex",
        "warden", "willow", "zenith", "zephyr"
    )

    fun generate(config: PasswordConfig): String {
        if (config.passphraseMode) {
            val words = List(config.wordCount.coerceIn(3, 8)) {
                WORDLIST[random.nextInt(WORDLIST.size)]
            }
            val suffix = if (config.includeDigits) config.separator + random.nextInt(90).plus(10) else ""
            return words.joinToString(config.separator) + suffix
        }

        val upperPool = if (config.excludeAmbiguous) UPPER else UPPER_FULL
        val lowerPool = if (config.excludeAmbiguous) LOWER else LOWER_FULL
        val digitPool = if (config.excludeAmbiguous) DIGITS else DIGITS_FULL

        val requiredPools = buildList {
            if (config.includeUppercase) add(upperPool)
            if (config.includeLowercase) add(lowerPool)
            if (config.includeDigits) add(digitPool)
            if (config.includeSymbols) add(SYMBOLS)
        }
        val activePools = if (requiredPools.isEmpty()) listOf(lowerPool, digitPool) else requiredPools
        val combinedPool = activePools.joinToString("")
        val length = config.length.coerceIn(8, 64)

        val chars = CharArray(length)
        activePools.forEachIndexed { index, pool ->
            if (index < length) {
                chars[index] = pool[random.nextInt(pool.length)]
            }
        }
        for (i in activePools.size until length) {
            chars[i] = combinedPool[random.nextInt(combinedPool.length)]
        }
        for (i in chars.lastIndex downTo 1) {
            val j = random.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return String(chars)
    }

    fun estimateEntropyBits(secret: String): Double {
        if (secret.isEmpty()) return 0.0
        var pool = 0
        if (secret.any { it.isLowerCase() }) pool += 26
        if (secret.any { it.isUpperCase() }) pool += 26
        if (secret.any { it.isDigit() }) pool += 10
        if (secret.any { !it.isLetterOrDigit() }) pool += 32
        if (pool == 0) return 0.0
        return secret.length * log2(pool.toDouble())
    }

    fun strengthLabel(entropyBits: Double): String = when {
        entropyBits >= 95 -> "Fortress"
        entropyBits >= 72 -> "Strong"
        entropyBits >= 50 -> "Fair"
        entropyBits > 0 -> "Weak"
        else -> "Empty"
    }
}

object PasswordSecurity {
    private const val CHARACTERS =
        "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%&*"
    private val random = SecureRandom()

    fun generate(length: Int = 20): String {
        require(length in 16..32) { "Length must be between 16 and 32 characters." }
        return buildString {
            repeat(length) {
                append(CHARACTERS[random.nextInt(CHARACTERS.length)])
            }
        }
    }

    fun checkStrength(password: String): String {
        if (password.isEmpty()) return "Enter a password to evaluate."
        if (password.length < 12) return "Weak: Use at least 12 characters."
        var score = 0
        if (password.any { it.isUpperCase() }) score++
        if (password.any { it.isLowerCase() }) score++
        if (password.any { it.isDigit() }) score++
        if (password.any { !it.isLetterOrDigit() }) score++
        return when {
            score >= 4 && password.length >= 16 -> "Strong characteristics detected."
            score >= 3 -> "Moderate: Consider a longer password."
            else -> "Weak: Use a longer, more varied password."
        }
    }
}

object SecurityAuditor {
    private const val STALE_THRESHOLD_MS = 180L * 24L * 60L * 60L * 1000L

    fun audit(entries: List<VaultEntry>, settings: SecuritySettings): AuditReport {
        val now = System.currentTimeMillis()
        val credentialEntries = entries.filter {
            it.type == VaultEntryType.LOGIN || it.type == VaultEntryType.API_KEY
        }

        val weakEntries = credentialEntries.filter { entry ->
            val entropy = SecretGenerator.estimateEntropyBits(entry.secretValue)
            entry.secretValue.length < 10 || entropy < 50.0
        }

        val groupedByHash = credentialEntries
            .filter { it.secretValue.isNotBlank() }
            .groupBy { sha256Hex(it.secretValue) }
        val reusedEntries = groupedByHash
            .filter { it.value.size > 1 }
            .values
            .flatten()
            .distinctBy { it.id }

        val staleEntries = entries.filter {
            it.updatedAtMillis > 0L && (now - it.updatedAtMillis) > STALE_THRESHOLD_MS
        }

        val findings = buildList {
            if (!settings.hasPin) {
                add(
                    AuditFinding(
                        id = "setting_no_pin",
                        entryId = null,
                        title = "Master PIN not set",
                        detail = "Add a 6-digit PBKDF2-protected Master PIN to lock your vault.",
                        severity = AuditSeverity.WARNING
                    )
                )
            }
            if (!settings.screenCaptureBlocked) {
                add(
                    AuditFinding(
                        id = "setting_flag_secure_off",
                        entryId = null,
                        title = "Screen capture allowed",
                        detail = "Optional: turn on FLAG_SECURE on physical phones to block screenshots (blanks streaming previews).",
                        severity = AuditSeverity.INFO
                    )
                )
            }
            reusedEntries.forEach { entry ->
                add(
                    AuditFinding(
                        id = "reused_${entry.id}",
                        entryId = entry.id,
                        title = "Reused secret: ${entry.title}",
                        detail = "Matches another vault entry. Rotate to a unique value.",
                        severity = AuditSeverity.CRITICAL
                    )
                )
            }
            weakEntries.forEach { entry ->
                val bits = SecretGenerator.estimateEntropyBits(entry.secretValue).toInt()
                add(
                    AuditFinding(
                        id = "weak_${entry.id}",
                        entryId = entry.id,
                        title = "Weak secret: ${entry.title}",
                        detail = "Entropy is $bits bits. Use 16+ characters with mixed classes.",
                        severity = if (bits < 36) AuditSeverity.CRITICAL else AuditSeverity.WARNING
                    )
                )
            }
            staleEntries.forEach { entry ->
                add(
                    AuditFinding(
                        id = "stale_${entry.id}",
                        entryId = entry.id,
                        title = "Aging entry: ${entry.title}",
                        detail = "Unchanged for over 180 days. Consider rotating it.",
                        severity = AuditSeverity.INFO
                    )
                )
            }
        }

        var score = 100
        if (!settings.hasPin) score -= 18
        if (!settings.screenCaptureBlocked) score -= 4
        score -= (reusedEntries.size * 15).coerceAtMost(40)
        score -= (weakEntries.size * 12).coerceAtMost(35)
        score -= (staleEntries.size * 4).coerceAtMost(12)

        val weakIds = weakEntries.map { it.id }.toSet()
        val reusedIds = reusedEntries.map { it.id }.toSet()
        val strongCount = credentialEntries.count { it.id !in weakIds && it.id !in reusedIds }

        return AuditReport(
            healthScore = score.coerceIn(0, 100),
            totalEntries = entries.size,
            strongCount = strongCount,
            weakEntries = weakEntries,
            reusedEntries = reusedEntries,
            staleEntries = staleEntries,
            findings = findings.sortedBy { it.severity.ordinal }
        )
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
