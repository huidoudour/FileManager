package me.huidoudour.file.manager.util

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import me.huidoudour.file.manager.R
import me.huidoudour.file.manager.icons.AppIcons
import me.huidoudour.file.manager.model.FileItem
import java.io.File
import java.util.zip.ZipFile

/** 文件类别 */
enum class FileCategory(@StringRes val labelRes: Int) {
    FOLDER(R.string.category_folder),
    IMAGE(R.string.category_image),
    VIDEO(R.string.category_video),
    AUDIO(R.string.category_audio),
    DOCUMENT(R.string.category_document),
    PDF(R.string.category_pdf),
    ARCHIVE(R.string.category_archive),
    CODE(R.string.category_code),
    APK(R.string.category_apk),
    OTHER(R.string.category_other)
}

object FileTypeUtil {
    private val imageExtensions = setOf(
        "jpg", "jpeg", "png", "gif", "bmp", "webp", "svg", "ico", "tiff", "tif", "heic", "heif"
    )
    private val videoExtensions = setOf(
        "mp4", "avi", "mkv", "mov", "wmv", "flv", "webm", "3gp", "m4v", "ts", "rmvb"
    )
    private val audioExtensions = setOf(
        "mp3", "wav", "aac", "flac", "ogg", "wma", "m4a", "opus", "mid", "midi"
    )
    private val documentExtensions = setOf(
        "txt", "md", "log", "csv", "xml", "json", "yaml", "yml", "ini", "cfg", "conf"
    )
    private val pdfExtensions = setOf("pdf")
    private val archiveExtensions = setOf(
        "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "lz4", "zst",
        // tar 的常用复合扩展名, 部分工具会直接使用
        "tgz", "tbz", "tbz2", "txz", "tzst", "tlz4"
    )
    private val codeExtensions = setOf(
        "kt", "java", "py", "js", "ts", "html", "css", "c", "cpp", "h", "hpp",
        "go", "rs", "swift", "rb", "php", "sh", "bat", "ps1", "sql", "gradle"
    )
    private val apkExtensions = setOf("apk", "xapk", "apks", "apkm")

    // ---- 图标细分类使用的扩展名集合 (在粗分类之外进一步区分具体类型) ----
    private val wordExtensions = setOf("doc", "docx")
    private val excelExtensions = setOf("xls", "xlsx", "csv")
    private val pptExtensions = setOf("ppt", "pptx")
    private val markdownExtensions = setOf("md", "markdown")
    private val jsonExtensions = setOf("json", "yaml", "yml", "xml", "ini", "cfg", "conf")
    private val textExtensions = setOf("txt", "log")
    private val fontExtensions = setOf("ttf", "otf", "woff", "woff2")
    private val ebookExtensions = setOf("epub", "mobi", "azw3", "fb2")
    private val isoExtensions = setOf("iso", "img")
    private val databaseExtensions = setOf("db", "sqlite", "sqlite3")
    private val htmlExtensions = setOf("html", "htm")
    private val shellExtensions = setOf("sh", "bat", "ps1")

    /** zip 内 APK 检测的最大层级: 根目录 1 层 + 进入 1 次文件夹 */
    private const val ZIP_APK_MAX_DEPTH = 2

    /** 安装器可直接处理的扩展名 (单 APK 与 xapk/apks/apkm 拆分包) */
    fun isInstallerPackage(extension: String): Boolean =
        extension.lowercase() in apkExtensions

    /** 纯文本文件 (文档与代码类): 可在应用内预览/编辑 */
    fun isTextExtension(extension: String): Boolean {
        val ext = extension.lowercase()
        return ext in documentExtensions || ext in codeExtensions
    }

    /** SQLite 数据库文件: 可在应用内浏览表结构并增删改数据 */
    fun isDatabaseExtension(extension: String): Boolean =
        extension.lowercase() in databaseExtensions

    /** 压缩包文件: 可在应用内浏览条目并解压 (由 libarchive 提供格式支持) */
    fun isArchiveExtension(extension: String): Boolean =
        extension.lowercase() in archiveExtensions

    /**
     * 安装器使用的 MIME 类型，需与 io.github.huidoudour.Installer 的入口校验保持一致。
     * zip 由安装器自行判断是否内含 APK，因此统一按二进制流传递。
     */
    fun getInstallerMimeType(extension: String): String = when (extension.lowercase()) {
        "apk" -> "application/vnd.android.package-archive"
        "xapk" -> "application/x-xapk"
        "apkm" -> "application/vnd.apkm"
        else -> "application/octet-stream"
    }

