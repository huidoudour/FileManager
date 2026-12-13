package me.huidoudour.file.manager.util

import android.content.Context
import android.os.SystemClock
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import me.zhanghai.android.libarchive.Archive
import me.zhanghai.android.libarchive.ArchiveEntry
import me.zhanghai.android.libarchive.ArchiveException

/**
 * 压缩包读取与解压。
 *
 * 读取/解压统一走 libarchive (zip / rar / 7z / tar / gz 等), 不依赖系统解压能力。
 * Android/data、Android/obb 等受限目录无法由本应用直接写入:
 * 先解压到应用缓存, 再逐项通过 Shizuku 合并写入目标目录。
 */
object ArchiveUtil {

    /** 单次读取的数据块大小 */
    private const val BUFFER_SIZE = 64 * 1024

    /** libarchive 打开文件时的读取块大小 */
    private const val OPEN_BLOCK_SIZE = 1024L * 1024L

    /** 受限目录解压时使用的缓存目录 */
    private const val STAGING_DIR_NAME = "archive-extract"

    /** 进度回调的最小间隔, 避免大量小文件时频繁切线程 */
    private const val PROGRESS_INTERVAL_MS = 100L

    data class Entry(
        val name: String,
        val isDirectory: Boolean,
        val size: Long,
        val lastModified: Long,
        val encrypted: Boolean
    )

    data class Listing(
        val format: String,
        val entries: List<Entry>,
        val fileCount: Int,
        val folderCount: Int,
        val totalSize: Long,
        val hasEncryptedEntries: Boolean
    )

    sealed interface ListResult {
        data class Success(val listing: Listing) : ListResult
        data class Failure(val message: String) : ListResult
    }

    /**
     * 解压进度。
     * [total] 为 0 表示当前处于无法估算总量的阶段 (写回受限目录), 界面应显示不确定进度。
     */
    data class Progress(val processed: Int, val total: Int, val currentName: String)

    data class ExtractResult(
        val extracted: Int,
        val failed: Int,
        val error: String? = null,
        /** 创建的目录数 (仅用于判断是否产生了实际改动) */
        val directories: Int = 0
    )

    /** 拼接路径, 避免出现重复斜杠 */
    fun joinPath(parent: String, name: String): String {
        val base = parent.trimEnd('/')
        return if (base.isEmpty()) "/$name" else "$base/$name"
    }

    /** 由压缩包文件名推导默认解压目录名 (foo.tar.gz -> foo) */
    fun suggestedDirectoryName(fileName: String): String {
        val lower = fileName.lowercase()
        val suffixes = listOf(
            ".tar.gz", ".tar.bz2", ".tar.xz", ".tar.zst", ".tar.lz4", ".tar.lzma",
            ".tgz", ".tbz2", ".tbz", ".txz", ".tzst", ".tlz4",
            ".gz", ".bz2", ".xz", ".lz4", ".zst"
        )
        suffixes.firstOrNull { lower.endsWith(it) && fileName.length > it.length }?.let {
            return fileName.dropLast(it.length)
        }
        val dot = fileName.lastIndexOf('.')
        return if (dot > 0 && dot < fileName.length - 1) fileName.substring(0, dot) else fileName
    }

