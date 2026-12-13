package me.huidoudour.file.manager.ui.component

import android.view.WindowManager
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import me.huidoudour.file.manager.R
import me.huidoudour.file.manager.model.FileItem
import me.huidoudour.file.manager.util.ArchiveUtil
import me.huidoudour.file.manager.util.FileTypeUtil

/** 打开单个条目的临时解压目录 (位于应用缓存, 下次打开其他条目时清理) */
private const val OPEN_DIR_NAME = "archive-open"

/** 压缩包内的一个列表节点 (目录可能是隐式的, 即压缩包只记录了文件路径) */
private data class ArchiveNode(
    val name: String,
    val fullPath: String,
    val isDirectory: Boolean,
    val size: Long,
    val encrypted: Boolean
)

/**
 * 压缩包浏览与解压。
 *
 * 条目列表按当前目录惰性分组, 支持进入子目录、解压单个文件到缓存后用其他应用打开、
 * 以及整体/当前目录解压到指定目录; 受限路径 (Android/data 等) 由 [ArchiveUtil] 经 Shizuku 写回。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ArchiveBrowserDialog(
    item: FileItem,
    onSaved: () -> Unit,
    onOpenWith: ((FileItem) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val local = rememberLocalFile(item)

    var listResult by remember { mutableStateOf<ArchiveUtil.ListResult?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    var password by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var currentDir by remember { mutableStateOf("") }
    var extractNames by remember { mutableStateOf<Set<String>?>(null) }
    var extractPrefix by remember { mutableStateOf("") }
    var destination by remember { mutableStateOf("") }
    var extracting by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(ArchiveUtil.Progress(0, 0, "")) }
    var extractJob by remember { mutableStateOf<Job?>(null) }
    var openingEntry by remember { mutableStateOf("") }
    var lastOpenDir by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(local.file?.absolutePath, reloadKey, password) {
        val archiveFile = local.file ?: return@LaunchedEffect
        listResult = null
        listResult = ArchiveUtil.list(archiveFile, password.ifEmpty { null })
    }

    val listing = (listResult as? ArchiveUtil.ListResult.Success)?.listing
    val nodes = remember(listing, currentDir) {
        if (listing == null) emptyList() else buildNodes(listing.entries, currentDir)
    }
    val currentPrefix = if (currentDir.isEmpty()) "" else "$currentDir/"

    fun snackbar(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun requestExtract(names: Set<String>, prefix: String, subDir: String) {
        if (names.isEmpty()) {
            snackbar(context.getString(R.string.archive_empty))
            return
        }
        extractNames = names
        extractPrefix = prefix
        val base = ArchiveUtil.joinPath(
            item.parentPath,
            ArchiveUtil.suggestedDirectoryName(item.name)
        )
        destination = uniqueDestination(
            if (subDir.isEmpty()) base else ArchiveUtil.joinPath(base, subDir)
        )
    }

    fun startExtract(names: Set<String>, prefix: String, dest: String) {
        val archiveFile = local.file ?: return
        extractJob = scope.launch {
            extracting = true
            progress = ArchiveUtil.Progress(0, names.size, "")
            try {
                val result = ArchiveUtil.extract(
                    context = context,
                    archiveFile = archiveFile,
                    destination = dest,
                    targetNames = names,
                    password = password.ifEmpty { null },
                    stripPrefix = prefix,
                    onProgress = { progress = it }
                )
                if (result.extracted > 0 || result.directories > 0) onSaved()
                val message = when {
                    result.extracted == 0 && result.directories == 0 && result.error != null ->
                        context.getString(R.string.archive_extract_failed, result.error)
                    result.failed > 0 ->
                        context.getString(
                            R.string.archive_extract_partial,
                            result.extracted + result.directories,
                            result.failed
                        )
                    result.extracted == 0 && result.directories == 0 ->
                        context.getString(R.string.archive_empty)
                    else -> context.getString(
                        R.string.archive_extract_done,
                        result.extracted + result.directories,
                        dest
                    )
                }
                snackbarHostState.showSnackbar(message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.archive_extract_failed, e.message ?: "")
                )
            } finally {
                extracting = false
            }
        }
    }

    fun openEntry(node: ArchiveNode) {
        if (node.isDirectory) {
            currentDir = node.fullPath
            return
        }
        val archiveFile = local.file ?: return
        scope.launch {
            openingEntry = node.fullPath
            try {
                lastOpenDir?.deleteRecursively()
                val outDir = File(context.cacheDir, "$OPEN_DIR_NAME/${System.currentTimeMillis()}")
                outDir.mkdirs()
                // 保留条目在压缩包内的相对路径, 避免同名条目互相覆盖
                val result = ArchiveUtil.extract(
                    context = context,
                    archiveFile = archiveFile,
                    destination = outDir.absolutePath,
                    targetNames = setOf(node.fullPath),
                    password = password.ifEmpty { null },
                    onProgress = { }
                )
                val extracted = File(outDir, node.fullPath)
                if (result.extracted <= 0 || !extracted.isFile) {
                    outDir.deleteRecursively()
                    snackbar(
                        context.getString(
                            R.string.archive_entry_open_failed,
                            result.error ?: ""
                        )
                    )
                    return@launch
                }
                lastOpenDir = outDir
                val extractedItem = FileItem(
                    name = extracted.name,
                    path = extracted.absolutePath,
                    parentPath = extracted.parent.orEmpty(),
                    isDirectory = false,
                    size = extracted.length(),
                    lastModified = extracted.lastModified(),
                    extension = extracted.name.substringAfterLast('.', "")
                )
                if (onOpenWith != null) {
                    onOpenWith.invoke(extractedItem)
                } else {
                    snackbarHostState.showSnackbar(
                        context.getString(R.string.archive_entry_extracted, extracted.absolutePath)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(
                    context.getString(R.string.archive_entry_open_failed, e.message ?: "")
                )
            } finally {
                openingEntry = ""
            }
        }
    }

    Dialog(
        // 返回键: 先逐级退回压缩包内的上级目录, 已在根目录时才关闭
        onDismissRequest = {
            if (currentDir.isNotEmpty()) {
                currentDir = currentDir.substringBeforeLast('/', "")
            } else {
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Dialog 是独立窗口, 深色主题下需要显式把系统栏图标改成浅色
        val view = LocalView.current
        val lightSystemBarBackground = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        DisposableEffect(view, lightSystemBarBackground) {
            val window = (view.parent as? DialogWindowProvider)?.window
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            window?.let { WindowCompat.getInsetsController(it, view) }?.apply {
                isAppearanceLightStatusBars = lightSystemBarBackground
                isAppearanceLightNavigationBars = lightSystemBarBackground
            }
            onDispose { }
        }

        val subtitle = when {
            local.loading || (listResult == null && local.error == null) ->
                stringResource(R.string.archive_loading)
            local.error != null -> stringResource(R.string.archive_open_error)
            listing == null -> stringResource(R.string.archive_open_error)
            listing.format.isEmpty() -> stringResource(
                R.string.archive_summary_no_format,
                listing.fileCount,
                listing.folderCount,
                FileItem.formatSize(listing.totalSize)
            )
            else -> stringResource(
                R.string.archive_summary,
                listing.format,
                listing.fileCount,
                listing.folderCount,
                FileItem.formatSize(listing.totalSize)
            )
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = { showPasswordDialog = true }) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = stringResource(R.string.archive_password_title)
                            )
                        }
                        IconButton(
                            onClick = { reloadKey++ },
                            enabled = !extracting && !local.loading
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.db_refresh)
                            )
                        }
                        // 关闭放在右上角, 与视频播放器的操作栏保持一致
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.close)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (listing != null) {
                    Surface(tonalElevation = 3.dp) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .navigationBarsPadding()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val names = listing.entries
                                        .filter { it.name.startsWith(currentPrefix) }
                                        .map { it.name }
                                        .toSet()
                                    requestExtract(names, currentPrefix, currentDir)
                                },
                                modifier = Modifier.weight(1f),
                                enabled = currentDir.isNotEmpty() && !extracting
                            ) {
                                Text(stringResource(R.string.archive_extract_here))
                            }
                            Button(
                                onClick = {
                                    requestExtract(
                                        listing.entries.map { it.name }.toSet(),
                                        "",
                                        ""
                                    )
                                },
                                modifier = Modifier.weight(1f),
                                enabled = !extracting
                            ) {
                                Text(stringResource(R.string.archive_extract_all))
                            }
                        }
                    }
                }
            },
            contentWindowInsets = WindowInsets.safeDrawing
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when {
                    local.loading || (listResult == null && local.error == null) -> {
                        CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    }

                    local.error != null || listResult is ArchiveUtil.ListResult.Failure -> {
                        val message = local.error
                            ?: (listResult as ArchiveUtil.ListResult.Failure).message
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = stringResource(R.string.archive_read_failed, message),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { showPasswordDialog = true }) {
                                    Text(stringResource(R.string.archive_password_label))
                                }
                                OutlinedButton(
                                    onClick = {
                                        onDismiss()
                                        onOpenWith?.invoke(item)
                                    }
                                ) {
                                    Text(stringResource(R.string.archive_open_with))
                                }
                            }
                        }
                    }

                    listing != null && nodes.isEmpty() && currentDir.isEmpty() -> {
                        Text(
                            text = stringResource(R.string.archive_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    else -> {
                        LazyColumn(modifier = Modifier.fillMaxSize()) {
                            item(key = "__up__") {
                                if (currentDir.isNotEmpty()) {
                                    ArchiveUpRow(
                                        onClick = {
                                            currentDir = currentDir.substringBeforeLast('/', "")
                                        }
                                    )
                                } else {
                                    // 已在压缩包根目录: 用 "." 占住首行高度, 避免误点到第一个条目
                                    ArchiveRootPlaceholderRow()
                                }
                                HorizontalDivider()
                            }
                            items(nodes, key = { it.fullPath }) { node ->
                                ArchiveEntryRow(
                                    node = node,
                                    busy = openingEntry == node.fullPath,
                                    onClick = { openEntry(node) }
                                )
                                HorizontalDivider()
                            }
                        }
                    }
                }
            }
        }

        if (showPasswordDialog) {
            AlertDialog(
                onDismissRequest = { showPasswordDialog = false },
                title = { Text(stringResource(R.string.archive_password_title)) },
                text = {
                    Column {
                        Text(
                            text = stringResource(R.string.archive_password_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = passwordInput,
                            onValueChange = { passwordInput = it },
                            label = { Text(stringResource(R.string.archive_password_label)) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            password = passwordInput
                            showPasswordDialog = false
                            reloadKey++
                        }
                    ) {
                        Text(stringResource(R.string.archive_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showPasswordDialog = false }) {
                        Text(stringResource(R.string.archive_cancel))
                    }
                }
            )
        }

        val pendingNames = extractNames
        if (pendingNames != null && !extracting) {
            AlertDialog(
                onDismissRequest = { extractNames = null },
                title = { Text(stringResource(R.string.archive_extract_title)) },
                text = {
                    Column {
                        OutlinedTextField(
                            value = destination,
                            onValueChange = { destination = it },
                            label = { Text(stringResource(R.string.archive_extract_destination)) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.archive_extract_destination_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val dest = destination.trim()
                            extractNames = null
                            if (dest.isNotEmpty()) {
                                startExtract(pendingNames, extractPrefix, dest)
                            }
                        }
                    ) {
                        Text(stringResource(R.string.archive_confirm))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { extractNames = null }) {
                        Text(stringResource(R.string.archive_cancel))
                    }
                }
            )
        }

        if (extracting) {
            AlertDialog(
                onDismissRequest = { },
                properties = DialogProperties(
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false
                ),
                title = { Text(stringResource(R.string.archive_extracting)) },
                text = {
                    Column {
                        if (progress.total > 0) {
                            LinearProgressIndicator(
                                progress = {
                                    progress.processed.toFloat() / progress.total.toFloat()
                                },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (progress.total > 0) {
                            Text(
                                text = stringResource(
                                    R.string.archive_extracting_progress,
                                    progress.processed,
                                    progress.total
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (progress.currentName.isNotEmpty()) {
                            Text(
                                text = progress.currentName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { extractJob?.cancel() }) {
                        Text(stringResource(R.string.archive_cancel))
                    }
                }
            )
        }
    }
}

@Composable
private fun ArchiveUpRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "…",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.archive_up),
            style = MaterialTheme.typography.bodyLarge
        )
    }
}

@Composable
private fun ArchiveRootPlaceholderRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .clearAndSetSemantics { },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = ".",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
            )
        }
    }
}

@Composable
private fun ArchiveEntryRow(node: ArchiveNode, busy: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !busy, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(
                id = FileTypeUtil.getFileIconRes(
                    node.isDirectory,
                    node.name.substringAfterLast('.', "")
                )
            ),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
            tint = if (node.isDirectory) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = node.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        when {
            busy -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp
            )
            node.encrypted -> Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = stringResource(R.string.archive_encrypted),
                modifier = Modifier.size(18.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** 按当前目录分组, 目录在前、忽略大小写按名称排序; 只记录文件路径的目录会被补成隐式目录 */
