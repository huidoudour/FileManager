package me.huidoudour.file.manager.util

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase as FrameworkSQLiteDatabase
import android.util.Log
import java.io.Closeable
import java.io.File
import org.sqlite.database.sqlite.SQLiteDatabase as BundledSQLiteDatabase

/** SQLite 中的表或视图 */
data class DbTable(val name: String, val isView: Boolean)

/** 列定义 (来自 PRAGMA table_info) */
data class DbColumn(
    val name: String,
    val type: String,
    val notNull: Boolean,
    val defaultValue: String?,
    /** 0 表示非主键, 大于 0 表示在联合主键中的顺序 */
    val primaryKey: Int
)

/**
 * 单元格内容。
 *
 * [type] 为 [Cursor.FIELD_TYPE_*]; [text] 保存数值/文本的原始字符串,
 * BLOB 仅在不超过 [DatabaseSession.MAX_INLINE_BLOB_BYTES] 时保留字节内容,
 * 更大的二进制只记录 [blobSize], 避免一次查询把大对象全部读进内存。
 */
data class DbCell(
    val type: Int,
    val display: String,
    val text: String?,
    val blob: ByteArray?,
    val blobSize: Int = 0
)

/** 行定位: rowid 表使用 rowid; WITHOUT ROWID 表使用主键列 */
data class DbRowKey(
    val rowId: Long?,
    val primaryKeys: List<Pair<String, Any?>> = emptyList()
)

data class DbRow(val key: DbRowKey?, val cells: List<DbCell>)

data class DbTableData(
    val columns: List<String>,
    val rows: List<DbRow>,
    val total: Long,
    /** 当前表是否允许增删改 (视图、只读库、无主键的 WITHOUT ROWID 表不可编辑) */
    val editable: Boolean
)

/** SQL 控制台的执行结果 */
sealed class DbSqlResult {
    data class Rows(
        val columns: List<String>,
        val rows: List<List<DbCell>>,
        val truncated: Boolean
    ) : DbSqlResult()

    /** 非查询语句, [count] 为受影响行数 (CREATE/DROP 等通常为 0) */
    data class Affected(val count: Int) : DbSqlResult()
}

/**
 * 单个 SQLite 数据库文件的读写会话。
 *
 * - 优先使用 APK 内置的 SQLite 3.53.4 (:dependent:SQLite, libSQLite.so),
 *   加载失败时自动回退到系统 SQLite (android.database.sqlite);
 * - 普通可写文件以读写模式打开, 修改立即写入原文件;
 * - 无写权限或只读文件自动回退为只读模式, 界面据此禁用编辑入口。
 *
 * 所有方法均为阻塞调用, 调用方应在 IO 线程执行。
 */
