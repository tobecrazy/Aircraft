# NFCTools：Android NFC 读取银行卡信息 · 实现 Plan

> 状态：待 Review（已合并 v1 / v2 / v3 全部决策）
> 目标：通过 NFC 读取实体银行卡的**卡号 + 有效期**，支持一键复制；NFC 失败时降级到现有 OCR。

---

## 1. 范围与决策记录

| 项 | 结论 |
|---|---|
| 读取内容 | 仅**卡号（PAN）+ 有效期**；不解析持卡人姓名，不涉及 CVV/CVC |
| 成功标准 | PAN 通过 Luhn 校验，**且**拿到有效期；缺任何一项视为失败 |
| 支持卡范围 | 大中华区：内地、港澳台，以及外资银行在中国发行的卡 |
| 模块名 | `NFCTools`（单模块，内部分包） |
| UI | 放在 NFCTools 内（Compose） |
| 入口 | 放在 `developtools` 模块，由其依赖并注册 NFCTools |
| 降级 | NFC 失败后可调用现有 OCR 流程 |
| 复制 | 一键复制；"复制全部"= 卡号与有效期**换行分隔** |
| minSdk | 沿用工程当前配置，NFCTools 不单独设置 |
| 用途定位 | 仅做卡号/有效期录入与复制，**不做支付/交易** |

---

## 2. 能力边界（先对齐预期）

| 项 | 说明 |
|---|---|
| 能读到 | 卡号、有效期、卡组织/应用 AID |
| 读不到 | CVV/CVC（卡背面）、PIN、完整磁条数据（动态 CVC3 ≠ 卡背 CVV） |
| 适用卡 | 支持非接触（闪付 / QuickPass / PayWave / PayPass）的**实体卡** |
| 不适用 | 手机里的 Apple Pay / Google Pay（返回的是 DPAN 令牌号，不是真卡号） |
| 不稳定点 | 部分国内银联卡 / 发卡行会限制记录读取，不返回 PAN 或要求特定 PDOL，**必须真机多卡验证** |
| 明确不支持 | 八达通（FeliCa）、悠游卡 / 一卡通 / 交通联合卡（Mifare 或私有协议）、社保卡等非 EMV 卡 |

结论：NFC 作为主路径，失败时回落 OCR，而不是唯一方案。

---

## 3. 技术原理（EMV 非接触读卡）

```
IsoDep.connect()
 → SELECT PPSE ("2PAY.SYS.DDF01")      获取卡上支持的 AID 列表（含优先级）
 → SELECT AID                          选择应用，取 FCI（含 PDOL 9F38）
 → GET PROCESSING OPTIONS (GPO)        带 PDOL 数据，取 AIP + AFL
 → READ RECORD（按 AFL 遍历）          解析 TLV，提取 PAN / 有效期
```

### 3.1 关键 APDU

| 步骤 | APDU |
|---|---|
| SELECT PPSE | `00 A4 04 00 0E 32 50 41 59 2E 53 59 53 2E 44 44 46 30 31 00` |
| SELECT AID | `00 A4 04 00 <Lc> <AID> 00` |
| GPO（PDOL 为空） | `80 A8 00 00 02 83 00 00` |
| GPO（带 PDOL） | `80 A8 00 00 <Lc> 83 <len> <PDOL 数据> 00` |
| READ RECORD | `00 B2 <rec#> <(SFI<<3)\|0x04> 00` |
| 状态字 | `90 00` 成功；`61 xx` → `00 C0 00 00 xx`；`6C xx` → 用正确 Le 重发 |

### 3.2 关键 TLV Tag

| Tag | 含义 | 备注 |
|---|---|---|
| `5A` | PAN | 有则直接用，末尾 `F` 为填充 |
| `57` | Track2 Equivalent | 格式 `PAN D YYMM 服务码…`，`D` 为分隔符 |
| `9F6B` | Track2 Data（Mastercard） | 解析方式同 `57` |
| `5F24` | 有效期 YYMMDD | 取前 4 位 YYMM |
| `9F38` | PDOL | 用来构造 GPO 数据 |
| `94` / `82` / `77` / `80` / `4F` / `87` | AFL / AIP / GPO 响应模板 / Format1 响应 / AID / 应用优先级 | GPO 响应有 Format1(`80`) 与 Format2(`77`) 两种 |

### 3.3 PDOL 默认值（只读场景）

按 PDOL 声明的 tag + 长度逐项填充：

- `9F66` TTQ：`27 00 00 00`
- `9F1A` 终端国家码 / `5F2A` 交易币种：按 profile（见 5.3）
- `9A` 交易日期：当前日期（BCD, YYMMDD）
- `9F37` 不可预知数：随机字节
- 金额 `9F02` / `9F03` 及其他未知 tag：全 0 补足长度

