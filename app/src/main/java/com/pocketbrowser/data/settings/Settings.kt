package com.pocketbrowser.data.settings

import com.pocketbrowser.core.SearchEngine

enum class ThemeMode(val label: String) { SYSTEM("System default"), LIGHT("Light"), DARK("Dark") }

enum class HomepageMode { BUILT_IN, CUSTOM_URL }

/**
 * How the WhatsApp tab is laid out. [PHONE] uses the screen width and shows one pane at a
 * time (chat list or conversation). The others lay WhatsApp Web's two-pane desktop layout out
 * at a fixed CSS width and scale it to fit; [DEVICE] uses the real screen width unchanged.
 */
enum class WhatsAppLayout(val label: String, val cssWidth: Int) {
    PHONE("Phone · one pane at a time", 0),
    DEVICE("Screen width (no scaling)", 0),
    COMPACT("Compact · 600 px", 600),
    COMFORT("Comfortable · 720 px", 720),
    WIDE("Wide · 900 px", 900),
}

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val searchEngine: SearchEngine = SearchEngine.GOOGLE,
    val homepageMode: HomepageMode = HomepageMode.BUILT_IN,
    val customHomepageUrl: String = "",
    val showWhatsAppShortcut: Boolean = true,
    val showQuickLinks: Boolean = true,
    val showBookmarks: Boolean = true,
    val showRecent: Boolean = true,
    val javascriptEnabled: Boolean = true,
    val acceptCookies: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val blockPopups: Boolean = true,
    val darkenWebsites: Boolean = false,
    val desktopModeDefault: Boolean = false,
    val restoreSession: Boolean = true,
    val openWhatsAppOnStart: Boolean = false,
    val keepWhatsAppTab: Boolean = true,
    val whatsAppLayout: WhatsAppLayout = WhatsAppLayout.PHONE,
    val whatsAppTextZoom: Int = 100,
    val whatsAppNotifications: Boolean = true,
    val whatsAppKeepAlive: Boolean = false,
    val downloadSubfolder: Boolean = true,
)
