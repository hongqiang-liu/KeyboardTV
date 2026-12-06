# KeyboardTV 技术方案

| 项目 | 内容 |
|---|---|
| 文档版本 | v0.3（M2 已实现） |
| 日期 | 2026-12-06 |
| 目标平台 | Android TV / AOSP 电视盒子，Android 6.0+（minSdk 23） |
| 一期目标 | 遥控器输入数字/英文/符号 + 局域网扫码输入 |
| 二期目标 | 基础拼音输入（rime-ice 裁剪词库） |
| 项目性质 | 开源，GPL-3.0（LeanbackIME 派生文件保留 Apache-2.0 许可头） |

---

## 1. 背景与目标

电视端输入长期存在两个痛点：

1. 遥控器只有方向键和确认键，逐字母输入 URL、IP、密码非常低效；
2. 中文输入在电视上几乎不可用，而长文本（网盘地址、搜索词、账号）恰恰最需要中文。

本项目的思路是：**把“长文本输入”转移到手机上，把“短输入”留在遥控器上。**

### 1.1 产品目标

- **G1**：作为系统输入法在 AOSP Android TV 上可启用、可切换，标准 `EditText` 能唤起。
- **G2**：仅用遥控器完成数字、英文、常用符号输入和基础编辑。
- **G3**：电视显示二维码，手机浏览器扫码即可输入，无需安装手机 App；同一局域网内实时上屏。
- **G4**：完全离线、无 GMS 依赖、无云端中转、开源可审计。
- **G5**：二期在本地加入基础拼音输入，词库来自 rime-ice 的裁剪子集。

### 1.2 约束

- 只针对 AOSP 系电视/盒子；不做 Fire TV、厂商深度定制输入法适配。
- 手机端只提供网页，不提供原生 App，不引入蓝牙 HID、无障碍注入等方案。
- 一期不含中文拼音、语音、手写、云输入、跨网扫码。
- 目标 APK ≤ 5MB，无原生库，安装包保持轻量。

### 1.3 非目标

- 不支持 YouTube、Netflix 等**自绘键盘**的 App：这些 App 不调用系统 IME，任何第三方输入法都无法介入。
- 不做密码等敏感输入的扫码通道。
- 不做多用户、主题商店、输入统计、云同步。
- 不做跨网络（手机用流量）扫码；手机必须与电视在同一局域网。

### 1.4 参考 UI

仓库根目录 `docs/1-1726107667.png` 为视觉参考：深色圆角键、左侧扫码入口、数字区 + QWERTY + 功能列。该截图更像 App 内自绘键盘，本项目只借鉴视觉与信息结构，交互按遥控器 D-pad 重新设计。

---

## 2. 方案选型

### 2.1 候选方案

| 方案 | 说明 | 结论 |
|---|---|---|
| A. fork trime | 复用 Rime 引擎与输入连接层，改造触摸键盘为 TV 焦点键盘，加扫码模块 | 一期不采用：一期不需要中文引擎；trime UI 无 D-pad 焦点模型，原生构建重，APK 大 |
| B. fork AOSP LeanbackIME | 基于官方 TV 输入法，保留 D-pad 焦点/键盘/候选栏，替换语音为扫码 | **采用** |
| C. 完全自研 IME | 从零实现服务、键盘、焦点、编辑 | 备选：可控但重复造轮子，M0 风险更高 |
| D. 复用 TVKeyboard/TVRemoteIME | 现成扫码 IME | 不采用：仓库无 LICENSE，不能合法复用；仅作协议/交互参考 |

### 2.2 选型结论

一期以 **AOSP LeanbackIME** 为底座派生：

- 源码：`platform/packages/inputmethods/LeanbackIME`，Apache-2.0；
- 规模约 3400 行 Java，包含 `LeanbackImeService`、`LeanbackKeyboardController`、`LeanbackKeyboardContainer`、`LeanbackKeyboardView`；
- 服务层已重写 `onKeyDown/onKeyUp` 驱动键盘焦点，焦点按几何位置计算，适合遥控器；
- 自带候选栏、QWERTY/数字/符号布局、按键重复、长按、辅助功能事件；
- 无隐藏 API 依赖；上游使用 `Android.bp`，本项目改为 Gradle 工程（可参考 Apache-2.0 的 `keymapperorg/KeyMapperLeanbackKeyboard` 的构建文件，仅作构建参考）。

派生时需要：

- 将包名与应用 ID 从 `com.android.inputmethod.leanback` 改为本项目包名（占位：`com.keyboardtv.ime`）；
- M0 先禁用语音/联想/自动空格（不申请 `RECORD_AUDIO`），M1 再清理语音相关代码；
- 输入视图左侧增加二维码入口（M2 已接入扫码服务）；
- 保留 Apache-2.0 文件头，在 `NOTICE` 中注明来源。

> **M1 实现变更（2026-12-06）**：输入视图已替换为自研 `KeyboardSurface` + `TvInputController`，实现参考图的三栏布局与深色主题；LeanbackIME 的视图/语音代码暂时保留但不再使用，计划后续清理。服务仍为 `InputMethodService`，D-pad 方案不变。

### 2.3 与 trime / rime-ice 的关系

- **一期**：不引入 trime/librime，也不打包中文词库。
- **二期**：以 rime-ice 的 `cn_dicts` 为数据源，裁剪后供本地拼音引擎使用；若轻量引擎质量不达标，再切换为 librime（可复用 trime 的 JNI 构建）。
- **许可**：rime-ice 为 GPL-3.0。项目整体采用 GPL-3.0，派生自 Apache-2.0 的文件保留原许可头；这样一期二期不需要中途换许可证。

### 2.4 一期明确不采用的技术

| 技术 | 不采用原因 |
|---|---|
| Jetpack Compose | IME 窗口 + D-pad 焦点在传统 View 下更可控，减少兼容性调试 |
| WebView 渲染键盘 | 按键焦点、按键重复、输入法窗口生命周期都更难处理 |
| 无障碍服务注入 | 无法可靠覆盖自绘键盘，权限与商店政策风险高 |
| 蓝牙 HID | 电视端兼容性差，且需要手机侧额外实现/配对 |
| 云端中转 | 违背局域网、离线、无服务器的目标 |

