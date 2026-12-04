package com.pocketbrowser.web

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

object Notifications {
    const val CHANNEL_WHATSAPP = "whatsapp_unread"
    const val CHANNEL_KEEP_ALIVE = "whatsapp_connection"
    const val CHANNEL_DOWNLOADS = "downloads"

    const val ID_WHATSAPP_UNREAD = 1001
    const val ID_KEEP_ALIVE = 1002

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_WHATSAPP, "WhatsApp messages", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Unread-message alerts from the WhatsApp tab"
                },
                NotificationChannel(CHANNEL_KEEP_ALIVE, "WhatsApp connection", NotificationManager.IMPORTANCE_MIN).apply {
                    description = "Shown while WhatsApp is kept connected in the background"
                    setShowBadge(false)
                },
                NotificationChannel(CHANNEL_DOWNLOADS, "Downloads", NotificationManager.IMPORTANCE_LOW),
            )
        )
    }
}
