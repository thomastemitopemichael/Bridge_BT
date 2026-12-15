# Bridge_BT

Turns an Android phone into a Bluetooth keyboard, touchpad and editable shortcut pad
using the platform `BluetoothHidDevice` profile (Android 9 / API 28+).

## Open & run
1. Open this folder in Android Studio (uses your Gradle 8.9 / AGP 8.5.2 / Kotlin 1.9.24 setup).
   Android Studio will fetch the Gradle wrapper from `gradle-wrapper.properties` on first sync.
2. Run on a **physical phone** (emulators have no Bluetooth HID device profile).

## Use
1. Connect tab -> grant permissions -> Start.
2. Tap "Discoverable", then on the computer: Bluetooth settings -> add device -> choose the phone.
   (Or pick an already-paired computer from the list and tap Connect.)
3. Keyboard / Touchpad / Shortcuts tabs now control the computer.
   The Bluetooth icon (top right in portrait, top of the side rail in landscape) opens the Connect screen.

## Keyboard
Keyboard tab has three modes (icons, top left): full PC keyboard, phone keyboard, and a text field
(compose then Send; has a Password mode with show/hide). Also: paste clipboard text, voice typing, rotate, full screen.
The PC keyboard follows the reference layout (Esc/F-row, number row, QWERTY, Shift row with arrow, bottom row with Alt Gr and Enter).
Shift/Ctrl/Alt/Alt Gr/Win: tap = next key only, long-press = lock; long-press Win = send Win alone.

## Settings (gear icon)
Theme color + dark mode, Solid/Outline style, full screen, touch vibrations, show keyboard on start,
mouse buttons (hidden/above/below), pointer + scroll speed, invert scroll, scroll bar, tap clicks.

## Connection
Connect screen (Bluetooth icon): Standard or Compatibility (BLE) mode, Fix connection (restart Bluetooth, reset connection).
The notification shows the connection state with Disconnect and Quit buttons.
Share text from any app to Bridge_BT to type it on the connected computer.
Long-press the launcher icon for Keyboard / Touchpad / Connect shortcuts.

## Shortcuts
Shortcuts tab -> "Edit" to change one, "+" to add one. Each shortcut is a key combo
(Ctrl/Shift/Alt/Win-Cmd + key), a media key, or a text snippet to type. Stored locally as JSON.

## Layout
- `hid/HidDescriptor.kt` - combined keyboard + mouse + media HID report descriptor
- `hid/HidService.kt` - foreground service, registers the HID profile, handles connections
- `hid/HidBridge.kt` - API the UI calls to send keys / mouse / media
- `hid/Keys.kt` - HID usage tables and US-layout char mapping
- `Shortcuts.kt` - editable shortcut model, defaults, persistence
- `hid/BleHidServer.kt` - Compatibility (BLE HID over GATT) mode
- `AppSettings.kt` - all saved settings; `AppShortcuts.kt` - launcher shortcuts
- `ui/` - Connect, Keyboard (QwertyKeyboard.kt), Touchpad, Settings, Shortcuts screens; Theme.kt holds colors/style

## Notes
- Typing assumes the computer uses a US keyboard layout.
- Some phones/ROMs disable the HID device profile; the Connect screen will show an error.

## Build on GitHub Actions
Workflow: `.github/workflows/android.yml` (adapted from the ARDROID2 template).

1. Push the whole project to GitHub (make sure `.github/`, `app/`, `gradle/` are at the repo root; `local.properties` is git-ignored).
2. **Actions -> Build Bridge_BT Debug APK** runs on every push, or use **Run workflow**.
3. Download the **Bridge_BT-debug-apk** artifact (or the APK from the repo's **Releases** page) and install `app-debug.apk`.

What the workflow does: prepares a debug keystore, accepts SDK licences, runs the exact Gradle version from
`gradle-wrapper.properties` (8.9) on JDK 17, builds with an auto-increasing versionCode, verifies the APK
(package id, version, signature), and prints the last 80 Gradle log lines in the run summary if the build fails.

Optional: to keep the same signing key across runs (so new APKs install over old ones), add repo secret
`DEBUG_KEYSTORE_BASE64` (base64 of your debug.keystore). Without it, each run uses a fresh key.
