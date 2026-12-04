package com.pocketbrowser.web

import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.pocketbrowser.browser.TabKind

/**
 * Storage isolation via the AndroidX WebView multi-profile API (WebView 121+).
 *
 * - Browser tabs use WebView's default profile.
 * - The WhatsApp tab uses its own persistent profile: its cookies, IndexedDB, local storage,
 *   service workers and cache are separate from normal browsing.
 * - Private tabs use a throwaway profile that is wiped when the last private tab closes
 *   and again on the next launch.
 *
 * All methods must be called on the main thread (ProfileStore requirement).
 */
class ProfileManager {

    val multiProfileSupported: Boolean by lazy {
        WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)
    }

    private fun profileName(kind: TabKind): String = when (kind) {
        TabKind.NORMAL -> Profile.DEFAULT_PROFILE_NAME
        TabKind.WHATSAPP -> WHATSAPP_PROFILE
        TabKind.PRIVATE -> PRIVATE_PROFILE
    }

    private fun profile(kind: TabKind): Profile? {
        if (!multiProfileSupported) return null
        val store = ProfileStore.getInstance()
        val name = profileName(kind)
        return if (name == Profile.DEFAULT_PROFILE_NAME) store.getProfile(name) else store.getOrCreateProfile(name)
    }

    /** Must run before the WebView loads anything. */
    fun assign(webView: WebView, kind: TabKind) {
        if (!multiProfileSupported || kind == TabKind.NORMAL) return
        profile(kind) // make sure it exists
        WebViewCompat.setProfile(webView, profileName(kind))
    }

    fun cookieManager(kind: TabKind): CookieManager =
        profile(kind)?.cookieManager ?: CookieManager.getInstance()

    fun webStorage(kind: TabKind): WebStorage =
        profile(kind)?.webStorage ?: WebStorage.getInstance()

    /** Deletes cookies and site storage for a profile. Cache is cleared separately per WebView. */
    fun clearSiteData(kind: TabKind, done: () -> Unit = {}) {
        val cm = cookieManager(kind)
        webStorage(kind).deleteAllData()
        cm.removeAllCookies {
            cm.flush()
            done()
        }
    }

    /** Wipes the private profile. Call only when no WebView uses it any more. */
    fun destroyPrivateProfile() {
        if (!multiProfileSupported) return
        val store = ProfileStore.getInstance()
        if (PRIVATE_PROFILE !in store.allProfileNames) return
        try {
            store.deleteProfile(PRIVATE_PROFILE)
        } catch (_: IllegalStateException) {
            // Still referenced in this process: fall back to wiping its data.
            clearSiteData(TabKind.PRIVATE)
        }
    }

    fun flushCookies() {
        CookieManager.getInstance().flush()
        if (multiProfileSupported) profile(TabKind.WHATSAPP)?.cookieManager?.flush()
    }

    companion object {
        const val WHATSAPP_PROFILE = "pocket_whatsapp"
        const val PRIVATE_PROFILE = "pocket_private"
    }
}
