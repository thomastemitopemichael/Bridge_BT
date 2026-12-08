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

## Shortcuts
Shortcuts tab -> "Edit" to change one, "+" to add one. Each shortcut is a key combo
(Ctrl/Shift/Alt/Win-Cmd + key), a media key, or a text snippet to type. Stored locally as JSON.

## Layout
- `hid/HidDescriptor.kt` - combined keyboard + mouse + media HID report descriptor
- `hid/HidService.kt` - foreground service, registers the HID profile, handles connections
- `hid/HidBridge.kt` - API the UI calls to send keys / mouse / media
- `hid/Keys.kt` - HID usage tables and US-layout char mapping
- `Shortcuts.kt` - editable shortcut model, defaults, persistence
- `ui/` - Connect, Keyboard, Touchpad, Shortcuts screens

## Notes
- Typing assumes the computer uses a US keyboard layout.
- Some phones/ROMs disable the HID device profile; the Connect screen will show an error.

## Build on GitHub Actions
1. Push this project to a GitHub repository (`local.properties` is git-ignored, so it is not uploaded).
2. Open the repo's **Actions** tab. The "Build Bridge_BT" workflow runs on every push, or run it by hand with **Run workflow**.
3. When it finishes, open the run and download the **Bridge_BT-debug-apk** artifact (a zip containing `app-debug.apk`).
4. Unzip it and install the APK on your phone (allow installs from unknown sources).
