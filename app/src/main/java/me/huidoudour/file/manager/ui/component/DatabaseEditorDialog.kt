package me.huidoudour.file.manager.ui.component

import android.database.Cursor
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.huidoudour.file.manager.R
import me.huidoudour.file.manager.icons.AppIcons
import me.huidoudour.file.manager.model.FileItem
import me.huidoudour.file.manager.util.DbCell
import me.huidoudour.file.manager.util.DbColumn
import me.huidoudour.file.manager.util.DbRow
import me.huidoudour.file.manager.util.DbSqlResult
import me.huidoudour.file.manager.util.DbTable
import me.huidoudour.file.manager.util.DbTableData
import me.huidoudour.file.manager.util.DatabaseSession
import me.huidoudour.file.manager.util.ShizukuFs

/** 每页行数: 兼顾浏览效率与单页组合开销 */
private const val DB_PAGE_SIZE = 50

/** 数据表格的列宽 / 行高 / 行号列宽 */
private val DB_CELL_WIDTH = 140.dp
private val DB_ROW_NUMBER_WIDTH = 44.dp
private val DB_ROW_HEIGHT = 44.dp

/** 表格外框: 圆角 + 1dp 描边 (与 Event 项目卡片风格一致) */
private val DB_TABLE_SHAPE = RoundedCornerShape(12.dp)
private val DB_TABLE_BORDER_WIDTH = 1.dp

/** 一格单元格的编辑目标 */
private data class CellEditTarget(
    val rowNumber: Int,
    val row: DbRow,
    val columnName: String,
    val column: DbColumn?,
    val cell: DbCell
)

/** 会话实例用普通对象持有, 保证 disposable 时能关闭到同一个实例 */
private class DatabaseSessionHolder {
    var session: DatabaseSession? = null
}

/**
 * SQLite 数据库查看 / 编辑器 (全屏对话框)。
 *
 * - 数据页: 表选择、分页浏览、点击单元格修改、添加 / 删除记录
 * - 结构页: 列定义 (类型、主键、非空、默认值) 与建表语句
 * - SQL 页: 执行单条 SQL, 查询结果显示为表格, 写语句提示影响行数
 *
 * Android/data 等受限路径先由 Shizuku 导出到应用缓存, 修改后通过顶栏保存按钮写回原文件;
 * 普通路径直接读写原文件, 修改即时生效。无写权限或文件本身只读时自动进入只读模式。
 */
@Composable
fun DatabaseEditorDialog(
    item: FileItem,
    onSaved: () -> Unit,
    onOpenWith: () -> Unit,
    onDismiss: () -> Unit
) {
    // 按路径重置全部状态: 从一个数据库切到另一个时不会残留旧表/旧页码
    key(item.path) {
        DatabaseEditorContent(item, onSaved, onOpenWith, onDismiss)
    }
}

