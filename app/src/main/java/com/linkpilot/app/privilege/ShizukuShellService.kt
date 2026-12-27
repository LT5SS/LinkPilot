package com.linkpilot.app.privilege

import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

class ShizukuShellService : IShellService.Stub() {

    override fun exec(command: String): Array<String> {
        return try {
            val process = ProcessBuilder("sh", "-c", command).start()
            val outBuilder = StringBuilder()
            val errBuilder = StringBuilder()

            val outThread = Thread {
                runCatching {
                    process.inputStream.bufferedReader().use { outBuilder.append(it.readText()) }
                }
            }
            val errThread = Thread {
                runCatching {
                    process.errorStream.bufferedReader().use { errBuilder.append(it.readText()) }
                }
            }
            outThread.start()
            errThread.start()

            val finished = process.waitFor(15, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                return arrayOf("-1", "", "Shizuku command timed out after 15s")
            }
            outThread.join(2000)
            errThread.join(2000)
            arrayOf(process.exitValue().toString(), outBuilder.toString(), errBuilder.toString())
        } catch (t: Throwable) {
            arrayOf("-1", "", t.message ?: t.javaClass.simpleName)
        }
    }

    override fun destroy() {
        exitProcess(0)
    }
}
