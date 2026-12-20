package com.sentinelx.app

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

enum class BackupKind(val label: String) {
    ENCRYPTED_VAULT("Encrypted Vault"),
    FIREWALL_RULES("Firewall Rules"),
    INCIDENTS_ALERTS("Incidents & Alerts"),
    PORTABLE_SAFE("Portable Backup")
}

data class BackupHistoryRecord(
    val id: String = UUID.randomUUID().toString(),
    val kind: BackupKind,
    val action: String, // "Exported" or "Restored"
    val fileVersion: String = BackupCenterV4.FILE_VERSION,
    val summary: String,
    val timestampMillis: Long = System.currentTimeMillis(),
    val encrypted: Boolean = false
)

data class BackupPreview(
    val kind: BackupKind,
    val kindLabel: String,
    val fileVersion: String,
    val appVersion: String,
    val createdAtMillis: Long,
    val isEncrypted: Boolean,
    val isLockedEncrypted: Boolean,
    val integrityVerified: Boolean,
    val allowRulesCount: Int = 0,
    val blockRulesCount: Int = 0,
    val entriesCount: Int = 0,
    val incidentsCount: Int = 0,
    val alertsCount: Int = 0,
    val sampleTitles: List<String> = emptyList(),
    val warningNote: String? = null
)

/**
 * SENTINEL X v4.0 Backup & Recovery Engine.
 *
 * Security guarantees:
 * - Never exports Android Keystore encryption keys or Master PIN hashes/salts.
 * - Never exports passwords, OTPs, UPI PINs, CVVs, or banking credentials (even inside encrypted backups).
 * - Uses PBKDF2WithHmacSHA256 + AES-256-GCM authenticated encryption for portable encrypted vault backups.
 * - Adds SHA-256 integrity checksums to unencrypted JSON exports to detect corruption or tampering.
 * - Local-only operations: never claims cloud backup or silently uploads user data.
 */
object BackupCenterV4 {
    const val FILE_VERSION = "4.0"
    const val TYPE_ENCRYPTED_VAULT = "sentinelx_encrypted_vault_v4"
    const val TYPE_FIREWALL_RULES = "sentinelx_firewall_rules_v4"
    const val TYPE_INCIDENTS_ALERTS = "sentinelx_incidents_alerts_v4"
    const val TYPE_LEGACY_FULL = VaultBackupCodec.BACKUP_TYPE
    const val TYPE_LEGACY_RULES = VaultBackupCodec.RULES_BACKUP_TYPE

    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val CIPHER_NAME = "AES/GCM/NoPadding"

    private val random = SecureRandom()

