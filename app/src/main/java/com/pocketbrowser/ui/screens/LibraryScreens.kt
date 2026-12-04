package com.pocketbrowser.ui.screens

import android.content.ActivityNotFoundException
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.pocketbrowser.core.UrlUtils
import com.pocketbrowser.data.db.BookmarkEntity
import com.pocketbrowser.data.db.DownloadEntity
import com.pocketbrowser.data.db.HistoryEntity
import com.pocketbrowser.ui.components.EmptyState
import com.pocketbrowser.ui.components.ListRow
import com.pocketbrowser.ui.components.PageHeader
import com.pocketbrowser.ui.components.SectionLabel
import com.pocketbrowser.ui.components.SiteIcon
import com.pocketbrowser.web.FaviconCache
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

// ---------------------------------------------------------------------------------- bookmarks

@Composable
fun BookmarksScreen(
    bookmarks: List<BookmarkEntity>,
    favicons: FaviconCache,
    onOpen: (String) -> Unit,
    onOpenInNewTab: (String) -> Unit,
    onDelete: (Long) -> Unit,
    onUpdate: (Long, String, String) -> Unit,
    onBack: () -> Unit,
) {
    var editing by remember { mutableStateOf<BookmarkEntity?>(null) }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        PageHeader("Bookmarks", onBack)
        if (bookmarks.isEmpty()) {
            EmptyState("No bookmarks yet. Tap the bookmark icon on a page to save it.")
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            items(bookmarks, key = { it.id }) { b ->
                var menu by remember { mutableStateOf(false) }
                ListRow(
                    title = b.title.ifBlank { UrlUtils.host(b.url) },
                    subtitle = UrlUtils.displayText(b.url),
                    onClick = { onOpen(b.url) },
                    leading = { SiteIcon(UrlUtils.host(b.url), favicons, size = 22.dp, label = b.title) },
                    trailing = {
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Bookmark options") }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Open in new tab") }, onClick = {
                                    menu = false
                                    onOpenInNewTab(b.url)
                                })
                                DropdownMenuItem(text = { Text("Edit") }, leadingIcon = { Icon(Icons.Rounded.Edit, null) }, onClick = {
                                    menu = false
                                    editing = b
                                })
                                DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Rounded.Delete, null) }, onClick = {
                                    menu = false
                                    onDelete(b.id)
                                })
                            }
                        }
                    },
                )
            }
        }
    }
    editing?.let { b ->
        var title by remember(b.id) { mutableStateOf(b.title) }
        var url by remember(b.id) { mutableStateOf(b.url) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Edit bookmark") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Name") }, singleLine = true)
                    OutlinedTextField(url, { url = it }, label = { Text("Address") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onUpdate(b.id, title.trim(), url.trim())
                        editing = null
                    },
                    enabled = url.startsWith("http://") || url.startsWith("https://"),
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
}

// ---------------------------------------------------------------------------------- history

@Composable
fun HistoryScreen(
    items: List<HistoryEntity>,
    favicons: FaviconCache,
    onQuery: (String) -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (Long) -> Unit,
    onClearData: () -> Unit,
    onBack: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { onQuery("") }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        PageHeader("History", onBack) {
            TextButton(onClick = onClearData) { Text("Clear data") }
        }
        Row(
            Modifier
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
            BasicTextField(
                value = query,
                onValueChange = {
                    query = it
                    onQuery(it)
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) Text("Search history", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        inner()
                    }
                },
            )
        }
        if (items.isEmpty()) EmptyState(if (query.isEmpty()) "No history yet" else "No matches")
        val grouped = remember(items) { items.groupBy { dayLabel(it.visitedAt) } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            grouped.forEach { (day, entries) ->
                item(key = "h_$day") { SectionLabel(day) }
                items(entries, key = { it.id }) { h ->
                    ListRow(
                        title = h.title.ifBlank { UrlUtils.host(h.url) },
                        subtitle = UrlUtils.host(h.url) + " · " +
                            DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(h.visitedAt)),
                        onClick = { onOpen(h.url) },
                        leading = { SiteIcon(UrlUtils.host(h.url), favicons, size = 22.dp, label = h.title) },
                        trailing = {
                            IconButton(onClick = { onDelete(h.id) }) {
                                Icon(Icons.Rounded.Close, "Remove from history", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        },
                    )
                }
            }
        }
    }
}

private fun dayLabel(time: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = time }
    return when {
        DateUtils.isToday(time) -> "Today"
        now.apply { add(Calendar.DAY_OF_YEAR, -1) }.let {
            it.get(Calendar.YEAR) == then.get(Calendar.YEAR) && it.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
        } -> "Yesterday"
        else -> DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(time))
    }
}

