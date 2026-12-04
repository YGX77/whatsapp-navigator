package com.pocketbrowser.web

import android.content.Context
import android.webkit.WebView
import androidx.webkit.ScriptHandler
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import java.util.WeakHashMap

/**
 * Optional one-pane phone layout for the WhatsApp tab (assets/whatsapp_phone.js).
 *
 * The script runs only on https://web.whatsapp.com in the WhatsApp tab. It changes layout
 * only: it shows the chat list or the open chat, never both, and adds a back arrow. It reports
 * which pane is showing ("list", "panel", "chat", "drawer" or "none") and when its back arrow is tapped.
 */
class WhatsAppPhoneLayout(private val app: Context) {

    private val script: String by lazy {
        app.assets.open("whatsapp_phone.js").bufferedReader().use { it.readText() }
    }
    private val handlers = WeakHashMap<WebView, ScriptHandler>()
    private val listening = WeakHashMap<WebView, Boolean>()

    val supported: Boolean
        get() = WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) &&
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)

    /**
     * Adds or removes the script. Takes effect on the next page load, so callers reload the
     * WhatsApp tab when the setting changes on a WebView that already has a page.
     */
    fun setEnabled(webView: WebView, enabled: Boolean, onView: (String) -> Unit, onBack: () -> Unit) {
        if (!supported) return
        if (listening[webView] != true) {
            WebViewCompat.addWebMessageListener(webView, JS_OBJECT, ORIGINS) { _, message, _, isMainFrame, _ ->
                if (!isMainFrame) return@addWebMessageListener
                val json = try { JSONObject(message.data ?: return@addWebMessageListener) } catch (_: Exception) {
                    return@addWebMessageListener
                }
                when (json.optString("k")) {
                    "view" -> onView(json.optString("v", "none"))
                    "back" -> onBack()
                }
            }
            listening[webView] = true
        }
        val existing = handlers[webView]
        if (enabled && existing == null) {
            handlers[webView] = WebViewCompat.addDocumentStartJavaScript(webView, script, ORIGINS)
        } else if (!enabled && existing != null) {
            existing.remove()
            handlers.remove(webView)
        }
    }

    fun isEnabled(webView: WebView) = handlers.containsKey(webView)

    companion object {
        private const val JS_OBJECT = "PocketWhatsApp"
        private val ORIGINS = setOf("https://web.whatsapp.com")
    }
}
