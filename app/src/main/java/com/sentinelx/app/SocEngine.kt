package com.sentinelx.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.StatFs
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

const val SENTINEL_APP_VERSION = "4.0"

enum class SocSeverity(val label: String, val rank: Int) {
    CRITICAL("Critical", 0),
    HIGH("High", 1),
    MEDIUM("Medium", 2),
    LOW("Low", 3);

    companion object {
        fun fromName(name: String): SocSeverity = when (name.uppercase()) {
            "CRITICAL" -> CRITICAL
            "HIGH" -> HIGH
            "MEDIUM", "WARNING" -> MEDIUM
            else -> LOW
        }
    }
}

enum class IncidentStatus(val label: String) {
    OPEN("Open"),
    INVESTIGATING("Investigating"),
    RESOLVED("Resolved");

    companion object {
        fun fromName(name: String): IncidentStatus =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OPEN
    }
}

data class SecurityIncident(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val description: String,
    val severity: SocSeverity = SocSeverity.MEDIUM,
    val status: IncidentStatus = IncidentStatus.OPEN,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
)

enum class SocEventCategory(val label: String) {
    FIREWALL("Firewall"),
    URL_CHECK("URL Check"),
    ALERT("Alert"),
    INCIDENT("Incident")
}

data class SocTimelineEvent(
    val id: String,
    val category: SocEventCategory,
    val severity: SocSeverity,
    val title: String,
    val detail: String,
    val hostOrTarget: String = "",
    val timestampMillis: Long
)

data class SystemHealthSnapshot(
    val appVersion: String,
    val storageAvailableMb: Long,
    val storageTotalMb: Long,
    val vaultSizeBytes: Long,
    val storageHealthy: Boolean,
    val isOnline: Boolean,
    val connectionLabel: String,
    val isVpnActive: Boolean,
    val isScreenLockSecure: Boolean,
    val androidVersion: String,
    val securityPatch: String,
    val lastSecurityCheckMillis: Long
)

object SocEngine {

    fun buildTimeline(snapshot: VaultSnapshot): List<SocTimelineEvent> {
        val list = mutableListOf<SocTimelineEvent>()

        snapshot.firewallEvents.forEach { ev ->
            val severity = when (ev.decision) {
                FirewallDecision.BLOCKED -> SocSeverity.HIGH
                FirewallDecision.WARNED -> SocSeverity.MEDIUM
                FirewallDecision.ALLOWED, FirewallDecision.BYPASSED -> SocSeverity.LOW
            }
            list += SocTimelineEvent(
                id = "fw_${ev.id}",
                category = SocEventCategory.FIREWALL,
                severity = severity,
                title = "Firewall ${ev.decision.label}",
                detail = ev.reason,
                hostOrTarget = ev.host,
                timestampMillis = ev.timestampMillis
            )
        }

        snapshot.linkHistory.forEach { rec ->
            val severity = when {
                rec.riskScore >= 60 -> SocSeverity.CRITICAL
                rec.riskScore >= 45 -> SocSeverity.HIGH
                rec.riskScore > 0 -> SocSeverity.MEDIUM
                else -> SocSeverity.LOW
            }
            list += SocTimelineEvent(
                id = "url_${rec.id}",
                category = SocEventCategory.URL_CHECK,
                severity = severity,
                title = "URL Analysis · ${rec.riskScore}/100",
                detail = rec.label,
                hostOrTarget = rec.host,
                timestampMillis = rec.checkedAtMillis
            )
        }

        snapshot.networkAlerts.forEach { alert ->
            val severity = when (alert.severity) {
                NetworkAlertSeverity.CRITICAL -> SocSeverity.CRITICAL
                NetworkAlertSeverity.HIGH -> SocSeverity.HIGH
                NetworkAlertSeverity.WARNING, NetworkAlertSeverity.MEDIUM -> SocSeverity.MEDIUM
                NetworkAlertSeverity.INFO -> SocSeverity.LOW
            }
            list += SocTimelineEvent(
                id = "alert_${alert.id}",
                category = SocEventCategory.ALERT,
                severity = severity,
                title = if (alert.resolved) "[Resolved] ${alert.title}" else alert.title,
                detail = alert.detail,
                hostOrTarget = alert.host,
                timestampMillis = alert.timestampMillis
            )
        }

        snapshot.incidents.forEach { inc ->
            list += SocTimelineEvent(
                id = "inc_${inc.id}",
                category = SocEventCategory.INCIDENT,
                severity = inc.severity,
                title = "Incident (${inc.status.label}): ${inc.title}",
                detail = inc.description,
                timestampMillis = inc.updatedAtMillis
            )
        }

        return list.sortedByDescending { it.timestampMillis }
    }

