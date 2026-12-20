package com.sentinelx.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

private class InMemoryVaultKeyProvider(
    override val keyAlias: String = "test_alias"
) : VaultKeyProvider {
    override val isHardwareKeystore: Boolean = false
    private var secretKey: SecretKey = generateAesKey()

    override fun getOrCreateKey(): SecretKey = secretKey

    override fun rotateKey(): SecretKey {
        secretKey = generateAesKey()
        return secretKey
    }

    private fun generateAesKey(): SecretKey = KeyGenerator.getInstance("AES").apply {
        init(256)
    }.generateKey()
}

class SentinelXUnitTest {

    @Test
    fun linkCheckerFlagsPhishingPatterns() {
        val clean = LinkChecker.assess("https://developer.android.com/compose")
        assertFalse(clean.risky)
        assertEquals(LinkVerdictLevel.LOW_SIGNALS, clean.level)
        assertEquals(0, clean.riskScore)

        val suspicious = LinkChecker.assess("http://login.verify-bank.xn--abc.192.168.1.1@evil.zip")
        assertTrue(suspicious.risky)
        assertEquals(LinkVerdictLevel.HIGH_RISK, suspicious.level)
        assertTrue(suspicious.flags.isNotEmpty())

        val ipUrl = LinkChecker.assess("http://192.168.10.22/upi-refund")
        assertTrue(ipUrl.risky)
        assertTrue(ipUrl.flags.any { it.title.contains("Direct IP", ignoreCase = true) })

        val shortener = LinkChecker.assess("https://bit.ly/3x9Demo")
        assertTrue(shortener.risky)
        assertTrue(shortener.flags.any { it.title.contains("shortener", ignoreCase = true) })
    }