@Composable
fun ClearDataDialog(
    onDismiss: () -> Unit,
    onConfirm: (history: Boolean, siteData: Boolean, cache: Boolean, downloads: Boolean, permissions: Boolean) -> Unit,
) {
    var history by remember { mutableStateOf(true) }
    var siteData by remember { mutableStateOf(true) }
    var cache by remember { mutableStateOf(true) }
    var downloads by remember { mutableStateOf(false) }
    var permissions by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Clear browsing data") },
        text = {
            Column {
                CheckRow("Browsing history", history) { history = it }
                CheckRow("Cookies and site data", siteData) { siteData = it }
                CheckRow("Cached images and files", cache) { cache = it }
                CheckRow("Download list (files are kept)", downloads) { downloads = it }
                CheckRow("Site permissions", permissions) { permissions = it }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Your WhatsApp session is stored separately and is not affected. To sign out of WhatsApp, use Settings › WhatsApp.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(history, siteData, cache, downloads, permissions) },
                enabled = history || siteData || cache || downloads || permissions,
            ) { Text("Clear") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------------------------------------------------------------------------------- downloads

@Composable
fun DownloadsScreen(
    downloads: List<DownloadEntity>,
    progress: (Long) -> Pair<Long, Long>?,
    onDelete: (DownloadEntity, Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    // Poll DownloadManager while something is running.
    var tick by remember { mutableStateOf(0) }
    val running = downloads.any { it.status == DownloadEntity.STATUS_RUNNING }
    LaunchedEffect(running) {
        while (running) {
            delay(1000)
            tick++
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        PageHeader("Downloads", onBack)
        if (downloads.isEmpty()) EmptyState("No downloads")
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding()) {
            items(downloads, key = { it.id }) { d ->
                var menu by remember { mutableStateOf(false) }
                val p = if (d.status == DownloadEntity.STATUS_RUNNING && d.systemId != null) {
                    @Suppress("UNUSED_EXPRESSION") tick
                    progress(d.systemId)
                } else null
                val subtitle = when (d.status) {
                    DownloadEntity.STATUS_RUNNING -> p?.let { (done, total) ->
                        if (total > 0) "${Formatter.formatShortFileSize(context, done)} of ${Formatter.formatShortFileSize(context, total)}"
                        else Formatter.formatShortFileSize(context, done)
                    } ?: "Starting…"
                    DownloadEntity.STATUS_FAILED -> "Failed"
                    else -> listOfNotNull(
                        d.totalBytes.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) },
                        DateUtils.getRelativeTimeSpanString(d.createdAt).toString(),
                    ).joinToString(" · ")
                }
                Column {
                    ListRow(
                        title = d.fileName,
                        subtitle = subtitle,
                        onClick = {
                            val uri = d.contentUri ?: return@ListRow
                            try {
                                context.startActivity(
                                    android.content.Intent(android.content.Intent.ACTION_VIEW)
                                        .setDataAndType(Uri.parse(uri), d.mimeType)
                                        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                )
                            } catch (_: ActivityNotFoundException) {
                                android.widget.Toast.makeText(context, "No app can open this file", android.widget.Toast.LENGTH_SHORT).show()
                            } catch (_: SecurityException) {
                                android.widget.Toast.makeText(context, "File is no longer available", android.widget.Toast.LENGTH_SHORT).show()
                            }
                        },
                        leading = {
                            Icon(
                                if (d.status == DownloadEntity.STATUS_FAILED) Icons.Rounded.ErrorOutline else Icons.AutoMirrored.Rounded.InsertDriveFile,
                                null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                        trailing = {
                            Box {
                                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Download options") }
                                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                    DropdownMenuItem(text = { Text("Remove from list") }, onClick = {
                                        menu = false
                                        onDelete(d, false)
                                    })
                                    DropdownMenuItem(
                                        text = { Text(if (d.status == DownloadEntity.STATUS_RUNNING) "Cancel download" else "Delete file") },
                                        onClick = {
                                            menu = false
                                            onDelete(d, true)
                                        },
                                    )
                                }
                            }
                        },
                    )
                    if (d.status == DownloadEntity.STATUS_RUNNING) {
                        val fraction = p?.let { (done, total) -> if (total > 0) done.toFloat() / total else null }
                        if (fraction != null) {
                            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth().padding(horizontal = 64.dp))
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().padding(horizontal = 64.dp))
                        }
                    }
                }
            }
        }
    }
}