    /** 读取条目列表; [password] 仅用于加密压缩包的元数据读取 */
    suspend fun list(archiveFile: File, password: String? = null): ListResult =
        withContext(Dispatchers.IO) {
            if (!archiveFile.isFile) return@withContext ListResult.Failure("文件不存在")
            var archive = 0L
            var opened = false
            try {
                archive = Archive.readNew()
                Archive.readSupportFormatAll(archive)
                Archive.readSupportFilterAll(archive)
                if (!password.isNullOrEmpty()) {
                    Archive.readAddPassphrase(archive, password.toByteArray(Charsets.UTF_8))
                }
                Archive.readOpenFileName(
                    archive,
                    archiveFile.absolutePath.toByteArray(Charsets.UTF_8),
                    OPEN_BLOCK_SIZE
                )
                opened = true
                val format = Archive.formatName(archive)
                    ?.toString(Charsets.UTF_8)
                    ?.trim()
                    .orEmpty()

                val entries = ArrayList<Entry>()
                var fileCount = 0
                var folderCount = 0
                var totalSize = 0L
                var encrypted = false
                while (true) {
                    val header = Archive.readNextHeader(archive)
                    if (header == 0L) break
                    val rawName = ArchiveEntry.pathnameUtf8(header) ?: continue
                    val name = normalizeEntryName(rawName) ?: continue
                    val filetype = if (ArchiveEntry.filetypeIsSet(header)) {
                        ArchiveEntry.filetype(header)
                    } else {
                        0
                    }
                    val isDirectory = filetype == ArchiveEntry.AE_IFDIR ||
                        (filetype == 0 && (rawName.endsWith('/') || rawName.endsWith('\\')))
                    // 符号链接、设备文件、硬链接不进入列表, 避免解压出错误内容
                    if (!isDirectory && filetype != 0 && (filetype != ArchiveEntry.AE_IFREG ||
                            ArchiveEntry.hardlinkIsSet(header))
                    ) {
                        continue
                    }
                    val size = if (isDirectory) 0L else ArchiveEntry.size(header).coerceAtLeast(0L)
                    val entryEncrypted = ArchiveEntry.isEncrypted(header)
                    val mtime = ArchiveEntry.mtime(header)
                    entries += Entry(
                        name = name,
                        isDirectory = isDirectory,
                        size = size,
                        lastModified = if (mtime > 0) mtime * 1000L else 0L,
                        encrypted = entryEncrypted
                    )
                    if (isDirectory) {
                        folderCount++
                    } else {
                        fileCount++
                        totalSize += size
                    }
                    if (entryEncrypted) encrypted = true
                }
                ListResult.Success(
                    Listing(
                        format = format,
                        entries = entries,
                        fileCount = fileCount,
                        folderCount = folderCount,
                        totalSize = totalSize,
                        hasEncryptedEntries = encrypted
                    )
                )
            } catch (e: ArchiveException) {
                ListResult.Failure(e.message ?: "无法读取压缩包")
            } catch (e: IOException) {
                ListResult.Failure(e.message ?: "无法读取压缩包")
            } finally {
                closeArchive(archive, opened)
            }
        }

    /**
     * 解压 [targetNames] 指定的条目 (目录条目用于保留空目录) 到 [destination]。
     * [stripPrefix] 会从条目名中裁掉, 用于“只解压某个子目录的内容”。
     * 受限目录会先解压到缓存再经 Shizuku 写回, 已存在的同名文件/目录按覆盖处理。
     */
    suspend fun extract(
        context: Context,
        archiveFile: File,
        destination: String,
        targetNames: Set<String>,
        password: String? = null,
        stripPrefix: String = "",
        onProgress: suspend (Progress) -> Unit
    ): ExtractResult {
        if (targetNames.isEmpty()) return ExtractResult(0, 0)
        val dest = destination.trim().trimEnd('/').ifEmpty { "/" }
        if (dest != "/" && !dest.startsWith("/")) {
            return ExtractResult(0, 0, "目标路径必须是绝对路径")
        }
        if (ShizukuFs.needsElevation(dest)) {
            return extractToRestricted(
                context, archiveFile, dest, targetNames, password, stripPrefix, onProgress
            )
        }
        return withContext(Dispatchers.IO) {
            val destDir = File(dest)
            if (destDir.exists() && !destDir.isDirectory) {
                return@withContext ExtractResult(0, 0, "目标路径不是目录")
            }
            if (!destDir.isDirectory && !destDir.mkdirs()) {
                return@withContext ExtractResult(0, 0, "无法创建目标目录")
            }
            extractStreaming(archiveFile, destDir, targetNames, password, stripPrefix, onProgress)
        }
    }

