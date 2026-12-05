@file:Suppress("unused")

package me.huidoudour.file.manager.icons

/**
 * 图标资源统一入口。
 *
 * 所有非应用启动图标 (launcher 前景/背景除外) 都存放在 :icons 模块的 res/drawable 下。
 * 新增图标时: 把矢量图放进 icons/src/main/res/drawable, 然后在此处补一行引用。
 * 业务代码统一通过 AppIcons 访问, 不再直接引用 R.drawable, 便于图标资源的集中管理。
 */

object AppIcons {

    // ---- 品牌图标 ----
    val androidStudio = R.drawable.ic_android_studio
    val butterfly = R.drawable.ic_butterfly
    val compose = R.drawable.ic_compose
    val github = R.drawable.ic_github
    val gradle = R.drawable.ic_gradle
    val kotlin = R.drawable.ic_kotlin

    // ---- 空态 / 错误占位 ----
    val empty = R.drawable.empty_icon_240dp
    val error = R.drawable.error_icon_240dp

    // ---- 文件类型 (MIME) 图标 ----
    val fileApk = R.drawable.file_apk_icon
    val fileArchive = R.drawable.file_archive_icon
    val fileAudio = R.drawable.file_audio_icon
    val fileCode = R.drawable.file_code_icon
    val fileDirectory = R.drawable.file_directory_icon
    val fileDocument = R.drawable.file_document_icon
    val fileGeneric = R.drawable.file_generic_icon
    val fileImage = R.drawable.file_image_icon
    val filePdf = R.drawable.file_pdf_icon
    val fileVideo = R.drawable.file_video_icon
}
