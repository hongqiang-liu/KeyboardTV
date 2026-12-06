# KeyboardTV

面向 Android TV / AOSP 电视盒子的开源输入法。遥控器负责短输入，手机扫码负责长文本。

> 当前状态：**M1（UI 对齐参考图）**。深色三栏键盘、D-pad 输入、引导页已完成并在 HT2 实测；扫码输入在 M2，中文拼音在二期。

## M1 已具备

- 按参考图重构输入视图：左侧二维码入口、3×4 数字九宫格、中间 7 列字母、右侧 2 列功能键、顶部提示条。
- 深色圆角键面，焦点键蓝色填充；焦点默认落在 `k`，与参考图一致。
- 遥控器 D-pad 可在二维码面板、数字区、字母区、功能列之间移动。
- 字母/数字/符号输入、Shift 大写、退格、空格、左右光标、`123.!` 符号模式、`中/英` 提示、`开始` 动作、收起键盘。
- 二维码入口目前是 M2 占位，选中后顶部提示“扫码输入将在 M2 接入”。

![M1 on HT2](docs/images/m1-tv-ht2.png)

## M0 已具备

- 已验证：`assembleDebug` 与 `lintDebug` 通过，debug APK 约 1.2MB（2026-12-06）。
- 作为系统输入法被 AOSP TV 启用和切换。
- 基于 AOSP LeanbackIME 的 11×5 遥控器键盘布局。
- D-pad 焦点移动、OK 上屏、Shift、数字/符号模式、退格、光标左右、动作键（搜索/前往/完成等）。
- Leanback 启动器入口（引导页 + 测试输入框 + adb 启用命令）。
- 无第三方依赖，无原生库，APK 轻量。

## 尚未实现

- 局域网扫码网页（M2）。
- 中文拼音与 rime-ice 词库（二期）。
- 语音、手写、云输入。
- 对 YouTube/Netflix 等自绘键盘 App 的支持（系统输入法无法介入）。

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

> 注意：AGP 8.11 不支持 JDK 25；请把 Gradle JDK 指向 17 或 21。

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

当前 UI 仍是 AOSP LeanbackIME 的基线样式（灰蓝色键面），深色圆角主题在 M1 处理。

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

## 项目结构

```
app/src/main/
├─ java/com/keyboardtv/ime/        # LeanbackIME 派生代码 + KeyboardTV 改动
│  ├─ service/TvImeService.kt      # IME 服务 + 顶部提示条
│  ├─ keyboard/KeyboardSurface.kt  # 自研深色键盘：布局/焦点/绘制
│  ├─ keyboard/TvKeyboardLayout.kt # 三栏键位定义
│  ├─ keyboard/TvInputController.kt# 输入连接、模式、Shift、动作
│  ├─ KeyboardController.java      # 旧 LeanbackIME 控制器（未使用，待清理）
│  ├─ KeyboardContainer.java       # 旧视图容器（未使用，待清理）
│  └─ ui/GuideActivity.kt          # 引导页 + 测试输入框
├─ res/                            # 派生资源 + KeyboardTV 引导页资源
└─ AndroidManifest.xml
docs/
├─ technical-design.md             # 技术方案
└─ 1-1726107667.png                # UI 参考
```

## M0/M1 的取舍

- M1 的输入视图已换成自研 `KeyboardSurface` + `TvInputController`；AOSP LeanbackIME 的视图/语音代码暂时保留但不再使用，M2 前清理。
- 包名/类名已从 LeanbackIME 重命名，便于独立发布；Apache-2.0 版权头保留，见 `NOTICE`。
- 数字类输入框会把初始焦点放到数字区 `5`；更细的 URL/数字专用模式在后续迭代。
- 扫码入口、二维码面板和服务端在 M2 加入。

## 下一步

- **M1**：✅ 深色三栏布局、焦点、Shift/符号/动作键已完成。
- **M2**：NanoHTTPD + WebSocket、二维码面板、手机网页、token 鉴权。
- **二期**：rime-ice 裁剪词库 + 本地拼音引擎。

## 许可

GPL-3.0。派生自 AOSP LeanbackIME 的文件同时保留 Apache-2.0 版权头；详见 `NOTICE` 与 `LICENSES/Apache-2.0.txt`。
