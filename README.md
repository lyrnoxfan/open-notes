<div align="center">

# 私密笔记 · open-notes

**写给自己看的笔记。加密留在本机，阅读安静舒服。**

本地优先的 Android 私密笔记应用：SQLCipher 全库加密、生物识别应用锁、Markdown 阅读、图文视频附件、本地与 WebDAV 备份。

[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org/)
[![Android](https://img.shields.io/badge/Android-minSdk%2026%20%7C%20targetSdk%2035-3DDC84?logo=android&logoColor=white)](https://developer.android.com/)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![Room + SQLCipher](https://img.shields.io/badge/Room%20%2B%20SQLCipher-2.6.1%20%2F%204.12.0-4A154B)](https://www.zetetic.net/sqlcipher/)
[![Gradle](https://img.shields.io/badge/Gradle-8.9-02303A?logo=gradle&logoColor=white)](https://gradle.org/)

</div>

---

## ✨ 这一版有什么

### 🎨 外观
- 在「设置 → 外观」中预览并选择跟随系统、浅色或深色。默认跟随系统，选择会保存在本机，并同步应用到锁屏。
- 窄屏或大字号下，主题选项自动纵向排列。首页卡片、编辑器和标签管理按标签名配色，改名后颜色可能变化。

### 📒 首页与排版
- 还没有笔记时，点「写第一篇笔记」即可开始。首页、标签页和回收站在空间不足时会收起插图，保留操作入口。
- 标签栏的「全部」只取消标签筛选，保留当前关键词。首页和回收站用琥珀色标记匹配的字词。关键词出现在列表摘要可用的正文片段里时，会优先展示首处命中附近的内容。
- 卡片日期跟随排序方式切换，按创建时间排序时显示创建日期。卡片显示前两个标签和其余数量，大字号下日期另起一行。
- 编辑器的标签可以横向滑动，图片和视频按钮固定在右侧。阅读时完整标题和标签随正文一起滚动。
- 设置、回收站和标签管理在宽屏上居中显示，内容最大宽度为 680dp。

### 📖 专注阅读
- 点阅读页右上角的字号图标，选择小号、标准或大号。正文、代码和行距一起缩放。偏好保存在本机，切换字号不改动笔记内容、更新时间和编辑字号。
- 阅读页显示最近的保存时间，彩色标签会随宽度换行，长标题和标签都可以随正文滚动。
- 阅读模式隐藏附件插入和标签编辑控件，把空间留给内容。
- 顶部用铅笔 / 眼睛图标切换编辑与阅读，正文与媒体预览共用相同的版心宽度和左右边距。
- 暖白纸色与墨绿点缀，支持暗色主题、小屏大字号，正文默认 17sp / 30sp 行高，版心最宽 680dp。

### ↶ 撤销与重做
- 顶部圆角胶囊里的两个小箭头：撤销上一步，重做上一步。
- 自动保存不会清空历史；输入 `1`、`2` 后点撤销回到 `1`，再点重做恢复 `12`。
- 标题与正文共用一条历史栈，单次编辑会话最多保留 **500 步**（只存变化的文字）。
- 增删图片 / 视频附件会重置历史，避免恢复指向已删除附件的引用。历史保存在内存中，退出编辑器后清空。
- 长文自动保存直接更新仍有效的笔记，不再先读回旧正文。屏幕旋转时只在界面状态里保存正文选区，草稿由 ViewModel 持有。

### 🔍 找得到、排得顺
- 标题 + 正文关键词搜索，输入停顿 250ms 后查询；清空搜索、切换标签即时生效。列表只读取每篇正文前 2,048 个字符生成摘要，搜索仍覆盖全文。
- 标签筛选可与搜索组合。标签栏只查询有在用笔记的标签，不再额外加载整库正文。
- 三种排序：最近修改、最新创建、最早创建。重启后记住上次排序，不保存搜索词。
- 长按多选批量删除，开启回收站时也可左滑删除。写入成功后才显示撤销提示，批量撤销只恢复本次移入回收站的笔记。

### ♻️ 回收站
- 可以搜索已删除笔记的标题和完整正文。卡片展示两行摘要、删除时间和剩余天数，最后 3 天会突出提醒。
- 可以逐篇恢复，也可以确认后恢复全部搜索结果。没有筛选时，“全部恢复”会恢复整个回收站。
- 永久删除前可核对标题或正文摘要。恢复、永久删除或自动清理失败时会显示提示。

### 🔐 加密与隐私
- SQLCipher 加密数据库文件本身，开库前后校验文件头，拒绝打开明文库。
- 32 字节随机口令由 Android Keystore 的 AES-256-GCM 密钥包裹，不可导出；密钥不可用时保留原库、提示从备份恢复。
- 应用锁基于 BiometricPrompt，支持生物识别与设备凭据兜底；退到后台超过 30 秒重新认证，锁定即断开数据库。
- 窗口设置 `FLAG_SECURE`，阻止截图与最近任务预览（系统文件选择器除外）。

### 🖼 图文与视频
- 图片与视频导入后复制进加密数据库、分块存储，离线可看；支持应用内预览、缩放与播放。
- 正文用 `![media](private-note-media://<id>)` 引用附件，编辑器中显示为内联缩略图，可跨媒体选择与删除。

### 💾 备份与恢复
- 手动备份支持明文 JSON、独立密码加密的 `PNBK` 信封（PBKDF2-HMAC-SHA256 210,000 次 + AES-256-GCM）以及面向大媒体库的加密 `PNM` 流式归档（带密码）。
- 本地每日自动备份通过 SAF 写入、读回 SHA-256 校验，默认保留最近 30 份（可调，0 为全部保留）；清理时不会误删手动导出的 `private-notes-media-*.pnm`，也会保护刚写入的文件。
- 每次导入复用同一条文件流识别格式和读取数据。JSON / PNB 先校验再合并，PNM 在事务内逐块校验；较新 `updatedAt` 胜出，同时间冲突保留本地并单独记录，删除墓碑阻止旧备份复活，合并失败整体回滚。
- WebDAV 仅接受 HTTPS，系统证书校验、禁用重定向、Basic Auth；上传后读回比对 SHA-256，服务器拒绝 GET 时退化为 PROPFIND 长度校验。
- 本地与远端各自使用 WorkManager 周期任务（24 小时），App 启动与回到前台时检查补备份。
- 开启「写完自动同步」并配置 WebDAV 后，连续保存会合并到最后一次保存约 3 秒后的上传；上传前会再次检查应用锁和同步开关。

> ⚠️ 自动备份与「写完自动同步」生成的是**未加密**备份文件（WebDAV 仅加密传输），请把本地备份目录放在私密位置，并按需使用手动加密备份。

### 🏷 标签
- 标签按稳定 ID 关联，名称忽略大小写、折叠空白、最长 40 字，重命名时如有同名标签，会在确认前提示合并。
- 在「标签管理」中按名称搜索、按使用次数排序，或只看「未使用」的标签。计数包含回收站内的笔记，彻底删除后才会移除相应的关联。

## 🧱 技术栈

| 关注点 | 选择 |
| --- | --- |
| 语言 | Kotlin 2.0.21 |
| UI | Jetpack Compose + Material 3 |
| 数据库 | Room 2.6.1 + SQLCipher（`net.zetetic:sqlcipher-android` 4.12.0） |
| 密钥 | Android Keystore（AES-256-GCM，不可导出） |
| 应用锁 | `androidx.biometric` 1.1.0 |
| 后台任务 | WorkManager 2.10.0 |
| 网络与序列化 | OkHttp 4.12.0、kotlinx.serialization 1.7.3 |
| 构建 | AGP 8.7.3 / Gradle 8.9 / Version Catalog |
| minSdk / targetSdk | 26 / 35 |

单 Activity + Compose Navigation 分层：`feature`（界面与 ViewModel）→ `repository` → `data/local`（Room + SQLCipher）与 `data/backup`（本地 / WebDAV 备份）；`security` 负责 Keystore 密钥包裹、应用锁与明文库防护。

## 🚀 构建与安装

需要 JDK 17+（CI 使用 JDK 21）、Android SDK（compileSdk 35）以及仓库自带的 Gradle Wrapper。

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

正式包需设置环境变量 `OPEN_NOTES_KEYSTORE_FILE`、`OPEN_NOTES_KEYSTORE_PASSWORD`、`OPEN_NOTES_KEY_ALIAS`、`OPEN_NOTES_KEY_PASSWORD`，否则 `assembleRelease` 会直接失败：

```bash
./gradlew assembleRelease -PversionName=1.0.0 -PversionCode=10000
```

release 默认只打包 `arm64-v8a` 的 `libsqlcipher.so`；需要在 x86 模拟器验收时加 `-PabiSet=all` 构建通用包。推送版本标签会触发 R8 混淆、正式签名、`apksigner` 校验并发布 GitHub Release。

## 📂 目录结构

```text
open-notes/
├── app/                  Android 应用模块（src/main、src/test、src/androidTest、schemas）
├── docs/                 设计、安全、性能与测试报告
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