---

## 3. 总体架构

### 3.1 架构图

```
┌────────────────────────── Android TV (AOSP) ──────────────────────────┐
│  任意 App 的 EditText                                                  │
│        ▲ commitText / deleteSurroundingText / sendKeyEvent             │
│        │                                                               │
│  TvImeService : InputMethodService                                     │
│   ├─ KeyboardController                                                 │
│   │    ├─ 焦点模型 / D-pad 导航 / 按键重复                              │
│   │    ├─ 键盘模式：ABC / 数字 / 符号 / URL                             │
│   │    └─ 候选栏（一期：URL 补全；二期：拼音候选）                      │
│   ├─ QrPanel                                                            │
│   │    ├─ ZXing 二维码                                                  │
│   │    ├─ 局域网地址 / 连接状态 / 最近上屏                              │
│   │    └─ 失败诊断 / 重试                                               │
│   └─ LanBridge                                                          │
│        ├─ NanoHTTPD：静态页面 + 健康检查                                │
│        ├─ NanoWSD：WebSocket 文本/按键/动作                             │
│        ├─ SessionToken：128-bit 配对码                                  │
│        └─ NetworkAddress：IPv4 枚举与优先级                             │
│              ▲ HTTP GET /          ▲ WS /ws?t=...                     │
└──────────────┼────────────────────────┼────────────────────────────────┘
               │                        │
        ┌──────┴────────────────────────┴──────┐
        │ 手机浏览器（无需安装，扫码即用）        │
        │ 输入框 / 发送 / 退格 / 回车 / 方向键    │
        └────────────────────────────────────────┘
```

### 3.2 模块职责

| 模块 | 职责 | 关键类（建议） |
|---|---|---|
| IME 服务 | 生命周期、`EditorInfo` 解析、输入连接、模式策略、服务启停 | `TvImeService` |
| 键盘控制器 | D-pad 焦点、按键分发、模式切换、提示与动作 | `KeyboardSurface`、`TvInputController` |
| 二维码面板 | 生成/刷新二维码、地址与连接状态展示、返回键盘 | `QrPanelView` |
| 局域网桥接 | HTTP/WS 服务、token 校验、会话与客户端管理、消息解析 | `LanBridge`、`HttpServer`、`WsSession` |
| 网络地址 | 枚举可用 IPv4、选择二维码主地址、生成 URL | `NetworkAddress` |
| 输入执行 | 把协议消息映射为 `InputConnection` 操作 | `InputDispatcher` |
| 引导页 | 启用输入法说明、adb 命令、测试输入框、版本/许可 | `GuideActivity` |
| 手机网页 | 输入、编辑动作、连接状态、自动重连 | `assets/web/*` |

### 3.3 建议目录结构

```
KeyboardTV/
├─ app/
│  ├─ build.gradle.kts
│  └─ src/main/
│     ├─ AndroidManifest.xml
│     ├─ java/com/keyboardtv/ime/
│     │  ├─ service/TvImeService.kt            # IME 服务 + 顶部提示条
│     │  ├─ keyboard/KeyboardSurface.kt        # 三栏深色键盘、焦点、绘制
│     │  ├─ keyboard/TvKeyboardLayout.kt       # 键位定义（字母/符号/数字/功能）
│     │  ├─ keyboard/TvInputController.kt      # InputConnection、模式、Shift、动作
│     │  ├─ keyboard/TvKey.kt                  # 键模型
│     │  ├─ input/EditorInfoUtils.kt           # 输入类型/动作文案
│     │  ├─ qr/QrCodeGenerator.kt              # ZXing 二维码
│     │  ├─ qr/QrPanelView.kt                  # 扫码面板
│     │  ├─ lan/LanBridge.kt                   # 服务生命周期/token/IP
│     │  ├─ lan/TvHttpServer.kt                # HTTP + WebSocket
│     │  ├─ lan/InputSink.kt                   # 输入操作接口
│     │  ├─ lan/NetworkAddress.kt              # IPv4 发现
│     │  ├─ KeyboardController.java            # 旧 LeanbackIME 控制器（未使用，待清理）
│     │  ├─ KeyboardContainer.java             # 旧视图容器（未使用，待清理）
│     │  ├─ ui/GuideActivity.kt
│     │  └─ settings/AppPrefs.kt               # 计划中
│     ├─ assets/web/index.html
│     ├─ assets/web/style.css
│     ├─ assets/web/app.js
│     ├─ res/layout/activity_guide.xml
│     └─ res/xml/method.xml
├─ docs/technical-design.md
├─ tools/                         # 二期词库转换脚本
└─ README.md
```

---

## 4. 输入法客户端设计

### 4.1 服务生命周期

| 回调 | M1 动作 |
|---|---|
| `onCreateInputView` | 创建顶部提示条 + `KeyboardSurface` + `TvInputController`；`requestFocus` |
| `onStartInput` | 保存 `EditorInfo`；重置模式/Shift；更新动作键文案与提示 |
| `onStartInputView` | 初始焦点（字母 `k` / 数字 `5`）；刷新提示 |
| `onKeyDown/onKeyUp` | 方向键移动焦点；OK 在 up 时提交；退格/Back 特殊处理 |
| `onFinishInputView` | 停止 `LanBridge`、隐藏扫码面板、清理提示回调 |
| `onDestroy` | 停止 `LanBridge` 与控制器引用 |

M2 已加入 `LanBridge` 启停、二维码状态刷新与手机输入。

其它约定：

- `onEvaluateFullscreenMode()` 恒返回 `false`，避免 TV 横屏下触发全屏提取编辑界面。
- `onEvaluateInputViewShown()` 恒返回 `true`，不因外接硬件键盘而隐藏。
- `onShowInputRequested()` 返回 `true`，保证输入框聚焦即显示。
- 不在日志中打印用户输入内容。

### 4.2 键盘布局与模式

M1 按参考图实现为**三栏 + 顶部提示条**：

