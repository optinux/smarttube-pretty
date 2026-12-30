# SmartTube Pretty

A fork of [SmartTube](https://github.com/yuliskov/SmartTube) combining a **Material 3 Expressive** Android TV interface with an incremental **hybrid Rust core** for performance- and memory-sensitive backend work.

## What's Changed

- **Material 3 Expressive TV theming**: New surface/container color tokens, typography overrides, and updated dark/accent color schemes.
- **Redesigned cards & navigation**: Rounded video, channel, tag, and settings cards with focus outlines, updated browse headers, and refreshed search bar/orb styling.
- **Updated player & dialogs**: Restyled playback controls, seek/thumbs bars, tooltips, preference lists, sign-in/error dialogs, and live chat items.
- **Hybrid Rust core (`:rustcore` / `rust-core/`)**:
  - Native library (`libsmarttube_core.so`) bridged via thin JNI (`RustCoreBridge`) for `arm64-v8a` (16 KB page-aligned), `armeabi-v7a` (32-bit Android TV), and `x86` (Android API 21+, with automatic runtime fallback to Java on API < 21 or when disabled).
  - **Media extensions**: SponsorBlock, DeArrow, and Return YouTube Dislike JSON parsing, segment matching, and bounded TTL/LRU caches (HTTP I/O stays in Android's `OkHttpManager` to preserve proxy, DoH, Cronet, and Conscrypt settings).
  - **DASH & format builders**: Active DASH manifest planning (`ExoMediaSourceFactory` -> `HybridDashManifestBuilder`), plus MPD XML builder/parser, OTF segment parser, and Storyboard spec parser.
  - **Persistence, filtering & RSS**: Byte-compatible `VideoStateService` serialization/deserialization, `BlockedChannelData` persistence and single-call bulk page filtering in `VideoGroup`, and Atom RSS feed parsing.
  - ExoPlayer playback, Material 3 TV frontend/UI, and upstream `MediaServiceCore`/`SharedModules` submodules remain untouched.

## Download

[![Build and Release APK](https://github.com/Optinux/smarttube-pretty/actions/workflows/CI.yml/badge.svg)](https://github.com/Optinux/smarttube-pretty/actions/workflows/CI.yml)

Pre-built signed release APKs and the in-app update manifest are published automatically to [**GitHub Releases**](https://github.com/Optinux/smarttube-pretty/releases) on every `master` push and release tag:

1. Open the [**latest release**](https://github.com/Optinux/smarttube-pretty/releases/latest).
2. Download the APK for your device (most Android TV devices use `arm64-v8a`, older 32-bit devices use `armeabi-v7a`, or pick `universal`).
3. Once installed, future updates can be installed directly in-app (About -> **Check for updates** or automatic launch check).

## Building

### Prerequisites

- **OpenJDK 17**
- **Android SDK** with **Android NDK r25c (`25.2.9519653`)**
- **Rust stable** (`rustup`) with Android targets: `aarch64-linux-android`, `armv7-linux-androideabi`, `i686-linux-android`
- **`cargo-ndk` `4.1.2`**

One-time toolchain setup:

```bash
sdkmanager "ndk;25.2.9519653"
rustup target add aarch64-linux-android armv7-linux-androideabi i686-linux-android
cargo install cargo-ndk --version 4.1.2 --locked
```

### Build & Install

```bash
git clone https://github.com/Optinux/smarttube-pretty.git
cd smarttube-pretty
git submodule update --init --recursive
./gradlew clean assembleStstableDebug
```

Build release split APKs (`arm64-v8a`, `armeabi-v7a`, `x86`, `universal`):

```bash
./gradlew clean assembleStstableRelease
```

Install debug build directly over ADB:

```bash
adb connect <device_ip_address>
./gradlew clean installStstableDebug
```

Build with the pure-Java fallback (skipping Rust compilation):

```bash
./gradlew assembleStstableDebug -PrustCoreEnabled=false -PskipRustBuild=true
```

Build the F-Droid flavor in a **separate** Gradle invocation (so Google Services is not applied to `stfdroid`):

```bash
./gradlew :smarttubetv:assembleStfdroidDebug
```

### Running Tests

```bash
cargo test --manifest-path rust-core/Cargo.toml --locked
./gradlew :rustcore:testDebugUnitTest
./gradlew :common:testStstableDebugUnitTest \
  --tests "com.liskovsoft.smartyoutubetv2.common.misc.hybrid.*" \
  --tests "com.liskovsoft.smartyoutubetv2.common.misc.DialServerRecoveryTest" \
  --tests "com.liskovsoft.smartyoutubetv2.common.updater.UpdateChangelogFormatterTest" \
  --tests "com.liskovsoft.smartyoutubetv2.common.updater.UpdateVerifierTest"
./gradlew :smarttubetv:testStstableDebugUnitTest
```

## Upstream & License

- **Original project**: [yuliskov/SmartTube](https://github.com/yuliskov/SmartTube) — refer there for full documentation, compatibility notes, and FAQ.
- **License**: [MIT](LICENSE)
