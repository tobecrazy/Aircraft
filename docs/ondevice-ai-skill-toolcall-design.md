# 端侧 AI Chat 加载 Skill（工具调用）— 整体设计

> 状态：设计稿，未改代码。
> 目标：在 `:ondeviceai` 的聊天页加载 `QRCodeSKILL.md`，由模型通过 tool call 生成二维码。
> 参考资产：`ondeviceai/src/main/assets/QRCodeSKILL.md`。

## 0. 先核对过的 API 事实（litertlm-android 0.20.0）

用 `javap` 直接读 AAR 里 `classes.jar` 的签名，避免按文档猜：

| 能力 | 实际签名 | 结论 |
| --- | --- | --- |
| 会话配置 | `ConversationConfig(systemInstruction: Contents?, initialMessages: List<Message>, tools: List<ToolProvider>, samplerConfig, automaticToolCalling: Boolean, …)` | 系统提示、历史、工具三者可在建会话时一次给全 |
| 工具声明 | `interface ToolSet` + `@Tool(description)` + `@ToolParam(description)` + `ToolKt.tool(ToolSet): ToolProvider` | skill 的工具就是一个 `ToolSet` 实现 |
| 流式 | `Conversation.sendMessageAsync(Contents, …): Flow<Message>` | 与需求一致，现有 `GemmaOnDeviceReader.chat()` 已在用 |
| 消息 | `Message.role/contents/toolCalls`，`Role.{SYSTEM,USER,MODEL,TOOL}`，`Content.ToolResponse` | 能识别工具调用消息，不必解析文本 |
| 强制调用 | `ToolChoice.{Auto,Required,None,ForcedFunction,AllowedTools}` | 可选兜底：只允许/强制某个工具 |
| 模型能力 | `ModelInfo.Llm.supportsFunctionCalling()` | **这就是“有 tool call 才加载”的判据**，不用维护白名单 |
| 自动化 | `ConversationConfig.automaticToolCalling` | 显式传 `true`，不要依赖默认值 |

## 1. 与需求描述的四处偏差（都是刻意为之）

| 需求写法 | 设计改为 | 原因 |
| --- | --- | --- |
| 新增 `LlmChatEngine` 封装 | **不新增类**，在现有 `GemmaOnDeviceReader` 上加 `skills` 参数 | 该类已具备后台线程、`Mutex`、GPU→GPU/CPU 回退、`sendMessageAsync` 流式；再包一层会同时持有两个 `Engine`（native 内存翻倍，模型加载两次） |
| 工具回调把 `Bitmap` 挂到消息 | 挂 **`qrContent: String`**，气泡按内容重建 Bitmap | 历史持久化、旋转重建、内存回收都简单；`Bitmap` 无法安全存进 `ChatStore` |
| `ChatViewModel.allSkills` 注册即可 | 同样注册，但**是否可选由模型能力决定**：`supportsFunctionCalling()` 为 false 的模型上 chip 置灰 | 否则用户会在纯聊天模型上反复点一个永远不会生效的开关 |
| 提示词里写死“二维码 Skill” | 从 `assets/QRCodeSKILL.md` 解析 frontmatter + 正文，作为 `instruction` 注入 | 新增 skill 只加一个 md + 一个 `ChatSkill` 实现，不改 prompt 拼接逻辑 |

## 2. 结构

```
ondeviceai/src/main/
├─ assets/QRCodeSKILL.md                 （已有：frontmatter + 指令正文）
├─ java/…/skill/
│   ├─ ChatSkill.kt                      id / name / description / instruction / buildTools / isSupported
│   ├─ SkillMarkdown.kt                  解析 --- frontmatter ---，返回 name/description/body
│   ├─ SkillRegistry.kt                  内置 skill 列表（当前只有 QrCodeSkill）
│   └─ qrcode/
│       ├─ QrCodeSkill.kt                读取 asset，实现 ChatSkill
│       ├─ QrCodeToolSet.kt              @Tool generateQrCode(content)
│       └─ QrCodeGenerator.kt            ZXing 编码（独立于 :developtools）
└─ java/…/viewmodel/OnDeviceAiChatViewModel.kt   启用集合、注入、事件回流、兜底
```

