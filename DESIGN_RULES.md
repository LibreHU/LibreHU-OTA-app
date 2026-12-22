# Design rules of LibreHU Apps

Read this before any UI work on the app. It covers the **store look** (`app/src/main/java/org/librehu/ota/ui/store/`),
the same in every style of LibreHU Launcher: from it the app only takes light / dark, the accent colour and the key sound
(`ui/ThemeFollower.kt`).

## Anchor

**Material You / Material 3 Expressive**, laid out like an app store: a home page with a search field and shelves
of apps, "My apps" (updates and installed apps), an app's page (icon, facts row, Uninstall + main action,
screenshots, about, what's new, channel, details, versions).

- Theme: `MaterialExpressiveTheme` with `MotionScheme.expressive()` (`ui/store/StoreTheme.kt`). Material 3 is pinned to
  1.5.0 in `gradle/libs.versions.toml`, where the Expressive APIs are public (same as LibreHU-service).
- Colours: LibreHU Launcher's light / dark and accent first (every LibreHU app follows it), then the wallpaper scheme
  on Android 12 and later, then the blue seed scheme of LibreHU-service. Only `MaterialTheme.colorScheme` roles in the
  store screens; `on-X` text on `X` surfaces only.
- Navigation: Material's navigation suite (`NavigationSuiteScaffold`): wide rail with labels on the head unit, the
  suite's default elsewhere (short navigation bar on a phone, rail on a tablet). Five destinations: Home, My apps,
  Files, System, Settings. Downloads are a bar under every page, not a destination.
- Type: Material's type scale **and its emphasized styles** (`typography.titleLargeEmphasized`…) in Google Sans Flex
  (`res/font/google_sans_flex.ttf`, SIL OFL 1.1, `third_party/GoogleSansFlex-OFL.txt`); on the head unit the same
  styles, enlarged. No hand-made bold: the emphasized style is the one step up.
- Edge to edge while the store is shown (`enableEdgeToEdge`), insets from the components; predictive back on.

## Components (Material 3 Expressive, material3 1.5.0)

| Need | Component |
|---|---|
| Any button | `Button` / `FilledTonalButton` / `OutlinedButton` / `TextButton` **with `shapes`** (`ButtonDefaults.shapes()`, or `shapesFor(height)` + `contentPaddingFor` + `textStyleFor` for the large ones): round at rest, the shape morphs when pressed |
| Icon button | `IconButton(shapes = IconButtonDefaults.shapes())` (`StoreIconButton`) |
| Main action of an app with more choices | split button (`SplitButtonLayout`, leading + trailing toggle opening its menu), large (96 dp) on the head unit, medium (56 dp) elsewhere |
| One choice among 2 or 3 | connected button group of `ToggleButton`s (`ButtonGroupDefaults.connected*ButtonShapes`), tonal colours; the segmented button is not used (replaced, m3.material.io Button groups) |
| One choice among more | `FitGroup` (`ui/store/StoreUx.kt`): one connected group when the buttons fit on one line, separate buttons over several lines otherwise (a connected group broken over two lines loses its shape) |
| Selected / other choice colours | `choiceColors()`: selected = primary, others = `surfaceContainerHighest`, the same in LibreHU-service |
| Search | `AppBarWithSearch` + `ExpandedFullScreenSearchBar` (`SearchBarDefaults.InputField`) |
| Page title | `TopAppBar` with its subtitle (live region) |
| App list rows | `ListItem` with `onClick` and `shapes` (press morph), transparent container |
| Grouped content | `Card` (filled, `surfaceContainer`, extra large corners) |
| Short wait | `LoadingIndicator`; progress: `LinearWavyProgressIndicator` / `CircularWavyProgressIndicator` |
| Featured apps | `HorizontalMultiBrowseCarousel` with `maskClip` |
| Decorative shapes | `MaterialShapes` (Cookie9Sided around a count or a symbol), never around text or an action |
| Switch | `Switch` with the check icon in the thumb when on |
| Settings-like pages (Settings, System, Files) | **as LibreHU-service** (Android 16 Settings): `PageTitle` (headline large) instead of a top app bar; `Card(title = …)` = header (title small, primary) + block of rows (surface container high, 24 dp outside, 4 dp between rows, 2 dp apart, rows of 88 dp in the car); one setting's parts in `Setting { }`; `NavRow` (symbol in a tonal circle, arrow when it opens a page) in a `RowGroup`. Home, My apps and an app's page keep the app-store look |

