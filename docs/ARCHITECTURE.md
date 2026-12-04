# Architecture

## Overview

Single Gradle module, layered by package, MVVM with unidirectional state:

```
 Compose UI (ui/*)  ──events──▶  BrowserViewModel  ──calls──▶  TabManager (browser/)
        ▲                              │                         │   owns WebViews
        └──────── StateFlows ◀─────────┘◀──── StateFlows ────────┘
                                       │
                                       ├─ repositories (data/repo) ─ Room (data/db)
                                       └─ SettingsRepository ─ DataStore
```

`AppContainer` is a hand-written dependency container created in `PocketApp`. There is no
DI framework, navigation library or image loader, to keep the APK and startup small.

## Process-scoped engine

`TabManager` lives in the `Application`, not in an Activity or ViewModel. It owns every tab
and WebView, so:

- the WhatsApp tab stays connected when the Activity is closed and reopened (for example
  from a notification);
- WebViews are created with a `MutableContextWrapper` whose base is switched to the
  current Activity (`attachActivity` / `detachActivity`), so dialogs, `<select>` pop-ups and
  the file picker work without leaking an old Activity;
- the Activity handles configuration changes itself (`configChanges` in the manifest), so
  rotation and theme switches never reload pages.

The Compose UI embeds one `FrameLayout` (`TabManager.host`) through `AndroidView`; the
active tab's container is swapped into it.

`ActivityBridge` connects the engine to the Activity for things only an Activity can do:
runtime permission requests, the file chooser, launching other apps, and the site
permission prompt (exposed as a `StateFlow` the UI renders as a dialog).

## Tabs and memory

- `TabInfo` is an immutable snapshot per tab (`StateFlow<List<TabInfo>>`).
- A tab gets a WebView only when it is shown (or for WhatsApp, at startup).
- Live WebViews are limited to the visible tab, WhatsApp, and 2 most-recently-used
  others (`MAX_BACKGROUND_LIVE`). Older tabs are *suspended*: `WebView.saveState` keeps
  back/forward history in memory and the WebView is destroyed. They come back on selection.
- `onTrimMemory` suspends all background tabs except WhatsApp.
- Renderer crashes or kills are handled in `onRenderProcessGone`. The tab shows a "Reload"
  panel instead of the app crashing.
- When the app goes to the background, non-WhatsApp WebViews are paused. JavaScript
  timers are paused process-wide unless WhatsApp needs to keep running for notifications.
- Session (non-private tabs, order, pin state, selection) is saved to Room with a 400 ms
  debounce. Thumbnails are small JPEGs in the cache directory.

## Storage isolation (profiles)

`ProfileManager` uses the AndroidX WebView **multi-profile** API (WebView 121+):

| Tab kind | Profile | Lifetime |
|---|---|---|
| Normal | `Default` | persistent |
| WhatsApp | `pocket_whatsapp` | persistent, separate cookies / IndexedDB / cache / service workers |
| Private | `pocket_private` | deleted when the last private tab closes and at every launch |

Links that WhatsApp opens (`target=_blank`) are captured with a throwaway WebView *in
the WhatsApp profile* and reopened as normal tabs. Top-level navigation away from
`*.whatsapp.com` also opens a normal tab. Other sites therefore never run in WhatsApp's
storage.

If the device's WebView does not support profiles, private tabs are disabled and the UI
says so. The About section of Settings shows whether isolation is active.

## WhatsApp layout decision

Measured on 2026-12-04 (see TESTING.md):

- `web.whatsapp.com` sends mobile user agents to `/mobile/`, a page telling the user to
  use a computer. There is no mobile web client.
- It sniffs the user agent (non-standard tokens get an "update Chrome" page).
- Its meta viewport is `width=device-width` and the app wrapper has `min-width: 580px`.

So the WhatsApp tab uses **desktop-site mode** (the same mechanism as Chrome's
"Desktop site" checkbox: a desktop Chrome-on-Linux UA built from the installed WebView's
real version, plus matching client hints). It also uses **native view scaling**:
`ScaledWebViewContainer` lays the WebView out at N CSS px (600 by default) and applies a
`View` scale so it fits the screen. Touch input is mapped through the view transform by
the standard `ViewGroup` dispatch.

