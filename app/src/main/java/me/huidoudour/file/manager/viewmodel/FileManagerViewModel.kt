package me.huidoudour.file.manager.viewmodel

import android.annotation.SuppressLint
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.huidoudour.file.manager.R
import me.huidoudour.file.manager.model.FileItem
import me.huidoudour.file.manager.util.FileOperationUtil
import me.huidoudour.file.manager.util.FileSortUtil
import me.huidoudour.file.manager.util.NaturalOrderComparator
import me.huidoudour.file.manager.util.ShizukuFs
import me.huidoudour.file.manager.util.ShizukuManager
import me.huidoudour.file.manager.util.ShizukuState
import me.huidoudour.file.manager.util.SortMode
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 剪贴板数据 (复制/剪切) */
data class ClipboardData(val items: List<FileItem>, val isCut: Boolean)

/** 文件操作进度 */
data class OperationProgress(
    val title: String,
    val currentName: String,
    val processed: Int,
    val total: Int
)

/** 目录统计信息 (属性对话框用) */
data class DirStats(
    val size: Long,
    val fileCount: Int,
    val dirCount: Int,
    val finished: Boolean
)

/** 等待 Shizuku 授权成功后自动进入的目录 */
private data class PendingElevatedNavigation(
    val path: String,
    val recordHistory: Boolean,
    val fromPath: String
)

/** 保存模式传入的数据 */
data class SaveData(
    val uris: List<Uri>,
    val textContent: String? = null
)

