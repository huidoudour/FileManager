package me.huidoudour.file.manager.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkRemove
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.huidoudour.file.manager.R
import me.huidoudour.file.manager.icons.AppIcons
import me.huidoudour.file.manager.model.FileItem
import me.huidoudour.file.manager.ui.theme.FileTintFolder
import me.huidoudour.file.manager.util.FileCategory
import me.huidoudour.file.manager.util.FileTypeUtil
import me.huidoudour.file.manager.util.MediaProbe
import me.huidoudour.file.manager.util.ShizukuFs
import me.huidoudour.file.manager.util.ShizukuManager
import me.huidoudour.file.manager.util.ShizukuState
import me.huidoudour.file.manager.util.SortMode
import me.huidoudour.file.manager.util.TextFileUtil
import me.huidoudour.file.manager.util.TextLoadResult
import me.huidoudour.file.manager.viewmodel.FileManagerViewModel
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/** 顶栏弹出菜单的统一 MD3 外观：圆角容器 + 轻微色调与投影 */
@Composable
private fun StyledDropdownMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(20.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 2.dp,
        shadowElevation = 6.dp,
        content = content
    )
}

/**
 * 文件管理器主界面 — MaterialFiles 风格
 */
@Composable
fun FileListScreen(
    viewModel: FileManagerViewModel,
    openPlayerRequest: FileItem? = null,
    onOpenPlayerRequestConsumed: (() -> Unit)? = null,
    onFileSelected: ((FileItem) -> Unit)? = null,
    onPickCancelled: (() -> Unit)? = null,
    onSaveConfirmed: (() -> Unit)? = null,
    onSaveCancelled: (() -> Unit)? = null,
    onShareFiles: ((List<FileItem>) -> Unit)? = null,
    onOpenWith: ((FileItem) -> Unit)? = null,
    onOpenWithChooser: ((FileItem) -> Unit)? = null,
    onInstallApk: ((File) -> Unit)? = null,
    onExitApp: (() -> Unit)? = null
) {
    val currentPath by viewModel.currentPath.collectAsState()
    val files by viewModel.files.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val errorMessage by viewModel.errorMessage.collectAsState()
    val requiresShizuku by viewModel.requiresShizuku.collectAsState()
    val shizukuState by ShizukuManager.state.collectAsState()
    val sortMode by viewModel.sortMode.collectAsState()
    val sortAscending by viewModel.sortAscending.collectAsState()
    val sortDirectoriesFirst by viewModel.sortDirectoriesFirst.collectAsState()
    val selectedPaths by viewModel.selectedPaths.collectAsState()
    val selectionMode by viewModel.selectionMode.collectAsState()
    val clipboard by viewModel.clipboard.collectAsState()
    val operationProgress by viewModel.operationProgress.collectAsState()
    val pasteConflicts by viewModel.pasteConflicts.collectAsState()
    val showHidden by viewModel.showHidden.collectAsState()
    val isSearchActive by viewModel.isSearchActive.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val isSearchLoading by viewModel.isSearchLoading.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val hiddenQuickDirs by viewModel.hiddenQuickDirs.collectAsState()
    val themeMode by viewModel.themeMode.collectAsState()
    val showThumbnails by viewModel.showThumbnails.collectAsState()
    val pinnedFolders by viewModel.pinnedFolders.collectAsState()
    val toastMessage by viewModel.toastMessage.collectAsState()
    val propertiesTarget by viewModel.propertiesTarget.collectAsState()
    val propertiesStats by viewModel.propertiesStats.collectAsState()
    val saveFileCount by viewModel.saveFileCount.collectAsState()
    val pickerMode by viewModel.pickerMode.collectAsState()
    val saveMode by viewModel.saveMode.collectAsState()
    val createDocumentMode by viewModel.createDocumentMode.collectAsState()
    val createDocumentName by viewModel.createDocumentName.collectAsState()
    val canGoBack by viewModel.canGoBack.collectAsState()
    val canGoForward by viewModel.canGoForward.collectAsState()

    var currentPage by remember { mutableStateOf(AppPage.FILES) }
    var createDialogIsFolder by remember { mutableStateOf<Boolean?>(null) }
    var showNavigateToDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<FileItem?>(null) }
    var deleteTargets by remember { mutableStateOf<List<FileItem>?>(null) }
    var actionTarget by remember { mutableStateOf<FileItem?>(null) }
    var signTarget by remember { mutableStateOf<FileItem?>(null) }
    var previewTarget by remember { mutableStateOf<FileItem?>(null) }
    var editTarget by remember { mutableStateOf<FileItem?>(null) }
    var dbTarget by remember { mutableStateOf<FileItem?>(null) }
    var archiveTarget by remember { mutableStateOf<FileItem?>(null) }
    var fabExpanded by remember { mutableStateOf(false) }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    val searching = isSearchActive && searchQuery.isNotBlank()
    val displayedFiles = if (searching) searchResults else files

    // 目录切换动画的退场快照：保存最近浏览目录的条目列表，
    // 过渡期间旧页面仍渲染自己的内容，避免新旧页面显示同一份列表。
    val directorySnapshots = remember { linkedMapOf<String, List<FileItem>>() }
    // 目录列表的滚动位置记忆: 目录路径 -> 离开时的位置。
    // 返回已浏览过的目录时恢复离开时的位置, 首次进入的目录仍从顶部开始。
    val listScrollMemory = remember { mutableMapOf<String, ListScrollMemory>() }
    var lastSnapshotPath by remember { mutableStateOf(currentPath) }
    SideEffect {
        directorySnapshots[currentPath] = displayedFiles
        if (lastSnapshotPath != currentPath) {
            while (directorySnapshots.size > DIRECTORY_SNAPSHOT_LIMIT) {
                val removable = directorySnapshots.keys.firstOrNull {
                    it != currentPath && it != lastSnapshotPath
                } ?: break
                directorySnapshots.remove(removable)
            }
            lastSnapshotPath = currentPath
        }
    }

    // ---- 进入文件夹的容器变换动画 (Android 11 风格) --------------------------
    // 点击的文件夹行扩展成整页, 名称飘到面包屑右侧成为新的一段, 相邻行上下分离。
    // 各元素位置在点击瞬间从 root 坐标系采样后冻结, 动画期间不再变化。
    val rowBoundsMap = remember { mutableMapOf<String, Rect>() }
    val nameBoundsMap = remember { mutableMapOf<String, Rect>() }
    var listContentBounds by remember { mutableStateOf<Rect?>(null) }
    var breadcrumbTailBounds by remember { mutableStateOf<Rect?>(null) }
    var folderOpenTransition by remember { mutableStateOf<FolderTransformStart?>(null) }
    val folderOpenProgress = remember { Animatable(0f) }
    var folderOpenRunning by remember { mutableStateOf(false) }
    var rootOrigin by remember { mutableStateOf(Offset.Zero) }

    /** 启动容器变换过渡; 条件不满足时返回 false, 由调用方回退到普通淡入过渡。 */
    fun startFolderOpen(target: FileItem): Boolean {
        if (folderOpenRunning) return false
        if (pickerMode || saveMode || selectionMode || searching) return false
        // 需要 Shizuku 授权的目录先走授权流程, 不做文件夹展开动画
        if (ShizukuFs.needsElevation(target.path) && !ShizukuFs.isReady()) return false
        if (!target.isDirectory || !target.canRead) return false
        val row = rowBoundsMap[target.path] ?: return false
        val content = listContentBounds ?: return false
        val breadcrumb = breadcrumbTailBounds ?: return false
        val index = displayedFiles.indexOfFirst { it.path == target.path }
        if (index < 0) return false

        val nameRect = nameBoundsMap[target.path] ?: row

        folderOpenRunning = true
        folderOpenTransition = FolderTransformStart(
            item = target,
            sourcePath = currentPath,
            rowBounds = row,
            nameBounds = nameRect,
            contentBounds = content,
            breadcrumbBounds = breadcrumb,
            clickedIndex = index
        )
        scope.launch {
            try {
                folderOpenProgress.snapTo(0f)
                // 阶段一: 卡片从被点的行扩张到整个内容区, 名称飞向面包屑, 相邻行分离
                folderOpenProgress.animateTo(
                    targetValue = FOLDER_OPEN_PHASE_SPLIT,
                    animationSpec = tween(
                        durationMillis = FOLDER_OPEN_EXPAND_MS,
                        easing = FastOutSlowInEasing
                    )
                )
                // 卡片已完全遮住内容区, 此时静默切换目录
                viewModel.navigateToDirectory(target)
                withTimeoutOrNull(2_000L) {
                    viewModel.currentPath.first { it == target.path }
                }
                // 阶段二: 卡片淡出, 露出新目录列表 (面包屑已同步长出新的路径段)
                folderOpenProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(
                        durationMillis = FOLDER_OPEN_SETTLE_MS,
                        easing = LinearOutSlowInEasing
                    )
                )
            } finally {
                folderOpenTransition = null
                folderOpenRunning = false
            }
        }
        return true
    }

    /**
     * 返回上级。
     *
     * 目录内容不做位移动画（对齐 MaterialFiles 的观感：切换是即刻的，只有内容极短淡入），
     * 因此这里在容器变换动画进行中吞掉重复返回，避免和动画内部的跳转叠加成连退两级。
     *
     * @return false 表示实际上无法返回（调用方据此处理失败，例如退出选择器）
     */
    fun navigateUpGuarded(): Boolean {
        if (folderOpenRunning) return true
        return viewModel.navigateUp()
    }

    /** 后退（含同级历史跳转）；同样走即刻切换 + 极短淡入。 */
    fun navigateBackGuarded() {
        if (folderOpenRunning) return
        viewModel.navigateBack()
    }

    val internalStorageLabel = stringResource(R.string.internal_storage)

    // 顶栏副标题: 条目统计 (照搬 MaterialFiles 的 getSubtitle)
    val subtitle = when {
        errorMessage != null -> stringResource(R.string.subtitle_error)
        isLoading && !searching -> stringResource(R.string.subtitle_loading)
        else -> {
            val folderCount = displayedFiles.count { it.isDirectory }
            val fileCount = displayedFiles.size - folderCount
            val folderText = if (folderCount > 0) {
                stringResource(R.string.subtitle_folder_count, folderCount)
            } else null
            val fileText = if (fileCount > 0) {
                stringResource(R.string.subtitle_file_count, fileCount)
            } else null
            when {
                folderText != null && fileText != null ->
                    folderText + stringResource(R.string.subtitle_separator) + fileText
                folderText != null -> folderText
                fileText != null -> fileText
                else -> stringResource(R.string.subtitle_empty)
            }
        }
    }

    // 多选统计: 已选项中文件夹/文件数量与文件总大小 (文件夹不遍历, 不计入大小)
    val selectionItems = remember(selectedPaths, displayedFiles) {
        displayedFiles.filter { it.path in selectedPaths }
    }
    val selectionFolderCount = remember(selectionItems) { selectionItems.count { it.isDirectory } }
    val selectionFileCount = selectionItems.size - selectionFolderCount
    val selectionSize = remember(selectionItems) {
        selectionItems.sumOf { if (it.isDirectory) 0L else it.size }
    }

    // 多选模式下唯一选中项 (顶栏收藏按钮状态)
    val singleSelected = selectionItems.singleOrNull()

    // FAB 与列表底部留白的显示条件
    val fabVisible = !pickerMode && !saveMode && !selectionMode && !isSearchActive

    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    // 点击系统媒体通知回到应用: 重新打开音频播放界面 (无缝续播当前曲目)
    LaunchedEffect(openPlayerRequest) {
        openPlayerRequest?.let {
            previewTarget = it
            onOpenPlayerRequestConsumed?.invoke()
        }
    }

    // 当前目录是否还能返回上级
    val canNavigateUp =
        currentPath != "/" && currentPath != FileManagerViewModel.storageRoot

    // 根目录（或界面上没有可处理的返回动作）时，不要把返回事件拦下来：
    // 只有「应用内没有回调拦截返回」时，系统才会播放预测性返回动画
    // （窗口随手指缩小、并实时预览即将返回的调用方界面 / 主屏幕）。
    val handleBackInternally = currentPage == AppPage.FILES &&
        (drawerState.isOpen || selectionMode || isSearchActive || canNavigateUp)

    BackHandler(enabled = handleBackInternally) {
        when {
            drawerState.isOpen -> scope.launch { drawerState.close() }
            selectionMode -> viewModel.clearSelection()
            isSearchActive -> viewModel.closeSearch()
            // 剩余情况只会是"还能返回上级目录"
            else -> navigateUpGuarded()
        }
    }

    errorMessage?.let { error ->
        AlertDialog(
            onDismissRequest = { viewModel.clearError() },
            title = { Text(stringResource(R.string.error_title)) },
            text = { Text(error) },
            confirmButton = {
                TextButton(onClick = { viewModel.clearError() }) {
                    Text(stringResource(R.string.ok))
                }
            },
            dismissButton = if (requiresShizuku) {
                {
                    TextButton(
                        onClick = {
                            when (shizukuState) {
                                ShizukuState.NO_PERMISSION -> ShizukuManager.requestPermission()
                                else -> ShizukuManager.openShizukuApp()
                            }
                            viewModel.clearError()
                        }
                    ) {
                        Text(
                            stringResource(
                                if (shizukuState == ShizukuState.NO_PERMISSION) {
                                    R.string.shizuku_action_authorize
                                } else {
                                    R.string.shizuku_action_open
                                }
                            )
                        )
                    }
                }
            } else null
        )
    }

    createDialogIsFolder?.let { isFolder ->
        CreateItemDialog(
            isFolder = isFolder,
            onConfirm = { name ->
                if (isFolder) viewModel.createFolder(name) else viewModel.createFile(name)
                createDialogIsFolder = null
            },
            onDismiss = { createDialogIsFolder = null }
        )
    }

    if (showNavigateToDialog) {
        NavigateToPathDialog(
            currentPath = currentPath,
            onConfirm = { path ->
                viewModel.loadDirectory(path)
                showNavigateToDialog = false
            },
            onDismiss = { showNavigateToDialog = false }
        )
    }

    renameTarget?.let { target ->
        RenameDialog(
            item = target,
            onConfirm = { newName ->
                viewModel.renameFile(target, newName)
                renameTarget = null
            },
            onDismiss = { renameTarget = null }
        )
    }

    deleteTargets?.let { targets ->
        DeleteConfirmDialog(
            items = targets,
            onConfirm = {
                viewModel.deleteFiles(targets)
                deleteTargets = null
            },
            onDismiss = { deleteTargets = null }
        )
    }

    pasteConflicts?.let { conflicts ->
        ConflictDialog(
            conflictNames = conflicts,
            onOverwrite = { viewModel.resolvePasteConflict(overwrite = true) },
            onSkip = { viewModel.resolvePasteConflict(overwrite = false) },
            onCancel = { viewModel.cancelPasteConflict() }
        )
    }

    operationProgress?.let { progress ->
        OperationProgressDialog(progress)
    }

    // APK 签名: 应用内对话框完成签名（内置公开测试密钥）
    signTarget?.let { target ->
        ApkSignDialog(
            item = target,
            onInstall = { file -> onInstallApk?.invoke(file) },
            onSigned = { viewModel.refresh() },
            onDismiss = { signTarget = null }
        )
    }

    propertiesTarget?.let { target ->
        PropertiesDialog(
            item = target,
            stats = propertiesStats,
            formatDate = { viewModel.formatDate(it) },
            onDismiss = { viewModel.closeProperties() }
        )
    }

    // 图片预览 (全屏查看器) / 音视频预览 (视频全屏播放; 音频播放列表 + 后台播放)
    previewTarget?.let { target ->
        when (FileTypeUtil.getCategory(target)) {
            FileCategory.IMAGE -> ImagePreviewDialog(
                item = target,
                onOpenWith = {
                    previewTarget = null
                    onOpenWith?.invoke(target)
                },
                onDismiss = { previewTarget = null }
            )

            // 音视频分支: onOpenWith 携带当前曲目 (音频自动续播后可能已切换)
            else -> MediaPreviewDialog(
                item = target,
                onOpenWith = { current ->
                    previewTarget = null
                    onOpenWith?.invoke(current)
                },
                onDismiss = { previewTarget = null }
            )
        }
    }

    // 文本编辑 (内置编辑器: 编码与换行沿用原文件, 保存后就地刷新列表)
    editTarget?.let { target ->
        TextEditorDialog(
            item = target,
            onSaved = { viewModel.refresh() },
            onOpenWith = {
                editTarget = null
                onOpenWith?.invoke(target)
            },
            onDismiss = { editTarget = null }
        )
    }

    // SQLite 数据库: 浏览表结构、分页查看/修改数据、执行 SQL
    dbTarget?.let { target ->
        DatabaseEditorDialog(
            item = target,
            onSaved = { viewModel.refresh() },
            onOpenWith = {
                dbTarget = null
                onOpenWith?.invoke(target)
            },
            onDismiss = { dbTarget = null }
        )
    }

    // 压缩包: 浏览条目、解压单个文件到缓存打开、整体或当前目录解压
    archiveTarget?.let { target ->
        ArchiveBrowserDialog(
            item = target,
            onSaved = { viewModel.refresh() },
            onOpenWith = { extracted -> onOpenWith?.invoke(extracted) },
            onDismiss = { archiveTarget = null }
        )
    }

    // 非主界面页面（设置页 / 开发者页 / 关于应用）按返回键先回到文件列表
    // (Dtool 同款 BackHandler 处理)
    BackHandler(enabled = currentPage != AppPage.FILES) { currentPage = AppPage.FILES }

    // 抽屉包裹所有页面 (完全照搬 Dtool): 任何页面都可以右滑拉出侧栏。
    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = !pickerMode && !saveMode &&
            (currentPage != AppPage.FILES || drawerState.isOpen || (!selectionMode && !isSearchActive)),
        drawerContent = {
            DrawerContent(
                currentPath = currentPath,
                favorites = favorites,
                hiddenQuickDirs = hiddenQuickDirs,
                currentPage = currentPage,
                onNavigate = { path ->
                    scope.launch { drawerState.close() }
                    viewModel.closeSearch()
                    viewModel.clearSelection()
                    viewModel.loadDirectory(path)
                    currentPage = AppPage.FILES
                },
                onRemoveFavorite = { viewModel.toggleFavorite(it) },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    currentPage = AppPage.SETTINGS
                },
                onOpenDeveloper = {
                    scope.launch { drawerState.close() }
                    currentPage = AppPage.DEVELOPER
                },
                onOpenAboutApp = {
                    scope.launch { drawerState.close() }
                    currentPage = AppPage.ABOUT_APP
                }
            )
        }
    ) {
        // 防止深色模式下闪白的背景层 (照搬 Dtool)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { rootOrigin = it.boundsInRoot().topLeft }
                .background(MaterialTheme.colorScheme.background)
        ) {
            // 页面切换（文件列表 ↔ 设置页 / 开发者页 / 关于应用）：完全照搬 Dtool 的
            // AnimatedContent 联动过渡, 旧页退场与新页入场同时进行 (滑动 + 淡入淡出 + 轻微缩放)。
            AnimatedContent(
                targetState = currentPage,
                transitionSpec = {
                    // 前进 / 后退判断 (照搬 Dtool):
                    // 进入任何页面视为前进, 回到文件列表视为后退, 页面之间互切默认前进。
                    val isForward = when {
                        targetState == AppPage.FILES -> false
                        initialState == AppPage.FILES -> true
                        else -> true
                    }
                    if (isForward) {
                        // 前进（进入页面）: 新页从右滑入 + 淡入 + 轻微缩放, 旧页左移 1/3 + 淡出 + 轻微缩放
                        (
                            slideInHorizontally(
                                animationSpec = tween(durationMillis = 350, easing = LinearOutSlowInEasing),
                                initialOffsetX = { fullWidth -> fullWidth }
                            ) +
                            fadeIn(
                                animationSpec = tween(durationMillis = 350, delayMillis = 50)
                            ) +
                            scaleIn(
                                animationSpec = tween(durationMillis = 350, easing = FastOutLinearInEasing),
                                initialScale = 0.95f
                            )
                        ) togetherWith (
                            slideOutHorizontally(
                                animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> -fullWidth / 3 }
                            ) +
                            fadeOut(
                                animationSpec = tween(durationMillis = 250)
                            ) +
                            scaleOut(
                                animationSpec = tween(durationMillis = 350),
                                targetScale = 0.95f
                            )
                        )
                    } else {
                        // 后退（回到文件列表）: 文件列表从左滑入 + 淡入 + 轻微缩放, 旧页右移 1/3 + 淡出 + 轻微缩放
                        (
                            slideInHorizontally(
                                animationSpec = tween(durationMillis = 350, easing = LinearOutSlowInEasing),
                                initialOffsetX = { fullWidth -> -fullWidth }
                            ) +
                            fadeIn(
                                animationSpec = tween(durationMillis = 350, delayMillis = 50)
                            ) +
                            scaleIn(
                                animationSpec = tween(durationMillis = 350, easing = FastOutLinearInEasing),
                                initialScale = 0.95f
                            )
                        ) togetherWith (
                            slideOutHorizontally(
                                animationSpec = tween(durationMillis = 350, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> fullWidth / 3 }
                            ) +
                            fadeOut(
                                animationSpec = tween(durationMillis = 250)
                            ) +
                            scaleOut(
                                animationSpec = tween(durationMillis = 350),
                                targetScale = 0.95f
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxSize()
            ) { page ->
                when (page) {
                    // 设置页
                    AppPage.SETTINGS -> SettingsScreen(
                        hiddenQuickDirs = hiddenQuickDirs,
                        themeMode = themeMode,
                        showThumbnails = showThumbnails,
                        showHidden = showHidden,
                        onToggleQuickDir = { id, hidden -> viewModel.setQuickDirHidden(id, hidden) },
                        onThemeModeChange = { viewModel.setThemeMode(it) },
                        onShowThumbnailsChange = { viewModel.setShowThumbnails(it) },
                        onShowHiddenChange = { viewModel.setShowHidden(it) },
                        onOpenDrawer = { scope.launch { drawerState.open() } }
                    )

                    // 开发者页
                    AppPage.DEVELOPER -> DeveloperScreen(
                        onBack = { currentPage = AppPage.FILES }
                    )

                    // 关于应用
                    AppPage.ABOUT_APP -> AboutAppScreen(
                        onBack = { currentPage = AppPage.FILES }
                    )

                    // 文件列表主界面
                    AppPage.FILES -> Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        topBar = {
                            when {
                                selectionMode -> Column(
                                    modifier = Modifier.background(MaterialTheme.colorScheme.surface)
                                ) {
                                    SelectionTopBar(
                                        folderCount = selectionFolderCount,
                                        fileCount = selectionFileCount,
                                        totalSize = selectionSize,
                                        totalCount = displayedFiles.size,
                                        isFavorite = singleSelected?.let { it.path in favorites } == true,
                                        isDirectory = singleSelected?.isDirectory == true,
                                        onClose = { viewModel.clearSelection() },
                                        onToggleSelectAll = { viewModel.toggleSelectAll() },
                                        onInvertSelection = { viewModel.invertSelection() },
                                        onCut = { viewModel.cutToClipboard(viewModel.selectedItems()) },
                                        onCopy = { viewModel.copyToClipboard(viewModel.selectedItems()) },
                                        onDelete = {
                                            val targets = viewModel.selectedItems()
                                            if (targets.isNotEmpty()) deleteTargets = targets
                                        },
                                        onRename = { renameTarget = viewModel.selectedItems().firstOrNull() },
                                        onShare = {
                                            val targets = viewModel.selectedItems()
                                            if (targets.isNotEmpty()) {
                                                onShareFiles?.invoke(targets)
                                                viewModel.clearSelection()
                                            }
                                        },
                                        onProperties = {
                                            viewModel.selectedItems().firstOrNull()?.let {
                                                viewModel.showProperties(it)
                                            }
                                        },
                                        onToggleFavorite = {
                                            viewModel.selectedItems().firstOrNull()?.let {
                                                viewModel.toggleFavorite(it.path)
                                            }
                                            viewModel.clearSelection()
                                        }
                                    )

                                    // 多选顶栏补上与普通模式相同的面包屑栏,
                                    // 保持顶部总高度一致, 避免进入多选时列表位置和大小跳变。
                                    BreadcrumbBar(
                                        currentPath = currentPath,
                                        onPathClick = { path ->
                                            viewModel.closeSearch()
                                            viewModel.clearSelection()
                                            viewModel.loadDirectory(path)
                                        }
                                    )
                                }
                                isSearchActive -> SearchTopBar(
                                    query = searchQuery,
                                    isLoading = isSearchLoading,
                                    onQueryChange = { viewModel.setSearchQuery(it) },
                                    onClose = { viewModel.closeSearch() }
                                )
                                saveMode -> SaveModeTopBar(
                                    currentDirName = if (currentPath == FileManagerViewModel.storageRoot) {
                                        internalStorageLabel
                                    } else {
                                        File(currentPath).name
                                    },
                                    onCancel = { onSaveCancelled?.invoke() }
                                )
                                else -> NormalTopBar(
                                    subtitle = subtitle,
                                    currentPath = currentPath,
                                    isPickerMode = pickerMode,
                                    canNavigateUp = canNavigateUp,
                                    sortMode = sortMode,
                                    sortAscending = sortAscending,
                                    sortDirectoriesFirst = sortDirectoriesFirst,
                                    isBookmarked = currentPath in favorites,
                                    onOpenDrawer = { scope.launch { drawerState.open() } },
                                    onNavigateBack = {
                                        if (!navigateUpGuarded()) {
                                            onPickCancelled?.invoke()
                                        }
                                    },
                                    onNavigateUp = { navigateUpGuarded() },
                                    onNavigateTo = { showNavigateToDialog = true },
                                    onPathClick = { path -> viewModel.loadDirectory(path) },
                                    onSearchClick = { viewModel.openSearch() },
                                    onSortModeSelected = { viewModel.setSortMode(it) },
                                    onToggleSortOrder = { viewModel.setSortMode(sortMode) },
                                    onToggleDirectoriesFirst = { viewModel.toggleSortDirectoriesFirst() },
                                    onSelectAll = { viewModel.selectAll() },
                                    onRefreshClick = { viewModel.refresh() },
                                    onToggleBookmark = { viewModel.toggleFavorite(currentPath) },
                                    onCopyPath = { viewModel.copyPathToClipboard(currentPath) },
                                    onExitApp = { onExitApp?.invoke() },
                                    onBreadcrumbBounds = { breadcrumbTailBounds = it }
                                )
                            }
                        },
                        bottomBar = {
                            Column {
                                if (clipboard != null && !selectionMode && !pickerMode && !saveMode) {
                                    PasteBar(
                                        itemCount = clipboard!!.items.size,
                                        isCut = clipboard!!.isCut,
                                        onPaste = { viewModel.requestPaste() },
                                        onCancel = { viewModel.clearClipboard() }
                                    )
                                }

                                AnimatedVisibility(
                                    visible = saveMode && saveFileCount > 0 && !createDocumentMode,
                                    enter = fadeIn(),
                                    exit = fadeOut()
                                ) {
                                    SaveModeBar(
                                        fileCount = saveFileCount,
                                        onSave = { onSaveConfirmed?.invoke() },
                                        onCancel = { onSaveCancelled?.invoke() }
                                    )
                                }

                                AnimatedVisibility(
                                    visible = createDocumentMode,
                                    enter = fadeIn(),
                                    exit = fadeOut()
                                ) {
                                    CreateDocumentBar(
                                        fileName = createDocumentName,
                                        onSave = { onSaveConfirmed?.invoke() },
                                        onCancel = { onSaveCancelled?.invoke() }
                                    )
                                }

                                // 底部操控栏 (MT 风格): 与 FAB 并存的个性化组件
                                if (fabVisible) {
                                    BottomNavBar(
                                        canBack = canGoBack,
                                        canForward = canGoForward,
                                        atRoot = !canNavigateUp,
                                        onBack = { navigateBackGuarded() },
                                        onForward = { viewModel.navigateForward() },
                                        onCreateFolder = { createDialogIsFolder = true },
                                        onCreateFile = { createDialogIsFolder = false },
                                        onNavigateUp = { navigateUpGuarded() }
                                    )
                                }
                            }
                        },
                        floatingActionButton = {
                            if (fabVisible) {
                                FabSpeedDial(
                                    expanded = fabExpanded,
                                    onExpandedChange = { fabExpanded = it },
                                    onCreateFolder = {
                                        fabExpanded = false
                                        createDialogIsFolder = true
                                    },
                                    onCreateFile = {
                                        fabExpanded = false
                                        createDialogIsFolder = false
                                    }
                                )
                            }
                        }
                    ) { innerPadding ->
                        PullToRefreshBox(
                            isRefreshing = isRefreshing,
                            onRefresh = { viewModel.refresh() },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {

                            // 目录切换过渡：以 currentPath 作为目标状态。
                            // 进入子目录时由容器变换过渡层接管；其余情况走穿过式淡入，
                            // 旧页先离场、新页再落定，两页不重叠，因此不会叠出重影。
                            AnimatedContent(
                                targetState = currentPath,
                                transitionSpec = {
                                    // 进入文件夹: 容器变换过渡自带遮罩与页面切换, 页面本身不再位移。
                                    if (folderOpenTransition != null) {
                                        EnterTransition.None togetherWith ExitTransition.None
                                    } else {
                                        // 其余目录切换 (返回上级 / 面包屑 / 抽屉跳转) 走"穿过式淡入":
                                        // 旧页先加速淡出, 新页随后淡入并由 0.92 回到 1。两页不会同时
                                        // 可见, 因此不会叠出重影, 也不会像硬切那样突兀; 总时长约 250ms。
                                        (
                                            fadeIn(
                                                animationSpec = tween(
                                                    durationMillis = DIR_FADE_IN_MS,
                                                    delayMillis = DIR_IN_DELAY_MS,
                                                    easing = LinearOutSlowInEasing
                                                )
                                            ) + scaleIn(
                                                animationSpec = tween(
                                                    durationMillis = DIR_FADE_IN_MS,
                                                    delayMillis = DIR_IN_DELAY_MS,
                                                    easing = LinearOutSlowInEasing
                                                ),
                                                initialScale = DIR_ENTER_SCALE
                                            )
                                        ) togetherWith fadeOut(
                                            animationSpec = tween(
                                                durationMillis = DIR_FADE_OUT_MS,
                                                easing = FastOutLinearInEasing
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onGloballyPositioned { listContentBounds = it.boundsInRoot() },
                                label = "directoryNavigation"
                            ) { pagePath ->
                                // 退场页面沿用该目录自己的条目快照，
                                // 避免过渡期间新旧页面都显示新目录的列表。
                                val pageFiles = if (pagePath == currentPath) {
                                    displayedFiles
                                } else {
                                    directorySnapshots[pagePath].orEmpty()
                                }
                                val pageIsCurrent = pagePath == currentPath
                                val pageSearching = searching && pageIsCurrent

                                // 每个目录页拥有独立的列表状态: 有记忆时按记忆位置初始化,
                                // 新目录从顶部开始。
                                val pageListState = remember(pagePath) {
                                    val memory = listScrollMemory[pagePath]
                                    if (memory != null) {
                                        LazyListState(
                                            firstVisibleItemIndex = memory.index
                                                .coerceAtMost(maxOf(pageFiles.lastIndex, 0)),
                                            firstVisibleItemScrollOffset = memory.offset
                                        )
                                    } else {
                                        LazyListState()
                                    }
                                }
                                // 实时记录该页当前滚动位置 (以文件路径为锚点, 条目增删后仍能定位)
                                val latestPageFiles by rememberUpdatedState(pageFiles)
                                LaunchedEffect(pagePath, pageListState) {
                                    snapshotFlow {
                                        pageListState.firstVisibleItemIndex to
                                            pageListState.firstVisibleItemScrollOffset
                                    }.collect { (index, offset) ->
                                        listScrollMemory[pagePath] = ListScrollMemory(
                                            index = index,
                                            offset = offset,
                                            anchorPath = latestPageFiles.getOrNull(index)?.path
                                        )
                                    }
                                }
                                // 页面首次拿到条目后按锚点校正一次位置:
                                // 初始状态可能因条目未就绪被 clamp, 或记忆索引因增删失效。
                                var scrollRestorePending by remember(pagePath) {
                                    mutableStateOf(listScrollMemory[pagePath] != null)
                                }
                                LaunchedEffect(pagePath, pageFiles) {
                                    if (!scrollRestorePending || pagePath != currentPath) {
                                        return@LaunchedEffect
                                    }
                                    if (pageFiles.isEmpty()) return@LaunchedEffect
                                    scrollRestorePending = false
                                    val memory = listScrollMemory[pagePath] ?: return@LaunchedEffect
                                    val anchorIndex = memory.anchorPath
                                        ?.let { anchor ->
                                            pageFiles.indexOfFirst { it.path == anchor }
                                        }
                                        ?: -1
                                    when {
                                        anchorIndex >= 0 &&
                                            anchorIndex != pageListState.firstVisibleItemIndex ->
                                            pageListState.scrollToItem(anchorIndex, memory.offset)
                                        anchorIndex < 0 && memory.index > pageFiles.lastIndex ->
                                            pageListState.scrollToItem(pageFiles.lastIndex, 0)
                                    }
                                }

                                when {
                                    pageIsCurrent && isLoading && !pageSearching && pageFiles.isEmpty() -> {
                                        RefreshableCenter {
                                            CircularProgressIndicator()
                                        }
                                    }
                                    pageSearching && pageFiles.isEmpty() -> {
                                        if (isSearchLoading) {
                                            RefreshableCenter {
                                                CircularProgressIndicator()
                                            }
                                        } else {
                                            RefreshableCenter {
                                                EmptyPlaceholder(
                                                    text = stringResource(R.string.no_search_results)
                                                )
                                            }
                                        }
                                    }
                                    pageFiles.isEmpty() && errorMessage == null -> {
                                        RefreshableCenter {
                                            EmptyPlaceholder(
                                                text = stringResource(R.string.dir_empty)
                                            )
                                        }
                                    }
                                    else -> {
                                        LazyColumn(
                                            modifier = Modifier.fillMaxSize(),
                                            state = pageListState,
                                            contentPadding = PaddingValues(
                                                top = 4.dp,
                                                bottom = if (fabVisible) 88.dp else 8.dp
                                            )
                                        ) {
                                            itemsIndexed(
                                                items = pageFiles,
                                                key = { _, fileItem -> fileItem.path }
                                            ) { index, fileItem ->
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .onGloballyPositioned { coordinates ->
                                                            rowBoundsMap[fileItem.path] =
                                                                coordinates.boundsInRoot()
                                                        }
                                                        .graphicsLayer {
                                                            // 容器变换期间: 被点的行原地隐入卡片,
                                                            // 上方的行向上、下方的行向下分离。
                                                            val open = folderOpenTransition
                                                            if (open != null && open.sourcePath == pagePath) {
                                                                val split = FastOutSlowInEasing.transform(
                                                                    (folderOpenProgress.value /
                                                                        FOLDER_OPEN_PHASE_SPLIT)
                                                                        .coerceIn(0f, 1f)
                                                                )
                                                                if (index == open.clickedIndex) {
                                                                    alpha = 1f - split
                                                                } else {
                                                                    val distance =
                                                                        abs(index - open.clickedIndex)
                                                                            .coerceAtMost(6)
                                                                    val direction =
                                                                        if (index < open.clickedIndex) -1f else 1f
                                                                    translationY = direction *
                                                                        (10.dp.toPx() + 7.dp.toPx() * distance) *
                                                                        split
                                                                    alpha = 1f - split * 0.85f
                                                                }
                                                            }
                                                        }
                                                ) {
                                                    FileItemRow(
                                                        fileItem = fileItem,
                                                        viewModel = viewModel,
                                                        isChecked = fileItem.path in selectedPaths,
                                                        isFavorite = fileItem.path in favorites,
                                                        isMenuShown = actionTarget?.path == fileItem.path,
                                                        showThumbnails = showThumbnails,
                                                        showMenuButton = !selectionMode,
                                                        onNameBounds = { bounds ->
                                                            nameBoundsMap[fileItem.path] = bounds
                                                        },
                                                        onItemClick = {
                                                            when {
                                                                selectionMode ->
                                                                    viewModel.toggleSelection(fileItem)
                                                                fileItem.isDirectory -> {
                                                                    if (searching) viewModel.closeSearch()
                                                                    // 能取到位置信息时走容器变换过渡,
                                                                    // 否则回退到普通滑动过渡。
                                                                    if (!startFolderOpen(fileItem)) {
                                                                        viewModel.navigateToDirectory(fileItem)
                                                                    }
                                                                }
                                                                else -> {
                                                                    val category = FileTypeUtil.getCategory(fileItem)
                                                                    when {
                                                                        // 图片文件: 打开内置图片预览 (全屏查看器)
                                                                        !pickerMode && !saveMode &&
                                                                            category == FileCategory.IMAGE ->
                                                                            previewTarget = fileItem

                                                                        // SQLite 数据库: 打开内置数据库浏览器/编辑器
                                                                        !pickerMode && !saveMode &&
                                                                            FileTypeUtil.isDatabaseExtension(fileItem.extension) ->
                                                                            dbTarget = fileItem

                                                                        // 纯文本 / 代码文件: 打开内置文本编辑器
                                                                        !pickerMode && !saveMode &&
                                                                            FileTypeUtil.isTextExtension(fileItem.extension) ->
                                                                            editTarget = fileItem

                                                                        // 压缩包: 打开内置浏览/解压;
                                                                        // 内嵌 APK 的 zip 维持原有行为, 仍直接进入安装流程
                                                                        !pickerMode && !saveMode &&
                                                                            FileTypeUtil.isArchiveExtension(fileItem.extension) -> {
                                                                            val zipFile = File(fileItem.path)
                                                                            if (fileItem.extension.equals("zip", ignoreCase = true) &&
                                                                                onInstallApk != null &&
                                                                                !ShizukuFs.needsElevation(fileItem.path)
                                                                            ) {
                                                                                scope.launch {
                                                                                    val containsApk = withContext(Dispatchers.IO) {
                                                                                        FileTypeUtil.zipContainsApk(zipFile)
                                                                                    }
                                                                                    if (containsApk) {
                                                                                        onInstallApk.invoke(zipFile)
                                                                                    } else {
                                                                                        archiveTarget = fileItem
                                                                                    }
                                                                                }
                                                                            } else {
                                                                                archiveTarget = fileItem
                                                                            }
                                                                        }

                                                                        // 音视频文件: 打开内置预览 (解析信息/缩略图/波形 + 播放)
                                                                        !pickerMode && !saveMode && MediaProbe.isSupported &&
                                                                            (category == FileCategory.VIDEO || category == FileCategory.AUDIO) ->
                                                                            previewTarget = fileItem

                                                                        else -> onFileSelected?.invoke(fileItem)
                                                                    }
                                                                }
                                                            }
                                                        },
                                                        onIconClick = if (pickerMode || saveMode) {
                                                            {}
                                                        } else {
                                                            { viewModel.toggleSelection(fileItem) }
                                                        },
                                                        onItemLongClick = if (pickerMode || saveMode) null else ({
                                                            if (selectionMode) {
                                                                // 多选态下长按与点击一致: 切换该行选中, 避免误退出多选
                                                                viewModel.toggleSelection(fileItem)
                                                            } else {
                                                                // 长按整行弹出该项的操作菜单 (多选通过点击图标或顶栏"全选"进入)
                                                                actionTarget = fileItem
                                                            }
                                                        }),
                                                        onMenuClick = { actionTarget = fileItem },
                                                        onMenuDismiss = { actionTarget = null },
                                                        onAction = { action ->
                                                            when (action) {
                                                                FileAction.EDIT ->
                                                                    if (FileTypeUtil.isDatabaseExtension(
                                                                            fileItem.extension
                                                                        )
                                                                    ) {
                                                                        // 数据库文件走内置数据库编辑器, 不做文本预检
                                                                        dbTarget = fileItem
                                                                    } else scope.launch {
                                                                        // Android/data 内的文件由编辑器内部先经 Shizuku 导出,
                                                                        // 这里无法直接预检, 交给编辑器自行提示
                                                                        if (ShizukuFs.needsElevation(fileItem.path)) {
                                                                            editTarget = fileItem
                                                                            actionTarget = null
                                                                            return@launch
                                                                        }
                                                                        // 打开前预检: 不可读 / 二进制 / 超大文件直接提示打开失败,
                                                                        // 不进入编辑器 (预检只读文件头, 开销很小)
                                                                        when (TextFileUtil.precheck(File(fileItem.path))) {
                                                                            null -> editTarget = fileItem

                                                                            TextLoadResult.Binary ->
                                                                                snackbarHostState.showSnackbar(
                                                                                    context.getString(R.string.text_editor_binary)
                                                                                )

                                                                            TextLoadResult.TooLarge ->
                                                                                snackbarHostState.showSnackbar(
                                                                                    context.getString(
                                                                                        R.string.text_editor_too_large,
                                                                                        FileItem.formatSize(TextFileUtil.MAX_EDITABLE_BYTES)
                                                                                    )
                                                                                )

                                                                            else ->
                                                                                snackbarHostState.showSnackbar(
                                                                                    context.getString(R.string.text_editor_load_failed)
                                                                                )
                                                                        }
                                                                    }
                                                                FileAction.OPEN_WITH ->
                                                                    onOpenWithChooser?.invoke(fileItem)
                                                                FileAction.VIEW_ARCHIVE ->
                                                                    archiveTarget = fileItem
                                                                FileAction.SIGN_APK ->
                                                                    signTarget = fileItem
                                                                FileAction.COPY ->
                                                                    viewModel.copyToClipboard(listOf(fileItem))
                                                                FileAction.CUT ->
                                                                    viewModel.cutToClipboard(listOf(fileItem))
                                                                FileAction.DELETE ->
                                                                    deleteTargets = listOf(fileItem)
                                                                FileAction.RENAME ->
                                                                    renameTarget = fileItem
                                                                FileAction.SHARE ->
                                                                    onShareFiles?.invoke(listOf(fileItem))
                                                                FileAction.FAVORITE ->
                                                                    viewModel.toggleFavorite(fileItem.path)
                                                                FileAction.PIN_SIZE ->
                                                                    viewModel.togglePinFolder(fileItem.path)
                                                                FileAction.REFRESH_SIZE ->
                                                                    viewModel.refreshFolderSize(fileItem.path)
                                                                FileAction.PROPERTIES ->
                                                                    viewModel.showProperties(fileItem)
                                                            }
                                                            actionTarget = null
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // 进入文件夹的容器变换过渡层: 覆盖在整个界面之上,
            // 卡片扩张 / 名称飘入面包屑 / 遮挡期间的目录切换都由它负责。
            val folderTransform = folderOpenTransition
            if (folderTransform != null) {
                FolderOpenOverlay(
                    start = folderTransform,
                    progress = folderOpenProgress,
                    containerOrigin = rootOrigin
                )
            }
        }
    }

    // 抽屉打开时返回键优先关闭抽屉 (最后注册 = 最高优先级, Dtool 同款):
    // 设置页子页面 / 多选 / 搜索都不抢抽屉的返回事件
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch { drawerState.close() }
    }
}

/** 目录切换快照最多保留的目录数量，避免长时间浏览后快照无限增长。 */
private const val DIRECTORY_SNAPSHOT_LIMIT = 12

/**
 * 目录列表的滚动位置记忆。
 *
 * @param index 首个可见条目索引
 * @param offset 首个可见条目的像素偏移
 * @param anchorPath 首个可见条目的文件路径 (条目增删后据此重新对齐)
 */
private data class ListScrollMemory(
    val index: Int,
    val offset: Int,
    val anchorPath: String?
)


// =============================================================================
//  普通模式顶栏
// =============================================================================
@Composable
private fun NormalTopBar(
    subtitle: String,
    currentPath: String,
    isPickerMode: Boolean,
    canNavigateUp: Boolean,
    sortMode: SortMode,
    sortAscending: Boolean,
    sortDirectoriesFirst: Boolean,
    isBookmarked: Boolean,
    onOpenDrawer: () -> Unit,
    onNavigateBack: () -> Unit,
    onNavigateUp: () -> Unit,
    onNavigateTo: () -> Unit,
    onPathClick: (String) -> Unit,
    onSearchClick: () -> Unit,
    onSortModeSelected: (SortMode) -> Unit,
    onToggleSortOrder: () -> Unit,
    onToggleDirectoriesFirst: () -> Unit,
    onSelectAll: () -> Unit,
    onRefreshClick: () -> Unit,
    onToggleBookmark: () -> Unit,
    onCopyPath: () -> Unit,
    onExitApp: () -> Unit,
    onBreadcrumbBounds: ((Rect) -> Unit)? = null
) {
    var showSortMenu by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }

    Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        text = stringResource(R.string.dis_name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Crossfade(targetState = subtitle, label = "subtitle") { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            navigationIcon = {
                if (isPickerMode) {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cancel)
                        )
                    }
                } else {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(
                            imageVector = Icons.Filled.Menu,
                            contentDescription = stringResource(R.string.menu)
                        )
                    }
                }
            },
            actions = {
                IconButton(onClick = onSearchClick) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = stringResource(R.string.search)
                    )
                }
                Box {
                    IconButton(onClick = { showSortMenu = true }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Sort,
                            contentDescription = stringResource(R.string.sort_by)
                        )
                    }
                    StyledDropdownMenu(
                        expanded = showSortMenu,
                        onDismissRequest = { showSortMenu = false }
                    ) {
                        SortMode.entries.forEach { mode ->
                            DropdownMenuItem(
                                text = { Text(stringResource(mode.labelRes)) },
                                leadingIcon = {
                                    if (mode == sortMode) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = null
                                        )
                                    }
                                },
                                onClick = {
                                    onSortModeSelected(mode)
                                    showSortMenu = false
                                }
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.sort_ascending)) },
                            trailingIcon = {
                                if (sortAscending) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null
                                    )
                                }
                            },
                            onClick = {
                                onToggleSortOrder()
                                showSortMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.sort_directories_first)) },
                            trailingIcon = {
                                if (sortDirectoriesFirst) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null
                                    )
                                }
                            },
                            onClick = {
                                onToggleDirectoriesFirst()
                                showSortMenu = false
                            }
                        )
                    }
                }
                Box {
                    IconButton(onClick = { showMoreMenu = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.more)
                        )
                    }
                    StyledDropdownMenu(
                        expanded = showMoreMenu,
                        onDismissRequest = { showMoreMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.nav_up)) },
                            leadingIcon = {
                                Icon(Icons.Filled.ArrowUpward, contentDescription = null)
                            },
                            enabled = canNavigateUp,
                            onClick = {
                                onNavigateUp()
                                showMoreMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.navigate_to)) },
                            leadingIcon = {
                                Icon(Icons.Filled.Navigation, contentDescription = null)
                            },
                            onClick = {
                                onNavigateTo()
                                showMoreMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.refresh)) },
                            leadingIcon = {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                            },
                            onClick = {
                                onRefreshClick()
                                showMoreMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.select_all)) },
                            leadingIcon = {
                                Icon(Icons.Filled.SelectAll, contentDescription = null)
                            },
                            onClick = {
                                onSelectAll()
                                showMoreMenu = false
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.copy_path)) },
                            leadingIcon = {
                                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                            },
                            onClick = {
                                onCopyPath()
                                showMoreMenu = false
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (isBookmarked) R.string.bookmark_remove
                                        else R.string.bookmark_add
                                    )
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isBookmarked) {
                                        Icons.Filled.BookmarkRemove
                                    } else {
                                        Icons.Filled.BookmarkAdd
                                    },
                                    contentDescription = null
                                )
                            },
                            onClick = {
                                onToggleBookmark()
                                showMoreMenu = false
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = stringResource(R.string.exit_app),
                                    color = MaterialTheme.colorScheme.error
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.PowerSettingsNew,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error
                                )
                            },
                            onClick = {
                                onExitApp()
                                showMoreMenu = false
                            }
                        )
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface
            )
        )

        BreadcrumbBar(
            currentPath = currentPath,
            onPathClick = onPathClick,
            onLastSegmentBounds = onBreadcrumbBounds
        )
    }
}

