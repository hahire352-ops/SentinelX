package com.sentinelx.app

import android.Manifest
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

data class DeviceSecurityStatus(
    val androidVersion: String,
    val apiLevel: Int,
    val securityPatch: String,
    val deviceModel: String,
    val isScreenLockSecure: Boolean,
    val biometricStatus: BiometricStatus
)

object DeviceSecurityInspector {
    fun inspect(context: Context): DeviceSecurityStatus {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val isSecure = keyguard?.isDeviceSecure ?: false
        val patch = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Build.VERSION.SECURITY_PATCH.ifBlank { "Unavailable" }
        } else {
            "Unavailable"
        }
        val model = "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim()
            .ifBlank { "Android Device" }
        return DeviceSecurityStatus(
            androidVersion = Build.VERSION.RELEASE ?: "Unknown",
            apiLevel = Build.VERSION.SDK_INT,
            securityPatch = patch,
            deviceModel = model,
            isScreenLockSecure = isSecure,
            biometricStatus = BiometricAuthHelper.status(context)
        )
    }
}

object PermissionScanner {
    fun openAppSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            openGeneralSettings(context)
        }
    }

    fun openSentinelPermissions(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            openGeneralSettings(context)
        }
    }

    fun openSecuritySettings(context: Context): Boolean {
        return startIntentOrFallback(context, Intent(Settings.ACTION_SECURITY_SETTINGS))
    }

    fun openPrivacySettings(context: Context): Boolean {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            Intent(Settings.ACTION_PRIVACY_SETTINGS)
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
        return startIntentOrFallback(context, intent)
    }

    fun openUpdateSettings(context: Context): Boolean {
        val intent = Intent("android.settings.SYSTEM_UPDATE_SETTINGS")
        return startIntentOrFallback(context, intent)
    }

    fun openNotificationSettings(context: Context): Boolean {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        }
        return startIntentOrFallback(context, intent)
    }

    fun openUnknownAppsSettings(context: Context): Boolean {
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                data = Uri.parse("package:${context.packageName}")
            }
        } else {
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        }
        return startIntentOrFallback(context, intent)
    }

    private fun startIntentOrFallback(context: Context, intent: Intent): Boolean {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrElse {
            openGeneralSettings(context)
        }
    }

    private fun openGeneralSettings(context: Context): Boolean {
        val fallback = Intent(Settings.ACTION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(fallback)
            true
        }.getOrDefault(false)
    }
}

object AlertManager {
    private const val CHANNEL_ID = "sentinel_security_alerts"
    private const val NOTIFICATION_ID = 1001

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "SENTINEL X Security Alerts",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Personal security reminders and device audit alerts"
            }
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun showAlert(
        context: Context,
        title: String,
        message: String
    ): Boolean {
        createChannel(context)
        if (!hasNotificationPermission(context)) return false
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .build()
        return runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        }.getOrDefault(false)
    }
}

data class SavedScan(
    val title: String,
    val result: String,
    val time: String
)

object ScanHistory {
    private const val PREFS = "sentinel_history"
    private const val KEY = "scans"
    private const val MAX_RECORDS = 100

    fun save(context: Context, title: String, result: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val array = runCatching {
            org.json.JSONArray(prefs.getString(KEY, "[]"))
        }.getOrDefault(org.json.JSONArray())

        val formattedTime = java.text.SimpleDateFormat(
            "dd MMM yyyy, HH:mm",
            java.util.Locale.getDefault()
        ).format(java.util.Date())

        array.put(
            org.json.JSONObject().apply {
                put("title", title)
                put("result", result)
                put("time", formattedTime)
            }
        )

        val limited = org.json.JSONArray()
        val start = maxOf(0, array.length() - MAX_RECORDS)
        for (i in start until array.length()) {
            limited.put(array.getJSONObject(i))
        }
        prefs.edit().putString(KEY, limited.toString()).apply()
    }

    fun load(context: Context): List<SavedScan> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val array = runCatching {
            org.json.JSONArray(prefs.getString(KEY, "[]"))
        }.getOrDefault(org.json.JSONArray())

        return buildList {
            for (i in array.length() - 1 downTo 0) {
                val item = array.optJSONObject(i) ?: continue
                add(
                    SavedScan(
                        title = item.optString("title"),
                        result = item.optString("result"),
                        time = item.optString("time")
                    )
                )
            }
        }
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY)
            .apply()
    }
}

object ReportExporter {
    fun buildReport(context: Context): String {
        val status = DeviceSecurityInspector.inspect(context)
        val scans = ScanHistory.load(context)
        return buildString {
            appendLine("SENTINEL X SECURITY REPORT")
            appendLine("==========================")
            appendLine("Device: ${status.deviceModel}")
            appendLine("Android: ${status.androidVersion} (API ${status.apiLevel})")
            appendLine("Security Patch: ${status.securityPatch}")
            appendLine("Screen Lock: ${if (status.isScreenLockSecure) "Secured" else "Not enabled"}")
            appendLine("Biometrics: ${status.biometricStatus.label}")
            appendLine()
            appendLine("RECENT CHECKS (${scans.size})")
            appendLine("--------------------------")
            if (scans.isEmpty()) {
                appendLine("No scan records available.")
            } else {
                scans.forEach { scan ->
                    appendLine("Check: ${scan.title}")
                    appendLine("Result: ${scan.result}")
                    appendLine("Time: ${scan.time}")
                    appendLine("--------------------------")
                }
            }
            appendLine()
            appendLine("Note: This report is informational, not a security certification.")
        }
    }

