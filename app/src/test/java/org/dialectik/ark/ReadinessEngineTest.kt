package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadinessEngineTest {
    @Test fun generalPlanLeadsWithOfflineWikipedia() {
        val plan=ReadinessEngine.plan(ReadinessCatalog.profile("general"),emptySet())
        assertEquals("kiwix.wikipedia.en",plan.recommendations.first().packageId)
        assertTrue(plan.needsNetwork)
        assertTrue(plan.knownDownloadBytes>100_000_000_000L)
    }
    @Test fun installedPackagesAreNotRecommendedAgain() {
        val plan=ReadinessEngine.plan(ReadinessCatalog.profile("remote"),setOf("kiwix.wikipedia.en"))
        assertFalse(plan.recommendations.any { it.packageId=="kiwix.wikipedia.en" })
        assertTrue(plan.missingPlannedContent)
    }
    @Test fun installedEditionStemSatisfiesWikipediaPreparationNeed() {
        val plan=ReadinessEngine.plan(ReadinessCatalog.profile("general"),setOf("kiwix.wikipedia_en_all_nopic_2026-06"))
        assertFalse(plan.recommendations.any { it.packageId=="kiwix.wikipedia.en" })
    }
    @Test fun unknownProfileFallsBackToGeneral() {
        assertEquals("general",ReadinessCatalog.profile("not-a-profile").id)
    }
    @Test fun unsetPrioritiesKeepTheExistingDefaultOrder() {
        val scenario=ReadinessCatalog.profile("general")
        val plan=ReadinessEngine.plan(scenario,emptySet())
        assertEquals(
            listOf("kiwix.wikipedia.en","ark.emergency.core","ark.local-skills","ark.power.comms"),
            plan.recommendations.map { it.packageId }
        )
        assertFalse(plan.usesExplicitPriorities)
        assertEquals(scenario.priority,plan.effectivePriorities)
        assertEquals("Global",plan.configuredRegion)
        assertTrue(plan.rankingExplanation.contains("nothing was inferred"))
        // An explicitly empty list is the same unset default, not a silent choice.
        val emptyExplicit=ReadinessEngine.plan(scenario,emptySet(),emptyList(),"Global")
        assertEquals(plan.recommendations.map { it.packageId },emptyExplicit.recommendations.map { it.packageId })
        assertFalse(emptyExplicit.usesExplicitPriorities)
    }
    @Test fun explicitPrioritiesReorderThePlanAndExplainWhy() {
        val scenario=ReadinessCatalog.profile("general")
        val plan=ReadinessEngine.plan(
            scenario,emptySet(),
            listOf(ReadinessArea.POWER,ReadinessArea.KNOWLEDGE),"Global"
        )
        assertEquals(scenario,plan.profile)
        assertTrue(plan.usesExplicitPriorities)
        assertEquals(
            listOf(ReadinessArea.POWER,ReadinessArea.KNOWLEDGE,ReadinessArea.WATER,ReadinessArea.FOOD,ReadinessArea.HEALTH),
            plan.effectivePriorities
        )
        assertEquals(
            listOf("ark.local-skills","ark.power.comms","kiwix.wikipedia.en","ark.emergency.core"),
            plan.recommendations.map { it.packageId }
        )
        assertTrue(
            plan.rankingExplanation.startsWith(
                "Ordered by your priorities first (Power, Knowledge), then the remaining " +
                "Everyday readiness order (Water, Food, Health)."
            )
        )
        val local=plan.recommendations.first { it.packageId=="ark.local-skills" }
        assertEquals(ReadinessArea.POWER,local.matchedArea)
        assertTrue(local.matchedByUserPriority)
        assertTrue(local.reason.contains("your priority"))
        val emergency=plan.recommendations.first { it.packageId=="ark.emergency.core" }
        assertEquals(ReadinessArea.WATER,emergency.matchedArea)
        assertFalse(emergency.matchedByUserPriority)
        assertTrue(emergency.reason.contains("follows your priorities"))
    }
    @Test fun priorityTiesKeepStableTitleOrderAndRankingIsDeterministic() {
        val scenario=ReadinessCatalog.profile("general")
        val priorities=listOf(ReadinessArea.POWER,ReadinessArea.KNOWLEDGE)
        val first=ReadinessEngine.plan(scenario,emptySet(),priorities,"Global")
        // Local skills and Power both match POWER first; alphabetical title breaks the tie.
        assertEquals("ark.local-skills",first.recommendations[0].packageId)
        assertEquals("ark.power.comms",first.recommendations[1].packageId)
        val second=ReadinessEngine.plan(scenario,emptySet(),priorities,"Global")
        assertEquals(first.recommendations,second.recommendations)
        assertEquals(first.rankingExplanation,second.rankingExplanation)
    }
    @Test fun duplicateExplicitPrioritiesAreCollapsedBeforeRanking() {
        val plan=ReadinessEngine.plan(
            ReadinessCatalog.profile("general"),emptySet(),
            listOf(ReadinessArea.POWER,ReadinessArea.POWER,ReadinessArea.WATER),"Global"
        )
        assertEquals(
            listOf(ReadinessArea.POWER,ReadinessArea.WATER,ReadinessArea.FOOD,ReadinessArea.HEALTH,ReadinessArea.KNOWLEDGE),
            plan.effectivePriorities
        )
    }
    @Test fun installedFamilyExclusionStillAppliesWithExplicitPriorities() {
        val plan=ReadinessEngine.plan(
            ReadinessCatalog.profile("general"),
            setOf("kiwix.wikipedia_en_all_nopic_2026-06","ark.power.comms"),
            listOf(ReadinessArea.POWER,ReadinessArea.KNOWLEDGE),"Global"
        )
        assertEquals(
            listOf("ark.local-skills","ark.emergency.core"),
            plan.recommendations.map { it.packageId }
        )
    }
    @Test fun regionIsVisibleContextOnlyAndNeverChangesOrderOrAvailability() {
        val scenario=ReadinessCatalog.profile("general")
        val priorities=listOf(ReadinessArea.POWER,ReadinessArea.KNOWLEDGE)
        val global=ReadinessEngine.plan(scenario,emptySet(),priorities,"Global")
        val australia=ReadinessEngine.plan(scenario,emptySet(),priorities,"Australia")
        val unknown=ReadinessEngine.plan(scenario,emptySet(),priorities,"Nowhere")
        val blank=ReadinessEngine.plan(scenario,emptySet(),priorities,"  ")
        val expectedOrder=listOf("ark.local-skills","ark.power.comms","kiwix.wikipedia.en","ark.emergency.core")
        assertEquals(expectedOrder,global.recommendations.map { it.packageId })
        assertEquals(expectedOrder,australia.recommendations.map { it.packageId })
        assertEquals(expectedOrder,unknown.recommendations.map { it.packageId })
        assertEquals("Australia",australia.configuredRegion)
        assertEquals("Global",blank.configuredRegion)
        assertTrue(australia.rankingExplanation.contains("Your configured region is Australia: context only"))
        assertTrue(australia.rankingExplanation.contains("the region does not change this order"))
        // Region and priority matches never upgrade a package's stated availability.
        assertEquals(
            global.recommendations.associate { it.packageId to it.availability },
            australia.recommendations.associate { it.packageId to it.availability }
        )
        assertEquals(
            PackageAvailability.PLANNED,
            australia.recommendations.first { it.packageId=="ark.power.comms" }.availability
        )
        assertTrue(australia.rankingExplanation.contains("does not imply a package is available, installed, publisher-verified, or that you are ready"))
        assertTrue(australia.recommendations.none { it.reason.contains("Australia") })
        assertTrue(australia.recommendations.none { it.reason.contains("verified",ignoreCase=true) })
        assertTrue(australia.recommendations.none { it.reason.contains("installed",ignoreCase=true) })
    }
}