    fun inspectSystemHealth(context: Context, snapshot: VaultSnapshot): SystemHealthSnapshot {
        val network = NetworkInspector.inspect(context)
        val device = DeviceSecurityInspector.inspect(context)
        val stat = runCatching { StatFs(context.noBackupFilesDir.absolutePath) }.getOrNull()
        val availMb = stat?.let { it.availableBytes / (1024L * 1024L) } ?: -1L
        val totalMb = stat?.let { it.totalBytes / (1024L * 1024L) } ?: -1L
        val lastCheck = maxOf(
            snapshot.settings.lastNetworkCheckMillis,
            snapshot.settings.lastManualScanAtMillis,
            snapshot.settings.lastDeviceCheckAtMillis
        )

        return SystemHealthSnapshot(
            appVersion = SENTINEL_APP_VERSION,
            storageAvailableMb = availMb,
            storageTotalMb = totalMb,
            vaultSizeBytes = snapshot.storageBytes,
            storageHealthy = availMb < 0L || availMb >= 25L,
            isOnline = network.isConnected,
            connectionLabel = network.connectionType.label,
            isVpnActive = network.isVpnTransportActive,
            isScreenLockSecure = device.isScreenLockSecure,
            androidVersion = device.androidVersion,
            securityPatch = device.securityPatch,
            lastSecurityCheckMillis = lastCheck
        )
    }

    /**
     * Builds a sanitized JSON SOC security report.
     * NEVER includes passwords, Master PINs, OTPs, CVVs, encryption keys, or vault secret values.
     */
    fun buildSocJsonReport(
        snapshot: VaultSnapshot,
        auditReport: AuditReport,
        health: SystemHealthSnapshot? = null
    ): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val dateStr = iso.format(Date())

        val findings = JSONArray().apply {
            auditReport.findings.forEach { finding ->
                put(
                    JSONObject().apply {
                        put("title", finding.title)
                        put("detail", finding.detail)
                        put("severity", finding.severity.name)
                    }
                )
            }
        }

        val incidents = JSONArray().apply {
            snapshot.incidents.forEach { inc ->
                put(
                    JSONObject().apply {
                        put("title", inc.title)
                        put("description", inc.description)
                        put("severity", inc.severity.name)
                        put("status", inc.status.name)
                        put("updatedAt", iso.format(Date(inc.updatedAtMillis)))
                    }
                )
            }
        }

        val recommendations = buildRecommendationsArray(snapshot, auditReport)

