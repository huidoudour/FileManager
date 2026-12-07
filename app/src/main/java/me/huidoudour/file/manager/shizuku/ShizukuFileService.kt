package me.huidoudour.file.manager.shizuku

import android.content.Context
import android.util.Base64
import androidx.annotation.Keep
import java.io.File
import java.nio.file.Files

/**
 * Shizuku 用户服务 — 真正执行文件操作的地方。
 *
 * 该实例由 Shizuku 在独立进程中创建, 进程身份为 adb shell (UID 2000) 或 root (UID 0),
 * 因此可以读写普通应用无权访问的 `Android/data`、`Android/obb` 目录。
 * 不要在这里使用 ContentResolver / registerReceiver 等依赖普通应用上下文的 API。
 *
 * 生命周期: Shizuku 通过无参构造或 Context 构造创建实例; 停止服务时调用 [destroy]。
 */
class ShizukuFileService : IShizukuFileService.Stub {

    constructor() : super()

    /** Shizuku API v13 优先使用带 Context 的构造函数 */
    @Keep
    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : super()

    /** Shizuku 保留的销毁入口: 结束用户服务进程 */
    override fun destroy() {
        System.exit(0)
    }

    override fun list(path: String, showHidden: Boolean): List<String> {
        val dir = File(path)
        if (!dir.isDirectory) throw IllegalStateException("无法读取目录: $path")
        val children = dir.listFiles() ?: throw IllegalStateException("无法读取目录: $path")
        return children
            .asSequence()
            .filter { showHidden || !it.isHidden }
            .map { encode(it) }
            .toList()
    }

    override fun search(
        root: String,
        query: String,
        showHidden: Boolean,
        maxResults: Int
    ): List<String> {
        if (query.isBlank() || maxResults <= 0) return emptyList()
        val result = ArrayList<String>()
        val queue = ArrayDeque<File>().apply { add(File(root)) }
        while (queue.isNotEmpty() && result.size < maxResults) {
            val children = queue.removeFirst().listFiles() ?: continue
            for (child in children) {
                if (!showHidden && child.isHidden) continue
                if (child.isDirectory && !Files.isSymbolicLink(child.toPath())) {
                    queue.add(child)
                }
                if (child.name.contains(query, ignoreCase = true)) {
                    result.add(encode(child))
                    if (result.size >= maxResults) break
                }
            }
        }
        return result
    }

    override fun copy(src: String, dest: String, overwrite: Boolean) {
        val source = File(src)
        if (!source.exists()) throw IllegalStateException("源文件不存在: $src")
        val target = File(dest)
        if (source.absolutePath == target.absolutePath) return
        // 禁止把目录复制到自身内部
        if (source.isDirectory &&
            target.absolutePath.startsWith(source.absolutePath + File.separator)
        ) {
            throw IllegalStateException("不能复制到目录自身内部")
        }
        if (target.exists()) {
            if (!overwrite) return
            if (!deleteRecursively(target)) throw IllegalStateException("无法覆盖: $dest")
        }
        target.parentFile?.mkdirs()
        if (!copyRecursively(source, target)) throw IllegalStateException("复制失败: $src -> $dest")
    }

    override fun move(src: String, dest: String, overwrite: Boolean) {
        val source = File(src)
        if (!source.exists()) throw IllegalStateException("源文件不存在: $src")
        val target = File(dest)
        if (source.absolutePath == target.absolutePath) return
        if (source.isDirectory &&
            target.absolutePath.startsWith(source.absolutePath + File.separator)
        ) {
            throw IllegalStateException("不能移动到目录自身内部")
        }
        if (target.exists()) {
            if (!overwrite) return
            if (!deleteRecursively(target)) throw IllegalStateException("无法覆盖: $dest")
        }
        target.parentFile?.mkdirs()
        if (source.renameTo(target)) return
        // 跨卷等场景降级为复制 + 删除
        if (!copyRecursively(source, target) || !deleteRecursively(source)) {
            throw IllegalStateException("移动失败: $src -> $dest")
        }
    }

    override fun delete(path: String) {
        val file = File(path)
        if (!file.exists()) return
        if (!deleteRecursively(file)) throw IllegalStateException("删除失败: $path")
    }

    override fun createFile(path: String) {
        val file = File(path)
        file.parentFile?.mkdirs()
        if (file.exists()) return
        if (!file.createNewFile()) throw IllegalStateException("创建文件失败: $path")
    }

    override fun createDirectory(path: String) {
        val dir = File(path)
        if (dir.isDirectory) return
        if (!dir.mkdirs()) throw IllegalStateException("创建目录失败: $path")
    }

    override fun exists(path: String): Boolean = File(path).exists()

    override fun stat(path: String): String {
        val file = File(path)
        if (!file.exists()) throw IllegalStateException("文件不存在: $path")
        return buildString {
            append(if (file.isDirectory) 1 else 0).append('\t')
            append(if (file.isFile) file.length() else 0L).append('\t')
            append(file.lastModified()).append('\t')
            append(file.canRead()).append('\t')
            append(file.canWrite())
        }
    }

    override fun statTree(path: String): String {
        val root = File(path)
        if (!root.exists()) throw IllegalStateException("文件不存在: $path")
        var size = 0L
        var fileCount = 0
        var dirCount = 0
        val stack = ArrayDeque<File>().apply { add(root) }
        while (stack.isNotEmpty()) {
            val current = stack.removeLast()
            if (current.isDirectory && !Files.isSymbolicLink(current.toPath())) {
                dirCount++
                current.listFiles()?.forEach { stack.add(it) }
            } else {
                fileCount++
                size += current.length()
            }
        }
        if (root.isDirectory) dirCount = (dirCount - 1).coerceAtLeast(0)
        return "$size\t$fileCount\t$dirCount"
    }

    // ---------------------------------------------------------------------
    //  内部工具
    // ---------------------------------------------------------------------

    /** 编码单个条目, 名称与路径使用 Base64 避免制表符/换行等特殊字符破坏格式 */
    private fun encode(file: File): String {
        val name = Base64.encodeToString(file.name.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val path = Base64.encodeToString(file.absolutePath.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        return buildString {
            append(name).append('\t')
            append(if (file.isDirectory) 1 else 0).append('\t')
            append(if (file.isFile) file.length() else 0L).append('\t')
            append(file.lastModified()).append('\t')
            append(file.canRead()).append('\t')
            append(file.canWrite()).append('\t')
            append(file.isHidden).append('\t')
            append(path)
        }
    }

    private fun copyRecursively(src: File, dest: File): Boolean {
        return try {
            if (src.isDirectory && !Files.isSymbolicLink(src.toPath())) {
                if (!dest.exists() && !dest.mkdirs()) return false
                src.listFiles()?.forEach { child ->
                    if (!copyRecursively(child, File(dest, child.name))) return false
                }
                true
            } else {
                src.inputStream().use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                dest.setLastModified(src.lastModified())
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun deleteRecursively(file: File): Boolean {
        if (file.isDirectory && !Files.isSymbolicLink(file.toPath())) {
            file.listFiles()?.forEach { child ->
                if (!deleteRecursively(child)) return false
            }
        }
        return file.delete()
    }
}
