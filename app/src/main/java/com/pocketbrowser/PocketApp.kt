package com.pocketbrowser

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.webkit.WebView
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ProcessLifecycleOwner
import com.pocketbrowser.web.Notifications

class PocketApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        container = AppContainer(this)
        Notifications.createChannels(this)
        publishShortcuts()

        ProcessLifecycleOwner.get().lifecycle.addObserver(LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> container.tabManager.onAppVisible(true)
                Lifecycle.Event.ON_STOP -> container.tabManager.onAppVisible(false)
                else -> Unit
            }
        })
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        container.tabManager.trimMemory(level)
    }

    /** Launcher long-press shortcuts (built at runtime so they work for debug and release ids). */
    private fun publishShortcuts() {
        val component = ComponentName(this, MainActivity::class.java)
        fun shortcut(id: String, label: String, action: String, icon: Int) =
            ShortcutInfoCompat.Builder(this, id)
                .setShortLabel(label)
                .setIcon(IconCompat.createWithResource(this, icon))
                .setIntent(Intent(action).setComponent(component))
                .build()
        try {
            ShortcutManagerCompat.setDynamicShortcuts(
                this,
                listOf(
                    shortcut("whatsapp", "WhatsApp", MainActivity.ACTION_OPEN_WHATSAPP, R.drawable.ic_shortcut_whatsapp),
                    shortcut("new_tab", "New tab", MainActivity.ACTION_NEW_TAB, R.drawable.ic_shortcut_tab),
                    shortcut("private_tab", "Private tab", MainActivity.ACTION_NEW_PRIVATE_TAB, R.drawable.ic_shortcut_private),
                ),
            )
        } catch (_: Exception) {
            // Launcher without shortcut support.
        }
    }
}