- 左：二维码入口（M2 已接入）、3×4 数字区（`1–9`、`.com`、`0`、`@`）；
- 中：7×4 字母区（`abcdefg` / `hijklmn` / `opqrstu` / `vwxyz` + `←` `→`）；
- 右：2×4 功能列（Shift / 收起键盘；`中/英` / 退格；`123.!` / `开始`（跨两行）；`空格`）；
- 顶：蓝色提示条（默认“遥控器输入 · 扫码输入将在 M2 接入”，中英/密码/扫码时切换提示）。

模式：

| 模式 | 内容 | 进入方式 |
|---|---|---|
| `LETTERS` | 7 列字母 + 数字区常驻 | 默认 |
| `SYMBOLS` | 7 列符号 + 数字区常驻 | `123.!` / `ABC` 切换 |

说明：

- 键盘为自绘 `KeyboardSurface`，焦点按几何最近键计算；二维码面板、数字区、字母区、功能列全部可达。
- 初始焦点默认落在字母 `k`（与参考图一致）；数字类输入框初始焦点落在数字 `5`。
- 按键字号随键宽缩放；键高约 48–64dp（按屏幕宽度计算，限制在 36–80dp）。
- `中/英` 在 M1 只显示“二期支持”提示，拼音输入在二期接入。
- 旧 LeanbackIME 的 11×5 视图代码保留但未使用，计划后续清理。

### 4.3 D-pad 交互

| 输入 | M1 行为 |
|---|---|
| `DPAD_UP/DOWN/LEFT/RIGHT` | 在二维码面板、数字区、字母区、功能列之间移动焦点 |
| `DPAD_CENTER` / `ENTER` | 在 key up 时触发当前键（避免长按重复提交） |
| `BACK` | 符号模式先回到字母；字母模式交给系统收起输入法 |
| 按住退格/方向键 | 沿用系统重复事件逐次删除/移动；M1 不实现自定义计时 |
| 焦点移动 | 几何最近键 + 重叠加权；无动画阻塞 |

M1 的按键重复依赖 `KeyEvent.repeatCount`，未实现自定义长按计时。

### 4.4 按键到输入操作

| 按键 | 实现 |
|---|---|
| 字母/数字/符号/空格 | `commitText(text, 1)` |
| 退格 | API 24+：`deleteSurroundingTextInCodePoints(1, 0)`；失败时 `sendDownUpKeyEvents(KEYCODE_DEL)` |
| 左右移动 | `sendDownUpKeyEvents(KEYCODE_DPAD_LEFT/RIGHT)` |
| 回车/动作 | 优先 `performEditorAction(actionId)`；多行输入框提交 `\n`；否则 `sendDownUpKeyEvents(KEYCODE_ENTER)` |
| 清空（手机端） | 读取光标前后各最多 10000 字符，`deleteSurroundingText(before, after)` |
| 隐藏键盘（手机端） | `requestHideSelf(0)` |
| 扫码 | 切换 `QrPanel`，不产生文本 |

所有 `InputConnection` 操作在主线程执行；每次消息处理前重新获取 `getCurrentInputConnection()`，为空时返回错误，不缓存连接。

### 4.5 `inputType` 策略

> M1 已实现：数字类输入初始焦点落在 `5`；密码类显示“密码请用遥控器输入”；动作键按 `imeOptions` 显示文案。下表其余策略在 M2/后续完善。

| `EditorInfo.inputType` | 初始布局 | 扫码 | 回车行为 |
|---|---|---|---|
| `TYPE_CLASS_NUMBER` / `PHONE` / `DATETIME` | `NUMBERS` | 允许 | `DONE` 或 `NEXT` |
| `TYPE_CLASS_TEXT` + `VARIATION_URI` / `EMAIL_ADDRESS` / `WEB_EDIT_TEXT` | `URL` | 允许，且默认焦点放在扫码键 | `GO` / `SEARCH` |
| `VARIATION_PASSWORD` / `VISIBLE_PASSWORD` / `WEB_PASSWORD` | `ABC` | **禁用** | `DONE` |
| `TYPE_CLASS_TEXT` + `MULTI_LINE` | `ABC` | 允许 | 插入换行 |
| 其它文本 | `ABC` | 允许 | 按 `imeOptions` 显示“搜索/前往/完成/发送/下一项” |

补充：

- 密码框禁用扫码时，`LanBridge` 立即停止并断开所有客户端，面板显示“当前输入框不支持扫码，请用遥控器输入”。
- `imeOptions` 含 `IME_FLAG_NO_EXTRACT_UI` 时保持普通布局。
- 不读取、不记录输入框已有内容，除非“清空”动作需要。

### 4.6 UI 规范

| 元素 | 规格 |
|---|---|
| 背景 | `#0E0E10` |
| 普通键 | `#1F1F22`，圆角约 7dp |
| 焦点键 | `#3B82F6` 填充，文字白色 |
| 主文字 | `#EDEDF0`，随键宽缩放（单字约 18–22sp） |
| 次要文字 | `#B8BDC5`，二维码说明/提示文字 |
| 键盘高度 | 约屏幕高度 45%，四行键 + 顶部提示条 |
| 边距 | 内容水平居中，两侧留白随屏幕宽度自适应 |
| 提示条 | 高 40dp，蓝色 `#4A9EFF`，左侧扫码图标 + 居中文本 |

- 顶部提示条显示：`遥控器输入 · 扫码输入将在 M2 接入` / `中文输入将在二期支持` / `密码请用遥控器输入` / `扫码输入将在 M2 接入`。
- 不复制截图的语音提示；语音能力一期移除。
- 使用矢量图标（二维码、退格、回车、Shift、符号），避免多套密度位图。

### 4.7 二维码面板

**M2 状态**：左侧二维码入口打开全屏扫码面板；面板显示 ZXing 二维码、URL、连接状态、最近上屏与返回提示。按 OK/Back 或点击面板返回键盘。

