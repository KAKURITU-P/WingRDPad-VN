# WingRDPad VN

> 📖 日本語版はこちら / For the Japanese version, please see [README.ja.md](./README.ja.md).

A WingRDP-specific Input app specialized for visual novel (VN) controls on the LG Wing second screen.

It connects to the WingRDP Display local input server (`127.0.0.1:3390`) and sends key and mouse events as newline-delimited JSON.

## Features

- **VN controls screen**: a large Forward button, with ESC, Auto, and Backlog on the left
- **Mouse screen**: a trackpad with left/right click buttons at the bottom
- **Save / Load**: hold buttons that confirm after a 550 ms press (with progress; releasing early cancels)
- **Key assignments**: up to 3 slots for each of 5 actions
- **Presets**: save and switch key assignments as named presets
- **JSON export/import**: export and import settings and presets as JSON
- **Language**: follows the WingRDP Display language setting sent via `config.uiLanguage` (Japanese on Japanese devices; English otherwise)

## Screens and controls

### Status bar

| Indicator | Meaning |
| --- | --- |
| Green dot | Connected to WingRDP Display |
| Red dot | Disconnected or reconnecting |
| Gray dot | Connecting (initial state) |

The status bar contains Settings, Save, Load, and Mouse buttons. The preset switcher is in the row directly below the status bar.

### VN controls screen

| Button | Default assignment | Notes |
| --- | --- | --- |
| Forward | `Enter` | Large button on the right (distribution default preset) |
| ESC | `Esc` (fixed) | Not configurable in key assignments |
| Auto | `A` |  |
| Backlog | `R` | Tap to open; vertical flicks send `PageUp`/`PageDown` once per flick with this preset |
| Save | `S` | Status-bar button; hold for 550 ms to send |
| Load | `L` | Status-bar button; hold for 550 ms to send |

### Mouse screen

| Gesture | Action |
| --- | --- |
| 1-finger drag | Move cursor |
| 1-finger tap | Left click |
| 1-finger long press | Hold left button (dragging supported) |
| 2-finger tap | Right click |
| 2-finger drag | Scroll |
| Bottom-left half | Left click (hold to drag) |
| Bottom-right half | Right click (hold to drag) |

## Key assignments

In the Settings screen, up to three inputs can be assigned to each of these five actions:

- Save
- Load
- Auto
- Backlog
- Forward

Each slot uses a dropdown to choose its type:

| Type | Contents |
| --- | --- |
| None | Sends nothing |
| Letters / Numbers | One character, `A`–`Z` or `0`–`9` (lowercase is treated as uppercase) |
| System key | Enter, Space, Esc, Tab, Backspace, Delete, F1–F12, arrow keys, PageUp, PageDown, Home, End, Ctrl, Shift, Alt, mouse clicks, wheel up/down, etc. |

When modifiers such as Ctrl / Shift / Alt are included, events are sent in protocol order:

```text
modifier down → normal key down/up → modifier up
```

## Presets and JSON export/import

Key assignments can be saved as named presets.

- Changes are saved automatically to the selected preset
- New duplicates the current assignments
- Presets can be renamed, deleted, and switched (at least one preset is required)
- Switch presets from the row below the status bar ("Presets: <current name>")
- Built-in presets for サノバウィッチ, 天神乱漫, and ティンクル☆くるせいだーす are included
- The shipped Default preset contains the サノバウィッチ assignments (its name remains Default/既定)

Export can copy the JSON to the clipboard or save it to a file at a location you choose. The exported JSON contains all presets, including the selected one.

```json
{
  "app": "WingRDPad-VN",
  "version": 2,
  "activePreset": "Default",
  "presets": {
    "Default": {
      "forward": { "entries": [{ "sc": 28, "ext": false, "mouse": "none" }] },
      "backlog": { "entries": [{ "text": "R" }] },
      "auto": { "entries": [{ "text": "A" }] },
      "save": { "entries": [{ "text": "S" }] },
      "load": { "entries": [{ "text": "L" }] }
    }
  }
}
```

Import accepts the preset format above as well as the older flat assignment-only JSON format. JSON containing no known actions is rejected as invalid.

Entry formats:

| Type | Example |
| --- | --- |
| Letter / number | `{ "text": "E" }` |
| System key | `{ "sc": 63, "ext": false, "mouse": "none" }` |
| Mouse action | `{ "sc": 0, "ext": false, "mouse": "wheel_up" }` |

## Installation and usage

