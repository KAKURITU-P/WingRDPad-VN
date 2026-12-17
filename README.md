# WingRDPad VN

[日本語](README.ja.md) | [Portal](https://kakuritu-p.github.io/W2IN-Family/)

A WingRDP custom Input app built for visual novel controls on the LG Wing second screen. It gives you VN-friendly buttons (forward, auto, backlog, save/load, ESC) and a mouse screen without building a layout yourself.

- **Good for**: LG Wing + WingRDP users who want a ready-made visual-novel control pad.
- **What you get**: VN control screen, mouse screen, key reassignment presets, and JSON export/import.

## Get started

- **Download**: [Latest release](https://github.com/KAKURITU-P/WingRDPad-VN/releases/latest)
- **Direct download**: [WingRDPad-VN.apk](https://github.com/KAKURITU-P/WingRDPad-VN/releases/latest/download/WingRDPad-VN.apk)
- **Requirements**: LG Wing (swivel mode / second screen) + WingRDP Display
- **License**: Apache License 2.0

Install the APK on your LG Wing and select/start it as the custom Input app from WingRDP Display settings.

## Overview

WingRDPad VN connects to WingRDP Display's local input server (`127.0.0.1:3390`) and sends key/mouse events as newline-delimited JSON. It provides a VN-focused layout (forward/auto/backlog/save/load/ESC) and a mouse screen.

<img src="docs/images/native-preview.webp" alt="WingRDPad VN preview" width="320">

*VN-oriented control panel on the LG Wing second screen.*

## Key features

- **VN controls screen**: large Forward button, plus ESC/Auto/Backlog and hold-to-confirm Save/Load.
- **Mouse screen**: trackpad with left/right click buttons.
- **Key assignments**: up to 3 slots for each of 5 actions.
- **Presets**: save/switch named key-assignment presets.
- **JSON export/import**: export/import settings and presets as JSON.
- **Language**: follows WingRDP Display `config.uiLanguage` (Japanese on Japanese devices; English otherwise).

## Compatibility

| Item | Details |
| --- | --- |
| Device | LG Wing (second screen / swivel mode) |
| Host app | WingRDP Display (custom Input / local TCP input channel) |
| Connection | TCP `127.0.0.1:3390`, newline-delimited JSON |
| Language | Japanese / English (from Display config) |

## Usage

1. Install WingRDPad VN and set it as the custom Input app in WingRDP Display.
2. Open WingRDP and connect; the VN Input appears on the second screen.
3. Use VN controls or switch to the mouse screen. Hold Save/Load for 550 ms to confirm.

## Security and limitations

- **Local TCP channel**: uses WingRDP Display local input server (`127.0.0.1:3390`); this is a local compatibility channel, not an authenticated public interface.
- **Device-specific**: designed for LG Wing second-screen usage with WingRDP.
- **Data import**: invalid JSON import is rejected and existing settings are kept.

## Related projects

- [WingRDP](https://github.com/KAKURITU-P/WingRDP)
- [WingRDPad FX](https://github.com/KAKURITU-P/WingRDPad-FX)
- [W2In-Pads](https://github.com/KAKURITU-P/W2In-Pads) (W2IN package ports)
- [W2IN Family portal](https://kakuritu-p.github.io/W2IN-Family/)

## Documentation and development

- [LICENSE](LICENSE)

## License and notices

Apache License 2.0. See [LICENSE](LICENSE).
