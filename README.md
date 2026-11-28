<div align="center">

# 私密笔记（open-notes）

本地优先的 Android 私密笔记应用 —— 所有内容只留在这一台设备上。

[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Android](https://img.shields.io/badge/Android-minSdk%2026%20%7C%20targetSdk%2035-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Room + SQLCipher](https://img.shields.io/badge/Room%20%2B%20SQLCipher-2.6.1%20%2F%204.12.0-4A154B)](https://www.zetetic.net/sqlcipher/)
[![Gradle](https://img.shields.io/badge/Gradle-8.9-02303A?logo=gradle&logoColor=white)](https://gradle.org/)

</div>

## 简介

私密笔记是一款原生 Android 笔记应用，主打「本地优先 + 全库加密」。笔记从创建第一页起就写入 SQLCipher 密文数据库，密钥由 Android Keystore 包裹且不可导出，不依赖云端账号即可使用；同时提供应用锁、Markdown 渲染、标签搜索，以及本地与 WebDAV 备份恢复。

## ✨ 功能特性

**加密与隐私**

- SQLCipher 对数据库文件本身加密，开库前后都校验文件头，拒绝打开明文数据库，避免出现明文中间态。
- 数据库口令为 32 字节随机值，仅以密文形式保存，并由 Android Keystore 的 AES-256-GCM 密钥包裹。
- 密钥不可用时保留原库、不清空不重建，提示通过备份恢复。
- 应用锁基于 BiometricPrompt，支持生物识别与设备凭据兜底；离开超过 30 秒需重新认证，锁定即断开数据库连接。
- 窗口设置 `FLAG_SECURE`，锁屏与笔记界面都阻止截图和最近任务预览。

**笔记与编辑**

- 笔记列表与「标题 + Markdown 正文」编辑器，支持防抖自动保存、编辑/预览切换不丢内容。
- Markdown 渲染（Markwon + CommonMark），覆盖标题、列表、引用、代码块、链接与分隔线，并遵循「单换行即换行」。
- 回收站、恢复与永久删除，支持多选批量删除。
- 图片与视频附件：导入时复制进加密数据库、离线可用，可在应用内查看、缩放与播放；受单文件大小、单篇附件数量与总容量上限约束。

**标签与搜索**

- 标签按稳定 ID 关联，名称大小写不敏感，支持重命名与同名合并，并有独立标签管理页。
- 包含式关键词搜索与标签筛选共用参数化查询，二者可组合；用户输入中的 `%`、`_`、`\` 会先转义再绑定。

**备份与恢复**

- 手动备份/导入支持明文 JSON 与独立密码加密的 `PNBK` 信封（PBKDF2-HMAC-SHA256 210,000 次派生 + AES-256-GCM）。
- 面向较大媒体库的加密 `PNM` 归档，逐块读写，避免把大视频整体载入内存。
- 导入先完整解密、解析与校验，再在单个 Room 事务内合并；较新 `updatedAt` 胜出，同时间冲突单独记录，删除墓碑阻止旧备份复活，任一步失败整体回滚。
- 本地自动备份通过 SAF 目录写入，按 SHA-256 读回校验，保留最近 30 份。

**WebDAV 备份**

- 仅接受 HTTPS，使用系统证书校验并禁用重定向，Basic Auth 认证。
- 上传使用唯一文件名，PUT 后读回比对 SHA-256；服务器拒绝 GET 时退化为 PROPFIND 长度校验。
- 本地与远端各自使用 WorkManager 周期任务（24 小时），App 启动与回到前台时检查并补备份。

**工程与质量**

- CI 覆盖单元测试、Lint 与 debug 构建；设备测试在 API 26 / 35 模拟器上运行。
- 推送版本标签时触发 R8 混淆、正式签名、`apksigner` 校验并发布 GitHub Release。

## 🧱 技术栈 / 架构

| 关注点 | 选择 |
| --- | --- |
| 语言 | Kotlin 2.0.21 |
| UI | Jetpack Compose + Material 3 |
| 数据库 | Room 2.6.1 + SQLCipher（`net.zetetic:sqlcipher-android` 4.12.0） |
| 密钥 | Android Keystore（AES-256-GCM，不可导出） |
| 应用锁 | `androidx.biometric` 1.1.0（BiometricPrompt + 设备凭据兜底） |
| 后台任务 | WorkManager 2.10.0 |
| 网络与序列化 | OkHttp 4.12.0、kotlinx.serialization 1.7.3 |
| 构建 | AGP 8.7.3 / Gradle 8.9 / Version Catalog |
| minSdk / targetSdk | 26 / 35 |

应用采用单 Activity + Compose Navigation 的分层结构：`feature`（界面与 ViewModel）调用 `repository`，再到 `data/local`（Room + SQLCipher）与 `data/backup`（本地 / WebDAV 备份），`security` 负责 Keystore 密钥包裹、应用锁与明文库防护。

## 🚀 快速开始 / 构建

环境要求：JDK 17+（CI 使用 JDK 21）、Android SDK（compileSdk 35）以及仓库自带的 Gradle Wrapper。

```bash
# 构建 Debug APK
./gradlew assembleDebug

# 主机端单元测试 / Robolectric 测试
./gradlew testDebugUnitTest

# 设备端仪器化测试（需连接真机或启动模拟器）
./gradlew connectedDebugAndroidTest

# 静态检查
./gradlew lint
```

产物位于 `app/build/outputs/apk/debug/app-debug.apk`，可通过 `adb install -r <apk>` 安装。

正式包需要设置环境变量 `OPEN_NOTES_KEYSTORE_FILE`、`OPEN_NOTES_KEYSTORE_PASSWORD`、`OPEN_NOTES_KEY_ALIAS`、`OPEN_NOTES_KEY_PASSWORD`，否则 `assembleRelease` 会直接失败：

```bash
./gradlew assembleRelease -PversionName=1.0.0 -PversionCode=10000
```

release 默认只打包 `arm64-v8a` 的 `libsqlcipher.so`；需要在 x86 模拟器验收时加 `-PabiSet=all` 构建通用包。

## 📂 目录结构

```text
open-notes/
├── app/                  Android 应用模块（src/main、src/test、src/androidTest、schemas）
├── docs/                 需求方案、界面规格与测试/性能报告
├── scripts/              CI 与设备验收脚本
├── dist/                 发布说明与 SHA256 校验和
├── gradle/               Version Catalog 与 Gradle Wrapper
├── .github/workflows/    CI 与发布工作流
├── build.gradle.kts
├── settings.gradle.kts
└── gradlew
```

## 📄 许可 / 致谢

- 本仓库当前未附带项目级开源许可证（无顶层 LICENSE 文件）；使用与分发前请先与作者确认。
- 应用内置字体「霞鹜文楷（LXGW WenKai）」以 SIL Open Font License 1.1 授权，许可证全文见 [app/src/main/assets/licenses/lxgw-wenkai-OFL.txt](app/src/main/assets/licenses/lxgw-wenkai-OFL.txt)。
- 其余第三方依赖（AndroidX、Jetpack Compose、Room、SQLCipher、Markwon、OkHttp 等）遵循各自的开源许可证。
