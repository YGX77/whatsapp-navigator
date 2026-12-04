package com.pocketbrowser.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.pocketbrowser.browser.BrowserEvent
import com.pocketbrowser.core.UrlUtils
import com.pocketbrowser.data.repo.SitePermission
import com.pocketbrowser.ui.browser.AddressEditBar
import com.pocketbrowser.ui.browser.BottomBar
import com.pocketbrowser.ui.browser.CrashedPanel
import com.pocketbrowser.ui.browser.FindBar
import com.pocketbrowser.ui.browser.HomePage
import com.pocketbrowser.ui.browser.InsecurePanel
import com.pocketbrowser.ui.browser.MenuSheet
import com.pocketbrowser.ui.browser.ProgressLine
import com.pocketbrowser.ui.browser.SuggestionList
import com.pocketbrowser.ui.browser.TopBar
import com.pocketbrowser.ui.screens.BookmarksScreen
import com.pocketbrowser.ui.screens.ClearDataDialog
import com.pocketbrowser.ui.screens.DownloadsScreen
import com.pocketbrowser.ui.screens.HistoryScreen
import com.pocketbrowser.ui.screens.SettingsScreen
import com.pocketbrowser.ui.screens.SiteSettingsScreen
import com.pocketbrowser.ui.tabs.TabSwitcher


