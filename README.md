# Aircraft

[简体中文](README.zh-CN.md) · English

Aircraft is a Kotlin Android vertical-scrolling shooter built on a custom `SurfaceView` + Canvas game loop. The current project includes the `:app` module plus seven Android library modules — `:foundation`, `:richtexteditor`, `:supperbanner`, `:developtools`, `:ondeviceai`, `:NFCTools`, and `:gomoku` — plus a `build-logic` included build carrying the shared Gradle convention plugins. The app combines a first-launch privacy gate, a three-screen onboarding flow, 10 time-based combat stages, boss fights, collectible power-ups, QR code, flashlight, a human-vs-AI Gomoku game, an NFC bank-card reader plus NDEF tag read/write, and an on-device bank-card / ID-card scanner with an on-device vision-model fallback, local progress saving, localized About screens, a Remote Config–driven forced-update gate, and debug-only developer tools (including an API debug tool with request history and a card scanner). The canonical repository is `https://github.com/tobecrazy/Aircraft`.

## Download


Latest published release APK (V1.8.1):

- [app-release.apk](https://github.com/tobecrazy/Aircraft/releases/download/V1.8.1/app-release.apk)

All releases: <https://github.com/tobecrazy/Aircraft/releases>

## Demo

<p align="center">
  <img src="demo.gif" alt="Aircraft Gameplay Demo" />
</p>

The demo above walks through the end-to-end player experience on a real device:

- **First-launch flow** — cinematic privacy gate over the animated `StarFieldView`, followed by the three-page Compose onboarding carousel: controls, field equipment, and mission brief.
- **Launch hub** — jet selection, continue/new-game dialog when a saved run exists, and entry points to History, Settings, and the QR/Flashlight utilities.
- **Combat gameplay** — 30 FPS `SurfaceView` rendering with drag-to-move controls, auto-firing bullets, scrolling backgrounds, the two-row tactical HUD (mission/hull cards + countdown timer), and screen-shake/damage-flash feedback.
- **Power-ups in action** — red envelopes detonating into AoE rockets, medical kits restoring HP, shields granting blink-indicated invincibility, and time freezes locking enemies in place.
- **Boss fight** — end-of-level boss with bomb attacks, scaling HP, a two-phase attack pattern (single missile shots above half HP, a 5-way spread of red orbs below half HP), the multi-phase particle explosion, and a canvas-wide multi-burst fireworks show on defeat.
- **Utility screens** — QR code scan/generate, flashlight with SOS and brightness control, device info telemetry, and the localized About / History screens.

## On-device AI Demo

<p align="center">
  <img src="demo1.gif" alt="On-device AI Demo" />
</p>

The demo above walks through the on-device AI feature, with no request leaving the phone:

- **Model management** — the On-device AI model screen (`:ondeviceai`, in Settings › Support & Tools, below the QR Code Tool): import or download a `.litertlm` model from the `modelconfig.json` catalog (Gemma 4 E4B/E2B and 12B, LFM3-VL-2B, MiniCPM-V 4, Qwen3.5-2B-VL), resume an interrupted download for the build the catalog pins now, switch models with confirmation, and delete one in a tap. A changed build is flagged as outdated and offers `Update`, which shows download progress in the model's row and replaces the installed file only after the new build passes the LiteRT metadata and SHA-256 checks.
- **Local chat** — streamed replies from the installed model, image attachments, a stop action, and adjustable sampling (max tokens, top-k, top-p, temperature, CPU/GPU accelerator) plus a system prompt, with saved sessions kept on the device. A QR code in an attached image is decoded locally and shown with the message; the decoded text is passed to the model as untrusted data, and that turn runs without skills, tools or device actions.
- **Scanner fallback** — a bank-card or ID-card still that OCR cannot read is handed to the on-device vision model, whose reply must still pass the same checksum gates before any card result is merged.

## Gomoku Demo

[Watch the Gomoku how-to-play video (MP4, 1:53, Chinese narration with bilingual subtitles)](generated-videos/gomoku-how-to-play.mp4)

The video walks through opening Gomoku from Settings, choosing rules and difficulty, placing stones, undo/pause/resign, scoring, and game history, with Chinese narration, piano background music, and Chinese/English subtitles. Sources: [gomoku-bgm.mid](generated-videos/gomoku-bgm.mid) and [gomoku-how-to-play.srt](generated-videos/gomoku-how-to-play.srt).

## Project Architecture

![Project Architecture](project_diagram.svg)

> An interactive version of the architecture (theme, pan/zoom, guided views) is available at [docs/aircraft-architecture.html](docs/aircraft-architecture.html), generated from [docs/aircraft-arch.json](docs/aircraft-arch.json). For the full UML class diagram, see [class_diagram.svg](class_diagram.svg). The Remote Config update-gate flow is diagrammed separately at [docs/remote-update-enforcement.workflow.html](docs/remote-update-enforcement.workflow.html), generated from [docs/remote-update-enforcement.workflow.json](docs/remote-update-enforcement.workflow.json); companion diagrams cover the About manual update check ([docs/about-manual-update-check.workflow.html](docs/about-manual-update-check.workflow.html) / `.workflow.json`), the end-to-end remote update chain ([docs/remote-update-chain.architecture.html](docs/remote-update-chain.architecture.html) / `.architecture.json`), the release process ([docs/release-process.workflow.html](docs/release-process.workflow.html) / `.workflow.json`), the on-device card-scan AI fallback ([docs/card-scan-on-device-ai.html](docs/card-scan-on-device-ai.html) / `.dataflow.json`), the AI chat tool-call flow ([docs/ai-chat-tool-call.html](docs/ai-chat-tool-call.html) / `.sequence.json`), and the shared theme/dialog propagation across modules ([docs/theme-dialog-workflow.workflow.html](docs/theme-dialog-workflow.workflow.html) / `.workflow.json`). The module architecture diagram (components, dependency boundaries, and host wiring) is at [docs/aircraft-module-architecture.architecture.html](docs/aircraft-module-architecture.architecture.html), generated from [docs/aircraft-module-architecture.architecture.json](docs/aircraft-module-architecture.architecture.json) with notes in [docs/aircraft-module-architecture.md](docs/aircraft-module-architecture.md). A module-level code map lives in [docs/diagrams/aircraft-code-map.html](docs/diagrams/aircraft-code-map.html) / `.json`. For detailed developer documentation, see [DOCUMENT.md](DOCUMENT.md). For release history, see [ChangeLogs.md](ChangeLogs.md).

## Class Diagram

![Class Diagram](class_diagram.svg)

### Package Overview

| Package | Color | Key Classes | Responsibility |
|---------|-------|-------------|----------------|
| `foundation/` | Amber | `AppLog`, shared Compose theme (`ui/theme/AircraftTheme.kt`), dialog helpers (`ui/dialogs/DialogCompose.kt`, `ui/dialogs/ThemedAlertDialog.kt`), centralized string resources (5 locales) | Shared logging, tactical theme/palette, Compose/native dialog helpers, and strings used by app and feature modules |
| `common/` | Green | `AircraftApplication`, `AircraftRemoteConfig`, `RepoUpdateConfig`, `RepoUpdateConfigStore`, `LauncherIconManager`, `GameStateManager` | App lifecycle, Firebase Remote Config parameters + minimum-version enforcement, repo-JSON update fallback, launcher icon selection, game-state broadcasting via SharedFlow |
| `data/` | Orange | `PlayerAircraft`, `EnemyState`, `BossState`, `RedEnvelopeState`, `RocketState`, `MedicalKitState`, `ShieldState`, `TimeFreezeState`, `PlayerGameData`, `PlayerGameDataDao`, `AppDatabase`, `ApiRequestHistory`, `ApiRequestHistoryDao`, `SettingsRepository`, `RoomApiHistoryStore`, `GameState`, `GameMode`, `GameDifficulty`, `AircraftConstants` | Data models, Room persistence, SharedPreferences repository, game state enums, HUD constants, Room-backed implementation of the dev-tools history contract |
| `ui/` (Game Engine) | Blue | `DrawBaseObject`, `Aircraft`, `DrawBackground`, `DrawHeader`, `Enemies`, `BossEnemy`, `BossFireworksEffect`, `RedEnvelopes`, `MedicalKits`, `Shields`, `TimeFreezes`, `ExplosionEffect`, `GameCoreView`, `GameHudFormatter`, `WideScreen` | 30 FPS rendering, collision detection, level progression, HUD formatting, boss-defeat fireworks |
| `richtexteditor/` | Blue-gray | `RichTextEditorView` | Reusable AAR library for rich-text input, toolbar formatting, Markdown/HTML helpers, and image-tap URL helpers |
| `supperbanner/` | Slate | `SupperBannerView`, `SupperBannerItem`, `SupperBannerImage`, `SupperBannerConfig`, `SupperBannerColors`, `SupperBannerIndicatorColors`, `SupperBannerEffect`, `SupperBannerTransition`, `SupperBannerTransformers` | Reusable AAR library for the auto-playing banner carousel (ViewPager2 + Coil), with a host-settable color palette, eleven configurable page effects, and `maven-publish` release output |
| `viewmodel/` | Teal | `GameViewModel`, `SettingsViewModel`, `LaunchViewModel`, `HistoryViewModel`, `OnboardingViewModel`, `PrivacyPolicyViewModel`, `AboutAircraftViewModel`, `AboutMeViewModel` (8 in `:app`, plus 3 UiState files) | MVVM mediation between Views and Repositories/DAOs (14 tool ViewModels + 2 UiState files live in `:developtools`; 2 ViewModels live in `:ondeviceai`; `GomokuViewModel` lives in `:gomoku`) |
| `gui/` (Presentation) | Purple | `BaseAircraftActivity`, `PrivacyPolicyAcceptActivity`, `OnboardingActivity`, `LaunchActivity`, `MainActivity`, `GameHudScreen`, `MandatoryUpdateActivity`, `HistoryActivity`, `SettingsActivity`, `SettingsScreen`, `GameSettingsActivity`, `LanguageSettingsActivity`, `AboutAircraftActivity`, `AboutMeActivity`, `PrivacyPolicyActivity`, `DataPrivacyActivity`, `StarFieldView`, `FullscreenVideoOverlay`, `ThemedMessage`, `gui/dialogs/*` (`GameDialogContent`, `UpdateDialogs`) | Game/user screens, navigation, Compose-only UI (no ViewBinding), game/update dialog content, fullscreen tutorial/victory video overlays, themed Snackbars, blocking update gate (`ThemedAlertDialog`/`DialogCompose` live in `:foundation`; tool Activities live in `:developtools`) |
| `service/` | Pink | `MusicService`, `MusicBinder` | BGM/SFX bound service (`FlashlightService` lives in `:developtools`) |
| `providers/` | Gray | `DatabaseProvider` | Singleton DB provider |
| `developtools/` | Slate-blue | `DevTools.kt` host bridge, `gui/` (15 tool Activities, incl. `CardScanActivity` and `CameraScanActivity`, plus `AppListActivity`, `AppListDialog`, `BaseAircraftActivity`, `ThemedMessage`, `dialogs/` (`DevDialogPalette`, `InfoDialogContent`)), `objectdetect/` (`Detection`, `ObjectDetector`, `YoloV8Detector`, `YuvFrameConverter`, `ObjectFrameAnalyzer`, `ObjectLabels` for localized names, `DetectionTuning`, plus the pure letterbox/decode/NMS/smoothing math in `YoloPostProcess`), `viewmodel/` (14 tool ViewModels + 2 UiState files, plus the `CaptureReadiness` / `StillCaptureGate` still-capture rules), `data/` (`ImageDetails`, `BannerDetails`, `BankCard`, `BankCardDetails`, `BankCardSlotDecoder`, `CardScan`, `CardAiReply`, `BenchStore`, `ScanMetrics`, `ContactsRepository`, `ChinaPhoneNumber`, `EmailAddress`, `LogSettings`), `repository/` (`ApiDebugRepository`, `ApiHistoryStore`, `InMemoryApiHistoryStore`), `service/` (`FlashlightService`), `ui/` (`FormFactorPreviews`, `WideScreen`), `utils/` (`DeveloperMode`, `DebugTools` per-variant, `DevPrefs`, `DevUrls`, `DataUriUtils`, `FilePickerHelper`, `CardAiReader`/`GemmaCardReader` wrapper, `CardMarks`, `IdCardPreprocessor`, `ImagePreprocessor`, `ImageQuality`, `apidebug/` (`ApiRequestValidator`, `CurlParser`, `HeaderValidator`)) | All developer/utility screens + gate, logging, history contract, the bank/ID-card scan pipeline (prompts + reply gates), and live 601-class YOLOv8n object detection on OpenCV DNN; on-device model engine/settings come from `:ondeviceai`; host wiring via `DevTools` |
| `ondeviceai/` | Violet | `data/OnDeviceAiModelStore.kt` + `data/ModelDownloader.kt` + `data/CardAiModelCatalog.kt` (model catalog from `assets/modelconfig.json`, discovery, import/download/delete/switch, prefs, `ModelCapabilities`), `data/ChatStore.kt` (sampling config + text-only history in prefs), `utils/GemmaOnDeviceReader.kt` (LiteRT-LM engine), `utils/AiPrefs.kt`, `utils/OnDeviceAiHost.kt` (host bridge for generated images), `gui/` (`BaseOnDeviceAiActivity`, `OnDeviceAiSettingsActivity`, `OnDeviceAiChatActivity`, `ChatConfigDialog`, `ChatHistoryPanel`, `ThemedMessage`), `viewmodel/` (`OnDeviceAiSettingsViewModel`, `OnDeviceAiChatViewModel`), `ui/WideScreen.kt`, `skill/` (`ChatSkill`, `SkillMarkdown`, `SkillRegistry`, `qrcode/` (`QrCodeGenerator`, `QrCodeToolSet`, `QrCodeSkill`, `QrCodeDecoder`), `flashlight/` (`FlashlightSkill`, `FlashlightToolSet`)), shared `:foundation` Compose theme, dialogs and `AppLog` | Reusable on-device vision-model engine, side-loaded/downloaded `.litertlm` model management, a local AI chat page with sampling/system-prompt settings, on-device chat history, local QR-image decoding as untrusted chat context, and `SKILL.md`-driven QR/flashlight tools, self-contained like `:supperbanner`; currently consumed as a project dependency by `:app`, `:developtools` and `:gomoku` (no maven-publish). Never depends on `:app`/`:developtools` |
| `gomoku/` | Teal | `engine/` (`Board`/`BoardGeometry`, `Model`, `PatternTable`, `Rules`, `OpeningBook`/`Openings`, `SearchEngine`/`DifficultySettings`/`SearchResult`, `ThreatSearch`, `SearchUtils`, `ModelMoveSelector`), `game/` (`GomokuSession`, `GomokuStore`/`PrefsGomokuStore`, `GomokuSettings`, `PointsCalculator`, `GomokuRecord`), `ai/` (`GomokuModelAdvisor`/`DisabledGomokuModelAdvisor`, `OnDeviceGomokuAdvisor`, `buildGomokuPrompt`/`parseModelMove`), `ui/` (`GomokuScreen`, `GomokuHistoryScreen`, `GomokuViewModel`, `GomokuUiState`, `WideScreen`), `gui/` (`GomokuActivity`, `GomokuHistoryActivity`, `BaseGomokuActivity`) | Self-contained human-vs-AI 15×15 Gomoku library (Free-style and Renju rules, search engine with quiescence/VCF/VCT, optional on-device model opponent with forced-move bypass, points and local game history), consumed by `:app` (no maven-publish); depends on `:foundation` and `:ondeviceai`, never on `:app` |
| `NFCTools/` | Amber | `emv/` (TLV, APDU, PDOL profiles, Track 2, Luhn, `EmvCardReader`, `CardInfo`/`CardBrand`/`Expiry`, `ReadResult`), `nfc/` (reader-mode tag source, IsoDep transport, availability, `SecureClipboard`), `tag/` (NDEF parsing, `TagMessage`/`TagRecord`/`TagDraft`/`TagMode`/`TagResults`, `TagReader`, `TagWriter` + `TagWritePolicy`, `TagLanguages`, `TagViewModel`), `ui/` (`NfcCardScreen`/`NfcCardViewModel`, `NfcTagScreen`, `NfcComponents`), `gui/` (`NfcCardActivity`, `NfcTagActivity`, `BaseNfcActivity`), `utils/` (`NfcPrefs`) | NFC bank-card reader for PAN + expiry (mask/reveal, 60-second sensitive clipboard, camera-scan fallback) plus a link/text NDEF reader-writer for NTAG-style tags; self-contained module consumed by `:developtools` (no maven-publish) |
| `utils/` | Light green | `ScreenUtils`, `BitmapUtils`, `HallOfHeroesNameUtils`, `CrashReporter`, `GameInterruptionShield` | Screen metrics, bitmap utilities, name formatting, fail-safe Crashlytics facade (breadcrumbs + non-fatal records, no-ops when Firebase is absent), combat DND shield (tool helpers live in `:developtools`; runtime logging lives in `:foundation`'s `AppLog`) |

### Key Relationships

- `GameCoreView` composes all game-engine objects (`Aircraft`, `Enemies`, `DrawBackground`, `DrawHeader`, `BossEnemy`, etc.) and orchestrates the 30 FPS loop
- All drawable game objects extend the abstract `DrawBaseObject` (provides `onDraw`, `updateGame`, `getEnemyBounds`)
- UI layer classes hold references to their corresponding data state classes (e.g., `Enemies` → `EnemyState`, `BossEnemy` → `BossState`)
- Activities delegate to ViewModels for data access: `MainActivity` → `GameViewModel`, `SettingsActivity` → `SettingsViewModel`, `LaunchActivity` → `LaunchViewModel`, etc.
- ViewModels mediate access to `SettingsRepository` and `PlayerGameDataDao` — Activities never access repositories or DAOs directly
- `MainActivity` binds `MusicService` and collects `GameStateManager.gameState` flow
- `MainActivity` runs the startup overlays before resuming combat: the first-run tutorial video (once, skippable), then the per-level story guide (`StoryLevelIntro`, `story_1`…`story_10`, on by default and toggled in Game Settings), then a five-second festival greeting on Lunar New Year, Dragon Boat Festival and Mid-Autumn Festival (from the device's Chinese lunar calendar). The victory video (`VictoryVideoOverlay`) plays after clearing all 10 levels and opens the Hall of Heroes when it ends; the tutorial and victory videos share `FullscreenVideoOverlay` (Media3 ExoPlayer)
- `DatabaseProvider` singleton creates `AppDatabase` (v2033), which exposes `PlayerGameDataDao` over `PlayerGameData` and `ApiRequestHistoryDao` over `ApiRequestHistory`; six explicit migrations are registered and there is no destructive fallback
- `SettingsRepository` maps difficulty strings to `GameDifficulty` enum values with `fireRateMultiplier`
- `AircraftApplication` owns the Remote Config lifecycle: it initializes `AircraftRemoteConfig`, then enforces the minimum-version gate from `onActivityResumed` and from the real-time config listener, launching or finishing `MandatoryUpdateActivity` as needed
- `:developtools` never depends on `:app`; the `DevTools` bridge is the only host hook, and `:app` supplies the Room-backed `RoomApiHistoryStore` through `DevTools.historyStoreProvider`
- The scanner pipeline stays in `:developtools`; the multimodal engine itself is `:ondeviceai`'s `GemmaOnDeviceReader`. `CardScanViewModel` outlines the card per preview frame, `CaptureReadiness` and `CardMarks` (UnionPay logo / EMV chip) confirm a still is worth capturing, `StillCaptureGate` runs one full-resolution capture, `ImagePreprocessor` rectifies it, and only a still that OCR cannot read reaches `CardAiReader`/`GemmaCardReader`, whose reply must pass the `CardAiReply` checksum gates before anything is merged
- `:NFCTools` is self-contained and consumed by `:developtools` (never the reverse): `EmvCardReader` drives `IsoDepTransceiver` through PPSE → AID → GPO → READ RECORD, `NfcCardViewModel` owns the Waiting/Reading/Success/Failure state, and `NfcCardActivity` copies through `SecureClipboard`; the camera fallback returns to `:developtools`, which opens `CardScanActivity`. `NfcTagActivity` shares the same reader-mode source: `NdefRecordParser` turns untrusted payloads into link/text records (everything else keeps only type and size), and `TagWriter` enforces `TagWritePolicy` (read-only, capacity, overwrite consent) before writing one record and reading the bytes back
- `:gomoku` is self-contained and consumed by `:app` (Settings › Support & Tools › Gomoku, below Flashlight): `GomokuViewModel` drives `GomokuSession` (rules, undo, clocks, points) and the pure-Kotlin search engine on `Dispatchers.Default`; when the local-model setting is on, `ModelMoveSelector` resolves exact forced wins/blocks, `OnDeviceGomokuAdvisor` delegates the remaining move to `:ondeviceai`'s installed chat model among ranked candidate points, and unusable or illegal replies fall back to the search engine, while points and the latest 30 records live in `gomoku_prefs`. It never depends on `:app`

## Highlights

- Custom 30 FPS `SurfaceView` engine with no third-party game framework
- Green tactical in-game shell for `MainActivity` with a mission-briefing card, pause overlay, and themed end-of-run dialogs
- First-launch privacy acceptance flow with cinematic `StarFieldView`
- Compose-powered three-page onboarding carousel (controls / field equipment / mission brief) with staggered entrance effects; page count lives in a single `PAGE_COUNT` constant that drives the pager, the page indicators, and the NEXT→LAUNCH switch
- Compose-powered Settings hub screen, with preference controls split into a dedicated Game Settings screen and a per-app language picker (system / zh-CN / zh-TW / zh-HK / en)
- Human-vs-AI Gomoku (`:gomoku`, opened from Settings below Flashlight): 15×15 board with Free-style or Renju rules, three search difficulties, optional on-device model opponent, points and local game history
- Story guide (`StoryLevelIntro`) shows `story_1`…`story_10` before the first level, after each level advance and after the tutorial video; it can be turned off in Game Settings (`story_enabled`, default on)
- First-run tutorial video (`promo/tutorial_guide.mp4`, skippable, shown once) and a non-skippable victory celebration video (`promo/victory_celebration.mp4`) after clearing all 10 levels, both in a shared `FullscreenVideoOverlay` backed by Media3 ExoPlayer
- Festival greetings for Lunar New Year, Dragon Boat Festival and Mid-Autumn Festival shown for five seconds on the game screen after the story guide, detected from the device's Chinese lunar calendar
- 10 combat levels with boss fights, scaling kill targets, and randomized scrolling backgrounds
- Combat progression is linear: clearing a level's boss advances straight to the next combat level
- Four power-up systems: red envelopes/rockets, medical kits, shields, and time freezes
- Difficulty presets that adjust fire rate: Easy (`1.2x`), Normal (`1.0x`), Hard (`0.8x`)
- Room persistence for leaderboard data and saved progress, including jet selection and difficulty
- Leaderboard top record highlighting with a medal/star badge and gold first-place styling
- History screen with a themed flat background (no bitmap artwork)
- Compose-powered About Me, Onboarding, Flashlight, and Device Info screens with localized copy and smooth transition animations
- Coil-based network image loading with crossfade animations (`AsyncImage` for Compose, `ImageView.load()` for Views)
- Image details viewer (`ShowImageDetailsActivity`) supporting both local drawables and network URLs with download capability
- `FileProvider` paths include `Pictures/`, `Download/`, and app cache, enabling shared file URIs for exported/generated assets
- Rich-text editor AAR module (`:richtexteditor`) consumed by `:developtools` (editor + QR screens), with JSON sample loading from the module `assets/example.json` and preview image tap support that opens `ShowImageDetailsActivity`; usage is documented in [docs/rich-text-editor-aar-usage.md](docs/rich-text-editor-aar-usage.md)
- Banner carousel AAR module (`:supperbanner`) consumed by the app's About screen and by `:developtools` (banner-details, rich-text editor, debug settings lab); it carries no theme or string resources, publishes as `com.young:supperbanner`, and is documented in [docs/supper-banner-aar-usage.md](docs/supper-banner-aar-usage.md)
- Utility screens for history, QR code scanning/generation/save-to-device, flashlight/SOS/brightness control, image details, device info, PDF reader (debug-only), about-aircraft, about-me, privacy policy, and debug-only developer settings including a device-contacts browser/editor
- Firebase Analytics and Crashlytics integration, with Crashlytics collection remote-gated behind a Remote Config token flag that fails open (only a fetched remote value can disable collection, and parked reports are flushed when it re-enables)
- Firebase Remote Config–driven update gate: a blocking "update required" screen when the build falls below `minimum_version`, a once-per-launch optional-update prompt when `latest_version` is higher, and real-time config updates applied on the next Activity resume
- Remote Config can select one of five adaptive launcher icon variants with the `AppIcon` parameter; the default icon is restored for invalid values, and real-time config changes are applied without restarting the app
- Optional welcome dialog driven by the `welcome_message` Remote Config parameter (or the legacy `welcomeMessage` field in the `Aircraft2026` token config), shown once per config ID and after the optional-update prompt when one is shown; the `{{welcome_message}}` placeholder renders the localized bundled string instead of remote text
- English and Chinese localization (Simplified, Taiwan Traditional, Hong Kong Traditional), switchable in-app via Settings → Language

## Color Themes

Open **Settings → Color theme**, above **Other settings**, to choose Green, Blue, Purple, Yellow, Red, or Dynamic (Material You primary). The selection is saved locally and applied live without restarting; dark backgrounds are retained.

| Theme | Accent | Starfield particle |
|-------|--------|--------------------|
| Green | `#00FF88` | Green ❉ |
| Blue | `#64B5FF` | Blue ♣ |
| Purple | `#C4A0FF` | Purple ♦ |
| Yellow | `#FFD54F` | ⭐ |
| Red | `#FF5252` | 🌹 |
| Dynamic | Material You primary | Theme-accent ❉ |

`StarFieldView` uses larger, slower-moving particles on the launch hub and first-launch screens. Emoji appearance depends on the device's emoji font. This does **not** replace the scrolling combat backgrounds or alter game rendering.

Shared Compose screens, game/clear-cache dialogs, native confirmation dialogs, and the QR-result and Hall of Heroes bottom sheets use the selected accent. Foreground feedback uses themed Snackbars instead of system-styled Toasts. Android-owned UI, such as permission prompts, file pickers, and notifications, keeps its system styling. The standalone rich-text AAR retains a Toast fallback and exposes an optional `onMessage` callback for host-specific feedback.

## Gameplay

- **Progression**: 10 combat levels with timers decreasing from 300s to 120s
- **Boss fights**: every level ends with a boss that scales from 1,000 HP to 1,900 HP. Above half HP it fires single missiles straight down; below half HP every salvo becomes a 5-shot spread of red orbs angled ±20° around straight down, with the shot count, angle, and HP threshold tunable in `BossEnemy`'s companion object
- **Controls**: drag the plane to move; bullets auto-fire during play
- **Power-ups**:
  - Red envelopes take 3 hits, then launch rockets with AoE damage
  - Medical kits restore the player to full HP
  - Shields grant temporary invincibility with a blink indicator
  - Time freezes can freeze enemies or the player for 5 seconds depending on who collects them
- **Progress persistence**: combat continuation restores the saved level, cumulative kills, and aircraft, then starts a fresh level scene
- **Story guide**: before combat begins (on the first level, after each level advance, and after the first-run tutorial video) `MainActivity` pauses the game and shows the level's story card (`story_1`…`story_10`); the setting is `story_enabled` in Game Settings, on by default, and is suppressed while the first-run tutorial video is still pending
- **Festival greetings**: on Lunar New Year, Dragon Boat Festival and Mid-Autumn Festival the game screen shows a themed five-second greeting (derived from the device's Chinese lunar calendar, leap months excluded) after the story guide; closing it resumes the level countdown
- **Tutorial and victory videos**: the first level opens with a skippable one-time tutorial video whose countdown starts fresh when it ends or is skipped; clearing all 10 levels plays a non-skippable victory celebration that opens the Hall of Heroes when it finishes. Both share `FullscreenVideoOverlay` (Media3 ExoPlayer)
- **Debug flow**: debug builds expose the `:developtools` module — Developer Settings, test-crash tooling, hidden invincible-mode toggle, an Android Dev Assistant tools hub (`AndroidDevAssistantToolsActivity`) with an app-browser module (a full-screen installed-app browser, `AppListActivity`, that replaced the former modal dialog), an activity-monitor module, a device-contacts browser/editor (`ContactsActivity`, runtime `READ_CONTACTS`/`WRITE_CONTACTS` grant), an NFC bank-card reader (`NfcCardActivity`, `:NFCTools`), an NFC tag read/write screen (`NfcTagActivity`, `:NFCTools`), an on-device card scanner (`CardScanActivity`: bank cards plus either side of a mainland ID card, detected automatically, with an on-device vision-model fallback and a model screen (`:ondeviceai` `OnDeviceAiSettingsActivity`) opened from Settings › Support & Tools), plus a QR Tool notification navigation test; release builds unlock the same screens via the About-page 8-tap gate

## Features

- 12-way per-frame collision system covering enemies, bullets, bosses, rockets, and pickups
- In-game briefing panel shows live launch context including sector, difficulty profile, and selected airframe
- Particle-based explosion effects with flash, fireball, debris, and smoke phases
- Screen shake, red damage flash, and low-health vignette effects
- Background music via `MediaPlayer` and combat SFX via `SoundPool`
- Jet selection with 4 playable plane sprites and saved `jet_plane_index`
- QR code utility with live camera scan, gallery image import, rich-text encoding input, framed preview output, and long-press save to device
- Bank-card and ID-card scanner (`CardScanActivity`): on-device ML Kit text recognition (Latin for bank cards, bundled Chinese for ID cards), Luhn / GB 11643 validation, and three-frame confirmation. Live scanning is sequential: preview frames only detect the card outline (colour mask, OpenCV edge fallback, edge support required); a card that holds still and sharp, confirmed by its UnionPay logo or EMV chip, triggers one focused full-resolution still, the preview pauses while the in-memory crop is rectified and read, and a failed read resumes the preview. A card result also carries its expiry, printed networks and issuing bank, read from the full-card text only. Gallery images switch live scanning off and run through the same parsers with EXIF rotation and contrast enhancement; the ID mode accepts either side and detects it from the content (checksum-valid number = portrait side, printed emblem markers = national-emblem side)
- NFC bank-card reader (`:NFCTools`): `NfcCardActivity` uses Reader Mode and read-only EMV (SELECT PPSE → AID by priority → GPO → READ RECORD over AFL, with CN/HK/TW/MO PDOL profile fallback), requires both PAN and expiry plus a Luhn-valid PAN, shows the number masked until revealed, copies through a sensitive clipboard that clears after 60 seconds, keeps `FLAG_SECURE` on, and hands a camera-scan fallback back to `:developtools`. Opened from Developer Settings › Internal tools, below the card-scan row
- NFC tag read/write (`:NFCTools`): `NfcTagActivity` keeps the screen on and reads NDEF records in reader mode, interpreting link and text payloads (other records show only type and size) and opening `http`/`https` links only. Write mode composes one link or text record (language picked from the app locale), formats a blank tag in one step, refuses a locked tag or one too small, asks before replacing an existing message, and verifies an already formatted tag by reading the bytes back. Opened from Developer Settings › Internal tools, below the NFC bank-card row
- On-device AI fallback for the scanner: a gallery or still image that OCR cannot read, or reads only by stitching fragments, is read by an on-device vision model (LiteRT-LM `.litertlm`). Its reply is parsed by `CardAiReply` and must pass the same checksum gates, and only redacted counts and timings reach the `CardScanAi` trace. Models are imported or downloaded (the models listed in `modelconfig.json`, downloaded from hf-mirror's `litert-community`; an interrupted download resumes and can be cleared in one tap; each entry pins a SHA-256 and a changed build is flagged for update with an `Update` action that shows its download progress and replaces the installed file once the new build is verified; an interrupted download resumes only when it was started for the build the catalog pins now), kept, switched (with confirmation) and deleted on the On-device AI model screen (`:ondeviceai`), opened from Settings › Support & Tools; a model no LiteRT backend can load on this device is remembered in `AiPrefs` until the file changes or the app updates, so it is not retried on every scan
- Gomoku (`GomokuActivity`, `:gomoku`), opened from Settings › Support & Tools below Flashlight: human-vs-AI 15×15 with Free-style (five or more wins, no forbidden moves) or Renju rules (Black must make exactly five and loses on overline, double-four or double-three), three search difficulties (Easy depth 2, Normal depth 4–6 with VCF/VCT, Hard depth 8–12 with PVS/VCF/VCT), a choice of Black or White, unlimited undo (or a setting to disable it), pause/restart/resign, slow-move alerts (hint at 30s, vibrate and alert at 60s then every 30s, no forfeit), points and the latest 30 game records kept in local prefs, process-death restore, and the screen kept awake during play. An optional setting lets the installed on-device chat model choose AI moves among strong candidates while exact forced wins/blocks stay tactical and unusable replies fall back to the search engine; background and paused time are excluded from the clocks
- Local on-device AI chat (`OnDeviceAiChatActivity`, `:ondeviceai`), opened from the model screen: streamed replies over the installed `.litertlm` model with image attachments, a stop action, adjustable sampling (max tokens, top-k, top-p, temperature, CPU/GPU accelerator) and a system prompt, saved sessions kept on this device, and a Material 3 tactical UI built on the shared `:foundation` theme; nothing typed there leaves the phone
- Chat skills: each `assets/*SKILL.md` becomes a chip that adds its instruction and LiteRT-LM `ToolSet` to chat. The QR skill renders a 512 px code (ZXing, 900 UTF-8 bytes max) and preserves its payload in history; explicit requests have a local fallback if the model omits the tool call. The flashlight skill controls `FlashlightService` through the host bridge, with the same fallback for clear on/off commands. Skill chips remain usable when model metadata reports no function calling. Chat model selection stays independent from the scanner model
- Flashlight utility backed by a camera-type foreground service (`FlashlightService`): Camera2 torch on/off, SOS blink mode with `PARTIAL_WAKE_LOCK` for accurate pacing when the screen is off, Android 13+ brightness levels, persistent notification with a "Turn off" action, and a one-shot battery-optimization whitelist prompt that fires after the first successful torch-on
- Device information screen (`DeviceInfoActivity`, Jetpack Compose) with CPU, memory, disk, battery, and network telemetry; the hero card places Current Time and Uptime side by side, and the System Info card places Screen Resolution and Boot Time side by side, while a foldable's hinge reports FLAT (unfolded) — both stack otherwise, via Jetpack WindowManager posture detection
- Runtime app-log switch: `AppLog` in `:foundation` gates every `android.util.Log` call on a `@Volatile` flag seeded from `BuildConfig.DEBUG` and toggled from Settings → Assistant Tools; the toggle persists in DataStore Preferences, and the per-module log checks (`checkAppLogUsage`, `checkFoundationLogUsage`, `checkDevLogUsage`, `checkAiLogUsage`) fail `lint*` if any production source bypasses `AppLog` for `android.util.Log`. `checkFoundationStringUsage` fails `lint*` on locale parity mismatches or unreferenced default strings
- Remote Config update enforcement runs in `ActivityLifecycleCallbacks` rather than a base class: `AircraftApplication` re-checks the version on every `onActivityResumed` and again whenever a real-time config update activates, so the gate applies to every Activity without them opting in. `MandatoryUpdateActivity` disables the back button and finishes itself once the requirement is lifted; a malformed version string fails open (treated as "no update needed")
- Robolectric coverage for onboarding, privacy gate, About Me Compose UI wiring, leaderboard styling, and gameplay formulas; the `:developtools` suite covers every tool screen (QR, flashlight, device info incl. foldable layout, PDF, API debug, contacts, banner details, card scan) plus the scan rules (`CaptureReadiness`, `CardMarks`, `StillCaptureGate`, `BankCardDetails`) while `:ondeviceai` covers the model store and the AI settings and chat screens; device-only checks (`GemmaCardReaderTest`, `OpenCvSupportTest`) live in `:developtools`' androidTest set

## Project Structure

```text
settings.gradle.kts                  # includeBuild("build-logic"); FAIL_ON_PROJECT_REPOS (new repos only here)
build.gradle.kts                     # apply-false plugin registry + kotlin-gradle-plugin buildscript pin (KGP 2.4.21)
gradle/
├── libs.versions.toml              # Single source of versions (incl. compile/min/target SDK) and the android-gradle library
└── wrapper/gradle-wrapper.properties # Pinned Gradle 9.9.3 wrapper (never a system Gradle)
app-update.json                      # Generated release fallback (minimum_version/latest_version/update_url/app_icon/welcomeMessage/showWelcome)
# Root also holds .gitignore, README.md, README.zh-CN.md, AGENTS.md, DOCUMENT.md, ChangeLogs.md, LICENSE,
# NFCTools.md, skills-lock.json, class_diagram.svg,
# project_diagram.svg, demo.gif, gradle.properties, gradlew(.bat),
# create-release-gh.sh, .github/workflows/android.yml, `.agents/skills/`, and `.codebuddy/skills/`.
docs/                                 # Architecture/workflow/dataflow diagrams (`.json` source + generated `.html` / `.visual-check.*`), module plans, and AAR usage docs; `docs/diagrams/` holds the code map and module map

build-logic/                         # Included build: shared compile setup, never shipped in the APK
├── settings.gradle.kts              # Private `libs` catalog wired to ../gradle/libs.versions.toml
└── convention/
    ├── build.gradle.kts             # kotlin-dsl; compileOnly AGP + JUnit tests; registers aircraft.android.* plugins
    ├── src/main/kotlin/aircraft/buildlogic/
    │   ├── AircraftAndroidLibraryPlugin.kt      # com.android.library + compileSdk 37.1 / minSdk 33, Java 17, unit-test resources
    │   ├── AircraftAndroidComposePlugin.kt      # Compose switch + BOM platform for library modules
    │   ├── AircraftAndroidApplicationPlugin.kt  # com.android.application + target SDK 37 + Compose
    │   ├── ConfigureAndroid.kt                  # Shared android {} setup: SDK levels, Java 17, test resources
    │   ├── ConfigureCompose.kt                  # Compose build feature + BOM platform
    │   ├── LibsExt.kt                           # Typed accessors over the version catalog
    │   ├── LogCheckTask.kt                      # checkFoundationLogUsage/checkAppLogUsage/checkDevLogUsage/checkAiLogUsage (configuration-cache safe)
    │   ├── StringUsageCheckTask.kt              # checkFoundationStringUsage: locale parity + unreferenced default strings
    │   └── DuplicateDependencyCheckTask.kt      # Scans build scripts for a catalog module declared twice
    └── src/test/kotlin/aircraft/buildlogic/
        ├── LogCheckTest.kt                      # 9 cases over the shared log-matching core (`:convention:test`)
        ├── StringUsageCheckTest.kt              # String-reference parsing + locale parity cases
        └── DuplicateDependencyCheckTest.kt      # Catalog alias parsing + duplicate detection cases

foundation/
├── build.gradle.kts                    # aircraft.android.library convention; buildConfig + checkFoundationLogUsage/checkFoundationStringUsage
├── src/main/AndroidManifest.xml        # Empty library manifest
├── src/main/java/com/young/foundation/
│   ├── AppLog.kt                       # Shared runtime log wrapper; the only production importer of android.util.Log
│   └── ui/
│       ├── theme/AircraftTheme.kt      # Shared tactical theme/palette, theme ids, and preference helpers
│       └── dialogs/
│           ├── DialogCompose.kt        # Compose content hosted in a classic Dialog, wrapped in AircraftTheme
│           └── ThemedAlertDialog.kt    # Native Material alert theming, live theme listener, corner radius parameter
└── src/main/res/                       # Centralized strings for app, developtools, ondeviceai, NFCTools, richtexteditor and gomoku (5 locales: values, values-en-rGB, values-zh, values-zh-rTW, values-zh-rHK)

richtexteditor/
├── build.gradle.kts                    # aircraft.android.library convention; builds richtexteditor-*.aar
├── consumer-rules.pro                  # Consumer ProGuard rules shipped with the AAR
├── src/main/AndroidManifest.xml
├── src/main/java/com/young/richtext/
│   └── RichTextEditorView.kt           # Reusable rich-text editor custom view and HTML/Markdown helpers
├── src/main/res/
│   └── layout/view_rich_text_editor.xml
└── src/test/java/com/young/richtext/
    └── RichTextEditorViewTest.kt       # Markdown conversion, plain-text escaping, image-tap URL round-trip, preview format

supperbanner/
├── build.gradle.kts                    # aircraft.android.library convention; builds + maven-publishes supperbanner-*.aar
├── consumer-rules.pro
├── src/main/AndroidManifest.xml
├── src/main/java/com/young/supperbanner/
│   ├── SupperBannerView.kt             # Auto-playing ViewPager2 banner carousel custom view
│   ├── SupperBannerItem.kt             # Banner item model + sealed SupperBannerImage (Local/Network)
│   ├── SupperBannerConfig.kt           # Auto-play interval bounds and clamping
│   ├── SupperBannerColors.kt           # SupperBannerColors + SupperBannerIndicatorColors palettes for host theming
│   ├── SupperBannerTransition.kt       # SupperBannerEffect enum + SupperBannerTransition tuning knobs
│   └── SupperBannerTransformers.kt     # ViewPager2.PageTransformer implementations, one per effect
├── src/main/res/drawable/
│   └── ic_placeholder.xml              # Coil placeholder/error drawable
└── src/test/java/com/young/supperbanner/
    ├── SupperBannerConfigTest.kt       # Transition-time clamping coverage
    ├── SupperBannerViewColorsTest.kt   # Palette defaults, setColors repaint, and copy() isolation
    └── SupperBannerTransformerTest.kt  # Per-effect transform math, clamping, and the shader fallback path

developtools/
├── build.gradle.kts                    # aircraft.android.library + aircraft.android.compose conventions; deps stay in-module
├── consumer-rules.pro                  # Class-name-only keeps for the 15 tool Activities, FlashlightService, gate, and DevTools bridge
├── src/main/AndroidManifest.xml        # 15 tool Activities + FlashlightService + module permission set (merged into :app)
├── src/main/assets/
│   ├── example.json                    # Rich-text editor JSON sample
│   ├── object_detection/               # yolov8n-oiv7.onnx (Open Images V7, 601 classes, AGPL-3.0) + labels_oiv7.txt
│   └── rich_text_default.html          # Rich-text editor default content
├── src/main/java/com/young/developtools/
│   ├── DevTools.kt                     # Host bridge: openActivityMonitor / onInvincibleChanged / historyStoreProvider / onLogEnabledChanged
│   ├── gui/                            # 15 tool Activities (incl. CardScanActivity, CameraScanActivity, and the full-screen AppListActivity browser; AppListDialog.kt keeps the shared list data/query/filter helpers) + BaseAircraftActivity/ThemedMessage copies + dialog content (shared dialog helpers live in :foundation)
│   ├── objectdetect/                   # YOLOv8n on OpenCV DNN: letterbox, channel-major decode, class-aware NMS, EMA smoothing, YUV→RGB, CameraX analyzer
│   ├── viewmodel/                      # 14 tool ViewModels + 2 UiState files, plus CaptureReadiness / StillCaptureGate (history via ApiHistoryStore, never Room directly)
│   ├── data/                           # ImageDetails, BannerDetails, BankCard, BankCardDetails, BankCardSlotDecoder, CardScan, CardAiReply, BenchStore, ScanMetrics, ChinaPhoneNumber, ContactsRepository, EmailAddress, LogSettings
│   ├── repository/                     # ApiDebugRepository (OkHttp/Gson) + ApiHistoryStore contract + InMemoryApiHistoryStore
│   ├── service/                        # FlashlightService (foregroundServiceType=camera)
│   ├── ui/                             # FormFactorPreviews + WideScreen (Compose theme from :foundation)
│   └── utils/                          # DeveloperMode, DevPrefs (same aircraft_prefs file/keys), DevUrls, DataUriUtils, FilePickerHelper, CardAiReader/GemmaCardReader wrapper, CardMarks, IdCardPreprocessor, ImagePreprocessor, ImageQuality, apidebug/
├── src/debug|release/java/com/young/developtools/utils/
│   └── DebugTools.kt                  # Source-set split gate: debug isEnabled=true, release=false no-op
├── src/main/res/                       # Tool drawables/anim, colors + Theme.Aircraft.Common fallback, DialogAnimation + QrToolBottomSheet styles
├── src/test/java/com/young/developtools/ # Module Robolectric/JUnit suites
└── src/androidTest/java/com/young/developtools/ # Connected screen tests (device) + device-only model/OpenCV/object-detection checks (GemmaCardReaderTest, OpenCvSupportTest, YoloV8DetectorTest, YuvFrameConverterTest, BankCardBenchTest, GalleryCardRecognitionTest)

NFCTools/
├── build.gradle.kts                    # aircraft.android.library + compose; depends on :foundation for shared strings
├── consumer-rules.pro                  # No reflection or keep rules needed
├── src/main/AndroidManifest.xml        # NFC permission (uses-feature required=false) + NfcCardActivity / NfcTagActivity
├── src/main/java/com/young/nfctools/
│   ├── emv/                            # Tlv/TlvParser, Apdu/ApduResponse, Hex, PdolBuilder/TerminalProfile,
│   │                                   # Track2Parser, Luhn, EmvCardReader, CardInfo/CardBrand/Expiry, ReadResult
│   ├── nfc/                            # NfcTagSource (reader mode), IsoDepTransceiver, NfcAvailability, SecureClipboard
│   ├── tag/                            # NdefRecordParser, TagMessage/TagRecord/TagDraft/TagMode/TagResults, TagReader, TagWriter + TagWritePolicy, TagLanguages, TagViewModel
│   ├── ui/                             # NfcCardScreen + NfcCardViewModel, NfcTagScreen, shared NfcComponents (Compose theme from :foundation)
│   ├── gui/                            # NfcCardActivity, NfcTagActivity + BaseNfcActivity
│   └── utils/                          # NfcPrefs (reads the host theme from the shared aircraft_prefs file)
├── src/main/res/                       # theme/color fallback, back icon; strings come from :foundation
└── src/test/java/com/young/nfctools/   # EMV parser/reader tests (scripted transceiver), ViewModel retry, screen previews/state

gomoku/
├── build.gradle.kts                    # aircraft.android.library + compose; depends on :foundation and :ondeviceai
├── consumer-rules.pro                  # No reflection or keep rules needed
├── src/main/AndroidManifest.xml        # VIBRATE permission + GomokuActivity / GomokuHistoryActivity
├── src/main/java/com/young/gomoku/
│   ├── ai/                             # GomokuModelAdvisor + OnDeviceGomokuAdvisor (optional LiteRT-LM chat-model opponent)
│   ├── engine/                         # Board/BoardGeometry, Model (Stone/Point/RuleProfile/Difficulty/GameResult),
│   │                                   # PatternTable, Rules (Free-style + Renju forbidden moves), OpeningBook/Openings,
│   │                                   # SearchEngine/DifficultySettings/ThreatSearch, SearchUtils, ModelMoveSelector
│   ├── game/                           # GomokuSession (rules, clocks, undo), GomokuStore/PrefsGomokuStore, PointsCalculator, records
│   ├── ui/                             # GomokuScreen, GomokuHistoryScreen, GomokuViewModel, GomokuUiState, WideScreen
│   └── gui/                            # GomokuActivity, GomokuHistoryActivity + BaseGomokuActivity
├── src/main/res/                       # theme/color fallback, back icon; strings come from :foundation
├── src/test/java/com/young/gomoku/     # Engine rules/search/opening-book, session/points/store, model advisor (incl. OnDeviceGomokuAdvisorTest)/selector, screen and ViewModel suites
└── src/androidTest/java/com/young/gomoku/ # Connected Gomoku screen smoke tests

ondeviceai/
├── build.gradle.kts                    # aircraft.android.library + compose; LiteRT-LM dependency, buildConfig, shared :foundation logging/strings
├── consumer-rules.pro                  # Keeps com.google.ai.edge.litertlm.** for its JNI callbacks
├── src/main/AndroidManifest.xml        # OnDeviceAiSettingsActivity + OnDeviceAiChatActivity + optional OpenCL/vndksupport hints
├── src/main/assets/                    # modelconfig.json catalog + QRCodeSKILL.md / FlashlightSKILL.md
├── src/main/java/com/young/ondeviceai/
│   ├── data/                           # OnDeviceAiModelStore, CardAiModelCatalog, ModelDownloader, ChatStore
│   ├── gui/                            # OnDeviceAiSettingsActivity + OnDeviceAiChatActivity (opened from Settings › Support & Tools, no developer gate) + BaseOnDeviceAiActivity + ChatConfigDialog + ChatHistoryPanel + ThemedMessage (shared dialogs live in :foundation)
│   ├── skill/                          # ChatSkill, SkillMarkdown, SkillRegistry + qrcode/ (QrCodeGenerator, QrCodeDecoder, QrCodeSkill, QrCodeToolSet) and flashlight/ (FlashlightSkill, FlashlightToolSet)
│   ├── ui/                             # WideScreen (Compose theme from :foundation)
│   ├── utils/                          # GemmaOnDeviceReader (LiteRT-LM), AiPrefs, OnDeviceAiHost
│   └── viewmodel/                      # OnDeviceAiSettingsViewModel + OnDeviceAiChatViewModel
├── src/main/res/                       # drawables, Theme.Aircraft.Common + color fallback; strings come from :foundation
├── src/test/java/com/young/ondeviceai/ # Model store, downloader, chat store, QR decoder/skills and settings/chat ViewModel+Activity suites
└── src/androidTest/java/com/young/ondeviceai/ # Connected tool-set tests (QrCodeToolSetTest, FlashlightToolSetTest)

app/
├── build.gradle.kts                    # aircraft.android.application convention + KSP/Firebase plugins; signing, R8, buildTools 37.0.0, generateRepoUpdateConfig, checkAppLogUsage stay here
├── proguard-rules.pro                  # Release keeps: explicit enums values()/valueOf(), Crashlytics attributes, -dontwarn (see R8 below)
├── google-services.json                # Firebase project config (Analytics + Crashlytics + Remote Config)
├── src/main/AndroidManifest.xml        # Launcher gate, launcher-icon aliases, permissions, FileProvider
├── src/main/assets/                    # privacy_policy.html (+ en / zh-hant variants) + promo/ tutorial and victory videos with posters
├── src/main/res/                       # drawables, anim, raw, xml, night + sw600dp/sw1240dp; strings come from :foundation
├── src/main/java/com/young/aircraft/
│   ├── common/
│   │   ├── AircraftApplication.kt          # Application entry point; emits LOW_MEMORY events, refreshes the repo-update fallback JSON at startup, and enforces the minimum-version / optional-update prompts on every resume
│   │   ├── AircraftRemoteConfig.kt         # Firebase Remote Config singleton: typed parameters, token JSON, version compare, Crashlytics collection toggle
│   │   ├── LauncherIconManager.kt          # internal object switching the enabled launcher activity-alias for the Remote Config `AppIcon` variant (1..5, invalid → 1); debug builds pin LauncherIcon1 so the IDE launch target stays valid
│   │   ├── RepoUpdateConfig.kt             # Repo `app-update.json` fallback: data class + RepoUpdateConfigStore (Firebase REMOTE wins; jsDelivr + raw fetched together, freshest `latest_version` kept)
│   │   └── GameStateManager.kt             # SharedFlow game-state broadcaster + debug invincible flag
│   ├── data/
│   │   ├── AppDatabase.kt                  # Room database (v2033) + explicit migrations 2027→2033
│   │   ├── ApiRequestHistory.kt            # API Debug Tool request/response history entity (incl. responseHeaders column)
│   │   ├── ApiRequestHistoryDao.kt         # History DAO: insert/queryById/queryAll/deleteById/deleteAll
│   │   ├── PlayerGameData.kt               # Saved run entity
│   │   ├── PlayerGameDataDao.kt            # Leaderboard/save DAO; replaceForPlayer() @Transaction
│   │   ├── PlayerAircraft.kt               # Player HP and damage model
│   │   ├── EnemyState.kt                   # Enemy position and bullet state
│   │   ├── BossState.kt                    # Boss HP, bombs (incl. spread-shot velocity), and sprite state
│   │   ├── RedEnvelopeState.kt             # Red envelope pickup state
│   │   ├── RocketState.kt                  # Rocket projectile state
│   │   ├── MedicalKitState.kt              # Medical kit pickup state
│   │   ├── ShieldState.kt                  # Shield pickup state
│   │   ├── TimeFreezeState.kt              # Time-freeze pickup state
│   │   ├── GameMode.kt                     # Persisted combat mode
│   │   ├── GameDifficulty.kt               # EASY/NORMAL/HARD enum with fireRateMultiplier
│   │   ├── AircraftConstants.kt            # HUD labels/colors, intent extras, URLs, privacy asset paths
│   │   ├── SettingsRepository.kt           # SharedPreferences store: privacy, onboarding, difficulty, audio, six-theme palette, story guide, tutorial-video flag, install ID
│   │   ├── RoomApiHistoryStore.kt           # ApiHistoryStore backed by the api_request_history table (wired via DevTools)
│   │   ├── GameState.kt                    # PLAYING / PAUSED / GAME_OVER / LEVEL_COMPLETE / GAME_WON / LOW_MEMORY
│   ├── gui/
│   │   ├── PrivacyPolicyAcceptActivity.kt  # Launcher privacy gate
│   │   ├── BaseAircraftActivity.kt         # Compose + Material3 base for the app screens (MainActivity and MandatoryUpdateActivity are the exceptions); initializeViewModel → initializeUI if (!isFinishing)
│   │   ├── OnboardingActivity.kt           # Compose three-page onboarding carousel (HorizontalPager); PAGE_COUNT drives pages/indicators/button
│   │   ├── LaunchActivity.kt               # Main menu, jet selection, continue-game dialog
│   │   ├── MainActivity.kt                 # Game host: GameCoreView via AndroidView + GameHudOverlay, pause flow, dialogs, DB save, tutorial/victory videos, story guide and festival greetings
│   │   ├── MandatoryUpdateActivity.kt      # Blocking "update required" screen (ComponentActivity, back disabled); openUpdatePage() falls back market:// → web store
│   │   ├── GameHudScreen.kt                # Compose HUD overlay (live, stacked over GameCoreView in MainActivity); ui/DrawHeader.kt still draws the in-surface stats readout
│   │   ├── HistoryActivity.kt              # Compose leaderboard with top-record styling and deletion
│   │   ├── SettingsActivity.kt             # Navigation hub over SettingsScreen's SettingsDestination list
│   │   ├── SettingsScreen.kt               # Compose settings presentation + SettingsDestination enum (Gomoku row sits below Flashlight; on-device AI model row sits below QR Code Tool, outside the developer gate)
│   │   ├── GameSettingsActivity.kt         # Difficulty / audio / color-theme / story-guide screen (Settings → Game settings)
│   │   ├── LanguageSettingsActivity.kt     # Per-app locale picker: follow system, zh-CN, zh-TW, zh-HK, en
│   │   ├── AboutAircraftActivity.kt        # Project overview, GitHub link, manual check-for-updates card, and clickable project image viewer
│   │   ├── AboutMeActivity.kt              # Compose-based developer profile and project details screen
│   │   ├── PrivacyPolicyActivity.kt        # Standalone privacy policy viewer
│   │   ├── DataPrivacyActivity.kt          # Delete on-device data + withdraw consent (re-opens the privacy gate on next launch)
│   │   ├── ThemedMessage.kt                # Themed Material Snackbar factory (replaces system Toasts)
│   │   ├── StarFieldView.kt                # Animated cinematic background
│   │   ├── FullscreenVideoOverlay.kt       # Tutorial / victory full-screen video overlays + fitVideoSize / shouldShowTutorialVideo helpers
│   │   └── dialogs/
│   │       ├── GameDialogContent.kt        # Compose game-over / level-complete / victory content + palette/stat models
│   │       └── UpdateDialogs.kt            # Shared update prompts: showUpdateAvailableDialog() (app-wide + About manual check) and showAlreadyLatestVersionDialog()
│   ├── providers/
│   │   └── DatabaseProvider.kt             # Singleton Room provider (explicit migrations, no destructive fallback)
│   ├── service/
│   │   └── MusicService.kt                 # Bound BGM + SFX playback service (MusicBinder inner class); FlashlightService lives in `:developtools`
│   ├── ui/
│   │   ├── GameCoreView.kt                 # Main game loop, collision orchestration, gameCommands/pendingPlayerTouch queues
│   │   ├── DrawBaseObject.kt               # Base drawable/update contract
│   │   ├── DrawBackground.kt               # Mirrored seamless background renderer
│   │   ├── DrawHeader.kt                   # Two-row in-canvas HUD: mission/hull cards top, timer below
│   │   ├── Aircraft.kt                     # Player sprite and bullet system
│   │   ├── Enemies.kt                      # Enemy spawning, movement, and bullets
│   │   ├── BossEnemy.kt                    # Boss AI, bombs, low-HP spread shot, and scaling HP
│   │   ├── BossFireworksEffect.kt          # Multi-burst particle fireworks played across the canvas on boss defeat
│   │   ├── RedEnvelopes.kt                 # Rocket power-up and explosion handling
│   │   ├── MedicalKits.kt                  # HP pickup spawning and lifetime rules
│   │   ├── Shields.kt                      # Shield pickup spawning and lifetime rules
│   │   ├── TimeFreezes.kt                  # Freeze pickup spawning and 5s freeze logic
│   │   ├── ExplosionEffect.kt              # Particle explosion effect
│   │   ├── GameHudFormatter.kt             # HUD data formatting (time, health %, score)
│   │   ├── WideScreen.kt                   # Modifier.maxContentWidth() for tablet/foldable Compose layouts
│   ├── utils/
│   │   ├── BitmapUtils.kt                  # Bitmap loading, scaling, mirroring, rotation
│   │   ├── CrashReporter.kt                # Firebase Crashlytics facade: breadcrumb logging + non-fatal record(log(key, value) pairs); fails safe when Firebase is absent, expected control-flow exceptions only log a breadcrumb
│   │   ├── GameInterruptionShield.kt       # Combat Do-Not-Disturb shield: requests DND full-suppression during dogfights; null when unauthorized (callers fall back to auto-pause)
│   │   ├── HallOfHeroesNameUtils.kt        # Hero-name formatting and anonymous fallback logic
│   │   ├── ScreenUtils.kt                  # Screen metrics and dp/sp conversions
│   └── viewmodel/
│       ├── GameViewModel.kt                # Save/load game, sound prefs, player ID (MainActivity)
│       ├── SettingsViewModel.kt            # Difficulty + sound toggles StateFlow (SettingsActivity, GameSettingsActivity)
│       ├── SettingsUiState.kt              # UI state data class for settings screen
│       ├── LaunchViewModel.kt              # Saved-game check and delete (LaunchActivity)
│       ├── HistoryViewModel.kt             # Leaderboard data loading and deletion (HistoryActivity)
│       ├── HistoryUiState.kt               # UI state data class for history screen
│       ├── OnboardingViewModel.kt          # Onboarding completion gate (OnboardingActivity)
│       ├── PrivacyPolicyViewModel.kt       # Privacy acceptance gate (PrivacyPolicyAcceptActivity)
│       ├── AboutAircraftViewModel.kt       # Project info StateFlow (AboutAircraftActivity)
│       ├── AboutAircraftUiState.kt         # UI state for about-aircraft screen
│       └── AboutMeViewModel.kt             # Developer profile data (AboutMeActivity)
├── src/test/java/com/young/aircraft/    # Robolectric/JUnit suites (gameplay formulas, screens, migrations)
└── src/androidTest/java/com/young/aircraft/     # Connected screen tests under gui/ (device/emulator) + QrToolCallAcceptanceTest / ToolCallDiagnosticTest

```

## Tests

`app/src/test` includes:

- data-model tests for gameplay and persistence state classes
- `GameCoreViewFormulaTest` for level duration and kill-target math
- `HistoryActivityTest` for Compose leaderboard first-place badge visibility, gold score styling, and deletion
- `SettingsActivityTest` for Compose settings controls, navigation, and cache-clear dialog wiring
- `GameSettingsActivityTest` and `LanguageSettingsActivityTest` for the split preference and per-app locale screens
- `AircraftThemeTest` and `ThemedAlertDialogTest` for accent propagation and themed transient UI
- `AppDatabaseMigrationTest` for the registered 2027→2033 Room migrations (incl. `api_request_history` creation and the `responseHeaders` column)
- `GameStateManagerTest` for game-state emission
- `BitmapUtilsTest`, `HallOfHeroesNameUtilsTest` for the utility layer
- `AboutMeActivityTest` for localized About Me copy, repo URL rendering, and back navigation
- `AboutAircraftActivityTest` and `PrivacyPolicyActivityTest` for the remaining Compose screens
- `SettingsRepositoryTest` for the SharedPreferences-backed settings store
- `MainActivityTest` for tactical overlay behavior, mission-briefing chips, low-memory pause handling, tutorial skipping, and the lunar festival date table
- `TutorialVideoOverlayTest` and `VictoryVideoOverlayTest` for the first-run tutorial visibility rule and the fullscreen cover-size calculation
- `MandatoryUpdateActivityTest`, `MandatoryUpdateUrlTest`, and `AboutUpdateCheckTest` for the forced-update screen, its update-page fallback chain, and the manual About update check
- `DataPrivacyActivityTest`, `PrivacyPolicyFontScaleTest`, `PrivacyPolicyAssetTest`, and `BaseAircraftActivityTest` for the remaining app screens and helpers
- `LauncherIconManagerTest`, `RoomApiHistoryStoreTest`, and `GameInterruptionShieldTest` for launcher-icon switching, the Room-backed API history store, and the combat DND shield
- `DrawBackgroundTest` for seamless mirrored tile coverage
- `GameCoreViewCollisionTest` for per-frame collision resolution
- `GameHudFormatterTest` and `RedEnvelopesTest` for HUD formatting and the rocket power-up
- `OnboardingActivityTest` and `PrivacyPolicyAcceptActivityTest` for first-run flow behavior, including walking the carousel to the last page and the time-freeze power-up entry
- `LaunchActivityTest` for saved-game detection, continue/new-game dialog, and jet selection
- `BossFireworksEffectTest` for the boss-defeat fireworks frame window (nothing before the first burst, ink while alive, hard stop at the declared duration, in-bounds clamping)
- `AppLogTest` for the runtime log kill-switch (silences every level, skips building a `d` message)
- `AircraftRemoteConfigTest` for the Remote Config update gate: token JSON parsing (including offset timestamps), dotted version comparison, the optional-update predicate, and the Crashlytics collection gate (remote values decide, every other source fails open)
- `RepoUpdateConfigTest` for the repo-JSON fallback: `app-update.json` field parsing (incl. the Firebase-canonical `AppIcon` key), version-URL selection, and the multi-source fetch (CDN + raw are always both fetched; the freshest `latest_version` wins, so a stale CDN cache cannot preempt the raw fallback)
- `DevelopSettingsViewModelTest`, `PrivacyPolicyViewModelTest`, `OnboardingViewModelTest`, `LaunchViewModelTest`, `GameViewModelTest`, `HistoryViewModelTest`, `SettingsViewModelTest` for ViewModel unit coverage
- `QRChineseRoundtripTest` for QR text round-tripping
- `PlayerGameDataTest` for timestamp-aware data-class behavior
- `StarFieldViewTest` for the animated onboarding/privacy background

`richtexteditor/src/test` includes focused unit tests for Markdown conversion, plain-text escaping, image tap URL round-tripping, and preview image format support. `supperbanner/src/test` covers banner auto-play interval clamping and the Robolectric-backed color palette and page transformers (`SupperBannerViewColorsTest`, `SupperBannerTransformerTest`, `@Config(sdk = [34])`).

`NFCTools/src/test` covers the reader without hardware: `TlvParserTest`, `PdolBuilderTest`, `Track2ParserTest`, `LuhnTest`, `EmvCardReaderTest` (success, PPSE fallback, profile retry, missing expiry, bad Luhn, tag lost, no payment app), `CardInfoTest`, `NfcCardViewModelTest` (retry after success, no-NFC state) and `NfcCardScreenTest` (masking, reveal, copy-all, fallback button), the tag suite `NdefRecordParserTest` (link/text/other records, control-character cleanup, truncation), `TagMessageTest`, `TagLanguagesTest`, `TagWritePolicyTest` (read-only before size, overwrite consent), `TagViewModelTest` (read/write modes, overwrite confirmation, result states) and `NfcTagScreenTest`, plus `AircraftThemeTest`.

`gomoku/src/test` splits into pure JVM suites and Robolectric suites. Pure JVM tests cover the board and evaluation (`BoardTest`: place/undo hash and neighbor state, pattern table, winning lines), rule profiles and forbidden moves (`RulesTest`: Free-style, Renju exact-five/overline/double-four/double-three and recursive false-three checks), the opening-book framework (`OpeningBookTest`), the search engine (`SearchTest`: center opening, take/block an immediate five, open four, shallow-search proof flag, difficulty/randomness settings and quiescence double-four resolution at depth 1), tactical move selection (`ModelMoveSelectorTest`), session behavior (`GomokuSessionTest`: win/forbidden-move loss, unlimited undo, pause/background clocks, 30-second slow-move levels, mean thinking time, resign, snapshot restore and corrupt-snapshot rejection), points (`PointsTest`: base values, fast bonus under a 10-second mean, undo penalty capped at 3, rounding, non-negative total), model prompt/coordinate parsing (`GomokuModelAdvisorTest`) and the on-device advisor (`OnDeviceGomokuAdvisorTest`: delegation, candidate prompt, sampling config, reply parsing/rejection and close). Robolectric suites are `GomokuStoreTest` (`@Config(sdk = [34], application = Application::class)`: defaults, corrupt settings fallback, 30-record trim, invalid-record filtering, local-model setting), `GomokuViewModelTest` (`@Config(sdk = [34], application = Application::class)`: setup persistence, stale AI result cancellation, Renju forbidden tap loss, background/pause exclusion, process-death restore, one-time resign record, disabled undo, model advisor selection/fallback/forced-block bypass, ranked candidate hand-off, exception and illegal-move fallback) and the Compose screen suites `GomokuScreenTest` / `GomokuHistoryScreenTest` (`@Config(sdk = [34], qualifiers = "w420dp-h2000dp")`, `@GraphicsMode(NATIVE)`; screen coverage includes keep-screen-on only while playing). `gomoku/src/androidTest` holds the connected smoke suite (`GomokuActivityTest`: setup → play, pause/resume, resign, history, leave confirmation) using the module's direct-start `ScreensTestSupport` and resetting `gomoku_prefs` in `@Before`; the CI `instrumented` job currently runs only the `:app` and `:developtools` connected suites, so run `:gomoku:connectedDebugAndroidTest` locally on a device/emulator.

`developtools/src/test` holds every tool screen suite, mirrored from the app: `DevelopSettingsActivityTest` (version-badge toggle, crash dialog, QR notification), `AndroidDevAssistantToolsActivityTest` (module grid, toggles, log switch, and app-browser navigation), `AppListActivityTest` (user/system/all filters, search, empty state, details intent, rememberSaveable persistence across recreation, and back navigation over Robolectric's PackageManager shadow), `ApiDebugToolActivityTest` / `ApiDebugToolViewModelTest` / `ApiDebugRepositoryTest` (validation gate, history load-back over a fake store), `QRCodeToolActivityTest`, `RichTextEditorActivityTest`, `RichTextMarkdownTest`, `ShowImageDetailsActivityTest` plus `ShowImageDetailsViewModelTest`, `ThemedMessageTest` (themed Snackbar assertions), `DeviceInfoActivityTest` (unavailable/estimate rendering, layout, and navigation) plus `DeviceInfoViewModelTest` (source-unavailable retention, CPU estimate labeling, sampling lifecycle), `FlashlightTorchHeroTest`, `FlashlightViewModelTest` (SOS timing, brightness mapping), `PdfViewModelTest`, `DominantPageIndexTest`, `DeviceResourceCalculatorsTest`, `ContactsRepositoryTest` / `ContactsValidationTest` / `ContactsViewModelTest`, `BankCardTest`, `IdCardParserTest` (GB 11643 checksum cross-checked against ISO 7064 over generated prefixes, date validity, portrait/emblem layout parsing), `CardScanViewModelTest` (bank locking, ID side auto-detection, the still capture/resume transitions, reset and type switching), `BankCardDetailsTest` / `BankCardSlotDecoderTest` (multi-frame voting for expiry, printed networks and issuing bank), `CaptureReadinessTest` / `CardMarksTest` / `StillCaptureGateTest` (still-readiness thresholds, UnionPay-logo / EMV-chip geometry and orientation, one capture in flight), `ImagePreprocessorTest` (rectification, contrast and the pure-Kotlin fallback), `CardAiReplyTest` (AI reply checksum gates, OCR corroboration, digit-free trace), `CardAiReaderTest` (card prompt/label mapping and delegation to the `:ondeviceai` engine), `LogSettingsTest` / `LogSet... [truncated]

`app/src/androidTest`, `gomoku/src/androidTest` and `developtools/src/androidTest` hold connected screen tests — one per page plus interaction flows — that run on a device/emulator (locally; CI currently runs the `:app` and `:developtools` suites in the `instrumented` job). `ScreensTestSupport` in each module launches the activity without `ActivityScenario` (which idles the main thread and blocks on continuously animating screens), tracks it through `ActivityLifecycleCallbacks`, and polls the live semantics tree; clicks go through `clickTag` / `clickText`, which retry against that tree for up to 10s so a software-rendered CI emulator's slow first Compose frame cannot make a click miss. `:app` covers the launch hub (including its settings action and START MISSION hand-off), combat (HUD, pause panel, resume teardown, canvas), settings (row navigation), about, history (back finishes the screen), language, about (version-badge developer-mode gate), privacy and onboarding gates (pager advance and skip); `:gomoku` covers setup → play, pause/resume, resign, history and leave confirmation; `:developtools` covers the developer hub (including row navigation to the PDF reader and API debugger, and back finishing the screen), API debugger (empty/invalid URL validation, clear, history hand-off), API history, app browser (search filtering to the empty state), assistant tools (module card hand-off), contacts, camera scan, card scan, QR tool, flashlight, PDF reader, rich text editor (example-JSON Snackbar), device info sections, both detail viewers (intent payload echo), and the on-device AI model screen now hosted by `:ondeviceai`. `:developtools`' androidTest set also holds the device-only checks for the on-device model and OpenCV (`GemmaCardReaderTest`, `OpenCvSupportTest`, `YuvFrameConverterTest`, `YoloV8DetectorTest`). The click-timing race behind that polling is diagrammed at [docs/connected-screen-test-click-timing.workflow.html](docs/connected-screen-test-click-timing.workflow.html) (source: `.workflow.json`).

## Game Assets

| Category | Count | Details |
|----------|-------|---------|
| Enemy sprites | 15 | `enemy_1.png` to `enemy_15.png` |
| Boss sprites | 7 | `boss_1.png` to `boss_7.png` |
| Missile sprites | 3 | `missile_1.png` to `missile_3.png` |
| Jet planes | 4 | `jet_plane_1.png` to `jet_plane_4.png` |
| Red envelopes | 2 | `red_box_1.png`, `red_box_2.png` |
| Medical kits | 2 | `red_heart_1.png`, `red_heart_2.png` |
| Shields | 3 | `shield_1.png`, `shield_2.png`, `shield_3.png` |
| Time freezes | 3 | `timer_1.png`, `timer_2.png`, `timer_3.png` |
| Rocket | 1 | `rocket.png` |
| Backgrounds | 5 | `background.jpg`, `background_1.jpg` to `background_4.jpg` |
| Audio | 6 | 2 BGM tracks + fire/hit/enemy-hit/game-over SFX |
| Promo videos | 2 | `promo/tutorial_guide.mp4` and `promo/victory_celebration.mp4` with `tutorial_poster.png` / `victory_poster.png` |
| Localization | 5 | English (`values/`), British English (`values-en-rGB/`), Simplified (`values-zh/`), Taiwan Traditional (`values-zh-rTW/`), Hong Kong Traditional (`values-zh-rHK/`) — all strings live in `:foundation` |

## Level Progression

| Level | Time Limit | Required Kills | Enemies/Row | Boss HP |
|-------|-----------|----------------|-------------|---------|
| 1 | 300s | 100 | 6 | 1,000 |
| 2 | 280s | 110 | 7 | 1,100 |
| 3 | 260s | 120 | 8 | 1,200 |
| 4 | 240s | 130 | 9 | 1,300 |
| 5 | 220s | 140 | 10 | 1,400 |
| 6 | 200s | 150 | 11 | 1,500 |
| 7 | 180s | 160 | 12 | 1,600 |
| 8 | 160s | 170 | 13 | 1,700 |
| 9 | 140s | 180 | 14 | 1,800 |
| 10 | 120s | 190 | 15 | 1,900 |

## Requirements

- **Version**: `1.8.2` (`versionCode` 49)
- **Android Studio**: Meerkat (`2024.3.1`) or later
- **Compile SDK**: `37.1`
- **Min SDK**: `33`
- **Target SDK**: `37`
- **Java**: `17`
- **Gradle Wrapper**: `9.9.3`
- **Android Gradle Plugin**: `9.5.3` (AGP built-in Kotlin; the Compose compiler plugin and the root `buildscript` `kotlin-gradle-plugin` pin both track the catalog `kotlin` ref `2.5.0`)
- **KSP**: `2.3.14`
- **Build scripts**: Kotlin DSL (`*.gradle.kts`)
- **Release minification**: R8 code shrinking + resource shrinking enabled (mapping files uploaded to Crashlytics automatically)
- **Dependency versions**: `gradle/libs.versions.toml` Gradle version catalog
- **Shared build setup**: `build-logic` included build (`aircraft.android.library` / `aircraft.android.compose` / `aircraft.android.application` convention plugins for SDK levels, Java 17, unit-test resources, Compose + BOM, and the log/string usage checks; see `docs/build-logic-extraction-plan.md`)

## Build

```bash
./gradlew assembleDebug          # Build debug APK
./gradlew assembleRelease        # Build release APK
./gradlew test                   # Run unit and Robolectric tests
./gradlew :app:connectedDebugAndroidTest          # Connected screen tests (device required)
./gradlew :developtools:connectedDebugAndroidTest # Tool-screen tests (device required)
./gradlew :gomoku:connectedDebugAndroidTest       # Gomoku screen tests (device required)
./gradlew lint                   # Run Android lint
./gradlew clean                  # Clean build outputs

# Gomoku module (:gomoku is a library consumed by :app, not an installable APK)
./gradlew :gomoku:assembleDebug                     # Build the Gomoku library
./gradlew :gomoku:assembleRelease                   # Build the Gomoku AAR (no maven-publish)
./gradlew :gomoku:testDebugUnitTest                 # Run all Gomoku JVM + Robolectric suites
./gradlew :gomoku:testDebugUnitTest --tests "com.young.gomoku.engine.SearchTest"
./gradlew :gomoku:testDebugUnitTest --tests "com.young.gomoku.ui.GomokuViewModelTest"
./gradlew :gomoku:lintDebug                         # Lint; depends on :foundation:checkFoundationStringUsage
./gradlew :gomoku:connectedDebugAndroidTest         # Connected smoke suite (device/emulator required)
```

`:gomoku` uses the `aircraft.android.library` + `aircraft.android.compose` conventions (compileSdk 37.1, minSdk 33, Java 17), depends on `:foundation` and `:ondeviceai`, and has no maven-publish; its `consumer-rules.pro` is intentionally empty. Run the full app with `./gradlew :app:assembleDebug` (or an Android Studio run configuration), since `:app` wires `implementation(project(":gomoku"))` and opens `GomokuActivity` from Settings. Unit tests include Android resources (`testOptions.unitTests.isIncludeAndroidResources = true`), and `--tests` must be scoped to `:gomoku:testDebugUnitTest`.

> A release build uploads `mapping.txt` to Crashlytics at the end of `assembleRelease`. Without access to `firebasecrashlyticssymbols.googleapis.com` the task times out and fails the build; skip it with `-x :app:uploadCrashlyticsMappingFileRelease` and upload the mapping later.

## R8

Release builds (`assembleRelease`) enable R8 minification + resource shrinking, with `mapping.txt` uploaded to Crashlytics (see Requirements):

- `app/proguard-rules.pro` — explicit `values()` / `valueOf()` keeps for the enums persisted by name (`GameMode`, `GameDifficulty`, `GameState`). Room (database / entities / DAO / migrations), manifest components (`MusicService`), Compose-instantiated views (`StarFieldView`), and the Kotlin singletons need no manual keeps — they are covered by Room's runtime consumer rules, AAPT2's manifest keeps, or direct references. Attributes for Crashlytics symbolication: `SourceFile,LineNumberTable` + `-renamesourcefileattribute` (the AGP default file already retains the needed annotation attributes). OkHttp/Firebase ship their own consumer rules (`-dontwarn` only here).
- `:developtools/consumer-rules.pro` — belt-and-braces, class-name-only keeps for the tool Activities, `FlashlightService`, the `DebugTools`/`DeveloperMode` gate, the `DevTools` bridge, and the `ApiHistoryStore` contract (all wired with direct references, no member keeps needed).
- `:ondeviceai/consumer-rules.pro` — keeps every `com.google.ai.edge.litertlm.ToolSet` implementation with `RuntimeVisibleAnnotations`, parameter annotations and `kotlin.Metadata`, plus the public skill API and the chat engine class. LiteRT-LM builds the tool schema by reflection from `@Tool` / `@ToolParam` and the Kotlin parameter names, so obfuscation would change — or erase — the schema the model is asked to fill. Release APK inspection should confirm both `QrCodeToolSet.generateQrCode` and `FlashlightToolSet.setFlashlight` and their annotations survive.
- `:supperbanner` / `:richtexteditor` / `:gomoku` consumer rules are intentionally empty (view-only or reflection-free APIs need no keeps).

## Setup

1. Clone the repository:
   ```bash
   git clone https://github.com/tobecrazy/Aircraft.git
   cd Aircraft
   ```
2. Open the project in Android Studio.
3. Sync Gradle and run on a device or emulator with Android 13 (API 33) or later.

## License

[![License: MITNC-1.1](https://img.shields.io/badge/License-MITNC--1.1-red.svg)](LICENSE)

This project is distributed under the custom [MITNC-1.1 license](LICENSE) ("MIT + No Capture License"). It is a source-available license, not an OSI-approved open-source license: it expressly reserves text- and data-mining rights and withholds the grant from "Excluded Parties" — entities whose AI models asymmetrically restrict lawful research or gate frontier capabilities behind exclusive access, as defined in Section 2 — while ordinary use, modification, and redistribution by independent third parties remain unaffected.

Third-party components retain their own license terms.
[Truncated: PARTIAL view — README.md: showing lines 1-526 of 526 (67308 bytes). 1 line exceeded 2000 characters and was truncated in place; offset/limit cannot recover the rest of that line — use Grep to find a specific section or read a narrower range. Do NOT answer from this page alone if the answer may be further in the file.]
[Truncated: PARTIAL view — README.md: showing lines 1-525 of 525 (67458 bytes). 1 line exceeded 2000 characters and was truncated in place; offset/limit cannot recover the rest of that line — use Grep to find a specific section or read a narrower range. Do NOT answer from this page alone if the answer may be further in the file.]
