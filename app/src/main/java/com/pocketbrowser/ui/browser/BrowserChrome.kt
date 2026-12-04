package com.pocketbrowser.ui.browser

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pocketbrowser.browser.FindState
import com.pocketbrowser.browser.TabInfo
import com.pocketbrowser.core.UrlUtils
import com.pocketbrowser.ui.Suggestion
import com.pocketbrowser.ui.theme.Pocket

private val BarHeight = 56.dp

/** Keeps taps on an overlay from reaching the WebView underneath it. */
fun Modifier.blockTouchesBelow(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) awaitPointerEvent().changes.forEach { it.consume() }
    }
}

// ---------------------------------------------------------------------------------- top bar

@Composable
fun TopBar(
    tab: TabInfo?,
    unread: Int,
    bookmarked: Boolean,
    onAddressClick: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    onToggleBookmark: () -> Unit,
    onMenu: () -> Unit,
) {
    val private = tab?.isPrivate == true
    val barColor = if (private) Pocket.colors.privateBar else MaterialTheme.colorScheme.surface
    val content = if (private) Pocket.colors.onPrivateBar else MaterialTheme.colorScheme.onSurface
    CompositionLocalProvider(LocalContentColor provides content) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(barColor)
                .statusBarsPadding()
                .height(BarHeight)
                .padding(start = 12.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AddressPill(tab, unread, Modifier.weight(1f), onAddressClick)
            val showPageActions = tab != null && !tab.showingHome
            if (showPageActions && tab!!.loading) {
                BarIcon(Icons.Rounded.Close, "Stop loading", onStop)
            } else {
                BarIcon(Icons.Rounded.Refresh, "Reload", onReload, enabled = showPageActions)
            }
            if (tab?.isWhatsApp != true) {
                BarIcon(
                    if (bookmarked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                    if (bookmarked) "Remove bookmark" else "Add bookmark",
                    onToggleBookmark,
                    enabled = showPageActions && !private,
                    tint = if (bookmarked) MaterialTheme.colorScheme.primary else null,
                )
            }
            BarIcon(Icons.Rounded.MoreVert, "Menu", onMenu)
        }
    }
}

@Composable
private fun AddressPill(tab: TabInfo?, unread: Int, modifier: Modifier, onClick: () -> Unit) {
    val private = tab?.isPrivate == true
    val pillColor = if (private) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceContainerHigh
    Row(
        modifier
            .height(40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(pillColor)
            .clickable(enabled = tab?.isWhatsApp != true, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            tab == null -> Unit
            tab.isWhatsApp -> WhatsAppLabel(unread, tab.sslError)
            tab.showingHome -> {
                Icon(
                    if (private) Icons.Rounded.VisibilityOff else Icons.Rounded.Search, null,
                    Modifier.size(18.dp), tint = LocalContentColor.current.copy(alpha = 0.7f),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    if (private) "Private · search or type URL" else "Search or type URL",
                    color = LocalContentColor.current.copy(alpha = 0.6f),
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                )
            }
            else -> {
                SecurityIcon(tab)
                Spacer(Modifier.width(8.dp))
                Text(
                    UrlUtils.displayText(tab.url).ifEmpty { tab.title },
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (private) {
                    Spacer(Modifier.width(6.dp))
                    Icon(Icons.Rounded.VisibilityOff, "Private", Modifier.size(15.dp))
                }
            }
        }
    }
}

@Composable
private fun SecurityIcon(tab: TabInfo) {
    when {
        tab.sslError -> Icon(Icons.Rounded.Warning, "Connection not secure", Modifier.size(16.dp), tint = Pocket.colors.insecure)
        UrlUtils.isHttps(tab.url) -> Icon(Icons.Rounded.Lock, "Secure connection", Modifier.size(15.dp), tint = LocalContentColor.current.copy(alpha = 0.7f))
        UrlUtils.isHttp(tab.url) -> Icon(Icons.Rounded.Warning, "Not secure", Modifier.size(16.dp), tint = Pocket.colors.insecure)
        else -> Icon(Icons.Rounded.Public, null, Modifier.size(16.dp), tint = LocalContentColor.current.copy(alpha = 0.7f))
    }
}

@Composable
private fun RowScope.WhatsAppLabel(unread: Int, insecure: Boolean) {
    Box(
        Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(Pocket.colors.whatsApp),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Rounded.Chat, null, Modifier.size(13.dp), tint = Pocket.colors.onWhatsApp)
    }
    Spacer(Modifier.width(10.dp))
    Text("WhatsApp", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
    Spacer(Modifier.width(8.dp))
    if (insecure) Icon(Icons.Rounded.Warning, "Not secure", Modifier.size(14.dp), tint = Pocket.colors.insecure)
    else Icon(Icons.Rounded.Lock, "Secure", Modifier.size(13.dp), tint = LocalContentColor.current.copy(alpha = 0.55f))
    Spacer(Modifier.width(3.dp))
    Text(
        "web.whatsapp.com",
        style = MaterialTheme.typography.bodySmall,
        color = LocalContentColor.current.copy(alpha = 0.55f),
        maxLines = 1,
        modifier = Modifier.weight(1f, fill = false),
    )
    if (unread > 0) {
        Spacer(Modifier.width(8.dp))
        CountBadge(unread, Pocket.colors.whatsApp, Pocket.colors.onWhatsApp)
    }
}

@Composable
fun CountBadge(count: Int, color: Color, onColor: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(18.dp)
            .widthIn(min = 18.dp)
            .clip(CircleShape)
            .background(color)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (count > 99) "99+" else count.toString(), color = onColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun BarIcon(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    tint: Color? = null,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = tint ?: LocalContentColor.current,
            disabledContentColor = LocalContentColor.current.copy(alpha = 0.3f),
        ),
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(22.dp))
    }
}

