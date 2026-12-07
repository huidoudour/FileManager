package me.huidoudour.file.manager.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.huidoudour.file.manager.model.FileItem
import me.huidoudour.file.manager.util.ShizukuFs

/**
 * 本地文件解析状态: Android/data 等受限路径需要先经 Shizuku 导出到应用外部目录,
 * 这段时间界面显示加载中; 普通路径同步可读, 仅有一帧的初始化开销。
 */
internal data class LocalFileState(
    val file: File? = null,
    val loading: Boolean = true,
    val error: String? = null,
    /** 文件超过调用方允许的大小上限, 未执行导出 */
    val oversize: Boolean = false
)

/**
 * 为预览/编辑准备一个本应用可读的 [File]。
 *
 * - 普通路径: 直接使用原文件
 * - Android/data、Android/obb: 由 Shizuku 服务复制到应用外部缓存, 返回副本
 */
@Composable
internal fun rememberLocalFile(
    item: FileItem,
    maxExportBytes: Long = Long.MAX_VALUE
): LocalFileState {
    val context = LocalContext.current
    var state by remember(item.path, item.lastModified, item.size) {
        mutableStateOf(LocalFileState(loading = true))
    }
    LaunchedEffect(item.path, item.lastModified, item.size) {
        if (item.size > maxExportBytes) {
            // 超出上限时不做无谓的整文件复制, 由调用方展示“文件过大”
            state = LocalFileState(file = null, loading = false, oversize = true)
            return@LaunchedEffect
        }
        state = withContext(Dispatchers.IO) {
            try {
                val file = if (ShizukuFs.needsElevation(item.path)) {
                    ShizukuFs.ensureLocalFile(
                        context,
                        item.path,
                        item.name,
                        item.size,
                        item.lastModified
                    )
                } else {
                    File(item.path).takeIf { it.isFile }
                        ?: throw IllegalStateException("文件不存在")
                }
                LocalFileState(file = file, loading = false)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                LocalFileState(file = null, loading = false, error = e.message)
            }
        }
    }
    return state
}
