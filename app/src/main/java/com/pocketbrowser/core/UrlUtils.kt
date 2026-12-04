package com.pocketbrowser.core

import android.net.Uri
import android.util.Patterns
import java.net.IDN
import java.util.Locale

/** Turns address-bar input into a URL to load, and formats URLs for display. */
object UrlUtils {

    const val HOME_URL = "pocket://home"
    const val WHATSAPP_URL = "https://web.whatsapp.com/"

    private val WHATSAPP_HOSTS = setOf("web.whatsapp.com", "whatsapp.com", "www.whatsapp.com")
    private val ALLOWED_INPUT_SCHEMES = setOf("http", "https")

    private val HOST_LIKE = Regex("^(localhost|[\\p{L}\\p{N}-]+(\\.[\\p{L}\\p{N}-]+)+)(:\\d{1,5})?(/.*)?$")

    /**
     * Resolves typed text to a URL. Anything that is not clearly an http(s) address becomes a
     * search. javascript:, file:, content: and data: typed in the bar are treated as search
     * text, never executed.
     */
    fun resolveInput(raw: String, engine: SearchEngine): String {
        val input = raw.trim()
        if (input.isEmpty()) return HOME_URL
        if (input.equals(HOME_URL, ignoreCase = true)) return HOME_URL
        if (input.contains(' ')) return engine.searchUrl(input)

        val schemeEnd = input.indexOf("://")
        if (schemeEnd > 0) {
            val scheme = input.substring(0, schemeEnd).lowercase(Locale.ROOT)
            return if (scheme in ALLOWED_INPUT_SCHEMES && Uri.parse(input).host != null) input
            else engine.searchUrl(input)
        }
        if (Patterns.IP_ADDRESS.matcher(input.substringBefore('/').substringBefore(':')).matches()) {
            return "http://$input"
        }
        if (HOST_LIKE.matches(input)) {
            val host = input.substringBefore('/').substringBefore(':')
            val tld = host.substringAfterLast('.', "")
            val looksLikeDomain = host == "localhost" || (tld.length >= 2 && tld.none { it.isDigit() })
            if (host == "localhost") return "http://$input"
            if (looksLikeDomain) return "https://$input"
        }
        return engine.searchUrl(input)
    }

    fun isHome(url: String?): Boolean = url.isNullOrEmpty() || url == HOME_URL

    fun host(url: String?): String {
        if (url.isNullOrEmpty()) return ""
        return try {
            val h = Uri.parse(url).host ?: return url
            IDN.toUnicode(h).removePrefix("www.")
        } catch (_: Exception) {
            url
        }
    }

    /** Origin string (scheme://host[:port]) used as the key for site permissions. */
    fun origin(url: String?): String? {
        if (url.isNullOrEmpty()) return null
        val uri = Uri.parse(url)
        val scheme = uri.scheme ?: return null
        val host = uri.host ?: return null
        return if (uri.port == -1) "$scheme://$host" else "$scheme://$host:${uri.port}"
    }

    fun isHttps(url: String?): Boolean = url?.startsWith("https://", ignoreCase = true) == true
    fun isHttp(url: String?): Boolean = url?.startsWith("http://", ignoreCase = true) == true

    fun isWhatsAppHost(url: String?): Boolean {
        val h = (try { Uri.parse(url).host } catch (_: Exception) { null })?.lowercase(Locale.ROOT) ?: return false
        return h in WHATSAPP_HOSTS || h.endsWith(".whatsapp.com") || h.endsWith(".whatsapp.net")
    }

    /** Text shown in the address bar when it is not being edited. */
    fun displayText(url: String?): String {
        if (isHome(url)) return ""
        val u = url ?: return ""
        return u.removePrefix("https://").removePrefix("http://").removePrefix("www.").trimEnd('/')
    }
}
