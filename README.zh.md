<p align="center">
  <img src="docs/icon.png" width="112" alt="PDF Cutter 应用图标">
</p>

<h1 align="center">Simple PDF Cutter</h1>

<p align="center">
  <b>把扫描的书籍跨页拆成整洁的单页 PDF——离线、无损。</b><br>
  装订线识别 · 无损 · 批量处理 · 11 种语言
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 11+" src="https://img.shields.io/badge/Android-11%2B-3DDC84">
  <a href="../../releases/latest"><img alt="版本 3.0" src="https://img.shields.io/badge/Version-3.0-success"></a>
  <img alt="无需联网权限" src="https://img.shields.io/badge/Internet-not%20required-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <b>中文</b> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

如果一本书是两页一起扫描的，PDF 的每一页都是一个完整的跨页。PDF Cutter 会在每个跨页上找到装订线，
并把它拆成两张单独的页面。封面和其他纵向页面保持不变。扫描图像不会重新编码，因此质量完全不变。

**下载：** APK 位于[发布页面](../../releases/latest)。需要 Android 11 或更高版本。

## 截图

<p align="center">
  <img src="docs/screenshots/zh/1_main.png" width="260" alt="带进度的主界面">
  <img src="docs/screenshots/zh/2_settings.png" width="260" alt="设置">
  <img src="docs/screenshots/zh/3_language.png" width="260" alt="首次启动时的语言选择">
</p>

## 功能

- **自动识别跨页：** 横向页面视为跨页，纵向页面保持单页。也可以拆分所有页面。
- **装订线识别：** 应用会寻找折痕线、折痕阴影以及页面中部的无文字区域，并学习装订线在文档中的常见位置。
  装订线不必正好在中间。也可以选择从正中间拆分。
- **无损：** 每一半都是内容相同、可见区域不同的新页面。每张扫描图像在文件中只存储一次，文件几乎不会变大。
  支持页面旋转（0°/90°/180°/270°）。
- 书签和元数据会保留。带权限密码的 PDF 将以无保护方式保存；需要打开密码的 PDF 会提示后跳过。
- **预览与修正：** 眼睛图标会显示所有页面及计划的切割线。点按某一页可开启或关闭拆分，或移动切割位置。
- **更多选项：** 从右到左的阅读顺序，“从不拆分”和“始终拆分”页面列表（`1-2, 58`、`40-`、`-3`、`last`），
  裁掉扫描仪的深色边缘，删除空白页，在装订线处保留重叠。

## 选择文件

- 单个文件、多个文件、整个文件夹（可包含子文件夹）或 Markdown 路径列表。
- 每次新的选择都会**追加**到列表中；重复项只显示一次。重启后列表仍然保留。
- 也可以通过其他应用中的“分享”或“打开方式”传入 PDF。

## 输出

- 选择一个固定的输出文件夹，或将每个新文件保存在源文件旁边。
- 文件名：原文件名 + 后缀（默认 `_einseitig`，可修改）。不会覆盖已有文件，新文件会加上“(2)”“(3)”等。

## 进度与后台运行

- 进度条显示**百分比、已用时间和预计剩余时间**。估算经过平滑处理，文件大小不同时也不会跳动。
- 处理以前台服务方式继续运行，关闭屏幕或切换到其他应用时也不中断（在 Android 对此类服务的 6 小时限制内）。
  通知会显示进度并提供“停止”按钮。
- **中断的任务：** 如果 Android 在任务进行中关闭了应用，下次启动时会提供**继续**。已完成的文件会被跳过，
  写到一半的输出文件会被删除。
- **重置**会清空文件列表、结果和修正。**退出**会先妥善停止正在运行的任务，然后完全关闭应用。

## 语言

首次启动时会显示语言选择界面（默认选中英语）。之后可在**设置 → 语言**中更改（列表默认折叠）。
可选：英语、德语、中文（普通话，简体）、印地语、西班牙语、法语、阿拉伯语（现代标准）、孟加拉语、
葡萄牙语、俄语和乌尔都语。阿拉伯语和乌尔都语从右到左显示。

## 调试日志

每次启动应用都会写入单独的文本文件（菜单 ⋮ → 调试日志：查看、保存、分享、删除）。安装后的前 24 小时内记录日志，
之后仅在每次启动后的第一分钟内记录。在**设置**中可以立即开启、设置每次启动后记录的分钟数或永久记录。
崩溃始终会被记录。除非您主动分享，日志只保存在设备上。

## 隐私

应用**没有联网权限**。所有库都包含在 APK 中，任何数据都不会离开设备。

## 构建

要求：JDK 17 或更高版本，Android SDK 35 及 Build-Tools 35.0.0。在 `local.properties` 中写入 `sdk.dir=…`
（Android Studio 会自动完成）。

```
./gradlew assembleGithubRelease     # app/build/outputs/apk/github/release/
./gradlew testGithubDebugUnitTest   # 单元测试
```

如需签名，请创建 `signing/release-signing.properties`，包含 `storeFile`、`storePassword`、`keyAlias` 和
`keyPassword`（PKCS12），或设置环境变量 `PDFCUTTER_KEYSTORE`、`PDFCUTTER_STORE_PASS`、`PDFCUTTER_KEY_ALIAS`
和 `PDFCUTTER_KEY_PASS`。否则生成的发布版 APK 不带签名。

## 第三方软件

PDFBox-Android 2.0.27.0（Apache License 2.0）及 Bouncy Castle 1.72（Bouncy Castle 许可证）、AndroidX、
Jetpack Compose 和 Kotlin（Apache License 2.0）、Material Design 图标（Apache License 2.0）以及 Octicon
“markdown”（MIT）。许可说明位于 APK 内的 `assets/licenses/THIRD_PARTY.txt`。

## 许可证

PDF Cutter 采用 [Apache License 2.0](LICENSE) 许可。
