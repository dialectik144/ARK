package org.dialectik.ark

/** Honest outcome of one user-triggered derived body-term index build. */
internal enum class BodyTermIndexBuildOutcome { COMPLETE, REFUSED, CANCELLED }

/**
 * Pure presentation/state rules for the explicit per-pack body-term index
 * build in Library pack details. Building is user-triggered only: nothing
 * here starts work on import, install or Ask ARK, and the store keeps one
 * single-pack cache, so building for another pack replaces it.
 */
internal object BodyTermIndexBuildPresenter {
    const val ACTION_LABEL = "Build/Rebuild body-term index"

    const val DISCLOSURE =
        "Building scans this pack\u2019s readable article bodies offline on this device and stores a bounded derived term-to-article-path index (no body text) in app-private storage. ARK keeps only one pack\u2019s index, so building an index for another pack replaces this cache. The pack file is not changed, and a refused or cancelled build keeps any previous complete index."

    const val NOT_ELIGIBLE_TEXT =
        "A body-term index can be built after this pack is ready offline."

    /** Only a ready pack (retained access plus exact stored binding) may build. */
    fun isEligible(state: PackAccessState): Boolean = state == PackAccessState.READY

    /**
     * Progress from charged work only: known header entry total and charged
     * byte counters. Never a fabricated percentage and never entry content.
     */
    fun progressText(progress: ZimBodyScanProgress, formatBytes: (Long) -> String): String =
        "Building body-term index: " + progress.entriesScanned + " of " + progress.totalEntries +
            " entries scanned \u00b7 " + progress.contentBlobsVisited + " articles \u00b7 " +
            formatBytes(progress.decompressedBytesCharged) + " read so far\u2026"

    /**
     * A published index is complete cache state even if cancellation was
     * requested after the atomic publication gate; any other result under a
     * set cancellation token is cancelled, never a refusal in disguise.
     */
    fun outcome(result: Result<ZimBodyIndexBuildResult>, cancelled: Boolean): BodyTermIndexBuildOutcome =
        when {
            result.isSuccess && result.getOrThrow() is ZimBodyIndexBuildResult.Published ->
                BodyTermIndexBuildOutcome.COMPLETE
            cancelled ||
                (result.getOrNull() as? ZimBodyIndexBuildResult.Unavailable)?.reason ==
                ZimBodyIndexUnavailableReason.CANCELLED ->
                BodyTermIndexBuildOutcome.CANCELLED
            else -> BodyTermIndexBuildOutcome.REFUSED
        }

    fun statusText(
        outcome: BodyTermIndexBuildOutcome,
        unavailableReason: ZimBodyIndexUnavailableReason?
    ): String = when (outcome) {
        BodyTermIndexBuildOutcome.COMPLETE ->
            "Body-term index built for this pack. Ask ARK may use it to suggest articles, then reads each article from this pack itself before use."
        BodyTermIndexBuildOutcome.CANCELLED ->
            "Body-term index build cancelled. Any previous complete index was kept, and the pack is unchanged."
        BodyTermIndexBuildOutcome.REFUSED -> {
            val reason = when (unavailableReason) {
                ZimBodyIndexUnavailableReason.LIMIT_REFUSED ->
                    ": a safety limit was reached"
                ZimBodyIndexUnavailableReason.SCAN_REFUSED ->
                    ": the pack could not be scanned completely"
                ZimBodyIndexUnavailableReason.STORE_FAILED ->
                    ": the index could not be stored on this device"
                ZimBodyIndexUnavailableReason.KEY_MISMATCH ->
                    ": the pack binding did not match the registered pack"
                ZimBodyIndexUnavailableReason.MISSING,
                ZimBodyIndexUnavailableReason.CORRUPT,
                ZimBodyIndexUnavailableReason.UNSUPPORTED_VERSION ->
                    ": the stored index was unavailable"
                else -> ""
            }
            "Body-term index was not built" + reason +
                ". Any previous complete index was kept. This does not confirm current pack accessibility."
        }
    }
}