    fun shareReport(context: Context): Boolean {
        val report = buildReport(context)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "SENTINEL X Security Report")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        val chooser = Intent.createChooser(sendIntent, "Share security report").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}

/**
 * Generates sanitized JSON and printable PDF Mobile Device Security Reports for SENTINEL X v3.0.
 * Strictly excludes passwords, OTPs, UPI PINs, CVVs, recovery codes, Master PIN hashes, and keys.
 */
object DeviceSecurityReportBuilder {

    fun buildFindings(
        status: DeviceSecurityStatus,
        settings: SecuritySettings,
        deviceChecklistTotal: Int,
        permissionGuideTotal: Int
    ): List<String> = buildList {
        if (!status.isScreenLockSecure) {
            add("Device screen lock is not enabled — enable a strong PIN, passphrase, or biometrics in Android Settings.")
        }
        if (!status.biometricStatus.isReady) {
            add("Biometrics status: ${status.biometricStatus.label}.")
        }
        if (!settings.hasPin) {
            add("SENTINEL X Master PIN lock is not configured.")
        }
        if (!settings.firewallEnabled) {
            add("Local URL filter is paused inside SENTINEL X.")
        }
        val remainingChecklist = (deviceChecklistTotal - settings.checkedDeviceIds.size).coerceAtLeast(0)
        if (remainingChecklist > 0) {
            add("$remainingChecklist device security checklist item(s) still need manual review.")
        }
        val remainingPerms = (permissionGuideTotal - settings.reviewedPermissionIds.size).coerceAtLeast(0)
        if (remainingPerms > 0) {
            add("$remainingPerms sensitive permission category(ies) (camera, mic, location, contacts) pending manual review.")
        }
    }

    fun buildRecommendations(status: DeviceSecurityStatus, settings: SecuritySettings): List<String> = buildList {
        if (!status.isScreenLockSecure) {
            add("Enable a 6+ digit device PIN or alphanumeric passphrase in Android Security settings.")
        }
        add("Keep Google Play Protect enabled and install apps only from trusted official stores.")
        add("Keep 'Install unknown apps' disabled for browsers and messaging apps.")
        add("Review Camera, Microphone, Location, and Contacts permissions using 'Only while using the app'.")
        add("Check Android OS security patch updates regularly (${status.securityPatch}).")
        add("Hide sensitive notification content (OTPs and messages) on the lock screen.")
        if (!settings.hasPin) {
            add("Configure a SENTINEL X Master PIN alongside optional BiometricPrompt unlock.")
        }
        add("Never store OTPs, UPI PINs, CVVs, or banking passwords in notes or backups.")
    }

    fun buildJsonReport(
        status: DeviceSecurityStatus,
        snapshot: VaultSnapshot,
        deviceChecklistTotal: Int,
        permissionGuideTotal: Int
    ): String {
        val iso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US).apply {
            timeZone = java.util.TimeZone.getTimeZone("UTC")
        }
        val settings = snapshot.settings
        val findings = buildFindings(status, settings, deviceChecklistTotal, permissionGuideTotal)
        val recommendations = buildRecommendations(status, settings)

        val alertsArray = org.json.JSONArray().apply {
            snapshot.networkAlerts.take(25).forEach { alert ->
                put(
                    org.json.JSONObject().apply {
                        put("title", alert.title)
                        put("severity", alert.severity.label)
                        put("resolved", alert.resolved)
                        put("timestamp", iso.format(java.util.Date(alert.timestampMillis)))
                    }
                )
            }
        }

