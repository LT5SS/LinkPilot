package com.linkpilot.app.core

import com.linkpilot.app.model.AppLinkRecord
import com.linkpilot.app.model.DomainEntry
import com.linkpilot.app.model.DomainState

object AppLinksParser {

    private val packageHeaderRegex = Regex("""^([A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+)(?:\s+([0-9a-fA-F-]{8,}))?:\s*$""")
    private val userHeaderRegex = Regex("""^User\s+(\d+):\s*$""")
    private val domainStateRegex = Regex("""^([*a-zA-Z0-9.-]+):\s+(\S+)\s*$""")
    private val numericCodeRegex = Regex("""^\d+$""")

    fun parse(rawOutput: String, targetUserId: Int = 0): List<AppLinkRecord> {
        val records = mutableListOf<AppLinkRecord>()
        val lines = rawOutput.lineSequence().toList()

        var currentPkg: String? = null
        var currentId = ""
        var currentAllowed = true
        val domainOrder = mutableListOf<String>()
        val domainRawStates = mutableMapOf<String, String>()
        val enabledDomains = mutableSetOf<String>()
        val disabledDomains = mutableSetOf<String>()

        var section = Section.NONE
        var currentUserId: Int? = null
        var selectionMode = SelectionMode.NONE

        fun flushCurrent() {
            val pkg = currentPkg ?: return
            val allDomains = LinkedHashSet<String>()
            allDomains.addAll(domainOrder)
            allDomains.addAll(enabledDomains)
            allDomains.addAll(disabledDomains)

            val entries = allDomains.map { domain ->
                val rawState = domainRawStates[domain] ?: "none"
                DomainEntry(
                    domain = domain,
                    state = mapDomainState(rawState),
                    rawState = rawState,
                    userSelected = domain in enabledDomains,
                    userDisabled = domain in disabledDomains
                )
            }.sortedBy { it.domain.lowercase() }

            records.add(
                AppLinkRecord(
                    packageName = pkg,
                    domainVerificationId = currentId,
                    linkHandlingAllowed = currentAllowed,
                    domains = entries
                )
            )
            currentPkg = null
            currentId = ""
            currentAllowed = true
            domainOrder.clear()
            domainRawStates.clear()
            enabledDomains.clear()
            disabledDomains.clear()
            section = Section.NONE
            currentUserId = null
            selectionMode = SelectionMode.NONE
        }

        for (rawLine in lines) {
            val line = rawLine.trimEnd('\r')
            if (line.isBlank()) continue

            val indent = line.indexOfFirst { !it.isWhitespace() }.let { if (it < 0) line.length else it }
            val trimmed = line.trim()

            // Package header (indent 0 on AOSP 12-15, indent 2 on Android 16 / ColorOS 16)
            if (indent <= 2) {
                val pkgMatch = packageHeaderRegex.matchEntire(trimmed)
                if (pkgMatch != null) {
                    flushCurrent()
                    currentPkg = pkgMatch.groupValues[1]
                    val inlineId = pkgMatch.groupValues[2]
                    if (inlineId.isNotEmpty()) {
                        currentId = inlineId
                    }
                    continue
                }
            }

            if (currentPkg == null) continue

            if (trimmed.startsWith("ID:")) {
                currentId = trimmed.removePrefix("ID:").trim()
                continue
            }

            if (trimmed.startsWith("Signatures:")) {
                section = Section.SIGNATURES
                continue
            }

            if (trimmed.startsWith("Domain verification state:")) {
                section = Section.DOMAIN_STATE
                continue
            }

            val userMatch = userHeaderRegex.matchEntire(trimmed)
            if (userMatch != null) {
                currentUserId = userMatch.groupValues[1].toIntOrNull()
                section = Section.USER
                selectionMode = SelectionMode.NONE
                continue
            }

            when (section) {
                Section.DOMAIN_STATE -> {
                    val m = domainStateRegex.matchEntire(trimmed)
                    if (m != null) {
                        val domain = m.groupValues[1].trim()
                        val state = m.groupValues[2].trim()
                        if (domain !in domainRawStates) {
                            domainOrder.add(domain)
                        }
                        domainRawStates[domain] = state
                    }
                }
                Section.USER -> {
                    if (currentUserId != targetUserId) continue
                    when {
                        trimmed.startsWith("Verification link handling allowed:") -> {
                            val value = trimmed.substringAfter(":").trim().lowercase()
                            currentAllowed = value == "true"
                            selectionMode = SelectionMode.NONE
                        }
                        trimmed.startsWith("Selection state:") -> {
                            selectionMode = SelectionMode.HEADER
                        }
                        trimmed == "Enabled:" -> {
                            selectionMode = SelectionMode.ENABLED
                        }
                        trimmed == "Disabled:" -> {
                            selectionMode = SelectionMode.DISABLED
                        }
                        selectionMode == SelectionMode.ENABLED -> {
                            if (looksLikeDomain(trimmed)) {
                                enabledDomains.add(trimmed)
                            }
                        }
                        selectionMode == SelectionMode.DISABLED -> {
                            if (looksLikeDomain(trimmed)) {
                                disabledDomains.add(trimmed)
                            }
                        }
                    }
                }
                else -> Unit
            }
        }

        flushCurrent()
        return records.sortedBy { it.packageName.lowercase() }
    }

    fun mapDomainState(raw: String): DomainState {
        return when (raw.trim().lowercase()) {
            "verified" -> DomainState.VERIFIED
            "always", "approved", "selected" -> DomainState.APPROVED
            "never", "denied" -> DomainState.DENIED
            "none", "undefined" -> DomainState.NONE
            else -> if (numericCodeRegex.matches(raw.trim())) {
                DomainState.FAILED_CODE
            } else {
                DomainState.UNKNOWN
            }
        }
    }

    fun computeConflicts(records: List<AppLinkRecord>): Map<String, List<String>> {
        val domainToPkgs = linkedMapOf<String, LinkedHashSet<String>>()
        for (record in records) {
            for (domain in record.domains) {
                val normalized = domain.domain.lowercase()
                domainToPkgs.getOrPut(normalized) { linkedSetOf() }.add(record.packageName)
            }
        }
        return domainToPkgs
            .filterValues { it.size > 1 }
            .mapValues { it.value.toList().sorted() }
    }

    fun findDomainOwner(records: List<AppLinkRecord>, domain: String): String? {
        val target = domain.lowercase()
        // Verified or Approved takes precedence over manual user selection
        val verified = records.firstOrNull { record ->
            record.linkHandlingAllowed && record.domains.any {
                it.domain.lowercase() == target &&
                    (it.state == DomainState.VERIFIED || it.state == DomainState.APPROVED)
            }
        }
        if (verified != null) return verified.packageName

        return records.firstOrNull { record ->
            record.linkHandlingAllowed && record.domains.any {
                it.domain.lowercase() == target && it.userSelected
            }
        }?.packageName
    }

    private fun looksLikeDomain(value: String): Boolean {
        if (value.isEmpty() || value.contains(' ') || value.endsWith(':')) return false
        return value.contains('.') || value == "*"
    }

    private enum class Section {
        NONE,
        SIGNATURES,
        DOMAIN_STATE,
        USER
    }

    private enum class SelectionMode {
        NONE,
        HEADER,
        ENABLED,
        DISABLED
    }
}