        val root = JSONObject().apply {
            put("reportType", "sentinelx_soc_report_v2")
            put("appVersion", SENTINEL_APP_VERSION)
            put("generatedAt", dateStr)
            put("postureScore", auditReport.healthScore)
            put(
                "summary",
                JSONObject().apply {
                    put("vaultEntriesCount", snapshot.entries.size)
                    put("firewallRulesCount", snapshot.firewallRules.size)
                    put("firewallTotalBlocked", snapshot.settings.firewallTotalBlocked)
                    put("firewallTotalAllowed", snapshot.settings.firewallTotalAllowed)
                    put("firewallTotalWarned", snapshot.settings.firewallTotalWarned)
                    put("openIncidents", snapshot.incidents.count { it.status != IncidentStatus.RESOLVED })
                    put("unresolvedAlerts", snapshot.networkAlerts.count { !it.resolved })
                }
            )
            if (health != null) {
                put(
                    "systemHealth",
                    JSONObject().apply {
                        put("isOnline", health.isOnline)
                        put("connectionType", health.connectionLabel)
                        put("storageHealthy", health.storageHealthy)
                        put("isScreenLockSecure", health.isScreenLockSecure)
                    }
                )
            }
            put("findings", findings)
            put("incidents", incidents)
            put("recommendations", JSONArray(recommendations))
            put(
                "privacyNotice",
                "Passwords, PINs, OTPs, CVVs, encryption keys, and vault secret values are strictly excluded from this report."
            )
        }
        return root.toString(2)
    }

    /**
     * Writes a printable native Android PDF security report to the chosen OutputStream.
     * Excludes all passwords, PINs, OTPs, encryption keys, and private credentials.
     */
    fun writeSocPdfReport(
        outputStream: OutputStream,
        snapshot: VaultSnapshot,
        auditReport: AuditReport,
        health: SystemHealthSnapshot
    ) {
        val pdf = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas: Canvas = page.canvas
        var y = 52f

        val titlePaint = Paint().apply {
            color = Color.parseColor("#052E1C")
            textSize = 18f
            isFakeBoldText = true
        }
        val headingPaint = Paint().apply {
            color = Color.parseColor("#0F172A")
            textSize = 12f
            isFakeBoldText = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#334155")
            textSize = 9.5f
        }
        val notePaint = Paint().apply {
            color = Color.parseColor("#64748B")
            textSize = 8.5f
        }

        fun ensureSpace(needed: Float = 24f) {
            if (y + needed > pageHeight - 40f) {
                pdf.finishPage(page)
                pageNumber++
                page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = 48f
            }
        }

        fun drawWrapped(text: String, paint: Paint, maxChars: Int = 88, lineHeight: Float = 13f) {
            val words = text.split(" ")
            var line = ""
            words.forEach { w ->
                val candidate = if (line.isEmpty()) w else "$line $w"
                if (candidate.length > maxChars) {
                    ensureSpace(lineHeight)
                    canvas.drawText(line, margin, y, paint)
                    y += lineHeight
                    line = w
                } else {
                    line = candidate
                }
            }
            if (line.isNotEmpty()) {
                ensureSpace(lineHeight)
                canvas.drawText(line, margin, y, paint)
                y += lineHeight
            }
        }

        val fmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())
        canvas.drawText("SENTINEL X v$SENTINEL_APP_VERSION — SOC SECURITY REPORT", margin, y, titlePaint)
        y += 18f
        canvas.drawText("Generated: ${fmt.format(Date())}   |   Posture Score: ${auditReport.healthScore}/100", margin, y, bodyPaint)
        y += 14f
        canvas.drawText("Privacy: Passwords, PINs, OTPs, CVVs & encryption keys are excluded.", margin, y, notePaint)
        y += 22f

        ensureSpace(50f)
        canvas.drawText("SUMMARY & SYSTEM HEALTH", margin, y, headingPaint)
        y += 14f
        drawWrapped("Firewall: ${if (snapshot.settings.firewallEnabled) "Enabled" else "Paused"} | Rules: ${snapshot.firewallRules.size} | Blocked: ${snapshot.settings.firewallTotalBlocked} | Allowed: ${snapshot.settings.firewallTotalAllowed} | Warnings: ${snapshot.settings.firewallTotalWarned}", bodyPaint)
        drawWrapped("Network: ${if (health.isOnline) "Online (${health.connectionLabel})" else "Offline"} | VPN: ${if (health.isVpnActive) "Active" else "None"} | Device Screen Lock: ${if (health.isScreenLockSecure) "Secured" else "Not set"}", bodyPaint)
        drawWrapped("Android: ${health.androidVersion} (API ${Build.VERSION.SDK_INT}) | Security Patch: ${health.securityPatch}", bodyPaint)
        y += 10f

        ensureSpace(30f)
        canvas.drawText("AUDIT FINDINGS (${auditReport.findings.size})", margin, y, headingPaint)
        y += 14f
        if (auditReport.findings.isEmpty()) {
            drawWrapped("No local security audit findings recorded.", bodyPaint)
        } else {
            auditReport.findings.forEach { f ->
                drawWrapped("[${f.severity.name}] ${f.title} — ${f.detail}", bodyPaint)
            }
        }
        y += 10f

        ensureSpace(30f)
        canvas.drawText("INCIDENTS (${snapshot.incidents.size})", margin, y, headingPaint)
        y += 14f
        if (snapshot.incidents.isEmpty()) {
            drawWrapped("No manual security incidents logged.", bodyPaint)
        } else {
            snapshot.incidents.forEach { inc ->
                drawWrapped("[${inc.severity.name} / ${inc.status.label}] ${inc.title}: ${inc.description}", bodyPaint)
            }
        }
        y += 10f

        ensureSpace(30f)
        canvas.drawText("RECOMMENDATIONS", margin, y, headingPaint)
        y += 14f
        buildRecommendationsArray(snapshot, auditReport).forEach { rec ->
            drawWrapped("• $rec", bodyPaint)
        }

        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }

    fun buildRecommendationsArray(snapshot: VaultSnapshot, auditReport: AuditReport): List<String> {
        return buildList {
            if (!snapshot.settings.hasPin) add("Enable a 6-digit Master PIN to lock SentinelX locally.")
            if (!snapshot.settings.firewallEnabled) add("Turn on the local Firewall filter to enforce domain allowlist/blocklist rules.")
            if (auditReport.reusedEntries.isNotEmpty()) add("Rotate reused passwords using the built-in CSPRNG generator.")
            if (snapshot.incidents.any { it.status != IncidentStatus.RESOLVED }) add("Review and resolve open security incidents in the SOC Operations Center.")
            add("Keep Android OS updates and authenticator-app 2FA enabled on primary accounts.")
            add("Never share OTPs, UPI PINs, CVVs, or banking passwords.")
        }
    }
}