- 触发：扫码键；或 URL/邮箱输入框获得焦点且输入框为空时，默认选中扫码键（不自动全屏弹出）。
- 布局：二维码居中（约 320dp），下方显示 `http://<ip>:<port>/?t=<token>`、连接状态、已连接台数、最近一次上屏文本（截断 40 字）。
- 状态：
  - `可扫码`：显示二维码；
  - `手机已连接`：显示台数，二维码保留；
  - `无网络`：不显示二维码，提示“请先连接 Wi-Fi 或有线网络”；
  - `端口被占用`：显示重试按钮；
  - `当前输入框不支持扫码`：密码框场景。
- 焦点默认落在“返回键盘”，`BACK` 也返回键盘。
- 二维码使用 ZXing `QRCodeWriter` 生成 512×512 位图，白底黑码，留 4 模块静区；每次会话/地址变化时重建。

### 4.8 主页与状态

- 声明 `LEANBACK_LAUNCHER`，电视桌面可见；启动后停留在产品主页，不自动弹出键盘。
- 主页结构：
  1. 品牌 Hero：图标、名称、定位语、当前输入法状态；
  2. 主操作：打开输入法设置（状态未启用时提示启用）；
  3. 快速开始、功能、试用、隐私四张卡片；
  4. 试用输入框 + “唤起键盘”按钮；
  5. 版本号从 `PackageInfo` 动态读取，GPL-3.0 许可说明。
- 状态判断：`InputMethodManager.enabledInputMethodList` + `Settings.Secure.DEFAULT_INPUT_METHOD`，区分“当前输入法 / 已启用未选中 / 未启用”。
- 不再展示 adb 命令、构建里程碑等调试信息；D-pad 初始焦点落在主操作按钮。

---

## 5. 局域网桥接设计

### 5.1 服务组成

| 组件 | 选型 | 说明 |
|---|---|---|
| HTTP 服务 | NanoHTTPD 2.3.1 | 提供内置页面、健康检查、404 |
| WebSocket | nanohttpd-websocket 2.3.1 | 与 HTTP 同端口，路径 `/ws` |
| 二维码 | ZXing core 3.5.x | 仅生成位图，不引入 Android Embedded |
| JSON | `org.json`（Android 内置） | 避免额外依赖 |
| 并发 | 线程 + 主线程 Handler | 网络线程只解析，UI/InputConnection 回主线程 |

- 默认端口 `38001`；被占用时依次尝试 `38002–38100`。当前不持久化端口，每次服务启动重新尝试。
- 服务 `bind 0.0.0.0`，仅监听局域网；不申请额外网络权限（`INTERNET` 为普通权限）。
- 页面与 WS 使用同一端口，减少防火墙/路由器变量。

### 5.2 生命周期与状态机

```
STOPPED ──start()──► STARTING ──成功──► RUNNING
   ▲                    │失败              │
   │                    ▼                  │stop()
   └────────────── ERROR ◄─────────────────┘
```

- `onStartInputView` 且输入框允许扫码 → `start()`。
- `onFinishInputView` → 立即 `stop()`；页面断开，重新显示输入视图后以同一 token 重启并自动重连。
- 密码框 → 立即 `stop()` 并断开客户端。
- `onDestroy` → 立即 `stop()`。
- `start()/stop()` 必须幂等；重复调用不产生新线程/新端口。
- WebSocket 关闭码：正常关闭 `1000`，服务停止 `1001`，协议错误 `4400`，token 无效 `4401`，禁止 `4403`，客户端过多 `4429`，内部错误 `1011`。

### 5.3 会话与 token

- 每次 IME 服务创建时生成 128-bit 随机 token（`SecureRandom`），32 字符十六进制，便于放进 URL/二维码。
- token 在 IME 服务生命周期内保持不变，服务停止/重启不轮换；IME 进程重启时轮换。
- 页面 URL：`http://<ip>:<port>/?t=<token>`；WebSocket：`ws://<ip>:<port>/ws?t=<token>`。
- 校验使用常量时间比较（`MessageDigest.isEqual`）。
- token 不写入日志、不持久化到磁盘。
- 不额外做账号/密码；token 即配对码，适用于家庭局域网。

### 5.4 地址发现与二维码

- 优先使用 `ConnectivityManager` 当前活动网络 + `LinkProperties` 获取 IPv4；
- 兜底枚举 `NetworkInterface`，过滤 loopback、down、非站点本地地址（10/8、172.16/12、192.168/16）；
- 同时收集 Wi-Fi 与以太网地址，二维码使用“主地址”，面板列出全部可用地址，供扫码失败时手动输入；
- 仅支持 IPv4 二维码；若只有 IPv6，面板提示“当前网络仅 IPv6，暂不支持”；
- 手机与电视不同网段、路由器开启 AP 隔离时，页面会超时；面板提示检查“同一局域网/AP 隔离”。

