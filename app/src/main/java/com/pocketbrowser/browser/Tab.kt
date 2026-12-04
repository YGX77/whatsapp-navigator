package com.pocketbrowser.browser

import android.graphics.Bitmap

enum class TabKind { NORMAL, WHATSAPP, PRIVATE }

/** Immutable snapshot of one tab, observed by the UI. */
data class TabInfo(
    val id: String,
    val kind: TabKind,
    /** Last committed page URL; empty when the tab never loaded a page. */
    val url: String = "",
    val title: String = "",
    /** The built-in home page is shown on top of (or instead of) the WebView. */
    val showingHome: Boolean = false,
    /** Back from the first page returns to the home page. */
    val homeBelow: Boolean = false,
    val pinned: Boolean = false,
    val desktopMode: Boolean = false,
    val progress: Int = 100,
    val loading: Boolean = false,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val favicon: Bitmap? = null,
    val thumbnail: Bitmap? = null,
    val sslError: Boolean = false,
    val crashed: Boolean = false,
    /** Tab that opened this one (back closes it and returns there). */
    val openerId: String? = null,
    /** WhatsApp phone layout: a conversation or a side panel is showing; back returns to the chat list. */
    val whatsAppInner: Boolean = false,
) {
    val isWhatsApp get() = kind == TabKind.WHATSAPP
    val isPrivate get() = kind == TabKind.PRIVATE
}

sealed interface BrowserEvent {
    data class Message(val text: String) : BrowserEvent
    data object PopupBlocked : BrowserEvent
    data class TabClosed(val title: String) : BrowserEvent
    data class DownloadStarted(val fileName: String) : BrowserEvent
    data class DownloadFinished(val fileName: String, val uri: android.net.Uri, val mime: String) : BrowserEvent
    data class DownloadFailed(val fileName: String, val reason: String) : BrowserEvent
    data class InsecureConnection(val host: String) : BrowserEvent
}

data class FindState(val active: Boolean = false, val query: String = "", val current: Int = 0, val total: Int = 0)
