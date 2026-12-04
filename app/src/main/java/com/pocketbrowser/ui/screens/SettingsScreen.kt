package com.pocketbrowser.ui.screens

import android.content.Intent
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pocketbrowser.BuildConfig
import com.pocketbrowser.core.SearchEngine
import com.pocketbrowser.data.db.SitePermissionEntity
import com.pocketbrowser.data.repo.SitePermission
import com.pocketbrowser.data.settings.HomepageMode
import com.pocketbrowser.data.settings.Settings
import com.pocketbrowser.data.settings.ThemeMode
import com.pocketbrowser.data.settings.WhatsAppLayout
import com.pocketbrowser.ui.BrowserViewModel
import com.pocketbrowser.ui.components.EmptyState
import com.pocketbrowser.ui.components.PageHeader
import com.pocketbrowser.ui.components.SectionLabel
import com.pocketbrowser.web.DownloadController
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(vm: BrowserViewModel, s: Settings, onSiteSettings: () -> Unit, onClearData: () -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    var choice by remember { mutableStateOf<ChoiceDialog?>(null) }
    var confirmWhatsAppReset by remember { mutableStateOf(false) }
    var editHomepage by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        PageHeader("Settings", onBack)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                SectionLabel("Appearance")
                ValueRow("Theme", s.theme.label) {
                    choice = ChoiceDialog("Theme", ThemeMode.entries.map { it.label }, s.theme.ordinal) { vm.setTheme(ThemeMode.entries[it]) }
                }
                SwitchRow("Darken websites", "Apply a dark style to sites that have no dark theme", s.darkenWebsites, vm::setDarkenWebsites)

                SectionLabel("Search & home")
                ValueRow("Search engine", s.searchEngine.label) {
                    choice = ChoiceDialog("Search engine", SearchEngine.entries.map { it.label }, s.searchEngine.ordinal) {
                        vm.setSearchEngine(SearchEngine.entries[it])
                    }
                }
                ValueRow(
                    "Home button opens",
                    if (s.homepageMode == HomepageMode.BUILT_IN) "Pocket home page" else s.customHomepageUrl.ifBlank { "Custom page" },
                ) { editHomepage = true }
                SwitchRow("WhatsApp on home page", null, s.showWhatsAppShortcut, vm::setShowWhatsAppShortcut)
                SwitchRow("Quick access shortcuts", null, s.showQuickLinks, vm::setShowQuickLinks)
                SwitchRow("Bookmarks on home page", null, s.showBookmarks, vm::setShowBookmarks)
                SwitchRow("Recently visited on home page", null, s.showRecent, vm::setShowRecent)

                SectionLabel("WhatsApp")
                ValueRow("Layout width", s.whatsAppLayout.label) {
                    choice = ChoiceDialog(
                        "WhatsApp layout width",
                        WhatsAppLayout.entries.map { it.label },
                        s.whatsAppLayout.ordinal,
                        note = "WhatsApp Web is built for computer screens and needs about 600 px. Pocket Browser lays it out at the chosen width and scales it to fit your screen. Wider = more visible, smaller text.",
                    ) { vm.setWhatsAppLayout(WhatsAppLayout.entries[it]) }
                }
                TextZoomRow(s.whatsAppTextZoom, vm::setWhatsAppTextZoom)
                SwitchRow(
                    "Unread notifications",
                    "Alert when WhatsApp's unread count goes up while you're elsewhere",
                    s.whatsAppNotifications, vm::setWhatsAppNotifications,
                )
                SwitchRow(
                    "Keep connected in background",
                    "Shows a silent ongoing notification so Android doesn't freeze WhatsApp. Uses more battery.",
                    s.whatsAppKeepAlive, vm::setWhatsAppKeepAlive,
                )
                SwitchRow("Keep WhatsApp tab", "Always keep a pinned WhatsApp tab", s.keepWhatsAppTab, vm::setKeepWhatsAppTab)
                SwitchRow("Open WhatsApp at start", null, s.openWhatsAppOnStart, vm::setOpenWhatsAppOnStart)
                ActionRow("Sign out of WhatsApp on this device", "Deletes WhatsApp's separate cookies and storage", danger = true) {
                    confirmWhatsAppReset = true
                }

                SectionLabel("Startup")
                SwitchRow("Restore tabs", "Reopen your tabs when the app starts", s.restoreSession, vm::setRestoreSession)

                SectionLabel("Privacy & security")
                SwitchRow("JavaScript", "Turning this off breaks many sites (WhatsApp always keeps it on)", s.javascriptEnabled, vm::setJavascript)
                SwitchRow("Allow cookies", null, s.acceptCookies, vm::setAcceptCookies)
                SwitchRow("Block third-party cookies", "Stops cross-site tracking cookies", s.blockThirdPartyCookies, vm::setBlockThirdPartyCookies)
                SwitchRow("Block pop-ups", "Allow only windows opened by a tap", s.blockPopups, vm::setBlockPopups)
                ActionRow("Site settings", "Camera, microphone and location permissions per site", onClick = onSiteSettings)
                ActionRow("Clear browsing data", "History, cookies, cache", onClick = onClearData)

                SectionLabel("Sites")
                SwitchRow("Request desktop sites", "Default for new tabs", s.desktopModeDefault, vm::setDesktopModeDefault)

                SectionLabel("Downloads")
                SwitchRow(
                    "Save in “${DownloadController.SUBFOLDER}” folder",
                    if (s.downloadSubfolder) "Download/${DownloadController.SUBFOLDER}" else "Download",
                    s.downloadSubfolder, vm::setDownloadSubfolder,
                )

                SectionLabel("Default browser")
                ActionRow("Set as default browser", "Open Android's default-apps settings") {
                    try {
                        context.startActivity(Intent(AndroidSettings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
                    } catch (_: Exception) {
                        context.startActivity(Intent(AndroidSettings.ACTION_SETTINGS))
                    }
                }

                SectionLabel("About")
                InfoRow("Pocket Browser", "${BuildConfig.VERSION_NAME} · no analytics, no telemetry")
                InfoRow("Web engine", vm.webViewVersion())
                InfoRow(
                    "Profile isolation",
                    if (vm.multiProfile) "Separate WhatsApp and private storage: supported"
                    else "Not supported by this WebView — update Android System WebView",
                )
            }
        }
    }

    choice?.let { c ->
        AlertDialog(
            onDismissRequest = { choice = null },
            title = { Text(c.title) },
            text = {
                Column {
                    c.note?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                    }
                    c.options.forEachIndexed { i, label ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(selected = i == c.selected, role = Role.RadioButton) {
                                    c.onPick(i)
                                    choice = null
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = i == c.selected, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(label)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { choice = null }) { Text("Close") } },
        )
    }

    if (confirmWhatsAppReset) {
        AlertDialog(
            onDismissRequest = { confirmWhatsAppReset = false },
            title = { Text("Sign out of WhatsApp?") },
            text = {
                Text(
                    "This deletes the WhatsApp tab's cookies and storage on this phone. You'll need to link the device again. " +
                        "It does not delete your chats from WhatsApp; to remove this device fully, also check Linked devices in the WhatsApp app."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmWhatsAppReset = false
                    vm.resetWhatsApp()
                }) { Text("Sign out", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmWhatsAppReset = false }) { Text("Cancel") } },
        )
    }

    if (editHomepage) {
        var custom by remember { mutableStateOf(s.homepageMode == HomepageMode.CUSTOM_URL) }
        var url by remember { mutableStateOf(s.customHomepageUrl) }
        val valid = url.startsWith("https://") || url.startsWith("http://")
        AlertDialog(
            onDismissRequest = { editHomepage = false },
            title = { Text("Home button") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth().selectable(!custom) { custom = false }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = !custom, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text("Pocket home page")
                    }
                    Row(Modifier.fillMaxWidth().selectable(custom) { custom = true }, verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = custom, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text("Custom web page")
                    }
                    if (custom) {
                        OutlinedTextField(
                            url, { url = it.trim() },
                            label = { Text("https://…") }, singleLine = true,
                            isError = url.isNotEmpty() && !valid,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !custom || valid, onClick = {
                    vm.setHomepageMode(if (custom) HomepageMode.CUSTOM_URL else HomepageMode.BUILT_IN)
                    if (custom) vm.setCustomHomepage(url)
                    editHomepage = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editHomepage = false }) { Text("Cancel") } },
        )
    }
}

