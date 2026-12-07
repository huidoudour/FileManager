package me.huidoudour.file.manager.util

/**
 * APK 内置 SQLite 的 native 库加载入口。
 *
 * `:dependent:SQLite` 以源码方式编译 SQLite 3.53.4 (org.sqlite.database.*),
 * 产物 `libSQLite.so` 会随 APK 打包。JNI 方法在 `JNI_OnLoad` 中按类名注册，
 * 因此首次使用 org.sqlite 的类之前必须先 `System.loadLibrary("SQLite")`。
 *
 * 加载失败时由调用方回退到系统 SQLite, 不在这里静默吞掉异常。
 */
object BundledSqlite {
    private const val LIBRARY_NAME = "SQLite"

    @Volatile
    private var loaded = false

    /** 加载内置 SQLite 库; 已加载时直接返回, 重复调用无副作用 */
    fun ensureLoaded() {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            System.loadLibrary(LIBRARY_NAME)
            loaded = true
        }
    }
}
