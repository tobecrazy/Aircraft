# Aircraft

[English](README.md) · 简体中文

Aircraft 是一款 Kotlin Android 纵向卷轴射击游戏，使用自定义 `SurfaceView` 和 Canvas 游戏循环。项目由 `:app` 和六个 Android 库模块组成，并通过 `build-logic` 中的 convention plugins 共享构建配置。

游戏包含首次启动隐私确认、四页引导、十个战斗关卡、独立的十关拼图模式、Boss 战和多种道具。项目还提供开发者工具、二维码、手电筒、PDF、富文本、NFC 银行卡读取和 NDEF 标签读写，以及本地银行卡和身份证识别功能。

## 下载

当前发布版本：**V1.8.1**

- [下载 APK](https://github.com/tobecrazy/Aircraft/releases/download/V1.8.1/app-release.apk)
- [所有发布版本](https://github.com/tobecrazy/Aircraft/releases)

## 演示

### 游戏

![Aircraft 游戏演示](demo.gif)

演示包含首次启动流程、主菜单、战斗、道具、Boss 战、拼图和常用工具界面。

### 设备端 AI

![设备端 AI 演示](demo1.gif)

`:ondeviceai` 管理本地 `.litertlm` 模型并提供本地聊天。银行卡和身份证扫描也可以在 OCR 无法确认结果时调用设备端视觉模型；聊天内容和模型推理保留在设备上。

- 模型管理：设备端 AI 模型页面（位于设置 › 支持与工具 › 二维码工具下方）可从 `modelconfig.json` 目录导入或下载 `.litertlm` 模型（Gemma 4 E4B/E2B/12B、LFM3-VL-2B、MiniCPM-V 4、Qwen3.5-2B-VL），续传目录当前版本对应的中断下载，带确认地切换模型，并一键删除；目录中的版本变化后会提示更新，在模型行显示下载进度，新版本通过 LiteRT 元数据和 SHA-256 校验后才替换旧文件。
- 本地聊天：流式回复、图片附件、停止生成、可调采样参数（最大 token 数、top-k、top-p、温度、CPU/GPU 加速）和系统提示词，会话保存在设备本地。图片附件中的二维码会在本地解码并显示在消息中，解码文本作为不可信数据传给模型，且该轮不启用技能、工具或设备动作回退。
- 扫描兜底：OCR 无法识别的银行卡或身份证图片交给设备端视觉模型，其回复仍需通过相同的校验后才能合并结果。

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
| `:NFCTools` | EMV 银行卡读取和 NDEF 标签读写 | 由 `:developtools` 调用，不依赖 `:app`；字符串由 `:foundation` 提供 |
| `:richtexteditor` | 可复用的 Android 富文本编辑 View | 独立 View 库，字符串由 `:foundation` 提供 |
| `:supperbanner` | 可复用的 ViewPager2 横幅轮播组件 | 独立 View 库，可发布为 `com.young:supperbanner` |
| `build-logic` | Android、Compose、日志和字符串检查等 Gradle convention plugins | 通过 included build 提供共享构建配置 |

### 仓库目录

```text
.
├── .agents/skills/       # 仓库使用的 Agent 技能
├── .codebuddy/skills/    # CodeBuddy 使用的 Agent 技能
├── AGENTS.md             # 项目开发约定
├── LICENSE               # MITNC-1.0
├── README.md             # 英文说明
├── README.zh-CN.md       # 简体中文说明
├── skills-lock.json      # Agent 技能来源与版本锁定
├── foundation/           # 共享日志、Compose 主题、对话框工具与五语言字符串资源
├── app/                  # 游戏和用户页面
├── developtools/         # 开发者和实用工具
├── ondeviceai/           # 设备端 AI 库
├── NFCTools/             # NFC 读卡和标签工具库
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
- 游戏进度通过 `PlayerGameDataDao.replaceForPlayer()` 保存。战斗和拼图存档会合并保留另一种模式的数据；保存完成后再结束 Activity。
- 银行卡和身份证 OCR 文本、卡号、有效期及用户提供的卡片图像不得写入日志、持久化数据、上传内容或测试样本。
- `:ondeviceai` 模型在替换前需通过 LiteRT 元数据和配置中的 SHA-256 校验；卡片识别提示词和回复校验留在 `:developtools`。
- `:NFCTools` 只读取银行卡 PAN 和有效期，默认遮罩卡号，并通过敏感剪贴板复制；NDEF 写入在执行前检查标签状态、容量和覆盖确认。
- 聊天图片中的二维码只在本地解码，不自动打开链接或执行内容；解码文本作为不可信数据传入提示词，该轮不启用技能、工具或设备动作回退，并随会话保存和重放。

## 功能

### 游戏

- 自定义 30 FPS `SurfaceView` 游戏循环、自动射击、敌机和 Boss 战。
- 十个限时战斗关卡。每关达到击杀目标后进入 Boss 战，计时在 Boss 战期间暂停。
- 红包火箭、医疗包、护盾和时间冻结道具。
- 独立的十关拖放拼图，支持缩放、自动吸附、提示和撤销；拼图从设置页面进入。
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

拼图难度分别为简单 `3×3`、普通 `4×4` 和困难 `5×5`。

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
./gradlew :app:checkAppLogUsage
./gradlew :foundation:checkFoundationStringUsage
./gradlew :app:connectedDebugAndroidTest
./gradlew :developtools:connectedDebugAndroidTest
./gradlew clean
```

`--tests` 应限定在具体模块的测试任务上；仓库根任务不会匹配 `:app` 中的测试类。连接设备测试需要 Android 设备或模拟器。CI 配置见 `.github/workflows/android.yml`。

Release 构建需要仓库根目录的 `keystore.properties`。构建会自动生成 `app-update.json`，不要手工编辑。Release APK 启用 R8 与资源压缩。

英文版 README 的 [测试章节](README.md#tests) 列出各模块的测试覆盖和设备测试说明。

## 获取项目

```bash
git clone https://github.com/tobecrazy/Aircraft.git
cd Aircraft
```

然后用 Android Studio 打开项目、同步 Gradle，并运行到 Android 设备或模拟器。

## 许可证

[![许可证：MITNC-1.0](https://img.shields.io/badge/License-MITNC--1.0-red.svg)](LICENSE)

本项目采用定制的 [MITNC-1.0 许可证](LICENSE)。该许可证不向 Anthropic, PBC 及其关联方、代表其行事的人员，以及由 Anthropic 运营的系统（包括 Claude 和 Claude Code）授予使用许可。因此，Anthropic 和 Claude 无权依据本许可证使用、复制、修改、训练、评估或以其他方式使用本项目及其内容。

MITNC-1.0 属于 source-available 定制许可证，不是 OSI 批准的开源许可证。第三方组件仍遵循其各自的许可证。