package com.sentinelx.app

import android.content.Context
import android.net.VpnService
import org.json.JSONArray
import org.json.JSONObject
import java.net.IDN
import java.net.URI
import java.net.URLDecoder
import java.util.UUID

enum class FirewallRuleAction(val label: String) {
    ALLOW("Allow"),
    BLOCK("Block")
}

enum class FirewallDecision(val label: String) {
    ALLOWED("Allowed"),
    BLOCKED("Blocked"),
    WARNED("Warning"),
    BYPASSED("Filter Off")
}

data class FirewallRule(
    val id: String = UUID.randomUUID().toString(),
    val domain: String,
    val action: FirewallRuleAction,
    val enabled: Boolean = true,
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

data class FirewallEvent(
    val id: String = UUID.randomUUID().toString(),
    val urlOrDomain: String,
    val host: String,
    val decision: FirewallDecision,
    val reason: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class FirewallEvaluation(
    val decision: FirewallDecision,
    val host: String,
    val normalizedUrl: String?,
    val reason: String,
    val matchedRule: FirewallRule?,
    val assessment: LinkAssessment,
    val isMalformedOrUnsafeScheme: Boolean = false
)

/**
 * Local URL & domain filtering engine evaluated entirely on-device before navigation
 * initiated inside SentinelX. Does NOT intercept or upload private network traffic.
 */
object LocalFirewall {

    private val SCHEME_REGEX = Regex("""^([a-zA-Z][a-zA-Z0-9+.-]*):""")
    private val IPV4_REGEX = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")
    private val DOMAIN_REGEX =
        Regex("""^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?(\.[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?)+$""")
    private val CONTROL_OR_INVISIBLE_REGEX = Regex("""[\u0000-\u001F\u007F\u200B-\u200F\u202A-\u202E\uFEFF]""")

    private data class ParsedUrl(
        val scheme: String,
        val host: String,
        val normalizedUrl: String?,
        val malformedReason: String? = null
    )

    fun normalizeDomain(raw: String): String {
        val cleaned = raw.trim().replace(CONTROL_OR_INVISIBLE_REGEX, "")
        if (cleaned.isBlank()) return ""
        val decoded = runCatching { URLDecoder.decode(cleaned, "UTF-8") }.getOrDefault(cleaned)
        if ('\\' in decoded) return ""
        val schemeMatch = SCHEME_REGEX.find(decoded)
        val scheme = schemeMatch?.groupValues?.get(1)?.lowercase()
        if (scheme != null && scheme != "http" && scheme != "https") {
            return ""
        }
        val candidate = if ("://" in decoded) decoded else "https://$decoded"
        val uri = runCatching { URI(candidate) }.getOrNull() ?: return ""
        val authority = uri.rawAuthority ?: ""
        if ('@' in authority) return ""
        val rawHost = uri.host ?: return ""
        return canonicalizeHost(rawHost)
    }

    fun isValidDomain(domain: String): Boolean {
        if (domain.isBlank() || domain.length > 253) return false
        if (" " in domain || ".." in domain || "/" in domain || ":" in domain || "\\" in domain) return false
        if (isValidIpv4(domain)) return true
        return DOMAIN_REGEX.matches(domain)
    }

    fun safeNavigationUrl(evaluation: FirewallEvaluation): String? {
        if (evaluation.decision != FirewallDecision.ALLOWED) return null
        if (evaluation.isMalformedOrUnsafeScheme) return null
        val url = evaluation.normalizedUrl ?: return null
        val lower = url.lowercase()
        if (!lower.startsWith("https://") && !lower.startsWith("http://")) return null
        return url
    }

    fun evaluate(
        rawUrl: String,
        enabled: Boolean,
        rules: List<FirewallRule>
    ): FirewallEvaluation {
        val assessment = LinkChecker.assess(rawUrl)
        val parsed = parseForFiltering(rawUrl)

        if (parsed.malformedReason != null) {
            return FirewallEvaluation(
                decision = FirewallDecision.BLOCKED,
                host = parsed.host.ifBlank { rawUrl.trim().take(48) },
                normalizedUrl = null,
                reason = parsed.malformedReason,
                matchedRule = null,
                assessment = assessment,
                isMalformedOrUnsafeScheme = true
            )
        }

        val host = parsed.host

        if (!enabled) {
            return FirewallEvaluation(
                decision = FirewallDecision.BYPASSED,
                host = host,
                normalizedUrl = parsed.normalizedUrl,
                reason = "Local URL filtering is paused. Offline heuristic checks still ran.",
                matchedRule = null,
                assessment = assessment
            )
        }

        val activeRules = rules.filter { it.enabled }
        val blockMatch = activeRules.firstOrNull { rule ->
            rule.action == FirewallRuleAction.BLOCK && domainMatches(host, rule.domain)
        }
        if (blockMatch != null) {
            return FirewallEvaluation(
                decision = FirewallDecision.BLOCKED,
                host = host,
                normalizedUrl = null,
                reason = "Blocked by your local blocklist rule (${blockMatch.domain}).",
                matchedRule = blockMatch,
                assessment = assessment
            )
        }

        val allowMatch = activeRules.firstOrNull { rule ->
            rule.action == FirewallRuleAction.ALLOW && domainMatches(host, rule.domain)
        }
        if (allowMatch != null) {
            return FirewallEvaluation(
                decision = FirewallDecision.ALLOWED,
                host = host,
                normalizedUrl = parsed.normalizedUrl,
                reason = "Allowed by your trusted allowlist rule (${allowMatch.domain}).",
                matchedRule = allowMatch,
                assessment = assessment
            )
        }

        return when (assessment.level) {
            LinkVerdictLevel.HIGH_RISK -> FirewallEvaluation(
                decision = FirewallDecision.BLOCKED,
                host = host,
                normalizedUrl = null,
                reason = "Blocked by phishing heuristics (${assessment.riskScore}/100): ${assessment.flags.firstOrNull()?.title ?: "suspicious URL pattern"}.",
                matchedRule = null,
                assessment = assessment
            )
            LinkVerdictLevel.CAUTION -> FirewallEvaluation(
                decision = FirewallDecision.WARNED,
                host = host,
                normalizedUrl = parsed.normalizedUrl,
                reason = "Warning (${assessment.riskScore}/100): ${assessment.flags.firstOrNull()?.title ?: "verify domain carefully before opening"}.",
                matchedRule = null,
                assessment = assessment
            )
            LinkVerdictLevel.LOW_SIGNALS -> FirewallEvaluation(
                decision = FirewallDecision.ALLOWED,
                host = host,
                normalizedUrl = parsed.normalizedUrl,
                reason = "No local block rule or heuristic warning matched $host.",
                matchedRule = null,
                assessment = assessment
            )
        }
    }

    private fun parseForFiltering(rawUrl: String): ParsedUrl {
        val rawTrimmed = rawUrl.trim()
        if (rawTrimmed.isBlank()) {
            return ParsedUrl("", "", null, "Blocked: enter a valid website URL or domain.")
        }
        if (CONTROL_OR_INVISIBLE_REGEX.containsMatchIn(rawTrimmed)) {
            return ParsedUrl("", "", null, "Blocked: URL contains hidden control or zero-width characters.")
        }
        if (rawTrimmed.any { it.isWhitespace() }) {
            return ParsedUrl("", "", null, "Blocked: URL contains whitespace that can disguise its destination.")
        }

        val decoded = runCatching { URLDecoder.decode(rawTrimmed, "UTF-8") }.getOrElse {
            return ParsedUrl("", "", null, "Blocked: malformed percent-encoding in URL.")
        }
        if ('\\' in rawTrimmed || '\\' in decoded) {
            return ParsedUrl("", "", null, "Blocked: backslashes in URLs can bypass host filtering.")
        }

        val schemeMatch = SCHEME_REGEX.find(rawTrimmed)
        val hasExplicitScheme = schemeMatch != null
        val scheme = schemeMatch?.groupValues?.get(1)?.lowercase() ?: "https"
        if (scheme != "http" && scheme != "https") {
            return ParsedUrl(
                scheme = scheme,
                host = "$scheme:",
                normalizedUrl = null,
                malformedReason = "Blocked: unsafe scheme \"$scheme:\". Only http:// and https:// links are allowed."
            )
        }
        if (hasExplicitScheme && !rawTrimmed.lowercase().startsWith("$scheme://")) {
            return ParsedUrl(
                scheme = scheme,
                host = rawTrimmed.take(40),
                normalizedUrl = null,
                malformedReason = "Blocked: malformed URL missing \"://\" separator."
            )
        }

        val candidate = if (hasExplicitScheme) rawTrimmed else "https://$rawTrimmed"
        val uri = runCatching { URI(candidate) }.getOrElse {
            return ParsedUrl(scheme, rawTrimmed.take(40), null, "Blocked: malformed URL structure.")
        }

        val rawAuthority = uri.rawAuthority.orEmpty()
        val decodedAuthority = runCatching { URLDecoder.decode(rawAuthority, "UTF-8") }.getOrDefault(rawAuthority)
        if ('@' in decodedAuthority || '@' in rawAuthority) {
            return ParsedUrl(
                scheme = scheme,
                host = uri.host ?: rawTrimmed.take(40),
                normalizedUrl = null,
                malformedReason = "Blocked: URL uses \"@\" userinfo spoofing to disguise the real host."
            )
        }

        val port = uri.port
        if (port != -1 && port !in 1..65535) {
            return ParsedUrl(scheme, uri.host ?: "", null, "Blocked: invalid port number in URL.")
        }

        val rawHost = uri.host ?: run {
            return ParsedUrl(scheme, rawTrimmed.take(40), null, "Blocked: could not extract a valid hostname.")
        }
        val host = canonicalizeHost(rawHost)
        if (!isValidDomain(host)) {
            return ParsedUrl(scheme, host, null, "Blocked: invalid or malformed domain name \"$host\".")
        }

        val normalizedUrl = runCatching {
            val path = uri.rawPath.orEmpty()
            val query = uri.rawQuery?.let { "?$it" }.orEmpty()
            val portPart = if (port != -1) ":$port" else ""
            "$scheme://$host$portPart$path$query"
        }.getOrNull()

        return ParsedUrl(scheme = scheme, host = host, normalizedUrl = normalizedUrl)
    }

    private fun canonicalizeHost(rawHost: String): String {
        val stripped = rawHost.trim().lowercase().removePrefix("[").removeSuffix("]").removeSuffix(".")
        val ascii = runCatching { IDN.toASCII(stripped) }.getOrDefault(stripped)
        return ascii.lowercase().removePrefix("www.").removeSuffix(".")
    }

    private fun isValidIpv4(value: String): Boolean {
        val match = IPV4_REGEX.matchEntire(value) ?: return false
        return match.groupValues.drop(1).all { octet ->
            val n = octet.toIntOrNull()
            n != null && n in 0..255
        }
    }

    private fun domainMatches(host: String, ruleDomain: String): Boolean {
        val cleanRule = canonicalizeHost(ruleDomain)
        if (cleanRule.isBlank()) return false
        return host == cleanRule || host.endsWith(".$cleanRule")
    }
}

/**
 * Helper reporting whether explicit Android VPN consent is needed for system-wide filtering.
 * SentinelX intentionally does NOT start a VpnService or intercept private network traffic.
 */
object VpnConsentInfo {
    fun requiresUserConsent(context: Context): Boolean {
        return runCatching { VpnService.prepare(context) != null }.getOrDefault(true)
    }

    const val DISCLOSURE =
        "SentinelX only filters URLs and navigation initiated inside this app (local allowlist, blocklist, and phishing heuristics). It is NOT a system-wide Android firewall and never intercepts or uploads private network traffic. Actual OS-wide filtering requires a separate VpnService with explicit user consent."
}

data class BackupValidationSummary(
    val format: String,
    val isRulesOnly: Boolean,
    val entriesCount: Int,
    val rulesCount: Int,
    val incidentsCount: Int,
    val alertsCount: Int
)

/**
 * Portable backup & restore codec for non-PIN SentinelX configuration, rules, checklists,
 * notes, incidents, and security alerts. Excludes Master PIN hashes and encryption keys so
 * restoring a backup never exposes or overwrites device lock credentials silently.
 */
object VaultBackupCodec {
    const val BACKUP_TYPE = "sentinelx_backup_v1"
    const val RULES_BACKUP_TYPE = "sentinelx_firewall_rules_v1"

    fun exportFirewallRulesJson(rules: List<FirewallRule>): String {
        val root = JSONObject().apply {
            put("type", RULES_BACKUP_TYPE)
            put("appVersion", SENTINEL_APP_VERSION)
            put("exportedAtMillis", System.currentTimeMillis())
            put("firewallRules", serializeRules(rules))
        }
        return root.toString(2)
    }

    fun exportJson(snapshot: VaultSnapshot): String {
        val root = JSONObject().apply {
            put("type", BACKUP_TYPE)
            put("appVersion", SENTINEL_APP_VERSION)
            put("exportedAtMillis", System.currentTimeMillis())
            put("firewallEnabled", snapshot.settings.firewallEnabled)
            put("checkedSafetyIds", JSONArray(snapshot.settings.checkedSafetyIds.toList()))
            put("enabledTwoFactorIds", JSONArray(snapshot.settings.enabledTwoFactorIds.toList()))
            put("checkedWifiIds", JSONArray(snapshot.settings.checkedWifiIds.toList()))
            put("checkedPrivacyIds", JSONArray(snapshot.settings.checkedPrivacyIds.toList()))
            put("firewallRules", serializeRules(snapshot.firewallRules))
            put(
                "entries",
                JSONArray().apply {
                    snapshot.entries.forEach { entry ->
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
                            }
                        )
                    }
                }
            )
            put(
                "incidents",
                JSONArray().apply {
                    snapshot.incidents.forEach { inc ->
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
            )
            put(
                "networkAlerts",
                JSONArray().apply {
                    snapshot.networkAlerts.forEach { alert ->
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
            )
        }
        return root.toString(2)
    }

    fun validateBackupJson(rawJson: String): Result<BackupValidationSummary> {
        return runCatching {
            val trimmed = rawJson.trim()
            require(trimmed.isNotEmpty()) { "Backup JSON is empty." }
            val root = JSONObject(trimmed)
            val type = root.optString("type")
            require(type == BACKUP_TYPE || type == RULES_BACKUP_TYPE) {
                "Unsupported backup format. Expected SentinelX backup or firewall rules export."
            }
            val rulesArr = root.optJSONArray("firewallRules") ?: JSONArray()
            var validRules = 0
            for (i in 0 until rulesArr.length()) {
                val obj = rulesArr.optJSONObject(i) ?: continue
                val domain = LocalFirewall.normalizeDomain(obj.optString("domain"))
                if (LocalFirewall.isValidDomain(domain)) validRules++
            }
            val isRulesOnly = type == RULES_BACKUP_TYPE
            BackupValidationSummary(
                format = if (isRulesOnly) "Firewall Rules Backup" else "Full SentinelX Backup",
                isRulesOnly = isRulesOnly,
                entriesCount = if (isRulesOnly) 0 else (root.optJSONArray("entries")?.length() ?: 0),
                rulesCount = validRules,
                incidentsCount = if (isRulesOnly) 0 else (root.optJSONArray("incidents")?.length() ?: 0),
                alertsCount = if (isRulesOnly) 0 else (root.optJSONArray("networkAlerts")?.length() ?: 0)
            )
        }
    }

    fun restoreFromJson(
        rawJson: String,
        current: VaultSnapshot,
        replaceExisting: Boolean = false
    ): Result<VaultSnapshot> {
        return runCatching {
            val root = JSONObject(rawJson.trim())
            val type = root.optString("type")
            require(type == BACKUP_TYPE || type == RULES_BACKUP_TYPE) {
                "Invalid SentinelX backup format."
            }

            val restoredRules = parseRules(root.optJSONArray("firewallRules"))
            if (type == RULES_BACKUP_TYPE) {
                val updatedRules = if (replaceExisting) {
                    restoredRules.distinctBy { "${it.domain}:${it.action}" }
                } else {
                    (current.firewallRules + restoredRules).distinctBy { "${it.domain}:${it.action}" }
                }
                return@runCatching current.copy(firewallRules = updatedRules)
            }

            val restoredEntries = buildList {
                val arr = root.optJSONArray("entries") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val entryType = runCatching {
                        VaultEntryType.valueOf(obj.optString("type", VaultEntryType.SECURE_NOTE.name))
                    }.getOrDefault(VaultEntryType.SECURE_NOTE)
                    add(
                        VaultEntry(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            type = entryType,
                            title = obj.optString("title").ifBlank { entryType.label },
                            accountOrIdentifier = obj.optString("accountOrIdentifier"),
                            secretValue = obj.optString("secretValue"),
                            endpointOrExpiry = obj.optString("endpointOrExpiry"),
                            notes = obj.optString("notes"),
                            tag = obj.optString("tag"),
                            isFavorite = obj.optBoolean("isFavorite", false)
                        )
                    )
                }
            }

            val restoredIncidents = buildList {
                val arr = root.optJSONArray("incidents") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    if (title.isBlank()) continue
                    val created = obj.optLong("createdAtMillis", System.currentTimeMillis())
                    add(
                        SecurityIncident(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            title = title,
                            description = obj.optString("description"),
                            severity = SocSeverity.fromName(obj.optString("severity", SocSeverity.MEDIUM.name)),
                            status = IncidentStatus.fromName(obj.optString("status", IncidentStatus.OPEN.name)),
                            createdAtMillis = created,
                            updatedAtMillis = obj.optLong("updatedAtMillis", created)
                        )
                    )
                }
            }

            val restoredAlerts = buildList {
                val arr = root.optJSONArray("networkAlerts") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title").trim()
                    if (title.isBlank()) continue
                    val severity = runCatching {
                        NetworkAlertSeverity.valueOf(obj.optString("severity", NetworkAlertSeverity.INFO.name))
                    }.getOrDefault(NetworkAlertSeverity.INFO)
                    add(
                        NetworkAlert(
                            id = obj.optString("id", UUID.randomUUID().toString()),
                            title = title,
                            detail = obj.optString("detail"),
                            severity = severity,
                            host = obj.optString("host"),
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                            resolved = obj.optBoolean("resolved", false)
                        )
                    )
                }
            }

            fun readSet(key: String): Set<String> {
                val arr = root.optJSONArray(key) ?: return emptySet()
                return buildSet {
                    for (i in 0 until arr.length()) {
                        val v = arr.optString(i)
                        if (v.isNotBlank()) add(v)
                    }
                }
            }

            current.copy(
                entries = if (replaceExisting) restoredEntries.distinctBy { it.id }
                    else (current.entries + restoredEntries).distinctBy { it.id },
                firewallRules = if (replaceExisting) restoredRules.distinctBy { "${it.domain}:${it.action}" }
                    else (current.firewallRules + restoredRules).distinctBy { "${it.domain}:${it.action}" },
                incidents = if (replaceExisting) restoredIncidents.distinctBy { it.id }
                    else (restoredIncidents + current.incidents).distinctBy { it.id }.take(100),
                networkAlerts = if (replaceExisting) restoredAlerts.distinctBy { it.id }
                    else (restoredAlerts + current.networkAlerts).distinctBy { it.id }.take(50),
                settings = current.settings.copy(
                    firewallEnabled = root.optBoolean("firewallEnabled", current.settings.firewallEnabled),
                    checkedSafetyIds = if (replaceExisting && root.has("checkedSafetyIds")) readSet("checkedSafetyIds")
                        else current.settings.checkedSafetyIds + readSet("checkedSafetyIds"),
                    enabledTwoFactorIds = if (replaceExisting && root.has("enabledTwoFactorIds")) readSet("enabledTwoFactorIds")
                        else current.settings.enabledTwoFactorIds + readSet("enabledTwoFactorIds"),
                    checkedWifiIds = if (replaceExisting && root.has("checkedWifiIds")) readSet("checkedWifiIds")
                        else current.settings.checkedWifiIds + readSet("checkedWifiIds"),
                    checkedPrivacyIds = if (replaceExisting && root.has("checkedPrivacyIds")) readSet("checkedPrivacyIds")
                        else current.settings.checkedPrivacyIds + readSet("checkedPrivacyIds")
                )
            )
        }
    }

    private fun serializeRules(rules: List<FirewallRule>): JSONArray = JSONArray().apply {
        rules.forEach { rule ->
            put(
                JSONObject().apply {
                    put("id", rule.id)
                    put("domain", rule.domain)
                    put("action", rule.action.name)
                    put("enabled", rule.enabled)
                    put("note", rule.note)
                }
            )
        }
    }

    private fun parseRules(arr: JSONArray?): List<FirewallRule> = buildList {
        val items = arr ?: return@buildList
        for (i in 0 until items.length()) {
            val obj = items.optJSONObject(i) ?: continue
            val domain = LocalFirewall.normalizeDomain(obj.optString("domain"))
            if (!LocalFirewall.isValidDomain(domain)) continue
            val action = runCatching {
                FirewallRuleAction.valueOf(obj.optString("action", FirewallRuleAction.BLOCK.name))
            }.getOrDefault(FirewallRuleAction.BLOCK)
            add(
                FirewallRule(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    domain = domain,
                    action = action,
                    enabled = obj.optBoolean("enabled", true),
                    note = obj.optString("note")
                )
            )
        }
    }
}