### Phone layout (default)

*Settings › WhatsApp › Layout width › Phone* adds a one-pane layout on top of the above:

- `web/WhatsAppPhoneLayout.kt` registers `assets/whatsapp_phone.js` as a document-start script
  (`WebViewCompat.addDocumentStartJavaScript`) for the origin `https://web.whatsapp.com` only,
  in the WhatsApp tab only.
- The script finds the chat list (`#side`), the open chat (`#main`) and their common pane
  container by structure, not by WhatsApp's generated class names. It then shows one pane at
  a time and adds a back arrow to the chat header. WhatsApp opens Archived, new chat and
  similar panels, and the photo/video preview, in see-through overlay layers that are split
  like its two columns. The script stretches the list part of a layer over the list view and
  the chat part over the chat view, and removes the column borders. Icons are recognised by
  their `<svg><title>` names (`ic-close`, `ic-arrow-back`…), which WhatsApp uses since 2026. It changes CSS and attributes only. It reads
  no messages, makes no requests and does not touch authentication or WhatsApp's data.
- It reports the visible pane (`list`, `panel` over the list, `chat`, `drawer` over the chat, `none`) to the app over a
  `WebMessageListener` limited to the same origin. While the pane is `none` (login, loading,
  or the structure was not recognised), the tab keeps the scaled 600 px layout. Once the
  chat list shows, the tab switches to the screen width.
- Back (the arrow, the bottom bar or the system gesture) sends a real Escape key to the
  WebView. WhatsApp Web closes the chat or side panel itself. If the chat stays open, the
  script shows the chat list anyway.

## Downloads

`DownloadController`:

- `http(s)`: Android `DownloadManager`, with the tab profile's cookies and UA.
- `data:`: decoded and written via `MediaStore.Downloads`.
- `blob:` (WhatsApp media and documents): `DownloadManager` cannot fetch blob URLs. When
  the user triggers such a download, a generic helper reads that one blob in chunks and
  streams it back through an `addWebMessageListener` channel guarded by a one-time random
  token. This is the browser's own download implementation, the same for every site. It
  does not alter page behaviour.

Files go to `Download/Pocket Browser` (or `Download`) with no storage permission needed.

## Notifications

Android WebView does not implement the Web Notifications API. `WhatsAppNotifier` reads
the unread count WhatsApp already writes into the page title (`(3) WhatsApp`), which is
ordinary tab-title behaviour, and posts a local notification when it rises while
WhatsApp isn't on screen. An opt-in foreground service (`WhatsAppKeepAliveService`, type
`specialUse`) stops Android from freezing the process so this keeps working in the
background.

## Security defaults

- File and content URL access in WebView disabled, mixed content blocked (platform default)
- TLS errors always cancel the load (`handler.cancel()`), with a full-page warning
- Safe Browsing enabled
- `intent://` links are sanitised (`BROWSABLE`, no component/selector) and need a user gesture
- External schemes (`tel:`, `mailto:`, …) open only on a user gesture or redirect
- Address-bar input only loads `http`/`https`; `javascript:`/`file:`/`data:` typed there become searches
- Backups and device transfer of app data are disabled (WhatsApp session and history stay on the device)
- WebView remote debugging only in debug builds

## Main files

| File | Role |
|---|---|
| `browser/TabManager.kt` | tabs, WebView pool, navigation, popups, session, thumbnails |
| `web/TabClients.kt` | `WebViewClient` / `WebChromeClient` per tab |
| `web/ProfileManager.kt` | multi-profile isolation |
| `web/ScaledWebViewContainer.kt` | WhatsApp / desktop layout scaling |
| `web/DownloadController.kt` | downloads |
| `web/ActivityBridge.kt` | permissions, file chooser, external apps |
| `web/WhatsAppNotifier.kt`, `web/WhatsAppKeepAliveService.kt` | unread alerts |
| `ui/BrowserViewModel.kt` | UI state and actions |
| `ui/PocketRoot.kt` | root composition, overlays, dialogs, back handling |