### 5.5 HTTP 接口

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/` 或 `/index.html` | 返回内置网页；校验 `t`，失败返回 `403` |
| GET | `/style.css`、`/app.js` | 静态资源；不含敏感数据，不校验 token |
| GET | `/health` | `{"ok":true,"version":"0.2.0"}`，不返回敏感信息 |
| GET | `/favicon.ico` | `204` |
| GET | `/ws`（Upgrade） | WebSocket 握手；校验 `t`，失败关闭 `4401` |
| 其它 | — | `404`，不提供文件系统访问 |

说明：页面本身不包含敏感数据，真正的访问控制点在 WebSocket；静态资源放行可以避免页面加载子资源时还要拼接 token 的复杂度。手机打开 `/?t=...` 后从 `location.search` 读取 token，再连接 `/ws?t=...`。

响应头：

```
Cache-Control: no-store
Referrer-Policy: no-referrer
X-Content-Type-Options: nosniff
Content-Security-Policy: default-src 'self'; connect-src 'self' ws:; img-src 'self' data:; style-src 'self'; script-src 'self'
```

- 页面从固定资源表读取（`assets/web`），不接受路径参数，杜绝目录穿越。
- 请求体上限 16KB；非 GET/Upgrade 请求返回 `405`。

### 5.6 WebSocket 协议

协议版本 `v = 1`。所有消息为 UTF-8 JSON 文本帧。

#### 客户端 → 电视

| `type` | 字段 | 说明 |
|---|---|---|
| `text` | `text`（≤ 16000 字符）、`id`（可选） | 在当前光标处提交文本 |
| `key` | `key`：`BACKSPACE`/`LEFT`/`RIGHT`/`ENTER`；`repeat`（1–20） | 执行编辑按键；`UP/DOWN/HOME/END` 预留给后续 |
| `action` | `action`：`ENTER`/`HIDE`/`CLEAR` | 编辑器动作 |
| `ping` | `ts` | 心跳 |

示例：

```json
{"v":1,"type":"text","id":"m1","text":"https://example.com/file.mkv"}
{"v":1,"type":"key","key":"BACKSPACE","repeat":3}
{"v":1,"type":"action","action":"ENTER"}
```

#### 电视 → 客户端

| `type` | 字段 | 说明 |
|---|---|---|
| `hello` | `serverVersion` | 连接成功；当前实现发送版本号，`editor` 信息在后续补充 |
| `ack` | `id`、`ok`、`error`（可选） | 消息处理结果 |
| `state` | `clients`、`imeVisible` | 连接数/可见状态 |
| `error` | `code`、`message` | 协议错误 |
| `pong` | `ts` | 心跳响应 |

示例：

```json
{"v":1,"type":"hello","serverVersion":"0.2.0"}
{"v":1,"type":"ack","id":"m1","ok":true}
```

#### 校验规则

- `v` 必须为 `1`，否则关闭 `4400`；
- `type` 必须为白名单，未知类型返回 `BAD_REQUEST`，不关闭连接；
- `text` 最大 16000 字符；超过返回 `TOO_LARGE`，不截断；
- `repeat` 限制 1–20，超出截断；
- 每客户端限速 30 条/秒，超过关闭 `4429`；
- `id` 最长 64 字符；服务端 `ack` 原样返回；
- 不处理二进制帧。

#### 文本分片

手机端发送长文本时按 UTF-8 安全的 4000 字符分片，逐片发送并等待 `ack`；服务端每片独立 `commitText`。这样避免单帧过大，也能在弱网时定位失败分片。

### 5.7 消息到输入操作的映射

| 消息 | 操作 |
|---|---|
| `text` | `commitText(text, 1)`；光标保持在文本末尾 |
| `key:BACKSPACE` | 按 `repeat` 次数循环删除；每次优先 `deleteSurroundingTextInCodePoints(1,0)` |
| `key:LEFT/RIGHT` | `sendDownUpKeyEvents(KEYCODE_DPAD_LEFT/RIGHT)`，循环 `repeat` 次 |
| `key:UP/DOWN` | 多行输入框用方向键；单行输入框忽略并回 `ack ok:false` |
| `key:ENTER` | 同 `action:ENTER` |
| `action:ENTER` | `performEditorAction(actionId)`；多行则提交 `\n` |
| `action:CLEAR` | 删除光标前后各最多 10000 字符；无法读取时 `ack ok:false` |
| `action:HIDE` | `requestHideSelf(0)` |

执行前检查：

1. `getCurrentInputConnection()` 非空；
2. 当前输入框未变为密码框（若变为密码框，拒绝并关闭服务）；
3. IME 仍处于输入视图显示状态。

错误码：

| code | 含义 |
|---|---|
| `BAD_REQUEST` | JSON/字段非法 |
| `UNSUPPORTED_VERSION` | 协议版本不支持 |
| `FORBIDDEN` | token 无效/来源不合法 |
| `TOO_LARGE` | 文本超限 |
| `RATE_LIMITED` | 频率超限 |
| `NO_INPUT_CONNECTION` | 当前无输入连接 |
| `PASSWORD_FIELD` | 当前为密码框，拒绝扫码输入 |
| `SERVER_STOPPING` | 服务正在停止 |

### 5.8 安全与隐私

- 仅监听局域网；不做端口映射、不做公网中转。
- token 为唯一准入凭证；不打印、不落盘；二维码面板可手动“重新配对”。
- 服务只在输入视图显示期间运行；隐藏键盘 3 秒后停止。
- 密码类输入框禁用扫码并立即断开所有客户端。
- 页面不引用任何外部资源；CSP 限制为同源；`Referrer-Policy: no-referrer`。
- 不记录输入内容；调试日志只记录消息类型、长度、耗时。
- 客户端上限 3 个；超过拒绝。
- 明文 HTTP 是已知限制：同一局域网内可被嗅探。UI 明确提示“请勿用于密码/敏感信息”，密码框直接禁用。
- 不接受上传、不接受任意 URL 跳转、不执行客户端代码。

### 5.9 异常场景

| 场景 | 表现 | 处理 |
|---|---|---|
| 电视无网络 | 二维码面板显示“无网络” | 键盘仍可用；网络恢复后点“重试” |
| 端口被占用 | 自动尝试 38002–38100 | 全部失败则显示错误 + 重试 |
| 手机与电视不同网段 | 页面打不开/WS 超时 | 面板提示同网段、AP 隔离、手动地址 |
| token 失效 | 页面 403 | 页面提示“重新扫码”；电视端刷新二维码 |
| 手机锁屏/切后台 | WS 断开 | 页面 `visibilitychange` 重连；指数退避 0.5→5s |
| 输入框切换 | 连接保留，`editor` 信息更新 | 若切到密码框则断开 |
| IME 被系统回收 | 服务重建、token 轮换 | 页面重连失败后提示重新扫码 |
| 多台手机同时输入 | 按到达顺序上屏 | 面板显示连接数；不合并输入 |

---

## 6. 手机网页设计

### 6.1 技术形态

- 纯静态 HTML/CSS/JS，单页，无框架、无 CDN、无构建步骤。
- 由电视端 NanoHTTPD 从 `assets/web` 提供；手机只需浏览器。
- 兼容 Chrome/Edge/Safari/微信内置浏览器；不使用实验性 API。
- 页面通过 `location.search` 读取 token，WebSocket 地址由 `location.host` 推导，兼容电视 IP 变化。

### 6.2 页面结构

```
┌─────────────────────────────┐
│ ● 已连接电视        [刷新]   │  状态栏
├─────────────────────────────┤
│                             │
│  [ 多行输入框 ]              │  自动聚焦，手机输入法可用
│                             │
├─────────────────────────────┤
│ [退格] [清空] [←] [→] [回车] │  编辑工具条
│                             │
│ [        发送到电视        ] │  主按钮
│ [收起电视键盘]               │
├─────────────────────────────┤
│ 最近发送：…                  │
└─────────────────────────────┘
```

- 深色主题，按钮高度 ≥ 48px，适配刘海屏安全区。
- 输入框自动聚焦，扫码后即可打字；中文由手机输入法处理。
- 发送方式：
  - 默认“回车发送”开关开启；`Shift+Enter` 换行；
  - 多行内容可关闭“回车发送”，用按钮发送；
  - 超过 4000 字符自动分片并逐片确认。
- 工具条按钮：退格（长按连续）、清空、光标左/右、回车（按 TV 端动作文案显示“搜索/前往/完成”）、收起电视键盘。
- 状态：
  - `连接中` / `已连接` / `重连中` / `配对失效` / `电视未响应`；
  - 断线自动重连；页面重新可见时立即重连；
  - 403 时不再自动重试，提示重新扫码。
- 显示最近一次发送内容（截断）和 TV 端 `ack`，让用户确认已上屏。
- 不展示电视上的完整输入框内容，避免隐私泄漏；只显示本页发送记录。

### 6.3 兼容性与可用性

- 使用 `WebSocket`、`TextEncoder`、`visibilitychange`；均为现代浏览器基础能力。
- iOS Safari 的软键盘可能遮挡按钮，使用 `visualViewport` 或 `env(safe-area-inset-bottom)` 调整滚动。
- 不自动播放声音/震动，避免微信浏览器限制。
- 页面离线可用（资源由电视提供），不依赖外网。

---

## 7. 构建与依赖

### 7.1 工具链

| 项 | 版本/说明 |
|---|---|
| JDK | 17 或 21（AGP 8.11 要求 JDK 17+；不要用 JDK 25） |
| Android Studio | 最新稳定版，含 SDK 36、Build-Tools 36.1.0、Android TV 模拟器 |
| Gradle | 8.14（Wrapper 固定） |
| AGP | 8.11.1 |
| Kotlin | 2.2.20 |
| compileSdk / targetSdk | 36 / 35 |
| minSdk | 23 |
| 构建产物 | `app-debug.apk` / `app-release.apk`，单 ABI 无关（无原生库） |

### 7.2 依赖

```kotlin
// M0/M1：仅 Android Framework。
// M2：
implementation("org.nanohttpd:nanohttpd:2.3.1")
implementation("org.nanohttpd:nanohttpd-websocket:2.3.1")
implementation("com.google.zxing:core:3.5.3")
```

注意：NanoHTTPD 2.3.1 的类仍在 `fi.iki.elonen` 包下（`NanoWSD`、`WebSocket` 为其嵌套类）。

- 不引入 Google Play Services、Firebase、统计 SDK。
- R8 需保留：IME 服务、XML 中引用的自定义 View、NanoHTTPD 相关类、ZXing 生成器。
- 禁止动态版本号，保证可复现构建。

### 7.3 Manifest 要点

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

<uses-feature android:name="android.software.leanback" android:required="false" />
<uses-feature android:name="android.hardware.touchscreen" android:required="false" />

<service
    android:name=".service.TvImeService"
    android:exported="true"
    android:label="@string/ime_name"
    android:permission="android.permission.BIND_INPUT_METHOD">
    <intent-filter>
        <action android:name="android.view.InputMethod" />
    </intent-filter>
    <meta-data android:name="android.view.im" android:resource="@xml/method" />
</service>
```

