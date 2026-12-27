package com.linkpilot.app

import android.app.Application
import com.linkpilot.app.data.AppLinksRepository
import com.linkpilot.app.data.ConfigStore
import com.linkpilot.app.diag.AppLogger
import com.linkpilot.app.privilege.PrivilegeManager

class LinkPilotApp : Application() {

    lateinit var configStore: ConfigStore
        private set

    lateinit var privilegeManager: PrivilegeManager
        private set

    lateinit var repository: AppLinksRepository
        private set

    override fun onCreate() {
        super.onCreate()
        AppLogger.init(this)
        AppLogger.i("App", "LinkPilot v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) started")
        configStore = ConfigStore(this)
        configStore.syncToSystemServerAsync()
        privilegeManager = PrivilegeManager(this).apply {
            setBackendMode(configStore.backendMode.value)
            start()
        }
        repository = AppLinksRepository(this, privilegeManager)
    }

    override fun onTerminate() {
        super.onTerminate()
        privilegeManager.stop()
    }
}
