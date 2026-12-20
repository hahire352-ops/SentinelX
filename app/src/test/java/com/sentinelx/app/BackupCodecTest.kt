package com.sentinelx.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupCodecTest {

    @Test
    fun exportAndRestoreRoundTripPreservesDataAndExcludesPin() {
        val source = VaultSnapshot(
            entries = listOf(
                VaultEntry(
                    id = "entry-1",
                    type = VaultEntryType.SECURE_NOTE,
                    title = "Recovery Checklist",
                    secretValue = "keep-safe-note",
                    notes = "Encrypted locally"
                )
            ),
            settings = SecuritySettings(
                pinSaltBase64 = "secret-salt-do-not-export",
                pinHashBase64 = "secret-hash-do-not-export",
                firewallEnabled = false,
                checkedSafetyIds = setOf("screen_lock"),
                enabledTwoFactorIds = setOf("email"),
                checkedWifiIds = setOf("wifi_wpa3"),
                checkedPrivacyIds = setOf("privacy_no_otp")
            ),
            firewallRules = listOf(
                FirewallRule(
                    id = "rule-1",
                    domain = "ads.example",
                    action = FirewallRuleAction.BLOCK,
                    enabled = true,
                    note = "Tracker"
                )
            )
        )

        val json = VaultBackupCodec.exportJson(source)
        assertFalse(json.contains("secret-salt-do-not-export"))
        assertFalse(json.contains("secret-hash-do-not-export"))
        assertFalse(json.contains("pinHashBase64"))

        val target = VaultSnapshot(
            settings = SecuritySettings(
                pinSaltBase64 = "existing-device-salt",
                pinHashBase64 = "existing-device-hash",
                firewallEnabled = true
            )
        )
        val restored = VaultBackupCodec.restoreFromJson(json, target).getOrThrow()

        assertEquals(1, restored.entries.size)
        assertEquals("Recovery Checklist", restored.entries.first().title)
        assertEquals("keep-safe-note", restored.entries.first().secretValue)
        assertEquals(1, restored.firewallRules.size)
        assertEquals("ads.example", restored.firewallRules.first().domain)
        assertEquals(FirewallRuleAction.BLOCK, restored.firewallRules.first().action)
        assertFalse(restored.settings.firewallEnabled)
        assertTrue(restored.settings.checkedSafetyIds.contains("screen_lock"))
        assertTrue(restored.settings.enabledTwoFactorIds.contains("email"))
        assertTrue(restored.settings.checkedWifiIds.contains("wifi_wpa3"))
        assertTrue(restored.settings.checkedPrivacyIds.contains("privacy_no_otp"))
        assertEquals("existing-device-salt", restored.settings.pinSaltBase64)
        assertEquals("existing-device-hash", restored.settings.pinHashBase64)
    }

    @Test
    fun restoreRejectsInvalidFormatAndMalformedJson() {
        val current = VaultSnapshot()
        assertTrue(VaultBackupCodec.restoreFromJson("{not json", current).isFailure)
        assertTrue(VaultBackupCodec.restoreFromJson("""{"type":"other_app_v1"}""", current).isFailure)
    }

    @Test
    fun legacySchemaMigratesFlagSecureOffAndV4PreservesUserChoice() {
        val tempFile = java.nio.file.Files.createTempFile("sentinelx_mig", ".enc").toFile()
        try {
            val keyProvider = object : VaultKeyProvider {
                override val keyAlias = "mig_test"
                override val isHardwareKeystore = false
                private var key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
                override fun getOrCreateKey() = key
                override fun rotateKey() = key
            }
            val vault = SecureVault(tempFile, keyProvider)

            // Simulate a legacy v3 encrypted vault where screenCaptureBlocked was true by default
            val legacyJson = """
                {
                  "schemaVersion": 3,
                  "entries": [],
                  "linkHistory": [],
                  "firewallRules": [],
                  "firewallEvents": [],
                  "settings": { "screenCaptureBlocked": true, "firewallEnabled": true }
                }
            """.trimIndent().toByteArray(Charsets.UTF_8)
            tempFile.writeBytes(vault.encrypt(legacyJson, keyProvider.getOrCreateKey()))
            val migrated = vault.loadVault()
            assertFalse("Schema < 4 must migrate FLAG_SECURE off so streaming preview isn't black", migrated.settings.screenCaptureBlocked)

            // Saving on v4 preserves explicit user opt-in to FLAG_SECURE and firewall counters
            vault.saveSnapshot(
                migrated.copy(
                    settings = migrated.settings.copy(
                        screenCaptureBlocked = true,
                        firewallTotalBlocked = 7,
                        firewallTotalAllowed = 12,
                        firewallTotalWarned = 3
                    )
                )
            )
            val reloaded = vault.loadVault()
            assertTrue("Schema v4+ must respect user's explicit FLAG_SECURE choice", reloaded.settings.screenCaptureBlocked)
            assertEquals(7, reloaded.settings.firewallTotalBlocked)
            assertEquals(12, reloaded.settings.firewallTotalAllowed)
            assertEquals(3, reloaded.settings.firewallTotalWarned)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun networkPreferencesAndAlertsPersistInVault() {
        val tempFile = java.nio.file.Files.createTempFile("sentinelx_net", ".enc").toFile()
        try {
            val keyProvider = object : VaultKeyProvider {
                override val keyAlias = "net_test"
                override val isHardwareKeystore = false
                private var key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
                override fun getOrCreateKey() = key
                override fun rotateKey() = key
            }
            val vault = SecureVault(tempFile, keyProvider)
            val now = 1_760_000_000_000L
            val snapshot = VaultSnapshot(
                networkAlerts = listOf(
                    NetworkAlert(
                        title = "Insecure HTTP link detected",
                        detail = "Unencrypted HTTP connection warned.",
                        severity = NetworkAlertSeverity.WARNING,
                        host = "example.org",
                        timestampMillis = now
                    )
                ),
                settings = SecuritySettings(
                    lastNetworkCheckMillis = now,
                    preferredDnsProvider = DnsProviderPreset.QUAD9.name,
                    customDnsHostname = "dns.myhome.example"
                )
            )
            vault.saveSnapshot(snapshot)
            val loaded = vault.loadVault()

            assertEquals(now, loaded.settings.lastNetworkCheckMillis)
            assertEquals("QUAD9", loaded.settings.preferredDnsProvider)
            assertEquals("dns.myhome.example", loaded.settings.customDnsHostname)
            assertEquals(1, loaded.networkAlerts.size)
            assertEquals("example.org", loaded.networkAlerts.first().host)
            assertEquals(NetworkAlertSeverity.WARNING, loaded.networkAlerts.first().severity)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun networkHelpersUpgradeHttpAndResolveDnsPresets() {
        assertEquals("https://example.com/login", NetworkInspector.upgradeHttpToHttps("http://example.com/login"))
        assertEquals(null, NetworkInspector.upgradeHttpToHttps("https://example.com"))
        assertEquals(null, NetworkInspector.upgradeHttpToHttps("javascript:alert(1)"))
        assertEquals(DnsProviderPreset.QUAD9, DnsProviderPreset.fromId("quad9"))
        assertEquals(DnsProviderPreset.CLOUDFLARE, DnsProviderPreset.fromId("unknown_preset"))
    }

    @Test
    fun threatJsonReportExcludesPrivateParamsAndIncludesLimitations() {
        val assessment = LinkChecker.assess("https://paypa1.com/login?token=TOP_SECRET_TOKEN&pw=12345")
        val fwEval = LocalFirewall.evaluate("https://paypa1.com/login?token=TOP_SECRET_TOKEN&pw=12345", true, emptyList())
        val intel = ThreatIntelResult(
            providerName = "Not configured",
            status = ThreatIntelStatus.UNAVAILABLE,
            summary = "Live intel unavailable",
            sanitizedTarget = "https://paypa1.com"
        )
        val json = ThreatReportBuilder.buildJsonReport(assessment, fwEval, intel)
        assertTrue(json.contains("scanDate"))
        assertTrue(json.contains("urlHostname"))
        assertTrue(json.contains("paypa1.com"))
        assertTrue(json.contains("findings"))
        assertTrue(json.contains("limitations"))
        assertFalse("Query token must never appear in exported report", json.contains("TOP_SECRET_TOKEN"))
        assertFalse("Password query param must never appear in exported report", json.contains("12345"))
    }

    @Test
    fun socIncidentsAndResolvedAlertsPersistInVault() {
        val tempFile = java.nio.file.Files.createTempFile("sentinelx_soc", ".enc").toFile()
        try {
            val keyProvider = object : VaultKeyProvider {
                override val keyAlias = "soc_test"
                override val isHardwareKeystore = false
                private var key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
                override fun getOrCreateKey() = key
                override fun rotateKey() = key
            }
            val vault = SecureVault(tempFile, keyProvider)
            val snapshot = VaultSnapshot(
                incidents = listOf(
                    SecurityIncident(
                        id = "inc-1",
                        title = "Suspicious SMS link",
                        description = "Did not click link; blocked domain locally.",
                        severity = SocSeverity.HIGH,
                        status = IncidentStatus.INVESTIGATING,
                        createdAtMillis = 1_760_000_000_000L,
                        updatedAtMillis = 1_760_000_005_000L
                    )
                ),
                networkAlerts = listOf(
                    NetworkAlert(
                        id = "al-1",
                        title = "Blocked host",
                        detail = "Rule matched",
                        severity = NetworkAlertSeverity.CRITICAL,
                        host = "evil.example",
                        timestampMillis = 1_760_000_002_000L,
                        resolved = true
                    )
                ),
                settings = SecuritySettings(lastManualScanAtMillis = 1_760_000_010_000L)
            )
            vault.saveSnapshot(snapshot)
            val loaded = vault.loadVault()

            assertEquals(1, loaded.incidents.size)
            assertEquals("Suspicious SMS link", loaded.incidents.first().title)
            assertEquals(SocSeverity.HIGH, loaded.incidents.first().severity)
            assertEquals(IncidentStatus.INVESTIGATING, loaded.incidents.first().status)
            assertTrue(loaded.networkAlerts.first().resolved)
            assertEquals(NetworkAlertSeverity.CRITICAL, loaded.networkAlerts.first().severity)
            assertEquals(1_760_000_010_000L, loaded.settings.lastManualScanAtMillis)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun socTimelineSortsNewestFirstAndReportExcludesSecrets() {
        val snapshot = VaultSnapshot(
            entries = listOf(
                VaultEntry(
                    type = VaultEntryType.LOGIN,
                    title = "Bank Login",
                    secretValue = "ULTRA_SECRET_PASSWORD_999"
                )
            ),
            firewallEvents = listOf(
                FirewallEvent(
                    urlOrDomain = "https://bad.example",
                    host = "bad.example",
                    decision = FirewallDecision.BLOCKED,
                    reason = "Blocklist match",
                    timestampMillis = 1000L
                )
            ),
            networkAlerts = listOf(
                NetworkAlert(
                    title = "HTTP warning",
                    detail = "Insecure scheme",
                    severity = NetworkAlertSeverity.MEDIUM,
                    host = "plain.example",
                    timestampMillis = 3000L
                )
            ),
            incidents = listOf(
                SecurityIncident(
                    title = "Phishing report",
                    description = "Logged manually",
                    severity = SocSeverity.CRITICAL,
                    status = IncidentStatus.OPEN,
                    createdAtMillis = 2000L,
                    updatedAtMillis = 2000L
                )
            ),
            settings = SecuritySettings(
                pinSaltBase64 = "PIN_SALT_SECRET",
                pinHashBase64 = "PIN_HASH_SECRET"
            )
        )

        val timeline = SocEngine.buildTimeline(snapshot)
        assertEquals(3, timeline.size)
        assertEquals(SocEventCategory.ALERT, timeline[0].category)
        assertEquals(SocEventCategory.INCIDENT, timeline[1].category)
        assertEquals(SocEventCategory.FIREWALL, timeline[2].category)

        val audit = SecurityAuditor.audit(snapshot.entries, snapshot.settings)
        val reportJson = SocEngine.buildSocJsonReport(snapshot, audit)
        assertTrue(reportJson.contains("sentinelx_soc_report_v2"))
        assertTrue(reportJson.contains("\"appVersion\": \"4.0\""))
        assertTrue(reportJson.contains("findings"))
        assertTrue(reportJson.contains("incidents"))
        assertTrue(reportJson.contains("recommendations"))
        assertFalse(reportJson.contains("ULTRA_SECRET_PASSWORD_999"))
        assertFalse(reportJson.contains("PIN_SALT_SECRET"))
        assertFalse(reportJson.contains("PIN_HASH_SECRET"))
    }

    @Test
    fun backupCodecSupportsFirewallRulesOnlyAndValidationSummary() {
        val rules = listOf(
            FirewallRule(domain = "tracker.example", action = FirewallRuleAction.BLOCK),
            FirewallRule(domain = "trusted.example", action = FirewallRuleAction.ALLOW)
        )
        val rulesJson = VaultBackupCodec.exportFirewallRulesJson(rules)
        val validation = VaultBackupCodec.validateBackupJson(rulesJson).getOrThrow()
        assertTrue(validation.isRulesOnly)
        assertEquals(2, validation.rulesCount)

        val existing = VaultSnapshot(
            entries = listOf(VaultEntry(type = VaultEntryType.SECURE_NOTE, title = "Keep Me", secretValue = "val")),
            firewallRules = listOf(FirewallRule(domain = "old.example", action = FirewallRuleAction.BLOCK))
        )
        val merged = VaultBackupCodec.restoreFromJson(rulesJson, existing, replaceExisting = false).getOrThrow()
        assertEquals(1, merged.entries.size)
        assertEquals(3, merged.firewallRules.size)

        val replaced = VaultBackupCodec.restoreFromJson(rulesJson, existing, replaceExisting = true).getOrThrow()
        assertEquals(1, replaced.entries.size)
        assertEquals(2, replaced.firewallRules.size)

        assertTrue(VaultBackupCodec.validateBackupJson("{bad").isFailure)
    }

    @Test
    fun deviceProtectionFieldsPersistAndReportExcludesSecrets() {
        val tempFile = java.nio.file.Files.createTempFile("sentinelx_dev3", ".enc").toFile()
        try {
            val keyProvider = object : VaultKeyProvider {
                override val keyAlias = "dev3_test"
                override val isHardwareKeystore = false
                private var key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
                override fun getOrCreateKey() = key
                override fun rotateKey() = key
            }
            val vault = SecureVault(tempFile, keyProvider)
            val snapshot = VaultSnapshot(
                entries = listOf(
                    VaultEntry(
                        type = VaultEntryType.SECURE_NOTE,
                        title = "Recovery Codes",
                        secretValue = "SECRET_RECOVERY_CODE_987654"
                    )
                ),
                settings = SecuritySettings(
                    pinSaltBase64 = "SALT_NEVER_EXPORT",
                    pinHashBase64 = "HASH_NEVER_EXPORT",
                    checkedDeviceIds = setOf("dev_play_protect", "dev_unknown_apps"),
                    reviewedPermissionIds = setOf("perm_camera", "perm_mic"),
                    lastDeviceCheckAtMillis = 1_760_100_000_000L
                )
            )
            vault.saveSnapshot(snapshot)
            val loaded = vault.loadVault()

            assertEquals(setOf("dev_play_protect", "dev_unknown_apps"), loaded.settings.checkedDeviceIds)
            assertEquals(setOf("perm_camera", "perm_mic"), loaded.settings.reviewedPermissionIds)
            assertEquals(1_760_100_000_000L, loaded.settings.lastDeviceCheckAtMillis)

            val status = DeviceSecurityStatus(
                androidVersion = "15",
                apiLevel = 35,
                securityPatch = "2026-10-01",
                deviceModel = "Test Pixel",
                isScreenLockSecure = true,
                biometricStatus = BiometricStatus.AVAILABLE
            )
            val json = DeviceSecurityReportBuilder.buildJsonReport(
                status = status,
                snapshot = loaded,
                deviceChecklistTotal = 7,
                permissionGuideTotal = 4
            )
            assertTrue(json.contains("sentinelx_device_security_report_v3"))
            assertTrue(json.contains("\"appVersion\": \"4.0\""))
            assertTrue(json.contains("findings"))
            assertTrue(json.contains("recommendations"))
            assertTrue(json.contains("limitations"))
            assertFalse(json.contains("SECRET_RECOVERY_CODE_987654"))
            assertFalse(json.contains("SALT_NEVER_EXPORT"))
            assertFalse(json.contains("HASH_NEVER_EXPORT"))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun v4EncryptedBackupRoundTripRejectsWrongKeyAndExcludesCredentials() {
        val source = VaultSnapshot(
            entries = listOf(
                VaultEntry(type = VaultEntryType.LOGIN, title = "Bank", secretValue = "SUPER_BANK_PW"),
                VaultEntry(type = VaultEntryType.CARD, title = "Visa", secretValue = "4111-SECRET-CVV"),
                VaultEntry(type = VaultEntryType.SECURE_NOTE, title = "Safe Checklist Note", secretValue = "Offline tips")
            ),
            firewallRules = listOf(
                FirewallRule(domain = "blocked.example", action = FirewallRuleAction.BLOCK),
                FirewallRule(domain = "allowed.example", action = FirewallRuleAction.ALLOW)
            ),
            incidents = listOf(
                SecurityIncident(title = "Phish Attempt", description = "Reported manually", severity = SocSeverity.HIGH)
            ),
            networkAlerts = listOf(
                NetworkAlert(title = "HTTP Alert", detail = "Insecure link", severity = NetworkAlertSeverity.MEDIUM, host = "http.example")
            ),
            settings = SecuritySettings(pinSaltBase64 = "SECRET_PIN_SALT", pinHashBase64 = "SECRET_PIN_HASH")
        )

        val encrypted = BackupCenterV4.exportEncryptedVaultBackup(source, "StrongPass!2026").getOrThrow()
        assertFalse(encrypted.contains("SUPER_BANK_PW"))
        assertFalse(encrypted.contains("4111-SECRET-CVV"))
        assertFalse(encrypted.contains("SECRET_PIN_SALT"))
        assertFalse(encrypted.contains("SECRET_PIN_HASH"))
        assertEquals(
            "AES/GCM/NoPadding",
            org.json.JSONObject(encrypted).getJSONObject("crypto").getString("algorithm")
        )
        assertTrue(encrypted.contains("\"fileVersion\": \"4.0\""))

        // Locked preview before passphrase
        val lockedPreview = BackupCenterV4.inspectAndValidate(encrypted).getOrThrow()
        assertTrue(lockedPreview.isEncrypted)
        assertTrue(lockedPreview.isLockedEncrypted)

        // Wrong passphrase must fail GCM authentication
        assertTrue(BackupCenterV4.decryptAndPreview(encrypted, "WrongPassphrase").isFailure)

        // Correct passphrase verifies & previews without passwords/cards
        val verifiedPreview = BackupCenterV4.decryptAndPreview(encrypted, "StrongPass!2026").getOrThrow()
        assertTrue(verifiedPreview.integrityVerified)
        assertFalse(verifiedPreview.isLockedEncrypted)
        assertEquals(1, verifiedPreview.allowRulesCount)
        assertEquals(1, verifiedPreview.blockRulesCount)
        assertEquals(1, verifiedPreview.entriesCount) // only safe note, LOGIN & CARD stripped
        assertEquals(1, verifiedPreview.incidentsCount)
        assertEquals(1, verifiedPreview.alertsCount)

        // Tampered ciphertext must fail GCM authentication
        val tampered = encrypted.replaceFirst("\"ciphertextBase64\": \"", "\"ciphertextBase64\": \"AAAA")
        assertTrue(BackupCenterV4.decryptAndPreview(tampered, "StrongPass!2026").isFailure)

        // Restore merges cleanly and preserves device PIN
        val target = VaultSnapshot(settings = SecuritySettings(pinHashBase64 = "KEEP_DEVICE_HASH", pinSaltBase64 = "KEEP_DEVICE_SALT"))
        val (restored, kind) = BackupCenterV4.restoreFromPayload(encrypted, target, replaceExisting = false, passphrase = "StrongPass!2026").getOrThrow()
        assertEquals(BackupKind.ENCRYPTED_VAULT, kind)
        assertEquals(2, restored.firewallRules.size)
        assertEquals(1, restored.entries.size)
        assertEquals("Safe Checklist Note", restored.entries.first().title)
        assertEquals("KEEP_DEVICE_HASH", restored.settings.pinHashBase64)
        assertEquals("KEEP_DEVICE_SALT", restored.settings.pinSaltBase64)
    }

    @Test
    fun v4RulesAndIncidentsExportsDetectTamperingAndPersistHistory() {
        val rulesJson = BackupCenterV4.exportFirewallRulesJson(
            listOf(
                FirewallRule(domain = "ads.example", action = FirewallRuleAction.BLOCK),
                FirewallRule(domain = "docs.example", action = FirewallRuleAction.ALLOW)
            )
        )
        val preview = BackupCenterV4.inspectAndValidate(rulesJson).getOrThrow()
        assertTrue(preview.integrityVerified)
        assertEquals(1, preview.allowRulesCount)
        assertEquals(1, preview.blockRulesCount)

        // Tampering a domain invalidates SHA-256 checksum
        val tamperedRules = rulesJson.replace("ads.example", "evil.example")
        assertTrue(BackupCenterV4.inspectAndValidate(tamperedRules).isFailure)

        // Incidents & alerts export validates cleanly
        val incJson = BackupCenterV4.exportIncidentsAndAlertsJson(
            incidents = listOf(SecurityIncident(title = "Test Inc", description = "Desc", severity = SocSeverity.CRITICAL)),
            alerts = listOf(NetworkAlert(title = "Test Alert", detail = "Detail", severity = NetworkAlertSeverity.HIGH))
        )
        val incPreview = BackupCenterV4.inspectAndValidate(incJson).getOrThrow()
        assertTrue(incPreview.integrityVerified)
        assertEquals(1, incPreview.incidentsCount)
        assertEquals(1, incPreview.alertsCount)

        // Corrupted JSON and unsupported types rejected
        assertTrue(BackupCenterV4.inspectAndValidate("{not-json").isFailure)
        assertTrue(BackupCenterV4.inspectAndValidate("""{"type":"unknown_backup"}""").isFailure)

        // Backup history persists in SecureVault
        val tempFile = java.nio.file.Files.createTempFile("sentinelx_bkhist", ".enc").toFile()
        try {
            val keyProvider = object : VaultKeyProvider {
                override val keyAlias = "bk_hist_test"
                override val isHardwareKeystore = false
                private var key = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
                override fun getOrCreateKey() = key
                override fun rotateKey() = key
            }
            val vault = SecureVault(tempFile, keyProvider)
            val snap = VaultSnapshot(
                backupHistory = listOf(
                    BackupHistoryRecord(
                        kind = BackupKind.ENCRYPTED_VAULT,
                        action = "Exported",
                        fileVersion = "4.0",
                        summary = "AES-256-GCM test backup",
                        encrypted = true
                    )
                )
            )
            vault.saveSnapshot(snap)
            val loaded = vault.loadVault()
            assertEquals(1, loaded.backupHistory.size)
            assertTrue(loaded.backupHistory.first().encrypted)
            assertEquals("4.0", loaded.backupHistory.first().fileVersion)
        } finally {
            tempFile.delete()
        }
    }
}




