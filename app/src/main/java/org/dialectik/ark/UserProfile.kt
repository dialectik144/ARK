package org.dialectik.ark

/**
 * User-owned profile: the configured region plus optional household and
 * environment context recorded by the user. Stored only on this device.
 *
 * The region reuses the existing catalogue region preference key, so the
 * profile, the emergency number and regional source ordering read one
 * value and cannot disagree. ARK detects no location (no GPS) and infers
 * nothing: blank context stays blank, and a complete profile is not proof
 * of readiness. This is separate from the household emergency plan and
 * from any situation report; neither is replaced or fed by it.
 */
data class UserProfile(
    val region: String = "Global",
    val householdContext: String = "",
    val environmentContext: String = "",
    val updatedAt: Long = 0L
)

object UserProfileRules {
    const val MAX_CONTEXT_LENGTH = 240

    /** Existing catalogue preference key shared with region selection. */
    const val KEY_REGION = "region"
    const val KEY_HOUSEHOLD_CONTEXT = "profile_household_context"
    const val KEY_ENVIRONMENT_CONTEXT = "profile_environment_context"
    const val KEY_UPDATED_AT = "profile_updated_at"

    fun cleanContext(value: String): String =
        EmergencyPlanRules.cleanField(value, MAX_CONTEXT_LENGTH)

    fun sanitized(
        profile: UserProfile,
        updatedAt: Long,
        allowedRegions: Set<String>? = null
    ): UserProfile = UserProfile(
        region = profile.region.takeIf { allowedRegions == null || it in allowedRegions } ?: "Global",
        householdContext = cleanContext(profile.householdContext),
        environmentContext = cleanContext(profile.environmentContext),
        updatedAt = updatedAt.coerceAtLeast(0L)
    )

    fun fromPrefs(
        get: (String) -> String?,
        updatedAt: Long = 0L,
        allowedRegions: Set<String>? = null
    ): UserProfile = sanitized(
        UserProfile(
            region = get(KEY_REGION) ?: "Global",
            householdContext = get(KEY_HOUSEHOLD_CONTEXT).orEmpty(),
            environmentContext = get(KEY_ENVIRONMENT_CONTEXT).orEmpty(),
            updatedAt = updatedAt
        ),
        updatedAt,
        allowedRegions
    )

    /** True when nothing has been recorded yet, including no region choice. */
    fun isUnset(profile: UserProfile): Boolean =
        profile.updatedAt <= 0L &&
            profile.region == "Global" &&
            cleanContext(profile.householdContext).isBlank() &&
            cleanContext(profile.environmentContext).isBlank()

    fun hasContext(profile: UserProfile): Boolean =
        cleanContext(profile.householdContext).isNotBlank() ||
            cleanContext(profile.environmentContext).isNotBlank()

    /** Short honest line for summary cards; never claims readiness. */
    fun summary(profile: UserProfile): String {
        if (isUnset(profile)) {
            return "Not set up yet · choose a region; household and environment context are optional."
        }
        val parts = mutableListOf("Region: ${profile.region}")
        cleanContext(profile.householdContext).takeIf { it.isNotBlank() }
            ?.let { parts += "Household: $it" }
        cleanContext(profile.environmentContext).takeIf { it.isNotBlank() }
            ?.let { parts += "Environment: $it" }
        return parts.joinToString(" · ") + " · Recorded by you on this device."
    }

    /**
     * Read-only projection in stable label order. The region always has a
     * value (the existing Global fallback); household and environment
     * context appear only when the user actually entered them.
     */
    fun display(profile: UserProfile): List<Pair<String, String>> = buildList {
        add("Region" to profile.region)
        cleanContext(profile.householdContext).takeIf { it.isNotBlank() }
            ?.let { add("Household" to it) }
        cleanContext(profile.environmentContext).takeIf { it.isNotBlank() }
            ?.let { add("Environment" to it) }
    }
}
