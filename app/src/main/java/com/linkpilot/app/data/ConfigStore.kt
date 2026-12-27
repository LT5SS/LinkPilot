package com.linkpilot.app.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import com.linkpilot.app.core.PresetRules
import com.linkpilot.app.diag.AppLogger
import com.linkpilot.app.model.BackendMode
import com.linkpilot.app.model.LinkPilotConfig
import com.linkpilot.app.privilege.RootExecutor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ConfigStore(private val context: Context) {

    companion object {
        // NEVER open PREFS_NAME with MODE_PRIVATE — Android caches SharedPreferences by filename
        // and would permanently keep mMode = MODE_PRIVATE (0660), blocking XSharedPreferences!
        const val PREFS_NAME = "linkpilot_xposed_prefs"
        const val PRIVATE_PREFS_NAME = "linkpilot_private_prefs"
        const val KEY_CONFIG_JSON = "config_json"
        const val KEY_BACKEND_MODE = "backend_mode"
        const val KEY_BROWSER_ALIAS_ENABLED = "browser_alias_enabled"
        const val KEY_SHARE_ALIAS_ENABLED = "share_alias_enabled"
        const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        const val SYSTEM_CONFIG_PATH = "/data/system/linkpilot_config.json"

        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            prettyPrint = true
        }
    }

    val isWorldReadable: Boolean
    private val worldPrefs: SharedPreferences?
    private val privatePrefs: SharedPreferences
    private val syncScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        var wp: SharedPreferences? = null
        var readable = false
        try {
            @Suppress("DEPRECATION")
            @SuppressLint("WorldReadableFiles")
            val opened = context.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE)
            wp = opened
            readable = true
        } catch (_: SecurityException) {
            wp = null
            readable = false
        }
        worldPrefs = wp
        isWorldReadable = readable
        privatePrefs = context.getSharedPreferences(PRIVATE_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<LinkPilotConfig> = _config.asStateFlow()

    private val _backendMode = MutableStateFlow(loadBackendMode())
    val backendMode: StateFlow<BackendMode> = _backendMode.asStateFlow()

    private val _onboardingCompleted = MutableStateFlow(
        privatePrefs.getBoolean(KEY_ONBOARDING_COMPLETED, false) ||
            (worldPrefs?.getBoolean(KEY_ONBOARDING_COMPLETED, false) == true)
    )
    val onboardingCompleted: StateFlow<Boolean> = _onboardingCompleted.asStateFlow()

    private fun loadConfig(): LinkPilotConfig {
        val wp = worldPrefs
        val worldRaw = wp?.getString(KEY_CONFIG_JSON, null)
        if (!worldRaw.isNullOrBlank()) {
            val decoded = runCatching { json.decodeFromString<LinkPilotConfig>(worldRaw) }.getOrNull()
            if (decoded != null) {
                privatePrefs.edit().putString(KEY_CONFIG_JSON, worldRaw).apply()
                // Force rewrite with MODE_WORLD_READABLE (0664) in case an older build wrote 0660
                wp.edit().putString(KEY_CONFIG_JSON, worldRaw).commit()
                return decoded
            }
        }

        val privateRaw = privatePrefs.getString(KEY_CONFIG_JSON, null)
        if (!privateRaw.isNullOrBlank()) {
            val decoded = runCatching { json.decodeFromString<LinkPilotConfig>(privateRaw) }.getOrNull()
            if (decoded != null) {
                wp?.edit()?.putString(KEY_CONFIG_JSON, privateRaw)?.commit()
                return decoded
            }
        }

        val defaultConfig = LinkPilotConfig(rules = PresetRules.defaults())
        writeConfigToPrefs(defaultConfig)
        return defaultConfig
    }

    private fun writeConfigToPrefs(config: LinkPilotConfig) {
        val encoded = json.encodeToString(config)
        privatePrefs.edit().putString(KEY_CONFIG_JSON, encoded).commit()
        worldPrefs?.edit()?.putString(KEY_CONFIG_JSON, encoded)?.commit()
        syncToSystemServerAsync(encoded)
    }

    fun syncToSystemServerAsync(encodedJson: String? = null) {
        val payload = encodedJson ?: json.encodeToString(_config.value)
        syncScope.launch {
            runCatching {
                val b64 = Base64.encodeToString(payload.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
                val tmp = "$SYSTEM_CONFIG_PATH.tmp"
                val cmd = "printf '%s' '$b64' | base64 -d > $tmp && chown 1000:1000 $tmp && chmod 644 $tmp && mv $tmp $SYSTEM_CONFIG_PATH"
                val res = RootExecutor.exec(cmd, timeoutSeconds = 8)
                if (res.isSuccess) {
                    AppLogger.i("Config", "Synced config mirror to $SYSTEM_CONFIG_PATH (${payload.length} bytes)")
                } else {
                    AppLogger.w("Config", "Mirror sync skipped/failed (exit=${res.exitCode}): ${res.stderr.take(120)}")
                }
            }.onFailure { err ->
                AppLogger.w("Config", "Mirror sync error: ${err.message}")
            }
        }
    }

    fun saveConfig(config: LinkPilotConfig) {
        writeConfigToPrefs(config)
        _config.value = config
    }

    fun reloadFromDisk(): LinkPilotConfig {
        val loaded = loadConfig()
        _config.value = loaded
        return loaded
    }

    private fun loadBackendMode(): BackendMode {
        val raw = worldPrefs?.getString(KEY_BACKEND_MODE, null)
            ?: privatePrefs.getString(KEY_BACKEND_MODE, BackendMode.AUTO.name)
        return runCatching { BackendMode.valueOf(raw ?: BackendMode.AUTO.name) }
            .getOrDefault(BackendMode.AUTO)
    }

    fun saveBackendMode(mode: BackendMode) {
        privatePrefs.edit().putString(KEY_BACKEND_MODE, mode.name).apply()
        worldPrefs?.edit()?.putString(KEY_BACKEND_MODE, mode.name)?.commit()
        _backendMode.value = mode
    }

    fun setOnboardingCompleted(completed: Boolean) {
        privatePrefs.edit().putBoolean(KEY_ONBOARDING_COMPLETED, completed).apply()
        _onboardingCompleted.value = completed
    }

    fun getConfigSnapshot(): LinkPilotConfig = _config.value
}