/** 应用主题模式 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

class FileManagerViewModel(application: Application) : AndroidViewModel(application) {

    companion object {
        /** 存储根路径 */
        val storageRoot: String = Environment.getExternalStorageDirectory().absolutePath
        /** 新建文档模式下未提供文件名时的默认名称 */
        private const val DEFAULT_DOCUMENT_NAME = "untitled"
        /** 日期格式化 */
        @SuppressLint("ConstantLocale")
        private val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        /** SharedPreferences 键 */
        private const val PREFS_NAME = "file_manager_prefs"
        private const val KEY_LAST_PATH = "last_path"
        private const val KEY_SHOW_HIDDEN = "show_hidden"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_PINNED_FOLDERS = "pinned_folders"
        private const val KEY_SIZE_CACHE = "size_cache"
        private const val KEY_HIDDEN_QUICK_DIRS = "hidden_quick_dirs"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_SHOW_THUMBNAILS = "show_thumbnails"
        private const val KEY_SORT_DIR_FIRST = "sort_directories_first"
        /** 搜索结果上限 */
        private const val MAX_SEARCH_RESULTS = 300

        /** 侧栏快捷目录 id (用于显示设置持久化) */
        const val QUICK_DIR_INTERNAL = "quick_internal"
        const val QUICK_DIR_DOWNLOADS = "quick_downloads"
        const val QUICK_DIR_CAMERA = "quick_camera"
        const val QUICK_DIR_PICTURES = "quick_pictures"
        const val QUICK_DIR_VIDEOS = "quick_videos"
        const val QUICK_DIR_MUSIC = "quick_music"
        const val QUICK_DIR_DOCUMENTS = "quick_documents"
    }

    private val prefs =
        application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** 取字符串资源 */
    private fun str(resId: Int, vararg args: Any): String =
        getApplication<Application>().getString(resId, *args)

    // --- 状态 ---

    private val _currentPath = MutableStateFlow(storageRoot)
    val currentPath: StateFlow<String> = _currentPath.asStateFlow()

    private val _files = MutableStateFlow<List<FileItem>>(emptyList())
    val files: StateFlow<List<FileItem>> = _files.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /** 下拉刷新专用状态 (目录导航不会触发刷新指示器) */
    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    /** 当前错误是否由缺少 Shizuku 授权导致 (UI 据此显示"去授权"按钮) */
    private val _requiresShizuku = MutableStateFlow(false)
    val requiresShizuku: StateFlow<Boolean> = _requiresShizuku.asStateFlow()

    private val _sortMode = MutableStateFlow(SortMode.NAME)
    val sortMode: StateFlow<SortMode> = _sortMode.asStateFlow()

    private val _sortAscending = MutableStateFlow(true)
    val sortAscending: StateFlow<Boolean> = _sortAscending.asStateFlow()

    /** 排序时文件夹是否排在最前 */
    private val _sortDirectoriesFirst =
        MutableStateFlow(prefs.getBoolean(KEY_SORT_DIR_FIRST, true))
    val sortDirectoriesFirst: StateFlow<Boolean> = _sortDirectoriesFirst.asStateFlow()

    /** 多选: 已选中的文件路径集合 */
    private val _selectedPaths = MutableStateFlow<Set<String>>(emptySet())
    val selectedPaths: StateFlow<Set<String>> = _selectedPaths.asStateFlow()

    /**
     * 多选态: 与选中集合分离。
     * 取消最后一个勾选时不再退出多选, 顶栏与列表布局因此不会跳动;
     * 只有返回键 / 关闭按钮 / 完成一次批量操作才退出。
     */
    private val _selectionMode = MutableStateFlow(false)
    val selectionMode: StateFlow<Boolean> = _selectionMode.asStateFlow()

    /** 剪贴板 */
    private val _clipboard = MutableStateFlow<ClipboardData?>(null)
    val clipboard: StateFlow<ClipboardData?> = _clipboard.asStateFlow()

    /** 文件操作进度 (null 表示无操作进行中) */
    private val _operationProgress = MutableStateFlow<OperationProgress?>(null)
    val operationProgress: StateFlow<OperationProgress?> = _operationProgress.asStateFlow()

    /** 粘贴冲突的文件名列表 (null 表示无冲突待处理) */
    private val _pasteConflicts = MutableStateFlow<List<String>?>(null)
    val pasteConflicts: StateFlow<List<String>?> = _pasteConflicts.asStateFlow()

    /** 是否显示隐藏文件 */
    private val _showHidden = MutableStateFlow(prefs.getBoolean(KEY_SHOW_HIDDEN, false))
    val showHidden: StateFlow<Boolean> = _showHidden.asStateFlow()

    /** 侧栏中被隐藏的快捷目录 id 集合 */
    private val _hiddenQuickDirs = MutableStateFlow(loadHiddenQuickDirs())
    val hiddenQuickDirs: StateFlow<Set<String>> = _hiddenQuickDirs.asStateFlow()

    /** 主题模式 (跟随系统 / 浅色 / 深色) */
    private val _themeMode = MutableStateFlow(loadThemeMode())
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    /** 是否加载图片/视频缩略图 */
    private val _showThumbnails = MutableStateFlow(prefs.getBoolean(KEY_SHOW_THUMBNAILS, true))
    val showThumbnails: StateFlow<Boolean> = _showThumbnails.asStateFlow()

    /** 搜索状态 */
    private val _isSearchActive = MutableStateFlow(false)
    val isSearchActive: StateFlow<Boolean> = _isSearchActive.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<FileItem>>(emptyList())
    val searchResults: StateFlow<List<FileItem>> = _searchResults.asStateFlow()

    private val _isSearchLoading = MutableStateFlow(false)
    val isSearchLoading: StateFlow<Boolean> = _isSearchLoading.asStateFlow()

    private var searchJob: Job? = null

    /** 收藏目录路径列表 */
    private val _favorites = MutableStateFlow(loadFavorites())
    val favorites: StateFlow<List<String>> = _favorites.asStateFlow()

    /** 已标记计算大小的文件夹路径集合 */
    private val _pinnedFolders = MutableStateFlow(loadPinnedFolders())
    val pinnedFolders: StateFlow<Set<String>> = _pinnedFolders.asStateFlow()

    /** 文件夹大小缓存 (路径 -> 包含总字节数的 DirStats) */
    private val _folderSizeCache = MutableStateFlow<Map<String, DirStats>>(emptyMap())

    private var sizeComputeJob: Job? = null

    /** 轻提示消息 (Snackbar) */
    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    /** 属性对话框目标与统计 */
    private val _propertiesTarget = MutableStateFlow<FileItem?>(null)
    val propertiesTarget: StateFlow<FileItem?> = _propertiesTarget.asStateFlow()

    private val _propertiesStats = MutableStateFlow<DirStats?>(null)
    val propertiesStats: StateFlow<DirStats?> = _propertiesStats.asStateFlow()

    private var statsJob: Job? = null

    /** 导航历史: 后退/前进双栈 */
    private val backStack = ArrayDeque<String>()
    private val forwardStack = ArrayDeque<String>()

    private val _canGoBack = MutableStateFlow(false)
    val canGoBack: StateFlow<Boolean> = _canGoBack.asStateFlow()

    private val _canGoForward = MutableStateFlow(false)
    val canGoForward: StateFlow<Boolean> = _canGoForward.asStateFlow()

    /** 是否处于文件选取模式 */
    private val _pickerMode = MutableStateFlow(false)
    val pickerMode: StateFlow<Boolean> = _pickerMode.asStateFlow()

    /** 是否处于保存模式 (接收其他 App 分享的文件) */
    private val _saveMode = MutableStateFlow(false)
    val saveMode: StateFlow<Boolean> = _saveMode.asStateFlow()

    /** 保存模式下的待保存数据 */
    private var _saveData: SaveData? = null

    /** 保存模式下传入的文件总数 (用于 UI 显示) */
    private val _saveFileCount = MutableStateFlow(0)
    val saveFileCount: StateFlow<Int> = _saveFileCount.asStateFlow()

    /** 是否处于新建文档模式 (其他 App 通过 ACTION_CREATE_DOCUMENT 导出文件) */
    private val _createDocumentMode = MutableStateFlow(false)
    val createDocumentMode: StateFlow<Boolean> = _createDocumentMode.asStateFlow()

    /** 新建文档模式下调用方建议的文件名 */
    private val _createDocumentName = MutableStateFlow("")
    val createDocumentName: StateFlow<String> = _createDocumentName.asStateFlow()

    /** 点击 Android/data 后等待授权再自动进入的目标目录 */
    @Volatile
    private var pendingElevatedNavigation: PendingElevatedNavigation? = null

    init {
        // 授权成功后自动进入此前点击的受限目录
        viewModelScope.launch {
            ShizukuManager.state.collect { state ->
                if (state == ShizukuState.READY) {
                    val pending = pendingElevatedNavigation
                    if (pending != null) {
                        pendingElevatedNavigation = null
                        // 授权对话框期间未离开原目录时才自动跳转
                        if (_currentPath.value == pending.fromPath) {
                            loadDirectory(pending.path, pending.recordHistory)
                        }
                    } else {
                        // 在设置页完成授权后, 当前列表中的 data/obb 立即取消标红
                        markRestrictedRootsReadable()
                    }
                }
            }
        }
        // 用户拒绝授权时给出提示
        viewModelScope.launch {
            ShizukuManager.permissionResult.collect { granted ->
                if (!granted && pendingElevatedNavigation != null) {
                    pendingElevatedNavigation = null
                    _toastMessage.value = str(R.string.shizuku_permission_denied)
                }
            }
        }
        // 主线程仅派发，I/O 完全在后台
        viewModelScope.launch(Dispatchers.IO) {
            val startPath = getSavedPath()
            // 并行: 加载目录 + 恢复 Pin 缓存，互不阻塞
            launch { restoreSizeCache() }
            loadDirectory(startPath, recordHistory = false)
        }
    }

    // --- 公开方法 ---

    fun setPickerMode(enabled: Boolean) {
        _pickerMode.value = enabled
    }

    // --- 保存模式 (接收其他 App 分享/导出的文件) ---

    fun setSaveMode(enabled: Boolean) {
        _saveMode.value = enabled
    }

    /** 设置待保存的数据 (从 Intent 中提取的 URI 和文本) */
    fun setSaveData(uris: List<Uri>, textContent: String? = null) {
        _saveData = SaveData(uris, textContent)
        _saveFileCount.value = uris.size + (if (!textContent.isNullOrBlank()) 1 else 0)
        _saveMode.value = true
    }

    /**
     * 进入新建文档模式 (ACTION_CREATE_DOCUMENT)：
     * 复用保存模式的目录选择交互，由调用方随后在选定目录创建文件并回传 URI。
     */
    fun enterCreateDocumentMode(suggestedName: String) {
        // 只保留文件名部分，避免调用方传入路径分隔符导致在子目录创建
        val safeName = suggestedName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .ifBlank { DEFAULT_DOCUMENT_NAME }
        _createDocumentName.value = safeName
        _createDocumentMode.value = true
        _saveMode.value = true
    }

    /** 退出新建文档模式 */
    fun exitCreateDocumentMode() {
        _createDocumentMode.value = false
        _createDocumentName.value = ""
        clearSaveData()
    }

    /**
     * 在当前浏览目录创建待写入的空文件 (重名自动加序号)。
     * @return 创建成功的文件；目录不可写或创建失败时返回 null
     */
    suspend fun createDocumentInCurrentDir(): File? = withContext(Dispatchers.IO) {
        // 新建文档需要把 FileProvider URI 交给调用方持续写入，Android/data 下的文件
        // 无法由普通应用直接读写，这里不支持在该目录创建导出文件。
        if (ShizukuFs.needsElevation(_currentPath.value)) return@withContext null
        val dir = File(_currentPath.value)
        if (!dir.isDirectory || !dir.canWrite()) return@withContext null
        try {
            val file = resolveDestFile(dir, _createDocumentName.value.ifBlank { DEFAULT_DOCUMENT_NAME })
            if (file.createNewFile() || file.isFile) file else null
        } catch (_: Exception) {
            null
        }
    }

    /**
     * 执行保存操作：将待保存的数据写入当前目录
     * @return 成功保存的文件数
     */
    suspend fun performSave(): Int = withContext(Dispatchers.IO) {
        val data = _saveData ?: return@withContext 0
        val destDirPath = _currentPath.value
        val elevated = ShizukuFs.needsElevation(destDirPath)
        val resolver = getApplication<Application>().contentResolver
        // Android/data 下无法直接写入: 先写到应用外部临时目录, 再由 Shizuku 服务复制过去
        val tempDir = if (elevated) {
            getApplication<Application>().getExternalFilesDir("shizuku_tmp")?.apply { mkdirs() }
        } else null
        var saved = 0

        fun tempFile(): File {
            val dir = tempDir ?: throw IllegalStateException("外部存储不可用")
            return File(dir, "save_${System.nanoTime()}")
        }

        // 保存 URI 文件 (去重: 相同 Uri 只写入一次, 防止同一文件被保存多份)
        for (uri in data.uris.distinct()) {
            try {
                val name = queryDisplayName(uri, resolver)
                if (elevated) {
                    val temp = tempFile()
                    try {
                        resolver.openInputStream(uri)?.use { input ->
                            temp.outputStream().use { output -> input.copyTo(output) }
                        }
                        val destPath = ShizukuFs.resolveUniquePath(destDirPath, name)
                        if (ShizukuFs.copy(temp.absolutePath, destPath, overwrite = true)) saved++
                    } finally {
                        temp.delete()
                    }
                } else {
                    val destFile = resolveDestFile(File(destDirPath), name)
                    resolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    saved++
                }
            } catch (_: Exception) {
                // 跳过失败的文件
            }
        }

        // 保存文本内容
        if (!data.textContent.isNullOrBlank()) {
            try {
                val textName = "shared_text_${System.currentTimeMillis()}.txt"
                if (elevated) {
                    val temp = tempFile()
                    try {
                        temp.writeText(data.textContent)
                        val destPath = ShizukuFs.resolveUniquePath(destDirPath, textName)
                        if (ShizukuFs.copy(temp.absolutePath, destPath, overwrite = true)) saved++
                    } finally {
                        temp.delete()
                    }
                } else {
                    File(destDirPath, textName).writeText(data.textContent)
                    saved++
                }
            } catch (_: Exception) {
                // 文本保存失败
            }
        }

        saved
    }

    /** 查询 URI 的显示名称 */
    private fun queryDisplayName(uri: Uri, resolver: android.content.ContentResolver): String {
        try {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) return cursor.getString(idx)
                    }
                }
        } catch (_: Exception) { }
        // 降级：从 URI 路径提取文件名，或使用时间戳
        return uri.lastPathSegment?.substringAfterLast('/') ?: "file_${System.currentTimeMillis()}"
    }

    /** 解决目标文件冲突：重名则添加序号 */
    private fun resolveDestFile(dir: File, name: String): File {
        val baseName = name.ifBlank { "file_${System.currentTimeMillis()}" }
        val dotIndex = baseName.lastIndexOf('.')
        val stem = if (dotIndex > 0) baseName.substring(0, dotIndex) else baseName
        val ext = if (dotIndex > 0) baseName.substring(dotIndex) else ""

        var candidate = File(dir, baseName)
        var count = 1
        while (candidate.exists()) {
            candidate = File(dir, "${stem}_($count)$ext")
            count++
        }
        return candidate
    }

    fun clearSaveData() {
        _saveData = null
        _saveMode.value = false
        _saveFileCount.value = 0
    }

    /**
     * 加载指定目录的文件列表
     *
     * @param recordHistory 加载成功后是否将原路径记入后退栈 (后退/前进导航时传 false)
     */
    fun loadDirectory(path: String, recordHistory: Boolean = true) {
        // 点击 Android/data / obb: 未授权时先拉起 Shizuku 授权, 成功后自动进入
        if (ShizukuFs.needsElevation(path) && !ShizukuFs.isReady()) {
            requestElevatedAccess(path, recordHistory)
            return
        }
        viewModelScope.launch {
            _isLoading.value = true
            _errorMessage.value = null
            _requiresShizuku.value = false
            try {
                val fileList = withContext(Dispatchers.IO) {
                    // Android/data 与 Android/obb 交由 Shizuku 以 shell 身份读取
                    if (ShizukuFs.needsElevation(path)) {
                        if (!ShizukuFs.isReady()) {
                            _requiresShizuku.value = true
                            throw Exception(str(R.string.shizuku_access_required))
                        }
                        ShizukuFs.list(path, _showHidden.value)
                    } else {
                        val dir = File(path)
                        if (!dir.exists() || !dir.isDirectory) {
                            throw Exception(str(R.string.dir_not_accessible, path))
                        }
                        if (!dir.canRead()) {
                            throw Exception(str(R.string.no_read_permission, path))
                        }
                        val items = dir.listFiles()
                            ?.filter { _showHidden.value || !it.isHidden }
                            ?.mapTo(mutableListOf()) { toFileItem(it) }
                            ?: mutableListOf()
                        // 部分 ROM 会在普通应用的 Android 目录列表中隐藏 data/obb,
                        // 这里补上目录项, 点击后走 Shizuku 授权流程
                        ensureAndroidFolders(path, items)
                        items
                    }
                }
                val oldPath = _currentPath.value
                if (recordHistory && oldPath != path) {
                    backStack.addLast(oldPath)
                    forwardStack.clear()
                    updateNavState()
                }
                _currentPath.value = path
                _files.value = FileSortUtil.sort(
                    fileList, _sortMode.value, _sortAscending.value, _sortDirectoriesFirst.value
                )
                pruneSelection()
                saveCurrentPath()
            } catch (e: Exception) {
                _errorMessage.value = e.message ?: str(R.string.unknown_error)
                // 受限目录访问失败时, 引导用户检查 Shizuku 状态/授权
                if (ShizukuFs.needsElevation(path)) {
                    _requiresShizuku.value = true
                }
                _files.value = emptyList()
            } finally {
                _isLoading.value = false
                _isRefreshing.value = false
            }
        }
    }

    /** 已授权时把当前列表中的 Android/data、Android/obb 根目录标记为可读 (不再标红) */
    private fun markRestrictedRootsReadable() {
        val current = _files.value
        if (current.isEmpty()) return
        var changed = false
        val updated = current.map { item ->
            if (!item.canRead && ShizukuFs.isRestrictedRoot(item.path)) {
                changed = true
                item.copy(canRead = true, canWrite = true)
            } else {
                item
            }
        }
        if (changed) _files.value = updated
    }

    /**
     * 受限目录的授权入口: 已授权则直接加载; 未授权时发起请求并暂存目标目录。
     * Shizuku 未运行/未安装时提示用户先启动或安装。
     */
    private fun requestElevatedAccess(path: String, recordHistory: Boolean) {
        when (ShizukuManager.state.value) {
            // 状态在判断与调用之间刚变为可用: 直接重试
            ShizukuState.READY -> loadDirectory(path, recordHistory)

            ShizukuState.NO_PERMISSION -> {
                pendingElevatedNavigation = PendingElevatedNavigation(
                    path = path,
                    recordHistory = recordHistory,
                    fromPath = _currentPath.value
                )
                _requiresShizuku.value = false
                if (!ShizukuManager.requestPermission()) {
                    pendingElevatedNavigation = null
                    _requiresShizuku.value = true
                    _errorMessage.value = str(R.string.shizuku_access_required)
                }
            }

            else -> {
                _requiresShizuku.value = true
                _errorMessage.value = str(R.string.shizuku_access_required)
            }
        }
    }

    /**
     * 下拉刷新: 目录列表重新加载; 搜索状态下重新执行当前搜索
     */
    fun refresh() {
        _isRefreshing.value = true
        val query = _searchQuery.value
        if (_isSearchActive.value && query.isNotBlank()) {
            setSearchQuery(query)
        } else {
            loadDirectory(_currentPath.value)
        }
    }

    /**
     * 进入子目录
     */
    fun navigateToDirectory(fileItem: FileItem) {
        // 受限目录对普通应用不可读, 但点击时应交由 loadDirectory 触发授权流程
        if (fileItem.isDirectory &&
            (fileItem.canRead || ShizukuFs.needsElevation(fileItem.path))
        ) {
            clearSelection()
            loadDirectory(fileItem.path)
        }
    }

    /**
     * 返回上级目录 (MT 风格)
     */
    fun navigateUp(): Boolean {
        val currentPath = _currentPath.value
        if (currentPath == storageRoot || currentPath == "/") return false

        val parentFile = File(currentPath).parentFile
        if (parentFile != null) {
            val parentPath = parentFile.absolutePath
            // Android/data 内部目录对普通应用不可读, 但可以通过 Shizuku 返回
            val accessible = parentFile.canRead() ||
                (ShizukuFs.needsElevation(parentPath) && ShizukuFs.isReady())
            if (accessible) {
                loadDirectory(parentPath)
                return true
            }
        }
        return false
    }

    /**
     * 上一步 (后退历史栈)
     */
    fun navigateBack(): Boolean {
        val previousPath = backStack.removeLastOrNull() ?: return false
        forwardStack.addLast(_currentPath.value)
        updateNavState()
        loadDirectory(previousPath, recordHistory = false)
        return true
    }

    /**
     * 下一步 (前进历史栈)
     */
    fun navigateForward(): Boolean {
        val nextPath = forwardStack.removeLastOrNull() ?: return false
        backStack.addLast(_currentPath.value)
        updateNavState()
        loadDirectory(nextPath, recordHistory = false)
        return true
    }

    /**
     * 回到主目录 (存储根)
     */
    fun navigateHome() {
        if (_currentPath.value != storageRoot) {
            loadDirectory(storageRoot)
        }
    }

    private fun updateNavState() {
        _canGoBack.value = backStack.isNotEmpty()
        _canGoForward.value = forwardStack.isNotEmpty()
    }

    /**
     * 切换排序方式
     */
    fun setSortMode(mode: SortMode) {
        if (_sortMode.value == mode) {
            _sortAscending.value = !_sortAscending.value
        } else {
            _sortMode.value = mode
            _sortAscending.value = true
        }
        resortAll()
    }

    /**
     * 切换"文件夹在前"排序 (照搬 MaterialFiles 的 sortDirectoriesFirst)
     */
    fun toggleSortDirectoriesFirst() {
        _sortDirectoriesFirst.value = !_sortDirectoriesFirst.value
        prefs.edit { putBoolean(KEY_SORT_DIR_FIRST, _sortDirectoriesFirst.value) }
        resortAll()
    }

    /** 按当前排序设置重新排序文件列表与搜索结果 */
    private fun resortAll() {
        _files.value = FileSortUtil.sort(
            _files.value, _sortMode.value, _sortAscending.value, _sortDirectoriesFirst.value
        )
        _searchResults.value = FileSortUtil.sort(
            _searchResults.value, _sortMode.value, _sortAscending.value, _sortDirectoriesFirst.value
        )
    }

    /**
     * 复制路径文本到系统剪贴板
     */
    fun copyPathToClipboard(path: String) {
        val clipboard = getApplication<Application>()
            .getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("path", path))
        _toastMessage.value = str(R.string.path_copied)
    }

    /**
     * 格式化日期
     */
    fun formatDate(timestamp: Long): String {
        return dateFormat.format(Date(timestamp))
    }

    /** 清除错误信息 */
    fun clearError() {
        _errorMessage.value = null
        _requiresShizuku.value = false
    }

    /**
     * 保存当前路径（仅在非选取模式下持久化）
     */
    private fun saveCurrentPath() {
        if (!_pickerMode.value) {
            prefs.edit { putString(KEY_LAST_PATH, _currentPath.value) }
        }
    }

    /**
     * 读取上次保存的路径，验证有效性后返回；无效则返回存储根
     */
    private fun getSavedPath(): String {
        val saved = prefs.getString(KEY_LAST_PATH, null)
        if (saved != null) {
            val dir = File(saved)
            val accessible = if (ShizukuFs.needsElevation(saved)) {
                ShizukuFs.isReady()
            } else {
                dir.exists() && dir.isDirectory && dir.canRead()
            }
            if (accessible) return saved
        }
        return storageRoot
    }

    /** 浏览 Android 目录时补全 data/obb (系统可能对普通应用隐藏) */
    private fun ensureAndroidFolders(path: String, items: MutableList<FileItem>) {
        val androidDir = path.trimEnd('/')
        if (!androidDir.endsWith("/Android") ||
            !ShizukuFs.needsElevation("$androidDir/data")
        ) {
            return
        }
        // 已授权时按可读展示, 避免目录名被标红
        val granted = ShizukuFs.isReady()
        for (name in listOf("data", "obb")) {
            if (items.any { it.name == name }) continue
            items.add(
                FileItem(
                    name = name,
                    path = "$androidDir/$name",
                    parentPath = androidDir,
                    isDirectory = true,
                    size = 0L,
                    lastModified = 0L,
                    canRead = granted,
                    canWrite = granted,
                    isHidden = false
                )
            )
        }
    }

    /** File -> FileItem 转换 */
    private fun toFileItem(file: File): FileItem {
        val path = file.absolutePath
        // Android/data、Android/obb 根目录对普通应用 stat 可能失败, 但仍应按目录展示,
        // 点击后由 loadDirectory 触发 Shizuku 授权
        val restrictedRoot = ShizukuFs.isRestrictedRoot(path)
        val isDirectory = file.isDirectory || restrictedRoot
        // 已获得 Shizuku 授权时, data/obb 根目录按可读展示 (不再标红)
        val elevatedReadable = restrictedRoot && ShizukuFs.isReady()
        return FileItem(
            name = file.name,
            path = path,
            parentPath = file.parent ?: "",
            isDirectory = isDirectory,
            size = if (!isDirectory && file.isFile) file.length() else 0L,
            lastModified = file.lastModified(),
            extension = if (!isDirectory && file.isFile) file.extension else "",
            canRead = file.canRead() || elevatedReadable,
            canWrite = file.canWrite() || elevatedReadable,
            isHidden = file.isHidden
        )
    }

    // =========================================================================
    //  多选
    // =========================================================================

    /** 当前展示列表 (搜索中则为搜索结果) */
    private fun displayedList(): List<FileItem> =
        if (_isSearchActive.value && _searchQuery.value.isNotBlank()) _searchResults.value
        else _files.value

    fun toggleSelection(item: FileItem) {
        updateSelection(
            _selectedPaths.value.toMutableSet().apply {
                if (!add(item.path)) remove(item.path)
            }
        )
    }

    /** 全选当前列表 (空目录不进入多选态) */
    fun selectAll() {
        val all = displayedList().map { it.path }.toSet()
        if (all.isEmpty()) return
        updateSelection(all)
    }

    /** 全选 / 全不选: 当前列表已全选时改为清空选中 (清空后自动退出多选态) */
    fun toggleSelectAll() {
        val all = displayedList().map { it.path }.toSet()
        if (all.isEmpty()) return
        updateSelection(if (all.all { it in _selectedPaths.value }) emptySet() else all)
    }

    /** 反选当前列表 (反选后为空则自动退出多选态) */
    fun invertSelection() {
        val all = displayedList().map { it.path }.toSet()
        if (all.isEmpty()) return
        val selected = _selectedPaths.value
        updateSelection(all.filterNotTo(mutableSetOf()) { it in selected })
    }

    /** 退出多选并清空选中 */
    fun clearSelection() {
        _selectionMode.value = false
        _selectedPaths.value = emptySet()
    }

    /** 更新选中集合并同步多选态: 选中数量归零时自动退出多选 */
    private fun updateSelection(paths: Set<String>) {
        _selectedPaths.value = paths
        _selectionMode.value = paths.isNotEmpty()
    }

    /** 丢弃已不在当前列表中的选中项 (刷新后文件被外部删除等情况) */
    private fun pruneSelection() {
        if (_selectedPaths.value.isEmpty()) return
        val valid = displayedList().mapTo(HashSet()) { it.path }
        if (_selectedPaths.value.all { it in valid }) return
        updateSelection(_selectedPaths.value.filterTo(mutableSetOf()) { it in valid })
    }

    /** 当前选中的 FileItem 列表 */
    fun selectedItems(): List<FileItem> =
        displayedList().filter { it.path in _selectedPaths.value }

    // =========================================================================
    //  剪贴板 / 复制 / 移动
    // =========================================================================

    fun copyToClipboard(items: List<FileItem>) {
        if (items.isEmpty()) return
        _clipboard.value = ClipboardData(items, isCut = false)
        clearSelection()
        _toastMessage.value = str(R.string.copied_items, items.size)
    }

    fun cutToClipboard(items: List<FileItem>) {
        if (items.isEmpty()) return
        _clipboard.value = ClipboardData(items, isCut = true)
        clearSelection()
        _toastMessage.value = str(R.string.cut_items, items.size)
    }

    fun clearClipboard() {
        _clipboard.value = null
    }

    /** 请求粘贴: 检测冲突, 有冲突则先弹窗确认 */
    fun requestPaste() {
        val clip = _clipboard.value ?: return
        val destDirPath = _currentPath.value
        viewModelScope.launch(Dispatchers.IO) {
            // Shizuku 不可用时不阻塞粘贴流程, 具体失败在 performPaste 中统计
            val conflicts = runCatching {
                clip.items.mapNotNull { item ->
                    val destPath = childPath(destDirPath, File(item.path).name)
                    if (ShizukuFs.exists(destPath)) item.name else null
                }
            }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) {
                if (conflicts.isNotEmpty()) {
                    _pasteConflicts.value = conflicts
                } else {
                    performPaste(overwrite = false)
                }
            }
        }
    }

    /** 冲突处理: overwrite=true 覆盖 / false 跳过同名项 */
    fun resolvePasteConflict(overwrite: Boolean) {
        _pasteConflicts.value = null
        performPaste(overwrite)
    }

    fun cancelPasteConflict() {
        _pasteConflicts.value = null
    }

    private fun performPaste(overwrite: Boolean) {
        val clip = _clipboard.value ?: return
        val destDirPath = _currentPath.value
        val title = if (clip.isCut) str(R.string.moving) else str(R.string.copying)
        viewModelScope.launch {
            _operationProgress.value = OperationProgress(title, "", 0, clip.items.size)
            var failed = 0
            withContext(Dispatchers.IO) {
                clip.items.forEachIndexed { index, item ->
                    val srcPath = item.path
                    _operationProgress.value =
                        OperationProgress(title, item.name, index, clip.items.size)
                    if (!ShizukuFs.exists(srcPath)) {
                        failed++
                        return@forEachIndexed
                    }
                    val destPath = childPath(destDirPath, File(srcPath).name)
                    // 同一位置粘贴直接跳过
                    if (srcPath == destPath) return@forEachIndexed
                    // 禁止把目录粘贴到自己内部 (受限目录无法用 File.isDirectory 判断, 改为纯路径比较)
                    if (isSameOrChildPath(srcPath, destPath)) {
                        failed++
                        return@forEachIndexed
                    }
                    if (ShizukuFs.exists(destPath)) {
                        if (!overwrite) return@forEachIndexed
                        if (!ShizukuFs.delete(destPath)) {
                            failed++
                            return@forEachIndexed
                        }
                    }
                    val ok = if (clip.isCut) {
                        ShizukuFs.move(srcPath, destPath, overwrite = true)
                    } else {
                        ShizukuFs.copy(srcPath, destPath, overwrite = true)
                    }
                    if (!ok) failed++
                }
            }
            _operationProgress.value = null
            if (clip.isCut) _clipboard.value = null
            _toastMessage.value =
                if (failed == 0) str(R.string.operation_done)
                else str(R.string.operation_failed_items, failed)
            refresh()
        }
    }

    /** 拼接子路径 (兼容根路径以 / 结尾与常规路径) */
    private fun childPath(dir: String, name: String): String =
        if (dir.endsWith('/')) "$dir$name" else "$dir/$name"

    /** candidate 是否等于 parent 或位于 parent 内部 */
    private fun isSameOrChildPath(parent: String, candidate: String): Boolean {
        val base = parent.trimEnd('/')
        return candidate == base || candidate.startsWith("$base/")
    }

    // =========================================================================
    //  删除 / 重命名 / 新建
    // =========================================================================

    fun deleteFiles(items: List<FileItem>) {
        if (items.isEmpty()) return
        viewModelScope.launch {
            _operationProgress.value = OperationProgress(str(R.string.deleting), "", 0, items.size)
            var failed = 0
            withContext(Dispatchers.IO) {
                items.forEachIndexed { index, item ->
                    _operationProgress.value =
                        OperationProgress(str(R.string.deleting), item.name, index, items.size)
                    val ok = if (ShizukuFs.needsElevation(item.path)) {
                        ShizukuFs.delete(item.path)
                    } else {
                        FileOperationUtil.deleteRecursively(File(item.path))
                    }
                    if (!ok) failed++
                }
            }
            _operationProgress.value = null
            clearSelection()
            _toastMessage.value =
                if (failed == 0) str(R.string.deleted_items, items.size)
                else str(R.string.delete_failed_items, failed)
            refresh()
        }
    }

    fun renameFile(item: FileItem, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val parentPath = File(item.path).parent ?: ""
            val destPath = childPath(parentPath, newName)
            when {
                newName.isBlank() -> _toastMessage.value = str(R.string.name_empty)
                ShizukuFs.exists(destPath) -> _toastMessage.value = str(R.string.name_exists)
                !ShizukuFs.move(item.path, destPath, overwrite = false) ->
                    _toastMessage.value = str(R.string.rename_failed)
                else -> {
                    // 同步更新收藏中的旧路径
                    if (item.path in _favorites.value) {
                        toggleFavorite(item.path)
                        toggleFavorite(destPath)
                    }
                    _toastMessage.value = str(R.string.renamed_to, newName)
                }
            }
            clearSelection()
            refresh()
        }
    }

    fun createFolder(name: String) {
        createItem(name, isFolder = true)
    }

    fun createFile(name: String) {
        createItem(name, isFolder = false)
    }

    private fun createItem(name: String, isFolder: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val targetPath = childPath(_currentPath.value, name)
            when {
                name.isBlank() -> _toastMessage.value = str(R.string.name_empty)
                ShizukuFs.exists(targetPath) -> _toastMessage.value = str(R.string.name_exists)
                else -> {
                    val ok = if (isFolder) {
                        ShizukuFs.createDirectory(targetPath)
                    } else {
                        ShizukuFs.createFile(targetPath)
                    }
                    _toastMessage.value =
                        if (ok) str(R.string.created_item, name) else str(R.string.create_failed)
                }
            }
            refresh()
        }
    }

    // =========================================================================
    //  隐藏文件
    // =========================================================================

    fun setShowHidden(value: Boolean) {
        if (_showHidden.value == value) return
        _showHidden.value = value
        prefs.edit { putBoolean(KEY_SHOW_HIDDEN, value) }
        refresh()
    }

    // =========================================================================
    //  侧栏快捷目录显示设置
    // =========================================================================

    private fun loadHiddenQuickDirs(): Set<String> =
        prefs.getStringSet(KEY_HIDDEN_QUICK_DIRS, emptySet()).orEmpty()

    fun setQuickDirHidden(id: String, hidden: Boolean) {
        val current = _hiddenQuickDirs.value.toMutableSet()
        if (hidden) current.add(id) else current.remove(id)
        prefs.edit { putStringSet(KEY_HIDDEN_QUICK_DIRS, current) }
        _hiddenQuickDirs.value = current
    }

    // =========================================================================
    //  外观设置 (主题 / 缩略图)
    // =========================================================================

    private fun loadThemeMode(): ThemeMode =
        ThemeMode.entries.firstOrNull { it.name == prefs.getString(KEY_THEME_MODE, null) }
            ?: ThemeMode.SYSTEM

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        prefs.edit { putString(KEY_THEME_MODE, mode.name) }
    }

    fun setShowThumbnails(enabled: Boolean) {
        _showThumbnails.value = enabled
        prefs.edit { putBoolean(KEY_SHOW_THUMBNAILS, enabled) }
    }

    // =========================================================================
    //  搜索 (当前目录及子目录递归)
    // =========================================================================

    fun openSearch() {
        _isSearchActive.value = true
    }

    fun closeSearch() {
        searchJob?.cancel()
        _isSearchActive.value = false
        _searchQuery.value = ""
        _searchResults.value = emptyList()
        _isSearchLoading.value = false
        _isRefreshing.value = false
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
        searchJob?.cancel()
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            _isSearchLoading.value = false
            _isRefreshing.value = false
            return
        }
        val rootPath = _currentPath.value
        searchJob = viewModelScope.launch(Dispatchers.IO) {
            _isSearchLoading.value = true
            val showHidden = _showHidden.value
            val results = try {
                if (ShizukuFs.needsElevation(rootPath)) {
                    // Android/data 内由 shell 进程递归搜索, 一次性返回结果
                    ShizukuFs.search(rootPath, query, showHidden, MAX_SEARCH_RESULTS)
                } else {
                    val collected = mutableListOf<FileItem>()
                    val queue = ArrayDeque<File>().apply { add(File(rootPath)) }
                    while (queue.isNotEmpty() && collected.size < MAX_SEARCH_RESULTS) {
                        ensureActive()
                        val dir = queue.removeFirst()
                        val children = dir.listFiles() ?: continue
                        for (child in children) {
                            if (!showHidden && child.isHidden) continue
                            if (child.isDirectory) queue.add(child)
                            if (child.name.contains(query, ignoreCase = true)) {
                                collected.add(toFileItem(child))
                                if (collected.size >= MAX_SEARCH_RESULTS) break
                            }
                        }
                        // 增量刷新结果
                        _searchResults.value = collected.toList()
                    }
                    collected
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            _searchResults.value = FileSortUtil.sort(
                results, _sortMode.value, _sortAscending.value, _sortDirectoriesFirst.value
            )
            if (isActive) {
                _isSearchLoading.value = false
                _isRefreshing.value = false
            }
        }
    }

    // =========================================================================
    //  收藏
    // =========================================================================

    private fun loadFavorites(): List<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet())
            .orEmpty()
            .sortedWith(compareBy(NaturalOrderComparator) { File(it).name })

    fun isFavorite(path: String): Boolean = path in _favorites.value

    fun toggleFavorite(path: String) {
        val current = _favorites.value.toMutableSet()
        val added = current.add(path)
        if (!added) current.remove(path)
        prefs.edit { putStringSet(KEY_FAVORITES, current) }
        _favorites.value = current.sortedWith(compareBy(NaturalOrderComparator) { File(it).name })
        if (added) _toastMessage.value = str(R.string.favorite_added)
    }

    // =========================================================================
    //  Pin 文件夹大小缓存
    // =========================================================================

    /**
     * 缓存格式: 每行 "path<TAB>size<TAB>fileCount<TAB>dirCount<TAB>cachedAt(LastModified)"
     */
    private fun loadPinnedFolders(): Set<String> =
        prefs.getStringSet(KEY_PINNED_FOLDERS, emptySet()).orEmpty()

    fun isPinned(path: String): Boolean = path in _pinnedFolders.value

    /** 获取已缓存的文件夹大小信息 */
    fun getCachedFolderSize(path: String): DirStats? =
        _folderSizeCache.value[path]

    /**
     * 切换文件夹大小的计算标记。
     * 标记时立即后台计算并缓存；取消时清除缓存。
     */
    fun togglePinFolder(path: String) {
        val current = _pinnedFolders.value.toMutableSet()
        if (current.add(path)) {
            prefs.edit { putStringSet(KEY_PINNED_FOLDERS, current) }
            _pinnedFolders.value = current
            computeAndCacheSize(path)
            _toastMessage.value = str(R.string.pin_added)
        } else {
            current.remove(path)
            prefs.edit { putStringSet(KEY_PINNED_FOLDERS, current) }
            _pinnedFolders.value = current
            val newCache = _folderSizeCache.value.toMutableMap().apply { remove(path) }
            _folderSizeCache.value = newCache
            persistSizeCache()
            sizeComputeJob?.cancel()
            _toastMessage.value = str(R.string.pin_removed)
        }
    }

    /** 手动刷新某个已 Pin 文件夹的大小 (清缓存后重算) */
    fun refreshFolderSize(path: String) {
        if (path !in _pinnedFolders.value) return
        val newCache = _folderSizeCache.value.toMutableMap().apply { remove(path) }
        _folderSizeCache.value = newCache
        computeAndCacheSize(path)
        _toastMessage.value = str(R.string.pin_calculating)
    }

    /** 后台计算并缓存指定文件夹大小 */
    private fun computeAndCacheSize(path: String) {
        sizeComputeJob?.cancel()
        sizeComputeJob = viewModelScope.launch(Dispatchers.IO) {
            val (size, fileCount, dirCount) = if (ShizukuFs.needsElevation(path)) {
                runCatching { ShizukuFs.statTree(path) }.getOrNull() ?: return@launch
            } else {
                val dir = File(path)
                if (!dir.exists() || !dir.isDirectory) return@launch
                FileOperationUtil.computeStats(dir) { isActive }
            }
            if (!isActive) return@launch
            val stats = DirStats(size, fileCount, dirCount, finished = true)
            val newCache = _folderSizeCache.value.toMutableMap()
            newCache[path] = stats
            _folderSizeCache.value = newCache
            persistSizeCache()
        }
    }

    /** 持久化大小缓存到 SharedPreferences */
    private fun persistSizeCache() {
        val sb = StringBuilder()
        for ((path, stats) in _folderSizeCache.value) {
            val lm = File(path).lastModified()
            sb.append(path)
                .append('\t')
                .append(stats.size)
                .append('\t')
                .append(stats.fileCount)
                .append('\t')
                .append(stats.dirCount)
                .append('\t')
                .append(lm)
                .append('\n')
        }
        prefs.edit { putString(KEY_SIZE_CACHE, sb.toString()) }
    }

    /** 启动时恢复缓存：校验 lastModified，未变的直接恢复，已变的触发重算 */
    private fun restoreSizeCache() {
        val raw = prefs.getString(KEY_SIZE_CACHE, null) ?: return
        val pinned = _pinnedFolders.value
        if (pinned.isEmpty()) return
        val restored = mutableMapOf<String, DirStats>()
        var needRecompute = false
        for (line in raw.lines()) {
            if (line.isBlank()) continue
            val parts = line.split('\t')
            if (parts.size != 5) continue
            val path = parts[0]
            val size = parts[1].toLongOrNull() ?: continue
            val fileCount = parts[2].toIntOrNull() ?: continue
            val dirCount = parts[3].toIntOrNull() ?: continue
            val cachedLm = parts[4].toLongOrNull() ?: continue
            if (path !in pinned) continue
            // Android/data 内的路径无法用 File 取修改时间, 启动后重新统计一次
            val currentLm = if (ShizukuFs.needsElevation(path)) -1L
            else File(path).lastModified()
            if (currentLm == cachedLm) {
                restored[path] = DirStats(size, fileCount, dirCount, finished = true)
            } else {
                needRecompute = true
            }
        }
        _folderSizeCache.value = restored
        if (needRecompute) {
            // 后台重算已失效的
            sizeComputeJob = viewModelScope.launch(Dispatchers.IO) {
                for (path in pinned) {
                    if (isActive && path !in restored) {
                        computeAndCacheSize(path)
                    }
                }
            }
        }
    }

    // =========================================================================
    //  属性
    // =========================================================================

    fun showProperties(item: FileItem) {
        _propertiesTarget.value = item
        statsJob?.cancel()
        if (item.isDirectory) {
            _propertiesStats.value = DirStats(0L, 0, 0, finished = false)
            statsJob = viewModelScope.launch(Dispatchers.IO) {
                val stats = if (ShizukuFs.needsElevation(item.path)) {
                    runCatching { ShizukuFs.statTree(item.path) }.getOrNull()
                } else {
                    val (size, fileCount, dirCount) =
                        FileOperationUtil.computeStats(File(item.path)) { isActive }
                    Triple(size, fileCount, dirCount)
                }
                if (stats != null && isActive) {
                    _propertiesStats.value =
                        DirStats(stats.first, stats.second, stats.third, finished = true)
                }
            }
        } else {
            _propertiesStats.value = DirStats(item.size, 1, 0, finished = true)
        }
    }

    fun closeProperties() {
        statsJob?.cancel()
        _propertiesTarget.value = null
        _propertiesStats.value = null
    }

    /** 清除轻提示 */
    fun clearToast() {
        _toastMessage.value = null
    }
}