## Two sizes (`StoreDims`)

| | Head unit (`isHeadUnit`) | Phone / tablet |
|---|---|---|
| Smallest touch target | **76 dp** (Google Design for Driving) | 48 dp (Material) |
| Type scale | enlarged: body 24 sp, **nothing under 20 sp** | Material's default scale |
| Side margin | 24 dp | 16 dp |

The head unit is detected by LibreHU-service or the stock Jancar services being installed, or an AC8257 / AC8227L
board. Every interactive element takes `LocalStoreDims.current.target` as its minimum height.

## Tokens (`ui/store/StoreTheme.kt`)

- Spacing: `Space.xs 4 · sm 8 · md 12 · lg 16 · xl 20 · xxl 24 · xxxl 32` (dp).
- Corners (M3 Expressive scale): `Corner.small 8 · medium 12 · large 16 · largeIncreased 20 · extraLarge 28 · full`;
  app icons `IconShape` (25 %).
- Layout: `Layout.textColumnMax 840 dp`, `Layout.listColumnMin 420 dp`; focus outline `FocusRing 3 dp`.
- No `dp`, `sp` or colour literal in a store screen: add a token here first.

## Rules

1. Text: sentence case, real words, no filler. Every string in the 20 languages of the app (`values-*/strings.xml`).
2. State is never told by colour alone: a word goes with it ("Update", "Up to date", "Beta").
3. Focus visible for the steering-wheel and front keys: `Modifier.storeFocus(shape)` before `clickable`; the
   selected destination takes the focus at the first key (`Modifier.initialFocus`, keys only, nothing on touch).
4. Screen readers: titles are headings, icon buttons have a label, state lines are live regions.
5. Every list has its empty state with the action that fills it (Check now…), and a loading state.
6. Motion: Material's components and the expressive motion scheme only; no custom durations or curves, no looping
   animation except the loading indicator (short waits).
7. Icons: **Material Symbols Outlined** as vector drawables (`res/drawable/ms_*.xml`, Apache 2.0, google/material-
   design-icons), read through `ui/store/Symbols.kt`; the filled variant (`*Fill1`) for the selected destination. An
   app that is not installed shows its own store icon (`res/drawable/store_icon_*`), an app outside LibreHU a symbol
   on a tonal square.
8. Risky actions (writing a partition): the risk said in an error container before the button, a confirmation
   dialog, the old partition saved, nothing written without its SHA-256; vbmeta is never written by the app.
   Restarting (normal or to TWRP) also asks first: music, navigation and the camera stop.
9. Explanations are never cut by an ellipsis: the first sentence, then "More details" opens the rest
   (`LongText`, `DimText`). The real state, never a fixed "all OK": offline or never checked is not "Up to date".
10. Narrow screens (under 420 dp, phone with a 130 % font): buttons side by side go one under the other, the main
   action first.

## Banned (anti-slop)

Gradients on buttons or surfaces, blur / glass, card inside card, decorative pills around static metadata,
illustrations of people in empty states, decorative or looping motion, arbitrary values, a generic three-card
"features" grid.

## Checking

- Build and tests: `./gradlew :app:testDebugUnitTest :app:assembleRelease`.
- Renders without a device: Robolectric with `@GraphicsMode(NATIVE)` and `captureToImage()`, at
  `w1280dp-h720dp-land-mdpi` (head unit) and a phone size in portrait, light and dark; also 1024 × 600 and a
  360 dp phone with a 130 % font. Walk the pages back too: a list that gets shorter (5 buttons, then 3) once froze a
  `SubcomposeLayout` that read a stale count (parameters read in a slot go through `rememberUpdatedState`).
- Render with a launcher colour too (`CarThemeState(dark, accent)`): every role of the scheme comes from the accent
  (`ui/AccentScheme.kt`), no blue is left with a red accent, and texts keep 4.5:1.
