package com.sentinelx.app

import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class ThreatIntelStatus(val label: String) {
    UNAVAILABLE("Live Intel Unavailable"),
    NO_MATCH("No Known Report"),
    SUSPICIOUS("Suspicious Reputation"),
    MALICIOUS("Malicious Reputation"),
    ERROR("Lookup Error")
}

data class ThreatIntelResult(
    val providerName: String,
    val status: ThreatIntelStatus,
    val summary: String,
    val sanitizedTarget: String,
    val checkedAtMillis: Long = System.currentTimeMillis()
)

/**
 * Optional threat intelligence provider contract.
 * Implementations MUST only accept sanitized origin/hostname values (never query parameters,
 * paths, or credentials) and MUST NOT embed private API keys in client source code.
 */
interface ThreatIntelligenceProvider {
    val providerName: String
    val isConfigured: Boolean
    suspend fun lookupOriginOnly(sanitizedOrigin: String): ThreatIntelResult
}

/**
 * Default shipped provider when no backend threat intelligence proxy is configured.
 * Clearly reports unavailability without fabricating reputation results.
 */
class UnconfiguredThreatIntelProvider : ThreatIntelligenceProvider {
    override val providerName: String = "Optional Live Threat Intel (Not Configured)"
    override val isConfigured: Boolean = false

    override suspend fun lookupOriginOnly(sanitizedOrigin: String): ThreatIntelResult {
        return ThreatIntelResult(
            providerName = providerName,
            status = ThreatIntelStatus.UNAVAILABLE,
            summary = "Live threat intelligence is unavailable because no server-side API proxy is configured. Offline heuristics and local firewall rules remain active; no API keys are stored in this app.",
            sanitizedTarget = sanitizedOrigin
        )
    }
}

object ThreatReportBuilder {

    /**
     * Strips credentials, path, query parameters, and fragments so only scheme://host
     * is ever passed to an optional threat intelligence provider or exported in reports.
     */
    fun sanitizeUrlForLookup(rawUrl: String): String? {
        val eval = LocalFirewall.evaluate(rawUrl, enabled = true, rules = emptyList())
        if (eval.isMalformedOrUnsafeScheme) return null
        val origin = eval.normalizedUrl ?: return null
        val scheme = origin.substringBefore("://", "").lowercase()
        if (scheme != "http" && scheme != "https") return null
        val host = eval.host
        if (!LocalFirewall.isValidDomain(host)) return null
        return "$scheme://$host"
    }

    fun buildJsonReport(
        assessment: LinkAssessment,
        firewallEvaluation: FirewallEvaluation?,
        intelResult: ThreatIntelResult?
    ): String {
        val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val scanDate = isoFormat.format(Date())

        val findingsArray = JSONArray().apply {
            assessment.flags.forEach { flag ->
                put(
                    JSONObject().apply {
                        put("title", flag.title)
                        put("detail", flag.detail)
                        put("weight", flag.weight)
                    }
                )
            }
        }

        val limitations = JSONArray().apply {
            put("Offline heuristic analysis only; cannot guarantee a website is safe.")
            put("Does not provide real-time antivirus or system-wide packet inspection.")
            put("Private URL query parameters, fragments, passwords, and credentials are excluded.")
            if (intelResult == null || intelResult.status == ThreatIntelStatus.UNAVAILABLE) {
                put("Live threat intelligence API was unavailable for this report.")
            }
        }

        val report = JSONObject().apply {
            put("reportType", "sentinelx_threat_report_v1")
            put("scanDate", scanDate)
            put("urlHostname", assessment.host.ifBlank { "invalid" })
            put("protocol", assessment.scheme.ifBlank { "unknown" })
            put("riskScore", assessment.riskScore)
            put("verdictLevel", assessment.level.name)
            put("verdictLabel", assessment.label)
            put(
                "localFirewallStatus",
                firewallEvaluation?.decision?.name ?: "NOT_EVALUATED"
            )
            put(
                "localFirewallReason",
                firewallEvaluation?.reason ?: "No firewall rule evaluation recorded."
            )
            put("findings", findingsArray)
            put(
                "threatIntelligence",
                JSONObject().apply {
                    put("provider", intelResult?.providerName ?: "Not configured")
                    put("status", intelResult?.status?.name ?: ThreatIntelStatus.UNAVAILABLE.name)
                    put(
                        "summary",
                        intelResult?.summary ?: "Live threat intelligence is not configured."
                    )
                    put("sanitizedTarget", intelResult?.sanitizedTarget ?: assessment.sanitizedOrigin)
                }
            )
            put("limitations", limitations)
        }
        return report.toString(2)
    }

    fun shareJsonReport(context: Context, json: String, host: String): Boolean {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_SUBJECT, "SENTINEL X Threat Report - ${host.ifBlank { "url" }}")
            putExtra(Intent.EXTRA_TEXT, json)
        }
        val chooser = Intent.createChooser(sendIntent, "Export threat report JSON").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
