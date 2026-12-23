package org.dialectik.ark

/**
 * A user-authored snapshot of current conditions. It is local continuity state,
 * not a verified observation or package evidence.
 */
data class SituationRecord(
    val event: String = "",
    val observation: String = "",
    val uncertainty: String = "",
    val region: String = "Global",
    val recordedAt: Long = 0L
)

enum class SituationFreshness { RECENTLY_RECORDED, NEEDS_RECHECK, UNKNOWN }

object SituationRecordRules {
    const val MAX_EVENT_LENGTH = 120
    const val MAX_OBSERVATION_LENGTH = 800
    const val MAX_UNCERTAINTY_LENGTH = 500
    const val KEY_EVENT = "situation_event"
    const val KEY_OBSERVATION = "situation_observation"
    const val KEY_UNCERTAINTY = "situation_uncertainty"
    const val KEY_REGION = "situation_region"
    const val KEY_RECORDED_AT = "situation_recorded_at"
    const val RECENT_WINDOW_MILLIS = 60L * 60L * 1000L

    fun clean(value: String, maxLength: Int): String =
        value.replace("\r\n", "\n").replace('\r', '\n')
            .lines().joinToString("\n") { it.trimEnd() }
            .trim().take(maxLength.coerceAtLeast(0))

    fun fromPrefs(
        get: (String) -> String?,
        recordedAt: Long,
        allowedRegions: Set<String>? = null
    ): SituationRecord =
        sanitized(
            SituationRecord(
                event = get(KEY_EVENT).orEmpty(),
                observation = get(KEY_OBSERVATION).orEmpty(),
                uncertainty = get(KEY_UNCERTAINTY).orEmpty(),
                region = get(KEY_REGION) ?: "Global",
                recordedAt = recordedAt
            ),
            recordedAt,
            allowedRegions = allowedRegions
        )

    fun sanitized(
        record: SituationRecord,
        recordedAt: Long,
        allowedRegions: Set<String>?
    ): SituationRecord = SituationRecord(
        event = clean(record.event, MAX_EVENT_LENGTH),
        observation = clean(record.observation, MAX_OBSERVATION_LENGTH),
        uncertainty = clean(record.uncertainty, MAX_UNCERTAINTY_LENGTH),
        region = record.region.takeIf { allowedRegions == null || it in allowedRegions } ?: "Global",
        recordedAt = recordedAt.coerceAtLeast(0L)
    )

    fun isRecordable(record: SituationRecord): Boolean =
        clean(record.event, MAX_EVENT_LENGTH).isNotBlank() &&
            clean(record.observation, MAX_OBSERVATION_LENGTH).isNotBlank()

    fun isEmpty(record: SituationRecord): Boolean =
        clean(record.event, MAX_EVENT_LENGTH).isBlank() &&
            clean(record.observation, MAX_OBSERVATION_LENGTH).isBlank()

    /** Time is a review cue only; it never proves that conditions remain true. */
    fun freshness(record: SituationRecord, now: Long): SituationFreshness = when {
        record.recordedAt <= 0L || now < record.recordedAt -> SituationFreshness.UNKNOWN
        now - record.recordedAt <= RECENT_WINDOW_MILLIS -> SituationFreshness.RECENTLY_RECORDED
        else -> SituationFreshness.NEEDS_RECHECK
    }

    fun display(record: SituationRecord): List<Pair<String, String>> = buildList {
        if (record.event.isNotBlank()) add("Situation" to record.event)
        if (record.observation.isNotBlank()) add("What you observed" to record.observation)
        if (record.uncertainty.isNotBlank()) add("Uncertain / still to check" to record.uncertainty)
        if (record.region.isNotBlank()) add("Configured region" to record.region)
        if (record.recordedAt > 0L) add("Recorded on this device" to record.recordedAt.toString())
    }
}
