# SmartTube Pretty

[![Build and Release APK](https://github.com/Optinux/smarttube-pretty/actions/workflows/CI.yml/badge.svg)](https://github.com/Optinux/smarttube-pretty/actions/workflows/CI.yml)

A redesigned fork of [SmartTube](https://github.com/yuliskov/SmartTube) for Android TV featuring a modern **Material 3 Expressive** interface, faster under-the-hood performance, and built-in automatic updates.

![SmartTube Pretty browse view with Hero Spotlight](docs/screenshots/home.png)

## Highlights

- **Material 3 Expressive TV design**: Clean dark surfaces, rounded cards, clear focus outlines, larger 10-foot typography, and customizable color themes (including OLED dark modes and a custom accent color picker).
- **Spotlight & effortless browsing**: Featured Hero Spotlight banner with previews, quick-jump shelf chips, and a refreshed navigation sidebar.
- **Two-pane Settings Hub**: Reorganized settings with Quick Controls for themes, accent colors, card styling, and display scaling.
- **Refreshed Player & Search**: Streamlined playback controls, cleaner seek previews, a pill search bar with suggestion chips, and restyled dialogs and live chat.
- **Faster & lighter under the hood**: Performance-sensitive tasks like SponsorBlock, DeArrow, channel filtering, and watch history run in a native Rust core for snappier browsing and lower memory use.
- **All SmartTube essentials**: Keeps upstream SmartTube's ad-free playback, SponsorBlock, DeArrow, Return YouTube Dislike, 4K/8K HDR playback, casting, and works without Google Services.

## Screenshots

| Video Player | Settings Hub |
| :---: | :---: |
| ![SmartTube Pretty video player controls](docs/screenshots/player.png) | ![SmartTube Pretty two-pane Settings Hub](docs/screenshots/settings.png) |
| **Navigation Sidebar** | **Search** |
| ![SmartTube Pretty navigation sidebar](docs/screenshots/sidebar.png) | ![SmartTube Pretty search results](docs/screenshots/search.png) |

## Download & Install

Pre-built signed APKs are published automatically to [**GitHub Releases**](https://github.com/Optinux/smarttube-pretty/releases) on every push to `master` and on release tags.

1. Open the [**latest release**](https://github.com/Optinux/smarttube-pretty/releases/latest).
2. Download the APK that matches your device:
   - `arm64-v8a` — most modern Android TVs and streaming boxes
   - `armeabi-v7a` — older 32-bit Android TVs and Fire TV devices
   - `universal` — works on any device if you're unsure
3. Install the APK on your TV. Future updates can be installed directly inside the app (**Settings → About → Check for updates**, or automatic checks on launch).

<details>
<summary>Building from source</summary>

### Prerequisites

- **OpenJDK 17**
- **Android SDK** with **NDK `25.2.9519653`**
- **Rust stable** with Android targets (`aarch64-linux-android`, `armv7-linux-androideabi`, `i686-linux-android`)
- **`cargo-ndk` `4.1.2`**

### Build & Install

```bash
git clone --recursive https://github.com/Optinux/smarttube-pretty.git
cd smarttube-pretty
./gradlew assembleStstableDebug
```

To install a debug build over ADB:

```bash
adb connect <device_ip_address>
./gradlew installStstableDebug
```

See [`.github/workflows/CI.yml`](.github/workflows/CI.yml) for release build steps and automated test commands.

</details>

## Upstream & License

- **Original project**: [yuliskov/SmartTube](https://github.com/yuliskov/SmartTube) — see upstream for core feature docs, device compatibility, and FAQ.
- **License**: [MIT](LICENSE)