依赖：`ondeviceai/build.gradle.kts` 增加 `implementation(libs.zxing)`（版本已在 catalog，3.5.4）。
**不复用** `:developtools` 的 `QRCodeToolActivity`：`:ondeviceai` 不允许反向依赖 `:developtools`（AGENTS.md 的模块约束）。

## 3. Skill 抽象

```kotlin
interface ChatSkill {
    val id: String                 // "qrcode"，进 conversationKey
    val name: String               // 展示用
    val description: String        // chip 的副标题/提示
    /** 注入 system prompt 的正文；由 SKILL.md 解析得到，不是硬编码。 */
    val instruction: String
    /** 该 skill 的工具；每次会话新建，带事件回调。 */
    fun buildTools(sink: SkillEventSink): List<ToolProvider>
    /** 模型能力门控：无 tool calling 的模型不显示/不启用。 */
    fun isSupported(model: ModelCapabilities): Boolean
}

fun interface SkillEventSink {
    /** 在工具线程回调，实现方必须线程安全（VM 用 StateFlow.update 即可）。 */
    fun onQrCode(content: String)
}
```

注册：`SkillRegistry.all: List<ChatSkill>`，`OnDeviceAiChatViewModel` 只读它；新增 skill = 加 md + 加实现 + 在 `all` 里加一行。

## 4. 二维码 Skill 与工具

`QrCodeSkill` 启动时读 `assets/QRCodeSKILL.md`（约 600 字节），解析出 frontmatter 的 `name/description`，正文进 `instruction`；解析失败时退化为“整个文件正文”，不让聊天页崩溃。

```kotlin
class QrCodeToolSet(
    private val generator: QrCodeGenerator,
    private val sink: SkillEventSink,
) : ToolSet {
    @Tool(description = "Generate a QR code from the exact text the user gave. Call only when the content is already known.")
    fun generateQrCode(
        @ToolParam(description = "Exact text or URL to encode. Do not rewrite, translate or add characters.")
        content: String,
    ): String {
        val bytes = content.trim().toByteArray(Charsets.UTF_8)
        if (bytes.isEmpty()) return "error: empty content"
        if (bytes.size > QrCodeGenerator.MAX_BYTES) return "error: content too long"
        sink.onQrCode(content)   // 原样传出，不 trim 内容本身
        return "success"
    }
}
```

- 返回字面量 `success` / `error: <原因>` 必须与 SKILL.md 的措辞对上（正文里写的是 success/error）。
- 容量判据：UTF-8 字节数 ≤ `MAX_BYTES = 900`（ECC-M、512 px 下可扫的保守值；QR v40 理论上限约 2331 字节，但不值得追）。
- 生成发生在 UI 侧（`remember(content)`），工具线程不分配 Bitmap；渲染失败时气泡显示“二维码生成失败”，不吞掉文本回复。

## 5. 一次发送的数据流

```
用户输入 ──► VM.send()
  ├ 组装 systemPrompt = config.systemPrompt + 已启用 skill 的 instruction
  ├ tools = 已启用 skill 的 buildTools(sink)
  ├ effectiveTemperature = min(config.temperature, 0.3)   // 有 skill 时
  └ engine.chat(prompt, image, config, history, resetContext, skills)
        └ ConversationConfig(
              systemInstruction = systemPrompt,
              initialMessages   = history.map{…},
              tools             = tools,
              automaticToolCalling = true,
              samplerConfig     = 有效采样参数,
              maxOutputToken    = config.maxTokens)
            └ sendMessageAsync(contents).collect { msg ->
                  msg.contents 里的 Content.Text → 追加到气泡
                  msg.toolCalls               → 只记名字/数量（不记参数）
              }

工具线程: generateQrCode(content) → sink.onQrCode(content)
  └ VM: 给“正在流式生成的那条消息”置 qrContent（replyTurnId 由 VM 持有）
  └ Compose: remember(qrContent) { QrCodeGenerator.encode(it) } → Image()
```

## 6. 开关与重建