class DatabaseSession private constructor(
    private val engine: SqliteEngine
) : Closeable {

    /** 当前连接是否为只读模式 */
    val readOnly: Boolean get() = engine.readOnly

    /** rowid 支持情况按表缓存, 避免每次翻页重复探测 */
    private val rowIdCache = HashMap<String, Boolean>()

    /** 当前数据库引擎的 SQLite 版本, 用于在界面确认实际使用的是哪个引擎 */
    val sqliteVersion: String? = runCatching {
        engine.rawQuery("SELECT sqlite_version()", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    /** 表与视图列表 (排除 sqlite_ 内部表) */
    fun listTables(): List<DbTable> =
        engine.rawQuery(
            """
            SELECT name, type FROM sqlite_master
            WHERE type IN ('table', 'view') AND name NOT LIKE 'sqlite_%'
            ORDER BY CASE type WHEN 'table' THEN 0 ELSE 1 END, name COLLATE NOCASE
            """.trimIndent(),
            null
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(DbTable(cursor.getString(0), cursor.getString(1) == "view"))
                }
            }
        }

    /** 表的列定义 (按 cid 顺序) */
    fun listColumns(table: String): List<DbColumn> =
        engine.rawQuery("PRAGMA table_info(${identifier(table)})", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        DbColumn(
                            name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
                            type = cursor.getString(cursor.getColumnIndexOrThrow("type")).orEmpty(),
                            notNull = cursor.getInt(cursor.getColumnIndexOrThrow("notnull")) != 0,
                            defaultValue = cursor.getColumnIndex("dflt_value").takeIf { it >= 0 }
                                ?.let { if (cursor.isNull(it)) null else cursor.getString(it) },
                            primaryKey = cursor.getInt(cursor.getColumnIndexOrThrow("pk"))
                        )
                    )
                }
            }
        }

    /** 建表/建视图语句 */
    fun tableSql(table: String): String? =
        engine.rawQuery(
            "SELECT sql FROM sqlite_master WHERE name = ?",
            arrayOf(table)
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }

    fun countRows(table: String): Long =
        engine.rawQuery("SELECT COUNT(*) FROM ${identifier(table)}", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getLong(0) else 0L
        }

    /**
     * 分页读取表数据。
     *
     * rowid 表额外查询 rowid 作为行定位; WITHOUT ROWID 表使用主键组合定位,
     * 视图没有稳定的行标识, 只能只读浏览。
     */
    fun loadPage(table: String, offset: Int, limit: Int): DbTableData {
        val view = isView(table)
        val hasRowId = !view && supportsRowId(table)
        val primaryKeyColumns = if (view) {
            emptyList()
        } else {
            listColumns(table).filter { it.primaryKey > 0 }
                .sortedBy { it.primaryKey }
                .map { it.name }
        }
        val editable = !readOnly && !view && (hasRowId || primaryKeyColumns.isNotEmpty())
        val total = countRows(table)
        val sql = if (hasRowId) {
            "SELECT rowid AS __rid__, * FROM ${identifier(table)} ORDER BY rowid LIMIT ? OFFSET ?"
        } else {
            "SELECT * FROM ${identifier(table)} LIMIT ? OFFSET ?"
        }
        engine.rawQuery(sql, arrayOf(limit.toString(), offset.toString())).use { cursor ->
            val firstDataColumn = if (hasRowId) 1 else 0
            val columns = cursor.columnNames.drop(firstDataColumn)
            val rows = ArrayList<DbRow>(cursor.count)
            while (cursor.moveToNext()) {
                val cells = (firstDataColumn until cursor.columnCount).map { readCell(cursor, it) }
                val key = when {
                    hasRowId -> DbRowKey(rowId = cursor.getLong(0))
                    primaryKeyColumns.isNotEmpty() -> DbRowKey(
                        rowId = null,
                        primaryKeys = primaryKeyColumns.map { name ->
                            val index = cursor.getColumnIndex(name)
                            name to if (index >= 0) readRawValue(cursor, index) else null
                        }
                    )
                    else -> null
                }
                rows += DbRow(key, cells)
            }
            return DbTableData(columns, rows, total, editable)
        }
    }

    /** 修改单元格; [value] 为 null 时写入 SQL NULL */
    fun updateCell(table: String, key: DbRowKey, column: String, value: Any?) {
        check(!readOnly) { "数据库为只读" }
        val (where, whereArgs) = whereClause(key)
        val bindArgs = arrayOfNulls<Any?>(whereArgs.size + 1)
        bindArgs[0] = value
        whereArgs.copyInto(bindArgs, destinationOffset = 1)
        engine.execSql(
            "UPDATE ${identifier(table)} SET ${identifier(column)} = ? WHERE $where",
            bindArgs
        )
    }

    fun deleteRow(table: String, key: DbRowKey) {
        check(!readOnly) { "数据库为只读" }
        val (where, whereArgs) = whereClause(key)
        engine.execSql("DELETE FROM ${identifier(table)} WHERE $where", whereArgs)
    }

    /** 插入一行全部使用列默认值的记录, 返回新 rowid (无 rowid 的表返回 -1) */
    fun insertRow(table: String): Long {
        check(!readOnly) { "数据库为只读" }
        return engine.insert("INSERT INTO ${identifier(table)} DEFAULT VALUES")
    }

    /**
     * 执行 SQL 控制台输入。
     *
     * SELECT/PRAGMA/EXPLAIN/WITH/VALUES 按查询处理并返回结果集,
     * 其余语句通过 compileStatement 执行并返回受影响行数。
     * 只支持单条语句。
     */
    fun runSql(sql: String): DbSqlResult {
        val statement = sql.trim().trimEnd(';').trim()
        require(statement.isNotEmpty()) { "SQL 为空" }
        return if (firstKeyword(statement) in QUERY_KEYWORDS) {
            engine.rawQuery(statement, null).use { cursor ->
                val columns = cursor.columnNames.toList()
                val rows = ArrayList<List<DbCell>>()
                var truncated = false
                while (cursor.moveToNext()) {
                    if (rows.size >= MAX_SQL_RESULT_ROWS) {
                        truncated = true
                        break
                    }
                    rows += (0 until cursor.columnCount).map { readCell(cursor, it) }
                }
                DbSqlResult.Rows(columns, rows, truncated)
            }
        } else {
            DbSqlResult.Affected(engine.updateDelete(statement))
        }
    }

    /** 把 WAL 中的改动合并进主文件, 便于把本地副本整体写回 */
    fun checkpoint() {
        runCatching {
            engine.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
        }
    }

    override fun close() {
        engine.close()
    }

    // ---------------------------------------------------------------------
    //  内部辅助
    // ---------------------------------------------------------------------

    private fun isView(table: String): Boolean =
        engine.rawQuery(
            "SELECT type FROM sqlite_master WHERE name = ?",
            arrayOf(table)
        ).use { cursor -> cursor.moveToFirst() && cursor.getString(0) == "view" }

    /** 探测表是否支持 rowid 伪列; WITHOUT ROWID 表会在这里抛错 */
    private fun supportsRowId(table: String): Boolean = rowIdCache.getOrPut(table) {
        try {
            engine.rawQuery("SELECT rowid FROM ${identifier(table)} LIMIT 1", null).use {
                it.moveToFirst()
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun whereClause(key: DbRowKey): Pair<String, Array<Any?>> {
        key.rowId?.let { return "rowid = ?" to arrayOf<Any?>(it) }
        if (key.primaryKeys.isEmpty()) {
            throw IllegalArgumentException("无法定位该行 (表没有主键)")
        }
        val where = key.primaryKeys.joinToString(" AND ") { (name, _) ->
            "${identifier(name)} IS ?"
        }
        return where to key.primaryKeys.map { it.second }.toTypedArray()
    }

    private fun readCell(cursor: Cursor, index: Int): DbCell = when (cursor.getType(index)) {
        Cursor.FIELD_TYPE_NULL -> DbCell(Cursor.FIELD_TYPE_NULL, "NULL", null, null)
        Cursor.FIELD_TYPE_INTEGER -> {
            val value = cursor.getLong(index).toString()
            DbCell(Cursor.FIELD_TYPE_INTEGER, value, value, null)
        }
        Cursor.FIELD_TYPE_FLOAT -> {
            val value = cursor.getDouble(index).toString()
            DbCell(Cursor.FIELD_TYPE_FLOAT, value, value, null)
        }
        Cursor.FIELD_TYPE_BLOB -> {
            val bytes = cursor.getBlob(index)
            val size = bytes?.size ?: 0
            val kept = if (size <= MAX_INLINE_BLOB_BYTES) bytes else null
            DbCell(Cursor.FIELD_TYPE_BLOB, "BLOB ($size B)", null, kept, size)
        }
        else -> {
            val value = cursor.getString(index).orEmpty()
            DbCell(Cursor.FIELD_TYPE_STRING, value, value, null)
        }
    }

    private fun readRawValue(cursor: Cursor, index: Int): Any? = when (cursor.getType(index)) {
        Cursor.FIELD_TYPE_NULL -> null
        Cursor.FIELD_TYPE_INTEGER -> cursor.getLong(index)
        Cursor.FIELD_TYPE_FLOAT -> cursor.getDouble(index)
        Cursor.FIELD_TYPE_BLOB -> cursor.getBlob(index)
        else -> cursor.getString(index)
    }

    /** 跳过空白与注释后取首个关键字, 用于区分查询语句与写语句 */
    private fun firstKeyword(sql: String): String {
        var index = 0
        while (index < sql.length) {
            when {
                sql[index].isWhitespace() -> index++
                sql.startsWith("--", index) -> {
                    val end = sql.indexOf('\n', index)
                    index = if (end < 0) sql.length else end + 1
                }
                sql.startsWith("/*", index) -> {
                    val end = sql.indexOf("*/", index + 2)
                    index = if (end < 0) sql.length else end + 2
                }
                else -> {
                    val start = index
                    while (index < sql.length && sql[index].isLetter()) index++
                    return sql.substring(start, index).uppercase()
                }
            }
        }
        return ""
    }

    /** SQL 标识符加双引号, 内部双引号翻倍转义 */
    private fun identifier(name: String): String = "\"${name.replace("\"", "\"\"")}\""

    companion object {
        /** 单元格内联保留的最大 BLOB 字节数, 超出部分只显示大小 */
        const val MAX_INLINE_BLOB_BYTES = 8 * 1024

        /** SQL 控制台最多返回的结果行数 */
        const val MAX_SQL_RESULT_ROWS = 200

        private val QUERY_KEYWORDS = setOf("SELECT", "PRAGMA", "EXPLAIN", "WITH", "VALUES")

        /** 打开数据库文件: 内置 SQLite 优先, 失败后回退系统 SQLite */
        fun open(file: File): DatabaseSession {
            require(file.isFile) { "文件不存在: ${file.name}" }
            return DatabaseSession(SqliteEngineFactory.open(file))
        }
    }
}

