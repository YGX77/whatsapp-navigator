package com.pocketbrowser.ui

import android.app.SearchManager
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pocketbrowser.AppContainer
import com.pocketbrowser.MainActivity
import com.pocketbrowser.browser.TabInfo
import com.pocketbrowser.browser.TabKind
import com.pocketbrowser.core.SearchEngine
import com.pocketbrowser.core.UrlUtils
import com.pocketbrowser.data.db.BookmarkEntity
import com.pocketbrowser.data.db.DownloadEntity
import com.pocketbrowser.data.db.HistoryEntity
import com.pocketbrowser.data.db.ShortcutEntity
import com.pocketbrowser.data.db.SitePermissionEntity
import com.pocketbrowser.data.settings.HomepageMode
import com.pocketbrowser.data.settings.Settings
import com.pocketbrowser.data.settings.ThemeMode
import com.pocketbrowser.data.settings.WhatsAppLayout
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class Screen { BROWSER, TABS, BOOKMARKS, HISTORY, DOWNLOADS, SETTINGS, SITE_SETTINGS }

data class Suggestion(val title: String, val url: String, val kind: Kind) {
    enum class Kind { SEARCH, URL, BOOKMARK, HISTORY }
}

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserViewModel(private val c: AppContainer) : ViewModel() {

    val tabManager = c.tabManager
    val tabs: StateFlow<List<TabInfo>> = tabManager.tabs
    val ready = tabManager.ready
    val events = tabManager.events
    val find = tabManager.find
    val fullscreen = tabManager.fullscreen
    val sitePrompt = c.bridge.prompt
    val unread = c.notifier.unread
    val favicons = c.favicons
    val multiProfile get() = c.profiles.multiProfileSupported

    val activeTab: StateFlow<TabInfo?> = combine(tabs, tabManager.activeId) { list, id ->
        list.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val settings: StateFlow<Settings> =
        c.settingsRepo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    val bookmarks: StateFlow<List<BookmarkEntity>> =
        c.bookmarks.all().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val shortcuts: StateFlow<List<ShortcutEntity>> =
        c.shortcuts.all().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val recent: StateFlow<List<HistoryEntity>> =
        c.history.recentDistinct(6).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val downloads: StateFlow<List<DownloadEntity>> =
        c.db.downloads().all().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sitePermissions: StateFlow<List<SitePermissionEntity>> =
        c.sitePermissions.all().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val historyQuery = MutableStateFlow("")
    val historyItems: StateFlow<List<HistoryEntity>> = historyQuery.flatMapLatest { q ->
        if (q.isBlank()) c.history.recent() else c.history.search(q)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isBookmarked: StateFlow<Boolean> = activeTab.map { t -> t?.takeIf { !it.showingHome }?.url }
        .distinctUntilChanged()
        .flatMapLatest { url -> if (url.isNullOrEmpty()) flowOf(false) else c.bookmarks.isBookmarked(url) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val _screen = MutableStateFlow(Screen.BROWSER)
    val screen: StateFlow<Screen> = _screen.asStateFlow()
    private val _menuOpen = MutableStateFlow(false)
    val menuOpen: StateFlow<Boolean> = _menuOpen.asStateFlow()
    private val _editing = MutableStateFlow(false)
    val editing: StateFlow<Boolean> = _editing.asStateFlow()
    private val _suggestions = MutableStateFlow<List<Suggestion>>(emptyList())
    val suggestions: StateFlow<List<Suggestion>> = _suggestions.asStateFlow()
    private val _tabsPrivate = MutableStateFlow(false)
    val tabsPrivate: StateFlow<Boolean> = _tabsPrivate.asStateFlow()

    /** Intents that arrived before the tab engine was ready, handled in order. */
    private val pendingIntents = ArrayDeque<Intent>()
    private var suggestJob: Job? = null

    // ------------------------------------------------------------------ startup & intents

    fun start(intent: Intent?) {
        if (intent != null) pendingIntents.addLast(intent)
        viewModelScope.launch {
            c.shortcuts.seedIfEmpty()
            tabManager.start(c.settingsRepo.current())
            while (pendingIntents.isNotEmpty()) handleIntent(pendingIntents.removeFirst())
        }
    }

    fun handleIntent(intent: Intent?) {
        if (intent == null) return
        if (!ready.value) {
            pendingIntents.addLast(intent)
            return
        }
        when (intent.action) {
            Intent.ACTION_VIEW -> intent.dataString?.let { url ->
                if (url.startsWith("http://") || url.startsWith("https://")) {
                    _screen.value = Screen.BROWSER
                    if (UrlUtils.isWhatsAppHost(url) && url.startsWith("https://web.whatsapp.com")) tabManager.openWhatsApp()
                    else tabManager.newTab(url)
                }
            }
            Intent.ACTION_WEB_SEARCH -> intent.getStringExtra(SearchManager.QUERY)?.takeIf { it.isNotBlank() }?.let {
                _screen.value = Screen.BROWSER
                tabManager.newTab(UrlUtils.resolveInput(it, settings.value.searchEngine))
            }
            MainActivity.ACTION_OPEN_WHATSAPP -> openWhatsApp()
            MainActivity.ACTION_NEW_TAB -> {
                _screen.value = Screen.BROWSER
                tabManager.newTab()
            }
            MainActivity.ACTION_NEW_PRIVATE_TAB -> {
                _screen.value = Screen.BROWSER
                tabManager.newTab(kind = TabKind.PRIVATE)
            }
        }
    }

    // ------------------------------------------------------------------ navigation

    fun navigate(input: String) {
        val url = UrlUtils.resolveInput(input, settings.value.searchEngine)
        stopEditing()
        _screen.value = Screen.BROWSER
        tabManager.loadInActive(url)
    }

    fun openUrl(url: String, newTab: Boolean = false) {
        _screen.value = Screen.BROWSER
        val active = activeTab.value
        when {
            newTab || active == null -> tabManager.newTab(url, if (active?.isPrivate == true) TabKind.PRIVATE else TabKind.NORMAL)
            active.isWhatsApp -> tabManager.newTab(url)
            else -> tabManager.loadInActive(url)
        }
    }

    fun back(): Boolean {
        when {
            fullscreen.value != null -> tabManager.exitFullscreen()
            _menuOpen.value -> _menuOpen.value = false
            _screen.value == Screen.SITE_SETTINGS -> _screen.value = Screen.SETTINGS
            _screen.value != Screen.BROWSER -> _screen.value = Screen.BROWSER
            _editing.value -> stopEditing()
            find.value.active -> tabManager.closeFind()
            else -> return tabManager.goBack()
        }
        return true
    }

    fun forward() = tabManager.goForward()
    fun reload() = tabManager.reload()
    fun stop() = tabManager.stopLoading()

    fun home() {
        _screen.value = Screen.BROWSER
        val t = activeTab.value ?: return
        if (t.isWhatsApp) {
            // Home leaves WhatsApp running and goes to the most recent browser tab.
            val normal = tabs.value.lastOrNull { it.kind == TabKind.NORMAL }
            if (normal != null) {
                tabManager.select(normal.id)
                tabManager.goHome(normal.id)
            } else tabManager.newTab()
        } else tabManager.goHome(t.id)
    }

    fun canGoBack(t: TabInfo) = tabManager.canGoBack(t)
    fun canGoForward(t: TabInfo) = tabManager.canGoForward(t)

    // ------------------------------------------------------------------ address bar

    fun startEditing() {
        _editing.value = true
        _suggestions.value = emptyList()
    }

    fun stopEditing() {
        _editing.value = false
        _suggestions.value = emptyList()
    }

    fun onQueryChanged(q: String) {
        suggestJob?.cancel()
        val query = q.trim()
        if (query.isEmpty()) {
            _suggestions.value = emptyList()
            return
        }
        suggestJob = viewModelScope.launch {
            delay(80)
            val like = "%$query%"
            val engine = settings.value.searchEngine
            val resolved = UrlUtils.resolveInput(query, engine)
            val first = if (resolved == engine.searchUrl(query)) Suggestion(query, resolved, Suggestion.Kind.SEARCH)
            else Suggestion(query, resolved, Suggestion.Kind.URL)
            val bms = c.db.bookmarks().suggest(like, 4).map { Suggestion(it.title, it.url, Suggestion.Kind.BOOKMARK) }
            val hist = c.db.history().suggest(like, 8).map { Suggestion(it.title, it.url, Suggestion.Kind.HISTORY) }
            val merged = (listOf(first) + bms + hist).distinctBy { it.url }.take(10)
            _suggestions.value = merged
        }
    }

    // ------------------------------------------------------------------ tabs

    fun openTabs() {
        stopEditing()
        tabManager.captureActiveThumbnail()
        _tabsPrivate.value = activeTab.value?.isPrivate == true
        _screen.value = Screen.TABS
    }

    fun setTabsPrivate(private: Boolean) {
        _tabsPrivate.value = private
    }

    fun selectTab(id: String) {
        tabManager.select(id)
        if (tabManager.tab(id)?.isWhatsApp == true) askNotificationPermissionOnce()
        _screen.value = Screen.BROWSER
    }

    fun newTab(private: Boolean = false) {
        _menuOpen.value = false
        tabManager.newTab(kind = if (private) TabKind.PRIVATE else TabKind.NORMAL)
        _screen.value = Screen.BROWSER
    }

    fun openWhatsApp() {
        _menuOpen.value = false
        stopEditing()
        _screen.value = Screen.BROWSER
        tabManager.openWhatsApp()
        askNotificationPermissionOnce()
    }

    private var askedNotifications = false

    /** Unread alerts are on by default; Android 13+ needs the user's OK the first time. */
    private fun askNotificationPermissionOnce() {
        if (askedNotifications || !settings.value.whatsAppNotifications) return
        askedNotifications = true
        viewModelScope.launch { c.bridge.requestNotificationPermission() }
    }

    fun closeTab(id: String) = tabManager.close(id)
    fun closeAllTabs(private: Boolean) = tabManager.closeAll(private)
    fun togglePin(id: String) = tabManager.togglePin(id)
    fun moveTab(fromId: String, toId: String) = tabManager.moveTab(fromId, toId)
    fun reopenClosedTab() = tabManager.reopenClosedTab()

    fun setDesktopMode(enabled: Boolean) {
        activeTab.value?.let { tabManager.setDesktopMode(it.id, enabled) }
    }

    // ------------------------------------------------------------------ menu & screens

    fun setMenuOpen(open: Boolean) {
        _menuOpen.value = open
    }

    fun show(screen: Screen) {
        _menuOpen.value = false
        stopEditing()
        if (screen == Screen.DOWNLOADS) viewModelScope.launch { tabManager.downloads.refreshRunning() }
        _screen.value = screen
    }

    fun openFind() {
        _menuOpen.value = false
        tabManager.openFind()
    }

    fun toggleBookmark() {
        val t = activeTab.value ?: return
        if (t.showingHome || t.url.isEmpty() || t.isPrivate) return
        viewModelScope.launch {
            if (isBookmarked.value) c.bookmarks.remove(t.url) else c.bookmarks.add(t.url, t.title)
        }
    }

    fun deleteBookmark(id: Long) = viewModelScope.launch { c.bookmarks.delete(id) }
    fun updateBookmark(id: Long, title: String, url: String) = viewModelScope.launch { c.bookmarks.update(id, title, url) }

    fun setHistoryQuery(q: String) {
        historyQuery.value = q
    }

    fun deleteHistory(id: Long) = viewModelScope.launch { c.history.delete(id) }

    fun addShortcut(title: String, url: String) = viewModelScope.launch {
        val resolved = UrlUtils.resolveInput(url, settings.value.searchEngine)
        c.shortcuts.add(title.ifBlank { UrlUtils.host(resolved) }, resolved)
    }

    fun deleteShortcut(id: Long) = viewModelScope.launch { c.shortcuts.delete(id) }

    fun deleteDownload(entity: DownloadEntity, deleteFile: Boolean) = viewModelScope.launch {
        if (deleteFile) tabManager.downloads.deleteFile(entity) else c.db.downloads().delete(entity.id)
    }

    fun downloadProgress(systemId: Long) = tabManager.downloads.progress(systemId)

    fun answerSitePrompt(id: Long, allow: Boolean) = c.bridge.answerPrompt(id, allow)

    // ------------------------------------------------------------------ settings

    private fun edit(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    fun setTheme(v: ThemeMode) = edit { c.settingsRepo.setTheme(v) }
    fun setSearchEngine(v: SearchEngine) = edit { c.settingsRepo.setSearchEngine(v) }
    fun setHomepageMode(v: HomepageMode) = edit { c.settingsRepo.setHomepageMode(v) }
    fun setCustomHomepage(v: String) = edit { c.settingsRepo.setCustomHomepage(v.trim()) }
    fun setShowWhatsAppShortcut(v: Boolean) = edit { c.settingsRepo.setShowWhatsAppShortcut(v) }
    fun setShowQuickLinks(v: Boolean) = edit { c.settingsRepo.setShowQuickLinks(v) }
    fun setShowBookmarks(v: Boolean) = edit { c.settingsRepo.setShowBookmarks(v) }
    fun setShowRecent(v: Boolean) = edit { c.settingsRepo.setShowRecent(v) }
    fun setJavascript(v: Boolean) = edit { c.settingsRepo.setJavascript(v) }
    fun setAcceptCookies(v: Boolean) = edit { c.settingsRepo.setAcceptCookies(v) }
    fun setBlockThirdPartyCookies(v: Boolean) = edit { c.settingsRepo.setBlockThirdPartyCookies(v) }
    fun setBlockPopups(v: Boolean) = edit { c.settingsRepo.setBlockPopups(v) }
    fun setDarkenWebsites(v: Boolean) = edit { c.settingsRepo.setDarkenWebsites(v) }
    fun setDesktopModeDefault(v: Boolean) = edit { c.settingsRepo.setDesktopModeDefault(v) }
    fun setRestoreSession(v: Boolean) = edit { c.settingsRepo.setRestoreSession(v) }
    fun setOpenWhatsAppOnStart(v: Boolean) = edit { c.settingsRepo.setOpenWhatsAppOnStart(v) }
    fun setKeepWhatsAppTab(v: Boolean) = edit { c.settingsRepo.setKeepWhatsAppTab(v) }
    fun setWhatsAppLayout(v: WhatsAppLayout) = edit { c.settingsRepo.setWhatsAppLayout(v) }
    fun setWhatsAppTextZoom(v: Int) = edit { c.settingsRepo.setWhatsAppTextZoom(v) }
    fun setDownloadSubfolder(v: Boolean) = edit { c.settingsRepo.setDownloadSubfolder(v) }

    fun setWhatsAppNotifications(v: Boolean) = edit {
        if (v) c.bridge.requestNotificationPermission()
        c.settingsRepo.setWhatsAppNotifications(v)
    }

    fun setWhatsAppKeepAlive(v: Boolean) = edit {
        if (v) c.bridge.requestNotificationPermission()
        c.settingsRepo.setWhatsAppKeepAlive(v)
    }

    fun resetSitePermission(origin: String, type: String) = edit { c.sitePermissions.reset(origin, type) }
    fun toggleSitePermission(e: SitePermissionEntity) = edit {
        c.sitePermissions.reset(e.origin, e.type)
        c.db.sitePermissions().upsert(e.copy(allowed = !e.allowed, updatedAt = System.currentTimeMillis()))
    }

    fun clearBrowsingData(history: Boolean, siteData: Boolean, cache: Boolean, downloads: Boolean, permissions: Boolean) = edit {
        tabManager.clearBrowsingData(history, siteData, cache)
        if (downloads) c.db.downloads().clear()
        if (permissions) c.sitePermissions.clear()
    }

    fun resetWhatsApp() = tabManager.resetWhatsApp()

    fun webViewVersion(): String {
        val pkg = androidx.webkit.WebViewCompat.getCurrentWebViewPackage(c.app)
        return pkg?.let { "${it.packageName} ${it.versionName}" } ?: "Unknown"
    }

    companion object {
        fun factory(c: AppContainer) = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = BrowserViewModel(c) as T
        }
    }
}
