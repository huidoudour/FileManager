# 项目概览

FileManager：使用 Kotlin + Jetpack Compose 编写的轻量级 Android 文件管理器，UI 与交互参考 MaterialFiles 与 MT 管理器。核心功能：文件浏览（面包屑导航、路径记忆、多排序）、复制/剪切/粘贴（含冲突处理）、批量操作、目录搜索、媒体缩略图、内置图片/音视频预览、音频后台播放、大文件文本编辑、SQLite 数据库浏览与编辑、APK 签名与安装、崩溃报告。

- 编程语言：Kotlin（业务主体）；Java（dependent 模块内置的 SQLite / xCrash 源码库）；C/C++（xCrash 与 SQLite 的 JNI 实现）
- 构建工具：Gradle 9.9.2（近期不升级，停留9.9.2）（Kotlin DSL）+ AGP 9.5.3，JDK 21，依赖统一走版本目录 `gradle/libs.versions.toml`
- 框架：Android Jetpack（Compose Material 3、Lifecycle/ViewModel、Media3 ExoPlayer、Coil、ProfileInstaller）、Sora Editor（代码编辑器）、apksig（APK 签名）、ACRA + xCrash（崩溃采集）
- 测试框架：JUnit4 / Espresso / UiAutomator / Macrobenchmark，仅 `:baseline` 模块用于生成 Baseline Profile 与启动基准；`app` 模块暂无常规单元测试与仪器测试

## 架构说明

单 Activity + MVVM，状态单向流动：

- **UI 层** (`ui/`)：纯 Jetpack Compose。`FileListScreen` 为主界面（列表、多选、目录切换动画、侧栏抽屉），其余为设置页与各类对话框；`ui/theme/` 为 Material 3 主题
- **状态层** (`viewmodel/`)：单一 `FileManagerViewModel` 持有全部页面状态（`MutableStateFlow`），UI 通过 `collectAsState()` 订阅并回调事件，不直接操作文件
- **工具层** (`util/`)：排序、类型判断、文件操作、媒体探测、歌词、崩溃日志存储、SQLite 数据库会话、安装用 FileProvider
- **播放层** (`playback/`)：`AudioPlaybackService` 基于 Media3 提供后台播放
- **签名层** (`signing/`)：读取 JKS/内置测试密钥，用 apksig 对 APK 重新签名
- **Shizuku 层** (`shizuku/` + `util/ShizukuManager.kt` + `util/ShizukuFs.kt`)：通过 Shizuku `UserService`（AIDL `IShizukuFileService`）以 shell/root 身份读写 `Android/data`、`Android/obb`；受限文件预览/编辑先导出到应用外部缓存，保存后再写回原路径
- **崩溃采集**：ACRA 捕获 Java 崩溃，`:dependent:xCrash`（源码模块）捕获 native 崩溃，`CrashLogStore` 统一落盘并在 UI 展示
- **本地源码依赖**：`:dependent:SQLite`（内置 SQLite 3.53.4，数据库浏览/编辑优先使用，加载失败时回退系统 SQLite）、`:dependent:xCrash` 以 project 依赖编译，`assemble*` / `install*` 任务会自动先构建它们

## 项目结构说明

```
FileManager/
├── app/                            主应用模块
│   ├── libs/ffmpeg-kit.aar         本地 FFmpeg AAR（媒体探测）
│   ├── aar/                        可选本地 AAR 目录，存在时自动打入
│   └── src/main/                   AndroidManifest、assets、res、keepRules
│       ├── aidl/                   Shizuku 文件服务接口定义
│       └── java/me/huidoudour/file/manager/
│           ├── MainActivity.kt     主要入口
│           ├── FileManagerApp.kt   Application（ACRA 初始化）
│           ├── model/              FileItem 数据模型
│           ├── viewmodel/          FileManagerViewModel（唯一 ViewModel）
│           ├── ui/component/       主界面、设置、抽屉、预览/编辑/签名/崩溃对话框
│           ├── ui/theme/           Material 3 主题
│           ├── util/               排序、类型、文件操作、媒体探测、崩溃日志、FileProvider、Shizuku 桥接
│           ├── shizuku/            Shizuku 用户服务（AIDL 文件操作，以 shell/root 运行）
│           ├── signing/            APK 签名
│           └── playback/           音频后台播放服务
├── baseline/                       Baseline Profile 生成与启动基准（Macrobenchmark）
├── dependent/
│   ├── SQLite/                     SQLite 源码库（含 JNI）
│   └── xCrash/                     xCrash native 崩溃捕获源码库
├── icons/src/main/res/drawable     现在的矢量图标存放处
├── gradle/libs.versions.toml       依赖版本目录（改依赖版本只改这里）
├── cache/                          会话临时文件目录（已被 git 忽略，禁止提交）
└── .github/workflows/              CI：android-ci.yml（push 构建 release）、android-pr.yml
```

## 构建与验证

- 编译验证：`.\gradlew.bat :app:compileDebugKotlin`（`--offline` 在依赖未缓存时会失败，失败后去掉该参数重试）
- 打包：`.\gradlew.bat :app:assembleDebug` / `assembleRelease`
- 版本号自动生成，无需手改：`versionName = baseVersionName.commitCount.gitHash`，`versionCode = baseVersionCode + commitCount`
- 签名：根项目属性 `storeFile` / `storePassword` / `keyAlias` / `keyPassword` 齐全时使用 `sign_key`，否则回退 debug 签名
- 环境约束：minSdk 28 / targetSdk 37 / compileSdk 37（minorApiLevel 2）/ buildTools 37.0.0 / ABI 仅 `arm64-v8a`、`x86_64`
- CI 通过 GitHub Secrets 还原 release keystore，缺失时告警并回退 debug 签名；产物路径 `build/app/outputs/apk/release/*.apk`

## 项目约定

- **禁止自动提交于推送**：在所有情况下，禁止自动创建提交并且推送，必须由用户发出明确指令才可以进行推送或提交
- 代码注释使用中文，与现有文件风格保持一致
- 所有临时文件、脚本、日志写入 `cache/`（已被 git 忽略），不要放在仓库其他位置
- 依赖版本只在 `gradle/libs.versions.toml` 中维护，不要在模块脚本里硬编码版本号
