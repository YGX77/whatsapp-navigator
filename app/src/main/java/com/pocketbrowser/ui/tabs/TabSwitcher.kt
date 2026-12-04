package com.pocketbrowser.ui.tabs

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.pocketbrowser.browser.TabInfo
import com.pocketbrowser.core.UrlUtils
import com.pocketbrowser.ui.browser.CountBadge
import com.pocketbrowser.ui.components.SiteIcon
import com.pocketbrowser.ui.theme.Pocket
import com.pocketbrowser.web.FaviconCache

@Composable
fun TabSwitcher(
    tabs: List<TabInfo>,
    activeId: String?,
    showPrivate: Boolean,
    privateAvailable: Boolean,
    unread: Int,
    favicons: FaviconCache,
    onShowPrivate: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onMove: (String, String) -> Unit,
    onNewTab: (private: Boolean) -> Unit,
    onCloseAll: (private: Boolean) -> Unit,
    onBack: () -> Unit,
) {
    val normalCount = tabs.count { !it.isPrivate }
    val privateCount = tabs.count { it.isPrivate }
    val shown = tabs.filter { it.isPrivate == showPrivate }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(Modifier.fillMaxSize()) {
            // Header with Tabs / Private switch
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back to page") }
                Row(
                    Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(3.dp),
                ) {
                    Segment("Tabs  $normalCount", selected = !showPrivate, Modifier.weight(1f)) { onShowPrivate(false) }
                    Segment("Private  $privateCount", selected = showPrivate, Modifier.weight(1f), enabled = privateAvailable) {
                        onShowPrivate(true)
                    }
                }
                var menu by remember { mutableStateOf(false) }
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(if (showPrivate) "Close all private tabs" else "Close all unpinned tabs") },
                            onClick = {
                                menu = false
                                onCloseAll(showPrivate)
                            },
                        )
                    }
                }
            }

            if (shown.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        if (showPrivate) "No private tabs" else "No tabs",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                ReorderableGrid(shown, activeId, unread, favicons, onSelect, onClose, onTogglePin, onMove)
            }
        }
        ExtendedFloatingActionButton(
            onClick = { onNewTab(showPrivate) },
            icon = { Icon(Icons.Rounded.Add, null) },
            text = { Text(if (showPrivate) "Private tab" else "New tab") },
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
        )
    }
}

@Composable
private fun Segment(label: String, selected: Boolean, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) MaterialTheme.colorScheme.surfaceBright else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                selected -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}

/** Two-column grid; long-press and drag a card to reorder (pinned tabs stay in front). */
@Composable
private fun ReorderableGrid(
    tabs: List<TabInfo>,
    activeId: String?,
    unread: Int,
    favicons: FaviconCache,
    onSelect: (String) -> Unit,
    onClose: (String) -> Unit,
    onTogglePin: (String) -> Unit,
    onMove: (String, String) -> Unit,
) {
    val gridState = rememberLazyGridState()
    var draggingId by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    val currentTabs by rememberUpdatedState(tabs)

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 156.dp),
        state = gridState,
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { pos ->
                        gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                            pos.x.toInt() in item.offset.x..(item.offset.x + item.size.width) &&
                                pos.y.toInt() in item.offset.y..(item.offset.y + item.size.height)
                        }?.let {
                            draggingId = it.key as String
                            dragOffset = Offset.Zero
                        }
                    },
                    onDrag = { change, amount ->
                        val id = draggingId ?: return@detectDragGesturesAfterLongPress
                        change.consume()
                        dragOffset += amount
                        val items = gridState.layoutInfo.visibleItemsInfo
                        val current = items.firstOrNull { it.key == id } ?: return@detectDragGesturesAfterLongPress
                        val center = Offset(
                            current.offset.x + dragOffset.x + current.size.width / 2f,
                            current.offset.y + dragOffset.y + current.size.height / 2f,
                        )
                        val target = items.firstOrNull { item ->
                            item.key != id &&
                                center.x.toInt() in item.offset.x..(item.offset.x + item.size.width) &&
                                center.y.toInt() in item.offset.y..(item.offset.y + item.size.height)
                        } ?: return@detectDragGesturesAfterLongPress
                        val from = currentTabs.firstOrNull { it.id == id }
                        val to = currentTabs.firstOrNull { it.id == target.key }
                        if (from != null && to != null && from.pinned == to.pinned) {
                            // Keep the card under the finger after the list reorders.
                            dragOffset += Offset(
                                (current.offset.x - target.offset.x).toFloat(),
                                (current.offset.y - target.offset.y).toFloat(),
                            )
                            onMove(id, to.id)
                        }
                    },
                    onDragEnd = {
                        draggingId = null
                        dragOffset = Offset.Zero
                    },
                    onDragCancel = {
                        draggingId = null
                        dragOffset = Offset.Zero
                    },
                )
            },
    ) {
        items(tabs, key = { it.id }) { tab ->
            val dragging = tab.id == draggingId
            TabCard(
                tab = tab,
                active = tab.id == activeId,
                unread = if (tab.isWhatsApp) unread else 0,
                favicons = favicons,
                onClick = { onSelect(tab.id) },
                onClose = { onClose(tab.id) },
                onTogglePin = { onTogglePin(tab.id) },
                modifier = if (dragging) {
                    Modifier
                        .zIndex(1f)
                        .graphicsLayer {
                            translationX = dragOffset.x
                            translationY = dragOffset.y
                            scaleX = 1.04f
                            scaleY = 1.04f
                            shadowElevation = 16f
                        }
                } else Modifier.animateItem(),
            )
        }
    }
}

