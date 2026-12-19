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
}
