package com.linkpilot.app.model

import kotlinx.serialization.Serializable

@Serializable
enum class BackendMode {
    AUTO,
    ROOT,
    SHIZUKU
}

@Serializable
enum class DomainState {
    VERIFIED,
    APPROVED,
    DENIED,
    NONE,
    FAILED_CODE,
    UNKNOWN
}

@Serializable
data class DomainEntry(
    val domain: String,
    val state: DomainState,
    val rawState: String,
    val userSelected: Boolean = false,
    val userDisabled: Boolean = false
)

@Serializable
data class AppLinkRecord(
    val packageName: String,
    val domainVerificationId: String = "",
    val linkHandlingAllowed: Boolean = true,
    val domains: List<DomainEntry> = emptyList()
) {
    fun isDomainEffective(entry: DomainEntry): Boolean {
        if (!linkHandlingAllowed) return false
        return entry.state == DomainState.VERIFIED ||
            entry.state == DomainState.APPROVED ||
            entry.userSelected
    }
}

@Serializable
enum class RouteAction {
    OPEN_IN_BROWSER,
    OPEN_IN_APP,
    BLOCK
}

@Serializable
data class RouteRule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val priority: Int = 100,
    val sourcePackages: List<String> = emptyList(),
    val hostPattern: String = "",
    val urlRegex: String = "",
    val expandShortLink: Boolean = false,
    val cleanTrackingParams: Boolean = true,
    val action: RouteAction = RouteAction.OPEN_IN_APP,
    val targetPackage: String = "",
    val targetActivity: String = "",
    val rewriteUrlTemplate: String = "",
    val forceRootLaunch: Boolean = false,
    val sendAsShareText: Boolean = false
)

@Serializable
data class LinkPilotConfig(
    val enabled: Boolean = true,
    val fallbackBrowserPackage: String = "",
    val globalCleanTracking: Boolean = true,
    val globalExpandShortLinks: Boolean = true,
    val extraTrackingParams: List<String> = emptyList(),
    val rules: List<RouteRule> = emptyList()
)

@Serializable
data class AppLinkBackupEntry(
    val packageName: String,
    val linkHandlingAllowed: Boolean,
    val enabledDomains: List<String>,
    val disabledDomains: List<String>
)

@Serializable
data class CachedScanSnapshot(
    val scannedAtEpochMs: Long,
    val backendUsed: String,
    val records: List<AppLinkRecord>
)

@Serializable
data class AppBackupPayload(
    val version: Int = 1,
    val exportedAtEpochMs: Long,
    val config: LinkPilotConfig,
    val appLinks: List<AppLinkBackupEntry> = emptyList()
)

@Serializable
data class WebHostEntry(
    val scheme: String,
    val host: String,
    val pathHint: String = "",
    val activityName: String = ""
)

@Serializable
data class SchemeEntry(
    val scheme: String,
    val host: String = "",
    val pathHint: String = "",
    val activityName: String = ""
)

@Serializable
data class ActivityEntry(
    val className: String,
    val exported: Boolean = false,
    val label: String = ""
)

@Serializable
data class AppProbeResult(
    val packageName: String,
    val webHosts: List<WebHostEntry> = emptyList(),
    val customSchemes: List<SchemeEntry> = emptyList(),
    val supportsSendText: Boolean = false,
    val sendActivities: List<String> = emptyList(),
    val activities: List<ActivityEntry> = emptyList(),
    val usedPrivilegedDumpsys: Boolean = false
)

data class RuleMatchResult(
    val rule: RouteRule,
    val rewrittenUrl: String,
    val effectiveAction: RouteAction,
    val targetPackage: String,
    val targetActivity: String
)

data class PipelinePreview(
    val originalUrl: String,
    val expandedUrl: String,
    val didExpand: Boolean,
    val cleanedUrl: String,
    val strippedParams: List<String>,
    val matchedRule: RuleMatchResult?,
    val finalUrl: String,
    val finalActionLabel: String,
    val finalTargetPackage: String,
    val finalTargetActivity: String,
    val notes: List<String> = emptyList()
)
