package com.linkpilot.app.privilege

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

object RootExecutor {

    suspend fun checkAvailable(): Boolean {
        val result = exec("id", timeoutSeconds = 5)
        return result.isSuccess && result.stdout.contains("uid=0")
    }

    suspend fun exec(command: String, timeoutSeconds: Long = 15): ShellResult =
        withContext(Dispatchers.IO) {
            try {
                val process = ProcessBuilder("su", "-c", command).start()
                val (stdout, stderr) = coroutineScope {
                    val outDeferred = async { process.inputStream.bufferedReader().use { it.readText() } }
                    val errDeferred = async { process.errorStream.bufferedReader().use { it.readText() } }
                    val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
                    if (!finished) {
                        process.destroyForcibly()
                        outDeferred.cancel()
                        errDeferred.cancel()
                        return@coroutineScope Pair("", "Root command timed out after ${timeoutSeconds}s")
                    }
                    Pair(outDeferred.await(), errDeferred.await())
                }
                val code = runCatching { process.exitValue() }.getOrDefault(-1)
                ShellResult(exitCode = code, stdout = stdout, stderr = stderr, backendUsed = "ROOT")
            } catch (t: Throwable) {
                ShellResult(
                    exitCode = -1,
                    stdout = "",
                    stderr = t.message ?: t.javaClass.simpleName,
                    backendUsed = "ROOT"
                )
            }
        }
}