- `method.xml` 的 `android:isDefault` 设为 `false`（第三方输入法不应抢占默认）。
- 引导页使用 `LEANBACK_LAUNCHER`，并提供普通 `LAUNCHER` 兜底。
- 不声明 `RECORD_AUDIO`、`RECEIVE_BOOT_COMPLETED`。
- `android:directBootAware` 一期不需要，移除。

### 7.4 构建与安装命令

```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk

# release（需本地 keystore.properties，已 gitignore）
./gradlew :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
adb shell ime list -a
adb shell ime enable com.keyboardtv.ime/.service.TvImeService
adb shell ime set com.keyboardtv.ime/.service.TvImeService
```

测试遥控器：

```bash
adb shell input keyevent KEYCODE_DPAD_RIGHT
adb shell input keyevent KEYCODE_DPAD_CENTER
```

### 7.5 CI

- GitHub Actions：Ubuntu + JDK 17 + Android SDK 35。
- 任务：`lintDebug`、`testDebugUnitTest`、`assembleDebug`，上传 APK artifact。
- 缓存 Gradle 与 SDK；tag 触发 release 构建（签名密钥通过 Secrets 注入，文档说明）。
- 开源仓库不提交 keystore、不提交本地 `local.properties`。

### 7.6 体积与性能目标

| 指标 | 目标 |
|---|---|
| APK | ≤ 5MB（M2 release 实测约 1.2MB） |
| 输入法弹出 | ≤ 150ms |
| 按键上屏延迟 | ≤ 50ms |
| 服务启动 | ≤ 100ms |
| 二维码生成 | ≤ 50ms |
| 常驻内存 | ≤ 80MB |
| 扫码到上屏 | 局域网内 ≤ 100ms |

---

## 8. 二期拼音方案

### 8.1 目标与边界

- 在遥控器键盘上支持基础拼音输入：输入拼音、候选栏选词、上屏汉字。
- 词库以内置的基础词库为主，不追平 rime-ice 全量体验。
- 候选栏复用现有 suggestion bar；左右选词、OK 上屏、上下翻页。
- 用户词学习、模糊音、简繁转换、云输入为可选增强，不在一期。

### 8.2 引擎接口

```kotlin
data class Candidate(
    val text: String,
    val comment: String? = null,
    val weight: Int = 0
)

interface PinyinEngine {
    /** 输入新的拼音串（小写、无空格），返回候选 */
    fun input(pinyin: String): List<Candidate>
    /** 选择候选后，返回要提交的文本 */
    fun select(index: Int): String?
    /** 退格/清空 */
    fun backspace(): List<Candidate>
    fun clear()
}
```