// ---------------------------------------------------------------------------------- editing

@Composable
fun AddressEditBar(
    tab: TabInfo?,
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit,
) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val private = tab?.isPrivate == true
    val barColor = if (private) Pocket.colors.privateBar else MaterialTheme.colorScheme.surface
    val content = if (private) Pocket.colors.onPrivateBar else MaterialTheme.colorScheme.onSurface
    CompositionLocalProvider(LocalContentColor provides content) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(barColor)
                .statusBarsPadding()
                .height(BarHeight)
                .padding(start = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(if (private) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                    .padding(start = 14.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = content),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                        autoCorrectEnabled = false,
                    ),
                    keyboardActions = KeyboardActions(onGo = { if (value.text.isNotBlank()) onSubmit(value.text) }),
                    modifier = Modifier
                        .weight(1f)
                        .focusRequester(focus),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterStart) {
                            if (value.text.isEmpty()) {
                                Text("Search or type URL", color = content.copy(alpha = 0.5f), style = MaterialTheme.typography.bodyLarge)
                            }
                            inner()
                        }
                    },
                )
                if (value.text.isNotEmpty()) {
                    IconButton(onClick = { onValueChange(TextFieldValue("")) }, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Rounded.Close, "Clear", Modifier.size(18.dp))
                    }
                }
            }
            TextButton(onClick = onCancel) { Text("Cancel", color = content) }
        }
    }
}

@Composable
fun SuggestionList(
    suggestions: List<Suggestion>,
    onPick: (Suggestion) -> Unit,
    onFill: (Suggestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        items(suggestions, key = { it.kind.name + it.url }) { s ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(s) }
                    .padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    when (s.kind) {
                        Suggestion.Kind.SEARCH -> Icons.Rounded.Search
                        Suggestion.Kind.URL -> Icons.Rounded.Public
                        Suggestion.Kind.BOOKMARK -> Icons.Rounded.Bookmark
                        Suggestion.Kind.HISTORY -> Icons.Rounded.History
                    },
                    null,
                    Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (s.kind == Suggestion.Kind.SEARCH) s.title else s.title.ifBlank { UrlUtils.displayText(s.url) },
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    val sub = when (s.kind) {
                        Suggestion.Kind.SEARCH -> "Search"
                        else -> UrlUtils.displayText(s.url)
                    }
                    Text(sub, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (s.kind != Suggestion.Kind.SEARCH) {
                    IconButton(onClick = { onFill(s) }) {
                        Icon(Icons.Rounded.NorthWest, "Edit this address", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------- find

@Composable
fun FindBar(state: FindState, onQuery: (String) -> Unit, onNext: (Boolean) -> Unit, onClose: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .statusBarsPadding()
            .height(BarHeight)
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = text,
            onValueChange = {
                text = it
                onQuery(it)
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onNext(true) }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (text.isEmpty()) Text("Find in page", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    inner()
                }
            },
        )
        if (state.query.isNotEmpty()) {
            Text(
                "${state.current}/${state.total}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp),
            )
        }
        IconButton(onClick = { onNext(false) }) { Icon(Icons.Rounded.KeyboardArrowUp, "Previous match") }
        IconButton(onClick = { onNext(true) }) { Icon(Icons.Rounded.KeyboardArrowDown, "Next match") }
        IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "Close find") }
    }
}

// ---------------------------------------------------------------------------------- progress

@Composable
fun ProgressLine(tab: TabInfo?) {
    val loading = tab != null && tab.loading && !tab.showingHome
    val target = if (loading) (tab!!.progress.coerceAtLeast(5) / 100f) else 1f
    val progress by animateFloatAsState(target, label = "progress")
    Box(Modifier.fillMaxWidth().height(2.dp)) {
        AnimatedVisibility(loading, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(progress)
                    .background(if (tab?.isWhatsApp == true) Pocket.colors.whatsApp else MaterialTheme.colorScheme.primary)
            )
        }
    }
}

