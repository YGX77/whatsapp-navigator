package com.pocketbrowser.ui.browser

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketbrowser.core.SearchEngine
import com.pocketbrowser.core.UrlUtils
import com.pocketbrowser.data.db.BookmarkEntity
import com.pocketbrowser.data.db.HistoryEntity
import com.pocketbrowser.data.db.ShortcutEntity
import com.pocketbrowser.data.settings.Settings
import com.pocketbrowser.ui.components.SiteIcon
import com.pocketbrowser.ui.components.Wordmark
import com.pocketbrowser.ui.theme.Pocket
import com.pocketbrowser.web.FaviconCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun HomePage(
    private: Boolean,
    settings: Settings,
    unread: Int,
    shortcuts: List<ShortcutEntity>,
    bookmarks: List<BookmarkEntity>,
    recent: List<HistoryEntity>,
    favicons: FaviconCache,
    onSearchClick: () -> Unit,
    onVoiceQuery: (String) -> Unit,
    onOpen: (String) -> Unit,
    onWhatsApp: () -> Unit,
    onAddShortcut: (String, String) -> Unit,
    onDeleteShortcut: (Long) -> Unit,
    onShowBookmarks: () -> Unit,
    onShowHistory: () -> Unit,
    onPrivateTab: () -> Unit,
    onMenu: () -> Unit,
    onPrivacySettings: () -> Unit,
) {
    var addDialog by remember { mutableStateOf(false) }
    var privacyInfo by remember { mutableStateOf(false) }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .blockTouchesBelow(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            HomeHeader(private, onPrivateTab, onMenu)
            Spacer(Modifier.height(18.dp))
            SearchPill(settings, favicons, onSearchClick, onVoiceQuery)

            if (private) {
                Spacer(Modifier.height(28.dp))
                PrivateIntro()
            } else {
                if (settings.showQuickLinks || settings.showWhatsAppShortcut) {
                    Spacer(Modifier.height(26.dp))
                    QuickLinks(
                        showWhatsApp = settings.showWhatsAppShortcut,
                        unread = unread,
                        shortcuts = if (settings.showQuickLinks) shortcuts else emptyList(),
                        showAdd = settings.showQuickLinks,
                        favicons = favicons,
                        onWhatsApp = onWhatsApp,
                        onOpen = onOpen,
                        onDelete = onDeleteShortcut,
                        onAdd = { addDialog = true },
                    )
                }
                val recentSites = remember(recent) { recent.distinctBy { UrlUtils.host(it.url) }.take(4) }
                if (settings.showRecent && recentSites.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    SiteCard(Icons.Rounded.History, "Recently visited", onShowHistory) {
                        recentSites.forEach { h -> SiteRow(UrlUtils.host(h.url), h.url, favicons) { onOpen(h.url) } }
                    }
                }
                if (settings.showBookmarks && bookmarks.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    SiteCard(Icons.Rounded.BookmarkBorder, "Bookmarks", onShowBookmarks) {
                        bookmarks.take(4).forEach { b -> SiteRow(b.title.ifBlank { UrlUtils.host(b.url) }, b.url, favicons) { onOpen(b.url) } }
                    }
                }
                Spacer(Modifier.height(16.dp))
                PrivacyBanner(onLearnMore = { privacyInfo = true })
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (addDialog) AddShortcutDialog(onDismiss = { addDialog = false }, onAdd = { t, u ->
        onAddShortcut(t, u)
        addDialog = false
    })
    if (privacyInfo) PrivacyDialog(
        onDismiss = { privacyInfo = false },
        onSettings = {
            privacyInfo = false
            onPrivacySettings()
        },
    )
}

@Composable
private fun HomeHeader(private: Boolean, onPrivateTab: () -> Unit, onMenu: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Wordmark(Modifier.weight(1f))
        if (!private) {
            IconButton(onClick = onPrivateTab) {
                Icon(Icons.Outlined.VisibilityOff, "New private tab", Modifier.size(26.dp))
            }
        }
        IconButton(onClick = onMenu) {
            Icon(Icons.Rounded.MoreVert, "Menu", Modifier.size(26.dp))
        }
    }
}

@Composable
private fun SearchPill(settings: Settings, favicons: FaviconCache, onClick: () -> Unit, onVoiceQuery: (String) -> Unit) {
    val context = LocalContext.current
    val voiceIntent = remember {
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
    }
    val voiceAvailable = remember {
        context.packageManager.queryIntentActivities(voiceIntent, 0).isNotEmpty()
    }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val text = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (r.resultCode == Activity.RESULT_OK && !text.isNullOrBlank()) onVoiceQuery(text)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(29.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(29.dp))
            .clickable(onClick = onClick)
            .padding(start = 18.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        EngineIcon(settings.searchEngine, favicons)
        Spacer(Modifier.width(14.dp))
        Text(
            "Search or enter address…",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (voiceAvailable) {
            IconButton(onClick = {
                try {
                    voice.launch(voiceIntent)
                } catch (_: ActivityNotFoundException) {
                }
            }) {
                Icon(Icons.Rounded.Mic, "Voice search", tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** The search engine's site icon once it has been visited, otherwise a magnifier. */
@Composable
private fun EngineIcon(engine: SearchEngine, favicons: FaviconCache) {
    val host = remember(engine) { UrlUtils.host(engine.searchUrl("x")) }
    val icon by produceState<Bitmap?>(null, host) { value = withContext(Dispatchers.IO) { favicons.get(host) } }
    val bmp = icon
    if (bmp != null) {
        Image(bmp.asImageBitmap(), null, Modifier.size(24.dp).clip(RoundedCornerShape(6.dp)))
    } else {
        Icon(Icons.Rounded.Search, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PrivateIntro() {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.VisibilityOff, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text("Private tab", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Pocket Browser won't save history, cookies or site data from private tabs. They're wiped when you close the last private tab. Downloads and bookmarks you create are kept. Websites, your employer or your network provider can still see your activity.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun QuickLinks(
    showWhatsApp: Boolean,
    unread: Int,
    shortcuts: List<ShortcutEntity>,
    showAdd: Boolean,
    favicons: FaviconCache,
    onWhatsApp: () -> Unit,
    onOpen: (String) -> Unit,
    onDelete: (Long) -> Unit,
    onAdd: () -> Unit,
) {
    val tiles = buildList<@Composable () -> Unit> {
        if (showWhatsApp) add {
            Tile(label = "WhatsApp", onClick = onWhatsApp, onLongClick = {}, badge = unread) {
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(Pocket.colors.whatsApp),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Chat, null, Modifier.size(24.dp), tint = Color.White)
                }
            }
        }
        shortcuts.take(if (showWhatsApp) 8 else 9).forEach { s ->
            add {
                var menu by remember { mutableStateOf(false) }
                Tile(label = s.title, onClick = { onOpen(s.url) }, onLongClick = { menu = true }) {
                    SiteIcon(UrlUtils.host(s.url), favicons, size = 34.dp, label = s.title, plain = true)
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Remove") }, onClick = {
                        menu = false
                        onDelete(s.id)
                    })
                }
            }
        }
        if (showAdd) add {
            Tile(label = "Add", onClick = onAdd, onLongClick = {}) {
                Icon(Icons.Rounded.Add, "Add shortcut", Modifier.size(30.dp), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
    tiles.chunked(5).forEach { row ->
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
            row.forEach { tile -> Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) { tile() } }
            repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(
    label: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    badge: Int = 0,
    icon: @Composable () -> Unit,
) {
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Box(
                Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) { icon() }
            if (badge > 0) {
                CountBadge(
                    badge, Pocket.colors.whatsApp, Pocket.colors.onWhatsApp,
                    Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-4).dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 70.dp),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** A rounded card with a title row ("… See all →") and site rows. */
@Composable
private fun SiteCard(icon: ImageVector, title: String, onSeeAll: () -> Unit, rows: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(14.dp))
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onSeeAll) {
                Text("See all")
                Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(18.dp))
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Column(Modifier.padding(vertical = 4.dp)) { rows() }
    }
}

@Composable
private fun SiteRow(title: String, url: String, favicons: FaviconCache, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SiteIcon(UrlUtils.host(url), favicons, size = 24.dp, label = title)
        Spacer(Modifier.width(16.dp))
        Text(
            title.ifBlank { UrlUtils.host(url) },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PrivacyBanner(onLearnMore: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(MaterialTheme.colorScheme.surfaceContainer, accent.copy(alpha = 0.16f)),
                ),
            )
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp))
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Shield, null, Modifier.size(40.dp), tint = accent)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Browse safely", style = MaterialTheme.typography.titleMedium)
            Text(
                "Your privacy comes first",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(8.dp))
        Button(
            onClick = onLearnMore,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        ) { Text("Learn more") }
    }
}

@Composable
private fun PrivacyDialog(onDismiss: () -> Unit, onSettings: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Shield, null) },
        title = { Text("How Pocket Browser protects you") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(
                    "No analytics, tracking or ads. The app sends nothing about you anywhere.",
                    "Search suggestions come from your own history and bookmarks, not a server.",
                    "Third-party cookies are blocked by default.",
                    "Google Safe Browsing warns about dangerous sites.",
                    "Sites with invalid certificates are never loaded.",
                    "Private tabs keep no history or cookies and are wiped when closed.",
                    "WhatsApp runs in its own storage, separate from other sites.",
                ).forEach { line ->
                    Row {
                        Text("•  ", color = MaterialTheme.colorScheme.primary)
                        Text(line, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
        dismissButton = { TextButton(onClick = onSettings) { Text("Privacy settings") } },
    )
}

@Composable
fun AddShortcutDialog(onDismiss: () -> Unit, onAdd: (String, String) -> Unit) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Name") }, singleLine = true)
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Address") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { onAdd(title.trim(), url.trim()) }, enabled = url.isNotBlank()) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