- UI：`ChatTopBar` 下方一行 `FilterChip`（`LazyRow`，方便以后多 skill）。
  - 可用：`checked = id in enabledSkills`；点击 → `toggleSkill(id)`。
  - 不可用（模型不支持工具）：置灰 + `SupportingText` 说明，不弹窗。
  - 生成中禁用，避免边解码边重建会话。
- `toggleSkill`：更新集合 → `pendingContextReset = true` → 下一条消息按新配置重建 `Conversation`。
- `ChatConfig.conversationKey()` 追加 `skills.sorted()` 与**有效**温度，保证开关变化一定触发重建。
- 是否把“技能开关”持久化：**不持久化**（属于临时实验态），重启回到关闭；避免用户下次打开聊天时模型突然开始调工具。

## 7. 失败与回退

| 情况 | 行为 |
| --- | --- |
| 模型 `supportsFunctionCalling() == false` | chip 置灰；即使已勾选也不注入 tools（避免 native 报错） |
| 模型该调工具却不调（小模型常见） | 回复结束后做一次**严格兜底匹配**：仅在 skill 开启、本条消息还没生成二维码、且用户输入匹配 `^(生成|创建|make|create|generate)?\s*(二维码|qr\s*code)\s*[:：]?\s*(.+)$` 时，直接 `onQrCode(capture)`；捕获内容还要排除问句词（怎么/如何/how/什么） |
| 工具返回 error（内容过长/为空） | 模型据 SKILL.md 自行解释；气泡不显示二维码 |
| 工具执行抛异常 | 引擎侧可能中断本轮：捕获后提示“工具执行失败”，关闭该 skill 并重建会话 |
| GPU 初始化失败 | 复用现有 `BACKEND_COMBINATIONS` 回退，无需新增逻辑 |
| 用户中途停止 | 现有 `cancelProcess()`；已生成的 `qrContent` 保留在消息上 |

兜底是**确定性**的：不猜内容、不补全、只作用于明确的“二维码+内容”句式；命中计数进 trace（不含内容）。

## 8. 模型准入（关键决策点）

现状：`OnDeviceAiModelStore.usableModels()` 只接受 `ModelProblem == null`，而 `problemOf()` 对**非视觉**模型返回 `NO_VISION`。也就是说：

- `FunctionGemma-270m` 这类**纯文本、支持工具调用**的模型，会被扫描器的视觉门槛直接挡掉，聊天页也选不到；
- catalog 里的 Gemma 4 / LFM3-VL / MiniCPM-V 都是视觉模型，其 `supportsFunctionCalling()` 需要实测（未知）。

两种方案：

| 方案 | 改动 | 代价 |
| --- | --- | --- |
| A（推荐）拆分“可用性”与“能力” | `problemOf` 只保留结构性错误（NOT_LLM/UNREADABLE）；新增 `capabilitiesOf(model) = (vision, tools)`；`usableModels()` 继续要求 vision（扫描器不变），新增 `chatModels()` 只要求 LLM 可读；聊天页取 `chatModels()` | 改动集中在 store + reader 的 `loadEngine`（按用途取列表）；文本模型打开图片消息需禁用附图 |
| B 先不动 | skill 只在“视觉 + 支持工具”的模型上可用；没有这种模型时装了 FunctionGemma 也看不到 | 零改动，但很可能今天就没有可用模型，功能等于不可用 |

建议按 A 实施，但**分两步**：先做 P1（不碰 store，用现有视觉模型验证链路），再做 P2（放开纯文本工具模型）。

## 9. 实施分期

| 阶段 | 内容 | 验收 |
| --- | --- | --- |
| P1 | Skill 抽象 + `SkillMarkdown` + `QrCodeSkill` + `QrCodeToolSet` + `QrCodeGenerator` + chip + 注入 system prompt/tools + qrContent 渲染 + 兜底匹配 | 单元测试全绿；有 tool-calling 视觉模型时，说“生成二维码 https://x.y”能出码；开关关闭时 system prompt 不含 skill 文本 |
| P2 | `chatModels()` 与能力拆分，允许纯文本工具模型参与聊天；附图按钮在有图模型时可用 | FunctionGemma-270m 可被选中并触发工具 |
| P3 | `qrContent` 持久化到 `ChatMessageRecord`（旧会话兼容），历史打开后重建二维码 | 杀进程重进，历史里的二维码仍在 |