        val root = org.json.JSONObject().apply {
            put("reportType", "sentinelx_device_security_report_v3")
            put("appVersion", SENTINEL_APP_VERSION)
            put("generatedAt", iso.format(java.util.Date()))
            put(
                "device",
                org.json.JSONObject().apply {
                    put("model", status.deviceModel)
                    put("androidVersion", status.androidVersion)
                    put("apiLevel", status.apiLevel)
                    put("securityPatch", status.securityPatch)
                    put("screenLockSecured", status.isScreenLockSecure)
                    put("biometricStatus", status.biometricStatus.label)
                }
            )
            put(
                "appStatus",
                org.json.JSONObject().apply {
                    put("masterPinConfigured", settings.hasPin)
                    put("biometricUnlockEnabled", settings.biometricUnlockEnabled)
                    put("localFirewallEnabled", settings.firewallEnabled)
                    put("flagSecureEnabled", settings.screenCaptureBlocked)
                    put("updateRemindersEnabled", settings.updateReminderEnabled)
                    put(
                        "lastDeviceCheckAt",
                        if (settings.lastDeviceCheckAtMillis > 0L) iso.format(java.util.Date(settings.lastDeviceCheckAtMillis))
                        else "Not run yet"
                    )
                    put("deviceChecklistCompleted", settings.checkedDeviceIds.size)
                    put("deviceChecklistTotal", deviceChecklistTotal)
                    put("permissionsReviewed", settings.reviewedPermissionIds.size)
                    put("permissionsTotal", permissionGuideTotal)
                }
            )
            put("findings", org.json.JSONArray(findings))
            put("recommendations", org.json.JSONArray(recommendations))
            put("securityAlerts", alertsArray)
            put(
                "limitations",
                "Informational device hygiene report only. SENTINEL X does not provide antivirus, kernel scanning, silent app-inventory collection, or a system-wide firewall."
            )
            put(
                "privacyNotice",
                "Passwords, OTPs, UPI PINs, CVVs, recovery codes, encryption keys, and Master PIN hashes are strictly excluded."
            )
        }
        return root.toString(2)
    }

    fun writePdfReport(
        outputStream: java.io.OutputStream,
        status: DeviceSecurityStatus,
        snapshot: VaultSnapshot,
        deviceChecklistTotal: Int,
        permissionGuideTotal: Int
    ) {
        val pdf = android.graphics.pdf.PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 40f
        var pageNumber = 1
        var page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var canvas = page.canvas
        var y = 52f

        val titlePaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#052E1C")
            textSize = 17f
            isFakeBoldText = true
        }
        val headingPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#0F172A")
            textSize = 12f
            isFakeBoldText = true
        }
        val bodyPaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#334155")
            textSize = 9.5f
        }
        val notePaint = android.graphics.Paint().apply {
            color = android.graphics.Color.parseColor("#64748B")
            textSize = 8.5f
        }

        fun ensureSpace(needed: Float = 20f) {
            if (y + needed > pageHeight - 40f) {
                pdf.finishPage(page)
                pageNumber++
                page = pdf.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
                canvas = page.canvas
                y = 48f
            }
        }

        fun drawWrapped(text: String, paint: android.graphics.Paint, maxChars: Int = 86, lineHeight: Float = 13f) {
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

        val fmt = java.text.SimpleDateFormat("dd MMM yyyy, HH:mm", java.util.Locale.getDefault())
        val settings = snapshot.settings
        val findings = buildFindings(status, settings, deviceChecklistTotal, permissionGuideTotal)
        val recommendations = buildRecommendations(status, settings)

        canvas.drawText("SENTINEL X v$SENTINEL_APP_VERSION — DEVICE SECURITY REPORT", margin, y, titlePaint)
        y += 18f
        canvas.drawText("Generated: ${fmt.format(java.util.Date())}", margin, y, bodyPaint)
        y += 13f
        canvas.drawText("Privacy: Passwords, OTPs, UPI PINs, CVVs & recovery codes are strictly excluded.", margin, y, notePaint)
        y += 22f

        ensureSpace(48f)
        canvas.drawText("DEVICE & APP SECURITY STATUS", margin, y, headingPaint)
        y += 14f
        drawWrapped("Device: ${status.deviceModel} | Android ${status.androidVersion} (API ${status.apiLevel}) | Patch: ${status.securityPatch}", bodyPaint)
        drawWrapped("OS Screen Lock: ${if (status.isScreenLockSecure) "Secured" else "Not enabled"} | Biometrics: ${status.biometricStatus.label}", bodyPaint)
        drawWrapped("App Master PIN: ${if (settings.hasPin) "Enabled" else "Not set"} | Local URL Filter: ${if (settings.firewallEnabled) "Enabled" else "Paused"} | FLAG_SECURE: ${if (settings.screenCaptureBlocked) "On" else "Off"}", bodyPaint)
        drawWrapped("Device Checklist: ${settings.checkedDeviceIds.size}/$deviceChecklistTotal verified | Permissions Reviewed: ${settings.reviewedPermissionIds.size}/$permissionGuideTotal", bodyPaint)
        y += 10f

        ensureSpace(28f)
        canvas.drawText("FINDINGS (${findings.size})", margin, y, headingPaint)
        y += 14f
        if (findings.isEmpty()) {
            drawWrapped("No device protection findings reported from manual checks.", bodyPaint)
        } else {
            findings.forEach { drawWrapped("• $it", bodyPaint) }
        }
        y += 10f

        ensureSpace(28f)
        canvas.drawText("RECOMMENDATIONS (${recommendations.size})", margin, y, headingPaint)
        y += 14f
        recommendations.forEach { drawWrapped("• $it", bodyPaint) }
        y += 12f

        drawWrapped(
            "Disclaimer: Informational guidance only — SENTINEL X does not claim antivirus, silent app scanning, or system-wide firewall protection.",
            notePaint
        )

        pdf.finishPage(page)
        pdf.writeTo(outputStream)
        pdf.close()
    }
}
