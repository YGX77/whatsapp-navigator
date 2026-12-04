package com.pocketbrowser.web

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.scale
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** Small on-disk favicon cache keyed by host, used by home page, history and bookmarks. */
class FaviconCache(context: Context) {
    private val dir = File(context.cacheDir, "favicons").apply { mkdirs() }
    private val memory = ConcurrentHashMap<String, Bitmap>()
    private val missing = ConcurrentHashMap.newKeySet<String>()

    private fun file(host: String) = File(dir, host.replace(Regex("[^A-Za-z0-9.-]"), "_") + ".png")

    /** Blocking: call from a background dispatcher. */
    fun get(host: String): Bitmap? {
        if (host.isEmpty()) return null
        memory[host]?.let { return it }
        if (host in missing) return null
        val f = file(host)
        val bmp = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        if (bmp != null) memory[host] = bmp else missing += host
        return bmp
    }

    /** Blocking: call from a background dispatcher. */
    fun put(host: String, icon: Bitmap) {
        if (host.isEmpty()) return
        val small = if (icon.width > 64) icon.scale(64, 64 * icon.height / icon.width.coerceAtLeast(1)) else icon
        memory[host] = small
        missing -= host
        try {
            file(host).outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } catch (_: Exception) {
        }
    }

    fun clear() {
        memory.clear()
        missing.clear()
        dir.listFiles()?.forEach { it.delete() }
    }
}
