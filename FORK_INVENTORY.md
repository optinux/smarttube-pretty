# Fork Preservation Inventory (`smarttube-pretty`)

Baseline snapshot captured at `HEAD` (`a34b9bc9`, `master`) before Phase 2 of the incremental hybrid Rust migration.

## Git Topology & Submodule Status

| Item | Value | Notes |
|---|---|---|
| `origin` | `https://github.com/Optinux/smarttube-pretty` | Active branches: `master`, `redesign/tv-ui` |
| `upstream` | `https://github.com/yuliskov/SmartTube` | `upstream/master` at `301b8a69` (tag `33.07s`) |
| Fork merge base | `dfa3f71d` | 6 fork commits on top (`5a1cf35f`..`a34b9bc9`) |
| `MediaServiceCore` | git submodule @ `c251d39ae7085ab44cccd6ebf5754f54fed8e9fc` | `https://github.com/yuliskov/MediaServiceCore` — **0 diff vs upstream, keep untouched (Option A)** |
| `SharedModules` | git submodule @ `b53e303ef8dedac5be221e86925d790d3d1f3f8a` | `https://github.com/yuliskov/SharedModules` — **0 diff vs upstream, keep untouched (Option A)** |
| `exoplayer-amzn-2.10.6` | vendored directory (not in `.gitmodules`) | **0 diff vs upstream**, includes `exoplayer-library-sabr` — **keep native & untouched** |

## Strictly Read-Only Preservation Scope

Every custom UI element, layout, theme, presenter, D-pad focus behavior, setting, menu entry, flavor, and added feature below MUST remain visually and functionally identical across all migration phases.

### 1. `:smarttubetv` (`72 A / 140 M / 57 D` vs `upstream/master`)
- **TV Material 3 redesign** (`docs/ui-redesign.md`):
  - Custom M3 widgets (`smarttubetv/.../ui/widgets/m3e/`): `M3Button`, `M3ChipBarView`, `M3ClockView`, `M3LoadingIndicatorView`, `M3QuickToggleRow`, `M3Switch`, `PlayPauseMorphDrawable`
  - `M3GuidedActionsStylist`, `M3Motion`
- **Hero Spotlight**: `HeroSpotlightPresenter`, `HeroSpotlightRow`, `HeroPreviewController`, `tv_hero_spotlight.xml`
- **Shelf Quick-Jump Chips**: `ShelfChipPresenter`, `ShelfChipRow`
- **Two-Pane M3 Settings Hub**: `SettingsGridFragment`, `InlineOptionsRenderer`, `SettingsHubHelper`, `SettingsHubRootLayout`
- **Modified TV presenters, widgets & playback UI**:
  - `NavigateTitleView` (top bar focus traversal, PiP title pill width & marquee fixes)
  - `VideoCardPresenter`, `ChannelHeaderPresenter`, `CustomListRowPresenter`, `TagPresenter`
  - `PlaybackFragment`, `VideoPlayerGlue`, `StoryboardManager`, `StoryboardSeekDataProvider`
  - `GlideCachingModule`, `ViewUtil`, `MainApplication`
- **Branding, flavors, resources & tests**:
  - App names/icons/banners/adaptive icons for `stbeta` (`org.smarttube.beta`), `ststable` (`org.smarttube.stable`), `stfdroid` (`app.smarttube.fdroid`)
  - 10 M3 / OLED / Material You theme schemes (`colors.xml`, `styles.xml`, `dimens.xml`, `strings.xml`, `values-de/strings.xml`, `network_security_config.xml`)
  - `UiOptimizationTest`, `NavigateTitleViewTest`
- **Allowed build-config exception**:
  - `smarttubetv/build.gradle`: `ndkVersion "25.2.9519653"` (Phase 2, approved) and optional `-PverifyR8=true` toggle for verification only. Normal debug/release settings, `minSdkVersion 17` (`21` for `stfdroid`), `targetSdkVersion 34`, signing configs, ABI splits (`armeabi-v7a`, `arm64-v8a`, `x86`, `universal`), and APK naming remain unchanged.

