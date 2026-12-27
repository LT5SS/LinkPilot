package com.linkpilot.app.privilege

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import com.linkpilot.app.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

data class ShizukuState(
    val running: Boolean = false,
    val granted: Boolean = false,
    val version: Int = -1
)

class ShizukuExecutor(private val context: Context) {

    companion object {
        const val REQUEST_CODE = 10042
    }

    private val _state = MutableStateFlow(ShizukuState())
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private val bindMutex = Mutex()
    @Volatile
    private var shellService: IShellService? = null
    @Volatile
    private var pendingDeferred: CompletableDeferred<IShellService?>? = null
    @Volatile
    private var onStateChanged: (() -> Unit)? = null

    fun setOnStateChangedListener(listener: (() -> Unit)?) {
        onStateChanged = listener
    }

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(context.packageName, ShizukuShellService::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("shell")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val stub = if (service != null && service.pingBinder()) {
                IShellService.Stub.asInterface(service)
            } else {
                null
            }
            shellService = stub
            pendingDeferred?.complete(stub)
            pendingDeferred = null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            shellService = null
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        refreshState()
        onStateChanged?.invoke()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        shellService = null
        _state.value = ShizukuState(running = false, granted = false, version = -1)
        onStateChanged?.invoke()
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE) {
            if (grantResult != PackageManager.PERMISSION_GRANTED) {
                shellService = null
            }
            refreshState()
            onStateChanged?.invoke()
        }
    }

    fun register() {
        runCatching { Shizuku.addBinderReceivedListenerSticky(binderReceivedListener) }
        runCatching { Shizuku.addBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.addRequestPermissionResultListener(permissionResultListener) }
        refreshState()
    }

    fun unregister() {
        runCatching { Shizuku.removeBinderReceivedListener(binderReceivedListener) }
        runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.removeRequestPermissionResultListener(permissionResultListener) }
        runCatching { Shizuku.unbindUserService(userServiceArgs, serviceConnection, true) }
        shellService = null
    }

    fun refreshState(): ShizukuState {
        val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!running) {
            val s = ShizukuState(running = false, granted = false, version = -1)
            _state.value = s
            return s
        }
        val version = runCatching { Shizuku.getVersion() }.getOrDefault(-1)
        val granted = runCatching {
            if (Shizuku.isPreV11()) false
            else Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        val s = ShizukuState(running = running, granted = granted, version = version)
        _state.value = s
        return s
    }

    fun requestPermission() {
        runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(REQUEST_CODE)
            }
        }
    }

    private suspend fun getOrBindService(): IShellService? = bindMutex.withLock {
        val current = shellService
        if (current != null && runCatching { current.asBinder().pingBinder() }.getOrDefault(false)) {
            return current
        }
        val st = refreshState()
        if (!st.running || !st.granted) return null

        val deferred = CompletableDeferred<IShellService?>()
        pendingDeferred = deferred
        val bound = runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
            true
        }.getOrDefault(false)
        if (!bound) {
            pendingDeferred = null
            return null
        }
        return withTimeoutOrNull(8000) { deferred.await() }
    }

    suspend fun exec(command: String): ShellResult = withContext(Dispatchers.IO) {
        val svc = getOrBindService() ?: return@withContext ShellResult(
            exitCode = -1,
            stdout = "",
            stderr = "Shizuku 未运行或未授权",
            backendUsed = "SHIZUKU"
        )
        return@withContext try {
            val res = svc.exec(command)
            ShellResult(
                exitCode = res.getOrNull(0)?.toIntOrNull() ?: -1,
                stdout = res.getOrNull(1).orEmpty(),
                stderr = res.getOrNull(2).orEmpty(),
                backendUsed = "SHIZUKU"
            )
        } catch (t: Throwable) {
            shellService = null
            ShellResult(
                exitCode = -1,
                stdout = "",
                stderr = t.message ?: t.javaClass.simpleName,
                backendUsed = "SHIZUKU"
            )
        }
    }
}
