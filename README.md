# FileManager

一个使用 Kotlin + Jetpack Compose 编写的轻量级 Android 文件管理器

## 功能

- 文件浏览：面包屑导航、路径记忆、多种排序（名称/大小/日期/类型）
- 文件操作：复制、剪切、粘贴（含冲突处理）、删除、重命名、新建文件/文件夹
- 长按弹出操作菜单，支持多选批量操作
- 搜索当前目录及子目录
- 图片/视频缩略图（Coil）
- 收藏常用目录，侧边栏快捷入口（下载/相机/图片等）
- 显示/隐藏隐藏文件、文件属性详情
- 分享文件到其他应用
- 支持被其他 App 调起选取文件（`GET_CONTENT` / `OPEN_DOCUMENT` / `PICK`）
- 支持被其他 App 调起新建/导出文件（`CREATE_DOCUMENT`）
- APK / XAPK / APKS / APKM 通过 `io.github.huidoudour.Installer` 安装
- 点开 ZIP 时快速检查（仅读中央目录、最多两层）是否内含 APK，含则直接发起安装
- 接入 Shizuku：授权后可在应用内浏览、增删改查 `Android/data` 与 `Android/obb`

## 技术栈

- Kotlin + Jetpack Compose (Material 3)
- MVVM (ViewModel + StateFlow)
- Coil（缩略图加载）

## Shizuku（访问 Android/data）

Android 11 起，普通应用（即使已授予“所有文件访问权限”）也无法直接访问
`Android/data` 与 `Android/obb`。本项目通过 [Shizuku](https://shizuku.rikka.app/)
以 ADB shell / root 身份运行一个文件服务来读取这些目录。

1. 安装并启动 Shizuku（Android 11+ 可通过无线调试启动，无需电脑）
2. 在文件列表中进入内部存储 → `Android`，点击 `data`（或 `obb`）
3. 首次访问会弹出 Shizuku 授权请求，授权成功后自动进入该目录

也可以在 设置 → 高级访问 中查看状态或手动发起授权。

实现要点：

- `ShizukuManager` 负责授权状态、binder 生命周期与 `UserService` 绑定
- `ShizukuFileService`（AIDL `IShizukuFileService`）在 shell 进程中执行文件操作
- 预览/编辑受限文件时先导出到应用外部缓存，保存后再写回原路径

## 构建

```bash
./gradlew :app:assembleDebug
```

## 参考项目

- [MaterialFiles](https://github.com/zhanghai/MaterialFiles) — UI&功能设计参考
- [MT 管理器](https://mt2.cn/) — UI 风格参考
- [Libchecker](https://github.com/LibChecker/LibChecker) — 图标文件搬用
- [xCrash](https://github.com/iqiyi/xCrash) — 源码使用
- [SQLite3](https://github.com/sqlite/sqlite) — 源码使用
- [Sora Editor](https://github.com/Rosemoe/sora-editor) — 大文件文本编辑器（LGPL-2.1）
- [Shizuku-API](https://github.com/RikkaApps/Shizuku-API) — Android/data 访问

> 若涉及到侵权，请联系我<br>
> 本项目项目参考设计遵循上游项目的开源协议