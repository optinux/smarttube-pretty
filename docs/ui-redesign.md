# SmartTube Android TV UI/UX Redesign Specification

> **Branch:** `redesign/tv-ui`  
> **Scope:** Full UI/UX redesign of SmartTube for D-pad / remote-first Android TV (10-foot experience), **excluding** the Settings Hub's visual design (`SettingsGridFragment` and its inline/sub-dialog settings views remain visually intact, while integrating cleanly with the redesigned sidebar, top-bar mode, theme tokens, and navigation).

---

## 1. Current State Audit & UI Toolkit Decision

### 1.1 Current UI Toolkit
SmartTube uses **Android Views + a vendored, modified AndroidX Leanback 1.0.0 (`:leanback-1.0.0`) + vendored `:fragment-1.1.0` + AppCompat/Material (`material:1.5.0`)** in Java/Kotlin (`SharedModules/constants.gradle`: `minSdkVersion 17`, `targetSdkVersion 27`, `compileSdkVersion 34`, AGP `7.4.2`, Kotlin `1.8.10`; `stfdroid` sets `minSdkVersion 21`). There is **zero Jetpack Compose** anywhere in the repository.

### 1.2 Current Screen Inventory
- **Launcher & Bootstrap:** `SplashActivity` (`MotherActivity`) + 9 `tvQuickActions` launcher aliases.
- **Main Browse Shell:** `BrowseActivity` → `BrowseFragment` (`BrowseSupportFragment`) with `ExtendedHeadersSupportFragment` overlay sidebar, `NavigateTitleView` (`lb_title_view.xml`) top bar, and `BrowseSectionFragmentFactory`:
  - `VideoRowsFragment` (`MultipleRowsFragment` / `RowsSupportFragment`) — Home/Subscriptions/Playlists with `HeroSpotlightPresenter` + `ShelfChipPresenter` + horizontal `ListRow`s.
  - `VideoGridFragment` (vertical 16:9 grid) & `ShortsGridFragment` (vertical 9:16 grid).
  - `MultiVideoGridFragment` (dual side-by-side grids for search/channels/subscriptions).
  - `SettingsGridFragment` (two-pane M3 Expressive Settings Hub — **out of visual redesign scope**).
  - `ErrorDialogFragment` (`ErrorSupportFragment`).
- **Channel & Uploads:** `ChannelActivity` → `ChannelFragment` (with optional `ChannelHeaderPresenter` search header); `ChannelUploadsActivity` → `ChannelUploadsFragment`.
- **Search:** `SearchTagsActivity` → `SearchTagsFragment` (`SearchTagsFragmentBase` extending modded `SearchSupportFragment`).
- **Player:** `PlaybackActivity` → `PlaybackFragment` (`SurfacePlaybackFragment` / `PlaybackSupportFragment`) with `VideoPlayerGlue`, `lb_playback_fragment.xml`, `lb_playback_transport_controls_row.xml`, `YouTubeOverlay` (`:doubletapplayerview`), `LiveChatView` (`:chatkit`), `DebugInfoManager`, `DateTimeView`/`EndingTimeView`.
- **Onboarding / Auth:** `SignInActivity` → `SignInFragment` & `AddDeviceActivity` → `AddDeviceFragment` (`GuidedStepSupportFragment` with `M3GuidedActionsStylist`).
- **Dialogs & Side-Sheets:** `AppDialogActivity` / `AppDialogActivityOpaque` → `AppDialogFragment` (`LeanbackSettingsFragment`), `AppPreferenceFragment`, `RadioListPreferenceDialogFragment`, `StringListPreferenceDialogFragment`, `ChatPreferenceDialogFragment`, `CommentsPreferenceDialogFragment`, plus `:common` `AlertDialog` helpers (`SimpleEditDialog`, `AccentColorPickerDialog`, `WebProxyDialog`, `UpdateDialogHelper`) and `WebBrowserActivity` → `WebBrowserFragment`.

### 1.3 Current Theme & Navigation Structure
- **Theming:** `smarttubetv/src/main/res/values/styles.xml` and `colors.xml` define 22 custom `m3*` theme attributes across 10 color schemes in `MainUIData` (Teal, Dark Grey [default], Red, Dark Grey OLED, Teal OLED, Monochrome OLED, Dark Blue, Dark Blue OLED, Material You, Material You OLED). `ThemePaletteHelper` generates dynamic tonal palettes on API 27+/31+ or when a custom accent is set.
- **Navigation:** `BrowseFragment` uses `HEADERS_ENABLED` with `setHeadersTransitionOnBackEnabled(true)`. `android:launchMode="singleInstance"` across activities relies on `ViewManager.mActivityStack` + `mParentMapping` for back navigation (`LeanbackActivity#finishReally()`).
- **Motion:** `MotionSpec` (`fragment-1.1.0/.../MotionSpec.java`) and `M3Motion` (`smarttubetv/.../util/M3Motion.java`) already provide centralized timing (`150ms` / `240ms` / `380ms`), non-overshooting curves (`standard`, `emphasizedDecelerate`, `accelerate`), stagger, scales, and reduced-motion checks (`areAnimationsEnabled`).

### 1.4 Toolkit Decision: Why Stay on Android Views + Modded Leanback (Not Compose Migration)
| Criterion | Full Compose / `androidx.tv:tv-material:1.1.0` Migration | Views + Modded `leanback-1.0.0` Redesign (Chosen) |
|---|---|---|
| **SDK & Toolchain Compatibility** | `tv-material:1.1.0` & `tv-foundation:1.0.0` require **API 21+**, **Kotlin 2.0+**, Compose compiler, and modern AGP (`releasing/tv.md`). SmartTube targets `minSdkVersion 17`, `AGP 7.4.2`, `Kotlin 1.8.10`. | Works natively with `minSdk 17`–`34`, `AGP 7.4.2`, and `Kotlin 1.8.10` with zero toolchain churn. |
| **Player & Custom Module Integration** | Requires rewriting `SurfacePlaybackFragment`, `VideoPlayerGlue`, `:doubletapplayerview`, `:chatkit`, `:leanback-1.0.0`, and `HeroPreviewController` (`ExoPlayer 2.10.6`). | Preserves `PlaybackFragment`, `ExoPlayer`, `HeroPreviewController`, `SettingsGridFragment`, and `BrowsePresenter` contracts intact. |
| **Risk & Scope** | Multi-month rewrite with high risk of D-pad/playback/memory regressions on low-end Fire TV / Android TV sticks (`TV-ME`). | Lowest-risk path: delivers TV Material 3 color, type, overscan-safe grids, focus system, scrims, and layout clarity directly in Views/Presenters/XML. |