@Composable
fun PocketRoot(vm: BrowserViewModel, onExit: () -> Unit) {
    val ready by vm.ready.collectAsStateWithLifecycle()
    val tabs by vm.tabs.collectAsStateWithLifecycle()
    val active by vm.activeTab.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val screen by vm.screen.collectAsStateWithLifecycle()
    val menuOpen by vm.menuOpen.collectAsStateWithLifecycle()
    val editing by vm.editing.collectAsStateWithLifecycle()
    val suggestions by vm.suggestions.collectAsStateWithLifecycle()
    val unread by vm.unread.collectAsStateWithLifecycle()
    val find by vm.find.collectAsStateWithLifecycle()
    val fullscreen by vm.fullscreen.collectAsStateWithLifecycle()
    val prompt by vm.sitePrompt.collectAsStateWithLifecycle()
    val bookmarked by vm.isBookmarked.collectAsStateWithLifecycle()
    val shortcuts by vm.shortcuts.collectAsStateWithLifecycle()
    val bookmarks by vm.bookmarks.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val tabsPrivate by vm.tabsPrivate.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    var clearDialog by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf(TextFieldValue()) }

    LaunchedEffect(Unit) {
        vm.events.collect { e ->
            when (e) {
                is BrowserEvent.Message -> snackbar.showSnackbar(e.text)
                BrowserEvent.PopupBlocked -> snackbar.showSnackbar("Pop-up blocked")
                is BrowserEvent.TabClosed -> {
                    val r = snackbar.showSnackbar("Closed ${e.title}", actionLabel = "Undo", duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) vm.reopenClosedTab()
                }
                is BrowserEvent.DownloadStarted -> snackbar.showSnackbar("Downloading ${e.fileName}…")
                is BrowserEvent.DownloadFinished -> {
                    val r = snackbar.showSnackbar("Downloaded ${e.fileName}", actionLabel = "Open", duration = SnackbarDuration.Long)
                    if (r == SnackbarResult.ActionPerformed) {
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW).setDataAndType(e.uri, e.mime)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            )
                        } catch (_: ActivityNotFoundException) {
                            snackbar.showSnackbar("No app can open this file")
                        }
                    }
                }
                is BrowserEvent.DownloadFailed -> snackbar.showSnackbar("${e.fileName}: ${e.reason}")
                is BrowserEvent.InsecureConnection -> Unit // shown as a full panel
            }
        }
    }

    BackHandler(enabled = true) {
        if (!vm.back()) onExit()
    }

    // Block screenshots and recents previews while a private tab is visible.
    val secure = active?.isPrivate == true || (screen == Screen.TABS && tabsPrivate)
    DisposableEffect(secure) {
        val window = (context as? Activity)?.window
        if (secure) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        if (!ready) return@Box

        // ------------------------------------------------------------------ browser
        Column(Modifier.fillMaxSize().imePadding()) {
            when {
                find.active -> FindBar(find, vm.tabManager::find, vm.tabManager::findNext, vm.tabManager::closeFind)
                editing -> AddressEditBar(
                    tab = active,
                    value = address,
                    onValueChange = {
                        address = it
                        vm.onQueryChanged(it.text)
                    },
                    onSubmit = vm::navigate,
                    onCancel = vm::stopEditing,
                )
                active?.showingHome != false -> Unit // the home page has its own header and search
                else -> TopBar(
                    tab = active,
                    unread = unread,
                    bookmarked = bookmarked,
                    onAddressClick = {
                        val t = active
                        val text = if (t == null || t.showingHome) "" else t.url
                        address = TextFieldValue(text, TextRange(0, text.length))
                        vm.startEditing()
                    },
                    onReload = vm::reload,
                    onStop = vm::stop,
                    onToggleBookmark = vm::toggleBookmark,
                    onMenu = { vm.setMenuOpen(true) },
                )
            }
            ProgressLine(active)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = {
                        val host = vm.tabManager.host
                        (host.parent as? ViewGroup)?.removeView(host)
                        host
                    },
                    modifier = Modifier.fillMaxSize(),
                )
                val t = active
                when {
                    t == null -> Unit
                    t.showingHome -> HomePage(
                        private = t.isPrivate,
                        settings = settings,
                        unread = unread,
                        shortcuts = shortcuts,
                        bookmarks = bookmarks,
                        recent = recent,
                        favicons = vm.favicons,
                        onSearchClick = {
                            address = TextFieldValue("")
                            vm.startEditing()
                        },
                        onVoiceQuery = vm::navigate,
                        onOpen = { vm.openUrl(it) },
                        onWhatsApp = vm::openWhatsApp,
                        onAddShortcut = { title, url -> vm.addShortcut(title, url) },
                        onDeleteShortcut = { vm.deleteShortcut(it) },
                        onShowBookmarks = { vm.show(Screen.BOOKMARKS) },
                        onShowHistory = { vm.show(Screen.HISTORY) },
                        onPrivateTab = { vm.newTab(private = true) },
                        onMenu = { vm.setMenuOpen(true) },
                        onPrivacySettings = { vm.show(Screen.SETTINGS) },
                    )
                    t.crashed -> CrashedPanel(onReload = vm::reload)
                    t.sslError && !t.loading -> InsecurePanel(
                        host = UrlUtils.host(t.url),
                        onBack = { if (!vm.back()) vm.home() },
                        onRetry = vm::reload,
                    )
                }
                if (editing) {
                    val list = if (address.text.isBlank()) {
                        recent.map { Suggestion(it.title, it.url, Suggestion.Kind.HISTORY) }
                    } else suggestions
                    SuggestionList(
                        suggestions = list,
                        onPick = { vm.openUrl(it.url).also { vm.stopEditing() } },
                        onFill = {
                            address = TextFieldValue(it.url, TextRange(it.url.length))
                            vm.onQueryChanged(it.url)
                        },
                    )
                }
            }
            if (!WindowInsets.isImeVisible) {
                val t = active
                BottomBar(
                    tab = t,
                    canBack = t != null && vm.canGoBack(t),
                    canForward = t != null && vm.canGoForward(t),
                    tabCount = tabs.count { it.isPrivate == (t?.isPrivate == true) },
                    onBack = { vm.back() },
                    onForward = vm::forward,
                    onHome = vm::home,
                    onBookmarks = { vm.show(Screen.BOOKMARKS) },
                    onDownloads = { vm.show(Screen.DOWNLOADS) },
                    onTabs = vm::openTabs,
                    onMenu = { vm.setMenuOpen(true) },
                )
            }
        }

        // ------------------------------------------------------------------ full-screen pages
        var lastScreen by remember { mutableStateOf(Screen.TABS) }
        if (screen != Screen.BROWSER) lastScreen = screen
        AnimatedVisibility(
            visible = screen != Screen.BROWSER,
            enter = fadeIn(tween(160)) + slideInVertically(tween(200)) { it / 16 },
            exit = fadeOut(tween(120)),
        ) {
            when (lastScreen) {
                Screen.TABS -> TabSwitcher(
                    tabs = tabs,
                    activeId = active?.id,
                    showPrivate = tabsPrivate,
                    privateAvailable = vm.multiProfile,
                    unread = unread,
                    favicons = vm.favicons,
                    onShowPrivate = vm::setTabsPrivate,
                    onSelect = vm::selectTab,
                    onClose = vm::closeTab,
                    onTogglePin = vm::togglePin,
                    onMove = vm::moveTab,
                    onNewTab = { vm.newTab(it) },
                    onCloseAll = vm::closeAllTabs,
                    onBack = { vm.show(Screen.BROWSER) },
                )
                Screen.BOOKMARKS -> BookmarksScreen(
                    bookmarks = bookmarks,
                    favicons = vm.favicons,
                    onOpen = { vm.openUrl(it) },
                    onOpenInNewTab = { vm.openUrl(it, newTab = true) },
                    onDelete = { vm.deleteBookmark(it) },
                    onUpdate = { id, title, url -> vm.updateBookmark(id, title, url) },
                    onBack = { vm.show(Screen.BROWSER) },
                )
                Screen.HISTORY -> {
                    val items by vm.historyItems.collectAsStateWithLifecycle()
                    HistoryScreen(
                        items = items,
                        favicons = vm.favicons,
                        onQuery = vm::setHistoryQuery,
                        onOpen = { vm.openUrl(it) },
                        onDelete = { vm.deleteHistory(it) },
                        onClearData = { clearDialog = true },
                        onBack = { vm.show(Screen.BROWSER) },
                    )
                }
                Screen.DOWNLOADS -> {
                    val items by vm.downloads.collectAsStateWithLifecycle()
                    DownloadsScreen(
                        downloads = items,
                        progress = vm::downloadProgress,
                        onDelete = { d, file -> vm.deleteDownload(d, file) },
                        onBack = { vm.show(Screen.BROWSER) },
                    )
                }
                Screen.SETTINGS -> SettingsScreen(
                    vm = vm,
                    s = settings,
                    onSiteSettings = { vm.show(Screen.SITE_SETTINGS) },
                    onClearData = { clearDialog = true },
                    onBack = { vm.show(Screen.BROWSER) },
                )
                Screen.SITE_SETTINGS -> {
                    val entries by vm.sitePermissions.collectAsStateWithLifecycle()
                    SiteSettingsScreen(
                        entries = entries,
                        onToggle = { vm.toggleSitePermission(it) },
                        onReset = { vm.resetSitePermission(it.origin, it.type) },
                        onBack = { vm.show(Screen.SETTINGS) },
                    )
                }
                Screen.BROWSER -> Unit
            }
        }

        if (menuOpen) {
            MenuSheet(
                tab = active,
                privateAvailable = vm.multiProfile,
                onDismiss = { vm.setMenuOpen(false) },
                onNewTab = { vm.newTab(false) },
                onNewPrivateTab = { vm.newTab(true) },
                onWhatsApp = vm::openWhatsApp,
                onReopenClosed = {
                    vm.setMenuOpen(false)
                    vm.reopenClosedTab()
                },
                onBookmarks = { vm.show(Screen.BOOKMARKS) },
                onHistory = { vm.show(Screen.HISTORY) },
                onDownloads = { vm.show(Screen.DOWNLOADS) },
                onFind = vm::openFind,
                onDesktopMode = { vm.setDesktopMode(it) },
                onSettings = { vm.show(Screen.SETTINGS) },
            )
        }

        SnackbarHost(
            snackbar,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 64.dp),
        )

        fullscreen?.let { view -> key(view) { FullscreenLayer(view) } }

        prompt?.let { p ->
            AlertDialog(
                onDismissRequest = { vm.answerSitePrompt(p.id, false) },
                title = { Text("Allow ${p.origin.removePrefix("https://")} to use your ${describe(p.types)}?") },
                text = {
                    Text(
                        "You can change this later in Settings › Site settings.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                confirmButton = { TextButton(onClick = { vm.answerSitePrompt(p.id, true) }) { Text("Allow") } },
                dismissButton = { TextButton(onClick = { vm.answerSitePrompt(p.id, false) }) { Text("Block") } },
            )
        }

        if (clearDialog) {
            ClearDataDialog(
                onDismiss = { clearDialog = false },
                onConfirm = { h, s, c, d, p ->
                    clearDialog = false
                    vm.clearBrowsingData(h, s, c, d, p)
                },
            )
        }
    }
}

private fun describe(types: List<SitePermission>): String {
    val names = types.map {
        when (it) {
            SitePermission.CAMERA -> "camera"
            SitePermission.MICROPHONE -> "microphone"
            SitePermission.LOCATION -> "location"
            SitePermission.PROTECTED_MEDIA -> "protected content playback"
        }
    }
    return when (names.size) {
        0 -> "device"
        1 -> names[0]
        else -> names.dropLast(1).joinToString(", ") + " and " + names.last()
    }
}

/** HTML5 fullscreen video: hosts the WebView's custom view and hides the system bars. */
@Composable
private fun FullscreenLayer(view: View) {
    val context = LocalContext.current
    DisposableEffect(Unit) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    AndroidView(
        factory = { ctx ->
            FrameLayout(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                (view.parent as? ViewGroup)?.removeView(view)
                addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        },
        modifier = Modifier.fillMaxSize().background(Color.Black),
    )
}
