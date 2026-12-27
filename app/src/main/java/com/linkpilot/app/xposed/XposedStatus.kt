package com.linkpilot.app.xposed

import com.linkpilot.app.data.ConfigStore

object XposedStatus {
    // Hooked to return true if the app itself is included in LSPosed scope
    @JvmStatic
    fun isHooked(): Boolean = false

    fun isLspActive(configStore: ConfigStore): Boolean {
        return isHooked() || configStore.isWorldReadable
    }
}