---

## 4. 模块设计

### 4.1 依赖方向

```
:app ──► :developtools ──► :NFCTools
                │
                └────────► OCR 模块（现有，卡片识别）
```

- **NFCTools 不依赖 OCR 模块**，避免双向耦合；降级通过回调交给宿主（developtools）。
- developtools 负责：注册入口、接 NFCTools 的"改用 OCR"事件、把 OCR 结果回填到 NFCTools 结果页。

### 4.2 目录结构

```
:NFCTools
├─ emv/        （纯 Kotlin，不依赖 Android，可 JVM 单测）
│   ├─ Tlv.kt, TlvParser.kt
│   ├─ Apdu.kt, ApduResponse.kt        SW 解析，处理 61xx / 6Cxx
│   ├─ PdolBuilder.kt, TerminalProfile.kt
│   ├─ Track2Parser.kt, Luhn.kt
│   ├─ EmvCardReader.kt                读卡状态机，依赖 Transceiver 接口
│   └─ CardInfo.kt, CardBrand.kt
├─ nfc/        （Android 适配）
│   ├─ NfcAvailability.kt              Unsupported / Disabled / Enabled
│   ├─ NfcTagSource.kt                 enableReaderMode → Flow<Tag>
│   ├─ IsoDepTransceiver.kt
│   └─ SecureClipboard.kt
└─ ui/         （Compose）
    ├─ NfcCardViewModel.kt
    └─ NfcCardScreen.kt
```

`Transceiver { suspend fun transceive(cmd: ByteArray): ByteArray }` 抽成接口，EMV 逻辑可用录制的 APDU 响应做纯 JVM 单测。

### 4.3 对外 API

```kotlin
enum class CardSource { NFC, OCR }

data class CardInfo(
    val pan: String,
    val expiry: Expiry?,
    val brand: CardBrand = CardBrand.Unknown,   // OCR 路径可能识别不出
    val aid: String? = null,                    // 仅 NFC 有
    val source: CardSource,
) {
    val maskedPan: String        // 6222 **** **** 7890
    val panDigits: String        // 复制用，无空格
    val expiryMmYy: String?      // "12/28"
}

sealed interface NfcReadState {
    data object Unsupported : NfcReadState
    data object Disabled : NfcReadState
    data object Waiting : NfcReadState
    data object Reading : NfcReadState
    data class Success(val card: CardInfo) : NfcReadState
    data class Failure(val reason: NfcFailure) : NfcReadState
}

@Composable
fun NfcCardToolScreen(
    onFallbackToOcr: () -> Unit,        // 宿主负责跳转 OCR
    onBack: () -> Unit,
    ocrResult: CardInfo? = null,        // OCR 成功后宿主回填，复用同一个结果/复制页
)
```

---

## 5. Android 侧实现要点

### 5.1 Manifest（写在 NFCTools 自己的 AndroidManifest，合并进 app）

```xml
<uses-permission android:name="android.permission.NFC" />
<uses-feature android:name="android.hardware.nfc" android:required="false" />
```

`required=false`：不把无 NFC 设备排除在应用市场之外，运行时降级。

### 5.2 读卡入口：Reader Mode（不用 Foreground Dispatch）

```kotlin
nfcAdapter.enableReaderMode(
    activity,
    { tag -> trySend(tag) },                       // 回调在 Binder 线程，立即切到协程
    NfcAdapter.FLAG_READER_NFC_A or
    NfcAdapter.FLAG_READER_NFC_B or
    NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK,
    null
)
```

- 不会触发系统默认 Tag 分发 / 弹窗，可跳过 NDEF 检测，读取更快。
- **不开 NFC-F**，天然忽略八达通等 FeliCa 卡。
- 生命周期：用 `repeatOnLifecycle(RESUMED)` 收集 `NfcTagSource.tags()`，进入前台自动 enable、离开自动 `disableReaderMode`，不手写 `onResume/onPause`。
- `IsoDep.get(tag)` → `setTimeout(5000)` → `connect()`；**所有 transceive 放 `Dispatchers.IO`**。

### 5.3 minSdk 与 API 差异

- 构建配置（`minSdk` / `compileSdk` / Kotlin / Compose 版本）沿用工程现有设置；工程已有 convention plugin 或版本目录则直接复用。
- 受 minSdk 影响的 API 全部用 `Build.VERSION.SDK_INT` 判断：`EXTRA_IS_SENSITIVE`（33+）、`clearPrimaryClip`（28+，低版本用覆盖空内容兜底）。

### 5.4 错误分类

