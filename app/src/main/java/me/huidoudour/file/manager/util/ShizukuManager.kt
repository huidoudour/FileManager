package me.huidoudour.file.manager.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.net.Uri
import android.os.IBinder
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import me.huidoudour.file.manager.BuildConfig
import me.huidoudour.file.manager.shizuku.IShizukuFileService
import me.huidoudour.file.manager.shizuku.ShizukuFileService
import rikka.shizuku.Shizuku

/** Shizuku 当前可用状态 */
enum class ShizukuState {
    /** 未安装 Shizuku */
    UNAVAILABLE,
    /** 已安装但服务未启动 */
    NOT_RUNNING,
    /** 服务已启动, 本应用尚未获得授权 */
    NO_PERMISSION,
    /** 已授权, 可以使用 */
    READY,
    /** Shizuku 版本过旧 (低于 11) */
    UNSUPPORTED
}

/** Shizuku 不可用时抛出的异常, 消息可直接展示给用户 */
class ShizukuUnavailableException(message: String) : Exception(message)

/**
 * Shizuku 接入管理器
 *
 * - 维护 Shizuku 授权状态 (binder 存活 / 权限)
 * - 绑定并持有以 shell 身份运行的 [ShizukuFileService]
 * - 向 UI 暴露 [state] 与 [serviceReady], 供设置页与目录加载判断
 *
 * 使用前需在 Application 中调用 [init]。
 */
object ShizukuManager {

    private const val TAG = "ShizukuManager"

    /** 授权请求码 */
    const val REQUEST_PERMISSION_CODE = 4101

    /** Shizuku 管理器包名 */
    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

    /** 未安装时引导前往的下载页 */
    private const val SHIZUKU_DOWNLOAD_URL = "https://shizuku.rikka.app/download/"

    /** 连接用户服务的最长等待时间 */
    private const val SERVICE_TIMEOUT_MS = 15_000L

    private lateinit var appContext: Context

    private val _state = MutableStateFlow(ShizukuState.UNAVAILABLE)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private val _serviceReady = MutableStateFlow(false)
    val serviceReady: StateFlow<Boolean> = _serviceReady.asStateFlow()

    /** 授权请求结果 (true=已授权), 用于 UI 在用户拒绝时给出反馈 */
    private val _permissionResult = MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
    val permissionResult: SharedFlow<Boolean> = _permissionResult.asSharedFlow()

    @Volatile
    private var service: IShizukuFileService? = null

    @Volatile
    private var bindRequested = false

    /** 申请授权的返回结果监听 (需保持强引用, 不能只注册 lambda) */
    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == REQUEST_PERMISSION_CODE) {
                val granted = grantResult == PackageManager.PERMISSION_GRANTED
                Log.i(TAG, "permission result: $granted")
                _permissionResult.tryEmit(granted)
                updateState()
            }
        }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        Log.i(TAG, "Shizuku binder received")
        updateState()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        Log.i(TAG, "Shizuku binder dead")
        service = null
        bindRequested = false
        _serviceReady.value = false
        updateState()
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            service = binder?.let { IShizukuFileService.Stub.asInterface(it) }
            _serviceReady.value = service != null
            Log.i(TAG, "user service connected: ${service != null}")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            Log.i(TAG, "user service disconnected")
            service = null
            bindRequested = false
            _serviceReady.value = false
        }
    }

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(appContext.packageName, ShizukuFileService::class.java.name)
        )
            .daemon(false)
            .processNameSuffix("shizuku")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
            // tag 需固定: 否则 R8 重命名类名后 Shizuku 会把它当成另一个服务
            .tag("FileManagerShizukuFileService")
    }

    /** 在 Application 启动时调用一次 */
    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }.onFailure { Log.w(TAG, "register Shizuku listener failed", it) }
        updateState()
    }

    /** 重新计算状态; 已授权时确保用户服务已绑定 */
    fun updateState() {
        val newState = computeState()
        _state.value = newState
        if (newState == ShizukuState.READY) {
            bindService()
        }
    }

    private fun computeState(): ShizukuState {
        return try {
            val binderAlive = Shizuku.pingBinder()
            when {
                // Sui (root 方案) 没有独立管理器应用, 只要 binder 存活即可继续判断
                binderAlive && Shizuku.isPreV11() -> ShizukuState.UNSUPPORTED
                binderAlive && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED ->
                    ShizukuState.READY
                binderAlive -> ShizukuState.NO_PERMISSION
                isShizukuInstalled() -> ShizukuState.NOT_RUNNING
                else -> ShizukuState.UNAVAILABLE
            }
        } catch (e: Throwable) {
            Log.w(TAG, "compute Shizuku state failed", e)
            if (isShizukuInstalled()) ShizukuState.NOT_RUNNING else ShizukuState.UNAVAILABLE
        }
    }

    /** Shizuku 管理器是否已安装 (受 Android 11 包可见性限制, 需在 Manifest 中声明 queries) */
    fun isShizukuInstalled(): Boolean {
        if (!::appContext.isInitialized) return false
        return try {
            appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    /**
     * 申请 Shizuku 授权。
     * 返回 true 表示已发起授权流程 (包括打开 Shizuku 管理器让用户手动授权)。
     */
    fun requestPermission(): Boolean {
        if (_state.value != ShizukuState.NO_PERMISSION) return false
        return runCatching {
            // 用户曾选择"拒绝且不再询问"时系统不会再弹窗, 引导到 Shizuku 管理器手动授权
            if (Shizuku.shouldShowRequestPermissionRationale()) {
                openShizukuApp()
            } else {
                Shizuku.requestPermission(REQUEST_PERMISSION_CODE)
            }
            true
        }.onFailure { Log.w(TAG, "request Shizuku permission failed", it) }
            .getOrDefault(false)
    }

    /** 打开 Shizuku 管理器 (未安装时打开下载页) */
    fun openShizukuApp() {
        if (!::appContext.isInitialized) return
        val launchIntent = appContext.packageManager
            .getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        val intent = launchIntent ?: Intent(
            Intent.ACTION_VIEW,
            Uri.parse(SHIZUKU_DOWNLOAD_URL)
        )
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { appContext.startActivity(intent) }
            .onFailure { Log.w(TAG, "open Shizuku failed", it) }
    }

    @Synchronized
    private fun bindService() {
        if (!::appContext.isInitialized || bindRequested) return
        if (_state.value != ShizukuState.READY) return
        bindRequested = true
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.onFailure {
            bindRequested = false
            Log.w(TAG, "bind Shizuku user service failed", it)
        }
    }

    /** 获取已连接的服务; 未连接时挂起等待, 超时或未授权抛出 [ShizukuUnavailableException] */
    suspend fun awaitService(): IShizukuFileService = withContext(Dispatchers.IO) {
        if (_state.value != ShizukuState.READY) {
            throw ShizukuUnavailableException("Shizuku 未授权或未运行")
        }
        service?.let { return@withContext it }
        bindService()
        try {
            withTimeout(SERVICE_TIMEOUT_MS) { _serviceReady.first { it } }
        } catch (_: TimeoutCancellationException) {
            // 允许下次调用重新绑定 (例如服务首次启动失败)
            bindRequested = false
            service = null
            throw ShizukuUnavailableException("连接 Shizuku 服务超时")
        }
        service ?: throw ShizukuUnavailableException("Shizuku 服务不可用")
    }
}