    /**
     * 快速检查压缩包内是否至少包含一个 APK。
     * 仅读取 zip 中央目录，不做解压，避免大文件产生额外 I/O。
     *
     * 只检查靠前的层级：压缩包根目录为第 1 层，每进入一次文件夹加 1 层，
     * 默认最多 2 层 (根 + 1 级文件夹)，更深的条目不再扫描。
     */
    fun zipContainsApk(file: File, maxDepth: Int = ZIP_APK_MAX_DEPTH): Boolean = try {
        ZipFile(file).use { zip ->
            zip.entries().asSequence().any { entry ->
                !entry.isDirectory &&
                    entry.name.endsWith(".apk", ignoreCase = true) &&
                    entryDepth(entry.name) <= maxDepth
            }
        }
    } catch (_: Exception) {
        false
    }

    /** 条目层级: 根目录下的条目为 1, 每多一级文件夹 +1 */
    private fun entryDepth(name: String): Int =
        name.count { it == '/' || it == '\\' } + 1

    fun getCategory(file: FileItem): FileCategory {
        if (file.isDirectory) return FileCategory.FOLDER
        val ext = file.extension.lowercase()
        return when (ext) {
            in imageExtensions -> FileCategory.IMAGE
            in videoExtensions -> FileCategory.VIDEO
            in audioExtensions -> FileCategory.AUDIO
            in documentExtensions -> FileCategory.DOCUMENT
            in pdfExtensions -> FileCategory.PDF
            in archiveExtensions -> FileCategory.ARCHIVE
            in codeExtensions -> FileCategory.CODE
            in apkExtensions -> FileCategory.APK
            else -> FileCategory.OTHER
        }
    }

    /**
     * 文件列表使用的类型图标资源。
     *
     * 在 [getCategory] 的粗分类基础上按扩展名进一步细分
     * (如 doc→DOC 字样、xls/csv→XLS、md→M、json/xml/ini→大括号等),
     * 统一返回 icons 模块 AppIcons 中的矢量图标。
     */
    @DrawableRes
    fun getFileIconRes(file: FileItem): Int =
        getFileIconRes(file.isDirectory, file.extension)

    /** 按目录标志与扩展名取图标, 供压缩包条目等没有 [FileItem] 的场景复用 */
    @DrawableRes
    fun getFileIconRes(isDirectory: Boolean, extension: String): Int = when {
        isDirectory -> AppIcons.fileDirectory
        else -> when (extension.lowercase()) {
            in apkExtensions -> AppIcons.fileApk
            // zip 单独使用 ZIP 字样图标, 其余压缩包仍用通用压缩图标
            "zip" -> AppIcons.fileZip
            in archiveExtensions -> AppIcons.fileArchive
            in audioExtensions -> AppIcons.fileAudio
            in videoExtensions -> AppIcons.fileVideo
            in imageExtensions -> AppIcons.fileImage
            in pdfExtensions -> AppIcons.filePdf
            in wordExtensions -> AppIcons.fileWord
            in excelExtensions -> AppIcons.fileExcel
            in pptExtensions -> AppIcons.filePpt
            in markdownExtensions -> AppIcons.fileMarkdown
            in jsonExtensions -> AppIcons.fileJson
            in textExtensions -> AppIcons.fileText
            in fontExtensions -> AppIcons.fileFont
            in ebookExtensions -> AppIcons.fileEbook
            in isoExtensions -> AppIcons.fileIso
            in databaseExtensions -> AppIcons.fileDatabase
            // html 与 shell 在 codeExtensions 内, 需先于 code 判断
            in htmlExtensions -> AppIcons.fileHtml
            in shellExtensions -> AppIcons.fileShell
            in codeExtensions -> AppIcons.fileCode
            else -> AppIcons.fileGeneric
        }
    }

    fun getMimeType(file: FileItem): String = when (getCategory(file)) {
        FileCategory.FOLDER -> "inode/directory"
        FileCategory.IMAGE -> "image/*"
        FileCategory.VIDEO -> "video/*"
        FileCategory.AUDIO -> "audio/*"
        FileCategory.DOCUMENT -> "text/plain"
        FileCategory.PDF -> "application/pdf"
        FileCategory.ARCHIVE -> "application/zip"
        FileCategory.CODE -> "text/plain"
        FileCategory.APK -> "application/vnd.android.package-archive"
        FileCategory.OTHER -> "application/octet-stream"
    }
}