1. Download `WingRDPad-VN.apk` from [Releases](https://github.com/KAKURITU-P/WingRDPad-VN/releases/tag/V1.0.1)
2. Install it on your Android device
3. Start WingRDP Display and connect an RDP session
4. Start WingRDPad VN

On launch, the app connects to `127.0.0.1:3390` automatically. The status dot turns green when connected. If it is red, the WingRDP Display server may not be running or may have disconnected; the app retries automatically.

## Build

### Requirements

- JDK 17
- Android SDK 34 (`compileSdk` / `targetSdk` 34, `minSdk` 28)

If the Android SDK is not detected automatically, set `sdk.dir` in `local.properties` or set `ANDROID_HOME`.

### Release build

On Windows (PowerShell):

```powershell
.\gradlew.bat assembleRelease
```

Generated APK:

```text
build\outputs\apk\release\WingRDPad-VN.apk
```

Distribution builds are signed with the same official release signing key as WingRDP. Signing credentials are read from `WINGRDP_RELEASE_STORE_FILE`, `WINGRDP_RELEASE_STORE_PASSWORD`, `WINGRDP_RELEASE_KEY_ALIAS`, and `WINGRDP_RELEASE_KEY_PASSWORD` in `local.properties` (which is not tracked by Git). If signing is not configured, `assembleRelease` fails instead of silently producing a debug-signed APK. The development `assembleDebug` build remains debug-signed.

## Connection protocol

The app connects to the WingRDP Display local input server over TCP and sends newline-delimited JSON.

Destination: `127.0.0.1:3390`

Main events:

| Type | Example |
| --- | --- |
| hello | `{"t":"hello","app":"wingrdpad-vn","v":1,"displayTouch":true}` |
| key | `{"t":"key","sc":18,"down":true,"c":0,"s":0,"a":0,"w":0,"e":0}` |
| mouse | `{"t":"mouse","dx":10,"dy":-4}` |
| tap | `{"t":"tap","btn":"left"}` |
| btn | `{"t":"btn","btn":"right","down":true}` |
| scroll | `{"t":"scroll","dx":0,"dy":120}` |
| config (received) | `{"t":"config","v":1,"uiLanguage":"en","keyboardLayout":"","theme":"","cursorSpeed":1.0,"scrollSpeed":1.0,"naturalScroll":false,"scrollInertia":false}` |

The app applies cursor/scroll speed and natural scroll from `config`; `scrollInertia` is currently ignored by the VN trackpad.

## Directory structure

```text
src/main/java/com/kakuritu/wingrdpad/vn/
├── MainActivity.kt        UI construction, mode switching, key sending, preset management
├── SettingsScreen.kt      Settings screen, slot UI, JSON export/import entry points
├── MousePadView.kt        Trackpad and bottom click buttons
├── HoldProgressButton.kt  550 ms hold button
├── VnActionButton.kt      VN action buttons
├── BacklogButton.kt       Backlog button (tap / swipe)
├── ConnectionDot.kt       Connection status dot
├── LocaleHelper.kt        UI language received from WingRDP Display
├── PadClient.kt           TCP connection to WingRDP Display and auto-reconnect
├── EventJson.kt           Outgoing event JSON generation
├── KeyMapping.kt          Key assignment model and defaults
└── KeyCatalog.kt          Selectable key catalog
```

## Related projects

WingRDPad VN (Vol.1) is a child project of [WingRDP](https://github.com/KAKURITU-P/WingRDP), the parent project. WingRDP ships the Display app and the official Input app together and defines the input protocol/`config`; this app is a visual-novel-specialized custom Input client that connects over TCP.

Its sister project is [WingRDPad FX](https://github.com/KAKURITU-P/WingRDPad-FX) (Vol.2 / FLX UI), a freely arrangeable generic pad. Both custom Inputs are developed and released independently of WingRDP releases, while sharing the same official release signing key for distribution builds.

## License

WingRDPad VN is available under the [Apache License 2.0](LICENSE). In the app, open Settings and tap License to view the copyright notices and third-party license notices (WingRDP).

This project is optimized for visual novels while retaining protocol and design compatibility with the Input implementation in [WingRDP](https://github.com/KAKURITU-P/WingRDP). WingRDP itself is also licensed under the Apache License 2.0. For license-display purposes, WingRDP is treated as a third-party component / third-party license, and `LICENSE` contains copyright notices for both WingRDPad VN and WingRDP (third-party component).

## Notes

- This app does not work standalone; the WingRDP Display local input server must be running.
- The layout is designed for the LG Wing second screen.
- Public builds are signed with the same official key as WingRDP. Devices with the earlier debug-signed build must uninstall it once before updating.
- The side accent bars on the operation buttons were removed.