private class ChoiceDialog(
    val title: String,
    val options: List<String>,
    val selected: Int,
    val note: String? = null,
    val onPick: (Int) -> Unit,
)

@Composable
private fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ValueRow(title: String, value: String, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
}

@Composable
private fun ActionRow(title: String, subtitle: String? = null, danger: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InfoRow(title: String, value: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TextZoomRow(value: Int, onChange: (Int) -> Unit) {
    var slider by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Text size", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text("${slider.roundToInt()}%", color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = slider,
            onValueChange = { slider = (it / 5).roundToInt() * 5f },
            onValueChangeFinished = { onChange(slider.roundToInt()) },
            valueRange = 70f..160f,
        )
    }
}

// ---------------------------------------------------------------------------------- site settings

@Composable
fun SiteSettingsScreen(
    entries: List<SitePermissionEntity>,
    onToggle: (SitePermissionEntity) -> Unit,
    onReset: (SitePermissionEntity) -> Unit,
    onBack: () -> Unit,
) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        PageHeader("Site settings", onBack)
        Text(
            "Sites ask before using your camera, microphone or location. Your answers are listed here. Private tabs ask every time and are not remembered.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        if (entries.isEmpty()) EmptyState("No site permissions saved")
        val grouped = entries.groupBy { it.origin }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            grouped.forEach { (origin, perms) ->
                item(key = origin) {
                    SectionLabel(origin.removePrefix("https://"))
                }
                items(perms, key = { it.origin + it.type }) { e ->
                    val label = runCatching { SitePermission.valueOf(e.type).label }.getOrDefault(e.type)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(label, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (e.allowed) "Allowed" else "Blocked",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (e.allowed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = e.allowed, onCheckedChange = { onToggle(e) })
                        TextButton(onClick = { onReset(e) }) { Text("Reset") }
                    }
                }
                item(key = "$origin-div") { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(top = 8.dp)) }
            }
        }
    }
}