| 异常 / 情况 | 用户提示 |
|---|---|
| `TagLostException` | 卡片移开太早，请贴稳 |
| `IOException`（超时） | 读取超时，请重试 |
| 非 IsoDep | 该卡不支持非接触读取 |
| PPSE 失败且兜底 AID 全失败 | 卡片未开通闪付或不支持 |
| 读到卡但缺 PAN 或有效期 | 发卡行限制读取 |

---

## 6. 大中华区卡适配策略

### 6.1 按卡组织（AID）覆盖，不按地区拦截

BIN 前缀看不出发卡地区，精确判断需要维护 BIN 表，成本高且易过期。因此**不做硬拦截**，只保证下列品牌在大中华区发行的卡可读：

| 品牌 | AID 前缀 | 说明 |
|---|---|---|
| 银联 | `A000000333` | 内地主力（借记 `…010101` / 贷记 `…010102` / 准贷记 `…010103`）；港澳台也有银联卡 |
| Visa | `A000000003`（如 `A0000000031010`） | 港澳台及外资银行在内地发行的卡 |
| Mastercard | `A000000004`（如 `A0000000041010`） | 同上 |
| JCB | `A000000065`（如 `A0000000651010`） | 台湾、港澳较常见 |
| Amex | `A000000025`（如 `A00000002501`） | |
| Diners / Discover（D-PAS） | `A000000152` | 优先级低，P0 看样卡决定是否保留 |

PPSE 失败时，用上述 AID 作为兜底探测列表；具体 AID 以 P0 抓包结果补充。

### 6.2 双标卡

PPSE 可能返回多个 AID（带优先级 `87`）。按优先级依次尝试，**第一个拿到完整 PAN + 有效期的就返回**。

### 6.3 PDOL 终端参数 profile 轮换

| profile | 国家码 `9F1A` | 币种 `5F2A` |
|---|---|---|
| CN（默认） | `0156` | `0156` |
| HK | `0344` | `0344` |
| TW | `0158` | `0901` |
| MO | `0446` | `0446` |

GPO 返回非 `9000` 时，**重新 SELECT AID** 再换 profile 重试，一般两三轮内收敛。

### 6.4 数据来源优先级

1. GPO 响应本身（Visa qVSDC 常直接带 `57`）
2. 按 AFL 遍历 READ RECORD（Mastercard 的 Track2 可能在 `9F6B`）

PAN 与有效期可能分散在不同记录里，读取时做**累积合并**，两者齐了就停，最后 Luhn 校验。

---

## 7. 降级到 OCR

NFCTools 只发出"改用 OCR"事件，由 developtools 跳转到现有 OCR 流程；OCR 结果映射为 `CardInfo(source = OCR)` 后通过 `ocrResult` 回填，**复用同一套结果页与复制逻辑**。

| 场景 | 行为 |
|---|---|
| 设备无 NFC 硬件 | 直接说明原因，OCR 按钮作为主操作 |
| NFC 未开启 | 引导去系统 NFC 设置（`Settings.ACTION_NFC_SETTINGS`），同时保留 OCR 按钮 |
| 非 EMV 卡 / 无支付应用 | 提示卡型不支持，显示 OCR 按钮 |
| 读到卡但缺 PAN 或有效期 | 视为失败，显示 OCR 按钮 |
| 掉卡 / 超时 | 提示"请贴稳后重试"；**连续 2 次失败**后突出 OCR 按钮 |

> 当前按"只提供入口、由用户点击"设计，不做自动跳转，避免用户调整卡位时页面突然切换。如需特定场景自动跳转，只需修改此表。

OCR 返回的数据同样遵守第 9 节安全约束（不写日志、不落盘、不进 `SavedState`）。

---

## 8. 一键复制

### 8.1 交互

结果页提供三个动作：

- 复制卡号（无空格）
- 复制有效期（`MM/YY`）
- 复制全部（两行）：

```
6222021234567890123
12/28
```

卡号默认掩码展示，带「显示 / 隐藏」切换；复制始终复制明文。

### 8.2 剪贴板风险与对策

```kotlin
object SecureClipboard {
    fun copy(context: Context, label: String, text: String) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        val clip = ClipData.newPlainText(label, text)
        if (Build.VERSION.SDK_INT >= 33) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)   // 系统不在预览浮层里显示内容
            }
        }
        cm.setPrimaryClip(clip)
    }

    fun clear(context: Context) {
        val cm = context.getSystemService(ClipboardManager::class.java)
        if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip()
        else cm.setPrimaryClip(ClipData.newPlainText("", ""))
    }
}
```