    private suspend fun extractToRestricted(
        context: Context,
        archiveFile: File,
        destination: String,
        targetNames: Set<String>,
        password: String?,
        stripPrefix: String,
        onProgress: suspend (Progress) -> Unit
    ): ExtractResult {
        // Shizuku 服务以 shell 身份运行, 无法读取应用内部存储, 中转目录必须放在外部存储
        val stagingRoot = context.getExternalFilesDir(STAGING_DIR_NAME)
            ?: context.externalCacheDir
            ?: return ExtractResult(0, 0, "外部存储不可用, 无法解压到该目录")
        val staging = File(stagingRoot, UUID.randomUUID().toString()).apply { mkdirs() }
        try {
            val local = withContext(Dispatchers.IO) {
                extractStreaming(
                    archiveFile, staging, targetNames, password, stripPrefix, onProgress
                )
            }
            if (staging.listFiles()?.isNotEmpty() != true) return local

            onProgress(Progress(0, 0, ""))
            val summary = importStaged(staging, destination, onProgress)
            return ExtractResult(
                extracted = summary.imported,
                failed = local.failed + summary.failed,
                error = summary.error ?: local.error,
                directories = summary.directories
            )
        } finally {
            runCatching { staging.deleteRecursively() }
        }
    }

    /** 把缓存中的解压结果逐项合并写入受限目录 (目录先创建, 文件覆盖同名) */
    private data class ImportSummary(
        val imported: Int,
        val directories: Int,
        val failed: Int,
        val error: String?
    )

    private suspend fun importStaged(
        staging: File,
        remoteRoot: String,
        onProgress: suspend (Progress) -> Unit
    ): ImportSummary {
        var imported = 0
        var directories = 0
        var failed = 0
        var firstError: String? = null
        var lastEmit = 0L

        suspend fun visit(dir: File, remoteDir: String) {
            val children = dir.listFiles() ?: return
            for (child in children) {
                currentCoroutineContext().ensureActive()
                val remote = joinPath(remoteDir, child.name)
                val relative = child.relativeTo(staging).invariantSeparatorsPath
                val ok = if (child.isDirectory) {
                    // 目标目录已存在时 mkdirs() 返回 false, 需额外确认
                    ShizukuFs.createDirectory(remote) || ShizukuFs.exists(remote)
                } else {
                    ShizukuFs.importFromLocal(child, remote)
                }
                if (!ok) {
                    failed++
                    if (firstError == null) firstError = "写入目标失败: $relative"
                    continue
                }
                if (child.isDirectory) {
                    directories++
                    visit(child, remote)
                } else {
                    imported++
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastEmit >= PROGRESS_INTERVAL_MS) {
                        lastEmit = now
                        onProgress(Progress(imported, 0, relative))
                    }
                }
            }
        }

