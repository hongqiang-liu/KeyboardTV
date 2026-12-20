# KeyboardTV

面向 Android TV / AOSP 电视盒子的开源输入法。遥控器负责短输入，手机扫码负责长文本。

> 当前状态：**M2（扫码输入已接入）**。深色三栏键盘、D-pad 输入、二维码面板、局域网网页输入已完成并在 HT2 端到端实测；中文拼音在二期。

## 产品主页

![KeyboardTV home](docs/images/home.png)

- 动态状态：已启用 / 当前输入法，由系统输入法状态实时判断。
- 主操作按钮直接打开输入法设置；首次使用按“快速开始”三步配置。
- 功能、试用、隐私分区；应用内测试输入框，一键唤起键盘。
- 已移除 adb 命令、构建标记等调试信息，主页启动时不自动弹出键盘。

## M1 已具备

- 按参考图重构输入视图：左侧二维码入口、3×4 数字九宫格、中间 7 列字母、右侧 2 列功能键、顶部提示条。
- 深色圆角键面，焦点键蓝色填充；焦点默认落在 `k`，与参考图一致。
- 遥控器 D-pad 可在二维码面板、数字区、字母区、功能列之间移动。
- 字母/数字/符号输入、Shift 大写、退格、空格、左右光标、`123.!` 符号模式、`中/英` 提示、`开始` 动作、收起键盘。
- 二维码入口在 M2 已接入真实扫码服务；M1 阶段仅为占位。

![M1 on HT2](docs/images/m1-tv-ht2.png)

## M2 已具备

- 左侧二维码入口打开全屏 QR 面板：二维码、URL、连接状态、最近上屏内容、返回提示。
- 电视端单端口 HTTP + WebSocket 服务（默认 `38001`，冲突时尝试 `38002–38100`），128-bit 随机 token。
- 手机浏览器扫码即用，无需安装 App：输入文字、退格、清空、左右光标、回车、收起电视键盘。
- 协议带 `ack`；显示已连接手机数；最近一次上屏预览。
- 服务只在输入视图显示期间运行；密码输入框会停止服务并禁止扫码；服务端不记录输入内容。
- 局域网内直接连接，无云端中转；HTTP 页面与静态资源由电视提供。

![M2 QR panel](docs/images/m2-tv-qr.png)

实测记录（HT2 / Android 13）：

- `GET /health`（端口 `38001`）返回 0.2.0；错误 token 返回 403；
- 手机页可打开并显示“已连接电视”；
- WebSocket 发送 `hello from phone`、中文 `手机扫码输入测试` 均成功上屏；
- 退格删除、连接数状态、最近上屏预览正常；
- 二维码面板按 Back/OK 返回键盘；收起键盘后服务停止，重新显示后重启。
- 签名 release（versionCode 2 / 0.2.0）已安装到 HT2；当前默认输入法为 KeyboardTV。

## M0 已具备

- 已验证：`assembleDebug` 与 `lintDebug` 通过，debug APK 约 1.2MB（2026-12-06）。
- 作为系统输入法被 AOSP TV 启用和切换。
- 基于 AOSP LeanbackIME 的 11×5 遥控器键盘布局。
- D-pad 焦点移动、OK 上屏、Shift、数字/符号模式、退格、光标左右、动作键（搜索/前往/完成等）。
- Leanback 启动器入口（引导页 + 测试输入框 + adb 启用命令）。
- 无第三方依赖，无原生库，APK 轻量。

## 尚未实现

- 中文拼音与 rime-ice 词库（二期）。
- 语音、手写、云输入、跨网扫码。
- 对 YouTube/Netflix 等自绘键盘 App 的支持（系统输入法无法介入）。
- 旧 LeanbackIME 视图代码的清理（M2 后）。

## 构建

需要：

- JDK 17–21
- Android Studio（含 Android SDK 36、Build-Tools 36.1.0）
- 命令行构建使用项目自带的 Gradle Wrapper

```bash
# Windows
gradlew.bat :app:assembleDebug

# macOS / Linux
./gradlew :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`

Release 构建：

```bash
./gradlew :app:assembleRelease
```

产物：`app/build/outputs/apk/release/app-release.apk`

Release 签名从仓库根目录的 `keystore.properties` 读取（该文件与 keystore 均被 `.gitignore` 排除，不要提交）：

```properties
storeFile=C:/path/to/release.jks
storePassword=******
keyAlias=keyboardtv
keyPassword=******
```

没有 `keystore.properties` 时 release 产物不签名，不能直接安装。debug 与 release 签名不同，切换安装前需先卸载旧包。

