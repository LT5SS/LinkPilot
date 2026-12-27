package com.linkpilot.app.privilege

data class ShellResult(
    val exitCode: Int,
    val stdout: String,
    val stderr: String,
    val backendUsed: String = ""
) {
    val isSuccess: Boolean get() = exitCode == 0
}

fun shellQuote(value: String): String {
    return "'" + value.replace("'", "'\"'\"'") + "'"
}