        visit(staging, remoteRoot)
        onProgress(Progress(imported, imported, ""))
        return ImportSummary(imported, directories, failed, firstError)
    }

    private suspend fun extractStreaming(
        archiveFile: File,
        destRoot: File,
        targetNames: Set<String>,
        password: String?,
        stripPrefix: String,
        onProgress: suspend (Progress) -> Unit
    ): ExtractResult {
        var archive = 0L
        var opened = false
        var extracted = 0
        var directories = 0
        var failed = 0
        var firstError: String? = null
        var lastEmit = 0L
        val total = targetNames.size

        suspend fun emit(processed: Int, name: String) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastEmit >= PROGRESS_INTERVAL_MS) {
                lastEmit = now
                onProgress(Progress(processed, total, name))
            }
        }

        try {
            archive = Archive.readNew()
            Archive.readSupportFormatAll(archive)
            Archive.readSupportFilterAll(archive)
            if (!password.isNullOrEmpty()) {
                Archive.readAddPassphrase(archive, password.toByteArray(Charsets.UTF_8))
            }
            Archive.readOpenFileName(
                archive,
                archiveFile.absolutePath.toByteArray(Charsets.UTF_8),
                OPEN_BLOCK_SIZE
            )
            opened = true

            val canonicalRoot = destRoot.canonicalFile
            val rootPrefix = canonicalRoot.path.trimEnd(File.separatorChar) + File.separator
            val buffer = ByteBuffer.allocate(BUFFER_SIZE)
            while (true) {
                currentCoroutineContext().ensureActive()
                val header = Archive.readNextHeader(archive)
                if (header == 0L) break
                val rawName = ArchiveEntry.pathnameUtf8(header) ?: continue
                val name = normalizeEntryName(rawName) ?: continue
                if (name !in targetNames) continue
                val relative = if (stripPrefix.isEmpty()) {
                    name
                } else {
                    name.removePrefix(stripPrefix).trimStart('/')
                }
                if (relative.isEmpty()) continue

                val filetype = if (ArchiveEntry.filetypeIsSet(header)) {
                    ArchiveEntry.filetype(header)
                } else {
                    0
                }
                val isDirectory = filetype == ArchiveEntry.AE_IFDIR ||
                    (filetype == 0 && (rawName.endsWith('/') || rawName.endsWith('\\')))
                if (!isDirectory && filetype != 0 && (filetype != ArchiveEntry.AE_IFREG ||
                        ArchiveEntry.hardlinkIsSet(header))
                ) {
                    failed++
                    continue
                }

                val target = File(destRoot, relative)
                try {
                    if (isDirectory) {
                        if (!target.isDirectory && !target.mkdirs()) {
                            failed++
                            if (firstError == null) firstError = "无法创建目录: $name"
                        } else {
                            directories++
                        }
                    } else {
                        // 规范化后必须仍位于目标目录内, 双重防护路径穿越
                        val canonicalTarget = target.canonicalFile
                        if (!canonicalTarget.path.startsWith(rootPrefix)) {
                            failed++
                            if (firstError == null) firstError = "跳过不安全的路径: $name"
                            continue
                        }
                        val parent = canonicalTarget.parentFile
                        if (parent != null && !parent.isDirectory && !parent.mkdirs()) {
                            failed++
                            if (firstError == null) firstError = "无法创建目录: $name"
                            continue
                        }
                        if (canonicalTarget.isDirectory) canonicalTarget.deleteRecursively()
                        FileOutputStream(canonicalTarget).use { output ->
                            while (true) {
                                currentCoroutineContext().ensureActive()
                                buffer.clear()
                                Archive.readData(archive, buffer)
                                val read = buffer.position()
                                if (read <= 0) break
                                output.write(buffer.array(), 0, read)
                            }
                        }
                        extracted++
                    }
                } catch (e: ArchiveException) {
                    failed++
                    if (firstError == null) firstError = e.message ?: "解压失败: $name"
                    runCatching { Archive.readDataSkip(archive) }
                } catch (e: IOException) {
                    failed++
                    if (firstError == null) firstError = e.message ?: "写入失败: $name"
                    runCatching { Archive.readDataSkip(archive) }
                }
                emit(extracted + failed, name)
            }
        } catch (e: ArchiveException) {
            if (extracted == 0 && failed == 0 && directories == 0) {
                return ExtractResult(0, 0, e.message ?: "无法读取压缩包", directories)
            }
            if (firstError == null) firstError = e.message
        } finally {
            closeArchive(archive, opened)
        }

        onProgress(Progress(total, total, ""))
        return ExtractResult(extracted, failed, firstError, directories)
    }

    private fun closeArchive(archive: Long, opened: Boolean) {
        if (archive == 0L) return
        if (opened) runCatching { Archive.readClose(archive) }
        runCatching { Archive.readFree(archive) }
    }

    /** 统一分隔符并去掉 . / .. / 盘符, 阻止路径穿越; 返回 null 表示跳过该条目 */
    private fun normalizeEntryName(raw: String): String? {
        if (raw.any { it == '\u0000' }) return null
        val unified = raw.replace('\\', '/').trimStart('/')
        val parts = ArrayList<String>()
        for (part in unified.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> return null
                else -> parts += part
            }
        }
        if (parts.isEmpty()) return null
        // Windows 风格的盘符前缀 (C:) 没有意义, 去掉
        if (parts.first().matches(Regex("^[A-Za-z]:$"))) parts.removeAt(0)
        return parts.joinToString("/").ifEmpty { null }
    }
}