@Composable
private fun TabCard(
    tab: TabInfo,
    active: Boolean,
    unread: Int,
    favicons: FaviconCache,
    onClick: () -> Unit,
    onClose: () -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = when {
        tab.isWhatsApp -> Pocket.colors.whatsApp
        else -> MaterialTheme.colorScheme.primary
    }
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .then(if (active) Modifier.border(2.dp, accent, shape) else Modifier)
            .clickable(onClick = onClick),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when {
                tab.isWhatsApp -> Box(
                    Modifier.size(18.dp).clip(CircleShape).background(Pocket.colors.whatsApp),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.AutoMirrored.Rounded.Chat, null, Modifier.size(11.dp), tint = Pocket.colors.onWhatsApp) }
                tab.isPrivate && tab.showingHome -> Icon(Icons.Rounded.VisibilityOff, null, Modifier.size(18.dp))
                else -> SiteIcon(UrlUtils.host(tab.url), if (tab.isPrivate) null else favicons, size = 18.dp, live = tab.favicon, label = tab.title)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                tabTitle(tab),
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (unread > 0) CountBadge(unread, Pocket.colors.whatsApp, Pocket.colors.onWhatsApp)
            var menu by remember { mutableStateOf(false) }
            Box {
                if (tab.pinned) {
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.PushPin, "Pinned tab options", Modifier.size(16.dp), tint = accent)
                    }
                } else {
                    IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Rounded.Close, "Close tab", Modifier.size(18.dp))
                    }
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Unpin") }, onClick = {
                        menu = false
                        onTogglePin()
                    })
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.78f)
                .padding(start = 4.dp, end = 4.dp, bottom = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surface),
        ) {
            val thumb = tab.thumbnail
            if (thumb != null && !tab.showingHome) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alignment = Alignment.TopCenter,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (tab.showingHome) "Home" else UrlUtils.host(tab.url),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (!tab.pinned) {
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp),
                ) {
                    var menu by remember { mutableStateOf(false) }
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f))
                            .clickable { menu = true },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Rounded.MoreVert, "Tab options", Modifier.size(16.dp))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, offset = androidx.compose.ui.unit.DpOffset(0.dp, 0.dp)) {
                        DropdownMenuItem(text = { Text("Pin") }, onClick = {
                            menu = false
                            onTogglePin()
                        })
                        DropdownMenuItem(text = { Text("Close") }, onClick = {
                            menu = false
                            onClose()
                        })
                    }
                }
            }
        }
    }
}

private fun tabTitle(tab: TabInfo): String = when {
    tab.isWhatsApp -> "WhatsApp"
    tab.showingHome -> if (tab.isPrivate) "Private tab" else "New tab"
    tab.title.isNotBlank() -> tab.title
    tab.url.isNotEmpty() -> UrlUtils.host(tab.url)
    else -> "Loading…"
}

@Suppress("unused")
private fun IntOffset.toOffset() = Offset(x.toFloat(), y.toFloat())
