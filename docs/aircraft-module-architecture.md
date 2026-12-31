# Aircraft Module Architecture Diagram

This document explains the interactive module architecture diagram for the Aircraft project.

## Artifacts

| File | Purpose |
| --- | --- |
| [`aircraft-module-architecture.architecture.json`](aircraft-module-architecture.architecture.json) | Authored Archify specification (the only hand-edited source) |
| [`aircraft-module-architecture.architecture.html`](aircraft-module-architecture.architecture.html) | Standalone interactive viewer generated from the specification |
| `aircraft-module-architecture.architecture.visual-check.*` | Generated containment receipt, contact sheet, and screenshots |

Open the HTML file directly in a browser; it has no external dependencies. The viewer supports light/dark themes, pan/zoom, search and focus, relationship tracing, semantic views, presentation mode, and PNG/JPEG/WebP/SVG/WebM export.

## What the diagram shows

The diagram maps the runtime Gradle modules and their external dependencies. The included `build-logic` build supplies the shared application, library, and Compose convention plugins:

- `:app` — game and user-facing screens; owns Firebase integration and the Room database. Preferences use the shared `aircraft_prefs` store.
- `:developtools` — developer and utility screens plus the bank/ID-card scan pipeline.
- `:ondeviceai` — LiteRT-LM engine, on-device model catalog and storage, local chat, and chat skills.
- `:foundation` — shared theme/palette, `AppLog`, dialog helpers, and all five locales of string resources.
- `:NFCTools` — EMV bank-card reader and NDEF tag read/write; consumed by `:developtools`.
- `:richtexteditor` — standalone rich-text editor library.
- `:supperbanner` — standalone banner carousel library without theme or string resources.
- Firebase — Remote Config and Crashlytics, wired only from `:app`.
- `build-logic` — included build with the shared Android application, library, and Compose convention plugins.
- Local storage — Room database in `:app` and the shared `aircraft_prefs` preferences.
- `hf-mirror.com` — `litert-community` model downloads.

Dependency boundaries enforced by the architecture:

- `:developtools`, `:ondeviceai`, and `:NFCTools` never depend on `:app`.
- Cross-module wiring uses the four `DevTools` host hooks and `OnDeviceAiHost`, configured by `AircraftApplication`.
- Shipped modules use `:foundation` for shared strings, logging, and theme APIs; `:supperbanner` is intentionally standalone.

### Guided views

| View | Focus | Purpose |
| --- | --- | --- |
| 主依赖链 | `app`, `developtools`, `ondeviceai`, `foundation` | Follow the main dependency chain from `:app` to the shared foundation |
| 可复用 UI 库 | `developtools`, `richtexteditor`, `supperbanner`, `nfctools` | Inspect the reusable libraries consumed by the tool module |
| 外部与持久化 | `firebase`, `room`, `hf`, `app`, `ondeviceai` | See external services and local persistence |

## Repository evidence

Component `sources` point at Gradle build files, `AircraftApplication`, `AppDatabase`, and `modelconfig.json`. The specification pins:

- Repository: `https://github.com/tobecrazy/Aircraft`
- Revision: `716c2ad004773b1bf0155e9926c2d67e3563ead8`

Update the revision and sources whenever the module graph or wiring changes.

## Regenerating the diagram

Edit only the JSON specification, then set `ARCHIFY_DIR` to your local Archify skill directory and run these commands from the repository root:

```bash
node "$ARCHIFY_DIR/bin/archify.mjs" validate architecture \
  docs/aircraft-module-architecture.architecture.json \
  --quality showcase --repo-root . --json

node "$ARCHIFY_DIR/bin/archify.mjs" deliver architecture \
  docs/aircraft-module-architecture.architecture.json \
  docs/aircraft-module-architecture.architecture.html \
  --quality showcase --repo-root . --json

node "$ARCHIFY_DIR/bin/archify.mjs" visual-check \
  docs/aircraft-module-architecture.architecture.html --json
```

A showcase pass requires all nine artifact checks with zero composition errors and warnings, and `visual-check` must report containment `pass` at 1440×900, 1600×1000, 1920×1080, and 2048×1320. Do not hand-edit the generated HTML or visual-check files.
