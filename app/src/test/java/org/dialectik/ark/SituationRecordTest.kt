package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SituationRecordTest {
    @Test fun requiresExplicitSituationAndObservation() {
        assertFalse(SituationRecordRules.isRecordable(SituationRecord()))
        assertFalse(SituationRecordRules.isRecordable(SituationRecord(event = "Outage")))
        assertTrue(SituationRecordRules.isRecordable(SituationRecord(event = "Outage", observation = "Power is out")))
    }

    @Test fun sanitizesBoundedUserTextRegionAndTimestampWithoutInventingFields() {
        val clean = SituationRecordRules.sanitized(
            SituationRecord(
                event = "  Storm  \n",
                observation = "  Street is flooded \r\n\n",
                uncertainty = "  Road status unknown  ",
                region = "Unconfigured location",
                recordedAt = 9
            ),
            recordedAt = -4,
            allowedRegions = setOf("Global", "Queensland")
        )
        assertEquals("Storm", clean.event)
        assertEquals("Street is flooded", clean.observation)
        assertEquals("Road status unknown", clean.uncertainty)
        assertEquals("Global", clean.region)
        assertEquals(0L, clean.recordedAt)
        assertTrue(SituationRecordRules.isRecordable(clean))
    }

    @Test fun enforcesIndependentFieldLimits() {
        val clean = SituationRecordRules.sanitized(
            SituationRecord("e".repeat(200), "o".repeat(1000), "u".repeat(700), "Global"),
            12,
            setOf("Global")
        )
        assertEquals(SituationRecordRules.MAX_EVENT_LENGTH, clean.event.length)
        assertEquals(SituationRecordRules.MAX_OBSERVATION_LENGTH, clean.observation.length)
        assertEquals(SituationRecordRules.MAX_UNCERTAINTY_LENGTH, clean.uncertainty.length)
    }

    @Test fun displayRetainsUserOriginMeaningAndExplicitUncertainty() {
        val record = SituationRecord("Power outage", "No mains power at home", "Cause and restoration time unknown", "Victoria", 1234)
        assertEquals(
            listOf(
                "Situation" to "Power outage",
                "What you observed" to "No mains power at home",
                "Uncertain / still to check" to "Cause and restoration time unknown",
                "Configured region" to "Victoria",
                "Recorded on this device" to "1234"
            ),
            SituationRecordRules.display(record)
        )
    }

    @Test fun emptyStateDoesNotClaimSituationAndUncertaintyAloneIsNotAReport() {
        assertTrue(SituationRecordRules.isEmpty(SituationRecord()))
        assertTrue(SituationRecordRules.isEmpty(SituationRecord(uncertainty = "Maybe a storm")))
        assertFalse(SituationRecordRules.isEmpty(SituationRecord(event = "Storm", observation = "Wind observed")))
    }

    @Test fun preferenceLoadIsBoundedAndMissingFieldsStayMissing() {
        val values = mapOf(
            SituationRecordRules.KEY_EVENT to "  Fire nearby  ",
            SituationRecordRules.KEY_OBSERVATION to "Smoke visible",
            SituationRecordRules.KEY_REGION to "Nowhere"
        )
        val loaded = SituationRecordRules.fromPrefs(
            { values[it] },
            recordedAt = 5678,
            allowedRegions = setOf("Global", "Victoria")
        )
        assertEquals("Fire nearby", loaded.event)
        assertEquals("Smoke visible", loaded.observation)
        assertEquals("", loaded.uncertainty)
        assertEquals("Global", loaded.region)
        assertEquals(5678L, loaded.recordedAt)
    }

    @Test fun freshnessNeverCallsOldOrFutureTimestampCurrent() {
        val now = 10_000_000L
        assertEquals(
            SituationFreshness.RECENTLY_RECORDED,
            SituationRecordRules.freshness(SituationRecord(recordedAt = now - 1_000), now)
        )
        assertEquals(
            SituationFreshness.NEEDS_RECHECK,
            SituationRecordRules.freshness(SituationRecord(recordedAt = now - SituationRecordRules.RECENT_WINDOW_MILLIS - 1), now)
        )
        assertEquals(
            SituationFreshness.UNKNOWN,
            SituationRecordRules.freshness(SituationRecord(recordedAt = now + 1), now)
        )
        assertEquals(
            SituationFreshness.UNKNOWN,
            SituationRecordRules.freshness(SituationRecord(), now)
        )
    }
}