// =============================================================================
//  数据库引擎适配
//  - 优先: APK 内置 SQLite 3.53.4 (org.sqlite.database.*, libSQLite.so)
//  - 回退: 系统 SQLite (android.database.sqlite)
//  两套实现公开 API 一致, 这里只抽象本功能实际用到的几个方法。
// =============================================================================

/** 本功能使用到的 SQLite 能力抽象, 便于在内置库与系统库之间切换 */
private interface SqliteEngine {
    val readOnly: Boolean

    fun rawQuery(sql: String, selectionArgs: Array<String>?): Cursor
    fun execSql(sql: String, bindArgs: Array<out Any?>)
    fun insert(sql: String): Long
    fun updateDelete(sql: String): Int
    fun close()
}

/** APK 内置 SQLite (libSQLite.so) 引擎 */
private class BundledSqliteEngine(
    private val database: BundledSQLiteDatabase,
    override val readOnly: Boolean
) : SqliteEngine {
    override fun rawQuery(sql: String, selectionArgs: Array<String>?): Cursor =
        database.rawQuery(sql, selectionArgs)

    override fun execSql(sql: String, bindArgs: Array<out Any?>) =
        database.execSQL(sql, bindArgs)

    override fun insert(sql: String): Long =
        database.compileStatement(sql).use { it.executeInsert() }

    override fun updateDelete(sql: String): Int =
        database.compileStatement(sql).use { it.executeUpdateDelete() }

    override fun close() {
        database.close()
    }
}

