# Testing results

Only results that were actually observed are listed. Anything not yet run says so.

## 1. Build (2026-12-04, Windows 11, JDK 21, Gradle 9.7.0, AGP 9.5.3)

| Check | Result |
|---|---|
| `assembleDebug` | ✅ succeeds, 0 errors (deprecation warnings only) |
| `assembleRelease` (R8 + resource shrinking) | ✅ succeeds |
| Debug APK size | 69.8 MB (unminified Compose + Material icons) |
| Release APK size | 3.1 MB |

## 2. WhatsApp Web behaviour (desk research before implementation)

Tested with a real Chromium browser on 2026-12-04:

| Browser identity | Result |
|---|---|
| Android Chrome UA, 375×812 mobile viewport | Redirected to `web.whatsapp.com/mobile/`: "Use WhatsApp Web by going to web.whatsapp.com from a browser on your computer." |
| Desktop Chromium with a non-standard UA token | "WhatsApp works with Google Chrome 100+ … update Chrome" (UA sniffing) |
| Desktop Chromium | Meta viewport `width=device-width,initial-scale=1,maximum-scale=2`, `.app-wrapper` has `min-width: 580px`, `min-height: 768px` |

Conclusion: no mobile web layout exists. This led to desktop-site mode and native scaling
(see ARCHITECTURE.md).

## 3. On-device testing (2026-12-04)

**Device:** POCO X5 Pro 5G (22101320G), Android 14 (API 34), HyperOS 2.0,
Android System WebView 158.0.8127.92. Connected over USB with adb.

**Method.** HyperOS blocks adb input injection unless *USB debugging (Security settings)* is
on, so taps could not be scripted. Pages were opened with Android intents (`VIEW`, the
app's own shortcut actions). Page state was read and page-side actions triggered through
WebView DevTools (debug build). Screens were captured with `screencap`.

### Results

| Check | Result |
|---|---|
| Release APK installs and cold-starts | ✅ cold start 1.6 s (`am start -W`, `TotalTime 1620`) |
| Home page (dark theme) | ✅ search, WhatsApp card, quick-access tiles render correctly |
| HTTPS page | ✅ lock icon, reload button, page renders |
| HTTP page (neverssl.com) | ✅ loads, address bar shows the "not secure" warning icon |
| Certificate error (expired.badssl.com) | ✅ load cancelled, full-page warning shown |
| Links from other apps (`VIEW` intent), several in a burst during cold start | ✅ each opens a tab (after fix 2) |
| Session restore after force-stop | ✅ all 8 tabs and the active tab restored |
| Private tab | ✅ opens; window has `FLAG_SECURE` (screenshot comes back empty) |
| Return from background after memory trim, then open a link | ✅ page loads (after fix 1) |
| Download: http file (PDF) | ✅ via DownloadManager to `Download/Pocket Browser/dummy.pdf` |
| Download: `blob:` file | ✅ saved via MediaStore; uses the link's `download` name (after fix 3), `../` stripped |
| Download: `data:` URL | ✅ saved (generated file name) |
| WhatsApp tab | ✅ official login page; layout width 600 CSS px, no horizontal overflow; desktop UA, `userAgentData.mobile = false`; "Log in with phone number" present |
| Crashes / ANRs during the session | ✅ none in the crash buffer or logcat |
| Memory, release build, WhatsApp + 2 tabs | App process 120 MB PSS. WhatsApp's renderer process uses about 200 MB RSS on top. |
| Memory, debug build, 11 tabs (3 live WebViews) | App process 158 MB PSS |

### Bugs found on the device and fixed

1. **Pages stuck at ~10 % after returning from the background.** `WebView.pauseTimers()` is
   process-wide. If every WebView had been destroyed while in the background, nothing called
   `resumeTimers()`, so new WebViews started frozen. `TabManager` now tracks the paused state
   and resumes timers on the first WebView it creates.
2. **Links lost during startup.** Only one pending intent was kept before the tab engine was
   ready, so a second link replaced the first. They are now queued.
3. **Generated names for `blob:` downloads.** The download helper now takes the name from the
   page's matching `<a download>` link when there is one, sanitised to a plain file name.
4. Earlier in the session: black text on dark surfaces (missing `Surface` at the root) and a
   doubled circle behind tile letters. Both fixed.

### Not tested on the device

These need taps on native UI (blocked by HyperOS) or the user's own WhatsApp account:

- [ ] WhatsApp linking, sending text, photos, documents, voice notes, media download. Linking
      must be done by the account owner with *Log in with phone number*.
- [ ] WhatsApp login persisting across force-stop and reboot (needs a linked account)
- [ ] WhatsApp storage isolation check against a normal tab (needs a linked account)
- [ ] Unread notification in the background, with and without keep-alive
- [ ] Tab switcher gestures: drag to reorder, close + undo, pin
- [ ] Address-bar typing and suggestions, find in page, share, fullscreen video, file upload
- [ ] Theme switching, settings persistence, bookmarks and history screens
- [ ] Camera / microphone permission prompts

To run these yourself: enable *Developer options › USB debugging (Security settings)* (lets
adb send taps), or test by hand with the checklist above.

## 4. WhatsApp phone layout (2026-12-04)

| Check | Result |
|---|---|
| Script logic on a mock two-pane page (392 px viewport, desktop Chromium) | ✅ list → chat → contact-info panel → back to chat → back to list; also when Escape does not close the chat; a status change ("typing…") does not reopen a hidden chat; tapping the hidden chat reopens it |
| On the phone, logged out | ✅ script injected only into the WhatsApp tab; login page keeps the scaled 600 px layout, "Log in with phone number" visible |
| On the phone, mock chat list mounted in the logged-out WhatsApp page | ✅ tab switches to screen width (392 CSS px) when the list appears; open chat fills the screen with a back arrow; the bottom-bar back button becomes active; the arrow sends a real Escape key and the list returns |
| Real account, first try (owner's screenshots) | ❌ Archived opened as a narrow column over the previous chat; the photo/video preview showed in the right third; two vertical lines over the chat |
| Cause (page structure read on the device, no message content) | Archived, new chat and the media preview open in absolutely positioned overlay layers split like the desktop columns (64 px + ~177 px), with 1 px borders. Icons are `<svg><title>` names now, so close buttons were not recognised. The Archived button also matched the "reopen hidden chat" rule. |
| Real account, after the fix | ✅ chat list full screen; Archived fills the screen, no lines; back (Escape) closes Archived. Opening a chat on the owner's account was not done by the tester; the conversation view and the media preview after the fix still need the owner's check. |
| Mock page after the fix | ✅ media preview covers the chat at full width with no borders; back closes it and returns to the chat; back from contact info returns to the chat; back from a chat returns to the list |
