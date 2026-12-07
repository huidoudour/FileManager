package me.huidoudour.file.manager

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Process
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.system.exitProcess
import me.huidoudour.file.manager.model.FileItem
import me.huidoudour.file.manager.playback.AudioPlaybackService
import me.huidoudour.file.manager.ui.component.CrashReportDialog
import me.huidoudour.file.manager.ui.component.FileListScreen
import me.huidoudour.file.manager.ui.theme.FileManagerTheme
import me.huidoudour.file.manager.util.CrashLogStore
import me.huidoudour.file.manager.util.ShizukuFs
import me.huidoudour.file.manager.util.ShizukuManager
import me.huidoudour.file.manager.viewmodel.FileManagerViewModel
import me.huidoudour.file.manager.viewmodel.ThemeMode
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: FileManagerViewModel
    private var isPickerMode = false
    private var isSaveMode = false
    private var isCreateDocumentMode = false

    /** 是否正在执行"彻底退出"流程 (onDestroy 时据此结束进程) */
    private var exitingCompletely = false

    /**
     * 待打开的音频播放界面请求 (点击系统媒体通知回到应用时设置)；
     * 由 FileListScreen 消费后清空。
     */
    private var openPlayerRequest by mutableStateOf<FileItem?>(null)

    /**
     * 上次运行产生的、尚未提示过的崩溃报告。
     * 在 setContent 中异步读取 ACRA 写入的日志文件，避免阻塞启动。
     */
    private var pendingCrashReport by mutableStateOf<CrashLogStore.CrashLog?>(null)

    // 权限请求 launcher
    private val requestPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
            val allGranted = permissions.values.all { it }
            if (allGranted) {
                viewModel.refresh()
                Toast.makeText(this, getString(R.string.permission_granted), Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, getString(R.string.permission_denied), Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 初始化 ViewModel
        viewModel = ViewModelProvider(this)[FileManagerViewModel::class.java]

        // 检查是否是被其他 App 调用的文件选取模式
        handleIntent(intent)

        // 请求权限
        requestStoragePermissions()

        setContent {
            val themeMode by viewModel.themeMode.collectAsState()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            FileManagerTheme(darkTheme = darkTheme) {
                FileListScreen(
                    viewModel = viewModel,
                    openPlayerRequest = openPlayerRequest,
                    onOpenPlayerRequestConsumed = { openPlayerRequest = null },
                    onFileSelected = { file ->
                        if (isPickerMode) {
                            returnFileToCaller(file)
                        } else {
                            // 非选取模式点击文件：尝试用其他 App 打开
                            openFile(file)
                        }
                    },
                    onPickCancelled = {
                        setResult(RESULT_CANCELED)
                        finishWithSlideBack()
                    },
                    onSaveConfirmed = {
                        if (isCreateDocumentMode) performCreateDocument() else performFileSave()
                    },
                    onSaveCancelled = {
                        if (isCreateDocumentMode) {
                            cancelCreateDocument()
                        } else {
                            viewModel.clearSaveData()
                            setResult(RESULT_CANCELED)
                            finishWithSlideBack()
                        }
                    },
                    onShareFiles = { files ->
                        shareFiles(files)
                    },
                    onOpenWith = ::openFile,
                    onOpenWithChooser = ::openWith,
                    onInstallApk = { file -> installPackage(file) },
                    onExitApp = {
                        // 主动退出: 关闭界面后终止进程, 不留后台服务/内存占用
                        exitAppCompletely()
                    }
                )

                // 启动时异步读取最近一次未提示的崩溃报告 (ACRA 在崩溃时落盘)
                LaunchedEffect(Unit) {
                    // 被其他应用调起选取/保存/新建文件时不打断调用方
                    if (isPickerMode || isSaveMode || isCreateDocumentMode) return@LaunchedEffect
                    pendingCrashReport = withContext(Dispatchers.IO) {
                        CrashLogStore.latestUnseen(this@MainActivity)
                    }
                }
                pendingCrashReport?.let { log ->
                    CrashReportDialog(
                        log = log,
                        titleRes = R.string.crash_dialog_title,
                        showIntro = true,
                        onDelete = {
                            CrashLogStore.delete(log)
                            pendingCrashReport = null
                        },
                        onDismiss = { pendingCrashReport = null }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // 从 Shizuku 管理器返回后刷新授权状态 (用户可能在 Shizuku 界面内手动授权)
        ShizukuManager.updateState()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /**
     * 处理 Intent：文件选取/保存模式等
     */
    private fun handleIntent(intent: Intent?) {
        intent?.let {
            val action = it.action
            when (action) {
                Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
                    handleSendIntent(it)
                }
                Intent.ACTION_OPEN_DOCUMENT, Intent.ACTION_GET_CONTENT, Intent.ACTION_PICK -> {
                    isPickerMode = true
                    viewModel.setPickerMode(true)
                }
                Intent.ACTION_CREATE_DOCUMENT -> {
                    handleCreateDocumentIntent(it)
                }
                ACTION_OPEN_PLAYER -> {
                    // 系统媒体通知：回到应用并重新打开音频播放界面
                    requestOpenAudioPlayer()
                }
            }
        }
    }

    /**
     * 处理 ACTION_CREATE_DOCUMENT：其他 App 想通过本文件管理器选择导出位置。
     * 以调用方建议的文件名进入新建文档模式，用户选定目录后再创建文件并回传 URI。
     */
    private fun handleCreateDocumentIntent(intent: Intent) {
        isCreateDocumentMode = true
        isSaveMode = true
        val suggestedName = intent.getStringExtra(Intent.EXTRA_TITLE)
            ?: intent.data?.lastPathSegment
            ?: "untitled"
        viewModel.enterCreateDocumentMode(suggestedName)
    }

    /**
     * 点击系统媒体通知回到应用时：恢复音频播放界面。
     *
     * 后台播放的当前曲目路径由 [me.huidoudour.file.manager.playback.AudioPlaybackService]
     * 写入偏好设置，这里读取并转为请求交给 FileListScreen 打开播放对话框 (无缝续播当前曲目)。
     */
    private fun requestOpenAudioPlayer() {
        val path = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getString(KEY_AUDIO_CURRENT_PATH, null) ?: return
        val file = File(path)
        if (!file.isFile) return
        openPlayerRequest = file.toFileItem()
    }

    /** File -> FileItem 转换 (与 ViewModel / 播放对话框保持一致) */
    private fun File.toFileItem(): FileItem = FileItem(
        name = name,
        path = absolutePath,
        parentPath = parent ?: "",
        isDirectory = isDirectory,
        size = if (isFile) length() else 0L,
        lastModified = lastModified(),
        extension = if (isFile) extension else "",
        canRead = canRead(),
        canWrite = canWrite(),
        isHidden = isHidden
    )

    /**
     * 处理 ACTION_SEND / ACTION_SEND_MULTIPLE 分享意图
     */
    private fun handleSendIntent(intent: Intent) {
        isSaveMode = true
        viewModel.setSaveMode(true)

        val uris = mutableListOf<Uri>()
        var textContent: String? = null

        when (intent.action) {
            Intent.ACTION_SEND_MULTIPLE -> {
                @Suppress("DEPRECATION")
                intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris.addAll(it) }
            }
            Intent.ACTION_SEND -> {
                // 尝试获取文件 URI
                @Suppress("DEPRECATION")
                intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.let { uris.add(it) }
                // 如果分享的是文本内容 (无文件 URI)
                if (uris.isEmpty()) {
                    textContent = intent.getStringExtra(Intent.EXTRA_TEXT)
                }
            }
        }

        // 兼容部分 App 通过 ClipData 传递文件 Uri (不放入 EXTRA_STREAM)
        intent.clipData?.let { clip ->
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i).uri?.let { uris.add(it) }
            }
        }

        // 系统跨进程传递 Intent 时会自动把 EXTRA_STREAM 迁移进 ClipData (两者并存)，
        // 两处都收集会得到重复 Uri，导致同一文件被保存两份，这里统一去重。
        val uniqueUris = uris.distinct()

        if (uniqueUris.isEmpty() && textContent.isNullOrBlank()) {
            Toast.makeText(this, getString(R.string.save_failed, "未接收到可保存的内容"), Toast.LENGTH_SHORT).show()
            setResult(RESULT_CANCELED)
            finishWithSlideBack()
            return
        }

        viewModel.setSaveData(uniqueUris, textContent)
    }

    /**
     * 将选中的文件返回给调用方
     */
    private fun returnFileToCaller(fileItem: FileItem) {
        if (ShizukuFs.needsElevation(fileItem.path)) {
            // Android/data 文件: 导出到应用外部目录后再交给调用方
            viewModel.viewModelScope.launch {
                val local = withContext(Dispatchers.IO) { exportLocalCopy(fileItem) }
                if (local == null) {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.file_read_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                    setResult(RESULT_CANCELED)
                } else {
                    returnLocalFileToCaller(local)
                }
                finishWithSlideBack()
            }
            return
        }
        returnLocalFileToCaller(File(fileItem.path))
    }

    /** 把本地文件通过 FileProvider 返回给调用方 */
    private fun returnLocalFileToCaller(file: File) {
        if (!file.exists()) {
            setResult(RESULT_CANCELED)
            finishWithSlideBack()
            return
        }
        try {
            val uri: Uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )
            val resultIntent = Intent().apply {
                data = uri
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            setResult(RESULT_OK, resultIntent)
        } catch (_: Exception) {
            // 降级：直接用文件路径的 Uri
            val uri = Uri.fromFile(file)
            val resultIntent = Intent().apply {
                data = uri
            }
            setResult(RESULT_OK, resultIntent)
        }
        finishWithSlideBack()
    }

    /** 导出受限路径到应用外部目录; 失败返回 null */
    private suspend fun exportLocalCopy(fileItem: FileItem): File? =
        withContext(Dispatchers.IO) {
            runCatching {
                ShizukuFs.ensureLocalFile(
                    this@MainActivity,
                    fileItem.path,
                    fileItem.name,
                    fileItem.size,
                    fileItem.lastModified
                )
            }.getOrNull()
        }

    /**
     * 执行保存操作：将分享的文件写入当前浏览的目录
     */
    private fun performFileSave() {
        val destDir = viewModel.currentPath.value
        viewModel.viewModelScope.launch {
            val savedCount = viewModel.performSave()
            viewModel.clearSaveData()
            viewModel.refresh()
            if (savedCount > 0) {
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.save_success, File(destDir).name),
                    Toast.LENGTH_SHORT
                ).show()
                setResult(RESULT_OK)
                finishWithSlideBack()
            } else {
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.save_failed, ""),
                    Toast.LENGTH_SHORT
                ).show()
                setResult(RESULT_CANCELED)
                finishWithSlideBack()
            }
        }
    }

    /**
     * 执行新建文档 (ACTION_CREATE_DOCUMENT)：在当前浏览目录创建文件，
     * 并把带读写授权的 URI 回传给调用方。
     */
    private fun performCreateDocument() {
        viewModel.viewModelScope.launch {
            val file = viewModel.createDocumentInCurrentDir()
            viewModel.exitCreateDocumentMode()
            if (file == null) {
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.save_failed, ""),
                    Toast.LENGTH_SHORT
                ).show()
                setResult(RESULT_CANCELED)
                finishWithSlideBack()
                return@launch
            }
            try {
                val uri = FileProvider.getUriForFile(
                    this@MainActivity,
                    "${packageName}.fileprovider",
                    file
                )
                val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                // 结果 Intent 的授权标记在部分 ROM 上不会自动生效，这里显式授权给调用方
                callingActivity?.packageName?.let { caller ->
                    grantUriPermission(caller, uri, flags)
                }
                val resultIntent = Intent().apply {
                    data = uri
                    addFlags(flags)
                }
                setResult(RESULT_OK, resultIntent)
                viewModel.refresh()
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.created_item, file.name),
                    Toast.LENGTH_SHORT
                ).show()
            } catch (_: Exception) {
                // URI 生成失败时删除刚创建的空文件，避免留下无效文件
                file.delete()
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.create_failed),
                    Toast.LENGTH_SHORT
                ).show()
                setResult(RESULT_CANCELED)
            }
            finishWithSlideBack()
        }
    }

    /** 取消新建文档 (ACTION_CREATE_DOCUMENT) */
    private fun cancelCreateDocument() {
        viewModel.exitCreateDocumentMode()
        setResult(RESULT_CANCELED)
        finishWithSlideBack()
    }

    /**
     * 以"从左往右滑动"的返回动画关闭当前界面。
     *
     * 关闭时让本界面整体向右滑出屏幕、调用方界面从左侧滑入，
     * 也就是系统标准的 Activity 返回转场（不再使用自定义缩放/淡出）。
     */
    private fun finishWithSlideBack() {
        if (isFinishing) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Android 14+ 使用新的窗口动画 API
            overrideActivityTransition(
                OVERRIDE_TRANSITION_CLOSE,
                R.anim.slide_in_left,
                R.anim.slide_out_right
            )
            finish()
        } else {
            finish()
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
        }
    }

    /**
     * 彻底退出应用: 停止后台媒体服务 → 关闭界面并移除任务栈 → 在 onDestroy 中终止进程。
     *
     * 与 [finishWithSlideBack] 的区别: 后者只关闭当前界面, 进程仍可能被媒体前台服务等
     * 组件保活; 这里连进程一起结束。
     *
     * 终止进程放在 [onDestroy] 而不是延迟消息里: 界面关闭后进程可能立刻进入缓存并被
     * 系统冻结, 延迟任务不一定还会执行, 会出现"退出时灵时不灵"。
     */
    private fun exitAppCompletely() {
        if (exitingCompletely) return
        exitingCompletely = true
        Log.i(TAG, "exit requested: stop media service and remove task")
        // 先停掉媒体服务, 避免前台服务与媒体通知让进程继续存活
        try {
            stopService(Intent(this, AudioPlaybackService::class.java))
        } catch (_: Exception) {
            // 服务已停止时忽略
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(
                OVERRIDE_TRANSITION_CLOSE,
                R.anim.slide_in_left,
                R.anim.slide_out_right
            )
            finishAndRemoveTask()
        } else {
            finishAndRemoveTask()
            @Suppress("DEPRECATION")
            overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // 彻底退出: 界面销毁回调里直接结束自身进程 (确定性执行, 不依赖延迟任务)
        if (exitingCompletely) {
            Log.i(TAG, "kill process ${Process.myPid()} for exit")
            Process.killProcess(Process.myPid())
            exitProcess(0)
        }
    }

    companion object {
        private const val TAG = "MainActivity"

        /** APK 安装器包名 (正式版 / altApp 构建) */
        private val INSTALLER_PACKAGES = listOf(
            "io.github.huidoudour.Installer",
            "dev.huidoudour.installer"
        )

        /** 点击系统媒体通知重新打开播放界面的 Action (由 AudioPlaybackService 使用) */
        const val ACTION_OPEN_PLAYER = "me.huidoudour.file.manager.action.OPEN_PLAYER"

        /** 偏好文件名 (与 ViewModel / 播放对话框共用) */
        private const val PREFS_NAME = "file_manager_prefs"

        /** 后台播放当前曲目路径的偏好键 (由 AudioPlaybackService 写入) */
        private const val KEY_AUDIO_CURRENT_PATH = "audio_current_path"

        /** 目录的 MIME 类型 (照搬 MaterialFiles 的 MimeType.DIRECTORY) */
        private const val DIRECTORY_MIME_TYPE = "resource/folder"
    }

    /**
     * 分享文件或文件夹到其他 App (照搬 MaterialFiles 的 share())
     */
    private fun shareFiles(items: List<FileItem>) {
        if (items.isEmpty()) return
        viewModel.viewModelScope.launch {
            // 受限路径先导出为本地副本; 目录无法导出, 跳过
            val targets = withContext(Dispatchers.IO) {
                items.mapNotNull { item ->
                    val local = if (ShizukuFs.needsElevation(item.path)) {
                        if (item.isDirectory) null else exportLocalCopy(item)
                    } else {
                        File(item.path).takeIf { it.exists() }
                    }
                    local?.let { item to it }
                }
            }
            if (targets.isEmpty()) {
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.share_no_files),
                    Toast.LENGTH_SHORT
                ).show()
                return@launch
            }
            try {
                val uris = ArrayList<Uri>(targets.map { (_, file) ->
                    FileProvider.getUriForFile(
                        this@MainActivity,
                        "${packageName}.fileprovider",
                        file
                    )
                })
                val intent = if (uris.size == 1) {
                    val item = targets.first().first
                    Intent(Intent.ACTION_SEND).apply {
                        type = if (item.isDirectory) DIRECTORY_MIME_TYPE
                        else me.huidoudour.file.manager.util.FileTypeUtil.getMimeType(item)
                        putExtra(Intent.EXTRA_STREAM, uris[0])
                    }
                } else {
                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "*/*"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                    }
                }
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                startActivity(
                    Intent.createChooser(
                        intent,
                        getString(R.string.share_files_title, uris.size)
                    )
                )
            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.share_failed, e.message ?: ""),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    /**
     * 点击文件时的默认行为:
     * - apk / xapk / apks / apkm: 交给安装器安装；
     * - zip: 先快速检查是否内含 APK，含则交给安装器，否则按普通文件打开；
     * - 其他文件: 用其他 App 打开。
     */
    private fun openFile(fileItem: FileItem) {
        if (fileItem.isDirectory) {
            viewModel.navigateToDirectory(fileItem)
            return
        }
        // Android/data 内的文件对普通应用不可读: 先导出成本地副本再打开
        if (ShizukuFs.needsElevation(fileItem.path)) {
            viewModel.viewModelScope.launch {
                val local = exportLocalCopy(fileItem)
                if (local == null) {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.file_read_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    openLocalFile(fileItem, local)
                }
            }
            return
        }
        openLocalFile(fileItem, File(fileItem.path))
    }

    /** 打开普通路径或已导出的本地副本 */
    private fun openLocalFile(fileItem: FileItem, file: File) {
        if (!file.exists()) {
            Toast.makeText(this, getString(R.string.file_not_found), Toast.LENGTH_SHORT).show()
            return
        }

        val extension = fileItem.extension.lowercase()
        if (me.huidoudour.file.manager.util.FileTypeUtil.isInstallerPackage(extension)) {
            installPackage(file)
            return
        }

        if (extension == "zip") {
            // 只读取 zip 中央目录，且限定根层 + 1 级文件夹；检查放到后台避免阻塞主线程
            viewModel.viewModelScope.launch {
                val containsApk = withContext(Dispatchers.IO) {
                    me.huidoudour.file.manager.util.FileTypeUtil.zipContainsApk(file)
                }
                if (containsApk) {
                    installPackage(file)
                } else {
                    openFileWithViewer(fileItem, file)
                }
            }
            return
        }

        openFileWithViewer(fileItem, file)
    }

    /** 使用其他 App 打开文件 (ACTION_VIEW) */
    private fun openFileWithViewer(fileItem: FileItem, file: File = File(fileItem.path)) {
        try {
            val uri: Uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )
            val mimeType = me.huidoudour.file.manager.util.FileTypeUtil.getMimeType(fileItem)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            } else {
                Toast.makeText(this, getString(R.string.no_app_to_open), Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            Toast.makeText(
                this,
                getString(R.string.open_file_failed, e.message ?: ""),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    /**
     * 打开方式: 弹出系统应用选择器, 让用户自行挑选处理该文件的应用。
     * 与点击直接打开 (openFile) 的区别是不走默认应用, 也不把 APK 固定交给安装器。
     */
    private fun openWith(fileItem: FileItem) {
        if (fileItem.isDirectory) return
        if (ShizukuFs.needsElevation(fileItem.path)) {
            viewModel.viewModelScope.launch {
                val local = exportLocalCopy(fileItem)
                if (local == null) {
                    Toast.makeText(
                        this@MainActivity,
                        getString(R.string.file_read_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    openLocalWith(fileItem, local)
                }
            }
            return
        }
        openLocalWith(fileItem, File(fileItem.path))
    }

    /** 用系统"打开方式"选择器打开本地文件 */
    private fun openLocalWith(fileItem: FileItem, file: File) {
        if (!file.isFile) {
            Toast.makeText(this, getString(R.string.file_not_found), Toast.LENGTH_SHORT).show()
            return
        }
        try {
            val uri: Uri = FileProvider.getUriForFile(
                this,
                "${packageName}.fileprovider",
                file
            )
            val mimeType = me.huidoudour.file.manager.util.FileTypeUtil.getMimeType(fileItem)
            val target = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            // chooser 本身也带读权限标记, 避免部分系统版本在选择后丢失授权
            val chooser = Intent.createChooser(target, getString(R.string.action_open_with)).apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(
                this,
                getString(R.string.open_file_failed, e.message ?: ""),
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    /**
     * 将安装包交给安装器安装。
     *
     * 支持 apk / xapk / apks / apkm，以及内含 APK 的 zip；
     * 后三者由安装器自行解包，这里只需传递正确的 MIME 类型。
     */
    private fun installPackage(file: File) {
        try {
            val installerPackage = findInstallerPackage()
            if (installerPackage == null) {
                Toast.makeText(
                    this,
                    getString(R.string.installer_required),
                    Toast.LENGTH_LONG
                ).show()
                return
            }

            // 使用专用 Provider: 会把 zip 的 MIME 归一为二进制流, 通过安装器入口校验
            val uri: Uri = FileProvider.getUriForFile(
                this,
                "${packageName}.installerfileprovider",
                file
            )

            val mimeType = me.huidoudour.file.manager.util.FileTypeUtil
                .getInstallerMimeType(file.extension)

            // 构建 ACTION_VIEW Intent，锁定到指定安装器
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mimeType)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                setPackage(installerPackage)
            }

            // 授权 URI 给安装器
            grantUriPermission(
                installerPackage,
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
            startActivity(intent)
        } catch (e: Exception) {
            val msg = if (e is android.content.ActivityNotFoundException) {
                getString(R.string.installer_unsupported)
            } else {
                getString(R.string.install_failed, e.message ?: "")
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
        }
    }

    /** 返回已安装的安装器包名 (兼容 altApp 构建), 未安装时返回 null */
    private fun findInstallerPackage(): String? {
        for (pkg in INSTALLER_PACKAGES) {
            try {
                packageManager.getPackageInfo(pkg, 0)
                return pkg
            } catch (_: PackageManager.NameNotFoundException) {
                // 继续尝试下一个
            }
        }
        return null
    }

    /**
     * 请求存储权限
     */
    private fun requestStoragePermissions() {
        val permissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+ 需要 MANAGE_EXTERNAL_STORAGE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                arrayOf(
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO,
                    Manifest.permission.READ_MEDIA_AUDIO
                )
            } else {
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        } else {
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        }

        val needsPermission = permissions.any {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (needsPermission) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // Android 11+ 全文件访问权限
                if (!Environment.isExternalStorageManager()) {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = "package:$packageName".toUri()
                    }
                    startActivity(intent)
                }
            } else {
                requestPermissionLauncher.launch(permissions)
            }
        }
    }
}
