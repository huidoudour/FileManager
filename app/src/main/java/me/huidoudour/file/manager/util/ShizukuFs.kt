package me.huidoudour.file.manager.util

import android.content.Context
import android.util.Base64
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.huidoudour.file.manager.model.FileItem
import me.huidoudour.file.manager.shizuku.IShizukuFileService

/**
 * 基于 Shizuku 的文件系统桥接
 *
 * `Android/data` 与 `Android/obb` 对普通应用不可见, 本对象把列目录/增删改查等操作
 * 转发给以 shell 身份运行的 [me.huidoudour.file.manager.shizuku.ShizukuFileService]。
 *
 * 普通路径仍走 Java File API, 只有受限路径才需要 Shizuku, 避免无谓的跨进程开销。
 */
object ShizukuFs {

    /**
     * 受 scoped storage 保护的应用数据目录。
     * 兼容主存储 `/storage/emulated/0`、外部 SD 卡 `/storage/XXXX-XXXX` 以及 `/sdcard` 软链接。
     */
    private val restrictedPath = Regex(
        """^/(?:storage/[^/]+(?:/[^/]+)?|sdcard|mnt/sdcard)/Android/(?:data|obb)(?:/|$)"""
    )

    /** 导出到应用外部目录的缓存子目录名 */
    private const val CACHE_DIR_NAME = "shizuku_cache"

    private const val MAX_EXPORT_NAME_LENGTH = 80

    /** 串行化导出, 避免同一文件的多个预览请求并发写坏缓存副本 */
    private val exportMutex = Mutex()

    /** 该路径是否属于需要 Shizuku 才能访问的 Android/data 或 Android/obb */
    fun needsElevation(path: String): Boolean = restrictedPath.containsMatchIn(path)

    /** 是否为 Android/data 或 Android/obb 根目录 (普通应用 stat 也可能失败, 需按目录处理) */
    fun isRestrictedRoot(path: String): Boolean {
        val normalized = path.trimEnd('/')
        return normalized.endsWith("/Android/data") || normalized.endsWith("/Android/obb")
    }

    /** 是否已具备使用条件 (已安装、运行并授权) */
    fun isReady(): Boolean = ShizukuManager.state.value == ShizukuState.READY

    private suspend fun service(): IShizukuFileService = ShizukuManager.awaitService()

    // ---------------------------------------------------------------------
    //  目录 / 搜索
    // ---------------------------------------------------------------------

    suspend fun list(path: String, showHidden: Boolean): List<FileItem> =
        withContext(Dispatchers.IO) {
            service().list(path, showHidden).orEmpty().mapNotNull(::decodeEntry)
        }

    suspend fun search(
        root: String,
        query: String,
        showHidden: Boolean,
        maxResults: Int
    ): List<FileItem> = withContext(Dispatchers.IO) {
        service().search(root, query, showHidden, maxResults)
            .orEmpty()
            .mapNotNull(::decodeEntry)
    }

    private fun decodeEntry(encoded: String): FileItem? {
        // 名称/路径可能含制表符, 因此按固定列数切分后再取最后一列
        val parts = encoded.split('\t')
        if (parts.size < 8) return null
        return try {
            val name = String(Base64.decode(parts[0], Base64.NO_WRAP), Charsets.UTF_8)
            val path = String(Base64.decode(parts[7], Base64.NO_WRAP), Charsets.UTF_8)
            FileItem(
                name = name,
                path = path,
                parentPath = File(path).parent ?: "",
                isDirectory = parts[1] == "1",
                size = parts[2].toLongOrNull() ?: 0L,
                lastModified = parts[3].toLongOrNull() ?: 0L,
                extension = if (parts[1] == "1") "" else name.substringAfterLast('.', ""),
                canRead = parts[4].toBoolean(),
                canWrite = parts[5].toBoolean(),
                isHidden = parts[6].toBoolean()
            )
        } catch (_: Exception) {
            null
        }
    }

    // ---------------------------------------------------------------------
    //  增删改查
    // ---------------------------------------------------------------------

    suspend fun exists(path: String): Boolean = withContext(Dispatchers.IO) {
        if (needsElevation(path)) service().exists(path) else File(path).exists()
    }

    suspend fun delete(path: String): Boolean = withContext(Dispatchers.IO) {
        if (needsElevation(path)) {
            runCatchingOperation { service().delete(path) }.isSuccess
        } else {
            FileOperationUtil.deleteRecursively(File(path))
        }
    }

    /**
     * 复制文件/目录。
     * 源或目标任一位于受限目录时交给 Shizuku 服务, 否则使用本地 File API。
     */
    suspend fun copy(src: String, dest: String, overwrite: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (needsElevation(src) || needsElevation(dest)) {
                runCatchingOperation { service().copy(src, dest, overwrite) }.isSuccess
            } else {
                val destFile = File(dest)
                if (destFile.exists()) {
                    if (!overwrite) return@withContext true
                    if (!FileOperationUtil.deleteRecursively(destFile)) return@withContext false
                }
                FileOperationUtil.copyRecursively(File(src), destFile)
            }
        }

    /** 移动/重命名 */
    suspend fun move(src: String, dest: String, overwrite: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            if (needsElevation(src) || needsElevation(dest)) {
                runCatchingOperation { service().move(src, dest, overwrite) }.isSuccess
            } else {
                val destFile = File(dest)
                if (destFile.exists()) {
                    if (!overwrite) return@withContext true
                    if (!FileOperationUtil.deleteRecursively(destFile)) return@withContext false
                }
                FileOperationUtil.move(File(src), destFile)
            }
        }

