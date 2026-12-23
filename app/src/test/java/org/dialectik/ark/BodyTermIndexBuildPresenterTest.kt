package org.dialectik.ark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BodyTermIndexBuildPresenterTest {
    @Test fun disclosureNamesOfflineScanDerivedCacheAndSinglePackReplacement() {
        val disclosure = BodyTermIndexBuildPresenter.DISCLOSURE
        assertTrue(disclosure.contains("scans this pack"))
        assertTrue(disclosure.contains("readable article bodies offline"))
        assertTrue(disclosure.contains("no body text"))
        assertTrue(disclosure.contains("app-private storage"))
        assertTrue(disclosure.contains("only one pack"))
        assertTrue(disclosure.contains("building an index for another pack replaces this cache"))
        assertTrue(disclosure.contains("previous complete index"))
        assertEquals("Build/Rebuild body-term index", BodyTermIndexBuildPresenter.ACTION_LABEL)
    }

    @Test fun onlyReadyPacksAreEligibleToBuild() {
        assertTrue(BodyTermIndexBuildPresenter.isEligible(PackAccessState.READY))
        assertFalse(BodyTermIndexBuildPresenter.isEligible(PackAccessState.RECONNECT))
        assertFalse(BodyTermIndexBuildPresenter.isEligible(PackAccessState.REBIND))
        // The same gate is the production pack-access derivation.
        assertTrue(BodyTermIndexBuildPresenter.isEligible(packAccessState(accessRetained = true, hasFileBinding = true)))
        assertFalse(BodyTermIndexBuildPresenter.isEligible(packAccessState(accessRetained = true, hasFileBinding = false)))
        assertFalse(BodyTermIndexBuildPresenter.isEligible(packAccessState(accessRetained = false, hasFileBinding = true)))
    }

    @Test fun progressTextUsesChargedEntriesAndBytesWithoutFabricatedPercent() {
        val text = BodyTermIndexBuildPresenter.progressText(
            ZimBodyScanProgress(
                entriesScanned = 5,
                contentBlobsVisited = 3,
                compressedBytesCharged = 40,
                decompressedBytesCharged = 123,
                totalEntries = 10
            )
        ) { it.toString() + " B" }
        assertTrue(text.contains("5 of 10 entries scanned"))
        assertTrue(text.contains("3 articles"))
        assertTrue(text.contains("123 B read so far"))
        assertFalse(text.contains("%"))
    }

    @Test fun outcomeDistinguishesCompleteRefusedAndCancelled() {
        val published = Result.success(
            ZimBodyIndexBuildResult.Published(
                ZimBodyTermIndex("kiwix.test", "a".repeat(64), 10, 1, 1, 10, emptyMap()),
                ZimBodyScanSummary(0, 0, 0, 0)
            )
        )
        assertEquals(BodyTermIndexBuildOutcome.COMPLETE, BodyTermIndexBuildPresenter.outcome(published, cancelled = false))
        // Publication completed before a late cancellation was observed.
        assertEquals(BodyTermIndexBuildOutcome.COMPLETE, BodyTermIndexBuildPresenter.outcome(published, cancelled = true))

        fun unavailable(reason: ZimBodyIndexUnavailableReason) =
            Result.success(ZimBodyIndexBuildResult.Unavailable(reason))
        assertEquals(
            BodyTermIndexBuildOutcome.CANCELLED,
            BodyTermIndexBuildPresenter.outcome(unavailable(ZimBodyIndexUnavailableReason.CANCELLED), cancelled = false)
        )
        assertEquals(
            BodyTermIndexBuildOutcome.REFUSED,
            BodyTermIndexBuildPresenter.outcome(unavailable(ZimBodyIndexUnavailableReason.LIMIT_REFUSED), cancelled = false)
        )
        assertEquals(
            BodyTermIndexBuildOutcome.REFUSED,
            BodyTermIndexBuildPresenter.outcome(unavailable(ZimBodyIndexUnavailableReason.STORE_FAILED), cancelled = false)
        )
        // A failure after the job token was set is a cancellation, not a refusal.
        assertEquals(
            BodyTermIndexBuildOutcome.CANCELLED,
            BodyTermIndexBuildPresenter.outcome(Result.failure(IllegalStateException("cancelled")), cancelled = true)
        )
        assertEquals(
            BodyTermIndexBuildOutcome.REFUSED,
            BodyTermIndexBuildPresenter.outcome(Result.failure(IllegalStateException("changed pack")), cancelled = false)
        )
    }

    @Test fun statusTextsAreHonestAboutPreservedCacheAndReadablePack() {
        val complete = BodyTermIndexBuildPresenter.statusText(BodyTermIndexBuildOutcome.COMPLETE, null)
        assertTrue(complete.contains("reads each article from this pack itself"))
        val cancelled = BodyTermIndexBuildPresenter.statusText(BodyTermIndexBuildOutcome.CANCELLED, null)
        assertTrue(cancelled.contains("previous complete index was kept"))
        assertTrue(cancelled.contains("pack is unchanged"))
        val refused = BodyTermIndexBuildPresenter.statusText(
            BodyTermIndexBuildOutcome.REFUSED, ZimBodyIndexUnavailableReason.STORE_FAILED
        )
        assertTrue(refused.contains("could not be stored"))
        assertTrue(refused.contains("previous complete index was kept"))
        assertTrue(refused.contains("does not confirm current pack accessibility"))
    }
}