    private fun isoNow(millis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date(millis))
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, KEY_BITS)
        return try {
            val encoded = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
            val key = SecretKeySpec(encoded, "AES")
            encoded.fill(0)
            key
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    /**
     * Exports firewall allowlist and blocklist as validated JSON with creation date,
     * file version, and SHA-256 integrity checksum.
     */
    fun exportFirewallRulesJson(rules: List<FirewallRule>): String {
        val now = System.currentTimeMillis()
        val rulesArray = serializeRules(rules)
        val allowCount = rules.count { it.action == FirewallRuleAction.ALLOW }
        val blockCount = rules.count { it.action == FirewallRuleAction.BLOCK }
        val checksum = sha256Hex("$TYPE_FIREWALL_RULES|$FILE_VERSION|${rulesArray}")

        return JSONObject().apply {
            put("type", TYPE_FIREWALL_RULES)
            put("fileVersion", FILE_VERSION)
            put("appVersion", SENTINEL_APP_VERSION)
            put("createdAt", isoNow(now))
            put("createdAtMillis", now)
            put("allowlistCount", allowCount)
            put("blocklistCount", blockCount)
            put("firewallRules", rulesArray)
            put("integritySha256", checksum)
            put("privacyNotice", "Contains only local domain allowlist/blocklist rules. No keys or credentials.")
        }.toString(2)
    }

    /**
     * Exports security incidents and alerts as validated JSON with creation date,
     * file version, and SHA-256 integrity checksum.
     */
    fun exportIncidentsAndAlertsJson(
        incidents: List<SecurityIncident>,
        alerts: List<NetworkAlert>
    ): String {
        val now = System.currentTimeMillis()
        val incidentsArr = serializeIncidents(incidents)
        val alertsArr = serializeAlerts(alerts)
        val checksum = sha256Hex("$TYPE_INCIDENTS_ALERTS|$FILE_VERSION|$incidentsArr|$alertsArr")

        return JSONObject().apply {
            put("type", TYPE_INCIDENTS_ALERTS)
            put("fileVersion", FILE_VERSION)
            put("appVersion", SENTINEL_APP_VERSION)
            put("createdAt", isoNow(now))
            put("createdAtMillis", now)
            put("incidents", incidentsArr)
            put("networkAlerts", alertsArr)
            put("integritySha256", checksum)
            put("privacyNotice", "Never includes passwords, OTPs, UPI PINs, CVVs, banking credentials, or keys.")
        }.toString(2)
    }

    /**
     * Creates a portable AES-256-GCM authenticated encrypted backup protected by a user passphrase.
     * Android Keystore keys, Master PIN hashes, and LOGIN/CARD/API_KEY secret values are NEVER exported.
     */
    fun exportEncryptedVaultBackup(snapshot: VaultSnapshot, passphrase: String): Result<String> {
        return runCatching {
            require(passphrase.length >= 8) {
                "Use a backup passphrase of at least 8 characters."
            }
            val now = System.currentTimeMillis()
            val safePayload = JSONObject().apply {
                put("type", "sentinelx_safe_payload_v4")
                put("fileVersion", FILE_VERSION)
                put("appVersion", SENTINEL_APP_VERSION)
                put("createdAt", isoNow(now))
                put("createdAtMillis", now)
                put("firewallEnabled", snapshot.settings.firewallEnabled)
                put("checkedSafetyIds", JSONArray(snapshot.settings.checkedSafetyIds.toList()))
                put("enabledTwoFactorIds", JSONArray(snapshot.settings.enabledTwoFactorIds.toList()))
                put("checkedWifiIds", JSONArray(snapshot.settings.checkedWifiIds.toList()))
                put("checkedPrivacyIds", JSONArray(snapshot.settings.checkedPrivacyIds.toList()))
                put("checkedDeviceIds", JSONArray(snapshot.settings.checkedDeviceIds.toList()))
                put("reviewedPermissionIds", JSONArray(snapshot.settings.reviewedPermissionIds.toList()))
                put("firewallRules", serializeRules(snapshot.firewallRules))
                put("incidents", serializeIncidents(snapshot.incidents))
                put("networkAlerts", serializeAlerts(snapshot.networkAlerts))
                put("safeEntries", serializeSafeEntriesExcludingCredentials(snapshot.entries))
            }

            val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
            val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
            val key = deriveKey(passphrase, salt)
            val cipher = Cipher.getInstance(CIPHER_NAME)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            val plaintext = safePayload.toString().toByteArray(Charsets.UTF_8)
            val ciphertext = cipher.doFinal(plaintext)
            plaintext.fill(0)

            JSONObject().apply {
                put("type", TYPE_ENCRYPTED_VAULT)
                put("fileVersion", FILE_VERSION)
                put("appVersion", SENTINEL_APP_VERSION)
                put("createdAt", isoNow(now))
                put("createdAtMillis", now)
                put(
                    "crypto",
                    JSONObject().apply {
                        put("algorithm", CIPHER_NAME)
                        put("kdf", PBKDF2_ALGORITHM)
                        put("iterations", PBKDF2_ITERATIONS)
                        put("saltBase64", Base64.encodeToString(salt, Base64.NO_WRAP))
                        put("ivBase64", Base64.encodeToString(iv, Base64.NO_WRAP))
                    }
                )
                put("ciphertextBase64", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
                put(
                    "privacyNotice",
                    "AES-256-GCM encrypted local backup. Android Keystore keys, Master PIN hashes, passwords, OTPs, UPI PINs, CVVs, and banking credentials are strictly excluded."
                )
            }.toString(2)
        }
    }

    /**
     * Strictly validates a backup JSON file and returns a preview BEFORE any restore happens.
     */
    fun inspectAndValidate(rawJson: String): Result<BackupPreview> {
        return runCatching {
            val trimmed = rawJson.trim()
            require(trimmed.isNotEmpty()) { "Backup file is empty." }
            val root = runCatching { JSONObject(trimmed) }.getOrElse {
                throw IllegalArgumentException("Corrupted backup: file is not valid JSON.")
            }
            val type = root.optString("type")
            require(type.isNotBlank()) { "Unsupported file: missing SENTINEL X backup type." }
            val createdAt = root.optLong("createdAtMillis", root.optLong("exportedAtMillis", 0L))
            val fileVersion = root.optString("fileVersion", if (type.startsWith("sentinelx_") && type.endsWith("_v1")) "1.0" else "unknown")
            val appVersion = root.optString("appVersion", "1.x")

            when (type) {
                TYPE_ENCRYPTED_VAULT -> {
                    val crypto = root.optJSONObject("crypto")
                        ?: throw IllegalArgumentException("Corrupted encrypted backup: missing crypto metadata.")
                    require(crypto.optString("algorithm") == CIPHER_NAME) {
                        "Unsupported encryption algorithm: ${crypto.optString("algorithm")}."
                    }
                    require(crypto.optString("saltBase64").isNotBlank() && crypto.optString("ivBase64").isNotBlank()) {
                        "Corrupted encrypted backup: missing salt or IV."
                    }
                    require(root.optString("ciphertextBase64").isNotBlank()) {
                        "Corrupted encrypted backup: missing ciphertext."
                    }
                    BackupPreview(
                        kind = BackupKind.ENCRYPTED_VAULT,
                        kindLabel = "Encrypted Vault Backup (AES-256-GCM)",
                        fileVersion = fileVersion,
                        appVersion = appVersion,
                        createdAtMillis = createdAt,
                        isEncrypted = true,
                        isLockedEncrypted = true,
                        integrityVerified = false,
                        warningNote = "Enter your backup passphrase to verify the AES-GCM tag and preview contents."
                    )
                }

                TYPE_FIREWALL_RULES -> {
                    require(fileVersion == FILE_VERSION) { "Unsupported backup file version: $fileVersion." }
                    val rulesArr = root.optJSONArray("firewallRules")
                        ?: throw IllegalArgumentException("Corrupted backup: missing firewallRules array.")
                    val expectedChecksum = root.optString("integritySha256")
                    val actualChecksum = sha256Hex("$TYPE_FIREWALL_RULES|$fileVersion|$rulesArr")
                    require(expectedChecksum.isNotBlank() && expectedChecksum == actualChecksum) {
                        "Backup integrity check failed: file appears corrupted or modified."
                    }
                    val parsed = parseRules(rulesArr)
                    BackupPreview(
                        kind = BackupKind.FIREWALL_RULES,
                        kindLabel = "Firewall Allowlist & Blocklist",
                        fileVersion = fileVersion,
                        appVersion = appVersion,
                        createdAtMillis = createdAt,
                        isEncrypted = false,
                        isLockedEncrypted = false,
                        integrityVerified = true,
                        allowRulesCount = parsed.count { it.action == FirewallRuleAction.ALLOW },
                        blockRulesCount = parsed.count { it.action == FirewallRuleAction.BLOCK },
                        sampleTitles = parsed.take(4).map { "${it.action.label}: ${it.domain}" }
                    )
                }

                TYPE_INCIDENTS_ALERTS -> {
                    require(fileVersion == FILE_VERSION) { "Unsupported backup file version: $fileVersion." }
                    val incArr = root.optJSONArray("incidents")
                        ?: throw IllegalArgumentException("Corrupted backup: missing incidents array.")
                    val alertArr = root.optJSONArray("networkAlerts")
                        ?: throw IllegalArgumentException("Corrupted backup: missing networkAlerts array.")
                    val expectedChecksum = root.optString("integritySha256")
                    val actualChecksum = sha256Hex("$TYPE_INCIDENTS_ALERTS|$fileVersion|$incArr|$alertArr")
                    require(expectedChecksum.isNotBlank() && expectedChecksum == actualChecksum) {
                        "Backup integrity check failed: file appears corrupted or modified."
                    }
                    val incs = parseIncidents(incArr)
                    val alerts = parseAlerts(alertArr)
                    BackupPreview(
                        kind = BackupKind.INCIDENTS_ALERTS,
                        kindLabel = "Security Incidents & Alerts",
                        fileVersion = fileVersion,
                        appVersion = appVersion,
                        createdAtMillis = createdAt,
                        isEncrypted = false,
                        isLockedEncrypted = false,
                        integrityVerified = true,
                        incidentsCount = incs.size,
                        alertsCount = alerts.size,
                        sampleTitles = (incs.take(2).map { "Incident: ${it.title}" } + alerts.take(2).map { "Alert: ${it.title}" })
                    )
                }

                TYPE_LEGACY_FULL, TYPE_LEGACY_RULES -> {
                    val rules = parseRules(root.optJSONArray("firewallRules"))
                    val entriesLen = root.optJSONArray("entries")?.length() ?: 0
                    val incsLen = root.optJSONArray("incidents")?.length() ?: 0
                    val alertsLen = root.optJSONArray("networkAlerts")?.length() ?: 0
                    BackupPreview(
                        kind = if (type == TYPE_LEGACY_RULES) BackupKind.FIREWALL_RULES else BackupKind.PORTABLE_SAFE,
                        kindLabel = if (type == TYPE_LEGACY_RULES) "Legacy Firewall Rules (v1)" else "Legacy Portable Backup (v1)",
                        fileVersion = fileVersion,
                        appVersion = appVersion,
                        createdAtMillis = createdAt,
                        isEncrypted = false,
                        isLockedEncrypted = false,
                        integrityVerified = false,
                        allowRulesCount = rules.count { it.action == FirewallRuleAction.ALLOW },
                        blockRulesCount = rules.count { it.action == FirewallRuleAction.BLOCK },
                        entriesCount = if (type == TYPE_LEGACY_RULES) 0 else entriesLen,
                        incidentsCount = if (type == TYPE_LEGACY_RULES) 0 else incsLen,
                        alertsCount = if (type == TYPE_LEGACY_RULES) 0 else alertsLen,
                        sampleTitles = rules.take(4).map { "${it.action.label}: ${it.domain}" },
                        warningNote = "Legacy v1 backup format (no SHA-256 checksum). Verify its source before restoring."
                    )
                }

                else -> throw IllegalArgumentException("Unsupported backup type: \"$type\".")
            }
        }
    }

    /**
     * Decrypts an encrypted v4.0 backup using AES-256-GCM and returns a verified preview.
     */
    fun decryptAndPreview(rawJson: String, passphrase: String): Result<BackupPreview> {
        return runCatching {
            val payload = decryptEnvelope(rawJson, passphrase)
            val rules = parseRules(payload.optJSONArray("firewallRules"))
            val incs = parseIncidents(payload.optJSONArray("incidents"))
            val alerts = parseAlerts(payload.optJSONArray("networkAlerts"))
            val entries = parseSafeEntries(payload.optJSONArray("safeEntries"))
            BackupPreview(
                kind = BackupKind.ENCRYPTED_VAULT,
                kindLabel = "Encrypted Vault Backup (Verified)",
                fileVersion = payload.optString("fileVersion", FILE_VERSION),
                appVersion = payload.optString("appVersion", SENTINEL_APP_VERSION),
                createdAtMillis = payload.optLong("createdAtMillis", 0L),
                isEncrypted = true,
                isLockedEncrypted = false,
                integrityVerified = true,
                allowRulesCount = rules.count { it.action == FirewallRuleAction.ALLOW },
                blockRulesCount = rules.count { it.action == FirewallRuleAction.BLOCK },
                entriesCount = entries.size,
                incidentsCount = incs.size,
                alertsCount = alerts.size,
                sampleTitles = (
                    entries.take(2).map { "Note: ${it.title}" } +
                        incs.take(1).map { "Incident: ${it.title}" } +
                        rules.take(1).map { "${it.action.label}: ${it.domain}" }
                    )
            )
        }
    }

    /**
     * Restores a validated backup into the current snapshot.
     * Supports Merge or Replace while NEVER overwriting Master PIN hashes or Android Keystore keys.
     */
    fun restoreFromPayload(
        rawJson: String,
        current: VaultSnapshot,
        replaceExisting: Boolean,
        passphrase: String? = null
    ): Result<Pair<VaultSnapshot, BackupKind>> {
        return runCatching {
            val root = JSONObject(rawJson.trim())
            val type = root.optString("type")
            when (type) {
                TYPE_ENCRYPTED_VAULT -> {
                    require(!passphrase.isNullOrBlank()) { "Enter the backup passphrase to decrypt and restore." }
                    val payload = decryptEnvelope(rawJson, passphrase)
                    val restoredRules = parseRules(payload.optJSONArray("firewallRules"))
                    val restoredIncidents = parseIncidents(payload.optJSONArray("incidents"))
                    val restoredAlerts = parseAlerts(payload.optJSONArray("networkAlerts"))
                    val restoredEntries = parseSafeEntries(payload.optJSONArray("safeEntries"))

                    fun readSet(key: String): Set<String> {
                        val arr = payload.optJSONArray(key) ?: return emptySet()
                        return buildSet {
                            for (i in 0 until arr.length()) {
                                val v = arr.optString(i)
                                if (v.isNotBlank()) add(v)
                            }
                        }
                    }

                    val updated = current.copy(
                        entries = if (replaceExisting) restoredEntries.distinctBy { it.id }
                        else (current.entries + restoredEntries).distinctBy { it.id },
                        firewallRules = if (replaceExisting) restoredRules.distinctBy { "${it.domain}:${it.action}" }
                        else (current.firewallRules + restoredRules).distinctBy { "${it.domain}:${it.action}" },
                        incidents = if (replaceExisting) restoredIncidents.distinctBy { it.id }
                        else (restoredIncidents + current.incidents).distinctBy { it.id }.take(100),
                        networkAlerts = if (replaceExisting) restoredAlerts.distinctBy { it.id }
                        else (restoredAlerts + current.networkAlerts).distinctBy { it.id }.take(50),
                        settings = current.settings.copy(
                            firewallEnabled = payload.optBoolean("firewallEnabled", current.settings.firewallEnabled),
                            checkedSafetyIds = if (replaceExisting) readSet("checkedSafetyIds") else current.settings.checkedSafetyIds + readSet("checkedSafetyIds"),
                            enabledTwoFactorIds = if (replaceExisting) readSet("enabledTwoFactorIds") else current.settings.enabledTwoFactorIds + readSet("enabledTwoFactorIds"),
                            checkedWifiIds = if (replaceExisting) readSet("checkedWifiIds") else current.settings.checkedWifiIds + readSet("checkedWifiIds"),
                            checkedPrivacyIds = if (replaceExisting) readSet("checkedPrivacyIds") else current.settings.checkedPrivacyIds + readSet("checkedPrivacyIds"),
                            checkedDeviceIds = if (replaceExisting) readSet("checkedDeviceIds") else current.settings.checkedDeviceIds + readSet("checkedDeviceIds"),
                            reviewedPermissionIds = if (replaceExisting) readSet("reviewedPermissionIds") else current.settings.reviewedPermissionIds + readSet("reviewedPermissionIds")
                        )
                    )
                    updated to BackupKind.ENCRYPTED_VAULT
                }

                TYPE_FIREWALL_RULES -> {
                    inspectAndValidate(rawJson).getOrThrow()
                    val rules = parseRules(root.optJSONArray("firewallRules"))
                    val updatedRules = if (replaceExisting) rules.distinctBy { "${it.domain}:${it.action}" }
                    else (current.firewallRules + rules).distinctBy { "${it.domain}:${it.action}" }
                    current.copy(firewallRules = updatedRules) to BackupKind.FIREWALL_RULES
                }

                TYPE_INCIDENTS_ALERTS -> {
                    inspectAndValidate(rawJson).getOrThrow()
                    val incs = parseIncidents(root.optJSONArray("incidents"))
                    val alerts = parseAlerts(root.optJSONArray("networkAlerts"))
                    current.copy(
                        incidents = if (replaceExisting) incs.distinctBy { it.id }
                        else (incs + current.incidents).distinctBy { it.id }.take(100),
                        networkAlerts = if (replaceExisting) alerts.distinctBy { it.id }
                        else (alerts + current.networkAlerts).distinctBy { it.id }.take(50)
                    ) to BackupKind.INCIDENTS_ALERTS
                }

                TYPE_LEGACY_FULL, TYPE_LEGACY_RULES -> {
                    val restored = VaultBackupCodec.restoreFromJson(rawJson, current, replaceExisting).getOrThrow()
                    val kind = if (type == TYPE_LEGACY_RULES) BackupKind.FIREWALL_RULES else BackupKind.PORTABLE_SAFE
                    restored to kind
                }

                else -> throw IllegalArgumentException("Unsupported backup format.")
            }
        }
    }

    private fun decryptEnvelope(rawJson: String, passphrase: String): JSONObject {
        val root = JSONObject(rawJson.trim())
        require(root.optString("type") == TYPE_ENCRYPTED_VAULT) { "Not an encrypted v4.0 vault backup." }
        val crypto = root.optJSONObject("crypto")
            ?: throw IllegalArgumentException("Corrupted encrypted backup metadata.")
        val salt = Base64.decode(crypto.getString("saltBase64"), Base64.NO_WRAP)
        val iv = Base64.decode(crypto.getString("ivBase64"), Base64.NO_WRAP)
        val ciphertext = Base64.decode(root.getString("ciphertextBase64"), Base64.NO_WRAP)
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance(CIPHER_NAME)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plaintext = try {
            cipher.doFinal(ciphertext)
        } catch (_: AEADBadTagException) {
            throw SecurityException("Decryption failed: wrong passphrase or tampered backup file.")
        }
        val str = String(plaintext, Charsets.UTF_8)
        plaintext.fill(0)
        return JSONObject(str)
    }

    private fun serializeRules(rules: List<FirewallRule>): JSONArray = JSONArray().apply {
        rules.forEach { r ->
            put(JSONObject().apply {
                put("id", r.id)
                put("domain", r.domain)
                put("action", r.action.name)
                put("enabled", r.enabled)
                put("note", r.note)
            })
        }
    }

    private fun parseRules(arr: JSONArray?): List<FirewallRule> = buildList {
        val items = arr ?: return@buildList
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val domain = LocalFirewall.normalizeDomain(obj.optString("domain"))
            if (!LocalFirewall.isValidDomain(domain)) continue
            val action = runCatching { FirewallRuleAction.valueOf(obj.optString("action", "BLOCK")) }
                .getOrDefault(FirewallRuleAction.BLOCK)
            add(FirewallRule(id = obj.optString("id", UUID.randomUUID().toString()), domain = domain, action = action, enabled = obj.optBoolean("enabled", true), note = obj.optString("note")))
        }
    }

    private fun serializeIncidents(incidents: List<SecurityIncident>): JSONArray = JSONArray().apply {
        incidents.forEach { inc ->
            put(JSONObject().apply {
                put("id", inc.id)
                put("title", inc.title)
                put("description", inc.description)
                put("severity", inc.severity.name)
                put("status", inc.status.name)
                put("createdAtMillis", inc.createdAtMillis)
                put("updatedAtMillis", inc.updatedAtMillis)
            })
        }
    }

    private fun parseIncidents(arr: JSONArray?): List<SecurityIncident> = buildList {
        val items = arr ?: return@buildList
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            if (title.isBlank()) continue
            val created = obj.optLong("createdAtMillis", System.currentTimeMillis())
            add(SecurityIncident(id = obj.optString("id", UUID.randomUUID().toString()), title = title, description = obj.optString("description"), severity = SocSeverity.fromName(obj.optString("severity", "MEDIUM")), status = IncidentStatus.fromName(obj.optString("status", "OPEN")), createdAtMillis = created, updatedAtMillis = obj.optLong("updatedAtMillis", created)))
        }
    }

    private fun serializeAlerts(alerts: List<NetworkAlert>): JSONArray = JSONArray().apply {
        alerts.forEach { a ->
            put(JSONObject().apply {
                put("id", a.id)
                put("title", a.title)
                put("detail", a.detail)
                put("severity", a.severity.name)
                put("host", a.host)
                put("timestampMillis", a.timestampMillis)
                put("resolved", a.resolved)
            })
        }
    }

    private fun parseAlerts(arr: JSONArray?): List<NetworkAlert> = buildList {
        val items = arr ?: return@buildList
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            if (title.isBlank()) continue
            val sev = runCatching { NetworkAlertSeverity.valueOf(obj.optString("severity", "INFO")) }
                .getOrDefault(NetworkAlertSeverity.INFO)
            add(NetworkAlert(id = obj.optString("id", UUID.randomUUID().toString()), title = title, detail = obj.optString("detail"), severity = sev, host = obj.optString("host"), timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()), resolved = obj.optBoolean("resolved", false)))
        }
    }

    /**
     * Strictly strips secret credential values (passwords, API keys, cards, CVVs) so even
     * encrypted backups never carry banking credentials, OTPs, UPI PINs, or passwords.
     */
    private fun serializeSafeEntriesExcludingCredentials(entries: List<VaultEntry>): JSONArray = JSONArray().apply {
        entries.filter { it.type == VaultEntryType.SECURE_NOTE }.forEach { entry ->
            put(JSONObject().apply {
                put("id", entry.id)
                put("type", VaultEntryType.SECURE_NOTE.name)
                put("title", entry.title)
                put("noteText", entry.secretValue)
                put("tag", entry.tag)
                put("isFavorite", entry.isFavorite)
            })
        }
    }

    private fun parseSafeEntries(arr: JSONArray?): List<VaultEntry> = buildList {
        val items = arr ?: return@buildList
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            add(
                VaultEntry(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    type = VaultEntryType.SECURE_NOTE,
                    title = obj.optString("title").ifBlank { "Private Note" },
                    secretValue = obj.optString("noteText"),
                    tag = obj.optString("tag"),
                    isFavorite = obj.optBoolean("isFavorite", false)
                )
            )
        }
    }
}