键盘控制器维护拼音缓冲和候选索引，不把拼音写入输入框；选中后 `commitText` 汉字。

### 8.3 方案 A：纯 Kotlin 轻量引擎 + rime-ice 裁剪词库（推荐先做）

**数据管线**

1. 读取 rime-ice `cn_dicts`：
   - `8105.dict.yaml`（约 116KB，通用规范汉字）；
   - `base.dict.yaml`（约 16.6MB，按词频裁剪 Top 3–5 万）；
   - 可选 `ext.dict.yaml` 中高频部分；
   - 不引入 `tencent.dict.yaml`（17.3MB）与 `41448.dict.yaml`。
2. `tools/build_dict.py` 解析 YAML，统一拼音（去声调、`ü`→`v`），按权重排序、去重、截断。
3. 输出 `assets/pinyin/base.bin`：
   - 文件头：magic、version、条目数、字符串表偏移；
   - 拼音 → 候选列表（词、权重、词长）；
   - 字符表：汉字 → 拼音/权重；
   - 可选前缀索引，加速首字母/前缀查询。
4. 产物可随源码提交（便于离线构建），也可由 CI 生成；记录源版本与裁剪规则。

**运行时**

- 启动时把 `base.bin` 读入内存（目标 ≤ 5MB），构建哈希索引；查询 < 10ms。
- 音节切分：使用合法拼音音节表做最大匹配/动态规划；处理 `zh/ch/sh`、`v`、隔音符号。
- 候选：整串前缀匹配 + 最后一音节前缀匹配；按权重、词长、最近使用排序；限制 10–20 个。
- 句子级输入先做词级候选；若质量不足，再引入二元词频/Viterbi，不做完整语言模型。
- 退格回退拼音缓冲；空格选第一个候选；回车提交当前拼音原文（可配置）。

**代价**

- 体积 +2–5MB；工期 3–5 周；
- 好处：无 NDK、无原生库、构建简单、APK 仍可控制在 10MB 内。

### 8.4 方案 B：嵌入 librime（可选升级）

- 复用 trime 的 librime 构建与 JNI 包装，或自行编译 librime + 精简 JNI。
- 直接获得 Rime 的切分、模糊音、用户词、简繁、方案生态。
- 代价：APK +20–35MB、NDK/CMake 构建、首次部署与 `.bin` 兼容性验证；项目仍为 GPL-3.0。
- 适合“拼音质量是核心卖点”时再切换；接口保持不变。

### 8.5 词库许可

- rime-ice 为 GPL-3.0；其词库数据来源复杂，开源项目使用需保留许可与声明。
- 项目整体 GPL-3.0；`NOTICE` 中列出 rime-ice、AOSP LeanbackIME、NanoHTTPD、ZXing 等来源与许可。
- 若未来考虑闭源分发，需要重新评估词库数据授权，不能直接沿用当前方案。

---

## 9. 测试方案

### 9.1 单元测试

- `SessionToken`：生成长度、字符集、常量时间比较、失效判断。
- `Protocol`：合法/非法 JSON、版本、类型白名单、超长文本、`repeat` 截断。
- `NetworkAddress`：IPv4 过滤、优先级、URL 拼接（含端口）。
- `InputTypeMapper`：各种 `inputType` → 布局/扫码策略。
- `TextChunker`：UTF-8 分片不截断多字节字符。
- `KeyRepeat`：长按计时与次数上限。

### 9.2 模拟器测试

- Android TV API 30/34，1080p，无触摸设备配置。
- 用 `adb shell input keyevent` 遍历所有键位，检查焦点是否可达、是否有焦点陷阱。
- 安装一个最小 `EditText` 测试 App，覆盖单行、多行、数字、URL、密码。
- 测试旋转、息屏、进程被杀、输入法切换。

### 9.3 真机矩阵

| 设备 | 系统 | 重点 |
|---|---|---|
| Amlogic S905 类盒子 | Android 9/11 | 低端性能、以太网、D-pad |
| 第二台 AOSP 盒子/Shield | Android 11/14 | 兼容性、Wi-Fi、4K 缩放 |
| Android TV 模拟器 | API 30/34 | 回归、CI |

### 9.4 网络矩阵

- Wi-Fi / 有线 / 双网卡；
- 路由器 AP 隔离开启/关闭；
- 端口 38001 被占用；
- 手机锁屏、切后台、断网、恢复；
- 错误 token、过期 token；
- 2–3 台手机同时连接；
- 电视无网络、网络切换。

### 9.5 App 矩阵

- AOSP 设置搜索框；
- TV Bro 等浏览器地址栏；
- 文件管理器/网盘类 URL 输入框；
- 自建 EditText 测试 App；
- 明确记录：YouTube/Netflix 等自绘键盘 App 不在支持范围。

### 9.6 验收清单

- [ ] 电视设置中可见并可选为本输入法。
- [ ] 标准 `EditText` 能唤起，`BACK` 能收起。
- [ ] 仅用遥控器可完成数字、英文、符号输入与删除、回车。
- [ ] 焦点可到达每一个键，无死循环/不可达区域。
- [ ] 扫码后手机页面可打开，文字/退格/清空/方向/回车均生效。
- [ ] 密码框禁用扫码并断开已有客户端。
- [ ] 断网/端口占用/错误 token 均有明确提示。
- [ ] 手机断线后自动重连，无需重新扫码。
- [ ] 日志中不出现用户输入内容。
- [x] QR 面板显示二维码/URL；手机页可打开并连接（M2 实测）。
- [x] WebSocket 文本、中文、退格、清空、方向、回车、隐藏均生效（M2 实测）。
- [x] 错误 token 返回 403；连接数/最近上屏/密码停服正常。
- [x] release 构建已签名并安装到 HT2；APK 约 1.2MB。
- [ ] `NOTICE`/许可证文件完整。

---

## 10. 里程碑