    @Test
    fun secureVaultEncryptsAndDetectsTampering() {
        val tempFile = Files.createTempFile("sentinelx_test", ".enc").toFile()
        try {
            val provider = InMemoryVaultKeyProvider()
            val vault = SecureVault(tempFile, provider)
            val key = provider.getOrCreateKey()

            val plain = "top-secret-recovery-phrase".toByteArray(Charsets.UTF_8)
            val env1 = vault.encrypt(plain, key)
            val env2 = vault.encrypt(plain, key)
            assertFalse("Random IV must produce distinct ciphertexts", env1.contentEquals(env2))
            assertEquals("top-secret-recovery-phrase", String(vault.decrypt(env1, key), Charsets.UTF_8))

            val tampered = env1.copyOf().also { it[it.lastIndex] = (it[it.lastIndex].toInt() xor 0xFF).toByte() }
            val threw = runCatching { vault.decrypt(tampered, key) }.isFailure
            assertTrue("Tampered GCM ciphertext must fail verification", threw)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun secretGeneratorProducesHighEntropyValues() {
        val pwd = SecretGenerator.generate(PasswordConfig(length = 24))
        assertEquals(24, pwd.length)
        val entropy = SecretGenerator.estimateEntropyBits(pwd)
        assertTrue("Expected high entropy, got $entropy", entropy >= 100.0)

        val phrase = SecretGenerator.generate(PasswordConfig(passphraseMode = true, wordCount = 5))
        assertTrue(phrase.split("-").size >= 5)
        assertNotEquals(pwd, phrase)
    }

    @Test
    fun securityAuditorDetectsWeakAndReusedSecrets() {
        val entries = listOf(
            VaultEntry(type = VaultEntryType.LOGIN, title = "Site A", secretValue = "123456"),
            VaultEntry(type = VaultEntryType.LOGIN, title = "Site B", secretValue = "123456")
        )
        val report = SecurityAuditor.audit(entries, SecuritySettings(screenCaptureBlocked = false))
        assertEquals(2, report.weakEntries.size)
        assertEquals(2, report.reusedEntries.size)
        assertTrue(report.healthScore < 50)
    }

    @Test
    fun passwordSecurityChecksStrengthAndLength() {
        val generated = PasswordSecurity.generate(20)
        assertEquals(20, generated.length)
        assertTrue(PasswordSecurity.checkStrength("abc").startsWith("Weak"))
        assertTrue(PasswordSecurity.checkStrength("Password1234").startsWith("Moderate"))
        assertTrue(PasswordSecurity.checkStrength("V@ult!Key#2026XqZp").startsWith("Strong"))
    }

    @Test
    fun localFirewallNormalizesAndValidatesDomains() {
        assertEquals("example.com", LocalFirewall.normalizeDomain("https://WWW.Example.com/login?x=1"))
        assertEquals("sub.domain.org", LocalFirewall.normalizeDomain("sub.domain.org/path"))
        assertEquals("", LocalFirewall.normalizeDomain("   "))

        assertTrue(LocalFirewall.isValidDomain("example.com"))
        assertTrue(LocalFirewall.isValidDomain("sub.example.co.uk"))
        assertFalse(LocalFirewall.isValidDomain("not a domain"))
        assertFalse(LocalFirewall.isValidDomain("bad..domain.com"))
        assertFalse(LocalFirewall.isValidDomain("localhost"))
    }

    @Test
    fun localFirewallEvaluatesRulesPriorityBypassAndHeuristics() {
        val rules = listOf(
            FirewallRule(domain = "tracker.example", action = FirewallRuleAction.BLOCK, enabled = true),
            FirewallRule(domain = "tracker.example", action = FirewallRuleAction.ALLOW, enabled = true),
            FirewallRule(domain = "bit.ly", action = FirewallRuleAction.ALLOW, enabled = true),
            FirewallRule(domain = "evil.zip", action = FirewallRuleAction.ALLOW, enabled = true),
            FirewallRule(domain = "disabled.example", action = FirewallRuleAction.BLOCK, enabled = false)
        )

        val blocked = LocalFirewall.evaluate("https://sub.tracker.example/pixel", enabled = true, rules = rules)
        assertEquals(FirewallDecision.BLOCKED, blocked.decision)
        assertEquals("tracker.example", blocked.matchedRule?.domain)
        assertEquals(null, LocalFirewall.safeNavigationUrl(blocked))

        val allowOverride = LocalFirewall.evaluate("https://bit.ly/3x9Demo", enabled = true, rules = rules)
        assertEquals(FirewallDecision.ALLOWED, allowOverride.decision)
        assertEquals("bit.ly", allowOverride.matchedRule?.domain)
        assertEquals("https://bit.ly/3x9Demo", LocalFirewall.safeNavigationUrl(allowOverride))

        // Spoofed '@' userinfo URLs must stay BLOCKED even if the host is allowlisted
        val spoofedUserinfo = LocalFirewall.evaluate("http://login.verify-bank.xn--abc.192.168.1.1@evil.zip", enabled = true, rules = rules)
        assertEquals(FirewallDecision.BLOCKED, spoofedUserinfo.decision)
        assertTrue(spoofedUserinfo.isMalformedOrUnsafeScheme)
        assertEquals(null, LocalFirewall.safeNavigationUrl(spoofedUserinfo))

        val disabledRule = LocalFirewall.evaluate("https://disabled.example", enabled = true, rules = rules)
        assertEquals(FirewallDecision.ALLOWED, disabledRule.decision)
        assertEquals(null, disabledRule.matchedRule)

        val paused = LocalFirewall.evaluate("https://sub.tracker.example/pixel", enabled = false, rules = rules)
        assertEquals(FirewallDecision.BYPASSED, paused.decision)

        val heuristicBlock = LocalFirewall.evaluate("http://login.verify-bank.xn--abc.192.168.1.1@phish.zip", enabled = true, rules = emptyList())
        assertEquals(FirewallDecision.BLOCKED, heuristicBlock.decision)
        assertEquals(null, heuristicBlock.matchedRule)

        val emptyBlocked = LocalFirewall.evaluate("   ", enabled = true, rules = emptyList())
        assertEquals(FirewallDecision.BLOCKED, emptyBlocked.decision)
    }

    @Test
    fun localFirewallBlocksMalformedUrlsAndUnsafeSchemes() {
        val allowAllTrusted = listOf(
            FirewallRule(domain = "trusted.com", action = FirewallRuleAction.ALLOW, enabled = true)
        )
        val bypassAttempts = listOf(
            "javascript:alert(1)",
            "data:text/html,<script>alert(1)</script>",
            "file:///etc/passwd",
            "intent://trusted.com/#Intent;end",
            "https://evil.com\\@trusted.com",
            "https://trusted.com@evil.com/login",
            "https://trusted.com%40evil.com/login",
            "https://trusted.com/ok with space",
            "https:trusted.com",
            "http://trusted.com:99999/"
        )
        bypassAttempts.forEach { badUrl ->
            val result = LocalFirewall.evaluate(badUrl, enabled = true, rules = allowAllTrusted)
            assertEquals("Expected BLOCKED for $badUrl", FirewallDecision.BLOCKED, result.decision)
            assertTrue("Expected malformed/unsafe flag for $badUrl", result.isMalformedOrUnsafeScheme)
            assertEquals("Expected null safeNavigationUrl for $badUrl", null, LocalFirewall.safeNavigationUrl(result))
        }

        val clean = LocalFirewall.evaluate("https://developer.android.com/compose", enabled = true, rules = emptyList())
        assertEquals(FirewallDecision.ALLOWED, clean.decision)
        assertEquals("https://developer.android.com/compose", LocalFirewall.safeNavigationUrl(clean))
    }

    @Test
    fun linkCheckerDetectsMisleadingSubdomainsAndLookalikeDomains() {
        val misleading = LinkChecker.assess("https://paypal.com.security-check.xyz/login")
        assertTrue(misleading.risky)
        assertTrue(misleading.flags.any { it.title.contains("Misleading subdomain", ignoreCase = true) })

        val homoglyph = LinkChecker.assess("https://paypa1.com/account")
        assertTrue(homoglyph.risky)
        assertTrue(homoglyph.flags.any { it.title.contains("Lookalike domain", ignoreCase = true) })

        val rnTrick = LinkChecker.assess("https://arnazon.com/orders")
        assertTrue(rnTrick.risky)
        assertTrue(rnTrick.flags.any { it.title.contains("Lookalike domain", ignoreCase = true) })

        val official = LinkChecker.assess("https://paypal.com/us/home")
        assertFalse(official.risky)
        assertFalse("Must never claim a site is verified safe", official.label.equals("Safe", ignoreCase = true))
        assertTrue(official.label.contains("not verified safe", ignoreCase = true))

        val sanitized = ThreatReportBuilder.sanitizeUrlForLookup("https://example.com/reset?token=supersecret#frag")
        assertEquals("https://example.com", sanitized)
        assertEquals(null, ThreatReportBuilder.sanitizeUrlForLookup("https://user:pass@example.com/login"))
        assertEquals(null, ThreatReportBuilder.sanitizeUrlForLookup("javascript:alert(1)"))
    }
}



