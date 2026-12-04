# Pocket Browser

A small native Android browser (Kotlin, Jetpack Compose, Android System WebView) built
around one main job: using **WhatsApp Web** comfortably on a phone, next to normal
mobile browsing.

- Package: `com.pocketbrowser.app` (debug build: `com.pocketbrowser.app.debug`)
- Min Android 10 (API 29), target API 36, compiled against API 37.1
- No analytics, no telemetry, no third-party SDKs, no network calls of its own

## Features

**Browsing**
- Address/search bar with HTTPS lock / "not secure" indicator, local suggestions from history and bookmarks (nothing is sent to a suggestion server)
- Six selectable search engines (Google, DuckDuckGo, Bing, Brave, Startpage, Ecosia)
- Labelled bottom bar: Home / Bookmarks / Downloads / Tabs / Menu on the home page, Back / Forward / Home / Tabs / Menu on web pages; reload/stop and bookmark star in the address bar
- Built-in home page: planet logo header with private-tab and menu buttons, search pill with voice search (system speech recogniser), quick-access tiles with WhatsApp first (unread badge; add / long-press to remove), recently visited and bookmarks cards, privacy summary; each section switchable
- Purple-on-black design with a light theme counterpart
- Custom home page URL option
- Tabs: grid switcher with page previews, close (with Undo), long-press-drag reorder, pin/unpin, reopen closed tab, session restore
- Private tabs in an isolated throwaway WebView profile (no history, no session save, screenshots blocked, wiped when the last private tab closes)
- Desktop-site toggle per tab (desktop UA + client hints + 980 px layout)
- Find in page, share, fullscreen video, file uploads, downloads (http, `data:` and `blob:`)
- Site permissions (camera, microphone, location, protected media) with per-site memory and a management screen
- Cookie controls (allow cookies, block third-party cookies), JavaScript toggle, pop-up blocking, Safe Browsing on
- Clear browsing data (history, cookies & site data, cache, download list, permissions)
- Light / dark / system theme, optional "darken websites"
- Can be set as the default browser; launcher shortcuts for WhatsApp, new tab, private tab

**WhatsApp**
- A dedicated, pinned WhatsApp tab loading the official `https://web.whatsapp.com`
- Its own persistent WebView profile: cookies, IndexedDB, service workers and cache are separate from normal browsing and private tabs, and survive restarts
- Links clicked inside WhatsApp open in normal tabs, so other sites never touch WhatsApp's storage
- Phone layout (default): chat list full-screen, tap a chat to open it full-screen, back arrow (or the back gesture) returns to the list
- Or the scaled two-pane layout (600 / 720 / 900 px or screen width), plus a text-size slider
- Camera / microphone permissions (voice notes), file uploads, media/document downloads, audio playback
- Unread-count notifications, optional "keep connected in background" mode
- "Sign out on this device" wipes only the WhatsApp profile

See [docs/LIMITATIONS.md](docs/LIMITATIONS.md) for what WhatsApp Web can and cannot do inside a phone WebView. In short, WhatsApp only serves its desktop web client, so the WhatsApp tab shows that interface, scaled to fit. It is not the Android app's interface.

## Documents

- [BUILD.md](BUILD.md): build, sign and install
- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md): modules, data flow, key decisions
- [docs/LIMITATIONS.md](docs/LIMITATIONS.md): known limitations
- [docs/TESTING.md](docs/TESTING.md): what was tested and how

## Project layout

```
app/src/main/java/com/pocketbrowser/
  PocketApp.kt, AppContainer.kt, MainActivity.kt   app entry, manual DI
  core/        URL parsing, search engines, desktop user agent
  data/db      Room entities + DAOs (history, bookmarks, shortcuts, permissions, session, downloads)
  data/settings DataStore-backed settings
  data/repo    repositories
  web/         WebView integration: profiles, clients, downloads, permissions bridge,
               WhatsApp notifier + keep-alive service, scaled container, favicon cache
  browser/     TabManager (tabs + WebView pool + session), tab model
  ui/          Compose UI: ViewModel, root, browser chrome, home, tabs, screens, theme
```