// =============================================================================
//  多选模式顶栏 (照搬 MaterialFiles 的 OverlayToolbar)
// =============================================================================
@Composable
private fun SelectionTopBar(
    folderCount: Int,
    fileCount: Int,
    totalSize: Long,
    totalCount: Int,
    isFavorite: Boolean,
    isDirectory: Boolean,
    onClose: () -> Unit,
    onToggleSelectAll: () -> Unit,
    onInvertSelection: () -> Unit,
    onCut: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onProperties: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var showMoreMenu by remember { mutableStateOf(false) }
    val count = folderCount + fileCount
    val singleSelection = count == 1
    val allSelected = totalCount > 0 && count >= totalCount

    // 副标题: 未选中时提示; 否则显示文件夹/文件数量, 有文件时追加文件总大小 (文件夹不遍历)
    val subtitle = if (count == 0) {
        stringResource(R.string.selection_hint)
    } else {
        val folderText = if (folderCount > 0) {
            stringResource(R.string.subtitle_folder_count, folderCount)
        } else null
        val fileText = if (fileCount > 0) {
            stringResource(R.string.subtitle_file_count, fileCount)
        } else null
        val summary = listOfNotNull(folderText, fileText)
            .joinToString(stringResource(R.string.subtitle_separator))
        if (fileCount > 0) {
            summary + " · " + stringResource(R.string.selected_size, FileItem.formatSize(totalSize))
        } else {
            summary
        }
    }

    TopAppBar(
        title = {
            Column {
                // 标题行: 仅显示选中数量, 全选/全不选收进右侧更多菜单
                Text(
                    text = stringResource(R.string.selected_count, count),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.exit_selection)
                )
            }
        },
        actions = {
            IconButton(onClick = onCut, enabled = count > 0) {
                Icon(
                    imageVector = Icons.Filled.ContentCut,
                    contentDescription = stringResource(R.string.action_cut)
                )
            }
            IconButton(onClick = onCopy, enabled = count > 0) {
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = stringResource(R.string.action_copy)
                )
            }
            IconButton(onClick = onDelete, enabled = count > 0) {
                Icon(
                    imageVector = Icons.Filled.Delete,
                    contentDescription = stringResource(R.string.action_delete)
                )
            }
            Box {
                IconButton(onClick = { showMoreMenu = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = stringResource(R.string.more)
                    )
                }
                StyledDropdownMenu(
                    expanded = showMoreMenu,
                    onDismissRequest = { showMoreMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_share)) },
                        leadingIcon = {
                            Icon(Icons.Filled.Share, contentDescription = null)
                        },
                        enabled = count > 0,
                        onClick = {
                            onShare()
                            showMoreMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_rename)) },
                        leadingIcon = {
                            Icon(Icons.Filled.Edit, contentDescription = null)
                        },
                        enabled = singleSelection,
                        onClick = {
                            onRename()
                            showMoreMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_properties)) },
                        leadingIcon = {
                            Icon(Icons.Filled.Info, contentDescription = null)
                        },
                        enabled = singleSelection,
                        onClick = {
                            onProperties()
                            showMoreMenu = false
                        }
                    )
                    if (isDirectory) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    stringResource(
                                        if (isFavorite) R.string.action_unfavorite
                                        else R.string.action_favorite
                                    )
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isFavorite) {
                                        Icons.Filled.Star
                                    } else {
                                        Icons.Filled.StarBorder
                                    },
                                    contentDescription = null
                                )
                            },
                            enabled = singleSelection,
                            onClick = {
                                onToggleFavorite()
                                showMoreMenu = false
                            }
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(
                                    if (allSelected) R.string.select_none else R.string.select_all
                                )
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Filled.SelectAll, contentDescription = null)
                        },
                        enabled = totalCount > 0,
                        onClick = {
                            onToggleSelectAll()
                            showMoreMenu = false
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.invert_selection)) },
                        leadingIcon = {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null)
                        },
                        enabled = totalCount > 0,
                        onClick = {
                            onInvertSelection()
                            showMoreMenu = false
                        }
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    )
}

