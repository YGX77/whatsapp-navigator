# Building Pocket Browser

## Requirements

| Tool | Version used |
|---|---|
| JDK | 21 (Microsoft OpenJDK 21.0.13) |
| Android SDK platform | android-37.1 |
| Android build-tools | 36.0.0 |
| Gradle | 9.7.0 (wrapper included) |
| Android Gradle Plugin | 9.5.3 |
| Kotlin | 2.4.21 (AGP built-in Kotlin) |

`local.properties` must point at the SDK, e.g. `sdk.dir=C:/Users/<you>/AppData/Local/Android/Sdk`
(or set `ANDROID_HOME`).

## Build

```powershell
.\gradlew.bat :app:assembleDebug
```

```powershell
.\gradlew.bat :app:assembleRelease
```

Outputs:

- `app/build/outputs/apk/debug/app-debug.apk`: debuggable, WebView remote debugging on, installs as `com.pocketbrowser.app.debug` next to the release build
- `app/build/outputs/apk/release/app-release.apk`: R8-minified and resource-shrunk (about 3 MB)

## Release signing

Without a keystore, the release APK is signed with the local **debug key**, so it can be
installed for testing but should not be distributed. To sign properly:

1. Create a keystore once:
   ```powershell
   keytool -genkeypair -v -keystore release-keystore.jks -alias pocket -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Create `keystore.properties` in the project root (it is git-ignored):
   ```
   storeFile=release-keystore.jks
   storePassword=…
   keyAlias=pocket
   keyPassword=…
   ```
3. Run `assembleRelease` again.

## Install on a phone

1. On the phone: Settings › About phone › tap *Build number* 7 times, then Settings › System › Developer options › enable **USB debugging**.
2. Connect it over USB and accept the "Allow USB debugging" prompt.
3. Install:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r app\build\outputs\apk\release\app-release.apk
   ```

Alternatively copy the APK to the phone and open it (allow "Install unknown apps" for your file manager).

Debug and release builds have different package names, but their signatures also differ. To swap an installed release build for one signed with a different key, uninstall it first.

## Debugging

The debug build enables WebView remote debugging: open `chrome://inspect` in a desktop
Chromium browser with the phone connected to inspect any tab, including WhatsApp.
