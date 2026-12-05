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

## 技术栈

- Kotlin + Jetpack Compose (Material 3)
- MVVM (ViewModel + StateFlow)
- Coil（缩略图加载）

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

> 若涉及到侵权，请联系我<br>
> 本项目项目参考设计遵循上游项目的开源协议