// =============================================================================
//  搜索顶栏
// =============================================================================
@Composable
private fun SearchTopBar(
    query: String,
    isLoading: Boolean,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    // TextFieldState 承载输入; 与外部 query 双向同步 (例如清空时父级状态立即更新)
    val queryState = rememberTextFieldState(
        initialText = query,
        onTextChanged = { onQueryChange(it.toString()) }
    )
    LaunchedEffect(query) {
        if (queryState.text.toString() != query) {
            queryState.setTextAndPlaceCursorAtEnd(query)
        }
    }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    TopAppBar(
        title = {
            TextField(
                state = queryState,
                lineLimits = TextFieldLineLimits.SingleLine,
                placeholder = { Text(stringResource(R.string.search_placeholder)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                trailingIcon = {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else if (queryState.text.isNotEmpty()) {
                        IconButton(onClick = { queryState.clearText() }) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.clear)
                            )
                        }
                    }
                }
            )
        },
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.exit_search)
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface
        )
    )
}

// =============================================================================
//  保存模式顶栏 (接收其他 App 分享的文件)
// =============================================================================
@Composable
private fun SaveModeTopBar(
    currentDirName: String,
    onCancel: () -> Unit
) {
    TopAppBar(
        title = {
            Column {
                Text(
                    text = stringResource(R.string.save_mode_select_folder),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = currentDirName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cancel)
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    )
}

// =============================================================================
//  保存模式底部栏
// =============================================================================
@Composable
private fun SaveModeBar(
    fileCount: Int,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    Column {
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.save_files_count, fileCount),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = stringResource(R.string.save_here),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.cancel))
            }
            Button(onClick = onSave) {
                Text(stringResource(R.string.save_here))
            }
        }
    }
}

