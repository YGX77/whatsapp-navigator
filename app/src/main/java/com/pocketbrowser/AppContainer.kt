package com.pocketbrowser

import android.app.Application
import android.app.UiModeManager
import android.os.Build
import com.pocketbrowser.browser.TabManager
import com.pocketbrowser.data.db.AppDatabase
import com.pocketbrowser.data.repo.BookmarkRepository
import com.pocketbrowser.data.repo.HistoryRepository
import com.pocketbrowser.data.repo.ShortcutRepository
import com.pocketbrowser.data.repo.SitePermissionRepository
import com.pocketbrowser.data.settings.SettingsRepository
import com.pocketbrowser.data.settings.ThemeMode
import com.pocketbrowser.web.ActivityBridge
import com.pocketbrowser.web.FaviconCache
import com.pocketbrowser.web.ProfileManager
import com.pocketbrowser.web.WhatsAppNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Manual dependency container (no DI framework, to keep the app small). Process-scoped. */
class AppContainer(val app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val db: AppDatabase = AppDatabase.build(app)
    val settingsRepo = SettingsRepository(app)
    val history = HistoryRepository(db)
    val bookmarks = BookmarkRepository(db)
    val shortcuts = ShortcutRepository(db)
    val sitePermissions = SitePermissionRepository(db)
    val favicons = FaviconCache(app)
    val profiles = ProfileManager()
    val bridge = ActivityBridge(app, sitePermissions)
    val notifier = WhatsAppNotifier(app)
    val tabManager = TabManager(app, appScope, db, history, profiles, bridge, notifier, favicons)

    init {
        appScope.launch {
            settingsRepo.settings.collect { tabManager.applySettings(it) }
        }
        appScope.launch {
            settingsRepo.settings.map { it.theme }.distinctUntilChanged().collect { applyNightMode(it) }
        }
    }

    /**
     * App-level night mode (Android 12+) so that WebView's prefers-color-scheme follows the
     * theme picked in Settings, not only the system theme. Takes effect for new pages.
     */
    private fun applyNightMode(mode: ThemeMode) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val ui = app.getSystemService(UiModeManager::class.java) ?: return
        ui.setApplicationNightMode(
            when (mode) {
                ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                ThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
            }
        )
    }
}
