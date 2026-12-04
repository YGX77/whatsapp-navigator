package com.pocketbrowser.web

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.pocketbrowser.MainActivity
import com.pocketbrowser.R

/**
 * Optional (off by default). A foreground service holds nothing itself; its only purpose is
 * to stop Android from freezing the app process while WhatsApp is open, so the WhatsApp
 * WebView keeps its connection and unread alerts still arrive in the background.
 */
class WhatsAppKeepAliveService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        val open = PendingIntent.getActivity(
            this, 2,
            Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN_WHATSAPP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, Notifications.CHANNEL_KEEP_ALIVE)
            .setSmallIcon(R.drawable.ic_stat_pocket)
            .setContentTitle("WhatsApp stays connected")
            .setContentText("Turn this off in Pocket Browser settings")
            .setContentIntent(open)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .build()
        try {
            ServiceCompat.startForeground(
                this, Notifications.ID_KEEP_ALIVE, notification,
                if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0,
            )
        } catch (_: Exception) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val ACTION_STOP = "stop"

        fun start(context: Context) {
            try {
                context.startForegroundService(Intent(context, WhatsAppKeepAliveService::class.java))
            } catch (_: Exception) {
                // Not allowed from the background on Android 12+; retried next time the app is opened.
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WhatsAppKeepAliveService::class.java))
        }
    }
}