| 阶段 | 交付 | 人日 | 验收 |
|---|---|---|---|
| M0 技术验证 | Gradle 工程、IME 服务、LeanbackIME 键盘、D-pad 焦点、上屏 | 3–4 | ✅ 已完成：构建/lint 通过；HT2（RK3528/Android 13）实测 D-pad 焦点、字母/退格/Shift/符号上屏、完成键与 Back 收起 |
| M1 键盘完善 | ✅ 已完成：深色三栏布局、焦点、Shift/符号/动作键、顶部提示 | 4–6 | HT2 实测通过 |
| M2 扫码闭环 | ✅ HTTP/WS、token、手机页、二维码面板、上屏与编辑动作 | 5–7 | HT2 端到端实测通过 |
| M3 健壮性 | 网络异常、密码策略、生命周期、引导页、国际化 | 4–6 | 异常矩阵通过，提示清晰 |
| M4 测试发布 | 多设备测试、CI、文档、首个 release | 3–5 | 验收清单全部通过 |
| 二期 | 拼音引擎 + 词库管线 + 候选栏 | 15–30 | 基础拼音可用，体积/延迟达标 |

一期合计约 **19–28 人日（4–5 周，单人）**。

---

## 11. 风险与缓解

| 风险 | 概率/影响 | 缓解 |
|---|---|---|
| 部分 AOSP 盒子 IME 窗口收不到 DPAD | 中/高 | M0 真机验证；失败则手机页方向键兜底，键盘仅触屏/飞鼠可用 |
| 厂商隐藏输入法设置入口 | 中/高 | 引导页给出 AOSP 路径与 adb 命令；记录支持机型 |
| 自绘键盘 App 无法使用 | 高/高 | 明确非目标，README 与引导页说明适用范围 |
| 局域网隔离/多网卡导致扫码失败 | 中/中 | 多地址展示、手动输入、诊断提示 |
| 本地 HTTP 服务被滥用 | 中/中 | token、会话期启动、限流限长、密码禁用、不记录内容 |
| LeanbackIME 代码偏老/API 废弃 | 中/中 | 代码面小、自行维护；compileSdk 35 回归；必要时替换 View 层 |
| 端口冲突 | 低/低 | 38001–38100 自动尝试，失败重试 |
| 二期拼音质量不足 | 中/中 | 先做轻量引擎；接口不变，可切换 librime |
| 词库许可 | 低/中 | 整体 GPL-3.0，保留来源与许可声明 |
| 定时/进程回收导致 token 轮换 | 中/低 | 页面自动重连 + 重新扫码提示 |

---

## 12. 待定事项

1. **应用名与包名**：文档使用占位 `KeyboardTV` / `com.keyboardtv.ime`，开发前确认，避免与现有开源项目重名。
2. **常驻数字九宫格**：M1 已按参考图采用；旧规则网格方案保留在历史提交中。
3. **release 签名与发布渠道**：GitHub Releases / F-Droid / 仅源码，需确认。
4. **二期引擎选择**：先做方案 A，按实测质量决定是否切换 librime。
5. **二维码默认行为**：M2 采用显式打开（左方向键到二维码 + OK），不自动弹出；后续可按输入类型优化。

---

## 附录 A：协议交互示例

```
手机                                  电视
 │  扫码打开 http://192.168.1.20:38001/?t=XXXX
 │──────── GET /?t=XXXX ───────────────►│
 │◄─────── index.html ──────────────────│
 │──────── WS /ws?t=XXXX ──────────────►│
 │◄─────── {"type":"hello",...} ────────│
 │──────── {"type":"text","id":"1",...} ►│
 │                                       ├─ commitText()
 │◄─────── {"type":"ack","id":"1","ok":true}
 │──────── {"type":"key","key":"ENTER"} ►│
 │                                       ├─ performEditorAction()
 │◄─────── {"type":"ack",...} ───────────│
```

## 附录 B：按键映射

| 名称 | 值/行为 |
|---|---|
| `BACKSPACE` | 删除光标前一个 Unicode 码点 |
| `LEFT` / `RIGHT` | 光标左/右移 |
| `UP` / `DOWN` | 多行输入框行移动；单行忽略 |
| `HOME` / `END` | 行首/行尾 |
| `ENTER` | 编辑器动作或换行 |
| `CLEAR` | 删除光标前后各最多 10000 字符 |
| `HIDE` | 收起电视输入法 |

## 附录 C：错误码与关闭码

| 类型 | 值 | 说明 |
|---|---|---|
| 错误码 | `BAD_REQUEST` | 请求格式错误 |
| 错误码 | `UNSUPPORTED_VERSION` | 协议版本不支持 |
| 错误码 | `FORBIDDEN` | token/来源不合法 |
| 错误码 | `TOO_LARGE` | 文本超限 |
| 错误码 | `RATE_LIMITED` | 频率超限 |
| 错误码 | `NO_INPUT_CONNECTION` | 无输入连接 |
| 错误码 | `PASSWORD_FIELD` | 密码框拒绝扫码 |
| 错误码 | `SERVER_STOPPING` | 服务停止中 |
| 关闭码 | `1000` | 正常关闭 |
| 关闭码 | `1001` | 服务停止/页面关闭 |
| 关闭码 | `4400` | 协议错误 |
| 关闭码 | `4401` | token 无效 |
| 关闭码 | `4403` | 禁止访问 |
| 关闭码 | `4429` | 客户端过多/限流 |
| 关闭码 | `1011` | 内部错误 |

## 附录 D：参考与来源

- AOSP LeanbackIME：<https://android.googlesource.com/platform/packages/inputmethods/LeanbackIME>
- KeyMapperLeanbackKeyboard（Apache-2.0，Gradle 化参考）：<https://github.com/keymapperorg/KeyMapperLeanbackKeyboard>
- osfans/trime：<https://github.com/osfans/trime>
- iDvel/rime-ice：<https://github.com/iDvel/rime-ice>
- rime-ice cn_dicts：<https://github.com/iDvel/rime-ice/tree/main/cn_dicts>
- NanoHTTPD：<https://github.com/NanoHttpd/nanohttpd>
- ZXing：<https://github.com/zxing/zxing>
- 参考实现（无 LICENSE，不可复用代码）：`Leisurelybear/TVKeyboard`、`ylqf/TVRemoteIME`
