# ChangeLogs

All notable changes to this project will be documented in this file.


## [1.8.3] - 2027-01-02

### Added
- Gomoku (human vs AI five-in-a-row) opened from Settings below Flashlight: Free-style and Renju rules, three difficulty levels, optional on-device model opponent, slow-move alert, undo toggle, points and local game history
- On-device AI move option for Gomoku when a local model is installed

### Changed
- Gomoku search, model move selection and history screen refinements
- Removed the Puzzle game mode
- License updated to MITNC-1.1 (source-available, not OSI-approved)
- Version bump `1.8.2` → `1.8.3` (`versionCode` 49 → 50)

### Fixed
- Card scan image preprocessing edge cases in gallery and still-capture paths

## [1.8.2] - 2027-01-01

### Added
- Lunar New Year, Dragon Boat Festival and Mid-Autumn Festival greetings on the game screen, shown for five seconds after the story guide

### Fixed
- Festival greetings remain in the startup flow when the story guide is interrupted or the pause overlay is used

### Changed
- Version bump `1.8.1` → `1.8.2` (`versionCode` 48 → 49)

## [1.8.1] - 2026-12-26

### Added
- On-device AI chat decodes QR codes from attached images locally and shows the decoded text in the attachment preview and chat bubble

### Changed
- A decoded QR payload is sent to the model as clearly delimited untrusted data; that turn carries no skills, tools or device-action fallbacks, so image content cannot trigger device actions
- Decoded QR text is saved with the session and replayed when the conversation context is rebuilt or the session is reopened
- QR decoding tries at most two image sizes and two binarizers, keeping non-QR attachments quick
- Version bump `1.8.0` → `1.8.1` (`versionCode` 47 → 48)

## [1.8.0] - 2026-12-24

### Added
- Gemma 4 12B vision build (`gemma-4-12B-it.litertlm`, `litert-community/gemma-4-12B-it-litert-lm`, 6.88 GB with its SHA-256 pinned) as the last entry of the `modelconfig.json` catalog, with a `gemma4-12b` note in all five locales
- The On-device AI model screen shows download progress in a model's row while an outdated build is being updated

### Changed
- Gemma 4 E4B and E2B are pinned to the updated `litert-community` builds (new size and SHA-256): an installed copy of the previous build is reported as outdated and offers `Update`, which downloads the new build and replaces the old file after it passes the LiteRT metadata and SHA-256 checks
- An interrupted download resumes only when it was started for the build the catalog pins now; bytes kept from an older build are dropped instead of being completed into a file that fails the checksum
- The free-space check before a download counts the bytes still to be fetched instead of subtracting the installed file, which is only deleted after the new build is verified
- An installed model is checked against the pinned SHA-256 on the first visit to the model screen, not only after returning to it
- Version bump `1.7.9` → `1.8.0` (`versionCode` 46 → 47)

## [1.7.8] - 2026-12-20

### Added
- On-device chat skills for QR generation and flashlight control, loaded from `assets/*SKILL.md` and available across installed chat models even when tool-call metadata is false
- Explicit QR and flashlight request fallbacks for models that answer without invoking their function tools

### Changed
- QR generation preserves the provided payload, including trailing spaces and line breaks; the skill asks for missing or ambiguous content and answers in the user's language
- Version bump `1.7.7` → `1.7.8` (`versionCode` 44 → 45)

## [1.7.7] - 2026-12-17

### Added
- First-run onboarding tutorial video (`assets/promo/tutorial_guide.mp4` with `tutorial_poster.png`) shown once when entering level 1 for the first time, with a skip button; the level countdown starts fresh after the video ends or is skipped
- `TutorialVideoOverlayTest` covers the first-run visibility rule and `MainActivityTest` covers skipping the tutorial and persisting the shown flag

### Changed
- `TutorialVideoOverlay` and `VictoryVideoOverlay` share one `FullscreenVideoOverlay` implementation (single player lifecycle, touch blocking, skip slot, and `coverVideoSize`)
- Poster images decode off the main thread through `produceState` + `Dispatchers.IO`; the skip button uses a 48dp minimum touch height
- `SettingsRepository` gains `tutorial_video_shown`; `GameCoreView.resumeGameAfterOverlay()` restarts the level countdown after the tutorial hold
- Version bump `1.7.6` → `1.7.7` (`versionCode` 43 → 44)

## [1.7.6] - 2026-12-16

### Added
- Fullscreen victory celebration video (`assets/promo/victory_celebration.mp4` with `victory_poster.png`) shown after clearing all 10 combat levels; playback cannot be skipped or exited, blocks HUD touches and back, pauses in the background, and opens the Hall of Heroes sheet when it ends
- `VictoryVideoOverlay` Compose overlay backed by Media3 ExoPlayer (`media3-exoplayer` 1.10.1) with a TextureView center-cropped to the 9:16 film and a synchronous poster shown until the first frame renders
- `VictoryVideoOverlayTest` covers the fullscreen cover-size calculation

### Changed
- `MainActivity` routes `onGameWon` through the victory video before `showHallOfHeroesBottomSheet`, keeping the window marked as dialog-owned during playback
- Version bump `1.7.5` → `1.7.6` (`versionCode` 42 → 43)


## [1.7.5] - 2026-12-13

### Added
- Live camera object detection now runs a 601-class YOLOv8n trained on Open Images V7 (`assets/object_detection/yolov8n-oiv7.onnx`, opset 17, 640 input), replacing the 80-class COCO model; everyday items such as tissue boxes, paper towels and boxes now have their own classes instead of falling back to unrelated ones
- Confidence slider (0.20-0.80, default 0.45) in the object mode panel, applied live through `setConfidenceThreshold` without reloading the model
- Localized detection labels: 85 common classes translated in all four locales (`camera_scan_label_*`), keyed by the model's English class name; the long tail keeps its English name
- Device tests `YuvFrameConverterTest` and `YoloV8DetectorTest` cover YUV/rotation/mirroring and the bundled model; `ObjectLabelsTest` guards the label table against the asset order

### Changed
- `CameraScanActivity` switches between QR and object mode over one CameraX preview; both streams are pinned to 4:3 and the overlay stage uses FIT_CENTER so normalized boxes line up
- Object mode exposes pause/resume, per-frame stats and a retry path; missing model or OpenCV degrades to a message card
- `CocoLabels`/`labels_coco.txt` replaced by `ObjectLabels`/`labels_oiv7.txt`; `MODEL_ASSET_VERSION` bumped so installed copies refresh
- Version bump `1.7.4` → `1.7.5` (`versionCode` 41 → 42)

## [1.7.4] - 2026-12-13

### Changed
- The on-device AI model entry moved from Developer Settings › Internal tools into Settings › Support & Tools, directly below the QR Code Tool (`SettingsDestination.ON_DEVICE_AI_MODEL`); the developer row, its four `develop_settings_ai_model_*` strings and its Robolectric test are gone
- `OnDeviceAiSettingsActivity` and `OnDeviceAiChatActivity` no longer check the developer unlock: `OnDeviceAiGate` is deleted, so the model screen and the local chat open in release builds with developer options off
- Tests: `SettingsActivityTest` asserts the new row starts the model screen, and `SettingsAndAboutScreensTest` gained the connected row-to-screen check
- Version bump `1.7.3` → `1.7.4` (`versionCode` 40 → 41)


## [1.7.3] - 2026-12-12

### Added
- Qwen3.5-2B vision build (`Qwen3.5-2B-VL_int8.litertlm`, `litert-community/Qwen3.5-2B`) in the `modelconfig.json` catalog, downloadable from hf-mirror with its size and SHA-256 pinned, and a `qwen3.5-vl` note in all four locales

### Changed
- Version bump `1.7.2` → `1.7.3` (`versionCode` 39 → 40)
- Docs: README `## Download` names `V1.7.3`; `class_diagram.svg` and `project_diagram.svg` gained a 2026-12-12 sync band covering 1.7.0–1.7.3 (chat skills, NFC tag read/write, ID-card preprocessing, Qwen model) and the ViewModel counts are now 27 (`:app` 9 / `:developtools` 14 / `:ondeviceai` 2 / `:NFCTools` 2)


## [1.7.2] - 2026-12-11

### Added
- NFC tag read/write screen (`NfcTagActivity`, `:NFCTools`): reader mode parses NDEF records into link and text payloads (`NdefRecordParser`), shows any other record as type plus size, and opens `http`/`https` links only; write mode composes one link or text record in the app's language, formats a blank tag in one step, and verifies an already formatted tag by reading the bytes back (`TagWriter`). `TagWritePolicy` reports a read-only tag before its size and asks before replacing an existing message. The screen keeps the display on and is opened from Developer Settings › Internal tools, below the NFC bank-card row
- `IdCardPreprocessor`: the portrait side is destriped (light blue guilloche pattern and lighting flattened, black glyphs kept) before Chinese OCR, with a pure-Kotlin fallback; OCR runs on the destriped card, the raw one and a binary copy, and a number that fails the checksum is re-read from its printed number band instead of rotating the whole card
- Low-contrast card-detection profile for pale ID cards, so live detection does not pay for the bank-card scene in ID mode
- Tests: `NdefRecordParserTest`, `TagMessageTest`, `TagLanguagesTest`, `TagWritePolicyTest`, `TagViewModelTest`, `NfcTagScreenTest`, `AircraftThemeTest`, `IdCardPreprocessorTest`, plus card-scan expiry, gallery and still-capture cases
- Docs: `docs/nfc-tag-ndef.workflow.*` (NDEF read/write flow)

### Changed
- Bank-card expiry parsing also accepts the mainland `YYYY/MM` form (`有效期 2024/12`) alongside `MM/YY` and `MM/YYYY`
- ID-card stills are rectified to ID-1 at 300 dpi (`1011 x 638`), bank marks are skipped in ID mode, and one full-card pass now reads the name and address instead of rotating the card first
- Accessibility: 48dp touch targets and content descriptions across the gate, onboarding, dialog and tool screens
- Version bump `1.7.1` → `1.7.2` (`versionCode` 38 → 39)

### Fixed
- Gallery picking no longer races the camera: the preview (and its camera) is disposed before the picker opens, so CameraX cannot rebind the camera while the picked image is decoded

## [1.7.1] - 2026-12-07

### Added
- `:NFCTools` module: an NFC bank-card reader for PAN and expiry using Reader Mode and read-only EMV (SELECT PPSE → AID by priority → GPO → READ RECORD over AFL, with CN/HK/TW/MO PDOL profile fallback), masked/reveal display, a sensitive clipboard that clears after 60 seconds, and a camera-scan fallback. Self-contained, consumed by `:developtools` from Developer Settings › Internal tools
- The chat screen's QR bubble opens the full image viewer through `OnDeviceAiHost`

