package com.pocketbrowser.browser

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.SystemClock
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.pocketbrowser.core.UrlUtils
import com.pocketbrowser.core.UserAgents
import com.pocketbrowser.data.db.AppDatabase
import com.pocketbrowser.data.db.SessionTabEntity
import com.pocketbrowser.data.repo.HistoryRepository
import com.pocketbrowser.data.repo.SitePermission
import com.pocketbrowser.data.settings.Settings
import com.pocketbrowser.data.settings.WhatsAppLayout
import com.pocketbrowser.web.ActivityBridge
import com.pocketbrowser.web.DownloadController
import com.pocketbrowser.web.FaviconCache
import com.pocketbrowser.web.ProfileManager
import com.pocketbrowser.web.ScaledWebViewContainer
import com.pocketbrowser.web.TabChromeClient
import com.pocketbrowser.web.TabWebViewClient
import com.pocketbrowser.web.WhatsAppKeepAliveService
import com.pocketbrowser.web.WhatsAppNotifier
import com.pocketbrowser.web.WhatsAppPhoneLayout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Owns every tab and its WebView for the lifetime of the process (not of an Activity), so
 * the WhatsApp session survives the Activity being closed and reopened.
 *
 * Memory policy: only the visible tab, the WhatsApp tab and the [MAX_BACKGROUND_LIVE] most
 * recently used other tabs keep a live WebView. Older tabs are suspended: their back/forward
 * state is kept in a Bundle and the WebView is destroyed until the tab is shown again.
 *
 * All public methods run on the main thread.
 */
