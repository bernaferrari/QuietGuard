package com.bernaferrari.quietguard.service

internal data class BasicModeRule(
    val packageName: String?,
    val isPackage: Boolean,
    val apply: Boolean,
    val system: Boolean,
)

internal object BasicModeSelection {
    fun blockedCandidates(
        rules: List<BasicModeRule>,
        manageSystem: Boolean,
        allowedPackages: Set<String>,
    ): Set<String> =
        rules.mapNotNull { rule ->
            val packageName = rule.packageName
            if (
                packageName != null &&
                    packageName !in allowedPackages &&
                    rule.isPackage &&
                    rule.apply &&
                    (manageSystem || !rule.system)
            ) {
                packageName
            } else {
                null
            }
        }.toSet()
}
