package com.linkpilot.app.privilege

import android.content.Context
import android.os.SystemClock
import com.linkpilot.app.diag.AppLogger
import com.linkpilot.app.diag.DiagnosticFormatter
import com.linkpilot.app.model.BackendMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PrivilegeStatus(
    val rootAvailable: Boolean = false,
    val rootChecked: Boolean = false,
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val backendMode: BackendMode = BackendMode.AUTO,
    val activeBackend: String = "NONE"
) {
    val hasPrivilege: Boolean get() = activeBackend == "ROOT" || activeBackend == "SHIZUKU"
}

class PrivilegeManager(context: Context) {

    val shizukuExecutor = ShizukuExecutor(context.applicationContext)

    private val _status = MutableStateFlow(PrivilegeStatus())
    val status: StateFlow<PrivilegeStatus> = _status.asStateFlow()

    @Volatile
    private var backendMode: BackendMode = BackendMode.AUTO

    fun start() {
        shizukuExecutor.setOnStateChangedListener { recomputeStatus() }
        shizukuExecutor.register()
        recomputeStatus()
    }

    fun stop() {
        shizukuExecutor.setOnStateChangedListener(null)
        shizukuExecutor.unregister()
    }

    fun setBackendMode(mode: BackendMode) {
        backendMode = mode
        recomputeStatus()
        AppLogger.i("Privilege", "Backend mode set to $mode (active=${_status.value.activeBackend})")
    }

    suspend fun refreshAll(): PrivilegeStatus {
        val rootOk = RootExecutor.checkAvailable()
        val shizuku = shizukuExecutor.refreshState()
        val updated = buildStatus(rootOk, true, shizuku.running, shizuku.granted, backendMode)
        _status.value = updated
        AppLogger.i(
            "Privilege",
            "Refresh: active=${updated.activeBackend}, root=$rootOk, shizukuRunning=${shizuku.running}, shizukuGranted=${shizuku.granted}"
        )
        return updated
    }

    fun recomputeStatus() {
        val curr = _status.value
        val shizuku = shizukuExecutor.refreshState()
        _status.value = buildStatus(
            rootOk = curr.rootAvailable,
            rootChecked = curr.rootChecked,
            shizukuRunning = shizuku.running,
            shizukuGranted = shizuku.granted,
            mode = backendMode
        )
    }

    private fun buildStatus(
        rootOk: Boolean,
        rootChecked: Boolean,
        shizukuRunning: Boolean,
        shizukuGranted: Boolean,
        mode: BackendMode
    ): PrivilegeStatus {
        val shizukuReady = shizukuRunning && shizukuGranted
        val active = when (mode) {
            BackendMode.ROOT -> if (rootOk) "ROOT" else "NONE"
            BackendMode.SHIZUKU -> if (shizukuReady) "SHIZUKU" else "NONE"
            BackendMode.AUTO -> when {
                rootOk -> "ROOT"
                shizukuReady -> "SHIZUKU"
                else -> "NONE"
            }
        }
        return PrivilegeStatus(
            rootAvailable = rootOk,
            rootChecked = rootChecked,
            shizukuRunning = shizukuRunning,
            shizukuGranted = shizukuGranted,
            backendMode = mode,
            activeBackend = active
        )
    }

    suspend fun exec(command: String): ShellResult {
        if (!_status.value.rootChecked && backendMode != BackendMode.SHIZUKU) {
            refreshAll()
        } else {
            recomputeStatus()
        }

        val startMs = SystemClock.elapsedRealtime()
        val result = when (_status.value.activeBackend) {
            "ROOT" -> RootExecutor.exec(command)
            "SHIZUKU" -> shizukuExecutor.exec(command)
            else -> ShellResult(
                exitCode = -1,
                stdout = "",
                stderr = "没有可用的 Root 或 Shizuku 权限后端"
            )
        }
        val elapsed = SystemClock.elapsedRealtime() - startMs
        val cmdSummary = DiagnosticFormatter.truncateInline(command, 160)
        if (result.isSuccess) {
            AppLogger.i("Shell", "[${result.backendUsed}] ok (${elapsed}ms): $cmdSummary")
        } else {
            val errSummary = DiagnosticFormatter.truncateInline(result.stderr, 200)
            AppLogger.w("Shell", "[${result.backendUsed}] exit=${result.exitCode} (${elapsed}ms): $cmdSummary | err=$errSummary")
        }
        return result
    }

    suspend fun forceAmStart(
        url: String,
        targetPackage: String,
        targetActivity: String = "",
        asShareText: Boolean = false
    ): ShellResult {
        val cmd = buildString {
            append("am start --user 0 ")
            if (asShareText) {
                append("-a android.intent.action.SEND ")
                append("-t text/plain ")
                append("--es android.intent.extra.TEXT ")
                append(shellQuote(url))
                append(' ')
            } else {
                append("-a android.intent.action.VIEW ")
                append("-d ")
                append(shellQuote(url))
                append(' ')
            }
            if (targetPackage.isNotBlank() && targetActivity.isNotBlank()) {
                val component = if (targetActivity.startsWith(".")) {
                    "$targetPackage/$targetActivity"
                } else {
                    "$targetPackage/$targetActivity"
                }
                append("-n ")
                append(shellQuote(component))
                append(' ')
            } else if (targetPackage.isNotBlank()) {
                append("-p ")
                append(shellQuote(targetPackage))
                append(' ')
            }
            append("--ez com.linkpilot.HANDLED true")
        }
        val startMs = SystemClock.elapsedRealtime()
        val res = RootExecutor.exec(cmd)
        val elapsed = SystemClock.elapsedRealtime() - startMs
        if (res.isSuccess) {
            AppLogger.i("ForceStart", "ok (${elapsed}ms): $targetPackage/$targetActivity")
        } else {
            AppLogger.e("ForceStart", "exit=${res.exitCode} (${elapsed}ms): ${DiagnosticFormatter.truncateInline(res.stderr, 200)}")
        }
        return res
    }
}
