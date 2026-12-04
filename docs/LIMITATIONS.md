# Known limitations

## WhatsApp

- **The interface is WhatsApp Web's desktop client, not the Android app.** WhatsApp does
  not offer a mobile web client: mobile browsers are redirected to `/mobile/` with a
  "use a computer" message (verified 2026-12-04). Pocket Browser therefore opens
  WhatsApp Web in desktop-site mode. A full Android-app look is not offered: it would mean
  restyling every WhatsApp screen through class names WhatsApp regenerates with each release,
  so it would break often.
- **Phone layout** (the default) rearranges WhatsApp Web into one pane at a time: the chat
  list, then the chat full-screen with a back arrow. It depends on WhatsApp Web's page
  structure (`#side`, `#main`), which WhatsApp can change. If the structure is not
  recognised, the tab falls back to the scaled two-pane layout, so WhatsApp stays usable.
  Back closes the chat with WhatsApp's own Escape shortcut. If WhatsApp ever ignores
  Escape, the chat stays open behind the list: messages arriving in it may be marked as read
  until you open another chat. The other *Layout width* options (600 / 720 / 900 px, screen
  width) show WhatsApp's normal two-pane layout, scaled.
- **Desktop-site mode is required.** It uses the same mechanism as Chrome's "Desktop site"
  option. WhatsApp could change how it treats such browsers at any time.
- **Linking on the same phone.** WhatsApp Web normally links by scanning a QR code with
  the phone running WhatsApp. On a single phone, use *Link with phone number instead* on
  the WhatsApp Web login screen and enter the code in the WhatsApp app.
- **Voice and video calls** are not available in WhatsApp Web in any browser (desktop
  apps only).
- **Notifications** are not WhatsApp's own. WebView has no Web Notifications API, so
  Pocket Browser only knows the unread *count* from the page title: it shows "N unread
  chats", without sender or message text. WhatsApp may still show its own "turn on
  notifications" banner, which cannot work in WebView.
- **Background delivery.** Android freezes and eventually kills background apps.
  Without *Keep connected in background*, unread alerts arrive only while the app process
  is running. With it on, a silent ongoing notification keeps the process alive, which
  costs battery. Some manufacturers (Xiaomi, Huawei, Oppo…) also need the app's battery
  restrictions removed by hand.
- **Downloaded file names.** WebView does not pass the page's `download` attribute to the
  browser. For `blob:` files, Pocket Browser looks for the matching `<a download>` link in the
  page and uses its name. If the page creates the link without adding it to the page, the
  name is generated (`WhatsApp-YYYYMMDD-HHMMSS.ext`). `data:` downloads always get a
  generated name.
- **Scaling side effects.** With the layout width above the screen width, WebView pop-ups
  that WebView draws natively (text-selection handles, `<select>` lists) can appear
  slightly offset. Choose *Screen width (no scaling)* to avoid this, at the cost of
  WhatsApp's layout overflowing horizontally.

## Browser

- **Engine.** Pages render with the phone's *Android System WebView*. Its version, and its
  bugs, come from Google Play updates, not from this app.
- **Profiles need WebView 121+.** On older WebView builds, private tabs are disabled and
  WhatsApp storage is not isolated from normal browsing. Settings › About shows the
  status.
- **No extensions, sync, or ad blocking.**
- **Search suggestions** come only from local history and bookmarks. No query is sent to a
  search provider until you submit it.
- **Theme for web pages.** On Android 12+ the app's light/dark choice is applied to
  web content through app-level night mode. On Android 10–11, web pages follow the
  system theme.
- **Suspended tabs** reload when reopened. Form input in them is lost, although
  back/forward history is kept while the app is running. After a restart, restored tabs
  reload their last URL only.
- **Download location** is fixed to the public *Download* folder (optionally the
  *Pocket Browser* subfolder). Android does not allow apps to pick arbitrary folders for
  DownloadManager downloads without extra permissions.
- **Release signing** uses the debug key unless you provide `keystore.properties` (see BUILD.md).