**Decision:** Keep **Android Views + vendored `leanback-1.0.0` + `MotionSpec`/`M3Motion`**, while adopting Google's TV Material 3 visual tokens, typography hierarchy, overscan-safe 960×540dp grid discipline, focus treatment, and JetStream-inspired layout/navigation/player patterns.

---

## 2. Design Principles & Key Changes from Current UI

Cited from [Design for TV](https://developer.android.com/design/ui/tv/guides/foundations/design-for-tv), [Navigation on TV](https://developer.android.com/design/ui/tv/guides/foundations/navigation-on-tv), and [TV App Quality](https://developer.android.com/docs/quality-guidelines/tv-app-quality):

1. **10-Foot Readability (3m / 10ft viewing distance):** Upgrade sub-14sp body, card metadata, hero stats, player metadata, and dialog copy (`11sp–13sp` currently) to **≥14sp**, increase line heights and card spacing, and eliminate cramped text inside dense overlays.
2. **Focus-First & Unambiguous Feedback:** Replace weak `2dp` borders / tiny `1.04x` scaling / mixed Leanback pulsing `SearchOrbView` circles with one cohesive focus language: **`3dp` high-contrast `m3Outline` stroke** (matching JetStream's `3.dp` `JetStreamBorderWidth`), tonal container elevation, and controlled focus scale (`1.04x` cards, `1.08x–1.10x` compact action buttons, citing `focus-system`: `1.025x–1.10x`), with proper `clipChildren="false"` / spacing so focused items never clip or overlap neighbors.
3. **Content-First & Calm:** Remove visual clutter competing with thumbnails and video — unify the top bar into calm M3 pill/icon controls, add cinematic multi-layer gradient scrims over hero and card overlays, declutter the player overlay into a clean bottom control dock + top-right time inside the overscan safe area, and prevent `Player` top-right debug/clock collisions.
4. **Overscan-Safe & Proportional at 1080p/4K:** Enforce the official **5% overscan safe area** (`48dp–58dp` horizontal, `27dp–28dp` vertical; citing `layouts`, `TV-OV`), remove `android:windowOverscan="true"` edge-bleed hazards on interactive UI, and give the first shelf breathing room below the hero on 1080p (`540dp` height) displays.
5. **Coherent & Predictable D-Pad Navigation:** Every region has deterministic initial focus, clean Left/Right/Up/Down transitions, focus restoration after Back/Player/Dialog return, and zero focus traps.

---

## 3. Color System

Cited from [Color on TV](https://developer.android.com/design/ui/tv/guides/foundations/color-on-tv), [Color System](https://developer.android.com/design/ui/tv/guides/styles/color-system), [JetStream](https://developer.android.com/design/ui/tv/samples/jet-stream), and M3 Expressive tokens:

### 3.1 Dark-Theme Foundation & Pure White/Black Rules
- TV UIs use **dark surfaces** to minimize glare in low-light rooms, reduce OLED/panel power draw, and let video/posters pop (`color-on-tv`, `color-system`).
- **Avoid pure `#000000` and `#FFFFFF`:** Default dark themes use deep tinted charcoal surfaces (e.g., `#0F1115` / `#161920` / `#1D212A` / `#272C37` / `#333947`, similar to JetStream's `#1A1C1E` neutral surface) and soft off-white text (`#ECEDF2` `onSurface`, `#A4ACBE` `onSurfaceVariant`). Pure `#000000` is reserved only for player letterbox/video stage (`TV-LO`) and explicit user-chosen `.OLED` themes. Pure `#FFFFFF` backgrounds are never used.

### 3.2 TV Color Roles Mapping
| M3 Role Token (`attr`) | Purpose in Redesigned TV UI | Default Dark Grey Value | Contrast Guarantee |
|---|---|---|---|
| `m3Surface` | Root browse/detail window canvas | `#0F1115` | Base |
| `m3SurfaceContainerLow` | Collapsed/expanded sidebar drawer, subtle header strip | `#161920` | Distinct from canvas |
| `m3SurfaceContainer` | Default card info area, list rows, player control dock pills | `#1D212A` | Step +1 surface |
| `m3SurfaceContainerHigh` | Focused/elevated action chips, top-bar action pills, search bar | `#272C37` | Step +2 surface |
| `m3SurfaceContainerHighest` | Dialogs, side-sheets, hovered/active sliders | `#333947` | Step +3 surface |
| `m3Primary` / `m3OnPrimary` | Primary CTA fill (Watch/Play, active progress, focus accent) | `#FF897D` / `#410E0B` | ≥4.5:1 text |
| `m3PrimaryContainer` / `m3OnPrimaryContainer` | Focused primary pills, top-bar active action, active chip | `#5B1D1D` / `#FFDAD6` | ≥4.5:1 text |
| `m3SecondaryContainer` / `m3OnSecondaryContainer` | Focused card info block, selected sidebar pill | `#2D3340` / `#F2F4F8` | ≥4.5:1 text |
| `m3OnSurface` | Primary titles, headings, focused text | `#ECEDF2` | >12:1 on dark surfaces |
| `m3OnSurfaceVariant` | Secondary subtitles, channel names, stats, timestamps | `#B3BACB` (upgraded from `#A4ACBE` / `#7E879B` muted for stronger 10ft legibility) | ≥4.5:1 on all containers |
| `m3Outline` | Unified `3dp` focus border ring on cards, hero, buttons, chips | `#F4C2BD` (or high-luminance scheme outline) | ≥3:1 against surface |
| `m3OutlineVariant` | Subtle `1dp` hairline dividers and resting chip/container borders | `#343A48` | Decorative / non-target boundary |
| `m3Error` / `m3OnError` / `m3ErrorContainer` | Error states, LIVE badges, destructive warnings | `#FFB4AB` / `#690005` / `#93000A` | ≥4.5:1 |

### 3.3 Dynamic & Content-Based Tonal Palettes
- **System / Accent Schemes:** `ThemePaletteHelper` continues generating WCAG-luminance-normalized 5-group palettes (`primary`, `secondaryContainer`, `surface..surfaceContainerHighest`, `outline`) when Material You or custom accent colors are active (`color-system`: Android TV lacks wallpaper dynamic color by default, so content-based and preset/custom palettes fill that role).
- **Content-Based Hero Tones:** `HeroSpotlightPresenter` extracts a muted, surface-blended edge tone (`TONE_SURFACE_BLEND_RATIO = 0.65f`, lightness `0.08–0.18`) from each hero video's thumbnail (`color-system`: source image → extracted key tone) so the hero container harmonizes with the current video while staying calm against `m3Surface`.

### 3.4 Scrims & Anti-Banding Rules over Video/Backdrops
Citing `color-on-tv` (10-bit/gradual transitions to prevent banding), `cards`, `featured-carousel`, and `JetStream` (`gradientOverlay`):
- **Hero Spotlight Scrim (3-layer):**
  1. Horizontal multi-stop cubic-eased scrim (`SCRIM_STOP_OFFSETS`, 5 stops) dissolving video into the extracted banner tone (opaque `255` over left text column → `0` over right video stage).
  2. Bottom vertical scrim (`0 → 104 → 216` alpha of banner tone) anchoring bottom-left metadata.
  3. Top subtle edge scrim (`112 → 0` alpha) protecting top-right pager pills.
- **Image/Thumbnail Overlays & Player Scrims:**
  - Compact/overlay cards and `ThumbsBar` labels use a smooth multi-stop bottom gradient (`#000B0D12` → `#8C0B0D12` → `#EB0B0D12`), never flat harsh boxes.
  - Player controls use a dual vertical edge scrim (top subtle `120dp` gradient + bottom `220dp` gradient `#000B0D12` → `#D90B0D12`) plus `dither="true"` on gradient drawables to avoid 8-bit banding on TV panels.
  - Expanded modal sidebar overlay uses a left-to-right gradient/translucent scrim (`#EB090B0F` → `#B3090B0F` → `#4D090B0F`) over dimmed browse content.

### 3.5 Settings Screen Token Protection
- `SettingsGridFragment` reads existing `m3SurfaceContainerLow`, `m3SurfaceContainer`, `m3Primary`, `m3PrimaryContainer`, `m3SecondaryContainer`, `m3OnSurface`, `m3OnSurfaceVariant`, `m3Outline`, and `m3OutlineVariant` attributes.
- **Rule:** Existing `m3_*` palette hex values for Settings are **preserved** (any brightening of `m3OnSurfaceVariant` from `#A4ACBE` to `#B3BACB` stays within neutral cool-grey and keeps Settings' exact visual contrast and look; new TV-specific focus stroke `tv_focus_stroke_width = 3dp` and TV surface/scrim tokens are added as dedicated `tv_*` dimens/colors/styles so `SettingsGridFragment`'s `2dp` borders, padding, and card layout remain 100% unchanged).

---

## 4. Typography

Cited from [Typography](https://developer.android.com/design/ui/tv/guides/styles/typography), [TV App Quality](https://developer.android.com/docs/quality-guidelines/tv-app-quality), and M3 Type Scale (`tokens.md` / JetStream `Type.kt`):

### 4.1 Typeface & 15-Role TV Scale
- **Typeface:** System **Roboto** (`sans-serif`, `sans-serif-medium`) across all UI for maximum 10-foot legibility (`typography.md`: large counters, distinguishable letterforms, no thin/decorative fonts). Clocks, durations, and player time counters use `android:fontFeatureSettings="tnum"` (tabular numerals).
- **Scale Mapping (dp/sp at 960×540dp baseline):**

| M3 TV Role | Size / Line Height | Weight | Tracking | SmartTube Usage |
|---|---|---|---|---|
| `displayLarge` | 57sp / 64sp | Regular (`sans-serif`) | -0.2sp | Reserved (unused on browse to avoid oversized headers) |
| `displayMedium` | 45sp / 52sp | Regular | 0sp | Featured onboarding hero / major full-screen title |
| `displaySmall` | 36sp / 44sp | Medium | 0sp | Hero Spotlight primary video title (compact-capped at `26sp–28sp` on 540dp height) / Clock |
| `headlineLarge` | 32sp / 40sp | Medium | 0sp | Channel banner title / Error screen title |
| `headlineMedium` | 28sp / 36sp | Medium | 0sp | Browse page section / global clock (`28sp`) |
| `headlineSmall` | 24sp / 32sp | Medium | 0sp | Player video title (`22–24sp`), Dialog titles |
| `titleLarge` | 22sp / 28sp | Medium | 0sp | Row/shelf headers (`22sp`, up from `20sp`), Hero title (`24sp`) |
| `titleMedium` | 16sp / 24sp | Medium | 0.15sp | **Video card title (`16sp`, up from `15sp`)**, Sidebar nav item (`16sp`, up from `15sp`), GuidedAction title |
| `titleSmall` | 14sp / 20sp | Medium | 0.1sp | **Card subtitle / channel (`14sp`, up from `12sp`)**, Hero channel (`15sp`), Tag chips (`14sp`) |
| `bodyLarge` | 16sp / 24sp | Regular | 0.5sp | Dialog body copy, Error description, Chat messages |
| `bodyMedium` | 14sp / 20sp | Regular | 0.25sp | **Hero stats (`14sp`, up from `13sp`)**, Player quality/date/ending time (`14sp`, up from `13sp`), GuidedAction desc (`14sp`, up from `13sp`) |
| `bodySmall` | 12sp / 16sp | Regular | 0.4sp | **Forbidden for primary 10ft UI**; permitted only for `DebugInfoManager` technical overlay (`12sp`) |
| `labelLarge` | 14sp / 20sp | Medium | 0.1sp | **Buttons (`14sp`), Filter/Shelf chips (`14sp`), Top bar action labels (`14sp`)** |
| `labelMedium` | 12sp / 16sp | Bold (`sans-serif-medium`) | 0.5sp | Compact thumbnail overlay badges (`LIVE`, `NEW`, `4K`, duration — uppercase pill badge only; upgraded from `11sp` to `12sp` bold) |
| `labelSmall` | 11sp / 16sp | Medium | 0.5sp | Unused (eliminated to enforce ≥14sp readable text and ≥12sp bold micro-badges) |

### 4.2 Line Lengths, Line Counts & Truncation Rules
- **Minimum readable copy size:** **14sp** for all text meant to be read at 10 feet (cards, hero metadata, sidebar labels, chips, buttons, player time/quality, dialogs). Only compact high-contrast pill badges (`LIVE`, `NEW`, duration) use `12sp` uppercase medium/bold.
- **Line length:** Hero text column capped at `460dp` (~40–52 characters at `14–24sp`). Error/dialog body text capped at `560dp`.
- **Line counts & truncation:**
  - Video card title: `maxLines = 2` (or user preference `1`/`2`), `ellipsize = "end"`; marquee runs **only while focused** if user enabled `isCardTextAutoScrollEnabled`.
  - Video card subtitle/channel: `maxLines = 1` (or user preference `1`/`2`), `ellipsize = "end"`.
  - Sidebar nav items & top-bar labels: `singleLine = true`, `ellipsize = "end"` (`navigation-drawer`: never wrap nav labels).

---

## 5. Layout, Grid & Safe Areas

Cited from [Layouts](https://developer.android.com/design/ui/tv/guides/styles/layouts) and [TV App Quality](https://developer.android.com/docs/quality-guidelines/tv-app-quality):

### 5.1 Baseline Canvas, 12-Column Grid & Overscan Safe Areas
- **Aspect Ratio & Baseline:** Strictly **16:9** landscape (`TV-LO`). Baseline design canvas is **960dp × 540dp** (`MDPI`: `1px = 1dp`; assets target `1080p` / `4K` `TV-4K`).
- **5% Overscan Safe Area (`layouts.md`, `TV-OV`):**
  - Horizontal safe margin: **48dp minimum / 58dp canonical 12-column grid margin** (`2×58 + 12×52 + 11×20 = 960dp`).
  - Vertical safe margin: **28dp** (5% of `540dp` = `27dp`, rounded to `28dp`).
  - **Background vs. Foreground rule:** Full-bleed background gradients, scrims, and video surfaces extend edge-to-edge (`0dp` margin); **all interactive controls, text, badges, clocks, debug overlays, and cards** must remain inside the `48–58dp` horizontal and `28dp` vertical safe zone.
  - **Fixes to current violations:**
    - Remove `android:windowOverscan="true"` from `styles.xml` browse/player themes so system overscan insets aren't suppressed blindly; instead respect `WindowInsetsCompat` + safe-area paddings.
    - Raise `grid_horizontal_margin` from `25dp` to `58dp` (and fix `ChannelUploadsFragment` / `MultiVideoGridFragment` `/3` padding division so vertical/horizontal margins stay ≥ `28dp` / `48dp` and never clip focused scale-ups).
    - Raise `lb_playback_fragment.xml` `player_overlay_wrapper` and `debug_view_group` safe inset margins from `10dp`/`6dp` to `28dp` top and `48dp` end, and offset `debug_view_group` below or opposite `player_overlay_wrapper` so they never overlap.
    - Raise `BrowseHeaderStyle` horizontal padding to `16dp` inside a safe-margin container starting at `24dp–48dp`.

### 5.2 Grid Columns, Gutters & Card Widths
- **12-column grid:** `58dp` start/end margins, `52dp` columns, `20dp` gutters (`tv_grid_gutter = 20dp`), yielding `844dp` content width at `960dp`:
  - **4-column video shelf / grid** (landscape 16:9): `4 × 196dp + 3 × 20dp = 844dp` (or `200dp × 112.5dp` / `208dp × 117dp` with `20dp` gutters when scaled by user's `videoGridScale`, allowing the 5th card to peek cleanly off the right edge per `cards.md`).
  - **5–6-column Shorts grid** (9:16): `124dp × 212dp` (`5-card` column width `124dp` matches `layouts.md` 5-card width!).
  - **Row vertical spacing:** `24dp–28dp` between shelf rows, `12dp` between row header and cards, `4dp` vertical line spacing inside card metadata.

### 5.3 Arrangement of Top Bar, Overlay Sidebar, Hero & Rows (1080p vs 4K & UI Scale)
- **Top Bar (`NavigateTitleView`):** `56dp` height positioned at `28dp` top safe margin (`58dp` horizontal padding). Top-right hosts the `28sp` tabular clock (`M3ClockView`) + PiP return pill (when active); top-left hosts compact pill/icon actions (`Search`, `Account`, `Language`).
- **Browse Rows Margin Top (`lb_browse_rows_margin_top`):** Clean `96dp` top clearance (`28dp` top margin + `56dp` top bar + `12dp` gap) when Hero Spotlight is visible, eliminating the fragile 45-frame `mGeometryRetryCount` race in many cases while keeping the dynamic top-bar clearance safety check (`HERO_TOP_BAR_GAP_DP = 12dp`) for custom UI scales (`MotherActivity#initDpi()`).
- **Hero Height & 1080p Above-the-Fold Discipline:** On `960×540dp`, Hero height caps at `232dp–256dp` (`hero_spotlight_baseline_height = 240dp`, adaptive max `296dp` only when extra vertical space exists) + compact `44dp` `ShelfChipRow` + first `ListRow` header & top of cards clearly peeking above the bottom fold (`540dp`), solving the current 1080p clipping where Hero+Chips consumed `430dp`.
- **1080p vs 4K:** Because `MotherActivity#initDpi()` normalizes effective screen width to `960dp` (`1920 / 2.0` × `uiScale`), all `dp`/`sp` tokens scale identically across 720p, 1080p, and 4K panels (`TV-4K` satisfied by requesting higher-res Glide thumbnails when physical display height > 1080p).

---

## 6. Navigation Model

Cited from [Navigation on TV](https://developer.android.com/design/ui/tv/guides/foundations/navigation-on-tv) and [Navigation Drawer](https://developer.android.com/design/ui/tv/guides/components/navigation-drawer):

### 6.1 Overlay Navigation Drawer (Sidebar) vs Top Tabs
- **Choice:** Keep **Left Overlay Navigation Drawer (`BrowseFragment` + `ExtendedHeadersSupportFragment`)** rather than switching top-level browse to Top Tabs (`TabRow`).
- **Rationale:** `navigation-drawer.md` and `navigation-on-tv.md` prescribe left navigation for apps with >5–6 primary destinations or deep category hierarchies. SmartTube supports 8–12+ user-configured sections (Home, Subscriptions, Channels, History, Playlists, Watch Later, Music, Gaming, News, Settings, plus custom channel pins). Top tabs cap cleanly at 5–6 items (`navigation-drawer.md`), whereas the overlay drawer scales cleanly, keeps a collapsed rail / peeking icon indicator (`HEADERS_ENABLED`) when browsing, and slides over content with a protective scrim.
- **Top Bar Actions (`NavigateTitleView`):** Limited to global utilities (`Search`, `Account`, `Language`, `PiP Return`, `Clock`), styled as cohesive M3 pill/icon buttons (`M3Button`) instead of legacy pulsing circular `SearchOrbView`s.

### 6.2 Entry Points & Back-Stack Behavior
- **Launcher & Deep Links (`TV-DB`):**
  - `SplashActivity` is a transparent trampoline (`noHistory=true`) and is never on the back stack (`navigation-on-tv`: no splash screen in backwards navigation).
  - Launcher entry (`BrowseActivity`) is the root screen; repeated Back from `BrowseActivity` exits directly to Android TV Home (unless the user explicitly enabled `DoubleBackManager2` in Settings). No exit confirmation dialog is forced (`TV-DB`, `navigation-on-tv`).
- **Per-Screen Back Behavior:**
  1. **`BrowseFragment` (Content rows / grids):** Back opens/focuses the **Left Navigation Sidebar** on the currently active section (`navigation-on-tv`: left navigation Back rule). If already inside the Sidebar:
     - On any non-first section: Back jumps to the first/Home section (or exits per Leanback `setHeadersTransitionOnBackEnabled(true)` — specifically: pressing Back while sidebar is open on non-Home moves focus/selection to Home or exits if already on Home, matching JetStream's 3-step Back!). Wait: let's keep Leanback's standard `Back` from content -> opens Sidebar on active item; `Back` while Sidebar is open -> closes app (with optional `DoubleBackManager2` guard if enabled) OR moves to Home first if on non-Home section? Let's preserve `setHeadersTransitionOnBackEnabled(true)` so Back in content opens Sidebar, and Back in Sidebar exits cleanly via `DoubleBackManager2` without trapping the user!
  2. **`SettingsGridFragment` (inside `BrowseFragment`):** Back from right detail pane returns focus to the left Settings rail (`SettingsHubRootLayout`); Back from Settings rail opens/focuses the `BrowseFragment` Sidebar (`Settings` item).
  3. **`ChannelFragment` / `ChannelUploadsFragment`:** Back returns to `BrowseActivity` (or parent `ChannelActivity`) with focus restored on the clicked card.
  4. **`SearchTagsFragment`:** Back from results/tags moves focus to the search input or finishes `SearchTagsActivity` back to `BrowseActivity`; never traps focus in `SearchBar` IME (`TV-DP`).
  5. **`PlaybackFragment`:** If player controls overlay is visible, **Back hides the controls overlay** first (`VideoPlayerOverlay` pattern); if controls are hidden (or Live Chat / Info dock is focused), Back exits playback (or enters PiP only if background playback is configured) and returns to the originating Browse/Channel/Search screen with focus restored (`TV-PC`, `TV-DB`).
  6. **`AppDialogFragment` / `AlertDialog`:** Back pops inner preference fragment or dismisses the side-sheet/dialog and restores focus to the exact trigger element.
  7. **`SignInFragment` / `AddDeviceFragment`:** Back cancels onboarding step / returns to `BrowseActivity`.

---

## 7. Focus Model

Cited from [Focus System](https://developer.android.com/design/ui/tv/guides/styles/focus-system), [Focus in Compose](https://developer.android.com/develop/ui/compose/touch-input/focus), and `JetStream`:

### 7.1 Unified Focus Treatment (All Focusable Elements)
Every focusable TV element shares one unmistakable visual grammar (`tv_focus_stroke_width = 3dp` using `m3Outline`, paired with tonal fill + controlled scale via `M3Motion` at `DURATION_FAST_MS = 150ms`):
- **Cards (Video, Shorts, Tag, Channel):** `3dp` `m3Outline` border + info area tonal shift (`m3SurfaceContainer` → `m3SecondaryContainer`) + `1.04x` scale (`MotionSpec.FOCUS_SCALE_DEFAULT`) + `6dp` elevation (`ELEVATION_FOCUSED_DP`). Non-focused items stay at `1.0x` alpha `1.0` (no harsh dimming).
- **Hero Spotlight Card:** `3dp` `m3Outline` border + `1.015x` subtle scale (`FOCUS_SCALE_SUBTLE`) + subtle top-right pill highlight; left/right slide cues appear cleanly when focused and multi-slide.
- **Buttons & Chips (`M3Button`, `M3ChipBarView`, Top-bar actions, Player controls):** `3dp` `m3Outline` border (or `2dp` on compact 44–48dp icon buttons) + `m3PrimaryContainer` / `m3SecondaryContainer` fill + `1.08x–1.10x` scale (`FOCUS_SCALE_ICON` / `FOCUS_SCALE_HERO_BUTTON`) + `M3Button` shape morph (`pill` → `14dp` rounded square).
- **Sidebar Nav Items:** `3dp` `m3Outline` border + `m3SecondaryContainer` pill fill + `m3Primary` icon tint + `1.04x` scale (`m3PrimaryContainer` distinction when active/selected vs focused).
- **Pressed State:** `PRESS_SCALE = 0.96f` over `150ms` on `DPAD_CENTER` / `ENTER` down (`M3Motion.attachPressFeedback`).

### 7.2 Focus Maps & Restoration
| Screen | Initial Focus | D-Pad Transitions | Focus Restoration & Trap Guards |
|---|---|---|---|
| **Home / Browse (`VideoRowsFragment`)** | Hero Spotlight (if enabled) or first card of Row 0 (never Top Bar on launch) | Up from Hero/Row 0 → Top Bar (`Search` action); Down → `ShelfChipRow` → Video Rows; Left at index 0 of Hero/Row/Chips → opens Left Overlay Sidebar; Right on Sidebar → closes Sidebar & focuses content | `RowsSupportFragment` preserves selected row + horizontal card position across `PlaybackActivity` / `AppDialogActivity` / `ChannelActivity` return; empty rows filtered/skipped so 2D search never traps (`1.0.0-alpha04` lesson). |
| **Overlay Sidebar (`ExtendedHeadersSupportFragment`)** | Currently active `BrowseSection` item | Up/Down cycles sections; Right/Select opens/focuses section content; Left is `NO_ID` (no wrap-around trap) | Returning to sidebar highlights and focuses current `selectedPosition`. |
| **Top Bar (`NavigateTitleView`)** | `Search` button on Up from Hero/Row 0 | Left/Right traverses Search → Account → Language → PiP Return (skipped if `GONE`); Down returns to Hero/Row 0 or Grid top; Left from Search opens Sidebar | `onRequestFocusInDescendants` skips `GONE` orbs; disabled in `SettingsGridFragment` (`mInSettingsMode = true`). |
| **Video Grids / Shorts / MultiGrid** | Card `(0, 0)` (or Search field in `MultiVideoGridFragment`) | 2D grid up/down/left/right; Left on col 0 opens Sidebar (inside Browse) or stays clamped (inside `ChannelUploadsActivity`); Up on row 0 → Top Bar (inside Browse) or `NO_ID` | `VerticalGridView` selected position preserved; `nextFocusUp/Left` guards prevent jumping behind hidden headers. |
| **Channel (`ChannelFragment`)** | First item of Row 0 (not `ChannelHeaderPresenter` search bar, so content is 1 click away) | Up from Row 0 → Channel Header actions (Search / Subscribe / Search Settings); Down → channel shelves | Preserves row/item selection across video playback. |
| **Search (`SearchTagsFragment`)** | Search input / Voice button on fresh open; First result/tag if launched with query | Down from Search bar → Tag suggestions row → Video results rows; Up from Row 0 → Search bar | `SearchBar` explicitly maps `nextFocusDown` so IME dismissal never drops focus. |
| **Player (`PlaybackFragment`)** | Play/Pause button when controls overlay appears | Up/Down navigates Transport Dock ↔ SeekBar ↔ Secondary Actions Dock (Up from top edge hides overlay, matching `top_edge`); Left/Right seeks when overlay hidden (`TV-PC`) or navigates controls/scrubs when visible | Showing controls requests focus on Play/Pause; hiding controls returns focus to playback root so `DPAD_CENTER` toggles pause/resume (`TV-PC`). |
| **Settings (`SettingsGridFragment`)** | Selected item in left Settings rail (never Back arrow) | Right → right detail pane; Left → left rail (and Left from rail → Browse Sidebar); Up/Down scrolls list | `SettingsHubRootLayout` restores `mLastFocusedDetailView` or `mSelectedRailPosition` unchanged. |
| **Onboarding (`SignIn` / `AddDevice`)** | Primary GuidedAction (action 0) | Vertical list of `M3GuidedActionsStylist` cards; Left/Right clamped | Leanback `GuidedActionsStylist` preserves action selection across dialogs. |

---

## 8. Component Inventory

Every shared component lives in the centralized design system (`styles.xml`, `colors.xml`, `dimens.xml`, `M3Motion.java`, `TvDesignTokens.java` / `ViewUtil.java`, `ui/widgets/m3e/`, and `presenter/`):

1. **Video Card (`ComplexImageCardView` + `VideoCardPresenter`, `lb_image_card_view.xml`)**:
   - Aspect ratio: **16:9** (`208dp × 117dp` default, `20dp` grid gutters). `16dp` outer corner radius (`m3_card_corner_radius`), `12dp` inner thumbnail/info alignment, `ViewUtil.applyRoundedOutline` + background clipping fallback.
   - States: *Default* (`m3SurfaceContainer` info area, `0dp` border, `1.0x`), *Focused* (`m3SecondaryContainer` info area, `3dp` `m3Outline` stroke, `1.04x` scale, `6dp` elevation), *Pressed* (`0.96x` press dip), *Watched* (`4dp` rounded progress bar in `m3Primary`).
   - Typography: `titleMedium` (`16sp` Medium `m3OnSurface`) + `titleSmall` (`14sp` `m3OnSurfaceVariant`). Compact pill badges (`12sp` uppercase bold, `999dp` pill, `m3_badge_*_bg` with ≥4.5:1 contrast).
   - **Overlay scrim** at bottom edge of thumbnail when progress bar or badge overlaps bright artwork.
2. **Shorts Card (`ShortsCardPresenter`)**:
   - Aspect ratio: ~`9:16` (`124dp × 212dp` — matches `layouts.md` 5-column `124dp` card width), `16dp` corners, bottom gradient scrim protecting overlaid title (`14sp` Medium, `maxLines = 2`) + `3dp` `m3Outline` focus border.
3. **Channel Card (`ChannelCardPresenter`)**:
   - Clean horizontal pill/tile (`208dp × 48dp`, upgraded from cramped `36dp` height to meet TV `48dp` minimum touch/focus target and `14sp` text). Circular `32dp` channel avatar + `14sp` Medium title.
4. **Featured Hero Spotlight (`HeroSpotlightPresenter` + `hero_spotlight.xml`)**:
   - `24dp–32dp` rounded container (`m3_hero_corner_radius = 28dp` / `32dp`), right-aligned 16:9 media stage (`ImageView` thumbnail + muted `TextureView` `PlayerView` faded in on first video frame), 3-layer cinematic scrim (`EasedHorizontalScrimDrawable` + top scrim + bottom scrim), left metadata column (`maxWidth = 460dp`: `24sp` `titleLarge`/headline title `maxLines=2`, `15sp` channel, `14sp` stats/views/time), top-right pill indicators (`hero_dots_container` with active 10s progress bar + subtle `<` / `>` slide indicator pills when focused & multi-item).
   - States: *Default* (`1dp` `m3OutlineVariant` hairline, `1.0x`), *Focused* (`3dp` `m3Outline` stroke, `1.015x` subtle scale), *Pressed* (`0.985x` subtle press, triggers resume-on-click at preview position).
5. **Shelf / Row & Quick-Jump Chip Strip (`CustomListRowPresenter`, `ShelfChipPresenter`, `M3ChipBarView`)**:
   - `22sp` Medium row header (`28dp` top margin above hero/first row, `12dp` gap to cards, `20dp` card spacing).
   - `M3ChipBarView`: `40–44dp` tall pill chips (`999dp` resting → `12dp` selected/focused morph, `14sp` `labelLarge`), `3dp` focus outline on focus, `m3PrimaryContainer` when active.
6. **Buttons (`M3Button`, `TvActionButton` replacing `SearchOrbView`)**:
   - Variants: `STYLE_FILLED` (`m3Primary` / `m3OnPrimary`), `STYLE_TONAL` (`m3SecondaryContainer` / `m3OnSecondaryContainer`), `STYLE_OUTLINED` (`transparent` + `1dp` `m3OutlineVariant` → `m3SecondaryContainer` + `3dp` `m3Outline` on focus), `IconOnly` (`48dp × 48dp` pill → `14dp` square morph on focus, `1.08x` scale).
   - Top-bar actions (`Search`, `Account`, `Language`, `PiP`) replace legacy `SearchOrbView` pulsing circles with calm `M3Button` icon/pill controls (`Search` shows icon + compact `"Search"` label or `48dp` icon pill; `Exit PiP` shows icon + marquee video title pill).
7. **Dialogs & Side-Sheets (`AppDialogFragment`, `ErrorDialogFragment`, `common` `AlertDialog`s)**:
   - `AppDialogFragment`: Right-anchored modal side-sheet (`28dp` corners, `m3SurfaceContainerHighest` / `m3SurfaceContainerHigh`, `m3_dialog_backdrop` scrim behind, `48dp` horizontal / `28dp` vertical internal margins, `16sp` list items, `14sp` subtitles).
   - `common` `AlertDialog`s (`SimpleEditDialog`, `WebProxyDialog`, `AccentColorPickerDialog`, `UpdateDialogHelper`): Replace hardcoded `#A4ACBE` / `#7E879B` / `0xFFECEDF2` hexes with theme-aware `m3*` colors and `≥14sp` body/button typography (`48dp` min button height).
8. **Search (`SearchTagsFragment`, `SearchBar`, `TagPresenter`)**:
   - Modern TV search bar (`56dp` height, `999dp` pill / `28dp` rounded container, `m3SurfaceContainerHigh` → `3dp` `m3Outline` focus border, `48dp` voice mic `M3Button` beside it, `16sp` input text) + `14sp` tag suggestion chips + 16:9 video result shelves below.
9. **Loading / Empty / Error States**:
   - `ProgressBarManager`: Centered tonal pill/card indicator (`m3SurfaceContainerHigh`, `300ms` show delay `LOADING_SHOW_DELAY_MS` to avoid flashes).
   - `ErrorDialogFragment`: Centered `560dp` max-width calm container with `64dp` tinted error icon, `headlineMedium` title (`24–28sp`), `bodyLarge` explanation (`16sp`), and `M3Button` primary retry/cancel actions.
10. **Player Overlay (`PlaybackFragment`, `lb_playback_transport_controls_row.xml`)**:
    - Clean bottom dock over smooth vertical scrim: Video title (`22sp`, max 2 lines) + channel/meta (`14sp`) above `SeekBar` (`6dp` resting / `10dp` focused track, `m3Primary` fill, `18dp` glowing thumb when focused) + `15sp` tabular timestamps (`current / duration`), `14sp` quality & remaining/ending time (`tabular-nums`), and unified `48dp` circular/squircle-morph transport `ControlButton`s (`3dp` focus border + `1.08x` scale).
    - Top-right `player_overlay_wrapper` (clock/ending time) and `debug_view_group` placed strictly inside `48dp` end / `28dp` top overscan safe zone with non-overlapping layout (`debug_view_group` anchored `top|start` at `48dp`/`28dp` so it never collides with `player_overlay_wrapper` at `top|end`).

---

## 9. Screen-by-Screen Redesign Summary

- **Home / Browse (`BrowseFragment`, `VideoRowsFragment`, `NavigateTitleView`):**
  - Calm top bar with unified M3 pill/icon buttons (`Search`, `Account`, `Language`, `PiP Return`) + `28sp` tabular `M3ClockView` inside `28dp` top / `58dp` side margins.
  - Overlay Left Sidebar (`ExtendedHeadersSupportFragment`) with `3dp` focused outline + `m3SecondaryContainer` pill + `m3Primary` icon tint, `16sp` labels, safe vertical/start padding.
  - **Hero Spotlight:** Preserves 100% of functional behavior (muted `TextureView` autoplay with thumbnail until first frame, `10s` auto-advance, `pendingPosMs` resume-on-click at preview position, smooth crossfade/tone extraction, `DPAD_LEFT` at slide 0 opens sidebar), upgraded with `14sp+` stats, cleaner top-right slide/progress pill + subtle `<`/`>` focus hints when multi-slide, and `240dp` baseline height so `ShelfChipRow` + Row 0 sit cleanly in the 1080p viewport.
  - **Shelves:** `22sp` row headers, `20dp` card gutters, `3dp` focus ring + `1.04x` scale, `16sp`/`14sp` card typography, `12sp` bold pill badges.
- **Video Grids (`VideoGridFragment`, `ShortsGridFragment`, `MultiVideoGridFragment`):**
  - `58dp` horizontal / `28dp` vertical overscan-safe padding (fixing `/3` padding bug), `20dp` gutters, `clipToPadding="false"` so focused edge cards never clip.
- **Channel & Channel Uploads (`ChannelFragment`, `ChannelUploadsFragment`):**
  - Modernized `ChannelHeaderPresenter` (`channel_header.xml`): channel title (`24sp`), subscriber/video meta (`14sp`), inline search pill (`52dp` height, `3dp` focus ring) + M3 icon button for search settings, replacing legacy `SearchOrbView`.
- **Search (`SearchTagsFragment`, `lb_search_bar.xml`):**
  - Replaced legacy Leanback blue/bright `SearchOrbView` mic + flat dark bar with a pill/rounded `m3SurfaceContainerHigh` search bar (`56dp`), `16sp` input, `3dp` focus stroke, `M3Button` mic control, and `14sp` `TagCardView` pills.
- **Player (`PlaybackFragment` + `lb_playback_fragment.xml` + `lb_playback_transport_controls_row.xml`):**
  - Dual-edge gradient scrims (dithered, no banding), `48dp`/`28dp` overscan-safe margins for clock/debug (`debug_view_group` moved to `top|start` so it never overlaps `player_overlay_wrapper` at `top|end`), `14sp` quality/clock text (`tnum`), `6dp/10dp` M3 `SeekBar`, `48dp` focusable transport pills with `3dp` `m3Outline` focus border, clean `ThumbsBar` preview with `15sp` centered timestamp pill.
- **Onboarding (`SignInFragment`, `AddDeviceFragment`):**
  - `M3GuidedActionsStylist` upgraded to `3dp` focus stroke, `16sp` title / `14sp` description, `20dp` spacing, and safe `48dp`/`28dp` margins.
- **Dialogs & Error (`AppDialogFragment`, `ErrorDialogFragment`, `common` dialogs):**
  - Cohesive `28dp` rounded containers, `m3SurfaceContainerHigh`, `≥14sp` text, unified `M3Button`/focus strokes, and non-overlapping margins.
- **Settings (`SettingsGridFragment`):**
  - **Visually unchanged.** Receives clean `BrowseFragment` sidebar overlay, `NavigateTitleView.setSettingsMode(true)` top-bar fade, preserved `m3*` palette values, and clean D-pad Left/Back handoff to the sidebar.

---

## 10. Motion System

All UI animations MUST flow through `MotionSpec` (`SharedModules` / `fragment-1.1.0`) and `M3Motion` (`smarttubetv/.../util/M3Motion.java`):
- **M3 Expressive springs (Expressive scheme, `md.sys.motion.spring.*`):** expressed with Material's sanctioned cubic-bezier + duration equivalents so they run on `ViewPropertyAnimator` / `TimeAnimator` with no per-frame allocations:

  | Token | Damping / Stiffness | Curve | Duration | Used for |
  |---|---|---|---|---|
  | `fastSpatial()` | 0.6 / 800 | `(0.42, 1.67, 0.21, 0.90)` | 350ms | Card/button/chip focus scale, press release, corner morph, switch thumb |
  | `defaultSpatial()` | 0.8 / 380 | `(0.38, 1.21, 0.22, 1.00)` | 500ms | Medium surfaces (docks, panels) |
  | `slowSpatial()` | 0.8 / 200 | `(0.39, 1.29, 0.35, 0.98)` | 650ms | Full-screen surfaces |
  | `fastEffects()` | 1.0 / 3800 | `(0.31, 0.94, 0.34, 1.00)` | 150ms | Focus fill/stroke color, elevation/shadow, press dip |
  | `defaultEffects()` | 1.0 / 1600 | `(0.34, 0.80, 0.34, 1.00)` | 200ms | Medium-surface color/opacity |
  | `slowEffects()` | 1.0 / 800 | `(0.34, 0.88, 0.34, 1.00)` | 300ms | Hero tone crossfade, thumbnail fade-in |

- **Rule:** spatial values (scale, position, size, corner radius) may overshoot; effects values (color, opacity, shadow) never do. Code that consumes a spatial fraction for color MUST clamp it to `[0, 1]`. `FocusHighlightHelper.FocusAnimator` runs spatial and effects on independent durations.
- **Legacy tiers (screen transitions only):** `DURATION_FAST_MS = 150ms`, `DURATION_STANDARD_MS = 240ms`, `DURATION_SLOW_MS = 380ms` with non-overshooting `standard`, `emphasizedDecelerate` `(0.05, 0.70, 0.10, 1.00)` and `accelerate` `(0.30, 0.00, 0.80, 0.15)` curves.
- **Accessibility:** Every transition checks `M3Motion.areAnimationsEnabled(context)` and snaps immediately when reduced motion is enabled. The check is a static call on API 26+ and cached for 1s on older devices, so it never hits the settings provider on each focus change.
- **Performance:** Only GPU-friendly properties (`alpha`, `scaleX`, `scaleY`, `translationX`, `translationY`, `Drawable` paint/color) are animated, with no layout-pass (`width`/`height`/`margin`) animations during D-pad scrolling.

---

## 11. Deliberate Deviations from Android TV Guidelines

1. **Views + Modded Leanback instead of Jetpack Compose (`androidx.tv:tv-material`):** Required to keep `minSdkVersion 17`, `AGP 7.4.2`, `Kotlin 1.8.10`, `ExoPlayer 2.10.6`, and existing Leanback/Settings architecture safe without breaking legacy TV boxes.
2. **Hero Spotlight Autoplay + No Embedded CTA Button:** Retained existing functional contract (muted autoplaying preview, 10s auto-advance, resume-on-click via `pendingPosMs`, clean metadata-only overlay without a separate "Watch Now" button stealing D-pad focus) to keep one-click D-pad navigation fast and calm.
3. **In-App Search Retained (despite May 2026 `TV-SB` guideline removal):** As an independent YouTube TV client, full in-app search (`SearchTagsFragment`) and channel search are core user workflows and must remain first-class.
4. **Optional Pure-Black `.OLED` Color Schemes Retained:** Default schemes avoid `#000000` per `color-system` / `color-on-tv`, while user-selectable `.OLED` variants keep `#000000` surface for OLED TV users who prefer zero pixel glow.
5. **Configurable Double-Back Exit (`DoubleBackManager2`) & Unchanged Settings Hub:** Default Back exits cleanly per `TV-DB` / `navigation-on-tv`, while preserving the user's optional double-back setting; `SettingsGridFragment` keeps its exact existing visual design per task scope.
