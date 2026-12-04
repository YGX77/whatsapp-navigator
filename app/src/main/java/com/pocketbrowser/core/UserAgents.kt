package com.pocketbrowser.core

import android.webkit.WebSettings
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature

/**
 * Desktop-site mode, the same mechanism as Chrome's "Desktop site" checkbox: a desktop
 * Chrome-on-Linux user agent built from the installed WebView's real Chromium version,
 * and matching User-Agent Client Hints (mobile = false).
 */
object UserAgents {

    private val CHROME_VERSION = Regex("Chrome/(\\d+)\\.[\\d.]+")

    fun mobile(defaultUa: String): String = defaultUa

    fun desktop(defaultUa: String): String {
        val major = CHROME_VERSION.find(defaultUa)?.groupValues?.get(1) ?: "142"
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/$major.0.0.0 Safari/537.36"
    }

    /** WebView's own client hints, captured from a fresh WebView before any override. */
    private var defaultMetadata: UserAgentMetadata? = null

    fun apply(settings: WebSettings, defaultUa: String, desktop: Boolean) {
        settings.userAgentString = if (desktop) desktop(defaultUa) else null
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) return
        try {
            val current = WebSettingsCompat.getUserAgentMetadata(settings)
            if (defaultMetadata == null && current.isMobile) defaultMetadata = current
            if (!desktop) {
                // Back to WebView's own client hints (only needed if this WebView was overridden).
                if (!current.isMobile) defaultMetadata?.let { WebSettingsCompat.setUserAgentMetadata(settings, it) }
                return
            }
            val major = CHROME_VERSION.find(defaultUa)?.groupValues?.get(1) ?: "142"
            val brands = listOf(
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Chromium").setMajorVersion(major).setFullVersion("$major.0.0.0").build(),
                UserAgentMetadata.BrandVersion.Builder()
                    .setBrand("Not_A Brand").setMajorVersion("24").setFullVersion("24.0.0.0").build(),
            )
            val meta = UserAgentMetadata.Builder()
                .setBrandVersionList(brands)
                .setFullVersion("$major.0.0.0")
                .setPlatform("Linux")
                .setPlatformVersion("")
                .setArchitecture("x86")
                .setBitness(64)
                .setModel("")
                .setMobile(false)
                .setWow64(false)
                .build()
            WebSettingsCompat.setUserAgentMetadata(settings, meta)
        } catch (_: Exception) {
            // Client hints are best effort; the UA string alone still selects desktop sites.
        }
    }
}