### 2. `:common` (`37 A / 64 M / 20 D` vs `upstream/master`)
- **Custom GitHub Releases Auto-Updater** (`common/.../updater/*`):
  - `UpdateManager`, `UpdateManifest`, `UpdateDownloader`, `UpdateVerifier`, `UpdateInstaller`, `UpdateDialogHelper`, `UpdateChangelogFormatter`, `UpdatePrefs`, `PackageReplacedReceiver`, `UpdateInstallReceiver`, `MaxHeightScrollView`
  - Unit tests: `UpdateChangelogFormatterTest`, `UpdateManifestTest`, `UpdateVerifierTest`
  - `AppUpdatePresenter`, update layouts/drawables/provider XML, `update_urls.xml` for `stbeta`/`ststable`
- **Dynamic Theming & Accent Picker**:
  - `ThemePaletteHelper`, `AccentColorPickerDialog`, `accent_color_picker_dialog.xml`
  - `MainUIData` custom accent color, `UI_TWEAK_TV_REDESIGN`, `UI_TWEAK_TV_REDESIGN_DEFAULT_APPLIED`, `guidedStepThemeResId`
- **Reorganized Settings Menu**:
  - Grouped section headers across `General`, `MainUI`, `Player`, `SponsorBlock`, `DeArrow`, `Account`, `Backup`, `About`, `Search`, `Language`, `Subtitle`, `RemoteControl` settings presenters
- **Fork Performance Optimizations**:
  - `AppPrefs.java` (async hashed single-thread persistence)
  - `BlockedChannelData.java` (O(1) `HashSet` ID and normalized-name indices, NBSP/bullet stripping)
  - `VideoGroup.java` (`mVideoSet` O(1) dedup)
  - `Video.java` (optimized `hashCode` / `hasWords`)
  - `VideoStateService.java` (`mStatesByVideoId` map, low/high RAM sizing)
  - `SponsorBlockController.java` (`Handler`-based watcher loop)
- **Allowed wiring points**:
  - `common/build.gradle`: `implementation project(':rustcore')`
  - `MediaServiceManager.java`: diagnostic smoke log in Phase 2; toggleable `HybridServiceManager` adapter wiring in Phase 3+

### 3. Other Read-Only Modules
- `:leanback-1.0.0` (`22 M`): modded Leanback support fragments, grid views, focus highlight, search bar/orb, shadow helper, layouts/drawables
- `:fragment-1.1.0` (`5 A`): `MotionSpec.java` + M3 interpolators & integers
- `:chatkit` (`9 M`): M3 styling & focus states on live chat bubbles/list
- `:leanbackassistant` (`8 M`): SmartTube Pretty branding & Android TV Home channels worker/manifest
- `:doubletapplayerview`, `:filepicker-lib`, `:slidableactivity`: untouched

### 4. CI & Release Pipeline
- `.github/workflows/CI.yml`: builds `ststable` release splits (`arm64-v8a`, `armeabi-v7a`, `x86`, `universal`), computes SHA-256 checksums, generates `manifest.json`, publishes GitHub Releases. Phase 2 extends CI with Rust toolchain, NDK r25c, `cargo test`, and `:rustcore:testDebugUnitTest`.

## Drift Verification Commands (Run at End of Every Phase)

```bash
# Confirm submodules are completely clean and pinned at exact baseline SHAs
git submodule status

# Confirm zero unexpected edits in read-only modules
git diff --name-only -- \
  MediaServiceCore SharedModules exoplayer-amzn-2.10.6 \
  leanback-1.0.0 fragment-1.1.0 chatkit leanbackassistant \
  doubletapplayerview filepicker-lib slidableactivity \
  smarttubetv/src

# Inspect all working tree changes
git status -s
```