- 复制后 Snackbar 提示"已复制，60 秒后自动清除"，到时调用 `clear`（用主线程 `Handler.postDelayed`，不依赖 ViewModel 存活）。
- 局限：Android 10+ 后台应用无法读取剪贴板，无法校验"当前剪贴板是否仍是我们写入的内容"，只能到点直接清；属于可接受的取舍。
- 低于 API 33 时没有敏感标记，仅靠自动清除兜底。

---

## 9. 安全与合规（硬性约束）

- 读卡前**明确告知并获用户同意**；隐私政策补充银行卡信息条款（金融账户信息属敏感个人信息）。
- PAN **不落盘、不进日志、不进崩溃上报**；Release 构建禁用 APDU 日志；Debug 日志中 PAN 只保留前 6 后 4。
- UI 默认掩码展示；页面加 `FLAG_SECURE` 防截屏。
- 内存中用 `ByteArray` / `CharArray` 处理，用完 `fill(0)`；`CardInfo` 不进可序列化的 `SavedState`。
- 只在用户主动触发、页面处于前台时读取；不做后台读取。
- 若读到的卡号需上传后端：必须走 TLS，并与后端对齐是否真的需要完整卡号（能用掩码 / token 就不传明文）。当前设计为**仅本地展示 + 复制**。

---

## 10. 里程碑

| 阶段 | 内容 | 验收 |
|---|---|---|
| **P0 摸底**（1–2 天） | 用 NFC 抓包工具对样卡抓 APDU：内地银联借记/贷记、双标卡、外资行内地卡、港澳卡、台湾卡 | 兼容矩阵：各卡是否返回 PAN / 有效期，所用 AID、PDOL、读取路径 |
| **P1 `NFCTools/emv`**（2–3 天） | TLV、APDU、PDOL profile、Track2、Luhn、读卡状态机；用 P0 真实响应做单测 | 纯 JVM 单测通过，覆盖双标卡、profile 回退、数据分散在多条记录 |
| **P2 Android 接入**（1–2 天） | Reader Mode、IsoDepTransceiver、ViewModel、结果页 | 真机贴卡出结果 |
| **P3 复制与体验**（1–2 天） | SecureClipboard、掩码切换、错误文案、不支持卡型提示 | 复制可用，60 秒后自动清除 |
| **P3b 集成**（约 1 天） | developtools 入口、OCR 降级回调、OCR 结果回填结果页 | 完整链路：入口 → NFC → 失败 → OCR → 结果 / 复制 |
| **P4 合规收尾**（1 天） | 授权提示与隐私文案、日志治理、`FLAG_SECURE`、混淆规则 | 安全 checklist 通过 |
| **P5 真机矩阵**（约 2 天） | ≥ 3 个品牌手机 × P0 样卡 | 成功率、平均耗时统计 |

P0 的矩阵结果直接决定 PDOL 适配表与"读不到 PAN"的降级比例，建议**先于写代码完成**。

---

## 11. 测试策略

- **单测（JVM）**：TLV 嵌套 / 长格式长度 / 多字节 tag、Track2 带 `F` 填充、GPO Format1 与 Format2、`61xx` / `6Cxx` 处理、AFL 解析边界、Luhn、PDOL 构造。
- **Fake Transceiver**：脚本化 APDU 响应，覆盖「PPSE 失败 → 兜底 AID」「双标卡多 AID」「profile 回退」「无 PAN」「中途掉卡」。
- **真机**：模拟器无法测 NFC；记录不同机型天线位置差异，UI 给出贴卡位置提示。
- **性能**：目标单次读取 < 1.5 s（典型 5–8 次 APDU 往返）。

---

## 12. 风险与应对

| 风险 | 应对 |
|---|---|
| 部分国内银联卡不返回 PAN / 有效期，或要求特殊 PDOL | P0 先摸底；失败回落 OCR；必要时按 AID 加 PDOL 适配表 |
| 不同手机 NFC 天线位置、灵敏度差异 | UI 引导 + 重试；测试矩阵覆盖主流机型 |
| 敏感金融信息合规风险 | 第 9 节作为硬性要求，上线前走一次合规 review |
| 剪贴板被其他应用 / 输入法读取 | 敏感标记（API 33+）+ 60 秒自动清除 + 复制前提示 |
| minSdk 较低时部分保护不可用 | 以 `SDK_INT` 判断降级，仅靠自动清除兜底 |

---

## 13. 待补充信息（用于完成 P3b）

要把集成代码写准，还需要两处现状：

1. developtools 现在用 **Navigation 路由**还是 **Activity 跳转**注册各个工具入口。
2. 现有 OCR 的**调用入口**和**返回结果形式**（回调、`ActivityResult`，还是 Flow）。

补充后可继续产出：`NFCTools/emv` 的 Kotlin 骨架（`TlvParser`、`PdolBuilder`、`EmvCardReader`）、单测样例，以及 developtools 集成代码。