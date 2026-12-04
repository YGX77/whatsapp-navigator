package com.pocketbrowser.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.pocketbrowser.core.SearchEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Persists [Settings] in Jetpack DataStore. */
class SettingsRepository(private val context: Context) {

    private object K {
        val theme = stringPreferencesKey("theme")
        val engine = stringPreferencesKey("search_engine")
        val homepageMode = stringPreferencesKey("homepage_mode")
        val customHomepage = stringPreferencesKey("custom_homepage")
        val showWa = booleanPreferencesKey("home_show_whatsapp")
        val showQuick = booleanPreferencesKey("home_show_quick")
        val showBookmarks = booleanPreferencesKey("home_show_bookmarks")
        val showRecent = booleanPreferencesKey("home_show_recent")
        val js = booleanPreferencesKey("javascript")
        val cookies = booleanPreferencesKey("cookies")
        val block3p = booleanPreferencesKey("block_third_party_cookies")
        val blockPopups = booleanPreferencesKey("block_popups")
        val darken = booleanPreferencesKey("darken_websites")
        val desktopDefault = booleanPreferencesKey("desktop_default")
        val restore = booleanPreferencesKey("restore_session")
        val waOnStart = booleanPreferencesKey("whatsapp_on_start")
        val keepWa = booleanPreferencesKey("whatsapp_keep_tab")
        val waLayout = stringPreferencesKey("whatsapp_layout")
        val waTextZoom = intPreferencesKey("whatsapp_text_zoom")
        val waNotify = booleanPreferencesKey("whatsapp_notifications")
        val waKeepAlive = booleanPreferencesKey("whatsapp_keep_alive")
        val dlSubfolder = booleanPreferencesKey("download_subfolder")
    }

    private inline fun <reified E : Enum<E>> Preferences.enum(key: Preferences.Key<String>, default: E): E =
        this[key]?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

    val settings: Flow<Settings> = context.dataStore.data.map { p ->
        val d = Settings()
        Settings(
            theme = p.enum(K.theme, d.theme),
            searchEngine = p.enum(K.engine, d.searchEngine),
            homepageMode = p.enum(K.homepageMode, d.homepageMode),
            customHomepageUrl = p[K.customHomepage] ?: d.customHomepageUrl,
            showWhatsAppShortcut = p[K.showWa] ?: d.showWhatsAppShortcut,
            showQuickLinks = p[K.showQuick] ?: d.showQuickLinks,
            showBookmarks = p[K.showBookmarks] ?: d.showBookmarks,
            showRecent = p[K.showRecent] ?: d.showRecent,
            javascriptEnabled = p[K.js] ?: d.javascriptEnabled,
            acceptCookies = p[K.cookies] ?: d.acceptCookies,
            blockThirdPartyCookies = p[K.block3p] ?: d.blockThirdPartyCookies,
            blockPopups = p[K.blockPopups] ?: d.blockPopups,
            darkenWebsites = p[K.darken] ?: d.darkenWebsites,
            desktopModeDefault = p[K.desktopDefault] ?: d.desktopModeDefault,
            restoreSession = p[K.restore] ?: d.restoreSession,
            openWhatsAppOnStart = p[K.waOnStart] ?: d.openWhatsAppOnStart,
            keepWhatsAppTab = p[K.keepWa] ?: d.keepWhatsAppTab,
            whatsAppLayout = p.enum(K.waLayout, d.whatsAppLayout),
            whatsAppTextZoom = p[K.waTextZoom] ?: d.whatsAppTextZoom,
            whatsAppNotifications = p[K.waNotify] ?: d.whatsAppNotifications,
            whatsAppKeepAlive = p[K.waKeepAlive] ?: d.whatsAppKeepAlive,
            downloadSubfolder = p[K.dlSubfolder] ?: d.downloadSubfolder,
        )
    }

    suspend fun current(): Settings = settings.first()

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        context.dataStore.edit { it[key] = value }
    }

    suspend fun setTheme(v: ThemeMode) = set(K.theme, v.name)
    suspend fun setSearchEngine(v: SearchEngine) = set(K.engine, v.name)
    suspend fun setHomepageMode(v: HomepageMode) = set(K.homepageMode, v.name)
    suspend fun setCustomHomepage(v: String) = set(K.customHomepage, v)
    suspend fun setShowWhatsAppShortcut(v: Boolean) = set(K.showWa, v)
    suspend fun setShowQuickLinks(v: Boolean) = set(K.showQuick, v)
    suspend fun setShowBookmarks(v: Boolean) = set(K.showBookmarks, v)
    suspend fun setShowRecent(v: Boolean) = set(K.showRecent, v)
    suspend fun setJavascript(v: Boolean) = set(K.js, v)
    suspend fun setAcceptCookies(v: Boolean) = set(K.cookies, v)
    suspend fun setBlockThirdPartyCookies(v: Boolean) = set(K.block3p, v)
    suspend fun setBlockPopups(v: Boolean) = set(K.blockPopups, v)
    suspend fun setDarkenWebsites(v: Boolean) = set(K.darken, v)
    suspend fun setDesktopModeDefault(v: Boolean) = set(K.desktopDefault, v)
    suspend fun setRestoreSession(v: Boolean) = set(K.restore, v)
    suspend fun setOpenWhatsAppOnStart(v: Boolean) = set(K.waOnStart, v)
    suspend fun setKeepWhatsAppTab(v: Boolean) = set(K.keepWa, v)
    suspend fun setWhatsAppLayout(v: WhatsAppLayout) = set(K.waLayout, v.name)
    suspend fun setWhatsAppTextZoom(v: Int) = set(K.waTextZoom, v.coerceIn(70, 160))
    suspend fun setWhatsAppNotifications(v: Boolean) = set(K.waNotify, v)
    suspend fun setWhatsAppKeepAlive(v: Boolean) = set(K.waKeepAlive, v)
    suspend fun setDownloadSubfolder(v: Boolean) = set(K.dlSubfolder, v)
}