private fun buildNodes(entries: List<ArchiveUtil.Entry>, dir: String): List<ArchiveNode> {
    val prefix = if (dir.isEmpty()) "" else "$dir/"
    val result = LinkedHashMap<String, ArchiveNode>()
    for (entry in entries) {
        if (!entry.name.startsWith(prefix)) continue
        val rest = entry.name.removePrefix(prefix)
        if (rest.isEmpty()) continue
        val slash = rest.indexOf('/')
        if (slash >= 0) {
            val childName = rest.substring(0, slash)
            val existing = result[childName]
            if (existing == null) {
                result[childName] = ArchiveNode(
                    name = childName,
                    fullPath = "$prefix$childName",
                    isDirectory = true,
                    size = 0L,
                    encrypted = false
                )
            }
        } else {
            result[rest] = ArchiveNode(
                name = rest,
                fullPath = entry.name,
                isDirectory = entry.isDirectory,
                size = entry.size,
                encrypted = entry.encrypted
            )
        }
    }
    return result.values.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
}

/** 目标目录已存在时追加序号, 避免覆盖用户已有的解压结果 */
private fun uniqueDestination(path: String): String {
    if (!File(path).exists()) return path
    var index = 1
    while (index <= 999) {
        val candidate = "$path ($index)"
        if (!File(candidate).exists()) return candidate
        index++
    }
    return path
}