// =============================================================================
//  新建文档模式底部栏 (ACTION_CREATE_DOCUMENT)
// =============================================================================
@Composable
private fun CreateDocumentBar(
    fileName: String,
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    Column {
        HorizontalDivider()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.create_document_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = fileName,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.cancel))
            }
            Button(onClick = onSave) {
                Text(stringResource(R.string.save_here))
            }
        }
    }
}

// =============================================================================
//  FAB 速度拨号 (照搬 MaterialFiles 的 SpeedDialView)
// =============================================================================
@Composable
private fun FabSpeedDial(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onCreateFolder: () -> Unit,
    onCreateFile: () -> Unit
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 135f else 0f,
        label = "fabRotation"
    )
    Column(horizontalAlignment = Alignment.End) {
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            Column(horizontalAlignment = Alignment.End) {
                SpeedDialAction(
                    icon = Icons.Filled.CreateNewFolder,
                    label = stringResource(R.string.create_folder),
                    onClick = onCreateFolder
                )
                Spacer(modifier = Modifier.height(12.dp))
                SpeedDialAction(
                    icon = Icons.AutoMirrored.Filled.NoteAdd,
                    label = stringResource(R.string.create_file),
                    onClick = onCreateFile
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
        FloatingActionButton(
            onClick = { onExpandedChange(!expanded) },
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.nav_create),
                modifier = Modifier.rotate(rotation)
            )
        }
    }
}