    suspend fun createFile(path: String): Boolean = withContext(Dispatchers.IO) {
        if (needsElevation(path)) {
            runCatchingOperation { service().createFile(path) }.isSuccess
        } else {
            runCatching { File(path).createNewFile() }.getOrDefault(false)
        }
    }

    suspend fun createDirectory(path: String): Boolean = withContext(Dispatchers.IO) {
        if (needsElevation(path)) {
            runCatchingOperation { service().createDirectory(path) }.isSuccess
        } else {
            runCatching { File(path).mkdirs() }.getOrDefault(false)
        }
    }

    /** 递归统计目录: Triple(总大小, 文件数, 目录数) */
    suspend fun statTree(path: String): Triple<Long, Int, Int> = withContext(Dispatchers.IO) {
        if (needsElevation(path)) {
            val parts = service().statTree(path).split('\t')
            Triple(
                parts.getOrNull(0)?.toLongOrNull() ?: 0L,
                parts.getOrNull(1)?.toIntOrNull() ?: 0,
                parts.getOrNull(2)?.toIntOrNull() ?: 0
            )
        } else {
            FileOperationUtil.computeStats(File(path))
        }
    }

    // ---------------------------------------------------------------------
    //  本地缓存桥接 (供预览/编辑/分享使用)
    // ---------------------------------------------------------------------

    /**
     * 把受限路径的文件导出到应用外部文件目录, 返回可直接读取的本地副本。
     *
     * shell 进程可以写入本应用的 `Android/data/<包名>/files`, 该目录同时对本应用可读,
     * 因此作为跨权限边界的中转站。每个源路径对应一个缓存子目录,
     * 已缓存副本通过大小与修改时间校验, 源文件变化后自动重新导出。
     */
    suspend fun exportToLocal(
        context: Context,
        remotePath: String,
        displayName: String,
        size: Long,
        lastModified: Long
    ): File = withContext(Dispatchers.IO) {
        exportMutex.withLock {
            val baseDir = context.getExternalFilesDir(CACHE_DIR_NAME)
                ?: throw IllegalStateException("外部存储不可用, 无法读取该文件")
            // 每个源路径一个子目录, 缓存文件保持原始文件名 (分享/系统选择器显示更友好)
            val hash = remotePath.hashCode().toUInt().toString(16)
            val cacheDir = File(baseDir, hash)
            // 文件与校验信息分目录存放, 避免与用户文件重名
            val filesDir = File(cacheDir, "files")
            if (!filesDir.isDirectory && !filesDir.mkdirs()) {
                throw IllegalStateException("无法创建缓存目录")
            }
            val safeName = displayName
                .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
                .take(MAX_EXPORT_NAME_LENGTH)
                .ifBlank { "file" }
            val local = File(filesDir, safeName)
            val meta = File(cacheDir, "meta")
            val stamp = "$size:$lastModified"
            val cacheValid = local.isFile && local.length() == size &&
                runCatching { meta.isFile && meta.readText() == stamp }.getOrDefault(false)
            if (cacheValid) {
                return@withLock local
            }

            service().copy(remotePath, local.absolutePath, true)
            if (!local.isFile || local.length() != size) {
                if (local.exists()) local.delete()
                throw IllegalStateException("读取文件失败: $remotePath")
            }
            meta.writeText(stamp)
            local
        }
    }

    /** 获取可供本应用读取的本地文件; 普通路径直接返回原文件 */
    suspend fun ensureLocalFile(
        context: Context,
        remotePath: String,
        displayName: String,
        size: Long,
        lastModified: Long
    ): File = withContext(Dispatchers.IO) {
        if (!needsElevation(remotePath)) {
            val direct = File(remotePath)
            if (!direct.isFile) throw IllegalStateException("文件不存在: $remotePath")
            direct
        } else {
            exportToLocal(context, remotePath, displayName, size, lastModified)
        }
    }

    /** 把本地文件写回受限路径 (文本编辑器保存等场景) */
    suspend fun importFromLocal(localFile: File, remotePath: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatchingOperation {
                service().copy(localFile.absolutePath, remotePath, true)
            }.isSuccess
        }

    // ---------------------------------------------------------------------
    //  目录选择辅助
    // ---------------------------------------------------------------------

    /** 为受限目录生成一个不重名的目标路径 (普通路径可继续使用 File.exists) */
    suspend fun resolveUniquePath(dir: String, name: String): String {
        if (!needsElevation(dir)) {
            var candidate = File(dir, name)
            var index = 1
            val dot = name.lastIndexOf('.')
            val stem = if (dot > 0) name.substring(0, dot) else name
            val ext = if (dot > 0) name.substring(dot) else ""
            while (candidate.exists()) {
                candidate = File(dir, "${stem}_($index)$ext")
                index++
            }
            return candidate.absolutePath
        }
        var candidate = joinPath(dir, name)
        var index = 1
        val dot = name.lastIndexOf('.')
        val stem = if (dot > 0) name.substring(0, dot) else name
        val ext = if (dot > 0) name.substring(dot) else ""
        while (exists(candidate)) {
            candidate = joinPath(dir, "${stem}_($index)$ext")
            index++
        }
        return candidate
    }

    private fun joinPath(parent: String, name: String): String =
        if (parent.endsWith('/')) "$parent$name" else "$parent/$name"

    /** 与 [runCatching] 类似, 但协程取消必须继续向上传播 */
    private inline fun <T> runCatchingOperation(block: () -> T): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }
}