CI 中也可以不写 `keystore.properties`，改用环境变量提供签名信息（优先读取 `keystore.properties`）：
`KEYSTORE_FILE`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`。

> 注意：AGP 8.11 不支持 JDK 25；请把 Gradle JDK 指向 17 或 21。

### GitHub Actions

工作流位于 `.github/workflows/android.yml`：push / PR 到 `main` 以及手动触发时，使用 JDK 17 运行 `lintDebug`、`assembleDebug`、`assembleRelease`，并上传 `keyboardtv-debug`、`keyboardtv-release` 两个 APK 产物；推送 `v*` 标签（如 `v0.2.0`）时会额外创建 GitHub Release 并附上 release APK。

要在 CI 中产出已签名的 release APK，请在仓库 **Settings → Secrets and variables → Actions** 添加：

| Secret | 内容 |
| --- | --- |
| `KEYSTORE_BASE64` | release keystore 文件的 Base64 编码，例如 `base64 -w0 keyboardtv-release.jks` |
| `KEYSTORE_PASSWORD` | `keystore.properties` 中的 `storePassword` |
| `KEY_ALIAS` | `keystore.properties` 中的 `keyAlias` |
| `KEY_PASSWORD` | `keystore.properties` 中的 `keyPassword` |

未配置这些 Secret 时（例如 fork 提交的 PR），release APK 会以未签名形式产出。

主页的“检查更新”按钮只在用户手动点击时请求 GitHub `releases/latest`：若 tag 版本高于当前 `versionName`，下载 Release 中非 `unsigned` 的 APK 并交给系统安装器确认安装。发布新版本时请同时递增 `versionCode` 与 `versionName`，并推送 `v*` 标签；workflow 会把已签名 APK 以 `KeyboardTV-<version>.apk` 附到 Release。

## M0 实机验证（2026-12-06）

设备：**HT2（RK3528，Android 13 / SDK 33）**，通过局域网 adb 连接测试。

已验证：

- 安装、启用并切换为系统输入法；
- 遥控器 D-pad 焦点移动、OK 上屏（实测输入 `yui`）；
- 退格删除（`yui` → `yu`）；
- Shift 大写输入（`yuX`）；
- 符号模式切换；
- 动作键“完成”执行编辑器动作并收起输入法；
- Back 收起输入法，Activity 保持前台。

![M0 on HT2](docs/images/m0-tv-ht2.png)

测试结束后已把电视默认输入法恢复为 `com.android.inputmethod.latin/.LatinIME`，KeyboardTV 仍保持启用。需要再次切换：

```bash
adb shell ime set com.keyboardtv.ime/.service.TvImeService
```

以上为 M0 阶段记录；M1 已替换为深色三栏 UI。

## 安装与启用

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk

# 查看输入法
adb shell ime list -a

# 启用并设为当前输入法
adb shell ime enable com.keyboardtv.ime/.service.TvImeService
adb shell ime set com.keyboardtv.ime/.service.TvImeService
```

电视设置路径通常为：设置 → 系统 → 语言和输入法 → 虚拟键盘 → 管理键盘。

安装后桌面会出现 KeyboardTV 入口，内含启用说明和一个可直接试打的输入框。

扫码使用：聚焦输入框 → 遥控器向左移动到最左侧二维码 → 按 OK 打开扫码面板 → 手机扫二维码，在同一局域网内打开网页输入。

## 项目结构

```
app/src/main/
├─ java/com/keyboardtv/ime/        # LeanbackIME 派生代码 + KeyboardTV 改动
│  ├─ service/TvImeService.kt      # IME 服务 + 顶部提示条
│  ├─ keyboard/KeyboardSurface.kt  # 自研深色键盘：布局/焦点/绘制
│  ├─ keyboard/TvKeyboardLayout.kt # 三栏键位定义
│  ├─ keyboard/TvInputController.kt# 输入连接、模式、Shift、动作
│  ├─ input/EditorInfoUtils.kt     # 输入类型/动作文案
│  ├─ lan/LanBridge.kt             # 服务生命周期、token、IP
│  ├─ lan/TvHttpServer.kt          # HTTP + WebSocket
│  ├─ lan/InputSink.kt             # 手机操作到 InputConnection
│  ├─ lan/NetworkAddress.kt        # 局域网 IPv4 发现
│  ├─ qr/QrCodeGenerator.kt        # ZXing 二维码
│  ├─ qr/QrPanelView.kt            # 扫码面板
│  ├─ KeyboardController.java      # 旧 LeanbackIME 控制器（未使用，待清理）
│  ├─ KeyboardContainer.java       # 旧视图容器（未使用，待清理）
│  └─ ui/GuideActivity.kt          # 引导页 + 测试输入框
├─ assets/web/                     # 手机网页（index.html/style.css/app.js）
├─ res/                            # 派生资源 + KeyboardTV 引导页资源
└─ AndroidManifest.xml
docs/
├─ technical-design.md             # 技术方案
└─ 1-1726107667.png                # UI 参考
```

## M0/M1/M2 的取舍

- M1 的输入视图已换成自研 `KeyboardSurface` + `TvInputController`；AOSP LeanbackIME 的视图/语音代码暂时保留但不再使用，计划后续清理。
- 包名/类名已从 LeanbackIME 重命名，便于独立发布；Apache-2.0 版权头保留，见 `NOTICE`。
- 数字类输入框会把初始焦点放到数字区 `5`；更细的 URL/数字专用模式在后续迭代。
- M2 已加入二维码面板、HTTP/WebSocket 服务与手机网页；旧视图代码待清理。

## 下一步

- **M1**：✅ 深色三栏布局、焦点、Shift/符号/动作键已完成。
- **M2**：✅ 已完成二维码面板、局域网服务、手机网页、token 鉴权。
- **后续**：清理旧 LeanbackIME 视图代码、URL/数字专用布局、二期拼音引擎。
- **二期**：rime-ice 裁剪词库 + 本地拼音引擎。

## 许可

GPL-3.0。派生自 AOSP LeanbackIME 的文件同时保留 Apache-2.0 版权头；详见 `NOTICE` 与 `LICENSES/Apache-2.0.txt`。