@Composable
private fun SpeedDialAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label
            )
        }
    }
}

// =============================================================================
//  底部操控栏 (MT 风格)
// =============================================================================
@Composable
private fun BottomNavBar(
    canBack: Boolean,
    canForward: Boolean,
    atRoot: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onCreateFolder: () -> Unit,
    onCreateFile: () -> Unit,
    onNavigateUp: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp)
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // 顺序: 上一步、新建文件夹、上一级、新建文件、下一步
            ActionBarItem(
                Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.nav_back),
                enabled = canBack, onClick = onBack
            )
            ActionBarItem(
                Icons.Filled.CreateNewFolder, stringResource(R.string.create_folder),
                onClick = onCreateFolder
            )
            ActionBarItem(
                Icons.Filled.ArrowUpward, stringResource(R.string.nav_up),
                enabled = !atRoot, onClick = onNavigateUp
            )
            ActionBarItem(
                Icons.AutoMirrored.Filled.NoteAdd, stringResource(R.string.create_file),
                onClick = onCreateFile
            )
            ActionBarItem(
                Icons.AutoMirrored.Filled.ArrowForward, stringResource(R.string.nav_forward),
                enabled = canForward, onClick = onForward
            )
        }
    }
}

@Composable
private fun ActionBarItem(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val tint = if (enabled) MaterialTheme.colorScheme.onSurface
    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            modifier = Modifier.size(22.dp),
            tint = tint
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint
        )
    }
}

