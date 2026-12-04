package com.pocketbrowser.web

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.app.DownloadManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.MimeTypeMap
import android.webkit.URLUtil
import android.webkit.WebView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.pocketbrowser.R
import com.pocketbrowser.browser.BrowserEvent
import com.pocketbrowser.data.db.AppDatabase
import com.pocketbrowser.data.db.DownloadEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Downloads:
 * - http(s): handed to Android DownloadManager with the tab's cookies and user agent.
 * - data: URLs: decoded and written to Downloads directly.
 * - blob: URLs (used by WhatsApp Web for media and documents): DownloadManager cannot fetch
 *   these, so the page's own blob is read in chunks by a small generic helper and streamed
 *   back through an origin-checked WebMessageListener with a one-time token. Files are
 *   written through MediaStore, so no storage permission is needed.
 */
class DownloadController(
    private val app: Application,
    private val db: AppDatabase,
    private val scope: CoroutineScope,
    private val emit: (BrowserEvent) -> Unit,
    private val useSubfolder: () -> Boolean,
) {
    private val dm = app.getSystemService(DownloadManager::class.java)

    private sealed interface BlobMsg {
        data class Begin(val mime: String, val name: String) : BlobMsg
        class Chunk(val bytes: ByteArray) : BlobMsg
        data object End : BlobMsg
        data class Error(val message: String) : BlobMsg
    }

    private class BlobJob(val fileBase: String, val listenerMime: String, val channel: Channel<BlobMsg>)

    /** Tokens of blob reads this controller started; messages with other tokens are ignored. */
    private val blobJobs = HashMap<String, BlobJob>()

    private val completionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
            if (id >= 0) scope.launch { syncSystemDownload(id, announce = true) }
        }
    }

    init {
        ContextCompat.registerReceiver(
            app, completionReceiver,
            IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE),
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    // ---------------------------------------------------------------- entry point

    fun onDownload(
        webView: WebView,
        cookieManager: CookieManager,
        isWhatsApp: Boolean,
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?,
    ) {
        val mime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        when {
            url.startsWith("blob:") -> startBlob(webView, url, mime, contentDisposition, isWhatsApp)
            url.startsWith("data:") -> saveDataUrl(url, isWhatsApp)
            url.startsWith("http://") || url.startsWith("https://") ->
                startHttp(url, userAgent, contentDisposition, mime, cookieManager)
            else -> emit(BrowserEvent.DownloadFailed(url.take(40), "Unsupported link type"))
        }
    }

    // ---------------------------------------------------------------- http(s)

    private fun startHttp(url: String, ua: String?, cd: String?, mime: String, cm: CookieManager) {
        val fileName = URLUtil.guessFileName(url, cd, mime)
        try {
            val subPath = if (useSubfolder()) "$SUBFOLDER/$fileName" else fileName
            val req = DownloadManager.Request(Uri.parse(url))
                .setMimeType(mime)
                .setTitle(fileName)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, subPath)
            ua?.let { req.addRequestHeader("User-Agent", it) }
            cm.getCookie(url)?.let { req.addRequestHeader("Cookie", it) }
            val id = dm.enqueue(req)
            scope.launch {
                db.downloads().insert(
                    DownloadEntity(
                        fileName = fileName, mimeType = mime, sourceUrl = url, contentUri = null,
                        systemId = id, status = DownloadEntity.STATUS_RUNNING, totalBytes = -1,
                        createdAt = System.currentTimeMillis(),
                    )
                )
            }
            emit(BrowserEvent.DownloadStarted(fileName))
        } catch (e: Exception) {
            emit(BrowserEvent.DownloadFailed(fileName, e.message ?: "Could not start download"))
        }
    }

    /** Pulls status for DownloadManager entries still marked running. */
    suspend fun refreshRunning() {
        db.downloads().runningSystem().forEach { it.systemId?.let { id -> syncSystemDownload(id, announce = false) } }
    }

    /** Live progress (bytes so far, total) for a running DownloadManager entry. */
    fun progress(systemId: Long): Pair<Long, Long>? {
        dm.query(DownloadManager.Query().setFilterById(systemId))?.use { c ->
            if (!c.moveToFirst()) return null
            val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            return done to total
        }
        return null
    }

    private suspend fun syncSystemDownload(id: Long, announce: Boolean) = withContext(Dispatchers.IO) {
        val cursor = dm.query(DownloadManager.Query().setFilterById(id)) ?: return@withContext
        cursor.use { c ->
            if (!c.moveToFirst()) {
                db.downloads().finishSystem(id, DownloadEntity.STATUS_FAILED, null, -1)
                return@withContext
            }
            val status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
            val title = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)) ?: "File"
            val mime = c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_MEDIA_TYPE)) ?: "*/*"
            when (status) {
                DownloadManager.STATUS_SUCCESSFUL -> {
                    val uri = dm.getUriForDownloadedFile(id)
                    db.downloads().finishSystem(id, DownloadEntity.STATUS_DONE, uri?.toString(), total)
                    if (announce && uri != null) emit(BrowserEvent.DownloadFinished(title, uri, mime))
                }
                DownloadManager.STATUS_FAILED -> {
                    db.downloads().finishSystem(id, DownloadEntity.STATUS_FAILED, null, total)
                    if (announce) emit(BrowserEvent.DownloadFailed(title, "Download failed"))
                }
                else -> Unit
            }
        }
    }

    fun cancelSystem(systemId: Long) {
        dm.remove(systemId)
    }

    // ---------------------------------------------------------------- data:

    private fun saveDataUrl(url: String, isWhatsApp: Boolean) {
        val comma = url.indexOf(',')
        if (comma < 0) return
        val meta = url.substring(5, comma)
        val mime = meta.substringBefore(';').ifBlank { "application/octet-stream" }
        val payload = url.substring(comma + 1)
        scope.launch(Dispatchers.IO) {
            try {
                val bytes = if (meta.endsWith(";base64")) Base64.decode(payload, Base64.DEFAULT)
                else Uri.decode(payload).toByteArray()
                val name = fileName(null, mime, isWhatsApp)
                val target = createTarget(name, mime) ?: throw IllegalStateException("Storage unavailable")
                app.contentResolver.openOutputStream(target)!!.use { it.write(bytes) }
                completeTarget(target, name, mime, "data:", bytes.size.toLong())
            } catch (e: Exception) {
                emit(BrowserEvent.DownloadFailed("File", e.message ?: "Could not save"))
            }
        }
    }

    // ---------------------------------------------------------------- blob:

    /** Registers the message channel used by blob downloads. Call before the first load. */
    fun installBlobChannel(webView: WebView) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(webView, JS_OBJECT, setOf("*")) { _, message, _, isMainFrame, _ ->
            if (!isMainFrame) return@addWebMessageListener
            val data = message.data ?: return@addWebMessageListener
            val json = try { JSONObject(data) } catch (_: Exception) { return@addWebMessageListener }
            val job = blobJobs[json.optString("t")] ?: return@addWebMessageListener
            val msg = when (json.optString("k")) {
                "begin" -> BlobMsg.Begin(json.optString("type"), json.optString("name"))
                "chunk" -> try {
                    BlobMsg.Chunk(Base64.decode(json.optString("d"), Base64.DEFAULT))
                } catch (_: IllegalArgumentException) {
                    BlobMsg.Error("Corrupt data")
                }
                "end" -> BlobMsg.End
                else -> BlobMsg.Error(json.optString("m", "Download failed"))
            }
            job.channel.trySend(msg)
            if (msg is BlobMsg.End || msg is BlobMsg.Error) blobJobs.remove(json.optString("t"))
        }
    }

    private fun startBlob(webView: WebView, url: String, mime: String, cd: String?, isWhatsApp: Boolean) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            emit(BrowserEvent.DownloadFailed("File", "Update Android System WebView to download this file"))
            return
        }
        val token = UUID.randomUUID().toString()
        val explicitName = cd?.takeIf { it.contains("filename", ignoreCase = true) }
            ?.let { URLUtil.guessFileName("", it, mime) }
        val job = BlobJob(explicitName ?: "", mime, Channel(Channel.UNLIMITED))
        blobJobs[token] = job
        scope.launch(Dispatchers.IO) { runBlobJob(job, isWhatsApp) }
        webView.evaluateJavascript(blobScript(token, url), null)
        emit(BrowserEvent.DownloadStarted(explicitName ?: "File"))
    }

    private suspend fun runBlobJob(job: BlobJob, isWhatsApp: Boolean) {
        var out: OutputStream? = null
        var target: Uri? = null
        var name = job.fileBase
        var mime = job.listenerMime
        var written = 0L
        try {
            for (msg in job.channel) {
                when (msg) {
                    is BlobMsg.Begin -> {
                        if (msg.mime.isNotBlank()) mime = msg.mime
                        if (name.isBlank()) name = fileName(sanitizeName(msg.name), mime, isWhatsApp)
                        target = createTarget(name, mime) ?: throw IllegalStateException("Storage unavailable")
                        out = app.contentResolver.openOutputStream(target)
                    }
                    is BlobMsg.Chunk -> {
                        out?.write(msg.bytes)
                        written += msg.bytes.size
                    }
                    BlobMsg.End -> {
                        out?.close()
                        out = null
                        target?.let { completeTarget(it, name, mime, "blob:", written) }
                        return
                    }
                    is BlobMsg.Error -> throw IllegalStateException(msg.message)
                }
            }
        } catch (e: Exception) {
            try { out?.close() } catch (_: Exception) {}
            target?.let { app.contentResolver.delete(it, null, null) }
            emit(BrowserEvent.DownloadFailed(name.ifBlank { "File" }, e.message ?: "Download failed"))
        }
    }

    // ---------------------------------------------------------------- storage

    /** A page-supplied `download` name, reduced to a plain file name. */
    private fun sanitizeName(raw: String): String? {
        val n = raw.substringAfterLast('/').substringAfterLast('\\')
            .filter { it >= ' ' && it !in "<>:\"|?*" }
            .trim().trimStart('.').take(120)
        return n.takeIf { it.isNotBlank() }
    }

    private fun fileName(explicit: String?, mime: String, isWhatsApp: Boolean): String {
        if (!explicit.isNullOrBlank()) return explicit
        val ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime.substringBefore(';'))
            ?: "bin"
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
        return (if (isWhatsApp) "WhatsApp-$stamp" else "download-$stamp") + ".$ext"
    }

    private fun createTarget(name: String, mime: String): Uri? {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(
                MediaStore.Downloads.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + if (useSubfolder()) "/$SUBFOLDER" else "",
            )
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        return app.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
    }

    private suspend fun completeTarget(uri: Uri, name: String, mime: String, source: String, bytes: Long) {
        app.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        db.downloads().insert(
            DownloadEntity(
                fileName = name, mimeType = mime, sourceUrl = source, contentUri = uri.toString(),
                systemId = null, status = DownloadEntity.STATUS_DONE, totalBytes = bytes,
                createdAt = System.currentTimeMillis(),
            )
        )
        notifyDone(name, uri, mime)
        emit(BrowserEvent.DownloadFinished(name, uri, mime))
    }

    @SuppressLint("MissingPermission")
    private fun notifyDone(name: String, uri: Uri, mime: String) {
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val view = openIntent(uri, mime)
        val pi = PendingIntent.getActivity(app, uri.hashCode(), view, PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(app, Notifications.CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(name)
            .setContentText("Download complete")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(app).notify(uri.hashCode(), n)
    }

    fun openIntent(uri: Uri, mime: String): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Deletes the file behind a finished entry (best effort) and the entry itself. */
    suspend fun deleteFile(entity: DownloadEntity) = withContext(Dispatchers.IO) {
        try {
            entity.systemId?.let { dm.remove(it) }
                ?: entity.contentUri?.let { app.contentResolver.delete(Uri.parse(it), null, null) }
        } catch (_: Exception) {
        }
        db.downloads().delete(entity.id)
    }

    private fun blobScript(token: String, url: String): String {
        val t = JSONObject.quote(token)
        val u = JSONObject.quote(url)
        return """
            (async function(){
              const T=$t, post=(o)=>{o.t=T;$JS_OBJECT.postMessage(JSON.stringify(o));};
              try{
                const b=await (await fetch($u)).blob();
                const a=[...document.querySelectorAll('a[download]')].find(x=>x.href===$u);
                post({k:'begin',size:b.size,type:b.type,name:(a&&a.download)||''});
                const CH=393216;
                for(let o=0;o<b.size;o+=CH){
                  const u8=new Uint8Array(await b.slice(o,o+CH).arrayBuffer());
                  let s='';for(let i=0;i<u8.length;i+=32768){s+=String.fromCharCode.apply(null,u8.subarray(i,i+32768));}
                  post({k:'chunk',d:btoa(s)});
                }
                post({k:'end'});
              }catch(e){post({k:'error',m:String(e)});}
            })();
        """.trimIndent()
    }

    companion object {
        const val SUBFOLDER = "Pocket Browser"
        private const val JS_OBJECT = "PocketBlobChannel"
    }
}
