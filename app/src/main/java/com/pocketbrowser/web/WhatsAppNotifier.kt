package com.pocketbrowser.web

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.pocketbrowser.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Android WebView does not implement the Web Notifications API, so WhatsApp Web cannot
 * raise notifications itself. Instead this reads the unread count WhatsApp puts in the
 * page title ("(3) WhatsApp") — ordinary browser tab-title behaviour, no page scripting —
 * and posts a local Android notification when it rises while WhatsApp is not on screen.
 */
class WhatsAppNotifier(private val context: Context) {

    private val _unread = MutableStateFlow(0)
    val unread: StateFlow<Int> = _unread.asStateFlow()

    var enabled: Boolean = true

    private val countRegex = Regex("^\\((\\d+)\\)")

    fun onTitle(title: String?, whatsAppVisible: Boolean) {
        val count = title?.let { countRegex.find(it.trim())?.groupValues?.get(1)?.toIntOrNull() } ?: 0
        val previous = _unread.value
        _unread.value = count
        when {
            count == 0 -> cancel()
            count > previous && !whatsAppVisible && enabled -> post(count)
        }
    }

    fun onWhatsAppShown() = cancel()

    @SuppressLint("MissingPermission")
    private fun post(count: Int) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED && android.os.Build.VERSION.SDK_INT >= 33
        ) return
        val open = Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN_WHATSAPP)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pi = PendingIntent.getActivity(context, 1, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val text = if (count == 1) "1 unread chat" else "$count unread chats"
        val n = NotificationCompat.Builder(context, Notifications.CHANNEL_WHATSAPP)
            .setSmallIcon(com.pocketbrowser.R.drawable.ic_stat_chat)
            .setContentTitle("WhatsApp")
            .setContentText(text)
            .setNumber(count)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setColor(0xFF25D366.toInt())
            .build()
        NotificationManagerCompat.from(context).notify(Notifications.ID_WHATSAPP_UNREAD, n)
    }

    private fun cancel() {
        NotificationManagerCompat.from(context).cancel(Notifications.ID_WHATSAPP_UNREAD)
    }
}