// =============================================================================
//  粘贴栏 (照搬 MaterialFiles 的底部工具栏)
// =============================================================================
@Composable
private fun PasteBar(
    itemCount: Int,
    isCut: Boolean,
    onPaste: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCancel) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cancel)
                )
            }
            Text(
                text = stringResource(
                    if (isCut) R.string.pending_move else R.string.pending_copy,
                    itemCount
                ),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 16.dp, end = 8.dp)
            )
            TextButton(onClick = onPaste) {
                Text(stringResource(R.string.paste))
            }
        }
    }
}

// =============================================================================
//  空列表占位 (照搬 MaterialFiles 的 empty view: 240dp 大图标 + 文案)
// =============================================================================
@Composable
private fun RefreshableCenter(
    content: @Composable () -> Unit
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Box(
                modifier = Modifier.fillParentMaxSize(),
                contentAlignment = Alignment.Center
            ) { content() }
        }
    }
}

@Composable
private fun EmptyPlaceholder(text: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            painter = painterResource(AppIcons.empty),
            contentDescription = null,
            modifier = Modifier.size(240.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// =============================================================================
//  面包屑 (照搬 MaterialFiles 的 BreadcrumbLayout)
// =============================================================================
@Composable
private fun BreadcrumbBar(
    currentPath: String,
    onPathClick: (String) -> Unit,
    onLastSegmentBounds: ((Rect) -> Unit)? = null
) {
    val internalStorage = stringResource(R.string.internal_storage)
    val segments = remember(currentPath) { buildPathSegments(currentPath, internalStorage) }
    val scrollState = rememberScrollState()
    // 进入更深目录后滚动到末尾, 让新增的路径段立即出现在面包屑末尾,
    // 文件夹展开动画的名称落点也据此计算。
    LaunchedEffect(segments.size) {
        withFrameNanos { }
        scrollState.animateScrollTo(scrollState.maxValue)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(start = 60.dp, end = 4.dp)
            .horizontalScroll(scrollState),
        verticalAlignment = Alignment.CenterVertically
    ) {
        segments.forEachIndexed { index, (name, path) ->
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .clickable { onPathClick(path) }
                    .padding(start = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (index == segments.lastIndex)
                        FontWeight.Medium
                    else
                        FontWeight.Normal,
                    color = if (index == segments.lastIndex)
                        MaterialTheme.colorScheme.onSurface
                    else
                        MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (onLastSegmentBounds != null && index == segments.lastIndex) {
                        Modifier.onGloballyPositioned {
                            onLastSegmentBounds(it.boundsInRoot())
                        }
                    } else {
                        Modifier
                    }
                )
                if (index < segments.lastIndex) {
                    Icon(
                        imageVector = Icons.Filled.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

private fun buildPathSegments(path: String, rootLabel: String): List<Pair<String, String>> {
    val segments = mutableListOf<Pair<String, String>>()
    val parts = path.split(File.separator).filter { it.isNotEmpty() }
    var accumulatedPath =
        if (path.startsWith(File.separator)) File.separator else ""

    for (part in parts) {
        accumulatedPath = if (accumulatedPath.endsWith(File.separator))
            accumulatedPath + part
        else
            accumulatedPath + File.separator + part

        // 跳过存储根上方的系统路径（如 /storage、/storage/emulated），这些路径没有读取权限
        if (accumulatedPath != FileManagerViewModel.storageRoot &&
            !accumulatedPath.startsWith(FileManagerViewModel.storageRoot + File.separator))
            continue

        val displayName = if (accumulatedPath == FileManagerViewModel.storageRoot) rootLabel
            else if (part.length > 16) part.take(13) + ".."
            else part
        segments.add(displayName to accumulatedPath)
    }
    return segments
}

// =============================================================================
//  进入文件夹的容器变换过渡 (Android 11 风格)
// =============================================================================

/** 阶段一的上限进度：卡片铺满内容区、目录切换发生的时刻。 */
private const val FOLDER_OPEN_PHASE_SPLIT = 0.5f

/** 卡片从被点的行扩展到整个内容区的时长。 */
private const val FOLDER_OPEN_EXPAND_MS = 240

/** 卡片淡出、露出新目录列表的时长。 */
private const val FOLDER_OPEN_SETTLE_MS = 200

/** 点击瞬间冻结的几何信息（均位于 root 坐标系）。 */
private data class FolderTransformStart(
    val item: FileItem,
    val sourcePath: String,
    val rowBounds: Rect,
    val nameBounds: Rect,
    val contentBounds: Rect,
    val breadcrumbBounds: Rect,
    val clickedIndex: Int
)

/**
 * 容器变换过渡层：
 * 被点击的文件夹行扩张成整页，名称飘到面包屑末尾成为新的一段，
 * 相邻的行分别向上 / 向下分离，卡片铺满后静默切换目录再淡出。
 */
@Composable
private fun FolderOpenOverlay(
    start: FolderTransformStart,
    progress: Animatable<Float, AnimationVector1D>,
    containerOrigin: Offset
) {
    val density = LocalDensity.current
    val split = FastOutSlowInEasing.transform(
        (progress.value / FOLDER_OPEN_PHASE_SPLIT).coerceIn(0f, 1f)
    )
    val reveal = ((progress.value - FOLDER_OPEN_PHASE_SPLIT) / (1f - FOLDER_OPEN_PHASE_SPLIT))
        .coerceIn(0f, 1f)

    val rowRect = start.rowBounds.translate(-containerOrigin.x, -containerOrigin.y)
    val contentRect = start.contentBounds.translate(-containerOrigin.x, -containerOrigin.y)
    val cardRect = lerpRect(rowRect, contentRect, split)
    val cardShape = RoundedCornerShape(12.dp * (1f - split))

    val nameRect = start.nameBounds.translate(-containerOrigin.x, -containerOrigin.y)
    val breadcrumbRect = start.breadcrumbBounds.translate(-containerOrigin.x, -containerOrigin.y)
    // 名称的落点：面包屑最后一段的右侧，即新路径段即将出现的位置
    // （路径过深时面包屑可横向滚动，落点收进内容区右边缘内，避免飞出屏幕）
    val nameGap = with(density) { 8.dp.toPx() }
    val nameTargetX = minOf(breadcrumbRect.right + nameGap, contentRect.right - nameGap)
    val nameTargetY = breadcrumbRect.center.y - nameRect.height / 2f
    val nameAlpha = if (split < 0.86f) 1f else ((1f - split) / 0.14f).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            // 过渡期间吞掉点击，避免误触到下面的列表和顶栏
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(cardRect.left.roundToInt(), cardRect.top.roundToInt()) }
                .size(
                    width = with(density) { cardRect.width.toDp() },
                    height = with(density) { cardRect.height.toDp() }
                )
                .graphicsLayer {
                    alpha = 1f - reveal
                    shape = cardShape
                    shadowElevation = (8.dp * (1f - split)).toPx()
                }
                .background(MaterialTheme.colorScheme.background, cardShape)
        )

        Text(
            text = start.item.name,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier
                .width(with(density) { nameRect.width.toDp() })
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0f, 0f)
                    translationX = nameRect.left + (nameTargetX - nameRect.left) * split
                    translationY = nameRect.top + (nameTargetY - nameRect.top) * split
                    val nameScale = 1f - 0.12f * split
                    scaleX = nameScale
                    scaleY = nameScale
                    alpha = nameAlpha
                }
        )
    }
}

/** 在两个矩形之间线性插值，用于卡片扩张。 */
private fun lerpRect(from: Rect, to: Rect, fraction: Float): Rect = Rect(
    left = from.left + (to.left - from.left) * fraction,
    top = from.top + (to.top - from.top) * fraction,
    right = from.right + (to.right - from.right) * fraction,
    bottom = from.bottom + (to.bottom - from.bottom) * fraction
)

// =============================================================================
//  目录切换过渡
// =============================================================================

/** 目录切换时旧页淡出时长 (加速离场)。 */
private const val DIR_FADE_OUT_MS = 90

/** 新页淡入的启动延迟: 略短于旧页淡出时长, 留一点轻微交叠以掩盖背景闪白。 */
private const val DIR_IN_DELAY_MS = 60

/** 目录切换时新页淡入 (同时由 [DIR_ENTER_SCALE] 回到 1) 的时长。 */
private const val DIR_FADE_IN_MS = 180

/** 新页淡入的起始缩放值, 让列表有轻微"向前落定"的纵深感。 */
private const val DIR_ENTER_SCALE = 0.92f
