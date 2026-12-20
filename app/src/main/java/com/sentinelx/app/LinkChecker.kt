package com.sentinelx.app

import java.net.URI
import kotlin.math.abs

enum class LinkVerdictLevel {
    LOW_SIGNALS,
    CAUTION,
    HIGH_RISK
}

data class LinkFlag(
    val title: String,
    val detail: String,
    val weight: Int
)

data class LinkAssessment(
    val rawInput: String,
    val normalizedUrl: String,
    val scheme: String,
    val host: String,
    val path: String,
    val label: String,
    val level: LinkVerdictLevel,
    val riskScore: Int,
    val risky: Boolean,
    val flags: List<LinkFlag>,
    val reasons: List<String>
) {
    /**
     * Origin-only representation (scheme + host) with query parameters, fragments,
     * paths, and credentials stripped for safe reporting or optional reputation checks.
     */
    val sanitizedOrigin: String
        get() = if (scheme.isNotBlank() && host.isNotBlank()) "$scheme://$host" else host
}

object LinkChecker {
    private val IMPERSONATION_KEYWORDS = listOf(
        "login", "signin", "verify", "secure", "bank", "update", "wallet",
        "payment", "upi", "kyc", "refund", "otp", "account", "password", "support", "auth"
    )
    private val SHORTENER_HOSTS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "rb.gy", "is.gd", "shorturl.at",
        "cutt.ly", "ow.ly", "goo.gl", "buff.ly", "bl.ink", "lnkd.in", "tiny.cc"
    )
    private val RISKY_TLDS = setOf(
        "zip", "mov", "xyz", "top", "click", "loan", "tk", "ml", "gq", "cf", "buzz", "work", "ru", "rest"
    )
    private val PROTECTED_BRANDS = listOf(
        "google", "apple", "microsoft", "amazon", "paypal", "github", "netflix",
        "instagram", "facebook", "whatsapp", "hdfcbank", "icicibank", "axisbank", "chase", "stripe"
    )
    private val PROTECTED_DOMAINS = mapOf(
        "google.com" to "google",
        "apple.com" to "apple",
        "microsoft.com" to "microsoft",
        "amazon.com" to "amazon",
        "paypal.com" to "paypal",
        "github.com" to "github",
        "netflix.com" to "netflix",
        "instagram.com" to "instagram",
        "facebook.com" to "facebook",
        "whatsapp.com" to "whatsapp",
        "hdfcbank.com" to "hdfcbank",
        "icicibank.com" to "icicibank",
        "axisbank.com" to "axisbank",
        "sbi.co.in" to "sbi"
    )
    private val IPV4_REGEX = Regex("""\d{1,3}(\.\d{1,3}){3}""")

    fun assess(raw: String): LinkAssessment {
        val value = raw.trim()
        if (value.isBlank()) {
            return LinkAssessment(
                rawInput = raw,
                normalizedUrl = "",
                scheme = "",
                host = "",
                path = "",
                label = "Enter a link to analyze",
                level = LinkVerdictLevel.CAUTION,
                riskScore = 0,
                risky = true,
                flags = listOf(LinkFlag("Empty input", "No URL was provided for offline analysis.", 0)),
                reasons = listOf("No URL was provided.")
            )
        }

        val normalized = if ("://" in value) value else "https://$value"
        val schemeBeforeColon = value.substringBefore(":").lowercase()
        val hasUnsafeNonHttpScheme = ":" in value && "://" !in value &&
            Regex("""^[a-z][a-z0-9+.-]*:""").containsMatchIn(value.lowercase()) &&
            schemeBeforeColon !in setOf("http", "https")

        if (hasUnsafeNonHttpScheme) {
            val flag = LinkFlag(
                "Unsafe scheme ($schemeBeforeColon:)",
                "Non-HTTP(S) schemes can execute scripts, load local files, or launch unexpected intents.",
                90
            )
            return LinkAssessment(
                rawInput = value,
                normalizedUrl = "",
                scheme = schemeBeforeColon,
                host = "$schemeBeforeColon:",
                path = "",
                label = "High risk — unsafe URL scheme",
                level = LinkVerdictLevel.HIGH_RISK,
                riskScore = 90,
                risky = true,
                flags = listOf(flag),
                reasons = listOf("${flag.title}: ${flag.detail}")
            )
        }

        val uri = runCatching { URI(normalized) }.getOrNull()
            ?: return LinkAssessment(
                rawInput = raw,
                normalizedUrl = normalized,
                scheme = "",
                host = "",
                path = "",
                label = "Invalid URL format",
                level = LinkVerdictLevel.HIGH_RISK,
                riskScore = 80,
                risky = true,
                flags = listOf(LinkFlag("Unparseable URL", "The link contains malformed syntax or hidden characters.", 80)),
                reasons = listOf("The URL could not be parsed.")
            )

        val host = uri.host?.lowercase()?.trim()?.removeSuffix(".")
            ?: return LinkAssessment(
                rawInput = raw,
                normalizedUrl = normalized,
                scheme = uri.scheme?.lowercase().orEmpty(),
                host = "",
                path = uri.path.orEmpty(),
                label = "Missing valid hostname",
                level = LinkVerdictLevel.HIGH_RISK,
                riskScore = 75,
                risky = true,
                flags = listOf(LinkFlag("No hostname found", "A valid destination domain could not be extracted.", 75)),
                reasons = listOf("A valid hostname was not found.")
            )

        val cleanHost = host.removePrefix("www.")
        val scheme = uri.scheme?.lowercase().orEmpty()
        val path = uri.rawPath.orEmpty().ifBlank { "/" }
        val flags = mutableListOf<LinkFlag>()

        if (scheme != "https") {
            flags += LinkFlag(
                "Unencrypted scheme ($scheme)",
                "The link does not use HTTPS transport encryption. Avoid entering logins or payment info.",
                28
            )
        }
        if (cleanHost.startsWith("xn--") || cleanHost.split(".").any { it.startsWith("xn--") }) {
            flags += LinkFlag(
                "Punycode domain detected",
                "Uses internationalized encoding (xn--) often abused in homograph lookalike attacks.",
                35
            )
        }
        if (IPV4_REGEX.matches(cleanHost) || cleanHost.startsWith("[")) {
            flags += LinkFlag(
                "Direct IP address",
                "Legitimate banks and apps rarely ask users to sign in via a raw IP address.",
                35
            )
        }
        if ("@" in (uri.rawAuthority.orEmpty()) || "@" in value.substringBefore("/").substringAfter("://", value)) {
            flags += LinkFlag(
                "Credential @ symbol",
                "An '@' in a URL authority can disguise the real destination host before a browser redirects.",
                40
            )
        }
        if ("\\" in value) {
            flags += LinkFlag(
                "Backslash obfuscation",
                "Backslashes in URLs can trick parsers and hide the true destination domain.",
                38
            )
        }
        if (uri.port != -1 && uri.port != 80 && uri.port != 443) {
            flags += LinkFlag(
                "Unusual port (:${uri.port})",
                "Standard web destinations typically operate on port 443.",
                18
            )
        }

        val labels = cleanHost.split(".")
        val registeredDomain = extractRegisteredDomain(cleanHost)
        val subdomainPart = if (cleanHost.length > registeredDomain.length) {
            cleanHost.removeSuffix(".$registeredDomain")
        } else {
            ""
        }

        if (labels.size >= 5) {
            flags += LinkFlag(
                "Excessive subdomains",
                "Deeply nested subdomains (${labels.size - 2} levels) can bury the real registered domain ($registeredDomain).",
                22
            )
        }

        if (subdomainPart.isNotBlank()) {
            val brandInSubdomain = PROTECTED_BRANDS.firstOrNull { brand ->
                brand in subdomainPart && !registeredDomain.startsWith("$brand.")
            }
            if (brandInSubdomain != null) {
                flags += LinkFlag(
                    "Misleading subdomain ($brandInSubdomain)",
                    "The name '$brandInSubdomain' appears in the subdomain, but the actual site is '$registeredDomain'.",
                    36
                )
            }
        }

        val lookalikeTarget = detectLookalikeDomain(registeredDomain)
        if (lookalikeTarget != null) {
            flags += LinkFlag(
                "Lookalike domain pattern",
                "'$registeredDomain' closely resembles '$lookalikeTarget' (possible typosquatting or character substitution).",
                38
            )
        }

        if (cleanHost.length > 55) {
            flags += LinkFlag(
                "Unusually long hostname",
                "Hostnames over 55 characters are frequently used to hide phishing domains.",
                15
            )
        }
        if (cleanHost in SHORTENER_HOSTS) {
            flags += LinkFlag(
                "URL shortener",
                "Shortened links hide the true destination domain until resolved by a browser.",
                25
            )
        }
        val tld = cleanHost.substringAfterLast('.', "")
        if (tld in RISKY_TLDS) {
            flags += LinkFlag(
                "High-abuse TLD (.$tld)",
                "This top-level domain is frequently used in disposable phishing campaigns.",
                20
            )
        }
        val matchedKeywords = IMPERSONATION_KEYWORDS.filter { it in cleanHost }
        if (matchedKeywords.isNotEmpty()) {
            flags += LinkFlag(
                "Impersonation keywords",
                "Hostname contains sensitive terms (${matchedKeywords.take(3).joinToString(", ")}).",
                20
            )
        }

        val score = flags.sumOf { it.weight }.coerceIn(0, 100)
        val level = when {
            score >= 45 -> LinkVerdictLevel.HIGH_RISK
            score > 0 -> LinkVerdictLevel.CAUTION
            else -> LinkVerdictLevel.LOW_SIGNALS
        }
        // Never claim a site is "safe" based solely on a low offline heuristic score.
        val label = when (level) {
            LinkVerdictLevel.HIGH_RISK -> "High risk — avoid opening"
            LinkVerdictLevel.CAUTION -> "Caution — warning signs found"
            LinkVerdictLevel.LOW_SIGNALS -> "Low heuristic signals — not verified safe"
        }

        val reasons = if (flags.isEmpty()) {
            listOf(
                "Basic offline heuristics did not flag obvious warning signs for $cleanHost.",
                "Low risk score does NOT guarantee this website is safe or trustworthy."
            )
        } else {
            flags.map { "${it.title}: ${it.detail}" }
        }

        return LinkAssessment(
            rawInput = value,
            normalizedUrl = normalized,
            scheme = scheme,
            host = host,
            path = path,
            label = label,
            level = level,
            riskScore = score,
            risky = flags.isNotEmpty(),
            flags = flags,
            reasons = reasons
        )
    }

    internal fun extractRegisteredDomain(host: String): String {
        val parts = host.lowercase().split(".").filter { it.isNotBlank() }
        if (parts.size <= 2) return host.lowercase()
        val multiPartSuffixes = setOf("co.in", "co.uk", "org.uk", "com.au", "co.jp", "gov.in", "org.in")
        val lastTwo = "${parts[parts.size - 2]}.${parts.last()}"
        return if (lastTwo in multiPartSuffixes && parts.size >= 3) {
            parts.takeLast(3).joinToString(".")
        } else {
            parts.takeLast(2).joinToString(".")
        }
    }

    internal fun detectLookalikeDomain(registeredDomain: String): String? {
        if (registeredDomain in PROTECTED_DOMAINS) return null
        val candidateLabel = registeredDomain.substringBefore(".")
        if (candidateLabel.length < 4) return null
        val skeleton = normalizeHomoglyphs(candidateLabel)

        for ((officialDomain, brand) in PROTECTED_DOMAINS) {
            if (brand.length < 4) continue
            // Exact skeleton match (e.g., paypa1.com -> paypal, g00gle.com -> google, arnazon.com -> amazon)
            if (skeleton == brand && candidateLabel != brand) {
                return officialDomain
            }
            // Small edit distance typo (e.g., goog1e / goggle / payapl)
            val distance = levenshteinDistance(skeleton, brand)
            if (distance == 1 && abs(skeleton.length - brand.length) <= 1) {
                return officialDomain
            }
        }
        return null
    }

    private fun normalizeHomoglyphs(input: String): String {
        return input
            .lowercase()
            .replace("rn", "m")
            .replace("vv", "w")
            .replace('0', 'o')
            .replace('1', 'l')
            .replace('3', 'e')
            .replace('5', 's')
            .replace('4', 'a')
            .replace('@', 'a')
    }

    private fun levenshteinDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = minOf(
                    curr[j - 1] + 1,
                    prev[j] + 1,
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
