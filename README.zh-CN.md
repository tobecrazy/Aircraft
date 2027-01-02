# Aircraft

[English](README.md) · 简体中文

Aircraft 是一款 Kotlin Android 纵向卷轴射击游戏，使用自定义 `SurfaceView` 和 Canvas 游戏循环。项目由 `:app` 和七个 Android 库模块（`:foundation`、`:richtexteditor`、`:supperbanner`、`:developtools`、`:ondeviceai`、`:NFCTools`、`:gomoku`）组成，并通过 `build-logic` 中的 convention plugins 共享构建配置。

游戏包含首次启动隐私确认、三页引导、十个战斗关卡、Boss 战和多种道具。项目还提供人机五子棋、开发者工具、二维码、手电筒、PDF、富文本、NFC 银行卡读取和 NDEF 标签读写，以及本地银行卡和身份证识别功能。

## 下载

当前发布版本：**V1.8.1**

- [下载 APK](https://github.com/tobecrazy/Aircraft/releases/download/V1.8.1/app-release.apk)
- [所有发布版本](https://github.com/tobecrazy/Aircraft/releases)

## 演示

### 游戏

![Aircraft 游戏演示](demo.gif)

演示包含首次启动流程、主菜单、战斗、道具、Boss 战和常用工具界面。

### 设备端 AI

![设备端 AI 演示](demo1.gif)

`:ondeviceai` 管理本地 `.litertlm` 模型并提供本地聊天。银行卡和身份证扫描也可以在 OCR 无法确认结果时调用设备端视觉模型；聊天内容和模型推理保留在设备上。

- 模型管理：设备端 AI 模型页面（位于设置 › 支援与工具 › 二维码工具下方）可从 `modelconfig.json` 目录导入或下载 `.litertlm` 模型（Gemma 4 E4B/E2B/12B、LFM3-VL-2B、MiniCPM-V 4、Qwen3.5-2B-VL），续传目录当前版本对应的中断下载，带确认地切换模型，并一键删除；目录中的版本变化后会提示更新，在模型行显示下载进度，新版本通过 LiteRT 元数据和 SHA-256 校验后才替换旧文件。
- 本地聊天：流式回复、图片附件、停止生成、可调采样参数（最大 token 数、top-k、top-p、温度、CPU/GPU 加速）和系统提示词，会话保存在设备本地。图片附件中的二维码会在本地解码并显示在消息中，解码文本作为不可信数据传给模型，且该轮不启用技能、工具或设备动作回退。
- 扫描兜底：OCR 无法识别的银行卡或身份证图片交给设备端视觉模型，其回复仍需通过相同的校验后才能合并结果。

### 五子棋

[观看五子棋玩法视频（MP4，1 分 53 秒，中文旁白 + 中英双语字幕）](generated-videos/gomoku-how-to-play.mp4)

视频包含从设置进入五子棋、规则与难度设置、落子与对局操作、暂停/认输、积分结算和对局历史，配有中文旁白、钢琴配乐和中英文字幕。MIDI 配乐源文件：[gomoku-bgm.mid](generated-videos/gomoku-bgm.mid)；独立字幕文件：[gomoku-how-to-play.srt](generated-videos/gomoku-how-to-play.srt)。

## 项目架构

- [项目架构图](project_diagram.svg) · [交互式架构图](docs/aircraft-architecture.html)
- [模块架构图](docs/aircraft-module-architecture.architecture.html) · [说明文档](docs/aircraft-module-architecture.md)
- [类图](class_diagram.svg)
- [代码地图](docs/diagrams/aircraft-code-map.html)
- [主题与对话框传播流程](docs/theme-dialog-workflow.workflow.html)
- 更新流程见 `docs/` 中的 Remote Config、发布和卡片识别流程图。

### 模块结构

| 模块 | 作用 | 依赖边界 |
| --- | --- | --- |
| `:foundation` | 共享日志实现、Compose 主题/配色、共享对话框工具与所有模块的字符串资源 | app、开发工具、设备端 AI、NFC 和富文本编辑器均使用此模块的资源、共享主题与对话框工具 |
| `:app` | 游戏、设置、历史、隐私、引导和关于页面 | 提供 `AircraftApplication`，并通过 `DevTools` 给开发工具提供宿主回调 |
| `:developtools` | 开发者设置、API 调试、扫码、银行卡/身份证识别、联系人、PDF、二维码和手电筒等工具 | 不依赖 `:app`；宿主接线通过 `DevTools` |
| `:ondeviceai` | LiteRT-LM 推理、本地模型管理和设备端聊天 | 不依赖 `:app` 或 `:developtools`；宿主接线通过 `OnDeviceAiHost` |
| `:gomoku` | 人机五子棋：15×15 棋盘、无禁手/连珠规则、搜索 AI、可选本地模型走棋、积分与本地对局历史 | 由 `:app` 设置页进入；依赖 `:foundation` 和 `:ondeviceai`，不依赖 `:app` |
| `:NFCTools` | EMV 银行卡读取和 NDEF 标签读写 | 由 `:developtools` 调用，不依赖 `:app`；字符串由 `:foundation` 提供 |
| `:richtexteditor` | 可复用的 Android 富文本编辑 View | 独立 View 库，字符串由 `:foundation` 提供 |
| `:supperbanner` | 可复用的 ViewPager2 横幅轮播组件 | 独立 View 库，可发布为 `com.young:supperbanner` |
| `build-logic` | Android、Compose、日志和字符串检查等 Gradle convention plugins | 通过 included build 提供共享构建配置 |

### 包结构（Package Overview）

| 包 | 颜色 | 关键类 | 职责 |
|---------|-------|-------------|----------------|
| `foundation/` | Amber | `AppLog`、共享 Compose 主题（`ui/theme/AircraftTheme.kt`）、对话框工具（`ui/dialogs/DialogCompose.kt`、`ui/dialogs/ThemedAlertDialog.kt`）、集中管理的五语言字符串资源 | 共享日志、战术主题/配色、Compose/原生对话框工具，以及供 app 和各功能模块使用的字符串资源 |
| `common/` | Green | `AircraftApplication`、`AircraftRemoteConfig`、`RepoUpdateConfig`、`RepoUpdateConfigStore`、`LauncherIconManager`、`GameStateManager` | 应用生命周期、Firebase Remote Config 参数与最低版本强制、仓库 JSON 更新兜底、启动图标切换、基于 SharedFlow 的游戏状态广播 |
| `data/` | Orange | `PlayerAircraft`、`EnemyState`、`BossState`、`RedEnvelopeState`、`RocketState`、`MedicalKitState`、`ShieldState`、`TimeFreezeState`、`PlayerGameData`、`PlayerGameDataDao`、`AppDatabase`、`ApiRequestHistory`、`ApiRequestHistoryDao`、`SettingsRepository`、`RoomApiHistoryStore`、`GameState`、`GameMode`、`GameDifficulty`、`AircraftConstants` | 数据模型、Room 持久化、SharedPreferences 仓库、游戏状态枚举、HUD 常量，以及开发工具历史契约的 Room 实现 |
| `ui/`（游戏引擎） | Blue | `DrawBaseObject`、`Aircraft`、`DrawBackground`、`DrawHeader`、`Enemies`、`BossEnemy`、`BossFireworksEffect`、`RedEnvelopes`、`MedicalKits`、`Shields`、`TimeFreezes`、`ExplosionEffect`、`GameCoreView`、`GameHudFormatter`、`WideScreen` | 30 FPS 渲染、碰撞检测、关卡推进、HUD 格式化、Boss 击败烟花 |
| `richtexteditor/` | Blue-gray | `RichTextEditorView` | 可复用 AAR 库：富文本输入、工具栏格式化、Markdown/HTML 辅助与图片点击 URL 辅助 |
| `supperbanner/` | Slate | `SupperBannerView`、`SupperBannerItem`、`SupperBannerImage`、`SupperBannerConfig`、`SupperBannerColors`、`SupperBannerIndicatorColors`、`SupperBannerEffect`、`SupperBannerTransition`、`SupperBannerTransformers` | 可复用 AAR 库：自动播放横幅轮播（ViewPager2 + Coil），支持宿主设置配色、十一种页面特效和 `maven-publish` 发布产物 |
| `viewmodel/` | Teal | `GameViewModel`、`SettingsViewModel`、`LaunchViewModel`、`HistoryViewModel`、`OnboardingViewModel`、`PrivacyPolicyViewModel`、`AboutAircraftViewModel`、`AboutMeViewModel`（`:app` 中 8 个，另有 3 个 UiState 文件） | View 与 Repository/DAO 之间的 MVVM 中介（`:developtools` 有 14 个工具 ViewModel + 2 个 UiState 文件；`:ondeviceai` 有 2 个 ViewModel；`:gomoku` 有 `GomokuViewModel`） |
| `gui/`（界面层） | Purple | `BaseAircraftActivity`、`PrivacyPolicyAcceptActivity`、`OnboardingActivity`、`LaunchActivity`、`MainActivity`、`GameHudScreen`、`MandatoryUpdateActivity`、`HistoryActivity`、`SettingsActivity`、`SettingsScreen`、`GameSettingsActivity`、`LanguageSettingsActivity`、`AboutAircraftActivity`、`AboutMeActivity`、`PrivacyPolicyActivity`、`DataPrivacyActivity`、`StarFieldView`、`FullscreenVideoOverlay`、`ThemedMessage`、`gui/dialogs/*`（`GameDialogContent`、`UpdateDialogs`） | 游戏/用户页面、导航、纯 Compose 界面（无 ViewBinding）、游戏/更新对话框内容、全屏教程/胜利视频覆盖层、主题化 Snackbar、强制更新拦截页（`ThemedAlertDialog`/`DialogCompose` 位于 `:foundation`；工具页面位于 `:developtools`） |
| `service/` | Pink | `MusicService`、`MusicBinder` | BGM/SFX 绑定服务（`FlashlightService` 位于 `:developtools`） |
| `providers/` | Gray | `DatabaseProvider` | 单例数据库提供者 |
| `developtools/` | Slate-blue | `DevTools.kt` 宿主桥接、`gui/`（15 个工具 Activity，含 `CardScanActivity` 和 `CameraScanActivity`，以及 `AppListActivity`、`AppListDialog`、`BaseAircraftActivity`、`ThemedMessage`、`dialogs/`（`DevDialogPalette`、`InfoDialogContent`））、`objectdetect/`（`Detection`、`ObjectDetector`、`YoloV8Detector`、`YuvFrameConverter`、`ObjectFrameAnalyzer`、`ObjectLabels` 本地化名称、`DetectionTuning`，以及 `YoloPostProcess` 中的纯 letterbox/解码/NMS/平滑数学逻辑）、`viewmodel/`（14 个工具 ViewModel + 2 个 UiState 文件，以及 `CaptureReadiness`/`StillCaptureGate` 静帧捕获规则）、`data/`（`ImageDetails`、`BannerDetails`、`BankCard`、`BankCardDetails`、`BankCardSlotDecoder`、`CardScan`、`CardAiReply`、`BenchStore`、`ScanMetrics`、`ContactsRepository`、`ChinaPhoneNumber`、`EmailAddress`、`LogSettings`）、`repository/`（`ApiDebugRepository`、`ApiHistoryStore`、`InMemoryApiHistoryStore`）、`service/`（`FlashlightService`）、`ui/`（`FormFactorPreviews`、`WideScreen`）、`utils/`（`DeveloperMode`、按变体拆分的 `DebugTools`、`DevPrefs`、`DevUrls`、`DataUriUtils`、`FilePickerHelper`、`CardAiReader`/`GemmaCardReader` 包装、`CardMarks`、`IdCardPreprocessor`、`ImagePreprocessor`、`ImageQuality`、`apidebug/`（`ApiRequestValidator`、`CurlParser`、`HeaderValidator`）） | 全部开发者/实用工具页面与入口门禁、日志、历史契约、银行卡/身份证扫描管线（提示词 + 回复校验）以及基于 OpenCV DNN 的 601 类 YOLOv8n 实时目标检测；设备端模型引擎/设置来自 `:ondeviceai`；宿主接线通过 `DevTools` |
| `ondeviceai/` | Violet | `data/OnDeviceAiModelStore.kt` + `data/ModelDownloader.kt` + `data/CardAiModelCatalog.kt`（基于 `assets/modelconfig.json` 的模型目录、发现、导入/下载/删除/切换、偏好、`ModelCapabilities`）、`data/ChatStore.kt`（采样配置 + 偏好中的纯文本历史）、`utils/GemmaOnDeviceReader.kt`（LiteRT-LM 引擎）、`utils/AiPrefs.kt`、`utils/OnDeviceAiHost.kt`（生成图片的宿主桥接）、`gui/`（`BaseOnDeviceAiActivity`、`OnDeviceAiSettingsActivity`、`OnDeviceAiChatActivity`、`ChatConfigDialog`、`ChatHistoryPanel`、`ThemedMessage`）、`viewmodel/`（`OnDeviceAiSettingsViewModel`、`OnDeviceAiChatViewModel`）、`ui/WideScreen.kt`、`skill/`（`ChatSkill`、`SkillMarkdown`、`SkillRegistry`、`qrcode/`（`QrCodeGenerator`、`QrCodeToolSet`、`QrCodeSkill`、`QrCodeDecoder`）、`flashlight/`（`FlashlightSkill`、`FlashlightToolSet`））、共享的 `:foundation` Compose 主题、对话框和 `AppLog` | 可复用的设备端视觉模型引擎、侧载/下载 `.litertlm` 模型管理、带采样/系统提示词设置的本地 AI 聊天页面、设备端聊天历史、作为不可信聊天上下文的本地二维码解码，以及 `SKILL.md` 驱动的二维码/手电筒工具；与 `:supperbanner` 一样自包含，当前作为项目依赖被 `:app`、`:developtools` 和 `:gomoku` 使用（不发布 maven 包），永不依赖 `:app`/`:developtools` |
| `gomoku/` | Teal | `engine/`（`Board`/`BoardGeometry`、`Model`、`PatternTable`、`Rules`、`OpeningBook`/`Openings`、`SearchEngine`/`DifficultySettings`/`SearchResult`、`ThreatSearch`、`SearchUtils`、`ModelMoveSelector`）、`game/`（`GomokuSession`、`GomokuStore`/`PrefsGomokuStore`、`GomokuSettings`、`PointsCalculator`、`GomokuRecord`）、`ai/`（`GomokuModelAdvisor`/`DisabledGomokuModelAdvisor`、`OnDeviceGomokuAdvisor`、`buildGomokuPrompt`/`parseModelMove`）、`ui/`（`GomokuScreen`、`GomokuHistoryScreen`、`GomokuViewModel`、`GomokuUiState`、`WideScreen`）、`gui/`（`GomokuActivity`、`GomokuHistoryActivity`、`BaseGomokuActivity`） | 自包含的人机 15×15 五子棋库（无禁手/连珠规则、带静态搜索/VCF/VCT 的搜索引擎、可选的本地模型对手与强制着法旁路、积分与本地对局历史），由 `:app` 使用（不发布 maven 包）；依赖 `:foundation` 和 `:ondeviceai`，永不依赖 `:app` |
| `NFCTools/` | Amber | `emv/`（TLV、APDU、PDOL profiles、Track 2、Luhn、`EmvCardReader`、`CardInfo`/`CardBrand`/`Expiry`、`ReadResult`）、`nfc/`（reader-mode 标签源、IsoDep 传输、可用性检测、`SecureClipboard`）、`tag/`（NDEF 解析、`TagMessage`/`TagRecord`/`TagDraft`/`TagMode`/`TagResults`、`TagReader`、`TagWriter` + `TagWritePolicy`、`TagLanguages`、`TagViewModel`）、`ui/`（`NfcCardScreen`/`NfcCardViewModel`、`NfcTagScreen`、`NfcComponents`）、`gui/`（`NfcCardActivity`、`NfcTagActivity`、`BaseNfcActivity`）、`utils/`（`NfcPrefs`） | NFC 银行卡读取（PAN + 有效期、遮罩/显示、60 秒敏感剪贴板、相机扫描兜底）以及面向 NTAG 类标签的链接/文本 NDEF 读写；自包含模块，由 `:developtools` 使用（不发布 maven 包） |
| `utils/` | Light green | `ScreenUtils`、`BitmapUtils`、`HallOfHeroesNameUtils`、`CrashReporter`、`GameInterruptionShield` | 屏幕尺寸、位图工具、名称格式化、故障安全的 Crashlytics 门面（面包屑 + 非致命记录，Firebase 缺失时安全空操作）、战斗免打扰盾（工具辅助位于 `:developtools`；运行时日志开关位于 `:foundation` 的 `AppLog`） |

### 仓库目录

```text
.
├── .agents/skills/       # 仓库使用的 Agent 技能
├── .codebuddy/skills/    # CodeBuddy 使用的 Agent 技能
├── AGENTS.md             # 项目开发约定
├── LICENSE               # MITNC-1.1
├── README.md             # 英文说明
├── README.zh-CN.md       # 简体中文说明
├── skills-lock.json      # Agent 技能来源与版本锁定
├── foundation/           # 共享日志、Compose 主题、对话框工具与五语言字符串资源
├── app/                  # 游戏和用户页面
├── developtools/         # 开发者和实用工具
├── ondeviceai/           # 设备端 AI 库
├── NFCTools/             # NFC 读卡和标签工具库
├── gomoku/               # 人机五子棋库
├── richtexteditor/       # 富文本编辑器库
├── supperbanner/         # 横幅组件库
├── build-logic/          # Gradle convention plugins
├── docs/                 # 架构图、模块计划和集成文档
└── gradle/               # Version catalog 与 Gradle wrapper 配置
```

各模块的 Kotlin 源码在 `src/main/java`，Robolectric 测试在 `src/test`，设备测试在 `src/androidTest`。`developtools/src/debug` 和 `src/release` 分别提供开发工具的 `DebugTools` 实现。`foundation` 包含共享的 `AppLog`、Compose 主题（`ui/theme/AircraftTheme.kt`）、对话框工具（`ui/dialogs/DialogCompose.kt`、`ui/dialogs/ThemedAlertDialog.kt`）和五种语言的字符串资源，并附带 `checkFoundationLogUsage`、`checkFoundationStringUsage` 校验任务。

### 关键边界

- `GameCoreView` 在专用渲染线程中处理游戏循环、碰撞、计时和关卡推进。UI 线程通过 `gameCommands` 提交游戏操作；`post {}` 只用于回调 UI 线程。
- `MainActivity` 有意将 Compose `GameHudOverlay` 叠放在 `AndroidView` 托管的 `GameCoreView` 上。Canvas 绘制的 HUD 也继续保留。教程视频、剧情引导、节日问候和胜利视频以覆盖层形式依次接管启动流程。
- `:developtools` 不直接访问 `:app` 的 Room 数据库；API 历史通过 `ApiHistoryStore` 接口存取。
- 游戏进度通过 `PlayerGameDataDao.replaceForPlayer()` 保存。写入完成后再结束 Activity。
- 银行卡和身份证 OCR 文本、卡号、有效期及用户提供的卡片图像不得写入日志、持久化数据、上传内容或测试样本。
- `:ondeviceai` 模型在替换前需通过 LiteRT 元数据和配置中的 SHA-256 校验；卡片识别提示词和回复校验留在 `:developtools`。
- `:NFCTools` 只读取银行卡 PAN 和有效期，默认遮罩卡号，并通过敏感剪贴板复制；NDEF 写入在执行前检查标签状态、容量和覆盖确认。
- `:gomoku` 由 `:app` 设置页调用（位于设置 › 支援与工具 › 手电筒下方），不依赖 `:app`；`GomokuViewModel` 驱动纯 Kotlin 搜索引擎与 `GomokuSession`，开启本地模型设置后先由 `ModelMoveSelector` 处理强制取胜/挡点，其余走棋通过 `:ondeviceai` 的聊天模型在候选点中选择，失败或非法回复回退搜索引擎；积分与最近 30 局记录保存在 `gomoku_prefs`。
- 聊天图片中的二维码只在本地解码，不自动打开链接或执行内容；解码文本作为不可信数据传入提示词，该轮不启用技能、工具或设备动作回退，并随会话保存和重放。

## 功能

### 游戏

- 自定义 30 FPS `SurfaceView` 游戏循环、自动射击、敌机和 Boss 战。
- 十个限时战斗关卡。每关达到击杀目标后进入 Boss 战，计时在 Boss 战期间暂停。
- 红包火箭、医疗包、护盾和时间冻结道具。
- 关卡开始前的剧情引导：首次进入第一关、每关推进后以及首启教程视频结束后，暂停游戏并显示 `story_1`…`story_10` 剧情卡；可在游戏设置中用 `story_enabled` 关闭（默认开启），首启教程视频尚未播放时暂不显示。
- 首次进入第一关时播放可跳过的教程视频（只播放一次），通关十个关卡后播放不可跳过的胜利庆祝视频并打开英雄榜；两者共用基于 Media3 ExoPlayer 的 `FullscreenVideoOverlay`。
- 农历春节、端午和中秋当天，在剧情引导结束后于游戏界面显示五秒节日问候（按设备农历日期判断，闰月不计）。
- Room 保存玩家进度和排行榜。继续游戏恢复关卡、累计击杀数和飞机选择，不恢复原场景、生命值、剩余时间或屏幕对象。

### 开发工具与 AI

- API 调试和请求历史、二维码扫描/生成、富文本编辑、图片详情、PDF 阅读、设备信息、联系人浏览、手电筒和开发者设置。
- 银行卡和身份证扫描使用设备端 ML Kit OCR 与 OpenCV 图像预处理；识别无法确认时可调用本地视觉模型。
- 本地模型管理支持导入、下载、校验、切换、更新和删除 `.litertlm` 文件；已安装的模型与目录中登记的 SHA-256 不一致时会提示更新，更新过程显示下载进度，新版本校验通过后才替换旧文件；中断的下载只在该版本仍为目录当前版本时才会续传。
- 本地聊天支持文本和图片输入、采样设置、会话保存，以及二维码和手电筒技能。
- `:developtools` 的工具页面由开发者入口保护；Release 中可通过关于页版本号的八次点击解锁。

### 五子棋

- 人机 15×15 五子棋，支持无禁手（双方五子及以上连珠即胜）和连珠规则（黑棋必须恰好五连，禁止长连、四四、三三，禁手判负）。
- 三档难度：简单（深度 2）、普通（深度 4–6，含 VCF/VCT）、困难（深度 8–12，PVS+VCF+VCT）；可选择执黑或执白。
- 支持不限次数悔棋（可设置禁止悔棋）、暂停/重开/认输、慢棋提醒（30 秒提示，60 秒振动并提醒，之后每 30 秒一次，不判负）、积分与最近 30 局本地历史；对局中保持屏幕常亮，暂停和后台时间不计入计时，进程被杀后可恢复当前对局。
- 可选“本地模型走棋”：开启且已安装设备端聊天模型时由本地模型在强候选点中选点，必胜/必挡等强制着法仍由战术逻辑处理，模型无法给出合法着法时回退内置搜索引擎。
- 入口位于设置 › 支援与工具 › 手电筒下方。

### NFC

- 银行卡读取使用 Android Reader Mode 和只读 EMV/APDU 流程；读取 PAN 与有效期，不写入卡片。
- NDEF 标签支持读取链接/文本并写入一条链接或文本记录。其他记录只显示类型和长度；只打开 `http` 与 `https` 链接。

## 主题与语言

应用提供绿色、蓝色、紫色、黄色、红色和 Dynamic 六种主题。主题即时生效并保存在本地；Dynamic 使用 Material You 的主色。字符串资源由 `:foundation` 统一管理，提供五种语言：

- 英语：`values/`
- 英语（英国）：`values-en-rGB/`
- 简体中文：`values-zh/`
- 繁体中文（台湾）：`values-zh-rTW/`
- 繁体中文（香港）：`values-zh-rHK/`

## 关卡

| 关卡 | 时限 | 击杀目标 | 每行敌机 | Boss HP |
| --- | ---: | ---: | ---: | ---: |
| 1 | 300 秒 | 100 | 6 | 1,000 |
| 2 | 280 秒 | 110 | 7 | 1,100 |
| 3 | 260 秒 | 120 | 8 | 1,200 |
| 4 | 240 秒 | 130 | 9 | 1,300 |
| 5 | 220 秒 | 140 | 10 | 1,400 |
| 6 | 200 秒 | 150 | 11 | 1,500 |
| 7 | 180 秒 | 160 | 12 | 1,600 |
| 8 | 160 秒 | 170 | 13 | 1,700 |
| 9 | 140 秒 | 180 | 14 | 1,800 |
| 10 | 120 秒 | 190 | 15 | 1,900 |

## 测试

`:gomoku` 的单元测试分为纯 JVM 与 Robolectric 两类：

- 纯 JVM：`BoardTest`（落子/悔棋后的哈希、邻接与评分，棋型表，胜负线）、`RulesTest`（无禁手与连珠的长连/四四/三三及递归假三判定）、`OpeningBookTest`（开局库对称变换与已验证条目）、`SearchTest`（中心开局、取胜/挡五、活四与证明标记、难度/随机模式与深度 1 静态搜索双四）、`ModelMoveSelectorTest`（强制取胜/挡点与候选点）、`GomokuSessionTest`（胜负、不限次数悔棋、暂停/后台计时、慢棋提醒等级、思考时间、认输、快照恢复与损坏快照拒绝）、`PointsTest`（基础分、10 秒内快棋加分、悔棋扣分上限 3、四舍五入与积分下限）、`GomokuModelAdvisorTest`（提示词与坐标解析）、`OnDeviceGomokuAdvisorTest`（委托、候选点提示词、采样配置、回复解析/拒绝与关闭）。
- Robolectric：`GomokuStoreTest`（默认设置、损坏配置回退、最近 30 局裁剪、非法记录过滤、本地模型开关）、`GomokuViewModelTest`（设置持久化、过期 AI 结果丢弃、连珠禁手判负、后台/暂停排除计时、进程重建恢复、认输只记录一次、禁用悔棋、本地模型选点/回退/强制挡点、候选点传递、模型异常与非法落点回退），以及 Compose 页面测试 `GomokuScreenTest`、`GomokuHistoryScreenTest`（`@Config(sdk = [34], qualifiers = "w420dp-h2000dp")`、`@GraphicsMode(NATIVE)`；覆盖仅对局中保持亮屏）。
- 设备测试：`gomoku/src/androidTest` 的 `GomokuActivityTest` 使用模块内直接启动的 `ScreensTestSupport`，并在 `@Before` 清空 `gomoku_prefs`，覆盖开始对局与落子、暂停/继续、认输、历史页和离开确认。CI 的 `instrumented` 任务目前只运行 `:app` 和 `:developtools` 的设备测试，`:gomoku:connectedDebugAndroidTest` 需在本地设备或模拟器上执行。

各模块的详细测试覆盖见英文版 README 的 [测试章节](README.md#tests)。

## 构建要求

- 版本：`1.8.2`（`versionCode` 49）
- Android Studio Meerkat（2024.3.1）或更新版本
- JDK 17，使用仓库自带的 Gradle wrapper（Gradle 9.9.3）
- Compile SDK 37.1，Min SDK 33，Target SDK 37
- 依赖版本集中在 `gradle/libs.versions.toml`
- Android SDK 路径可在 `local.properties` 中配置

常用命令（在仓库根目录执行）：

```bash
./gradlew assembleDebug lintDebug testDebugUnitTest
./gradlew :app:testDebugUnitTest --tests "com.young.aircraft.ui.GameCoreViewFormulaTest"
./gradlew :developtools:testDebugUnitTest
./gradlew :gomoku:testDebugUnitTest
./gradlew :gomoku:testDebugUnitTest --tests "com.young.gomoku.engine.SearchTest"
./gradlew :gomoku:testDebugUnitTest --tests "com.young.gomoku.ui.GomokuViewModelTest"
./gradlew :app:checkAppLogUsage
./gradlew :foundation:checkFoundationStringUsage
./gradlew :app:connectedDebugAndroidTest
./gradlew :developtools:connectedDebugAndroidTest
./gradlew :gomoku:connectedDebugAndroidTest
./gradlew clean

# 五子棋模块构建（:gomoku 是被 :app 使用的库，不是可安装 APK）
./gradlew :gomoku:assembleDebug       # 构建五子棋库
./gradlew :gomoku:assembleRelease     # 构建 AAR（未配置 maven-publish）
./gradlew :gomoku:lintDebug           # lint，依赖 :foundation:checkFoundationStringUsage
```

`:gomoku` 使用 `aircraft.android.library` + `aircraft.android.compose` convention（Compile SDK 37.1、Min SDK 33、Java 17），依赖 `:foundation` 和 `:ondeviceai`，不发布 maven 包，`consumer-rules.pro` 有意留空；单元测试开启 `testOptions.unitTests.isIncludeAndroidResources = true`。由于 `:app` 通过 `implementation(project(":gomoku"))` 引入五子棋，完整应用请用 `./gradlew :app:assembleDebug` 或在 Android Studio 运行配置中构建。

`--tests` 应限定在具体模块的测试任务上；仓库根任务不会匹配 `:app` 或 `:gomoku` 中的测试类。连接设备测试需要 Android 设备或模拟器。CI 配置见 `.github/workflows/android.yml`。

Release 构建需要仓库根目录的 `keystore.properties`。构建会自动生成 `app-update.json`，不要手工编辑。Release APK 启用 R8 与资源压缩。

## 获取项目

```bash
git clone https://github.com/tobecrazy/Aircraft.git
cd Aircraft
```

然后用 Android Studio 打开项目、同步 Gradle，并运行到 Android 设备或模拟器。

## 许可证

[![许可证：MITNC-1.1](https://img.shields.io/badge/License-MITNC--1.1-red.svg)](LICENSE)

本项目采用定制的 [MITNC-1.1 许可证](LICENSE)（"MIT + No Capture License"）。它属于 source-available 定制许可证，不是 OSI 批准的开源许可证：许可证明确保留文本与数据挖掘权利，并不向"排除方"（即其 AI 模型对合法研究进行不对称限制、或以专属渠道限制前沿模型能力开放的组织，定义见第 2 节）授予许可；独立第三方的正常使用、修改与分发不受影响。

第三方组件仍遵循其各自的许可证。