/** 系统框架 SQLite 引擎 (内置库不可用时的兜底) */
private class FrameworkSqliteEngine(
    private val database: FrameworkSQLiteDatabase,
    override val readOnly: Boolean
) : SqliteEngine {
    override fun rawQuery(sql: String, selectionArgs: Array<String>?): Cursor =
        database.rawQuery(sql, selectionArgs)

    override fun execSql(sql: String, bindArgs: Array<out Any?>) =
        database.execSQL(sql, bindArgs)

    override fun insert(sql: String): Long =
        database.compileStatement(sql).use { it.executeInsert() }

    override fun updateDelete(sql: String): Int =
        database.compileStatement(sql).use { it.executeUpdateDelete() }

    override fun close() {
        database.close()
    }
}

private object SqliteEngineFactory {
    private const val TAG = "SqliteEngine"

    fun open(file: File): SqliteEngine {
        val load = runCatching { BundledSqlite.ensureLoaded() }
        if (load.isSuccess) {
            try {
                return openBundled(file)
            } catch (e: Throwable) {
                // 内置引擎打不开时再尝试系统 SQLite; 两者都失败则抛出系统侧错误
                Log.w(TAG, "内置 SQLite 打开失败, 尝试系统 SQLite", e)
            }
        } else {
            Log.w(TAG, "内置 SQLite 加载失败, 回退系统 SQLite", load.exceptionOrNull())
        }
        return openFramework(file)
    }

    private fun openBundled(file: File): SqliteEngine {
        try {
            return BundledSqliteEngine(
                BundledSQLiteDatabase.openDatabase(
                    file.absolutePath,
                    null,
                    BundledSQLiteDatabase.OPEN_READWRITE
                ),
                readOnly = false
            )
        } catch (rw: Exception) {
            try {
                return BundledSqliteEngine(
                    BundledSQLiteDatabase.openDatabase(
                        file.absolutePath,
                        null,
                        BundledSQLiteDatabase.OPEN_READONLY
                    ),
                    readOnly = true
                )
            } catch (ro: Exception) {
                ro.addSuppressed(rw)
                throw ro
            }
        }
    }

    private fun openFramework(file: File): SqliteEngine {
        try {
            return FrameworkSqliteEngine(
                FrameworkSQLiteDatabase.openDatabase(
                    file.absolutePath,
                    null,
                    FrameworkSQLiteDatabase.OPEN_READWRITE
                ),
                readOnly = false
            )
        } catch (rw: Exception) {
            try {
                return FrameworkSqliteEngine(
                    FrameworkSQLiteDatabase.openDatabase(
                        file.absolutePath,
                        null,
                        FrameworkSQLiteDatabase.OPEN_READONLY
                    ),
                    readOnly = true
                )
            } catch (ro: Exception) {
                ro.addSuppressed(rw)
                throw ro
            }
        }
    }
}
