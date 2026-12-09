# SlideOS

A custom Android home screen with a black, glassy look. It also includes:

- **Launcher**: clock and weather, app pages you swipe between, app search.
- **Control sheet**: swipe up for Wi-Fi, Bluetooth, torch, rotation lock, Do Not Disturb, brightness and volume (they change the real phone settings), music controls and an assistant box. Swipe sideways to switch to **Multitask** (recent apps).
- **Notification shade**: swipe down on the home screen for quick buttons and your real notifications (open, dismiss, action buttons, inline reply).
- **Lock screen**: clock, weather and music on top of the normal Android lock. Swipe up unlocks with your usual face/PIN, so security is unchanged.
- **Keyboard**: a matching on-screen keyboard (letters, symbols, emoji, paste, auto-capitals, double-space for a full stop, slide on the space bar to move the cursor).

![Keyboard](docs/keyboard.png)

## Build and install

Needs the Android SDK (build-tools 36.1.0, platform android-34) and JDK 21. No Gradle.

```bash
./build.sh     # makes SlideOS.apk (creates a local signing key on first run)
./install.sh   # installs over adb, grants access and sets it as the home screen
```

To use the keyboard: Settings → System → Languages & input → On-screen keyboard → turn on "SlideOS keyboard", then pick it.

To go back to your old home screen: Settings → Apps → Default apps → Home app.

The UI is plain HTML/CSS/JS in `assets/` shown in a WebView; the Java in `src/` connects it to Android.