@Composable
private fun DatabaseEditorContent(
    item: FileItem,
    onSaved: () -> Unit,
    onOpenWith: () -> Unit,
    onDismiss: () -> Unit
) {
    val localState = rememberLocalFile(item)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val holder = remember { DatabaseSessionHolder() }

    var session by remember { mutableStateOf<DatabaseSession?>(null) }
    var opening by remember { mutableStateOf(true) }
    var openError by remember { mutableStateOf<String?>(null) }
    var reopenToken by remember { mutableIntStateOf(0) }
    var tables by remember { mutableStateOf<List<DbTable>>(emptyList()) }
    var selectedTable by remember { mutableStateOf<DbTable?>(null) }
    var tabIndex by remember { mutableIntStateOf(0) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var pageData by remember { mutableStateOf<DbTableData?>(null) }
    var refreshToken by remember { mutableIntStateOf(0) }
    var columns by remember { mutableStateOf<List<DbColumn>>(emptyList()) }
    var createSql by remember { mutableStateOf<String?>(null) }
    var sqlText by remember { mutableStateOf("") }
    var sqlResult by remember { mutableStateOf<DbSqlResult?>(null) }
    var sqlError by remember { mutableStateOf<String?>(null) }
    var sqlRunning by remember { mutableStateOf(false) }
    var editingCell by remember { mutableStateOf<CellEditTarget?>(null) }
    var editError by remember { mutableStateOf<String?>(null) }
    var modified by remember { mutableStateOf(false) }
    var showCloseConfirm by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val elevated = ShizukuFs.needsElevation(item.path)
    val savedMessage = stringResource(R.string.db_saved)
    val saveFailedTemplate = stringResource(R.string.db_save_failed)
    val operationFailedTemplate = stringResource(R.string.db_operation_failed)
    val readOnlyHint = stringResource(R.string.db_read_only_hint)
    val insertedMessage = stringResource(R.string.db_inserted)
    val deletedMessage = stringResource(R.string.db_deleted)
    val updatedMessage = stringResource(R.string.db_updated)

    fun closeSession() {
        val current = holder.session
        holder.session = null
        session = null
        if (current != null) {
            runCatching {
                current.checkpoint()
                current.close()
            }
        }
    }

    fun dismissNow() {
        val changed = modified
        closeSession()
        if (changed) onSaved()
        onDismiss()
    }

    fun requestClose() {
        if (saving) return
        // 受限路径的修改只写在缓存副本里, 关闭前必须决定是否写回
        if (elevated && modified) showCloseConfirm = true else dismissNow()
    }

    fun saveToRemote(closeAfter: Boolean) {
        val current = session ?: return
        val localFile = localState.file ?: return
        if (saving) return
        saving = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    // 先把 WAL 合并进主文件, 保证写回的是完整数据库
                    current.checkpoint()
                    if (!ShizukuFs.importFromLocal(localFile, item.path)) {
                        error("写入原文件失败")
                    }
                }
            }
            saving = false
            if (result.isSuccess) {
                modified = false
                showCloseConfirm = false
                onSaved()
                snackbarHostState.showSnackbar(savedMessage)
                if (closeAfter) dismissNow()
            } else {
                snackbarHostState.showSnackbar(
                    saveFailedTemplate.format(result.exceptionOrNull()?.message.orEmpty())
                )
            }
        }
    }

    fun retryOpen() {
        closeSession()
        tables = emptyList()
        selectedTable = null
        pageData = null
        openError = null
        opening = true
        reopenToken++
    }

    /** 重新读取表列表; 当前表被删除时切到第一个可用表 */
    fun refreshAll() {
        val current = session ?: run {
            retryOpen()
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { current.listTables() } }
            result.onSuccess { fresh ->
                tables = fresh
                val selected = selectedTable
                if (selected == null || fresh.none { it.name == selected.name }) {
                    selectedTable = fresh.firstOrNull { !it.isView } ?: fresh.firstOrNull()
                    pageIndex = 0
                    pageData = null
                }
                refreshToken++
            }.onFailure {
                snackbarHostState.showSnackbar(
                    operationFailedTemplate.format(it.message.orEmpty())
                )
            }
        }
    }

    fun addRow() {
        val current = session ?: return
        val table = selectedTable ?: return
        if (pageData?.editable != true) {
            scope.launch { snackbarHostState.showSnackbar(readOnlyHint) }
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    current.insertRow(table.name)
                    current.countRows(table.name)
                }
            }
            result.onSuccess { total ->
                modified = true
                // 新行通常追加在末尾, 跳到最后一页让用户直接看到
                pageIndex = if (total <= 0) 0 else ((total - 1) / DB_PAGE_SIZE).toInt()
                refreshToken++
                snackbarHostState.showSnackbar(insertedMessage)
            }.onFailure {
                snackbarHostState.showSnackbar(
                    operationFailedTemplate.format(it.message.orEmpty())
                )
            }
        }
    }

    fun confirmCellEdit(target: CellEditTarget, text: String, isNull: Boolean) {
        val current = session ?: return
        val table = selectedTable ?: return
        val key = target.row.key
        if (pageData?.editable != true || key == null) {
            editError = readOnlyHint
            return
        }
        val value = try {
            if (isNull) null else parseDbInput(text, target)
        } catch (e: IllegalArgumentException) {
            editError = e.message ?: "输入无效"
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { current.updateCell(table.name, key, target.columnName, value) }
            }
            result.onSuccess {
                modified = true
                editingCell = null
                editError = null
                refreshToken++
                snackbarHostState.showSnackbar(updatedMessage)
            }.onFailure {
                editError = it.message ?: "更新失败"
            }
        }
    }

    fun deleteRow(target: CellEditTarget) {
        val current = session ?: return
        val table = selectedTable ?: return
        val key = target.row.key
        if (pageData?.editable != true || key == null) {
            editError = readOnlyHint
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { current.deleteRow(table.name, key) }
            }
            result.onSuccess {
                modified = true
                editingCell = null
                editError = null
                refreshToken++
                snackbarHostState.showSnackbar(deletedMessage)
            }.onFailure {
                editError = it.message ?: "删除失败"
            }
        }
    }

    fun executeSql() {
        val current = session ?: return
        val statement = sqlText.trim()
        if (statement.isEmpty() || sqlRunning) return
        sqlRunning = true
        sqlError = null
        scope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { current.runSql(statement) } }
            sqlRunning = false
            val value = result.getOrElse {
                sqlResult = null
                sqlError = it.message
                return@launch
            }
            sqlResult = value
            if (value is DbSqlResult.Affected) {
                modified = true
                // DDL 可能增删表, 重新读取表列表与当前页
                val fresh = withContext(Dispatchers.IO) {
                    runCatching { current.listTables() }.getOrDefault(tables)
                }
                tables = fresh
                val selected = selectedTable
                if (selected != null && fresh.none { it.name == selected.name }) {
                    selectedTable = fresh.firstOrNull { !it.isView } ?: fresh.firstOrNull()
                    pageIndex = 0
                    pageData = null
                }
                refreshToken++
            }
        }
    }

    // 打开数据库: 受限路径的导出已在 rememberLocalFile 中完成
    LaunchedEffect(localState.file, localState.loading, reopenToken) {
        val file = localState.file
        if (file == null) {
            if (!localState.loading) {
                opening = false
                openError = localState.error ?: "文件不可用"
            }
            return@LaunchedEffect
        }
        opening = true
        openError = null
        val openResult = withContext(Dispatchers.IO) {
            runCatching { DatabaseSession.open(file) }
        }
        val opened = openResult.getOrElse {
            opening = false
            openError = it.message ?: "无法打开数据库"
            return@LaunchedEffect
        }
        holder.session = opened
        session = opened
        val tableResult = withContext(Dispatchers.IO) { runCatching { opened.listTables() } }
        if (tableResult.isSuccess) {
            tables = tableResult.getOrThrow()
            selectedTable = tables.firstOrNull { !it.isView } ?: tables.firstOrNull()
        } else {
            openError = tableResult.exceptionOrNull()?.message ?: "无法读取数据库"
            closeSession()
        }
        opening = false
    }

    // 切换表 / 翻页 / 刷新时重新读取当前页
    LaunchedEffect(selectedTable?.name, pageIndex, refreshToken, session) {
        val current = session ?: return@LaunchedEffect
        val table = selectedTable ?: run {
            pageData = null
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.IO) {
            runCatching {
                current.loadPage(table.name, pageIndex * DB_PAGE_SIZE, DB_PAGE_SIZE)
            }
        }
        result.onSuccess { data ->
            // 删除最后几行后页码可能越界, 自动回到末页
            val lastPage = if (data.total <= 0) 0 else ((data.total - 1) / DB_PAGE_SIZE).toInt()
            if (pageIndex > lastPage) {
                pageIndex = lastPage
            } else {
                pageData = data
            }
        }.onFailure {
            pageData = null
            snackbarHostState.showSnackbar(
                operationFailedTemplate.format(it.message.orEmpty())
            )
        }
    }

    // 表结构 (列定义与建表语句)
    LaunchedEffect(selectedTable?.name, refreshToken, session) {
        val current = session ?: return@LaunchedEffect
        val table = selectedTable ?: run {
            columns = emptyList()
            createSql = null
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.IO) {
            runCatching { current.listColumns(table.name) to current.tableSql(table.name) }
        }
        result.onSuccess { (cols, sql) ->
            columns = cols
            createSql = sql
        }.onFailure {
            columns = emptyList()
            createSql = null
        }
    }

    // 对话框销毁时兜底关闭数据库连接
    DisposableEffect(Unit) {
        onDispose {
            val current = holder.session
            holder.session = null
            if (current != null) {
                runCatching {
                    current.checkpoint()
                    current.close()
                }
            }
        }
    }

    Dialog(
        onDismissRequest = ::requestClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        // Dialog 是独立窗口, 系统栏图标默认按浅色主题绘制;
        // 深色主题下需显式改成浅色图标, 否则会与深色顶栏融为一体。
        val view = LocalView.current
        val lightSystemBarBackground = MaterialTheme.colorScheme.surface.luminance() > 0.5f
        DisposableEffect(view, lightSystemBarBackground) {
            val window = (view.parent as? DialogWindowProvider)?.window
            // 键盘 insets 交给 Compose 的 imePadding, 窗口自身不缩放/平移, 避免双重避让
            window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING)
            window?.let { WindowCompat.getInsetsController(it, view) }?.apply {
                isAppearanceLightStatusBars = lightSystemBarBackground
                isAppearanceLightNavigationBars = lightSystemBarBackground
            }
            onDispose { }
        }

        val currentSession = session
        val sqliteVersion = currentSession?.sqliteVersion
        val subtitle = when {
            opening -> stringResource(R.string.db_loading)
            openError != null -> stringResource(R.string.db_open_failed)
            currentSession?.readOnly == true -> if (sqliteVersion != null) {
                stringResource(R.string.db_tables_count_ro_version, tables.size, sqliteVersion)
            } else {
                stringResource(R.string.db_tables_count_ro, tables.size)
            }
            else -> if (sqliteVersion != null) {
                stringResource(R.string.db_tables_count_version, tables.size, sqliteVersion)
            } else {
                stringResource(R.string.db_tables_count, tables.size)
            }
        }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .imePadding(),
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = ::requestClose) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.close)
                            )
                        }
                    },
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
                                color = if (openError != null) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                maxLines = 1
                            )
                        }
                    },
                    actions = {
                        if (elevated) {
                            IconButton(
                                onClick = { saveToRemote(closeAfter = false) },
                                enabled = modified && !saving
                            ) {
                                if (saving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Save,
                                        contentDescription = stringResource(R.string.db_save)
                                    )
                                }
                            }
                        }
                        IconButton(onClick = ::refreshAll) {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = stringResource(R.string.db_refresh)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            contentWindowInsets = WindowInsets.safeDrawing
        ) { padding ->
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
            ) {
                when {
                    opening -> LoadingPane(stringResource(R.string.db_loading))

                    openError != null -> OpenErrorPane(
                        message = openError.orEmpty(),
                        onRetry = ::retryOpen,
                        onOpenWith = {
                            closeSession()
                            onOpenWith()
                        }
                    )

                    else -> {
                        TableSelector(
                            tables = tables,
                            selected = selectedTable,
                            onSelect = { table ->
                                if (selectedTable?.name != table.name) {
                                    selectedTable = table
                                    pageIndex = 0
                                    pageData = null
                                }
                            }
                        )
                        PrimaryTabRow(
                            selectedTabIndex = tabIndex,
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Tab(
                                selected = tabIndex == 0,
                                onClick = { tabIndex = 0 },
                                text = { Text(stringResource(R.string.db_tab_data)) }
                            )
                            Tab(
                                selected = tabIndex == 1,
                                onClick = { tabIndex = 1 },
                                text = { Text(stringResource(R.string.db_tab_structure)) }
                            )
                            Tab(
                                selected = tabIndex == 2,
                                onClick = { tabIndex = 2 },
                                text = { Text(stringResource(R.string.db_tab_sql)) }
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            when (tabIndex) {
                                0 -> DatabaseDataTab(
                                    table = selectedTable,
                                    data = pageData,
                                    pageIndex = pageIndex,
                                    onCellClick = { rowIndex, columnIndex ->
                                        val data = pageData
                                        val row = data?.rows?.getOrNull(rowIndex)
                                        val columnName = data?.columns?.getOrNull(columnIndex)
                                        val cell = row?.cells?.getOrNull(columnIndex)
                                        if (data != null && row != null &&
                                            columnName != null && cell != null
                                        ) {
                                            editError = null
                                            editingCell = CellEditTarget(
                                                rowNumber = rowIndex +
                                                    pageIndex * DB_PAGE_SIZE + 1,
                                                row = row,
                                                columnName = columnName,
                                                column = columns.firstOrNull {
                                                    it.name.equals(columnName, true)
                                                },
                                                cell = cell
                                            )
                                        }
                                    },
                                    onAddRow = ::addRow,
                                    onPrevPage = { if (pageIndex > 0) pageIndex-- },
                                    onNextPage = {
                                        val total = pageData?.total ?: 0L
                                        if ((pageIndex + 1) * DB_PAGE_SIZE < total) {
                                            pageIndex++
                                        }
                                    }
                                )

                                1 -> DatabaseStructureTab(
                                    table = selectedTable,
                                    columns = columns,
                                    createSql = createSql
                                )

                                else -> DatabaseSqlTab(
                                    sqlText = sqlText,
                                    onSqlTextChange = { sqlText = it },
                                    result = sqlResult,
                                    error = sqlError,
                                    running = sqlRunning,
                                    onRun = ::executeSql
                                )
                            }
                        }
                    }
                }
            }
        }

        // 受限路径关闭前的写回确认
        if (showCloseConfirm) {
            AlertDialog(
                onDismissRequest = { showCloseConfirm = false },
                title = { Text(stringResource(R.string.db_discard_title)) },
                text = { Text(stringResource(R.string.db_discard_message, item.name)) },
                confirmButton = {
                    TextButton(
                        onClick = { saveToRemote(closeAfter = true) },
                        enabled = !saving
                    ) {
                        Text(stringResource(R.string.db_save_and_close))
                    }
                },
                dismissButton = {
                    TextButton(onClick = ::dismissNow, enabled = !saving) {
                        Text(stringResource(R.string.db_discard))
                    }
                }
            )
        }

        // 单元格编辑 / 删除确认
        editingCell?.let { target ->
            val editable = pageData?.editable == true && target.row.key != null
            CellEditDialog(
                target = target,
                editable = editable,
                error = editError,
                onConfirm = { text, isNull -> confirmCellEdit(target, text, isNull) },
                onDelete = { deleteRow(target) },
                onDismiss = {
                    editingCell = null
                    editError = null
                }
            )
        }
    }
}

