# 时迹 TimeTrace · 安卓存储管家

一个以「时间」为第一视角的安卓下载文件管理工具：打开就是按修改时间倒序排列的文件时间轴，同时提供分类浏览、空间概览、重复文件检测、空文件夹清理、大文件排行与批量删除。

设计文档（含可点击的界面原型）：`../docs/设计文档.html`

已构建产物：`dist/TimeTrace-v1.0-debug.apk`（16 MB，debug 签名，可直接传到手机安装）

## 功能

- **时间轴**：扫描主存储，文件按修改时间倒序，自动分组为 今天 / 昨天 / 本周 / 本月 / 今年 / 更早
- **来源标签**：自动识别 下载 / 微信 / QQ / Telegram / 浏览器 / 相册 / 文档 等来源
- **排序与筛选**：时间倒序 / 正序 / 体积从大到小 / 名称；按 7 种文件类型筛选；文件名搜索
- **分类**：图片、视频、音频、文档、安装包、压缩包、其他，展示数量与占用
- **空间**：机身存储容量条、运行内存只读卡片、类型占用、目录占用 Top
- **清理工具**：大文件 Top 20、重复文件检测（同大小分组 + 前 64KB SHA-256）、空文件夹扫描清理
- **文件操作**：详情弹层、打开、分享、复制路径、重命名（校验非法字符与同目录重名）、批量多选删除（二次确认）、批量压缩为 ZIP（自定义名称、进度显示、可中途取消，保存到 Download 目录）
- **缩略图**：工具页开关控制图片 / 视频是否显示缩略图（默认开启，内存 LruCache 缓存，关闭后回退为类型图标）
- **权限引导**：Android 11+ 引导「所有文件访问权限」，Android 10 及以下申请读写权限

## 技术栈

- Kotlin 1.9.24 + Jetpack Compose（BOM 2024.06.00）+ Material 3
- AGP 8.5.2 / Gradle 8.7 / JDK 17+
- minSdk 26（Android 8.0），targetSdk 34

## 目录结构

```
TimeTrace/
├─ settings.gradle.kts
├─ build.gradle.kts
├─ gradle.properties
├─ gradle/wrapper/gradle-wrapper.properties
└─ app/
   ├─ build.gradle.kts
   └─ src/main/
      ├─ AndroidManifest.xml
      ├─ res/xml/file_paths.xml
      ├─ res/values/{strings,colors,themes}.xml
      ├─ res/drawable/ic_launcher_foreground.xml
      ├─ res/mipmap-anydpi-v26/ic_launcher.xml
      └─ java/com/timetrace/storage/
         ├─ MainActivity.kt
         ├─ data/FileModels.kt
         ├─ data/StorageScanner.kt
         ├─ data/StorageRepository.kt
         ├─ ui/StorageViewModel.kt
         ├─ ui/AppRoot.kt
         ├─ ui/theme/Theme.kt
         ├─ ui/components/Common.kt
         └─ ui/screens/
            ├─ TimelineScreen.kt
            ├─ CategoryScreen.kt
            ├─ OverviewScreen.kt
            ├─ ToolsScreen.kt
            ├─ DetailSheet.kt
            └─ PermissionScreen.kt
```

## 构建与运行

### 方式一：Android Studio（推荐）

1. 安装 Android Studio（Hedgehog 2023.1.1 或更新版本）。
2. `File → Open`，选择 `TimeTrace` 目录，等待 Gradle 同步完成（首次会自动下载依赖）。
3. 连接手机（开启 USB 调试）或启动模拟器，点击 Run。

> 工程未附带 `gradle-wrapper.jar`，Android Studio 会自动使用自带的 Gradle 完成同步；如需命令行构建，先执行一次 `gradle wrapper --gradle-version 8.7` 生成 wrapper。

### 方式二：命令行

前置：JDK 17+、Android SDK（含 `platforms;android-34`、`build-tools;34.0.0`）、Gradle 8.7。

```bash
# 设置 SDK 路径（按本机实际路径修改）
export ANDROID_HOME=/d/Android/Sdk

# 生成 wrapper（只需一次）
gradle wrapper --gradle-version 8.7

# 构建 Debug 包
./gradlew assembleDebug

# 产物
# app/build/outputs/apk/debug/app-debug.apk
```

Windows 下把 `./gradlew` 换成 `gradlew.bat`。

## 权限说明

| 系统版本 | 权限 | 用途 |
| --- | --- | --- |
| Android 11+ | `MANAGE_EXTERNAL_STORAGE` | 扫描与删除共享存储中的文件，首次启动引导到系统设置页授权 |
| Android 8–10 | `READ/WRITE_EXTERNAL_STORAGE` | 运行时弹窗申请 |
| 全部版本 | FileProvider | 打开 / 分享文件，无需额外权限 |

应用不申请网络权限，所有扫描与统计均在本机完成。

## 扫描规则与边界

- 扫描根目录：`/storage/emulated/0`
- 跳过：`Android/`、`obb/`、以 `.` 开头的隐藏目录
- 最大深度 8 层，单次最多 30,000 个文件
- 每次进入应用都会重新扫描一次，保证新下载的文件立即可见；删除 / 重命名 / 压缩后列表即时更新
- 重复文件只读取前 64KB 计算 SHA-256，单组最多 20 个文件
- 删除前二次确认，结果按成功/失败分别统计
- 删除后通过 `MediaScannerConnection` 通知系统媒体库刷新
