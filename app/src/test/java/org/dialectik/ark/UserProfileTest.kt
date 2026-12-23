package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserProfileTest {
    private val allowed = KnowledgeCatalog.regions.toSet()

    @Test fun blankProfileIsHonestUnknownAndNeverReady() {
        val profile = UserProfile()
        assertTrue(UserProfileRules.isUnset(profile))
        assertFalse(UserProfileRules.hasContext(profile))
        assertEquals("Global", profile.region)
        assertEquals("", profile.householdContext)
        assertEquals("", profile.environmentContext)
        val summary = UserProfileRules.summary(profile)
        assertTrue(summary.startsWith("Not set up yet"))
        assertFalse(summary.contains("ready", ignoreCase = true))
        // Display invents nothing beyond the existing Global region fallback.
        assertEquals(listOf("Region" to "Global"), UserProfileRules.display(profile))
    }

    @Test fun existingSavedRegionIsPreservedWithBlankContext() {
        // A device that chose its region before profiles existed keeps it:
        // only the shared region key is present, no profile context keys.
        val values = mapOf(UserProfileRules.KEY_REGION to "Australia")
        val loaded = UserProfileRules.fromPrefs({ values[it] }, allowedRegions = allowed)
        assertEquals("Australia", loaded.region)
        assertEquals("", loaded.householdContext)
        assertEquals("", loaded.environmentContext)
        assertEquals(0L, loaded.updatedAt)
        assertFalse(UserProfileRules.isUnset(loaded))
        assertFalse(UserProfileRules.hasContext(loaded))
    }

    @Test fun unknownRegionFallsBackToGlobal() {
        val values = mapOf(
            UserProfileRules.KEY_REGION to "Nowhere",
            UserProfileRules.KEY_HOUSEHOLD_CONTEXT to "Two adults"
        )
        val loaded = UserProfileRules.fromPrefs({ values[it] }, allowedRegions = allowed)
        assertEquals("Global", loaded.region)
        assertEquals("Two adults", loaded.householdContext)
    }

    @Test fun regionKeyIsTheExistingCatalogueRegionPreference() {
        // The profile must share the preference the emergency number and
        // source ordering already read, so the three can never disagree.
        assertEquals("region", UserProfileRules.KEY_REGION)
    }

    @Test fun sanitizationTrimsCollapsesAndBoundsContext() {
        val clean = UserProfileRules.sanitized(
            UserProfile(
                region = "Australia · Victoria",
                householdContext = "  Two   adults\nand a child  ",
                environmentContext = "x".repeat(400)
            ),
            updatedAt = 42L,
            allowedRegions = allowed
        )
        assertEquals("Australia · Victoria", clean.region)
        assertEquals("Two adults and a child", clean.householdContext)
        assertEquals(UserProfileRules.MAX_CONTEXT_LENGTH, clean.environmentContext.length)
        assertEquals(42L, clean.updatedAt)
    }

    @Test fun invalidRegionAndNegativeTimeAreRejectedOnSave() {
        val clean = UserProfileRules.sanitized(
            UserProfile(region = "Detected somewhere", householdContext = "  "),
            updatedAt = -9L,
            allowedRegions = allowed
        )
        assertEquals("Global", clean.region)
        assertEquals("", clean.householdContext)
        assertEquals(0L, clean.updatedAt)
        assertTrue(UserProfileRules.isUnset(clean))
    }

    @Test fun blankContextStaysBlankAndIsOmittedFromDisplay() {
        val profile = UserProfileRules.sanitized(
            UserProfile(region = "Canada", householdContext = "   ", environmentContext = "\n\t"),
            updatedAt = 7L,
            allowedRegions = allowed
        )
        assertEquals("", profile.householdContext)
        assertEquals("", profile.environmentContext)
        assertFalse(UserProfileRules.hasContext(profile))
        assertEquals(listOf("Region" to "Canada"), UserProfileRules.display(profile))
        assertEquals(
            "Region: Canada · Recorded by you on this device.",
            UserProfileRules.summary(profile)
        )
    }

    @Test fun displayShowsOnlyEnteredContextWithStableLabels() {
        val profile = UserProfile("Australia", "Two adults and a child", "Flood-prone creek nearby", 5L)
        assertEquals(
            listOf(
                "Region" to "Australia",
                "Household" to "Two adults and a child",
                "Environment" to "Flood-prone creek nearby"
            ),
            UserProfileRules.display(profile)
        )
        assertTrue(UserProfileRules.hasContext(profile))
        assertFalse(UserProfileRules.isUnset(profile))
    }

    @Test fun summaryIsUserOriginAndContainsNoReadinessClaim() {
        val profile = UserProfile("United Kingdom", "", "Coastal", 5L)
        val summary = UserProfileRules.summary(profile)
        assertEquals("Region: United Kingdom · Environment: Coastal · Recorded by you on this device.", summary)
        assertFalse(summary.contains("ready", ignoreCase = true))
        assertFalse(summary.contains("verified", ignoreCase = true))
    }

    @Test fun persistLoadRoundTripPreservesExactlyTheSanitizedValues() {
        val saved = UserProfileRules.sanitized(
            UserProfile("Australia · New South Wales", "  One   adult  ", "Bushfire-prone ridge"),
            updatedAt = 99L,
            allowedRegions = allowed
        )
        // Mirror the single catalogue-preferences commit in MainActivity.
        val values = mapOf(
            UserProfileRules.KEY_REGION to saved.region,
            UserProfileRules.KEY_HOUSEHOLD_CONTEXT to saved.householdContext,
            UserProfileRules.KEY_ENVIRONMENT_CONTEXT to saved.environmentContext
        )
        val loaded = UserProfileRules.fromPrefs({ values[it] }, saved.updatedAt, allowed)
        assertEquals(saved, loaded)
    }

    @Test fun missingPreferenceKeysStayMissing() {
        val loaded = UserProfileRules.fromPrefs({ null }, allowedRegions = allowed)
        assertEquals(UserProfile(), loaded)
        assertTrue(UserProfileRules.isUnset(loaded))
    }

    @Test fun profileRegionDrivesExistingEmergencyNumberAndSourceOrdering() {
        val profile = UserProfileRules.sanitized(
            UserProfile(region = "Australia"),
            updatedAt = 1L,
            allowedRegions = allowed
        )
        assertEquals("000", emergencyNumberForRegion(profile.region))
        val ordered = KnowledgeCatalog.search("", null, profile.region)
        assertEquals("Australia", ordered.first().region)
        assertTrue(ordered.any { it.region == "Global" })
        assertTrue(
            ordered.indexOfFirst { it.region == "Global" } <
                ordered.indexOfFirst { it.region == "United States" }
        )
        // Choosing Global again restores the 112/global-first behaviour.
        val global = UserProfileRules.sanitized(UserProfile(region = "Global"), 2L, allowed)
        assertEquals("112", emergencyNumberForRegion(global.region))
    }

    @Test fun prioritiesDefaultToUnsetAndStayOutOfDisplay() {
        val profile = UserProfile()
        assertTrue(profile.domainPriorities.isEmpty())
        assertEquals("", UserProfileRules.encodeDomainPriorities(profile.domainPriorities))
        assertEquals(listOf("Region" to "Global"), UserProfileRules.display(profile))
    }

    @Test fun sanitizedPrioritiesKeepUserOrderAndDropDuplicates() {
        val clean = UserProfileRules.sanitized(
            UserProfile(
                region = "Australia",
                domainPriorities = listOf(
                    ReadinessArea.POWER, ReadinessArea.POWER, ReadinessArea.WATER, ReadinessArea.FOOD
                )
            ),
            updatedAt = 3L,
            allowedRegions = allowed
        )
        assertEquals(
            listOf(ReadinessArea.POWER, ReadinessArea.WATER, ReadinessArea.FOOD),
            clean.domainPriorities
        )
        assertFalse(UserProfileRules.isUnset(clean))
    }

    @Test fun priorityEncodingRoundTripsAndDecodingDropsInvalidValues() {
        val priorities = listOf(ReadinessArea.WATER, ReadinessArea.POWER, ReadinessArea.KNOWLEDGE)
        assertEquals("WATER,POWER,KNOWLEDGE", UserProfileRules.encodeDomainPriorities(priorities))
        assertEquals(priorities, UserProfileRules.decodeDomainPriorities("WATER,POWER,KNOWLEDGE"))
        // Unknown names, blanks and repeats are dropped; casing is ignored.
        assertEquals(
            listOf(ReadinessArea.POWER, ReadinessArea.WATER),
            UserProfileRules.decodeDomainPriorities("BOGUS, power ,,POWER,water,not-an-area")
        )
        assertEquals(emptyList<ReadinessArea>(), UserProfileRules.decodeDomainPriorities(null))
        assertEquals(emptyList<ReadinessArea>(), UserProfileRules.decodeDomainPriorities("  "))
        assertEquals(emptyList<ReadinessArea>(), UserProfileRules.decodeDomainPriorities("BOGUS,NOPE"))
    }

    @Test fun persistedProfileRoundTripsPrioritiesExactly() {
        val saved = UserProfileRules.sanitized(
            UserProfile(
                "Australia · New South Wales", "One adult", "Bushfire-prone ridge",
                domainPriorities = listOf(ReadinessArea.POWER, ReadinessArea.WATER)
            ),
            updatedAt = 99L,
            allowedRegions = allowed
        )
        // Mirror the single catalogue-preferences commit in MainActivity.
        val values = mapOf(
            UserProfileRules.KEY_REGION to saved.region,
            UserProfileRules.KEY_HOUSEHOLD_CONTEXT to saved.householdContext,
            UserProfileRules.KEY_ENVIRONMENT_CONTEXT to saved.environmentContext,
            UserProfileRules.KEY_DOMAIN_PRIORITIES to UserProfileRules.encodeDomainPriorities(saved.domainPriorities)
        )
        val loaded = UserProfileRules.fromPrefs({ values[it] }, saved.updatedAt, allowed)
        assertEquals(saved, loaded)
    }

    @Test fun missingStoredPrioritiesDecodeToTheUnsetDefault() {
        // Pre-priority saves have no priorities key at all.
        val values = mapOf(UserProfileRules.KEY_REGION to "Australia")
        val loaded = UserProfileRules.fromPrefs({ values[it] }, allowedRegions = allowed)
        assertEquals("Australia", loaded.region)
        assertTrue(loaded.domainPriorities.isEmpty())
        // A corrupt stored value falls back to the same honest default.
        val corrupt = mapOf(
            UserProfileRules.KEY_REGION to "Australia",
            UserProfileRules.KEY_DOMAIN_PRIORITIES to "BOGUS,,NOPE"
        )
        val loadedCorrupt = UserProfileRules.fromPrefs({ corrupt[it] }, allowedRegions = allowed)
        assertTrue(loadedCorrupt.domainPriorities.isEmpty())
    }

    @Test fun displayAndSummaryShowExplicitPrioritiesOnlyInStableOrder() {
        val profile = UserProfile(
            "Australia", "Two adults", "Coastal", 5L,
            listOf(ReadinessArea.WATER, ReadinessArea.POWER)
        )
        assertEquals(
            listOf(
                "Region" to "Australia",
                "Household" to "Two adults",
                "Environment" to "Coastal",
                "Priorities" to "Water, Power"
            ),
            UserProfileRules.display(profile)
        )
        val summary = UserProfileRules.summary(profile)
        assertEquals(
            "Region: Australia · Household: Two adults · Environment: Coastal · " +
                "Priorities: Water, Power · Recorded by you on this device.",
            summary
        )
        assertFalse(summary.contains("ready", ignoreCase = true))
        // Priorities alone already mean the profile is no longer unset.
        val prioritiesOnly = UserProfile(domainPriorities = listOf(ReadinessArea.SHELTER))
        assertFalse(UserProfileRules.isUnset(prioritiesOnly))
        assertEquals(
            listOf("Region" to "Global", "Priorities" to "Shelter"),
            UserProfileRules.display(prioritiesOnly)
        )
    }

    @Test fun resolvedPrioritiesPutUserOrderFirstThenSituationRemainder() {
        val scenario = ReadinessCatalog.profile("general").priority
        assertEquals(scenario, UserProfileRules.resolvedPriorities(scenario, emptyList()))
        assertEquals(
            listOf(
                ReadinessArea.POWER, ReadinessArea.WATER, ReadinessArea.FOOD,
                ReadinessArea.HEALTH, ReadinessArea.KNOWLEDGE
            ),
            UserProfileRules.resolvedPriorities(
                scenario,
                listOf(ReadinessArea.POWER, ReadinessArea.POWER, ReadinessArea.WATER)
            )
        )
    }

    @Test fun profilePageBelongsToPreparednessAndKeepsPrimaryTabs() {
        assertEquals(ArkPage.PREPAREDNESS, ArkPage.PROFILE.backDestination())
        assertEquals(ArkPage.MORE, ArkPage.PROFILE.tab)
        assertEquals(
            listOf("Home", "Library", "Search", "Ask ARK", "More"),
            ArkPage.tabs.map { it.tabLabel }
        )
    }
}