## 10. 测试

| 层 | 用例 |
| --- | --- |
| `SkillMarkdownTest` | 正常 frontmatter；无 frontmatter（整篇当正文）；缺 name；CRLF |
| `QrCodeGeneratorTest`（Robolectric） | 正常内容返回 512×512；超 `MAX_BYTES` 返回 null；中文/URL 一字不差 |
| `QrCodeToolSetTest` | 超长 → `error:` 前缀；空 → error；正常 → `success` 且 sink 收到**原文**（含前后空格的数量断言） |
| `ChatPromptAssemblyTest` | 两个 skill 拼接顺序稳定；关闭的 skill 不出现；总长度不超 `MAX_SYSTEM_PROMPT_CHARS` 预算 |
| `OnDeviceAiChatViewModelTest` | 开关触发 `resetContext`；工具事件落到流式消息；兜底匹配只在无工具调用时触发一次；问句不触发；开关关不注入 tools |
| 设备 | 三个模型各发一次“生成二维码 <url>”，记录是否调用成功、首 token 时延 |

## 11. 隐私与埋点

- 工具参数（用户要编码的内容）**不写日志**；trace 只记 `skill=qrcode called=true/false chars=<长度>`。
- 二维码内容本身就是用户输入，可能含链接参数；与聊天文本同等对待，不额外落盘（P3 持久化时随会话一起存，沿用现有 `ChatStore` 的本地存储）。
- 工具执行失败只记异常类名。

## 12. 待确认

1. 模型准入走 A 还是 B？（A 才能用 FunctionGemma；B 零改动但可能没有可用模型）
2. 兜底匹配默认开还是默认关？（建议默认开，仅限明确句式）
3. 技能开关是否持久化？（建议不持久化）

## 13. 实施状态（P1 / P2 已完成）

已落地：

- `skill/ChatSkill.kt`、`SkillMarkdown.kt`、`SkillRegistry.kt`
- `skill/qrcode/`：`QrCodeSkill`（读 `assets/QRCodeSKILL.md`）、`QrCodeToolSet`、`ZxingQrCodeGenerator`
- `ChatToolset(key, providers)` 进 `OnDeviceAiChat.chat`；`ConversationConfig` 带 `tools` 与 `automaticToolCalling`
- VM：`enabledSkills`、`toggleSkill`、system prompt 合并、温度 0.3、`ChatTurn.qrContent`、兜底匹配
- UI：`SkillChipRow` + 气泡内二维码（按内容重建）+ 纯文本模型禁用附图 + 四语言文案
- P2：`ModelCapabilities`、`AiModelStore.chatModels()`、`capabilitiesOf()`；chat 可加载纯文本模型，scanner 仍只认视觉模型

验证：`:ondeviceai:testDebugUnitTest` 全绿（新增 `SkillMarkdownTest`、`QrCodeGeneratorTest`、VM 7 例、store 2 例）；`:ondeviceai:compileDebugAndroidTestKotlin` 与 `:app:compileDebugKotlin` 通过。

两个实施中发现、写回设计的事实：

1. **LiteRT-LM 0.20.0 是 Java 25 字节码**（class 69），JVM 单测（Java 17）连 `ToolSet` 都无法加载。因此工具类测试放 `androidTest`（`QrCodeToolSetTest`），JVM 只测纯逻辑（markdown 解析、ZXing 生成、prompt 拼接、兜底匹配）。
2. **工具类/方法必须是 public**：库按 Kotlin 名称反射生成 schema，`internal` 会被改名，模型将永远调不到。

**P3（已完成）**：`ChatMessageRecord` 增加 `qrContent`，序列化为可选的 `qr` 字段（缺省不写，旧会话读回 null）；`persistSession` / `openSession` 都保留“只有二维码、没有文本”的回合；历史打开后由气泡按内容重建图片。测试覆盖：存储往返、旧 JSON 兼容、会话恢复、空文本回合。