// ---------------------------------------------------------------------------------- bottom bar

@Composable
fun BottomBar(
    tab: TabInfo?,
    canBack: Boolean,
    canForward: Boolean,
    tabCount: Int,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onBookmarks: () -> Unit,
    onDownloads: () -> Unit,
    onTabs: () -> Unit,
    onMenu: () -> Unit,
) {
    val private = tab?.isPrivate == true
    val onHomePage = tab == null || tab.showingHome
    val barColor = if (private) Pocket.colors.privateBar else MaterialTheme.colorScheme.surfaceContainerLow
    val content = if (private) Pocket.colors.onPrivateBar else MaterialTheme.colorScheme.onSurface
    CompositionLocalProvider(LocalContentColor provides content) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
                .background(barColor)
                .navigationBarsPadding()
                .height(64.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onHomePage) {
                NavItem("Home", onHome, selected = true) { Icon(Icons.Rounded.Home, null) }
                NavItem("Bookmarks", onBookmarks) { Icon(Icons.Rounded.BookmarkBorder, null) }
                NavItem("Downloads", onDownloads) { Icon(Icons.Rounded.Download, null) }
            } else {
                NavItem("Back", onBack, enabled = canBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                NavItem("Forward", onForward, enabled = canForward) { Icon(Icons.AutoMirrored.Rounded.ArrowForward, null) }
                NavItem("Home", onHome) { Icon(Icons.Rounded.Home, null) }
            }
            NavItem("Tabs", onTabs) {
                Box(
                    Modifier
                        .size(22.dp)
                        .border(1.8.dp, LocalContentColor.current, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (tabCount > 99) "∞" else tabCount.toString(),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            NavItem("Menu", onMenu) { Icon(Icons.Rounded.Menu, null) }
        }
    }
}

@Composable
private fun RowScope.NavItem(
    label: String,
    onClick: () -> Unit,
    selected: Boolean = false,
    enabled: Boolean = true,
    icon: @Composable () -> Unit,
) {
    val base = LocalContentColor.current
    val color = when {
        !enabled -> base.copy(alpha = 0.35f)
        selected -> MaterialTheme.colorScheme.primary
        else -> base.copy(alpha = 0.85f)
    }
    CompositionLocalProvider(LocalContentColor provides color) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(RoundedCornerShape(16.dp))
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(Modifier.size(26.dp), contentAlignment = Alignment.Center) { icon() }
            Spacer(Modifier.height(3.dp))
            Text(label, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------------------------- panels

@Composable
fun CrashedPanel(onReload: () -> Unit) {
    MessagePanel(
        title = "This page stopped working",
        body = "The page's process ended, possibly to free memory.",
        primary = "Reload" to onReload,
    )
}

@Composable
fun InsecurePanel(host: String, onBack: () -> Unit, onRetry: () -> Unit) {
    MessagePanel(
        title = "Connection isn't secure",
        body = "$host presented an invalid security certificate, so Pocket Browser didn't load it. Someone could be trying to intercept your data.",
        primary = "Go back" to onBack,
        secondary = "Try again" to onRetry,
        icon = Icons.Rounded.Warning,
    )
}

@Composable
private fun MessagePanel(
    title: String,
    body: String,
    primary: Pair<String, () -> Unit>,
    secondary: Pair<String, () -> Unit>? = null,
    icon: ImageVector? = null,
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .blockTouchesBelow()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            Icon(icon, null, Modifier.size(36.dp), tint = Pocket.colors.insecure)
            Spacer(Modifier.height(16.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            secondary?.let { (label, action) -> OutlinedButton(onClick = action) { Text(label) } }
            Button(onClick = primary.second) { Text(primary.first) }
        }
    }
}