### Changed
- LiteRT-LM `0.20.0` → `0.20.1`
- Version bump `1.7.0` → `1.7.1` (`versionCode` 37 → 38)

## [1.7.0] - 2026-12-06

### Added
- Release APK for `V1.7.0` built (`versionCode` 37); `app-update.json` regenerated with `latest_version` `1.7.0`
- Chat skills with real tool calling (`ondeviceai/src/main/java/com/young/ondeviceai/skill/`): a `ChatSkill` pairs an `assets/*SKILL.md` (frontmatter parsed by `SkillMarkdown`, body injected after the user's system prompt) with a LiteRT-LM `ToolSet`; `SkillRegistry` lists the built-ins and the chat screen renders one chip per skill. `QrCodeSkill` ships `generateQrCode(content)` (ZXing, ECC-M, 512 px, 900 UTF-8 bytes) that returns `success` / `error: …` and hands the exact payload to `SkillEventSink`, so the bubble renders the code from text instead of holding a Bitmap
- Chat model selection independent of the scanner: `AiPrefs.KEY_CHAT_AI_MODEL`, `AiModelStore.chatModels()` / `setChatModel()` / `chatModelName()`, and a dropdown in the chat screen (shown once two chat-capable files exist), so a text-only tool model and a vision model can coexist
- `ChatToolset` plus `ConversationConfig(tools = …, automaticToolCalling = …)` in the LiteRT-LM engine, with redacted per-message tracing (role, part types, text length, tool names only)
- Bank-card bench harness: `ScanMetrics` (Wilson interval, character error rate, pass/latency summary), `BenchStore` (no-backup folder, `truth.tsv`, seven-day purge, report without card numbers) and the device-run `BankCardBenchTest`
- Tests: `SkillMarkdownTest`, `QrCodeGeneratorTest`, `QrCodeToolSetTest` (androidTest), chat ViewModel cases for enabling skills, fallback matching, QR persistence, model switching, and a jump-to-latest scroll regression

### Changed
- The card-AI prompt is now compiled from the project's card-OCR skill into one short contract (transcribe only, never infer or repair, one JSON object); a reply that marks digits `unreadable` is never verified and becomes a review partial instead
- Model metadata is no longer a gate for skills: Gemma 4 E2B reports `supportsFunctionCalling() == false` and still calls the QR tool on device, so `ChatSkill.isSupported` defaults to true and the explicit-request fallback covers a model that answers in prose
- Chat scrolling: the jump-to-latest button, new turns and streamed deltas now scroll to the **end** of the last bubble instead of its top, following stops only when the user drags up, and the list reserves bottom room so the button never covers text
- `ChatMessageRecord` keeps a QR payload (`qr` key, optional; older sessions read back null) so history rebuilds the code
- `AiModelStore` separates chat-usable models (text-only allowed) from the scanner's vision-only list
- `:ondeviceai/consumer-rules.pro` keeps every `ToolSet` implementation with its annotations and Kotlin metadata: R8 was renaming `QrCodeToolSet.generateQrCode`, which would have changed or erased the tool schema the model is asked to fill in release builds
- Version bump `1.6.3` → `1.7.0` (`versionCode` 36 → 37)
- Docs: README feature bullets and module map; new design notes `docs/bank-card-recognition-improvement-plan.md` and `docs/ondevice-ai-skill-toolcall-design.md`

## [1.6.3] - 2026-12-05

### Added
- Release APK for `V1.6.3` built (`versionCode` 36); `app-update.json` regenerated with `latest_version` `1.6.3`
- `assets/modelconfig.json` + `data/CardAiModelCatalog.kt`: the downloadable model list moves out of code into a shipped config — Gemma 4 E4B/E2B, LFM3-VL-2B and MiniCPM-V 4, each with file name, repo, published size, an optional pinned SHA-256 and a translation note key. Parsing is fail-open: a malformed entry is skipped, an unreadable asset leaves an empty catalog, and neither stops the scanner from starting
- `ModelChecksum` + `ModelChecksumState`: streaming SHA-256 (1 MiB buffer, cancellation-aware) with `VERIFIED` / `OUTDATED` / `UNKNOWN` / `NOT_APPLICABLE` states; a digest is cached in `AiPrefs` per file version (`path:size:modified`) so each file is hashed once
- On-device AI model screen: a per-model checksum line (checking / verified / differs from the published build), an `Update` action for an installed file that is an older build, an alert raised after verification, and a MiniCPM-V 4 note
- Downloads and imports check the finished file against the pinned SHA-256 and discard it with `CHECKSUM_MISMATCH` when it differs
- Tests: `CardAiModelCatalogTest` (8 cases — shipped order, every entry pins a hash, a malformed hash drops only the check, packaged asset parity, skipped and duplicate entries, broken config, note-key mapping) plus new model-store, view-model and screen cases covering verification and update

### Changed
- Model discovery and ordering follow the catalog; the hardcoded `SUPPORTED_CARD_AI_MODELS` table in `ModelDownloader` is gone, so adding a model is a config edit
- Verification runs in the background after the list renders, and one job guards the screen so a resume does not re-hash every file
- New checksum strings and the MiniCPM-V 4 note ship in all four locales
- On-device AI screens adopt the module theme properly: a typography scale so Material components stop falling back to the platform font, `inverseSurface` Snackbars, 28dp dialogs, always-dark system bars (`SystemBarStyle.dark`), `PrimaryTabRow`, a 48dp touch target on the jump-to-latest FAB, `heightIn` headers and buttons so large font scales do not clip, `outlineVariant` dividers, and a single dismiss affordance in the chat history panel
- Version bump `1.6.2` → `1.6.3` (`versionCode` 35 → 36)
- Docs: README version references and a local on-device AI chat feature bullet

## [1.6.0] - 2026-11-16

### Added
- Release APK for `V1.6.0` built (`versionCode` 32); `app-update.json` regenerated with `latest_version` `1.6.0`
- Card scanner (`CardScanActivity` / `CardScanViewModel`) replacing the bank-card-only screen: bank cards plus mainland ID cards, with a single ID mode that auto-detects the side from the frame content — a checksum-valid number means the portrait side, printed emblem markers (`签发机关` / `有效期限` / `中华人民共和国` / `居民身份证`) mean the national-emblem side — and renders name/gender/ethnicity/birth/address/ID number or issuer/validity accordingly
- `data/CardScan.kt`: position-aware ID card parsers (`parseIdCardPortrait`, `parseIdCardEmblem`), GB 11643 checksum with embedded-date validation, `birthDateFromIdNumber`, `genderFromIdNumber`, plus the `CardType` / `ScanHint` / `OcrLine` / `IdCardPortrait` / `IdCardEmblem` models
- `utils/ImageQuality.kt`: advisory blur/dark/bright/glare hints computed on a downscaled grayscale frame; hints never block recognition
- Bundled Chinese ML Kit recognizer (`com.google.mlkit:text-recognition-chinese`) for ID cards; bank cards keep the Latin model
- Tests: `IdCardParserTest` (13 cases — checksum cross-checked against ISO 7064 over 5,000 generated prefixes, malformed input, impossible dates, portrait/emblem layout, validity parsing) and `CardScanViewModelTest` (8 cases — bank locking, ID side auto-detection, bad-checksum rejection, reset and type switching)

### Changed
- Live scanning crops every CameraX frame to a centered card-aspect ROI, throttles to ~5 fps, runs one recognition at a time (frames arriving mid-recognition are dropped), and confirms bank numbers and ID sides across three frames before locking
- `BankCardScanActivity` → `CardScanActivity`, `BankCardScanViewModel` → `CardScanViewModel`; the Developer Settings entry, manifest label, connected screen test, and string keys follow the rename
- ID card UI no longer offers front/back choices: the mode selector is Bank card / ID card, and the per-side hint strings collapse into one hint per locale
- ID card models are named by side (`IdCardPortrait` / `IdCardEmblem`) instead of front/back, avoiding the 正面/反面 ambiguity in the parsers
- Docs: README gains the scanner in the summary, features, debug flow, `:developtools` `data/` and `utils/` lists, and the unit/connected test coverage
- Toolchain: KSP `2.3.12` → `2.3.14`, `google-services` `4.5.0` → `4.6.0`, `firebase-bom` `35.1.0` → `35.2.0`, Robolectric `4.17` → `4.18`; AGP `9.5.1`, Kotlin `2.4.21`, Compose BOM `2026.09.00`, CameraX `1.6.2`, Room `2.8.5`, and the Gradle wrapper `9.8.2` are already the newest stable available here
- Version bump `1.5.9` → `1.6.0` (`versionCode` 31 → 32), rolling the patch segment into the minor digit per the release scheme

## [1.5.8] - 2026-10-31

### Added
- Release APK for `V1.5.8` built (`versionCode` 30); `app-update.json` regenerated with `latest_version` `1.5.8`
- `selectFreshestRepoUpdateConfig` — internal pure comparator picking the repo-JSON copy with the highest parsable `latest_version`, so a stale CDN cache cannot preempt a fresher copy from the fallback URL
- Tests: seven new `RepoUpdateConfigTest` cases — freshest-version selection in both fetch orders, unparsable/blank versions losing against parsable ones, empty source lists, and four injected-fetcher cases replaying the stale-CDN-preempts-raw scenario (both URLs attempted, reverse ordering, CDN failure, total failure)

### Changed
- Repo `app-update.json` fetch no longer short-circuits on the first successful response: a stale jsDelivr `@main` cache (valid JSON carrying an older `latest_version`) blocked the raw.githubusercontent fallback and suppressed the 1.5.6→1.5.7 update prompt; both CDN and raw sources are now always fetched and the freshest copy wins
- Version bump `1.5.7` → `1.5.8` (`versionCode` 29 → 30)
- Docs: `AGENTS.md`, `CLAUDE.md`, and the README update chain describe the both-sources/freshest-wins fetch (plus the `purge.jsdelivr.net` manual cache-clear endpoint), and the README Project Structure gains the missing `utils/CrashReporter.kt` row and a `RepoUpdateConfigTest` test suite entry
- Forced-update floor stays at `1.5.6`; the Firebase console `minimum_version`/`latest_version` parameters remain the responsibility of each release

## [1.5.7] - 2026-10-30

### Added
- Release APK for `V1.5.7` built (`versionCode` 29); `app-update.json` regenerated with `latest_version` `1.5.7`
- `crashlyticsCollectionEnabled(valueSource, tokenConfig)` — an internal pure decision function so the Crashlytics gating policy is covered by unit tests instead of only by the Firebase call site

### Changed
- Crashlytics collection is now fail-open: only a fetched `VALUE_SOURCE_REMOTE` token config is trusted to disable it, while bundled defaults, unknown sources, and unparsable remote JSON keep collection on — an offline cold start or a console-side typo can no longer silently swallow crash reports
- Parked reports are flushed: `updateCrashlyticsCollection()` remembers the previous flag and calls `sendUnsentReports()` when collection flips back on, so a crash captured inside a disabled window still reaches Firebase
- Tests: three `AircraftRemoteConfigTest` cases cover the fail-open sources and the remote enable/disable paths
- Docs: `AGENTS.md` and `CLAUDE.md` restate the remote-gating rule as fail-open with the `sendUnsentReports()` flush, and `AGENTS.md` picks up the `build-logic` source location, the `bundleRelease` / `generateRepoUpdateConfig` / `clean` commands, the `ConfigureCompose` note, and the additional test constraints
- Forced-update floor stays at `1.5.6`: `app-update.json` `minimum_version` and the `generateRepoUpdateConfig` default are unchanged, because this patch only affects crash reporting
- Version bump `1.5.6` → `1.5.7` (`versionCode` 28 → 29)

## [1.5.6] - 2026-10-27

### Added
- Release APK for `V1.5.6` built (`versionCode` 28); `app-update.json` regenerated with `latest_version` `1.5.6`

### Changed
- Welcome dialog text is now localized: the `{{welcome_message}}` placeholder (Firebase Remote Config `welcome_message` parameter default and the generated `app-update.json` `welcomeMessage`) resolves to the new `welcome_message` string resource in all four locales, so the remote config no longer needs per-language text
- Placeholder resolution hardened: `resolveWelcomeMessage` now matches the `{{welcome_message}}` placeholder case-insensitively, strips invisible characters (non-breaking/zero-width space, byte-order mark) that defeat exact matching, and substitutes the placeholder when it is embedded inside longer remote text; devices on `V1.5.5` and earlier still show the raw placeholder until this build ships
- Forced-update floor raised to `1.5.6`: `app-update.json` `minimum_version` and the `generateRepoUpdateConfig` default both move up from `1.5.0`
- `generateRepoUpdateConfig` `appIcon` default `2` → `1` (bundled default variant); the regenerated `app-update.json` now emits `app_icon` `1`

## [1.5.5] - 2026-10-21

### Added
- Release APK for `V1.5.5` built (`versionCode` 27); `app-update.json` regenerated with `latest_version` `1.5.5`

### Changed
- Toolchain: Gradle wrapper `9.8.0` → `9.8.2`, KSP `2.3.11` → `2.3.12`, `firebase-bom` `35.0.0` → `35.0.2`; the root `buildscript` `kotlin-gradle-plugin` pin now matches the catalog `kotlin` ref (`2.4.20` → `2.4.21`)
- `minSdk` raised `31` → `33` for all four modules
- Forced-update floor raised to `1.5.0`: `app-update.json` `minimum_version` and the `generateRepoUpdateConfig` default both move up from `1.4.1`
- Documentation corrected against the code:
  - README — six themes (including Dynamic), History screen background, `connectedAndroidTest` is scaffold-only, `V1.5.4` tag note, toolchain versions
  - DOCUMENT — current toolchain table, Room v2033 with six explicit migrations and no destructive fallback, boss-gated level completion, `replaceForPlayer` saves, `gameCommands` enqueue for `advanceToNextLevel()`, four locales, `FIRE_INTERVAL` 4
  - CLAUDE — `FlashlightService` lives in `:developtools`, `drawHeader` delegation, `MainActivity` line refs, `build-logic` test options, `:supperbanner` type count, `aircraft-arch.json` source name
  - AGENTS — rewritten in English with a docs map, global structure, and the full command set
- Version bump `1.5.4` → `1.5.5` (`versionCode` 26 → 27)

## [1.5.4] - 2026-10-20

### Added
- Release APK for `V1.5.4` built; `app-update.json` regenerated with `latest_version` `1.5.4`

### Changed
- `class_diagram.svg` and `project_diagram.svg` refreshed against the 1.5.3 codebase:
  - `class_diagram.svg` — header now lists all four modules plus `build-logic`; `AppDatabase` shows v2033 with the six explicit migrations and both DAOs; `SettingsRepository` shows its 12 keys; the scattered tool Activities are relabelled with their real `:developtools` package; a dashed "2026-10-20 SYNC BAND" was appended for the `:developtools` module and the v1.5.x `:app` additions (`DevTools` bridge, debug gate, `ApiHistoryStore` contract, `BaseAircraftActivity`, `MandatoryUpdateActivity`, `DataPrivacyActivity`, `RepoUpdateConfig`)
  - `project_diagram.svg` — module header updated; the ViewModel layer now reports 21 ViewModels (`:app` 9 + `:developtools` 12) and 5 UiState files; the data layer reports Room v2033 with the `api_request_history` table; the service/common/utility panels carry the `:developtools` and `RepoUpdateConfig` / `AppLog` / `GameInterruptionShield` entries; a full-width `:developtools MODULE` band was appended
- README "Package Overview", "Key Relationships", and "Project Structure" refreshed to the current tree: the `:developtools` `data/`, `utils/`, `ui/`, and `viewmodel/` file lists are corrected (the non-existent `DeviceContact` is gone; `ChinaPhoneNumber`, `EmailAddress`, `DataUriUtils`, `FilePickerHelper`, and `FormFactorPreviews` are listed), the ViewModel counts are split per module, `DataPrivacyActivity` / `GameInterruptionShield` / `RepoUpdateConfig` are added to the package table, the module tree now shows `app-update.json` and `docs/`, and the Kotlin version note reflects the catalog ref `2.4.21` alongside the root `buildscript` pin `2.4.20`
- The trailing "Architecture Diagrams" section of this file was rewritten from the v1.2.8 structure to the current 1.5.3 structure (four modules, `:developtools` layers, Room v2033, 21 ViewModels)
- Version bump `1.5.3` → `1.5.4` (`versionCode` 25 → 26)

## [1.5.3] - 2026-10-19

### Added
- Release APK for `V1.5.3` published; `app-update.json` regenerated with `latest_version` `1.5.3`

### Changed
- R8 configuration refined per the R8 config analyzer report (scores for the previous build: optimization 97.4% / shrinking 97.7% / obfuscation 97.6% of the live codebase available to R8):
  - `:app` — removed the full-member keeps for `AppDatabase` / `PlayerGameData` / `PlayerGameDataDao` (Room's runtime consumer rules and direct generated-code references cover them), the `-keepclassmembers AppDatabase$Companion { ** MIGRATION_*; }` rule (matched nothing in the analyzed build; migrations are registered as direct references in `DatabaseProvider`), the `MusicService` / `MusicService$MusicBinder` member keeps (manifest components are auto-kept by AAPT2 and the binder uses direct references), and the `StarFieldView` keep (instantiated only from Compose code, never XML); narrowed the three persisted enums (`GameMode` / `GameDifficulty` / `GameState`) from `{ *; }` to explicit `values()` / `valueOf()` lines so constant names and members can now be optimized; removed the `DatabaseProvider` / `GameStateManager` `INSTANCE` keeps (static-final fields with no reflection); dropped the redundant `-keepattributes *Annotation*` line (the AGP default `-keepattributes` list already retains `AnnotationDefault` and every runtime-visible annotation type)
  - `:developtools` — narrowed the consumer keeps from full-member `{ *; }` to class-name-only: the 15 tool Activities + `FlashlightService` + hook classes had ~595 members reachable only via direct references, and the `DevTools` / `DebugTools` / `DeveloperMode` / `ApiHistoryStore` hook boundary is name-only (wired with direct references, no reflection)
  - Library-bundled subsumption duplicates reported by the analyzer (AGP-default vs play-services `Parcelable.CREATOR` rules, `@Keep` class-name vs class+members pairs, Compose `throw*Exception` trios, kotlinx-serialization `INSTANCE` pair, datastore `NativeSharedCounter` vs the AGP native-methods rule) cannot be edited from project files and are left to the libraries
- Version bump `1.5.2` → `1.5.3` (`versionCode` 24 → 25)

## [1.5.2] - 2026-10-18

### Added
- Sealed `PuzzleImageLoadState` (Loading / Ready / Failed with user-safe `NETWORK` / `FEED_EMPTY` / `DOWNLOAD_FAILED` categories) replacing the parallel image-state maps in `PuzzleImageViewModel`; raw exception details stay in `AppLog`, and the API is now `loadLevel` / `retryLevel` / `refreshLevel` with one in-flight request per level plus generation-guarded suppression so a superseded (cancellation-resistant, blocking-OkHttp) request can never overwrite the active state
- Download hardening for the Bing feed images: writes go to a temporary file in `cacheDir` first, responses are validated by content type or JPEG/PNG/WebP/GIF magic bytes, a 4 MB ceiling is enforced both on `Content-Length` and while streaming, and only a complete image is atomically renamed into the level cache file (temp file deleted on failure); thumbnail-first candidate order and regex feed parsing are unchanged
- Non-blocking stale-image notice: a failed image refresh keeps the valid cached image playable (`Ready`, from-cache) and raises a dismissible banner with a secondary "Refresh image" action; a failed initial load shows one retry path and the round timer never starts before the image is ready
- Puzzle session API in `PuzzleActivity`: `PuzzleSessionState` (level, cumulative score, moves, elapsed time, scans, retries, placed count, board reset token, round result) driven by `PuzzleSessionEvent`s through a pure `reducePuzzleSession` reducer with a custom `rememberSaveable` saver covering rotation/fold/process recreation for the whole session
- Deterministic single overlay host: `puzzleOverlayFor` yields exactly one of SCAN > RESULT > TIMEOUT > GUIDE (checked by tests), the scan modal shows a visible countdown plus an accessible close action (closing early does not refund the scan), and the round timer exposes its remaining duration to assistive technology
- Action-row hierarchy: scan intel is the primary filled button showing remaining scans; undo and save/export became compact circular icon buttons (`ic_puzzle_undo`, `ic_puzzle_save`) labeled in all four locales, keeping compact/Chinese-locale widths comfortable
- Tests: `PuzzleSessionReducerTest` (15 cases: once-per-round scoring including the cumulative-score fix, retry penalty, scan consumption, continue reset, next-playable-level save target, save-and-reopen rescoring regression, score formula values, overlay exclusivity), `PuzzleImageViewModelTest` (12 Robolectric cases: cache-first without network, failed refresh retains cache, stale/successful refresh, invalid-response and oversized rejection with temp cleanup, magic-bytes fallback, failure-category mapping, superseded-request suppression, level clamping), and two `GameViewModelTest` cases for `savePuzzleData`

### Changed
- A cleared non-final puzzle level can no longer be re-scored: progress now persists the **next playable level** (`level + 1`) together with the accumulated score, and the result-dialog save uses the same target; the final win keeps level 10 and the existing result extras
- `PuzzleBoard` reports a single event stream (`PieceDropped` / `PlacedCountChanged` / `Solved` / `UndoAvailabilityChanged`) instead of callback fan-out; the board knows nothing about scoring, dialogs, or persistence; `calculatePuzzleRoundResult` and the board Saver contract are unchanged
- `GameViewModel.savePuzzleData(puzzleProgressLevel, puzzleScore, combatLevel, ...)` centralizes the three duplicated puzzle save call sites; `finish()` still happens only after the suspend save
- Fixed a duplicate move count in round scoring (the final drop was counted twice via `moves + 1` in the old onSolved path) — the score formula itself is unchanged
- Version bump `1.5.1` → `1.5.2` (`versionCode` 23 → 24); `app-update.json` regenerated with `latest_version` `1.5.2`

## [1.5.1] - 2026-10-17

### Added
- Device info screen reliability and accuracy hardening: periodic sampling moved off the main thread into a ViewModel coroutine loop on `Dispatchers.IO` (periodic dynamic reads, rate-snapshot re-anchoring at start-up, and the one-time static `/proc/cpuinfo` read are all off the main thread), started and stopped with screen visibility, guarded by a mutex against overlapping passes, with unsupported readings keeping the last valid value instead of fabricated zeros
- CPU semantics: the frequency-based fallback is labeled with a `~` estimate plus an explicit "Estimated" chip (frequency is not measured utilization), per-core utilization that cannot be read renders as `N/A`, and unchanged `/proc/stat` intervals are reported as unavailable until a real measurement exists (a null calculation retains the previous valid reading)
- Memory/disk scope labels ("Device-wide" / "Internal storage") clarifying what each percentage measures, plus a new `DeviceInfoViewModelTest` (source-unavailable retention, CPU fallback estimate/availability semantics, sampling lifecycle transitions) and extended `DeviceInfoActivityTest` rendering/list tests; new device-info strings synchronized across all four locales

### Changed
- Dismissing a game dialog (game over / level complete) no longer auto-resumes a paused game: cleanup only clears the dialog state, so a pause engaged by any occlusion (e.g. the notification shade over the dialog) always requires a manual tap to continue, covered by a new `MainActivityTest` regression
- Version bump `1.5.0` → `1.5.1` (`versionCode` 22 → 23); `app-update.json` regenerated with `latest_version` `1.5.1`

## [1.5.0] - 2026-10-17

### Added
- Full-screen `AppListActivity` installed-app browser in `:developtools` for the Android Dev Assistant App Browser module: standard `BaseAircraftActivity` lifecycle (`initializeViewModel`/`initializeUI`) with the `DeveloperMode` gate, `Theme.Aircraft.Common` from the manifest plus `AircraftTheme` for Compose, edge-to-edge layout with a header back icon (plus normal system back), and 16dp horizontal content padding for the search field, filter chips, and list rows
- `AppListBody` reusable list UI (search field, user/system/all filter chips, loading/unavailable/empty states, lazy per-row icons, row-tap launch + system app-details action); `AppListDialog` keeps the shared data/query/filter helpers without dialog-only chrome, and the app-level `<queries>` declaration stays the single source for launcher-app visibility

### Changed
- The App Browser module navigates to `AppListActivity` instead of opening a modal dialog (`AndroidDevAssistantToolsActivityTest` asserts the navigation); search text and selected filter survive Activity recreation via `rememberSaveable`, covered by `AppListActivityTest` (filters, search, empty state, details intent, recreation persistence, back navigation over Robolectric's PackageManager shadow)
- Version bump `1.4.9` → `1.5.0` (`versionCode` 21 → 22); `app-update.json` regenerated with `latest_version` `1.5.0`

## [1.4.9] - 2026-10-17

### Added
- About-Aircraft manual "check for updates" card: walks the same Firebase/Repo update chain as the automatic checks and shares the `UpdateDialogs` prompts (update-available, already-latest) plus the `RepoUpdateConfig` jsDelivr fallback JSON (fetched at startup and via the manual check); `AboutUpdateCheckTest` and expanded About tests cover the flow
- Release signing loaded from untracked `keystore.properties` (guarded by file existence) and project-specific ProGuard rules (Room entities/DAO/migrations, services, enums, Kotlin singletons, OkHttp/Firebase `-dontwarn`, `SourceFile`/`LineNumberTable` for Crashlytics); CI switched to `assembleDebug lintDebug` so runners without the keystore still build

### Changed
- Dialog/badge polish: new badge and stat-card drawables with `DialogTone`-aware styling across game dialogs, bottom sheets, and the hall-of-heroes UI
- `MainActivity` auto-saves progress on exit (guarded by `shouldAutoSaveOnExit`/`isExitInProgress`) and passes a `levelOverride` into `saveGameData`; `LaunchActivity` offers saved games via `shouldOfferSavedGame`
- `HistoryActivity` redesigned edge-to-edge with a refreshed hierarchy (summary card, chips, empty state, top-record badge) and a simplified adapter API; `AboutMeActivity`/`AboutAircraftActivity` rewritten as responsive Compose scaffolds with hero cards, chips, and repo-opening buttons
- Version bump `1.4.8` → `1.4.9` (`versionCode` 20 → 21); `app-update.json` regenerated with `latest_version` `1.4.9`

## [1.4.8] - 2026-10-16

### Added
- `LogCheckTest` (9 cases) covering the extracted `findDirectLogUsages` matching core behind `checkAppLogUsage` / `checkDevLogUsage`; runs as `:convention:test` in the `build-logic` build
- `GameInterruptionShield` combat DND shield: suppresses system notification heads-up via `INTERRUPTION_FILTER_NONE` while a dogfight runs and restores the previous filter on exit; declares `ACCESS_NOTIFICATION_POLICY`, no-ops without the user grant, preserves a user-changed filter, and recovers a leaked filter after process death via `restoreAfterProcessDeath`
- `GameInterruptionShieldTest` covering the restore-only-while-shield-active predicate

### Changed
- `MainActivity` auto-pauses combat on any occlusion (`onPause`, focus loss from the notification shade or system dialogs) and requires a manual tap to resume; the DND shield engages on `onResume` with an `onStop` safety net so DND state never leaks
- `AircraftApplication` suppresses all in-app dialogs (forced/optional update, welcome) while `MainActivity` is in the foreground; they re-trigger on the next `onActivityResumed` after combat
- Version bump `1.4.7` → `1.4.8` (`versionCode` 19 → 20); `app-update.json` regenerated with `latest_version` `1.4.8`

## [1.4.7] - 2026-10-11

### Added
- `build-logic` included build (`build-logic/convention`, plugin IDs `aircraft.android.library` / `aircraft.android.compose` / `aircraft.android.application`) centralizing the shared compile setup: `compile-sdk`/`min-sdk`/`target-sdk` read from `gradle/libs.versions.toml`, Java 17, `unitTests.isIncludeAndroidResources`, and the Compose switch plus BOM platform (see `docs/build-logic-extraction-plan.md`)
- Shared typed `LogCheckTask` behind `registerLogCheck`, backing both `checkAppLogUsage` and `checkDevLogUsage` with the same `lint*` wiring; the task is configuration-cache compatible (inputs snapshotted at configuration time, no `Task.project` at execution)
- Single `kotlin = "2.4.20"` version ref shared by the `kotlin-compose` plugin alias and the root `kotlin-gradle-plugin` buildscript pin (previously `2.4.20` vs `2.4.10`; conflict resolution already picked `2.4.20`, so behavior is unchanged)

### Changed
- All four module build scripts slimmed to plugin IDs + `namespace` + their own dependencies; the Compose `alias` / `buildFeatures.compose` / BOM platform lines removed from `:app` / `:developtools` (now provided by convention). Signing, R8, `buildToolsVersion`, `supperbanner` publishing, `generateRepoUpdateConfig`, and both log-check wirings are untouched
- Version bump `1.4.6` → `1.4.7` (`versionCode` 18 → 19); `app-update.json` regenerated with `latest_version` `1.4.7`

## [1.4.6] - 2026-10-11

### Added
- `app-update.json` now carries `app_icon`, `welcomeMessage`, and `showWelcome` alongside the version fields; `:app:generateRepoUpdateConfig` emits them (defaults `3` / bundled Chinese welcome text / `true`, overridable per release with `-PappIcon=`, `-PwelcomeMessage=`, `-PshowWelcome=`) so release builds no longer wipe the hand-added keys
- Repo-JSON fallback for launcher icon and welcome dialog: `RepoUpdateConfigStore.getAppIconVariant()`/`getWelcomeMessage()` mirror the Firebase validation and gating (`parseAppIconVariant` 1..5, `showWelcome` && non-blank message), and `AircraftApplication` reads the icon and welcome through them; the parser accepts both `app_icon` and the Firebase-canonical `AppIcon` key

### Changed
- Version bump `1.4.5` → `1.4.6` (`versionCode` 17 → 18); `app-update.json` regenerated with `latest_version` `1.4.6`

## [1.4.5] - 2026-10-10

### Added
- New `:developtools` Gradle library module holding every developer/utility screen: 13 tool Activities (Develop hub, assistant tools, API debugger + history, camera scan, contacts, PDF reader, rich-text editor, QR tool, image/banner details, flashlight, device info), 12 tool ViewModels, `DeveloperMode`/`DebugTools` gate (per-variant source sets), `DevLog`/`LogSettings`, `ApiHistoryStore` contract, and `FlashlightService`; the module ships its own 4-locale strings, drawables, and theme/base copies, and never depends on `:app`
- `DevTools` host bridge (four hooks wired in `AircraftApplication`): activity-monitor opener, invincible-mode sync into `GameStateManager`, Room-backed history store provider with an in-memory fallback, and log-switch forwarding from `DevLog` to the app-wide `AppLog`
- `RoomApiHistoryStoreTest` and `DevToolsTest` covering the Room history mapping and the bridge fallbacks; a module `StringResourceTest` (locale parity + usage coverage) and a `checkDevLogUsage` lint gate mirroring `checkAppLogUsage`
- `docs/develop-settings-module-plan.md` recording the extraction plan, the R8/consumer-rules reasoning, and the shared-resource mirror policy

### Changed
- `:app` keeps only game + user screens; tool strings/drawables/assets moved with their screens (host-consumed navigation strings stay mirrored in the app)
- R8 config refined per the analyzer report: dropped the `values()`/`valueOf()` lines subsumed by the AGP default enum rule from the `GameMode`/`GameDifficulty` keeps (verified retained in the release mapping)
- Interactive architecture docs regenerated for the new module layout (`aircraft-architecture`, `api-debug-tool-architecture`, `aircraft-code-map`, `supperbanner-module`)
- README/CLAUDE.md/AGENTS.md module tables and package trees updated for the four-module layout

## [1.4.4] - 2026-10-10

### Added
- Debug-only API Debug Tool (`ApiDebugToolActivity` + `ApiDebugToolViewModel` + `ApiDebugRepository`), entered from Developer Settings → Internal Tools → "API Tool": URL input, HTTP method picker (GET/POST/PUT/DELETE/PATCH/OPTIONS/HEAD/TRACE/CONNECT), multi-line `Key: Value` headers, JSON body (for POST/PUT/PATCH), and a response panel with status code, timing, size, and Gson pretty-printed body
- Per-line header validation with line-numbered errors (missing `:`, empty key, illegal key characters); invalid input disables Send via a `canSend` validation gate, which also covers malformed URLs and non-JSON bodies (a body on GET/DELETE-style methods is rejected instead of silently dropped)
- "Import from cURL" dialog: pastes a `curl` command (`-X/--request`, `-H/--header`, `-d/--data*`, `--url`/bare URL, `-d`-implies-POST) and auto-fills method/URL/headers/body
- Copy button on valid responses copies status/time/size lines plus the formatted body to the clipboard
- Dedicated request-history page (`ApiRequestHistoryActivity`): full Room-backed list with expandable request/response details (including response headers), Load-back-to-debug via `EXTRA_HISTORY_ID`, per-item delete, and a confirmed clear-all; the debug page itself now only keeps the history entrance
- `api_debug_*` string resources in all four locales (English, Simplified Chinese, Traditional Chinese Taiwan/Hong Kong)

### Changed
- Room database `2032` → `2033`: new nullable `responseHeaders` column on `api_request_history` (`MIGRATION_2032_2033`); request/response headers are Gson-serialized for the history detail view
- Added `com.google.code.gson:gson:2.11.0` dependency for JSON formatting and header map serialization

## [1.4.2] - 2026-10-08

### Fixed
- Test crash button in Developer Settings now requires confirmation via a dialog before triggering the intentional crash, preventing accidental taps that would disrupt Firebase Crashlytics validation workflow
- **Critical**: Removed native library exclusions (`libbarhopper_v3.so`, `libsurface_util_jni.so`, `libimage_processing_util_jni.so`) from release builds to prevent `UnsatisfiedLinkError` crashes when ML Kit barcode scanning is used. The exclusion logic caused runtime crashes because ML Kit code remained in the APK while its required native libraries were stripped

### Added
- Crash confirmation dialog with localized strings in all four language environments (English, Simplified Chinese, Traditional Chinese Taiwan, Traditional Chinese Hong Kong)
- `develop_settings_crash_dialog_title`, `develop_settings_crash_dialog_message`, and `develop_settings_crash_dialog_confirm` string resources explaining the crash test consequences

### Changed
- ML Kit native libraries are now included in all build variants to ensure barcode scanning functionality works correctly in both debug and release builds
- Release APK size increased from ~16MB to ~35MB due to inclusion of ML Kit native libraries, but this prevents runtime crashes and maintains full QR code scanning functionality

## [1.4.1] - 2026-10-07

### Added
- Tapping the About Aircraft version badge 8 times now unlocks developer settings on release builds: a persistent `developer_options_unlocked` flag in `SettingsRepository` gates `DevelopSettingsActivity`, the assistant tools, contacts, camera scan, and rich-text editor via the new `DeveloperMode` helper, with countdown/confirmation feedback through `ThemedMessage`

### Fixed
- `ACCESS_WIFI_STATE` implied `android.hardware.wifi` as a required feature, hiding the app on Play from WiFi-less devices; declared it `required="false"` since the app works on mobile data too (verified via `aapt dump badging`: now `uses-feature-not-required`)
- Launcher icon variants 2–5 were near-identical dark-red shades of variant 1 (same artwork, only slightly shifted reds, identical black monochromes), so switching Remote Config `AppIcon` had no visible effect. Variants 2–5 are now hue-shifted to the theme accents (blue/green/purple/yellow); variant 1 (default red) is unchanged

## [1.4.0] - 2026-10-06

### Fixed
- Launching `LauncherIcon1` from the IDE/`adb` failed with "Activity class ... does not exist" once Remote Config `AppIcon` selected another variant (or stale component state survived a reinstall): `LauncherIconManager` had disabled that alias at runtime. Debug builds now pin `LauncherIcon1` (the manifest default and IDE launch target) via a `pinToDefault` flag defaulting to `DebugTools.isEnabled`; release still follows Remote Config. Covered by the new `LauncherIconManagerTest`
- `AndroidDevAssistantToolsActivityTest` "system info module opens DeviceInfoActivity" failed once the new app-logs row pushed the module tile below Robolectric's default viewport — `performClick()` silently did nothing. Added the same tall-viewport qualifier (`w420dp-h2000dp`) `SettingsActivityTest` already uses
- `AndroidDevAssistantToolsActivityTest` "app browser module shows the in-app list dialog" hung for 60s: `AppListDialog` shows a `CircularProgressIndicator` while it queries the package manager, and Robolectric's default choreographer re-fires vsync inline, so Compose never reaches idle. The helper now pauses the choreographer and drives a bounded 500 ms of frames instead of calling `waitForIdle()`

### Added
- Five adaptive launcher icon variants, selected by the `AppIcon` Remote Config parameter; the app applies the bundled default immediately, refreshes the icon after config activation, and falls back to variant 1 for invalid values
- Optional welcome dialog driven by `welcomeMessage` and `showWelcome` in the `Aircraft2026` token config, shown once per config ID and after the optional-update prompt when one is shown
- `ContactsValidationTest`, `ContactsRepositoryTest`, and `ContactsViewModelTest` covering the debug-only contacts feature
- `BossFireworksEffectTest` covering the boss-defeat fireworks timing and bounds
- `docs/remote-update-enforcement.workflow.html` interactive workflow diagram (generated from `docs/remote-update-enforcement.workflow.json` with the archify tool) covering the Remote Config forced-update path: startup registration, initial fetch and activation, the version gate, the bundled-defaults fallback, the once-per-launch optional prompt, and the blocking update screen

### Changed
- `RemoteTokenConfig` now parses optional welcome-message fields, while `AircraftRemoteConfig` exposes the validated `AppIcon` variant used by `LauncherIconManager`
- `MandatoryUpdateActivity` restyled to the app's tactical dark UI so the blocking gate matches the About/Settings card treatment instead of stock Material: the system update arrow is now tinted with `colorScheme.error` inside a critical-tinted circular badge, the status is a monospace status pill, and the current/minimum version comparison is a bordered card with the required target in the accent color. No new string resources — the existing `remote_update_*` set already covers all four locales, and `openUpdatePage` plus `BackHandler(enabled = true) {}` are unchanged

## [1.3.6] - 2026-10-04

### Added
- Debug-only PDF reader (`PdfReaderActivity` + `PdfViewModel`) built on the platform `android.graphics.pdf.PdfRenderer` with no PDF dependency: page list, pinch zoom that re-renders on gesture settle (clamped to `MAX_RENDER_WIDTH_PX = 2048`) rather than scaling a bitmap, an `LruCache<String, Bitmap>` page cache sized at `maxMemory() / 16`, `Mutex`-guarded `openPage`, and a `dominantPageIndex()` header counter that survives a short trailing page
- Debug-only device-contacts browser/editor (`ContactsActivity`, `ContactsViewModel`, `ContactsRepository`): runtime `READ_CONTACTS`/`WRITE_CONTACTS` grant, `ContentResolver` CRUD with `ContentProviderOperation` batched writes, and a `ContentObserver`-backed `Flow` so the list refreshes on external contact changes
- `AppListDialog` installed-app picker for the Android Dev Assistant app-browser module; `readInstalledApps()`/`filterApps()` are internal top-level functions so they are unit-testable without an Activity
- Canvas-wide multi-burst fireworks (`BossFireworksEffect`) played across the game surface when a boss is defeated
- Boss low-HP spread shot: above half HP the boss fires single missiles straight down, below half HP every salvo becomes a 5-shot spread of red orbs angled ±20° around straight down; shot count, angle, and HP threshold live in `BossEnemy`'s companion object
- Robolectric coverage for boss spread-shot velocities, the fireworks effect, the Dev Assistant module grid, the theme palette, and the PDF page-index derivation

### Changed
- Upgraded the Gradle wrapper to `9.8.0`
- Game-engine state is now render-thread confined: a `gameCommands: ConcurrentLinkedQueue<() -> Unit>` drained at the top of each frame carries `pauseGame()`/`resumeGame()`/`advanceToNextLevel()`/`onKeyDown`, and a `pendingPlayerTouch: AtomicReference<PlayerTouch?>` carries the newest drag position so drag latency stays one frame; `isRunning` and `musicService` became `@Volatile`
- `MainActivity.onLevelComplete` now advances straight to the next combat level instead of routing through the puzzle screen; the puzzle game is an independent ten-level mode opened from Settings
- Layout fixes on the history, main-game, and object-spawn paths (`HistoryActivity`, `MainActivity`, `GameCoreView`, `RedEnvelopes`, `Shields`, `HallOfHeroesNameUtils`)
- `AircraftApplication` inset/secure-window policies and the dev-assistant module toggles reworked

## [1.3.5] - 2026-09-30

### Added
- `:supperbanner` Android library module packaging `com.young.supperbanner.SupperBannerView` as a reusable AAR: auto-playing ViewPager2 + Coil carousel, a host-settable `SupperBannerColors` palette (the view holds no literal colors), 11 `SupperBannerEffect` transitions built as `ViewPager2.PageTransformer`s, and an AGSL `SHADER` effect that degrades to `FADE` when compilation fails. Published as `com.young:supperbanner` through `maven-publish`; usage documented in `docs/supper-banner-aar-usage.md`
- Per-app language picker (`LanguageSettingsActivity`) for follow-system / zh-CN / zh-TW / zh-HK / en via `AppCompatDelegate.setApplicationLocales`, with a `localeConfig` manifest entry so the choice persists below API 33
- Dedicated game-settings screen (`GameSettingsActivity`) split out of the settings hub, holding difficulty, audio, and color-theme controls
- OGG audio variants alongside the existing MP3s; `MusicService` resolves `{name}_{mp3|ogg}` at runtime so format choice no longer requires a rebuild
- Taiwan Traditional (`values-zh-rTW`) and Hong Kong Traditional (`values-zh-rHK`) translations — the app now ships four locales, with `StringResourceTest` enforcing full key parity across all of them
- Theme color setting reworked into a dropdown list above Other settings

### Changed
- Game-engine, persistence, and puzzle architecture redefined: `PlayerGameDataDao.replaceForPlayer()` became a `@Transaction` that merges the other mode's fields and replaces the record atomically (replacing the read-then-delete-then-insert sequence in `GameViewModel`, which lost data on failure); the puzzle image feed, disk cache, and load state moved out of `PuzzleActivity` into `PuzzleImageViewModel`
- View Binding removed from the app — no binding classes remain, and every `gui/` Activity is Compose
- `PuzzleActivity` board/piece/undo state uses `rememberSaveable` with a Saver so rotation restores the in-progress board
- `OnboardingActivity` refreshed; page count still lives in the single `PAGE_COUNT` constant that drives the pager, indicators, and the NEXT→LAUNCH switch

## [1.3.3] - 2026-09-20

### Added
- Persisted Green, Blue, Purple, Yellow, and Red themes selectable above Other settings, with live accent updates and synchronized English/Chinese labels
- Theme-specific starfield particles: Green ❉, Blue ♣, Purple ♦, Yellow ⭐, and Red 🌹; emoji appearance follows the device's font
- Optional `RichTextEditorView.onMessage` callback so app hosts can theme editor feedback while standalone AAR consumers retain the default Toast behavior
- Regression coverage for theme palettes, starfield changes, native dialog colors, and clear-cache cancellation
- Enabled R8 code shrinking and resource shrinking for release builds (`isMinifyEnabled = true`, `isShrinkResources = true`), reducing the release APK from ~45 MB to ~16 MB; Crashlytics receives the R8 mapping file automatically so obfuscated release stack traces remain retraceable

### Fixed
- Privacy policy accept and reject buttons now share equal width (`Modifier.weight(1f)`) instead of accept stretching to fill remaining space
- Clear-cache Cancel now dismisses the dialog even when no negative-action callback is supplied; shared dialog hosts provide the dismissal action
- Dialogs hosted in separate Compose roots now inherit the saved theme rather than default Material colors
- Release builds failed at `produceReleaseComposeMapping` with `Could not find org.jetbrains.kotlin:compose-group-mapping:2.2.10` (AGP's bundled KGP version; that artifact is only published from KGP 2.3.0+). Fixed by raising the built-in Kotlin Gradle plugin to `2.4.10` via a `buildscript` classpath dependency, matching the Compose compiler plugin version

### Changed
- Enlarged starfield particles and slowed their movement for longer screen traversal; combat scrolling backgrounds are unchanged
- Game/clear-cache dialogs, native confirmations, and Hall of Heroes/QR-result bottom sheets now follow the selected theme; Material3 surface and accent slots retain the dark tactical appearance
- Replaced foreground app Toast feedback with themed Snackbars; system-owned permission prompts, pickers, and notifications remain system-styled
- Migrated `SettingsActivity` from its XML layout to the Compose-based `SettingsScreen`; difficulty, sound, cache-clearing, and utility navigation behavior are preserved while the obsolete settings drawables and layout were removed
- Fixed ProGuard keep-rule syntax in `app/proguard-rules.pro`: `-keepclassmembers enum class X` → `-keepclassmembers enum X` for `GameDifficulty` and `GameState` (the old form fails to parse under the R8 bundled with AGP 9)
- Completed AGP 9 built-in-Kotlin migration: removed the obsolete `android.disallowKotlinSourceSets=false` flag from `gradle.properties` (not needed with KSP 2.3.11); confirmed the Compose Compiler Gradle plugin (`org.jetbrains.kotlin.plugin.compose`) is still required alongside built-in Kotlin
- `CLAUDE.md` build-configuration notes updated to match
- `README.md` now documents the Compose Settings screen and its test coverage

## [1.3.0] - 2026-08-22

### Changed
- Converted root, app, and rich-text editor Gradle build scripts to Kotlin DSL (`*.gradle.kts`) and upgraded the Gradle wrapper to 9.7.0
- Centralized plugin and dependency versions in the Gradle version catalog at `gradle/libs.versions.toml`
- `DeviceInfoActivity` migrated from XML ViewBinding (`activity_device_info.xml`, deleted) to Jetpack Compose with pixel-parity rendering verified via Robolectric screenshots; live CPU/memory/disk/battery/network telemetry, 1s refresh tick, and battery receiver behavior unchanged; `formatBytes` moved to a top-level internal function in `DeviceInfoViewModel` so composables can reference it
- Back-icon tint on image details screens (`ShowImageDetailsActivity`, `BannerDetailsActivity`) unified to accent green `#00FF88` to match all other pages

### Added
- Foldable-aware layouts: while a hinge reports `FoldingFeature.State.FLAT` (unfolded), the hero card's Current Time and Uptime share one row and the System Info card's Screen Resolution and Boot Time share one row; folded (or any non-foldable device) keeps the stacked rows — via `androidx.window:window:1.5.0` posture collection with `WindowInfoTracker`
- Robolectric Compose tests for both foldable System Info layout states plus uptime (`mm:ss` / `hh:mm:ss` / day / month / year formats) and network-throughput formatter coverage
- `:richtexteditor` Android library module that packages `com.young.richtext.RichTextEditorView` as a reusable AAR, including its layout, localized editor strings, Markdown/plain-text HTML helpers, image tap URL helpers, and focused JVM tests
- `docs/rich-text-editor-aar-usage.md` with build commands, AAR integration steps, XML/Kotlin usage examples, preview WebView guidance, and public API notes
- `docs/aircraft-architecture.html` interactive architecture diagram (generated from `docs/aircraft-arch.json` with the archify tool) covering the main flow from LaunchActivity through MainActivity, ViewModel layer, game rendering, data/Room persistence, and the standalone `:richtexteditor` module
- Linked the interactive architecture diagram from the README's Project Architecture section
- `app/src/main/assets/example.json` rich-text sample plus a `RichTextEditorActivity` JSON load action that imports `sectDesc` as editable HTML while omitting embedded base64 image tags
- `FlashlightService` foreground service (`foregroundServiceType="camera"`) that owns the Camera2 torch on behalf of `FlashlightViewModel`, keeping the torch alive when the screen is off or the activity is paused
- Persistent low-importance notification with a "Turn off" action that fires `ACTION_TORCH_OFF` — gives users a one-tap escape so they don't reach for force-stop
- `PARTIAL_WAKE_LOCK` (`Aircraft::FlashlightSos`, 10-min safety timeout) acquired only while SOS mode is active, keeping CPU running so coroutine `delay()` pacing stays accurate with the screen off
- Battery-optimization whitelist prompt that fires once after the first successful torch-on (best acceptance moment per Chinese-ROM persistence guidance), guarded by `PowerManager.isIgnoringBatteryOptimizations` and a one-shot SharedPreferences flag; "Open settings" lands on `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` with `ACTION_APPLICATION_DETAILS_SETTINGS` fallback for OEMs that don't expose the list
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CAMERA`, `WAKE_LOCK` permissions in the manifest; `FlashlightService` declaration with `foregroundServiceType="camera"`
- `ic_notification_flashlight.xml` white-on-transparent vector drawable for the foreground notification status-bar icon
- Localized notification channel, content, action, and battery-prompt strings in both English and Chinese resources
- `FlashlightActivity` Compose utility launched from Settings below QR Code Tool, with Camera2 torch on/off, SOS blink mode, Android 13+ brightness control, and permission handling
- `FlashlightViewModel` with `FlashlightUiState`, CameraManager torch callback synchronization, SOS coroutine cleanup, and testable brightness/SOS helpers
- Localized flashlight strings in English and Chinese resources
- Robolectric Settings navigation coverage for the new Flashlight entry plus `FlashlightViewModelTest` coverage for SOS timing and brightness mapping
- `AndroidDevAssistantToolsActivity` with a dedicated tools details page for Android Developer Assistant modules
- `AndroidDevAssistantToolsActivity` now includes functional module toggles and tool actions for system info, quick settings launcher, installed-apps browser, and activity monitor entry
- New Develop Settings button: `Android Developer Assistant Tools`, navigating to the tools details page
- New Develop Settings notification test that confirms before posting a notification whose tap action opens `QRCodeToolActivity`
- Localized Android Dev Assistant strings in both English and Chinese resources
- Robolectric coverage in `DevelopSettingsActivityTest` for Android Developer Assistant tools-page button navigation
- Robolectric coverage in `DevelopSettingsActivityTest` for QR Tool notification creation and tap navigation
- `app/src/main/res/xml/file_paths.xml` now includes `Download/` via `external-path` for `FileProvider` URI sharing
- Puzzle grid sizes rebalanced across all difficulties: Easy `3×3` (9 pieces), Normal `4×4` (16 pieces), Hard `5×5` (25 pieces)
- `PuzzleHeader` composable in `PuzzleActivity` providing the standard tactical 52dp header (`#161A26`), 48dp back button, centered `#00FF88` monospace title, and 1dp `#4400FF88` divider — back press auto-saves puzzle progress before exit
- `PuzzleActivity` (Compose) with 9 puzzle levels, per-level countdown timer, difficulty-scaled target steps, and explicit puzzle-progress save support
- New save-state metadata in `PlayerGameData`: `air_battle_level`, `puzzle_level`, `game_mode`, `puzzle_score`, `total_kills`
- `GameMode` enum and intent extras for mode-aware launch/resume (`TOTAL_KILLS`, `PUZZLE_SCORE`, `PUZZLE_LEVEL`, `GAME_MODE`)
- Rich-text preview image click navigation: tapping `<img>` content in `RichTextEditorActivity` now opens `ShowImageDetailsActivity` with network image details
- Rich-text image tap helpers in `RichTextEditorView` (`makeImagesClickable`, `buildImageTapUrl`, `isImageTapUrl`, `extractImageSrcFromTapUrl`)
- Robolectric coverage for rich-text preview image click navigation to image details and markdown image wrapping behavior
- `ShowImageDetailsActivity` — Common UI for viewing image details (renames `BannerDetailsActivity`) with support for local drawables and network URLs
- Image details support with Coil image loading, download functionality via `CreateDocument` intent, and proper intent contract (`ImageDetailsIntentContract`)
- `ShowImageDetailsViewModel` with factory pattern for creating `ShowImageDetailsActivity` intents
- `ImageDetails` and `ImageDetailsSource` data classes for structured image presentation
- Project image click handler in `AboutAircraftActivity` that launches `ShowImageDetailsActivity` with project details
- `SupperBannerItem` data model for banner/image carousel items with flexible image sources
- 24 comprehensive tests covering:
  - `ShowImageDetailsActivityTest` (7 tests) — activity launch, intent validation, filename handling
  - `ShowImageDetailsViewModelTest` (14 tests) — ViewModel creation, image model resolution, state management
  - `AboutAircraftActivityTest` enhancements (3 tests) — project image click behavior and intent extras
- File download dialog using `CreateDocument` ActivityResultContract with editable filename
- MVVM architecture layer with 7 ViewModels: `GameViewModel`, `SettingsViewModel`, `LaunchViewModel`, `HistoryViewModel`, `OnboardingViewModel`, `PrivacyPolicyViewModel`, `DevelopSettingsViewModel`
- 5 additional ViewModels completing full MVVM coverage: `AboutAircraftViewModel`, `AboutMeViewModel`, `DeviceInfoViewModel`, `QRCodeToolViewModel`, `RichTextEditorViewModel`
- `AircraftConstants` object (data/) centralizing HUD labels, HUD colors, intent extras, URLs, and privacy policy asset paths
- `GameHudFormatter` object (ui/) extracting HUD data calculations (remaining time, health percent, score) from `DrawHeader`
- `DevelopSettingsViewModel` and `DevelopSettingsViewModelTest` for invincible-mode toggle
- `PrivacyPolicyViewModel`, `OnboardingViewModel`, `LaunchViewModel` with unit tests
- `SettingsUiState` and `HistoryUiState` data classes for reactive UI state
- `AboutAircraftUiState`, `DeviceInfoUiState`, `QRCodeToolUiState` data classes for new ViewModel screens
- `ViewModelProvider.Factory` pattern on all ViewModels — each Factory accepts `Context` and creates its own dependencies internally
- ViewModel layer section in `class_diagram.svg` and `project_diagram.svg`
- `AboutMeActivityTest` to verify localized About Me labels, GitHub repo rendering, and back navigation under Robolectric
- `MainActivityTest` coverage for the tactical overlay shell, mission-briefing chips, quit flow, and low-memory pause behavior
- Class Diagram section in README with package overview table and key relationships summary
- QR tool hero/status copy for English and Chinese plus dedicated neon drawables for preview, scan, and action states
- Robolectric assertions covering QR tool ready/generated preview messaging
- Long-press save-to-device for generated QR codes via system file picker (`CreateDocument`), with editable filename and user-chosen save location
- Pick-from-gallery for QR scanning via Android photo picker (`PickVisualMedia`), with ZXing `RGBLuminanceSource` decode and inverted-luminance fallback for white-on-dark QR codes
- Bottom sheet scan result dialog (`BottomSheetDialog`) with selectable result text, Copy Result button, and tactical theme styling
- `bottom_sheet_scan_result.xml` layout and `qr_tool_sheet_background.xml` drawable for the QR scan result bottom sheet
- `ThemeOverlay.Aircraft.QrToolBottomSheet` style for the QR tool bottom sheet dialog
- New localized strings for QR save, gallery pick, invalid QR, and scan result copy in both English and Chinese
- Unit tests for QR save flow (file picker intent launch), gallery pick button, long-click behavior, bottom sheet result display, copy-to-clipboard, and inverted QR bitmap decode
- Coil image loading library (`io.coil-kt:coil:2.7.0` + `io.coil-kt:coil-compose:2.7.0`) for efficient network image loading with crossfade animations
- `ic_placeholder.xml` shape drawable for Coil View-based placeholder/error states

### Changed
- `RichTextEditorActivity` and `QRCodeToolActivity` now consume `RichTextEditorView` from the `:richtexteditor` library module instead of `app/src/main/java/com/young/aircraft/ui`
- `PuzzleActivity` core gameplay redesigned from tap-to-slide tiles into a drag-and-drop picture puzzle with freeform pieces, two-finger board zoom, auto-snapping, hint preview, and undo support
- `PuzzleActivity` keeps the 3×3 / 4×4 / 5×5 difficulty split while improving interaction: pieces use a larger invisible touch target, active drags scale the selected piece for better visibility, and snap tolerance is wider so players do not need pixel-perfect drops
- `FlashlightViewModel` refactored to delegate all torch and SOS work to `FlashlightService` via intent commands (`ACTION_TORCH_ON/OFF`, `ACTION_SOS_ON/OFF` with `EXTRA_BRIGHTNESS` and `EXTRA_SOS_UNIT_MS`); torch on/off state still syncs through `CameraManager.TorchCallback`, and SOS state is now observed from `FlashlightService.isSosRunning` `StateFlow` instead of running a coroutine in the ViewModel — public companion API (`SOS_PATTERN`, `brightnessToStrengthLevel`, `SOS_MIN_UNIT_MS`/`MAX`/`STEPS`) preserved verbatim
- `FlashlightActivity` torch hero now toggles the flashlight on tap, matching the dedicated switch behavior while staying disabled when camera permission or flash hardware is unavailable
- `FlashlightActivity` UI refined with the shared tactical Material color scheme, higher-contrast panels, improved status hierarchy, stronger hero glow treatment, and clearer disabled switch/slider/button states while preserving existing torch/SOS behavior
- `FlashlightActivity` migrated from deprecated `WindowCompat.setDecorFitsSystemWindows` + manual `statusBarColor`/`navigationBarColor` to `enableEdgeToEdge(SystemBarStyle.dark(...))`; torch hero label now uses opaque `FlashSurfaceHigh` background and the canvas beam stops at `size.height * 0.86f` to prevent the green beam from bleeding through the bottom label pill; `StatusPill` adds `TextOverflow.Ellipsis` for narrow-screen safety; `TorchHero` Surface gains `shadowElevation = 4.dp` + `tonalElevation = 2.dp` for depth
- Documentation refresh: `README.md`, `class_diagram.svg`, and `project_diagram.svg` now reflect app version `1.2.8`, Room schema `2031`, current save-state fields, current source files, and the five bundled scrolling backgrounds.
- `DevelopSettingsActivity` keeps only a single Android Developer Assistant entry button; assistant feature controls/actions are implemented in `AndroidDevAssistantToolsActivity`
- `PuzzleActivity` `gridSizeForDifficulty` switched from a float coefficient calculation to an explicit `when` mapping (`EASY → 3`, `NORMAL → 4`, `HARD → 5`) for predictable puzzle sizes
- `PuzzleScreen` and `PuzzleLoadingScreen` now apply `Modifier.statusBarsPadding()` so the new header is no longer covered by the system status bar under `enableEdgeToEdge()`
- Progression flow now enforces puzzle gates after combat levels 1-9; only level 10 keeps the original direct clear/congratulations flow
- Total score now includes puzzle score in addition to combat kill score
- Resume behavior is mode-aware: air-battle saves open `MainActivity`, puzzle saves open `PuzzleActivity` first and continue to the next combat level after puzzle clear
- Room schema bumped to v2031 with migration `MIGRATION_2030_2031`
- `RichTextEditorActivity` WebView preview now rewrites image tags into app-handled tap links and routes those taps to `ShowImageDetailsActivity`
- `BannerDetailsActivity` renamed to `ShowImageDetailsActivity` to reflect its broader role as a common image details viewer
- `AndroidManifest.xml` updated to reference `.gui.ShowImageDetailsActivity` instead of `.gui.BannerDetailsActivity`
- `AboutAircraftActivity` enhanced with project image click handler using `ShowImageDetailsActivity.createIntent()` factory
- `DevelopSettingsActivity` updated to use `ShowImageDetailsActivity.createIntent()` for image preview
- `DrawHeader` HUD reorganized to a two-row layout: mission/hull cards on top row, timer centered below, preventing overlap on narrow screens
- HUD panel backgrounds changed to 15% opacity (`#26` alpha) for increased transparency — game background now visible through panels
- Pause button repositioned below the HULL card (marginTop 84dp) to eliminate overlap with HUD elements; text color changed to accent green (`#00FF88`)
- `DeviceInfoActivity` logic extracted to `DeviceInfoViewModel` with `DeviceInfoUiState` StateFlow
- `QRCodeToolActivity` QR encode/decode logic extracted to `QRCodeToolViewModel`
- `AboutAircraftActivity` and `AboutMeActivity` content logic moved to their respective ViewModels
- `RichTextEditorActivity` edit/preview mode state moved to `RichTextEditorViewModel`
- All Activities now follow MVVM: `SettingsRepository` and `DatabaseProvider` access moved from Activities into ViewModel Factories (View → ViewModel → Repository → SharedPreferences)
- `MainActivity` no longer directly accesses `AppDatabase` or `SettingsRepository` — delegates to `GameViewModel`
- `LaunchActivity` delegates saved-game logic to `LaunchViewModel`
- `SettingsActivity` delegates preference reads/writes to `SettingsViewModel` with `StateFlow`
- `DevelopSettingsActivity` delegates invincible-mode to `DevelopSettingsViewModel`
- `PrivacyPolicyAcceptActivity` and `OnboardingActivity` delegate gate checks to their respective ViewModels
- `project_diagram.svg` now includes a ViewModel layer between Presentation and Game Engine
- `class_diagram.svg` updated: Activity boxes show ViewModel fields; new ViewModel section added
- `MainActivity` now hosts gameplay inside a green tactical shell with a pause overlay, mission-briefing card, and launch-context chips for sector, difficulty, and airframe
- Gameplay HUD/dialog surfaces were refreshed to keep `MainActivity`, game dialogs, and the Hall of Heroes bottom sheet on a consistent green theme
- `OnboardingActivity` migrated from ViewPager2 + Fragments + XML layouts to Jetpack Compose with `HorizontalPager`, `AnimatedVisibility`, and `AnimatedContent`
- `StarFieldView` retained as a Canvas-based custom View wrapped via `AndroidView` composable
- Onboarding tests rewritten with `createAndroidComposeRule` and Compose test tags
- `AboutMeActivity` now reads developer and project copy from Android string resources for English and Chinese i18n
- The About Me project card now includes the canonical GitHub repository URL: `https://github.com/tobecrazy/Aircraft`
- `AboutMeActivity` image loading replaced with Coil `AsyncImage` using `ImageRequest.Builder` with `crossfade(true)` and `ColorPainter` placeholder/error states
- `AboutAircraftActivity` image loading replaced with Coil `ImageView.load()` with `crossfade(true)` and listener callbacks for progress/error visibility
- `HistoryActivity` layout background changed from solid dark color (`#0F1118`) to `launch_background.jpeg` (Chinese ink painting)
- `README.md`, `project_diagram.svg`, and `class_diagram.svg` updated for the Compose onboarding migration
- `README.md` project structure now lists `GameDifficulty.kt` and corrects `AppDatabase` version to v2031
- Architecture diagram summary added with packages, threading model, and first-launch gate chain
- `QRCodeToolActivity` now uses a hero-card layout, framed output panel, full-height camera scan state, and persistent bottom scan action instead of the previous flat stacked layout
- QR tool state handling now renders idle/scanning/generated preview text explicitly and reuses a single `SurfaceHolder.Callback`
- QR scan result display changed from `MaterialAlertDialogBuilder` to a styled `BottomSheetDialog` with Copy Result button
- QR tool camera scan view now includes a "Pick from Gallery" button for decoding QR codes from saved images
- QR tool preview hint now shows "Long press QR code to save" after generation
- Bumped compileSdk to 37, AGP to 9.1.1, Compose BOM to 2026.04.01
- `CLAUDE.md` updated with corrected build versions, accurate Compose/ViewBinding activity mapping, and new gotchas for inverted QR colors and bottom sheet dialog pattern

### Removed
- `OnboardingFragments.kt` (Controls + Power-ups fragments replaced by Compose pages)
- `activity_onboarding.xml`, `fragment_onboarding_controls.xml`, `fragment_onboarding_powerups.xml` (XML layouts replaced by composables)
- `indicator_dot.xml` (page indicator drawable replaced by Compose dot composables)

### Fixed
- Puzzle screen header was covered by the system status bar when `enableEdgeToEdge()` was active; corrected by wrapping `PuzzleScreen` and `PuzzleLoadingScreen` content in `Modifier.statusBarsPadding()`

## [1.2.3] - 2026-04-02

### Added
- Top-record medal/star badge styling for the first entry in the leaderboard
- `HistoryAdapterTest` to verify first-place badge visibility and score color

### Changed
- README project details now match the current app version, asset counts, and module inventory

### Fixed
- Removed stale unused string resources that were failing `StringResourceTest`
- Updated `PlayerGameDataTest` equality coverage to use a fixed shared timestamp

## [1.1.3] - 2026-03-28

### Added
- Debug-only `DevelopSettingsActivity` with a controlled crash action for validating crash collection
- Hidden invincible-mode toggle via repeated taps on the developer screen version badge
- Firebase Analytics and Crashlytics integration
- `jet_plane_index` persistence and Room migration `2028 -> 2029`
- Robolectric coverage for background tiling and string-resource parity

### Changed
- Settings now act as a navigation hub for difficulty, audio, device info, about, privacy, and debug-only developer tools
- `DrawBackground` now uses mirrored seamless tiling and reload-safe background randomization
- Saved-game resume prefers the stored jet index and falls back to legacy resource IDs when needed
- README and SVG architecture diagrams were refreshed to match the current app structure

### Fixed
- Loading a saved game no longer risks starting without a plane sprite
- Background scrolling no longer shows seams or reset artifacts during redraw/reload scenarios

## [1.1.2] - 2026-03-22

### Added
- Time Freeze power-up system: player pickup freezes enemies for 5s, enemy pickup freezes player for 5s
- `TimeFreezeState` data class and `TimeFreezes` rendering class
- Frozen-state mechanic on `Aircraft`, `Enemies`, and `BossEnemy` so movement and bullets pause during freezes
- Shield power-up with 10s invincibility and blink effect
- `ShieldState` data class and `Shields` rendering class
- Unit tests for `TimeFreezeState`, `ShieldState`, and `GameCoreView` level formulas
- HUD freeze indicator in `DrawHeader`

### Changed
- Renamed `data/Aircraft.kt` to `PlayerAircraft.kt` to resolve the naming collision with `ui/Aircraft.kt`
- Collision detection expanded from 9 to 12 checks, including shield pickup, time-freeze pickup, and enemy bullets vs. player
- README and supporting documentation were updated for the new power-up systems

### Fixed
- Background reset issue when transitioning between levels
- Reject button behavior in the privacy-policy acceptance screen

## Architecture Diagrams (v1.5.3)

The class and project architecture diagrams ([class_diagram.svg](class_diagram.svg), [project_diagram.svg](project_diagram.svg)) document the following structure as of version 1.5.3.

### Modules

| Module | Kind | Contents |
|--------|------|----------|
| `:app` | Android application | The game (`ui/`, `data/`, `common/`, `providers/`, `service/`) and the user-facing screens (`gui/`, `viewmodel/`) |
| `:developtools` | Android library | 14 debug-only tool Activities, their ViewModels, the `DevTools` host bridge, the `ApiHistoryStore` contract, and the `FlashlightService` foreground service |
| `:richtexteditor` | Android library (AAR) | `RichTextEditorView` — a single reusable rich-text editor view |
| `:supperbanner` | Android library (AAR, `maven-publish`) | `SupperBannerView` plus the banner item/config/color/transition types |
| `build-logic` | Included build | `aircraft.android.library` / `aircraft.android.compose` / `aircraft.android.application` convention plugins, never shipped in the APK |

`:developtools` never depends on `:app`; the `DevTools` bridge is the only host hook, and `:app` supplies the Room-backed `RoomApiHistoryStore` through `DevTools.historyStoreProvider`.

### Packages & Layers

| Layer | Package | Key Classes |
|-------|---------|-------------|
| Common | `common/` (`:app`) | `AircraftApplication`, `AircraftRemoteConfig`, `RepoUpdateConfig` + `RepoUpdateConfigStore`, `LauncherIconManager`, `GameStateManager` |
| Data | `data/` (`:app`) | `PlayerAircraft`, `EnemyState`, `BossState`, `RedEnvelopeState`, `RocketState`, `MedicalKitState`, `ShieldState`, `TimeFreezeState`, `PlayerGameData` (`@Entity`), `PlayerGameDataDao` (`@Dao`), `ApiRequestHistory` (`@Entity`), `ApiRequestHistoryDao` (`@Dao`), `AppDatabase` (Room v2033, six explicit migrations, no destructive fallback), `RoomApiHistoryStore`, `SettingsRepository`, `GameState` / `GameMode` / `GameDifficulty` (enums), `AircraftConstants` |
| Game Engine | `ui/` (`:app`) | `DrawBaseObject` (abstract), `Aircraft`, `DrawBackground`, `DrawHeader`, `Enemies`, `BossEnemy`, `BossFireworksEffect`, `RedEnvelopes`, `MedicalKits`, `Shields`, `TimeFreezes`, `ExplosionEffect`, `GameCoreView` (SurfaceView + Runnable), `GameHudFormatter`, `WideScreen` |
| ViewModel | `viewmodel/` | 21 ViewModels total — 9 in `:app` (`GameViewModel`, `SettingsViewModel`, `LaunchViewModel`, `HistoryViewModel`, `OnboardingViewModel`, `PrivacyPolicyViewModel`, `PuzzleImageViewModel`, `AboutAircraftViewModel`, `AboutMeViewModel`) and 12 in `:developtools` (`ApiDebugTool`, `BannerDetails`, `CameraScan`, `Contacts`, `DevelopSettings`, `DeviceInfo`, `Flashlight`, `LogSettings`, `Pdf`, `QRCodeTool`, `RichTextEditor`, `ShowImageDetails`) — plus 5 UiState files |
| Presentation | `gui/` (`:app`) | `PrivacyPolicyAcceptActivity` (LAUNCHER), `OnboardingActivity` (Compose + HorizontalPager), `LaunchActivity`, `MainActivity` (game host), `MandatoryUpdateActivity` (blocking update gate), `PuzzleActivity`, `HistoryActivity`, `SettingsActivity` + `SettingsScreen`, `GameSettingsActivity`, `LanguageSettingsActivity`, `AboutAircraftActivity`, `AboutMeActivity`, `PrivacyPolicyActivity`, `DataPrivacyActivity`, `GameHudScreen`, `StarFieldView`, `ThemedMessage`, `gui/dialogs/*` |
| Presentation | `gui/` (`:developtools`) | `DevelopSettingsActivity`, `AndroidDevAssistantToolsActivity`, `AppListActivity`, `ApiDebugToolActivity`, `ApiRequestHistoryActivity`, `BannerDetailsActivity`, `CameraScanActivity`, `ContactsActivity`, `DeviceInfoActivity`, `FlashlightActivity`, `PdfReaderActivity`, `QRCodeToolActivity`, `RichTextEditorActivity`, `ShowImageDetailsActivity` |
| Service | `service/` | `MusicService` + `MusicBinder` (`:app`), `FlashlightService` (`:developtools`, foreground camera type) |
| Providers | `providers/` | `DatabaseProvider` (`:app`) |
| Utilities | `utils/` | `ScreenUtils`, `BitmapUtils`, `HallOfHeroesNameUtils`, `AppLog`, `GameInterruptionShield` (`:app`); `DeveloperMode`, `DevLog`, `DevPrefs`, `DevUrls`, `DataUriUtils`, `FilePickerHelper` (`:developtools`) |
| Libraries | `richtexteditor/`, `supperbanner/` | `RichTextEditorView`; `SupperBannerView`, `SupperBannerItem`, `SupperBannerConfig`, `SupperBannerColors`, `SupperBannerEffect` (11 values), `SupperBannerTransition` |

### Threading Model

| Thread | Responsibility |
|--------|---------------|
| Main | Activity lifecycle, UI dialogs, service binding, Room DB via `lifecycleScope` |
| Game | Dedicated `SurfaceView` render loop at 30 FPS — Canvas drawing, collision, level timer. Engine state is confined to this thread; UI entry points enqueue onto `gameCommands` |
| Service | `MusicService` with `@Synchronized` playback methods; `FlashlightService` runs as a foreground service with a `PARTIAL_WAKE_LOCK` |
| Background | `Dispatchers.IO` + `viewModelScope` for the non-game features (network, cache, DataStore) — no shared state with the render thread |

### First-Launch Gate Chain

```
PrivacyPolicyAcceptActivity (LAUNCHER)
  ├─→ [accept] → OnboardingActivity
  └─→ [reject] → finishAffinity()

OnboardingActivity
  ├─→ [skip/launch] → LaunchActivity
  └─ Compose HorizontalPager: 4 pages (controls / field equipment / mission brief / puzzle mode)

LaunchActivity → MainActivity (game) · HistoryActivity · SettingsActivity · QRCodeToolActivity
SettingsActivity → PuzzleActivity (independent 10-level mode, own progress record)
```
