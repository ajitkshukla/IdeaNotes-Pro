package com.ideanotes.pro.media

import java.net.URI
import java.util.Locale

data class ValidatedUrl(
    val normalizedUrl: String,
    val displayLabel: String,
    val scheme: String,
    val host: String
)

object UrlValidator {

    private val ALLOWED_SCHEMES = setOf("http", "https")
    private val SCHEME_PREFIX_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:.*")
    private val HOST_PORT_PREFIX_REGEX = Regex("^[^/:\\s]+:\\d+(/|\\?|#|$).*")
    private val DOMAIN_LABEL_REGEX = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")
    private val TLD_REGEX = Regex("^(?:[a-z]{2,63}|xn--[a-z0-9-]{2,59})$")
    private val IPV4_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})$")

    private const val MAX_LABEL_LENGTH = 48

    fun normalizeAndValidate(
        rawInput: String,
        customLabel: String? = null
    ): Result<ValidatedUrl> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.failure(IllegalArgumentException("URL cannot be blank."))
        }
        if (trimmed.any { it.isWhitespace() || it.isISOControl() }) {
            return Result.failure(IllegalArgumentException("URL must not contain spaces or control characters."))
        }

        val candidate = when {
            trimmed.contains("://") -> trimmed
            SCHEME_PREFIX_REGEX.matches(trimmed) && !HOST_PORT_PREFIX_REGEX.matches(trimmed) -> {
                val scheme = trimmed.substringBefore(':').lowercase(Locale.ROOT)
                return Result.failure(
                    IllegalArgumentException("Unsupported URL scheme '$scheme:'. Only http and https are allowed.")
                )
            }
            else -> "https://$trimmed"
        }

        val parsed = runCatching { URI(candidate) }.getOrElse {
            return Result.failure(IllegalArgumentException("Malformed URL syntax."))
        }

        val scheme = parsed.scheme?.lowercase(Locale.ROOT)
            ?: return Result.failure(IllegalArgumentException("Missing URL scheme."))
        if (scheme !in ALLOWED_SCHEMES) {
            return Result.failure(
                IllegalArgumentException("Unsupported URL scheme '$scheme'. Only http and https are allowed.")
            )
        }

        if (parsed.rawUserInfo != null) {
            return Result.failure(IllegalArgumentException("Embedded credentials in URLs are not allowed."))
        }

        val rawHost = parsed.host?.lowercase(Locale.ROOT)?.trimEnd('.')
            ?: return Result.failure(IllegalArgumentException("URL must include a valid host."))
        if (!isValidHost(rawHost)) {
            return Result.failure(IllegalArgumentException("Invalid host '$rawHost'."))
        }

        val port = parsed.port
        if (port != -1 && port !in 1..65535) {
            return Result.failure(IllegalArgumentException("Invalid port $port."))
        }

        val effectivePort = when {
            port == 80 && scheme == "http" -> -1
            port == 443 && scheme == "https" -> -1
            else -> port
        }

        val reconstructed = buildString {
            append(scheme)
            append("://")
            append(rawHost)
            if (effectivePort != -1) {
                append(':')
                append(effectivePort)
            }
            val rawPath = parsed.rawPath
            if (!rawPath.isNullOrEmpty()) {
                append(rawPath)
            }
            val rawQuery = parsed.rawQuery
            if (rawQuery != null) {
                append('?')
                append(rawQuery)
            }
            val rawFragment = parsed.rawFragment
            if (rawFragment != null) {
                append('#')
                append(rawFragment)
            }
        }

        val normalizedUri = runCatching {
            URI(reconstructed)
        }.getOrElse {
            return Result.failure(IllegalArgumentException("Unable to normalize URL."))
        }

        val normalizedString = normalizedUri.toASCIIString()
        val label = extractDisplayLabel(normalizedUri, customLabel)

        return Result.success(
            ValidatedUrl(
                normalizedUrl = normalizedString,
                displayLabel = label,
                scheme = scheme,
                host = rawHost
            )
        )
    }

    fun isValid(rawInput: String): Boolean = normalizeAndValidate(rawInput).isSuccess

    fun extractDisplayLabel(
        normalizedUrl: String,
        customLabel: String? = null
    ): String {
        val cleanedCustom = customLabel?.trim()
        if (!cleanedCustom.isNullOrEmpty()) return cleanedCustom

        val uri = runCatching { URI(normalizedUrl) }.getOrNull() ?: return normalizedUrl
        return extractDisplayLabel(uri, null)
    }

    private fun extractDisplayLabel(uri: URI, customLabel: String?): String {
        val cleanedCustom = customLabel?.trim()
        if (!cleanedCustom.isNullOrEmpty()) return cleanedCustom

        val host = (uri.host ?: return uri.toASCIIString())
            .lowercase(Locale.ROOT)
            .removePrefix("www.")

        val trimmedPath = uri.path?.trimEnd('/').orEmpty()
        val combined = if (trimmedPath.isEmpty() || trimmedPath == "/") {
            host
        } else {
            "$host$trimmedPath"
        }

        return if (combined.length <= MAX_LABEL_LENGTH) {
            combined
        } else {
            combined.take(MAX_LABEL_LENGTH - 1) + "…"
        }
    }

    private fun isValidHost(host: String): Boolean {
        if (host.isEmpty() || host.length > 253) return false
        if (host == "localhost") return true

        if (host.startsWith("[") && host.endsWith("]")) {
            val inner = host.substring(1, host.length - 1)
            return inner.contains(':') && inner.all { it.isDigit() || it in 'a'..'f' || it == ':' || it == '.' }
        }

        val ipv4Match = IPV4_REGEX.matchEntire(host)
        if (ipv4Match != null) {
            return ipv4Match.groupValues.drop(1).all { octet ->
                val num = octet.toIntOrNull() ?: return@all false
                num in 0..255
            }
        }

        if (!host.contains('.')) return false
        val labels = host.split('.')
        if (labels.any { !DOMAIN_LABEL_REGEX.matches(it) }) return false
        return TLD_REGEX.matches(labels.last())
    }
}