### P2.1 聊天模型独立选择（已完成）

- `AiPrefs.KEY_CHAT_AI_MODEL` 保存聊天自己的选择；`chatModels()` 排序 = 聊天已选 → 扫描器已选 → catalog → 名称。
- 聊天页在 skill chip 下方有一行模型选择（下拉），**仅当可用聊天模型 ≥ 2 时出现**；切换会置 `pendingContextReset`，下一条消息用新模型重建会话，选择持久化。
- 两套选择互不影响：可以把纯文本工具模型设给聊天、让扫描器继续用视觉模型；设置页的 “Use” 仍然只是扫描器选择。
- `AiModelStore.setChatModel` 只接受 `chatModels()` 里存在的文件，删除模型时两处选择都会被清掉。

### 真机验收（2026-12-06，SM-S9080 / Android 16）

模型：`gemma-4-E2B-it.litertlm`（CPU 后端，加载 0.42 s，推理 3.7 s）。

| 配置 | 观察 |
| --- | --- |
| `automaticToolCalling = false` | 流里出现 `role=MODEL toolCalls=1 names=generate_qr_code`，无文本；工具不会执行 |
| `automaticToolCalling = true` | 工具执行，sink 收到 `https://example.com/a?b=1`（25 字符，逐字一致），随后模型输出 31 字符文本；`toolCalls=` 在流里恒为 0（库内部消化） |

结论与设计修订：

1. **元数据不可作为门槛**：该模型 `supportsFunctionCalling() == false`，实际可用。原 P2 的 chip 门控（仅 metadata 为真才启用）已按方案 C 取消——只要有模型就允许开关 chip；模型不调用时由显式句式兜底生成二维码。
2. **工具名会被转成 snake_case**（`generateQrCode` → `generate_qr_code`），库内部按同一 schema 匹配，业务代码不需要处理。
3. **自动模式下看不到 tool-call 消息**，判断"模型是否调用"只能看 sink 是否收到内容；`ToolCallDiagnosticTest` 用 `AUTOMATIC_TOOL_CALLING = false` 保留了这个观测手段。
4. `QrToolCallAcceptanceTest` 在真机上通过（1 test, 0 failed, 0 ignored），断言 sink 收到的内容与用户原文一致。

### 如何在 release 包上验证工具调用

R8 会重命名 `ChatSkill` 等类，而验收用例要按名字构造它们，所以跑 release 验证需要两步临时调整：

1. `ondeviceai/consumer-rules.pro` 永久保留 `ToolSet` 实现、skill 公共 API、`GemmaOnDeviceReader`/`ChatToolset`/`ChatConfig`（前两项是反射契约，后三项让验收用例能按名构造）。
2. 临时在 `app/build.gradle.kts` 的 `android {}` 里加 `testBuildType = "release"`，然后：

```
./gradlew :app:assembleRelease :app:assembleReleaseAndroidTest -x :app:uploadCrashlyticsMappingFileRelease
adb uninstall com.young.aircraft && adb uninstall com.young.aircraft.test   # 签名不同，必须先卸
adb install app/build/outputs/apk/release/app-release.apk
adb install app/build/outputs/apk/androidTest/release/app-release-androidTest.apk
# 模型目录随卸载被清掉；release 包不可 run-as，用 adb push 或应用内导入恢复：
adb shell mkdir -p /sdcard/Android/data/com.young.aircraft/files
adb push ~/Downloads/gemma-4-E2B-it.litertlm /sdcard/Android/data/com.young.aircraft/files/
adb shell am instrument -w -e class com.young.aircraft.QrToolCallAcceptanceTest \
  com.young.aircraft.test/androidx.test.runner.AndroidJUnitRunner
adb logcat -d | grep ACCEPT   # 期望 tool-chars=25 matched=true
```

跑完把 `testBuildType` 改回去并重新 `assembleRelease`，交付包才与常规配置一致。release 包关闭了 `AiLog`，只能用测试里的 `ACCEPT` 输出和 `OK (1 test)` 判断结果。