// =============================================================================
//  顶栏 / 状态页 / 表选择
// =============================================================================

@Composable
private fun LoadingPane(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OpenErrorPane(
    message: String,
    onRetry: () -> Unit,
    onOpenWith: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                painter = painterResource(id = AppIcons.fileDatabase),
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = stringResource(R.string.db_open_failed),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onRetry) {
                    Text(stringResource(R.string.db_retry))
                }
                OutlinedButton(onClick = onOpenWith) {
                    Text(stringResource(R.string.db_open_with))
                }
            }
        }
    }
}

@Composable
private fun TableSelector(
    tables: List<DbTable>,
    selected: DbTable?,
    onSelect: (DbTable) -> Unit
) {
    if (tables.isEmpty()) return
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(
            horizontal = 12.dp,
            vertical = 8.dp
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(tables, key = { it.name }) { table ->
            FilterChip(
                selected = selected?.name == table.name,
                onClick = { onSelect(table) },
                label = {
                    Text(
                        text = table.name,
                        modifier = Modifier.widthIn(max = 220.dp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = if (table.isView) {
                    {
                        Icon(
                            imageVector = Icons.Filled.Visibility,
                            contentDescription = stringResource(R.string.db_view),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    null
                }
            )
        }
    }
}

// =============================================================================
//  数据页
// =============================================================================

@Composable
private fun DatabaseDataTab(
    table: DbTable?,
    data: DbTableData?,
    pageIndex: Int,
    onCellClick: (rowIndex: Int, columnIndex: Int) -> Unit,
    onAddRow: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit
) {
    if (table == null) {
        EmptyPane(stringResource(R.string.db_no_tables))
        return
    }
    if (data == null) {
        // 首次加载与翻页等待都显示加载态, 避免短暂闪出“表中没有数据”
        LoadingPane(stringResource(R.string.db_loading))
        return
    }
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (data.rows.isEmpty()) {
                EmptyPane(stringResource(R.string.db_empty_table))
            } else {
                val horizontal = rememberScrollState()
                val vertical = rememberScrollState()
                DbTableFrame(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(vertical)
                    ) {
                        Column(modifier = Modifier.horizontalScroll(horizontal)) {
                            Row(
                                modifier = Modifier
                                    .height(DB_ROW_HEIGHT)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                GridHeaderCell(
                                    text = stringResource(R.string.db_row_number),
                                    width = DB_ROW_NUMBER_WIDTH
                                )
                                TableCellDivider()
                                data.columns.forEachIndexed { columnIndex, name ->
                                    GridHeaderCell(text = name, width = DB_CELL_WIDTH)
                                    if (columnIndex != data.columns.lastIndex) {
                                        TableCellDivider()
                                    }
                                }
                            }
                            HorizontalDivider(
                                thickness = DB_TABLE_BORDER_WIDTH,
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            data.rows.forEachIndexed { index, row ->
                                Row(modifier = Modifier.height(DB_ROW_HEIGHT)) {
                                    GridBodyCell(
                                        width = DB_ROW_NUMBER_WIDTH,
                                        clickable = false,
                                        onClick = {}
                                    ) {
                                        Text(
                                            text = (pageIndex * DB_PAGE_SIZE + index + 1)
                                                .toString(),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                    TableCellDivider()
                                    row.cells.forEachIndexed { columnIndex, cell ->
                                        GridBodyCell(
                                            width = DB_CELL_WIDTH,
                                            // 只读表也允许点开查看完整内容, 编辑按钮由弹窗按状态隐藏
                                            clickable = true,
                                            onClick = { onCellClick(index, columnIndex) }
                                        ) {
                                            DbCellContent(cell)
                                        }
                                        if (columnIndex != row.cells.lastIndex) {
                                            TableCellDivider()
                                        }
                                    }
                                }
                                if (index != data.rows.lastIndex) {
                                    HorizontalDivider(
                                        thickness = DB_TABLE_BORDER_WIDTH,
                                        color = MaterialTheme.colorScheme.outlineVariant
                                            .copy(alpha = 0.6f)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        PagerBar(
            data = data,
            pageIndex = pageIndex,
            canAddRow = data.editable,
            onAddRow = onAddRow,
            onPrevPage = onPrevPage,
            onNextPage = onNextPage
        )
    }
}

@Composable
private fun PagerBar(
    data: DbTableData,
    pageIndex: Int,
    canAddRow: Boolean,
    onAddRow: () -> Unit,
    onPrevPage: () -> Unit,
    onNextPage: () -> Unit
) {
    val totalPages = if (data.total <= 0) {
        1
    } else {
        ((data.total + DB_PAGE_SIZE - 1) / DB_PAGE_SIZE).toInt()
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = stringResource(
                R.string.db_page_info,
                pageIndex + 1,
                totalPages,
                data.total
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(start = 8.dp)
        )
        IconButton(onClick = onAddRow, enabled = canAddRow) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = stringResource(R.string.db_add_row)
            )
        }
        IconButton(onClick = onPrevPage, enabled = pageIndex > 0) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.db_prev_page)
            )
        }
        IconButton(
            onClick = onNextPage,
            enabled = (pageIndex + 1) * DB_PAGE_SIZE < data.total
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.db_next_page)
            )
        }
    }
}

/**
 * 表格外框: 圆角 + 1dp 描边, 内部内容统一裁剪到圆角范围。
 * 数据页与 SQL 结果页共用, 保证两处表格观感一致。
 */
@Composable
private fun DbTableFrame(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .clip(DB_TABLE_SHAPE)
            .background(MaterialTheme.colorScheme.surface)
            .border(
                width = DB_TABLE_BORDER_WIDTH,
                color = MaterialTheme.colorScheme.outlineVariant,
                shape = DB_TABLE_SHAPE
            )
    ) {
        content()
    }
}

/** 单元格之间的竖向表格线 */
@Composable
private fun TableCellDivider() {
    VerticalDivider(
        thickness = DB_TABLE_BORDER_WIDTH,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
    )
}

@Composable
private fun GridHeaderCell(text: String, width: androidx.compose.ui.unit.Dp) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun GridBodyCell(
    width: androidx.compose.ui.unit.Dp,
    clickable: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .width(width)
            .fillMaxHeight()
            .clickable(enabled = clickable, onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        content()
    }
}

@Composable
private fun DbCellContent(cell: DbCell) {
    val isNull = cell.type == Cursor.FIELD_TYPE_NULL
    Text(
        text = cell.display,
        fontFamily = FontFamily.Monospace,
        fontSize = 12.sp,
        fontStyle = if (isNull) FontStyle.Italic else FontStyle.Normal,
        color = if (isNull) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

// =============================================================================
//  结构页
// =============================================================================

@Composable
private fun DatabaseStructureTab(
    table: DbTable?,
    columns: List<DbColumn>,
    createSql: String?
) {
    if (table == null) {
        EmptyPane(stringResource(R.string.db_no_tables))
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text(
            text = stringResource(R.string.db_structure_columns, columns.size),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))
        if (columns.isEmpty()) {
            Text(
                text = stringResource(R.string.db_structure_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        columns.forEach { column ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = column.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = column.type.ifBlank { "ANY" },
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (column.primaryKey > 0) {
                            ColumnBadge(
                                text = stringResource(R.string.db_structure_pk),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (column.notNull) {
                            ColumnBadge(
                                text = stringResource(R.string.db_structure_not_null),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        column.defaultValue?.let { value ->
                            ColumnBadge(
                                text = stringResource(R.string.db_structure_default, value),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = stringResource(R.string.db_structure_create_sql),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(8.dp))
        SelectionContainer {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = createSql ?: "-",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .padding(12.dp)
                        .horizontalScroll(rememberScrollState())
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ColumnBadge(text: String, color: Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

// =============================================================================
//  SQL 页
// =============================================================================

@Composable
private fun DatabaseSqlTab(
    sqlText: String,
    onSqlTextChange: (String) -> Unit,
    result: DbSqlResult?,
    error: String?,
    running: Boolean,
    onRun: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        OutlinedTextField(
            value = sqlText,
            onValueChange = onSqlTextChange,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp, max = 180.dp),
            label = { Text(stringResource(R.string.db_tab_sql)) },
            placeholder = { Text(stringResource(R.string.db_sql_hint)) },
            textStyle = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace
            ),
            maxLines = 8
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.db_sql_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Button(
                onClick = onRun,
                enabled = !running && sqlText.isNotBlank()
            ) {
                if (running) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(stringResource(R.string.db_sql_run))
                }
            }
        }
        if (error != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = stringResource(R.string.db_sql_failed, error),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        result?.let { value ->
            Spacer(Modifier.height(8.dp))
            when (value) {
                is DbSqlResult.Affected -> Text(
                    text = if (value.count > 0) {
                        stringResource(R.string.db_sql_affected, value.count)
                    } else {
                        stringResource(R.string.db_sql_no_result)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                is DbSqlResult.Rows -> {
                    Text(
                        text = buildString {
                            append(stringResource(R.string.db_sql_result))
                            append(" · ")
                            append(value.rows.size)
                            if (value.truncated) {
                                append(" · ")
                                append(
                                    stringResource(
                                        R.string.db_sql_truncated,
                                        DatabaseSession.MAX_SQL_RESULT_ROWS
                                    )
                                )
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    DbResultGrid(
                        columns = value.columns,
                        rows = value.rows,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun DbResultGrid(
    columns: List<String>,
    rows: List<List<DbCell>>,
    modifier: Modifier = Modifier
) {
    val horizontal = rememberScrollState()
    val vertical = rememberScrollState()
    DbTableFrame(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(vertical)
        ) {
            Column(modifier = Modifier.horizontalScroll(horizontal)) {
                Row(
                    modifier = Modifier
                        .height(DB_ROW_HEIGHT)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    columns.forEachIndexed { index, name ->
                        GridHeaderCell(text = name, width = DB_CELL_WIDTH)
                        if (index != columns.lastIndex) TableCellDivider()
                    }
                }
                HorizontalDivider(
                    thickness = DB_TABLE_BORDER_WIDTH,
                    color = MaterialTheme.colorScheme.outlineVariant
                )
                rows.forEachIndexed { rowIndex, row ->
                    Row(modifier = Modifier.height(DB_ROW_HEIGHT)) {
                        columns.indices.forEach { index ->
                            GridBodyCell(
                                width = DB_CELL_WIDTH,
                                clickable = false,
                                onClick = {}
                            ) {
                                row.getOrNull(index)?.let { DbCellContent(it) }
                            }
                            if (index != columns.lastIndex) TableCellDivider()
                        }
                    }
                    if (rowIndex != rows.lastIndex) {
                        HorizontalDivider(
                            thickness = DB_TABLE_BORDER_WIDTH,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        )
                    }
                }
            }
        }
    }
}

// =============================================================================
//  单元格编辑
// =============================================================================

@Composable
private fun CellEditDialog(
    target: CellEditTarget,
    editable: Boolean,
    error: String?,
    onConfirm: (text: String, isNull: Boolean) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val initialText = remember(target) {
        when (target.cell.type) {
            Cursor.FIELD_TYPE_NULL -> ""
            Cursor.FIELD_TYPE_BLOB -> target.cell.blob?.let(::bytesToHex).orEmpty()
            else -> target.cell.text.orEmpty()
        }
    }
    var text by remember(target) { mutableStateOf(initialText) }
    // 大 BLOB 没有载入原值, 未输入任何内容时禁止保存, 防止把原内容意外覆盖成空
    var textTouched by remember(target) { mutableStateOf(false) }
    var isNull by remember(target) {
        mutableStateOf(target.cell.type == Cursor.FIELD_TYPE_NULL)
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val blobTooLarge = target.cell.type == Cursor.FIELD_TYPE_BLOB &&
        target.cell.blob == null && target.cell.blobSize > DatabaseSession.MAX_INLINE_BLOB_BYTES
    val typeLabel = target.column?.type?.takeIf { it.isNotBlank() }
    val canConfirm = !blobTooLarge || isNull || textTouched

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.db_cell_edit_title, target.columnName)) },
        text = {
            Column {
                if (typeLabel != null) {
                    Text(
                        text = stringResource(R.string.db_cell_type, typeLabel),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }
                if (editable) {
                    OutlinedTextField(
                        value = if (isNull) "" else text,
                        onValueChange = {
                            text = it
                            textTouched = true
                        },
                        enabled = !isNull,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp, max = 200.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace
                        ),
                        placeholder = {
                            Text(
                                when {
                                    target.cell.type == Cursor.FIELD_TYPE_BLOB ||
                                        typeLabel?.contains("BLOB", true) == true ->
                                        stringResource(R.string.db_cell_blob_hint)
                                    else -> ""
                                }
                            )
                        }
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { isNull = !isNull }
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = isNull, onCheckedChange = { isNull = it })
                        Text(
                            text = stringResource(R.string.db_cell_set_null),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    if (blobTooLarge) {
                        Text(
                            text = stringResource(R.string.db_cell_blob_too_large),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (error != null) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    if (target.row.key != null) {
                        TextButton(
                            onClick = { showDeleteConfirm = true },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.db_delete_row))
                        }
                    }
                } else {
                    SelectionContainer {
                        Text(
                            text = if (target.cell.type == Cursor.FIELD_TYPE_NULL) {
                                stringResource(R.string.db_cell_null)
                            } else {
                                target.cell.text ?: target.cell.display
                            },
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (editable) {
                TextButton(
                    onClick = { onConfirm(text, isNull) },
                    enabled = canConfirm
                ) {
                    Text(stringResource(R.string.ok))
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.close))
                }
            }
        },
        dismissButton = if (editable) {
            {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        } else {
            null
        }
    )

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(stringResource(R.string.db_delete_row)) },
            text = { Text(stringResource(R.string.db_delete_row_confirm)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    }
                ) {
                    Text(
                        text = stringResource(R.string.ok),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun EmptyPane(message: String) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

// =============================================================================
//  值解析
// =============================================================================

/**
 * 把编辑框文本转换成要绑定的 SQLite 值。
 *
 * 优先按列的声明类型解析 (INTEGER / REAL / BLOB), 声明类型缺失时沿用原值类型,
 * 其余情况按文本写入, 交给 SQLite 做类型亲和转换。
 */
private fun parseDbInput(text: String, target: CellEditTarget): Any? {
    val declared = target.column?.type.orEmpty().uppercase()
    val type = when {
        declared.contains("INT") -> Cursor.FIELD_TYPE_INTEGER
        declared.contains("REAL") || declared.contains("FLOA") ||
            declared.contains("DOUB") -> Cursor.FIELD_TYPE_FLOAT
        declared.contains("BLOB") -> Cursor.FIELD_TYPE_BLOB
        declared.isNotBlank() -> Cursor.FIELD_TYPE_STRING
        else -> target.cell.type
    }
    return when (type) {
        Cursor.FIELD_TYPE_INTEGER -> text.trim().toLongOrNull()
            ?: throw IllegalArgumentException("请输入有效的整数")

        Cursor.FIELD_TYPE_FLOAT -> text.trim().toDoubleOrNull()
            ?: throw IllegalArgumentException("请输入有效的数字")

        Cursor.FIELD_TYPE_BLOB -> hexToBytes(text)
            ?: throw IllegalArgumentException("请输入合法的十六进制内容 (长度为偶数)")

        else -> text
    }
}

private fun hexToBytes(raw: String): ByteArray? {
    val cleaned = raw.trim()
        .removePrefix("0x")
        .removePrefix("0X")
        .replace(Regex("\\s"), "")
    if (cleaned.isEmpty()) return ByteArray(0)
    if (cleaned.length % 2 != 0) return null
    if (cleaned.any { it !in "0123456789abcdefABCDEF" }) return null
    return ByteArray(cleaned.length / 2) { index ->
        cleaned.substring(index * 2, index * 2 + 2).toInt(16).toByte()
    }
}

private fun bytesToHex(bytes: ByteArray): String {
    val builder = StringBuilder(bytes.size * 2)
    bytes.forEach { byte ->
        val value = byte.toInt() and 0xFF
        builder.append(HEX_DIGITS[value ushr 4])
        builder.append(HEX_DIGITS[value and 0x0F])
    }
    return builder.toString()
}

private const val HEX_DIGITS = "0123456789ABCDEF"