class TabManager(
    private val app: Application,
    private val scope: CoroutineScope,
    private val db: AppDatabase,
    private val history: HistoryRepository,
    val profiles: ProfileManager,
    val bridge: ActivityBridge,
    val notifier: WhatsAppNotifier,
    private val favicons: FaviconCache,
) {
    /** WebViews are created with this; its base is the current Activity (needed for dialogs, pickers). */
    private val contextWrapper = MutableContextWrapper(app)

    private val _events = MutableSharedFlow<BrowserEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<BrowserEvent> = _events.asSharedFlow()
    private fun emit(e: BrowserEvent) { _events.tryEmit(e) }

    val downloads = DownloadController(app, db, scope, ::emit) { settings.downloadSubfolder }
    private val phoneLayout = WhatsAppPhoneLayout(app)

    private val _tabs = MutableStateFlow<List<TabInfo>>(emptyList())
    val tabs: StateFlow<List<TabInfo>> = _tabs.asStateFlow()
    private val _activeId = MutableStateFlow<String?>(null)
    val activeId: StateFlow<String?> = _activeId.asStateFlow()
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()
    private val _fullscreen = MutableStateFlow<View?>(null)
    val fullscreen: StateFlow<View?> = _fullscreen.asStateFlow()
    private val _find = MutableStateFlow(FindState())
    val find: StateFlow<FindState> = _find.asStateFlow()

    private var fullscreenCallback: WebChromeClient.CustomViewCallback? = null
    private val webViews = HashMap<String, WebView>()
    private val containers = HashMap<String, ScaledWebViewContainer>()
    private val savedStates = HashMap<String, Bundle>()
    private val lastUsed = HashMap<String, Long>()
    private val recentlyClosed = ArrayDeque<ClosedTab>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val thumbDir by lazy { File(app.cacheDir, "thumbs").apply { mkdirs() } }

    var settings = Settings()
        private set
    private var defaultUa: String? = null
    private var appVisible = false

    /** WebView timers are process-wide; tracked here because no WebView may exist to resume them. */
    private var timersPaused = false
    private var sessionJob: Job? = null

    private data class ClosedTab(val url: String, val title: String, val kind: TabKind, val index: Int)

    /** The view the browser UI embeds; holds the active tab's WebView container. */
    val host: FrameLayout by lazy { FrameLayout(contextWrapper) }

    // ------------------------------------------------------------------ activity link

    fun attachActivity(activity: Activity) {
        contextWrapper.baseContext = activity
    }

    fun detachActivity(activity: Activity) {
        if (contextWrapper.baseContext === activity) contextWrapper.baseContext = app
    }

    // ------------------------------------------------------------------ startup / session

    suspend fun start(initial: Settings) {
        if (_ready.value) return
        settings = initial
        notifier.enabled = initial.whatsAppNotifications
        profiles.destroyPrivateProfile()

        val saved = db.session().all()
        val list = saved
            .filter { initial.restoreSession || it.kind == TabKind.WHATSAPP.name }
            .mapNotNull { e ->
                val kind = runCatching { TabKind.valueOf(e.kind) }.getOrNull() ?: return@mapNotNull null
                if (kind == TabKind.PRIVATE) return@mapNotNull null
                if (kind == TabKind.WHATSAPP && !initial.keepWhatsAppTab) return@mapNotNull null
                val home = e.url == UrlUtils.HOME_URL
                TabInfo(
                    id = e.id, kind = kind,
                    url = if (home) "" else e.url,
                    title = e.title,
                    showingHome = home,
                    pinned = e.pinned,
                    desktopMode = e.desktopMode,
                )
            }.toMutableList()

        if (initial.keepWhatsAppTab && list.none { it.isWhatsApp }) list.add(0, newWhatsAppTabInfo())
        if (list.none { it.kind == TabKind.NORMAL }) list.add(newHomeTabInfo())
        _tabs.value = normalizeOrder(list)
        loadThumbnails()

        val selected = saved.firstOrNull { it.selected }?.id?.takeIf { id -> list.any { it.id == id } }
        val target = when {
            initial.openWhatsAppOnStart -> list.firstOrNull { it.isWhatsApp }?.id
            else -> null
        } ?: selected ?: list.first { it.kind == TabKind.NORMAL }.id
        _ready.value = true
        select(target)
        // WhatsApp is the main use case: connect it in the background so unread alerts work
        // even before the user opens the tab.
        val wa = whatsAppTab()
        if (wa != null && initial.whatsAppNotifications && webViews[wa.id] == null) ensureWebView(wa.id)
    }

    private fun loadThumbnails() {
        val ids = _tabs.value.map { it.id }
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                ids.mapNotNull { id ->
                    val f = File(thumbDir, "$id.jpg")
                    if (f.exists()) BitmapFactory.decodeFile(f.path)?.let { id to it } else null
                }
            }
            loaded.forEach { (id, bmp) -> update(id) { if (it.thumbnail == null) it.copy(thumbnail = bmp) else it } }
            // Remove thumbnails of tabs that no longer exist.
            withContext(Dispatchers.IO) {
                thumbDir.listFiles()?.filter { it.nameWithoutExtension !in ids }?.forEach { it.delete() }
            }
        }
    }

    private fun saveSessionSoon() {
        if (!_ready.value) return
        sessionJob?.cancel()
        sessionJob = scope.launch {
            delay(400)
            saveSessionNow()
        }
    }

    suspend fun saveSessionNow() {
        val active = _activeId.value
        val items = _tabs.value.filter { !it.isPrivate }.mapIndexed { i, t ->
            SessionTabEntity(
                id = t.id, position = i,
                url = if (t.showingHome || t.url.isEmpty()) UrlUtils.HOME_URL else t.url,
                title = t.title, kind = t.kind.name, pinned = t.pinned,
                desktopMode = t.desktopMode, selected = t.id == active,
            )
        }
        db.session().replace(items)
    }

    // ------------------------------------------------------------------ queries

    fun tab(id: String?): TabInfo? = id?.let { i -> _tabs.value.firstOrNull { it.id == i } }
    fun activeTab(): TabInfo? = tab(_activeId.value)
    fun whatsAppTab(): TabInfo? = _tabs.value.firstOrNull { it.isWhatsApp }
    fun liveWebViewCount(): Int = webViews.size

    private fun update(id: String, f: (TabInfo) -> TabInfo) {
        _tabs.update { list -> list.map { if (it.id == id) f(it) else it } }
    }

    private fun newId() = UUID.randomUUID().toString()

    private fun newWhatsAppTabInfo() = TabInfo(
        id = newId(), kind = TabKind.WHATSAPP, url = UrlUtils.WHATSAPP_URL,
        title = "WhatsApp", pinned = true, desktopMode = true,
    )

    private fun newHomeTabInfo(kind: TabKind = TabKind.NORMAL) =
        TabInfo(id = newId(), kind = kind, showingHome = true, title = "New tab")

    private fun normalizeOrder(list: List<TabInfo>) = list.sortedBy { if (it.pinned) 0 else 1 }

    // ------------------------------------------------------------------ WebView lifecycle

    private fun cssWidthFor(t: TabInfo): Int = when {
        // Phone layout: screen width once the script shows a single pane, else the 600 px scaled layout.
        t.isWhatsApp && settings.whatsAppLayout == WhatsAppLayout.PHONE ->
            if (whatsAppView == "none") WhatsAppLayout.COMPACT.cssWidth else 0
        t.isWhatsApp -> settings.whatsAppLayout.cssWidth
        t.desktopMode -> DESKTOP_CSS_WIDTH
        else -> 0
    }

    private fun configure(wv: WebView, t: TabInfo) {
        val s = wv.settings
        s.javaScriptEnabled = t.isWhatsApp || settings.javascriptEnabled
        s.domStorageEnabled = true
        s.setSupportZoom(true)
        s.builtInZoomControls = true
        s.displayZoomControls = false
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        s.setSupportMultipleWindows(true)
        s.javaScriptCanOpenWindowsAutomatically = true // popups are then filtered in onCreateWindow
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.mediaPlaybackRequiresUserGesture = !t.isWhatsApp
        s.setGeolocationEnabled(true)
        s.textZoom = if (t.isWhatsApp) settings.whatsAppTextZoom else 100
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(s, true)
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, settings.darkenWebsites && !t.isWhatsApp)
        }
        val ua = defaultUa ?: WebSettings.getDefaultUserAgent(app).also { defaultUa = it }
        UserAgents.apply(s, ua, desktop = t.isWhatsApp || t.desktopMode)

        val cm = profiles.cookieManager(t.kind)
        cm.setAcceptCookie(t.isWhatsApp || settings.acceptCookies)
        cm.setAcceptThirdPartyCookies(wv, !t.isWhatsApp && !settings.blockThirdPartyCookies)
    }

    private fun ensureWebView(id: String, load: Boolean = true): WebView {
        webViews[id]?.let { return it }
        val t = tab(id) ?: error("No tab $id")
        val wv = WebView(contextWrapper)
        profiles.assign(wv, t.kind) // must happen before any other use of the WebView
        configure(wv, t)
        wv.webViewClient = TabWebViewClient(id, this)
        wv.webChromeClient = TabChromeClient(id, this)
        wv.setDownloadListener { url, ua, cd, mime, _ ->
            val tabNow = tab(id) ?: return@setDownloadListener
            downloads.onDownload(wv, profiles.cookieManager(tabNow.kind), tabNow.isWhatsApp, url, ua, cd, mime)
        }
        downloads.installBlobChannel(wv)
        if (t.isWhatsApp) applyPhoneLayout(id, wv)
        wv.setFindListener { ordinal, count, _ ->
            if (_activeId.value == id) _find.update { it.copy(current = if (count == 0) 0 else ordinal + 1, total = count) }
        }
        val container = ScaledWebViewContainer(contextWrapper).apply {
            addView(wv, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            cssWidth = cssWidthFor(t)
        }
        if (timersPaused && appVisible) {
            wv.resumeTimers()
            timersPaused = false
        }
        webViews[id] = wv
        containers[id] = container
        lastUsed[id] = SystemClock.elapsedRealtime()

        if (load) {
            val state = savedStates.remove(id)
            val restored = state != null && wv.restoreState(state) != null
            if (!restored && t.url.isNotEmpty() && !t.showingHome) wv.loadUrl(t.url)
        } else {
            savedStates.remove(id)
        }
        if (t.crashed) update(id) { it.copy(crashed = false) }
        if (t.isWhatsApp) updateKeepAlive()
        enforceLiveLimit()
        return wv
    }

    private fun destroyWebView(id: String, keepState: Boolean) {
        val wv = webViews.remove(id) ?: return
        if (tab(id)?.isWhatsApp == true) whatsAppView = "none"
        if (tab(id)?.whatsAppInner == true) update(id) { it.copy(whatsAppInner = false) }
        val c = containers.remove(id)
        if (keepState) {
            val b = Bundle()
            if (wv.saveState(b) != null) savedStates[id] = b
        } else {
            savedStates.remove(id)
        }
        (c?.parent as? ViewGroup)?.removeView(c)
        c?.removeAllViews()
        wv.stopLoading()
        wv.destroy()
    }

    private fun enforceLiveLimit() {
        val background = webViews.keys.filter { it != _activeId.value && tab(it)?.isWhatsApp != true }
        val excess = background.size - MAX_BACKGROUND_LIVE
        if (excess <= 0) return
        background.sortedBy { lastUsed[it] ?: 0L }.take(excess).forEach { destroyWebView(it, keepState = true) }
    }

    /** Puts the active tab's container (if any) into [host]. */
    private fun attachActive() {
        val c = _activeId.value?.let { containers[it] }
        if (host.childCount == 1 && host.getChildAt(0) === c) return
        host.removeAllViews()
        if (c != null) {
            (c.parent as? ViewGroup)?.removeView(c)
            host.addView(c, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        }
    }

    // ------------------------------------------------------------------ tab operations

    fun select(id: String) {
        val t = tab(id) ?: return
        val prev = _activeId.value
        if (prev != null && prev != id) {
            captureThumbnail(prev)
            if (tab(prev)?.isWhatsApp != true) webViews[prev]?.onPause()
        }
        closeFind()
        _activeId.value = id
        lastUsed[id] = SystemClock.elapsedRealtime()
        if (webViews[id] == null && !t.showingHome && (t.url.isNotEmpty() || savedStates.containsKey(id))) {
            ensureWebView(id)
        }
        webViews[id]?.onResume()
        attachActive()
        if (t.isWhatsApp) notifier.onWhatsAppShown()
        saveSessionSoon()
    }

    /** Opens a new tab. [url] = [UrlUtils.HOME_URL] shows the home page. Returns the tab id. */
    fun newTab(
        url: String = UrlUtils.HOME_URL,
        kind: TabKind = TabKind.NORMAL,
        select: Boolean = true,
        openerId: String? = null,
    ): String? {
        if (kind == TabKind.PRIVATE && !profiles.multiProfileSupported) {
            emit(BrowserEvent.Message("Private tabs need Android System WebView 121 or newer"))
            return null
        }
        if (kind == TabKind.WHATSAPP) return openWhatsApp()
        val home = url == UrlUtils.HOME_URL
        val t = TabInfo(
            id = newId(), kind = kind,
            url = if (home) "" else url,
            title = if (home) "New tab" else "",
            showingHome = home,
            openerId = openerId,
            desktopMode = settings.desktopModeDefault,
        )
        insertTab(t, after = openerId)
        if (select) select(t.id)
        saveSessionSoon()
        return t.id
    }

    private fun insertTab(t: TabInfo, after: String?) {
        _tabs.update { list ->
            val idx = after?.let { a -> list.indexOfFirst { it.id == a } } ?: -1
            val out = list.toMutableList()
            if (idx >= 0) out.add(idx + 1, t) else out.add(t)
            normalizeOrder(out)
        }
    }

    fun openWhatsApp(): String {
        val existing = whatsAppTab()
        if (existing != null) {
            select(existing.id)
            return existing.id
        }
        val t = newWhatsAppTabInfo()
        _tabs.update { normalizeOrder(listOf(t) + it) }
        select(t.id)
        return t.id
    }

    fun close(id: String, force: Boolean = false) {
        val t = tab(id) ?: return
        if (t.isWhatsApp && t.pinned && !force) {
            emit(BrowserEvent.Message("WhatsApp is pinned. Unpin it to close."))
            return
        }
        val list = _tabs.value
        val index = list.indexOfFirst { it.id == id }
        if (!t.isPrivate && (t.url.isNotEmpty() || t.showingHome)) {
            recentlyClosed.addLast(ClosedTab(if (t.showingHome) UrlUtils.HOME_URL else t.url, t.title, t.kind, index))
            while (recentlyClosed.size > 10) recentlyClosed.removeFirst()
        }
        destroyWebView(id, keepState = false)
        lastUsed.remove(id)
        File(thumbDir, "$id.jpg").delete()
        _tabs.value = list.filterNot { it.id == id }

        if (_activeId.value == id) {
            val remaining = _tabs.value
            val opener = t.openerId?.let { tab(it) }
            val sameGroup = remaining.filter { it.isPrivate == t.isPrivate && !it.isWhatsApp }
            val next = opener
                ?: sameGroup.getOrNull((index - 1).coerceAtLeast(0).coerceAtMost(sameGroup.lastIndex))
                ?: remaining.lastOrNull { it.kind == TabKind.NORMAL }
            _activeId.value = null
            if (next != null) select(next.id) else newTab()
        }
        if (t.isPrivate && _tabs.value.none { it.isPrivate }) profiles.destroyPrivateProfile()
        if (t.isWhatsApp) updateKeepAlive()
        if (!t.isPrivate) emit(BrowserEvent.TabClosed(t.title.ifBlank { UrlUtils.host(t.url).ifBlank { "Tab" } }))
        saveSessionSoon()
    }

    fun reopenClosedTab() {
        val c = recentlyClosed.removeLastOrNull() ?: return
        if (c.kind == TabKind.WHATSAPP) {
            openWhatsApp()
            return
        }
        val id = newTab(c.url, c.kind, select = true) ?: return
        _tabs.update { list ->
            val t = list.first { it.id == id }
            val rest = list.filterNot { it.id == id }.toMutableList()
            rest.add(c.index.coerceIn(0, rest.size), t)
            normalizeOrder(rest)
        }
        saveSessionSoon()
    }

    fun closeAll(private: Boolean) {
        _tabs.value.filter { it.isPrivate == private && !it.pinned }.forEach { close(it.id, force = true) }
    }

    /** window.close() from a page: only honoured for tabs a page opened. */
    fun closeFromPage(id: String) {
        if (tab(id)?.openerId != null) close(id, force = true)
    }

    fun moveTab(fromId: String, toId: String) {
        _tabs.update { list ->
            val from = list.firstOrNull { it.id == fromId } ?: return@update list
            val to = list.firstOrNull { it.id == toId } ?: return@update list
            if (from.pinned != to.pinned) return@update list
            val out = list.toMutableList()
            out.remove(from)
            out.add(out.indexOf(to).let { if (list.indexOf(from) < list.indexOf(to)) it + 1 else it }, from)
            out
        }
        saveSessionSoon()
    }

    fun togglePin(id: String) {
        update(id) { it.copy(pinned = !it.pinned) }
        _tabs.update { normalizeOrder(it) }
        saveSessionSoon()
    }

    fun setDesktopMode(id: String, enabled: Boolean) {
        val t = tab(id) ?: return
        if (t.isWhatsApp) return
        update(id) { it.copy(desktopMode = enabled) }
        val wv = webViews[id] ?: return
        val nt = tab(id)!!
        configure(wv, nt)
        containers[id]?.cssWidth = cssWidthFor(nt)
        if (nt.url.isNotEmpty() && !nt.showingHome) wv.reload()
        saveSessionSoon()
    }

    // ------------------------------------------------------------------ navigation

    fun loadInActive(url: String) {
        _activeId.value?.let { loadInTab(it, url) }
    }

    fun loadInTab(id: String, url: String) {
        val t = tab(id) ?: return
        if (url == UrlUtils.HOME_URL) {
            update(id) { it.copy(showingHome = true) }
            return
        }
        if (t.isWhatsApp && !UrlUtils.isWhatsAppHost(url)) {
            newTab(url, TabKind.NORMAL, openerId = id)
            return
        }
        val fromBlankHome = t.showingHome && webViews[id] == null && t.url.isEmpty() && !savedStates.containsKey(id)
        update(id) {
            it.copy(
                showingHome = false, url = url, homeBelow = it.homeBelow || fromBlankHome,
                crashed = false, sslError = false, loading = true, progress = 5,
            )
        }
        val wv = ensureWebView(id, load = false)
        if (_activeId.value == id) attachActive()
        wv.loadUrl(url)
        saveSessionSoon()
    }

    /** Home button for a normal/private tab: built-in home page or the custom home URL. */
    fun goHome(id: String) {
        val custom = settings.customHomepageUrl
        if (settings.homepageMode == com.pocketbrowser.data.settings.HomepageMode.CUSTOM_URL &&
            (custom.startsWith("https://") || custom.startsWith("http://"))
        ) {
            loadInTab(id, custom)
        } else {
            captureThumbnail(id)
            update(id) { it.copy(showingHome = true, homeBelow = it.homeBelow || it.url.isNotEmpty()) }
            saveSessionSoon()
        }
    }

    fun canGoBack(t: TabInfo): Boolean =
        (t.whatsAppInner && !t.showingHome) || t.canGoBack || (t.showingHome && t.url.isNotEmpty() && webViews.containsKey(t.id)) ||
            (!t.showingHome && t.homeBelow) || (t.openerId != null && tab(t.openerId) != null)

    fun canGoForward(t: TabInfo): Boolean =
        (t.showingHome && t.url.isNotEmpty() && webViews.containsKey(t.id)) || (!t.showingHome && t.canGoForward)

    /** Returns false when there is nothing to go back to (the caller then leaves the app). */
    fun goBack(): Boolean {
        val id = _activeId.value ?: return false
        val t = tab(id) ?: return false
        val wv = webViews[id]
        if (t.isWhatsApp && !t.showingHome && t.whatsAppInner && wv != null) {
            whatsAppBack(id)
            return true
        }
        if (t.showingHome) {
            if (wv != null && t.url.isNotEmpty()) {
                update(id) { it.copy(showingHome = false) }
                attachActive()
                return true
            }
        } else {
            if (wv != null && wv.canGoBack()) {
                wv.goBack()
                return true
            }
            if (t.homeBelow) {
                captureThumbnail(id)
                update(id) { it.copy(showingHome = true) }
                return true
            }
        }
        if (t.openerId != null && tab(t.openerId) != null) {
            close(id, force = true)
            return true
        }
        return false
    }

    fun goForward() {
        val id = _activeId.value ?: return
        val t = tab(id) ?: return
        val wv = webViews[id]
        if (t.showingHome) {
            if (wv != null && t.url.isNotEmpty()) update(id) { it.copy(showingHome = false) }
            return
        }
        if (wv?.canGoForward() == true) wv.goForward()
    }

    fun reload() {
        val id = _activeId.value ?: return
        val t = tab(id) ?: return
        if (t.crashed || webViews[id] == null) {
            if (t.url.isNotEmpty()) {
                update(id) { it.copy(crashed = false) }
                ensureWebView(id)
                attachActive()
            }
            return
        }
        update(id) { it.copy(sslError = false) }
        webViews[id]?.reload()
    }

    fun stopLoading() {
        _activeId.value?.let { webViews[it]?.stopLoading() }
    }

    // ------------------------------------------------------------------ find in page

    fun openFind() {
        _find.value = FindState(active = true)
    }

    fun find(query: String) {
        _find.update { it.copy(query = query, current = 0, total = 0) }
        val wv = _activeId.value?.let { webViews[it] } ?: return
        if (query.isEmpty()) wv.clearMatches() else wv.findAllAsync(query)
    }

    fun findNext(forward: Boolean) {
        _activeId.value?.let { webViews[it]?.findNext(forward) }
    }

    fun closeFind() {
        if (!_find.value.active) return
        _activeId.value?.let { webViews[it]?.clearMatches() }
        _find.value = FindState()
    }

    // ------------------------------------------------------------------ fullscreen video

    fun enterFullscreen(view: View, callback: WebChromeClient.CustomViewCallback) {
        if (_fullscreen.value != null) {
            callback.onCustomViewHidden()
            return
        }
        fullscreenCallback = callback
        _fullscreen.value = view
    }

    fun exitFullscreen() {
        val cb = fullscreenCallback
        fullscreenCallback = null
        _fullscreen.value = null
        cb?.onCustomViewHidden()
    }

    // ------------------------------------------------------------------ client callbacks

    fun shouldOverride(id: String, uri: Uri, mainFrame: Boolean, gesture: Boolean, redirect: Boolean): Boolean {
        val t = tab(id) ?: return false
        return when (uri.scheme?.lowercase()) {
            "http", "https" -> {
                if (t.isWhatsApp && mainFrame && !UrlUtils.isWhatsAppHost(uri.toString())) {
                    // Keep the WhatsApp profile for WhatsApp only; other sites open as normal tabs.
                    newTab(uri.toString(), TabKind.NORMAL, openerId = id)
                    true
                } else false
            }
            "about", "data", "blob", "javascript", null -> false
            "intent" -> {
                if (mainFrame && (gesture || redirect)) handleIntentScheme(id, uri)
                true
            }
            else -> {
                // tel:, mailto:, whatsapp:, market:, geo:, … go to other apps, only on user action.
                if (mainFrame && (gesture || redirect)) {
                    val intent = Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
                    if (!bridge.startExternal(intent)) emit(BrowserEvent.Message("No app can open this link"))
                }
                true
            }
        }
    }

    private fun handleIntentScheme(id: String, uri: Uri) {
        val intent = try {
            Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
        } catch (_: Exception) {
            return
        }
        // Never let a web page target a specific (possibly non-exported) component.
        intent.addCategory(Intent.CATEGORY_BROWSABLE)
        intent.component = null
        intent.selector = null
        if (bridge.startExternal(intent)) return
        val fallback = intent.getStringExtra("browser_fallback_url")
        if (fallback != null && (fallback.startsWith("https://") || fallback.startsWith("http://"))) {
            mainHandler.post { loadInTab(id, fallback) }
        } else {
            emit(BrowserEvent.Message("No app can open this link"))
        }
    }

    fun onPageStarted(id: String, url: String, favicon: Bitmap?) {
        if (tab(id)?.isWhatsApp == true && whatsAppView != "none") setWhatsAppView(id, "none")
        update(id) {
            it.copy(
                url = url.ifEmpty { it.url }, loading = true, sslError = false, whatsAppInner = false,
                progress = it.progress.coerceAtMost(10), favicon = favicon ?: it.favicon,
            )
        }
    }

    fun onPageFinished(id: String, url: String) {
        val wv = webViews[id] ?: return
        val title = wv.title.orEmpty()
        update(id) {
            it.copy(
                url = url.ifEmpty { it.url }, loading = false, progress = 100,
                canGoBack = wv.canGoBack(), canGoForward = wv.canGoForward(),
                title = if (title.isNotBlank() && !title.startsWith("http")) title else it.title,
            )
        }
        val t = tab(id) ?: return
        if (t.kind == TabKind.NORMAL && (url.startsWith("https://") || url.startsWith("http://"))) {
            scope.launch { history.record(url, t.title) }
        }
        saveSessionSoon()
    }

    fun onHistoryUpdated(id: String, url: String) {
        val wv = webViews[id] ?: return
        update(id) { it.copy(url = url.ifEmpty { it.url }, canGoBack = wv.canGoBack(), canGoForward = wv.canGoForward()) }
    }

    fun onProgress(id: String, p: Int) {
        update(id) { it.copy(progress = p, loading = p < 100) }
    }

    fun onTitle(id: String, title: String) {
        val t = tab(id) ?: return
        update(id) { it.copy(title = title) }
        when (t.kind) {
            TabKind.NORMAL -> if (title.isNotBlank()) scope.launch { history.updateTitle(t.url, title) }
            TabKind.WHATSAPP -> notifier.onTitle(title, whatsAppVisible = appVisible && _activeId.value == id)
            TabKind.PRIVATE -> Unit
        }
    }

    fun onIcon(id: String, icon: Bitmap) {
        val t = tab(id) ?: return
        update(id) { it.copy(favicon = icon) }
        if (!t.isPrivate) {
            val host = UrlUtils.host(t.url)
            scope.launch(Dispatchers.IO) { favicons.put(host, icon) }
        }
    }

    fun onSslError(id: String, url: String?) {
        update(id) { it.copy(sslError = true, loading = false) }
        emit(BrowserEvent.InsecureConnection(UrlUtils.host(url)))
    }

    /** The renderer crashed or was killed by the system to free memory. */
    fun onRendererGone(id: String) {
        val wv = webViews.remove(id)
        val c = containers.remove(id)
        (c?.parent as? ViewGroup)?.removeView(c)
        c?.removeAllViews()
        wv?.destroy()
        update(id) { it.copy(crashed = true, loading = false) }
    }

    fun onCreateWindow(parentId: String, isUserGesture: Boolean, resultMsg: Message): Boolean {
        val parent = tab(parentId) ?: return false
        if (settings.blockPopups && !isUserGesture) {
            emit(BrowserEvent.PopupBlocked)
            return false
        }
        val transport = resultMsg.obj as? WebView.WebViewTransport ?: return false

        if (parent.isWhatsApp) {
            // Links clicked inside WhatsApp: capture the target URL with a throwaway WebView in
            // the WhatsApp profile, then open it as a normal tab so other sites never share
            // WhatsApp's storage.
            val temp = WebView(contextWrapper)
            profiles.assign(temp, TabKind.WHATSAPP)
            temp.webViewClient = object : WebViewClient() {
                private var taken = false
                private fun take(v: WebView, url: String?) {
                    if (taken || url.isNullOrEmpty() || url == "about:blank") return
                    taken = true
                    v.stopLoading()
                    val uri = Uri.parse(url)
                    if (uri.scheme == "http" || uri.scheme == "https") newTab(url, TabKind.NORMAL, openerId = parentId)
                    else shouldOverride(parentId, uri, mainFrame = true, gesture = true, redirect = false)
                    mainHandler.post { v.destroy() }
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    take(view, request.url.toString())
                    return true
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: Bitmap?) = take(view, url)
            }
            transport.webView = temp
            resultMsg.sendToTarget()
            return true
        }

        val t = TabInfo(
            id = newId(),
            kind = if (parent.isPrivate) TabKind.PRIVATE else TabKind.NORMAL,
            openerId = parentId,
            desktopMode = parent.desktopMode,
            loading = true,
        )
        insertTab(t, after = parentId)
        val wv = ensureWebView(t.id, load = false)
        transport.webView = wv
        resultMsg.sendToTarget()
        select(t.id)
        return true
    }

    fun requestSitePermission(id: String, origin: String, types: List<SitePermission>, callback: (Boolean) -> Unit) {
        val remember = tab(id)?.isPrivate != true
        scope.launch { callback(bridge.requestSitePermissions(origin, types, remember)) }
    }

    fun cancelSitePermission(origin: String) = bridge.cancelPrompt(origin)

    fun showFileChooser(callback: ValueCallback<Array<Uri>>, params: WebChromeClient.FileChooserParams): Boolean {
        val intent = try {
            params.createIntent()
        } catch (_: Exception) {
            null
        }
        if (intent == null) {
            callback.onReceiveValue(null)
            return true
        }
        if (params.mode == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE) {
            intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        val launched = bridge.launchFileChooser(Intent.createChooser(intent, "Choose a file")) { code, data ->
            val uris = if (code == Activity.RESULT_OK && data != null) {
                data.clipData?.let { clip -> Array(clip.itemCount) { clip.getItemAt(it).uri } }
                    ?: WebChromeClient.FileChooserParams.parseResult(code, data)
            } else null
            callback.onReceiveValue(uris)
        }
        if (!launched) callback.onReceiveValue(null)
        return true
    }

    // ------------------------------------------------------------------ thumbnails

    fun captureActiveThumbnail() {
        _activeId.value?.let { captureThumbnail(it) }
    }

    private fun captureThumbnail(id: String) {
        val t = tab(id) ?: return
        if (t.showingHome || t.crashed) return
        val c = containers[id] ?: return
        if (!c.isAttachedToWindow || c.width <= 0 || c.height <= 0) return
        val scale = THUMB_WIDTH / c.width.toFloat()
        val h = (c.height * scale).toInt().coerceAtLeast(1)
        val bmp = try {
            Bitmap.createBitmap(THUMB_WIDTH, h, Bitmap.Config.ARGB_8888)
        } catch (_: OutOfMemoryError) {
            return
        }
        try {
            val canvas = Canvas(bmp)
            canvas.scale(scale, scale)
            c.draw(canvas)
        } catch (_: Exception) {
            return
        }
        update(id) { it.copy(thumbnail = bmp) }
        if (!t.isPrivate) {
            scope.launch(Dispatchers.IO) {
                try {
                    File(thumbDir, "$id.jpg").outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 70, it) }
                } catch (_: Exception) {
                }
            }
        }
    }

    // ------------------------------------------------------------------ app state

    fun onAppVisible(visible: Boolean) {
        appVisible = visible
        val any = webViews.values.firstOrNull()
        if (visible) {
            if (any != null) {
                any.resumeTimers()
                timersPaused = false
            }
            _activeId.value?.let { webViews[it]?.onResume() }
            if (activeTab()?.isWhatsApp == true) notifier.onWhatsAppShown()
            updateKeepAlive()
        } else {
            captureActiveThumbnail()
            saveSessionSoon()
            profiles.flushCookies()
            webViews.forEach { (id, wv) -> if (tab(id)?.isWhatsApp != true) wv.onPause() }
            val whatsAppLive = whatsAppTab()?.let { webViews.containsKey(it.id) } == true
            val keepRunning = whatsAppLive && (settings.whatsAppNotifications || settings.whatsAppKeepAlive)
            // pauseTimers() is process-wide: it would also freeze WhatsApp.
            if (!keepRunning && any != null) {
                any.pauseTimers()
                timersPaused = true
            }
        }
    }

    fun trimMemory(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND || level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            webViews.keys.filter { it != _activeId.value && tab(it)?.isWhatsApp != true }
                .forEach { destroyWebView(it, keepState = true) }
        }
    }

    fun applySettings(new: Settings) {
        val old = settings
        settings = new
        notifier.enabled = new.whatsAppNotifications
        if (!_ready.value) return
        webViews.forEach { (id, wv) ->
            val t = tab(id) ?: return@forEach
            configure(wv, t)
            containers[id]?.cssWidth = cssWidthFor(t)
        }
        if (new.whatsAppLayout != old.whatsAppLayout) {
            whatsAppTab()?.let { wa ->
                val wv = webViews[wa.id] ?: return@let
                val was = phoneLayout.isEnabled(wv)
                applyPhoneLayout(wa.id, wv)
                if (was != phoneLayout.isEnabled(wv)) {
                    setWhatsAppView(wa.id, "none")
                    wv.reload()
                }
            }
        }
        if (new.keepWhatsAppTab && !old.keepWhatsAppTab && whatsAppTab() == null) {
            _tabs.update { normalizeOrder(listOf(newWhatsAppTabInfo()) + it) }
            saveSessionSoon()
        }
        updateKeepAlive()
    }

    // ------------------------------------------------------------------ WhatsApp phone layout

    /**
     * What the phone layout last reported: "list", "panel" (a panel over the list, such as
     * Archived), "chat", "drawer" (a panel over the chat, such as contact info or the media
     * preview) or "none" (login, loading, or layout not recognised).
     */
    private var whatsAppView = "none"

    private fun applyPhoneLayout(id: String, wv: WebView) {
        phoneLayout.setEnabled(
            wv,
            enabled = settings.whatsAppLayout == WhatsAppLayout.PHONE,
            onView = { v -> setWhatsAppView(id, v) },
            onBack = { whatsAppBack(id) },
        )
    }

    private fun setWhatsAppView(id: String, v: String) {
        whatsAppView = v
        update(id) { it.copy(whatsAppInner = v == "chat" || v == "drawer" || v == "panel") }
        tab(id)?.let { t -> containers[id]?.cssWidth = cssWidthFor(t) }
    }

    /**
     * Leaves the open WhatsApp chat or side panel by sending a real Escape key, which
     * WhatsApp Web handles itself. If WhatsApp keeps the chat open, the script shows the
     * chat list anyway.
     */
    private fun whatsAppBack(id: String) {
        val wv = webViews[id] ?: return
        val from = JSONObject.quote(whatsAppView)
        wv.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ESCAPE))
        wv.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ESCAPE))
        mainHandler.postDelayed({
            webViews[id]?.evaluateJavascript("window.__pocketPhone && window.__pocketPhone.afterBack($from)", null)
        }, 350)
    }

    private fun updateKeepAlive() {
        val wa = whatsAppTab()
        val live = wa != null && webViews.containsKey(wa.id)
        if (settings.whatsAppKeepAlive && live) {
            if (appVisible) WhatsAppKeepAliveService.start(app)
        } else {
            WhatsAppKeepAliveService.stop(app)
        }
    }

    // ------------------------------------------------------------------ data clearing

    private fun clearCache(kind: TabKind) {
        val existing = webViews.entries.firstOrNull { tab(it.key)?.kind == kind }?.value
        val wv = existing ?: WebView(contextWrapper).also { profiles.assign(it, kind) }
        wv.clearCache(true)
        if (existing == null) wv.destroy()
    }

    /** Clears normal-browsing data. The WhatsApp profile is untouched. */
    suspend fun clearBrowsingData(history: Boolean, siteData: Boolean, cache: Boolean) {
        if (history) {
            this.history.clear()
            withContext(Dispatchers.IO) { favicons.clear() }
        }
        if (siteData) profiles.clearSiteData(TabKind.NORMAL)
        if (cache) clearCache(TabKind.NORMAL)
    }

    /** Signs out of WhatsApp Web on this device by wiping the WhatsApp profile, then reloads it. */
    fun resetWhatsApp() {
        val wa = whatsAppTab()
        wa?.let { destroyWebView(it.id, keepState = false) }
        clearCache(TabKind.WHATSAPP)
        profiles.clearSiteData(TabKind.WHATSAPP) {
            mainHandler.post {
                val t = whatsAppTab() ?: return@post
                update(t.id) { it.copy(url = UrlUtils.WHATSAPP_URL, title = "WhatsApp") }
                if (_activeId.value == t.id) {
                    ensureWebView(t.id)
                    attachActive()
                }
            }
        }
        updateKeepAlive()
    }

    companion object {
        /** Live WebViews kept besides the visible tab and WhatsApp. */
        const val MAX_BACKGROUND_LIVE = 2
        /** Layout width used for "Desktop site", like Chrome's desktop viewport. */
        const val DESKTOP_CSS_WIDTH = 980
        private const val THUMB_WIDTH = 360
    }
}
