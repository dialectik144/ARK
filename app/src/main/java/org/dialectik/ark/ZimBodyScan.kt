package org.dialectik.ark

/** Deterministic refusal when a body scan would exceed its work budget. */
class ZimBodyScanBudgetExceededException(
    val dimension:String,
    val limit:Long,
    val alreadyCharged:Long,
    val refusedAdditional:Long
):IllegalStateException(
    "ZIM body scan budget exceeded for "+dimension+": limit "+limit+
        ", already charged "+alreadyCharged+", refused additional "+refusedAdditional+"."
)

/** Deterministic refusal when a body scan is cancelled. */
class ZimBodyScanCancelledException:IllegalStateException("ZIM body scan cancelled.")

/**
 * Cumulative work budget for one pass over article bodies.
 * A budget instance is single-owner and must not be shared by concurrent scans.
 *
 * Charges are reservations made *before* the work they bound, never counts
 * taken after allocation: [reserveEntry] and [reserveKnownSizes] refuse
 * before the caller reads the entry or cluster body, and
 * [tryChargeDecompressed] is charged per streamed chunk before that chunk
 * is written anywhere. A refused charge leaves the counters unchanged, so
 * a refusal is provable from the counters alone.
 *
 * Compressed size is known before a cluster body is read (its extent comes
 * from the cluster pointer table). Decompressed size is known up front only
 * for uncompressed clusters; for compressed clusters it is enforced during
 * streaming by [ZimCluster], which caps each decode read at the remaining
 * budget plus one byte and refuses before retaining the chunk that crosses
 * the limit. Decoder-internal windows/dictionaries remain bounded by the
 * existing per-cluster limits in [ZimCluster]; this budget bounds the work
 * a scan may materialize and retain across all entries.
 */
class ZimBodyScanBudget(
    val maxEntries:Long,
    val maxCompressedBytes:Long,
    val maxDecompressedBytes:Long,
    private val isCancelled:()->Boolean={ Thread.currentThread().isInterrupted }
) {
    init {
        require(maxEntries>=0 && maxCompressedBytes>=0 && maxDecompressedBytes>=0) {
            "ZIM body scan budget limits must not be negative."
        }
    }

    var entriesCharged:Long=0
        private set
    var compressedBytesCharged:Long=0
        private set
    var decompressedBytesCharged:Long=0
        private set

    fun checkActive() {
        if(isCancelled()) throw ZimBodyScanCancelledException()
    }

    /** Reserve one directory entry before it is read. */
    fun reserveEntry() {
        checkActive()
        if(entriesCharged>=maxEntries) throw ZimBodyScanBudgetExceededException(
            "entries",maxEntries,entriesCharged,1
        )
        entriesCharged++
    }

    /**
     * Reserve sizes already known before a cluster body is read. Both
     * charges commit together or neither does: if either would exceed its
     * limit, nothing is charged and the body must not be read.
     * [decompressedBytes] is null when the decompressed size is not known
     * up front (compressed clusters), where streaming enforcement applies.
     */
    fun reserveKnownSizes(compressedBytes:Long,decompressedBytes:Long?) {
        checkActive()
        require(compressedBytes>=0 && (decompressedBytes==null || decompressedBytes>=0)) {
            "ZIM body scan charges must not be negative."
        }
        if(compressedBytes>maxCompressedBytes-compressedBytesCharged) throw ZimBodyScanBudgetExceededException(
            "compressed bytes",maxCompressedBytes,compressedBytesCharged,compressedBytes
        )
        if(decompressedBytes!=null && decompressedBytes>maxDecompressedBytes-decompressedBytesCharged) {
            throw ZimBodyScanBudgetExceededException(
                "decompressed bytes",maxDecompressedBytes,decompressedBytesCharged,decompressedBytes
            )
        }
        compressedBytesCharged+=compressedBytes
        if(decompressedBytes!=null) decompressedBytesCharged+=decompressedBytes
    }

    fun compressedRemaining():Long=maxCompressedBytes-compressedBytesCharged
    fun decompressedRemaining():Long=maxDecompressedBytes-decompressedBytesCharged

    /**
     * Charge one streamed decompressed chunk. Returns false without charging
     * when the chunk would cross the limit; the caller must refuse before
     * writing the chunk to any retained output.
     */
    fun tryChargeDecompressed(bytes:Long):Boolean {
        require(bytes>=0) { "ZIM body scan charges must not be negative." }
        if(bytes>decompressedRemaining()) return false
        decompressedBytesCharged+=bytes
        return true
    }
}

/** Work actually charged by a completed [ZimBodyScan]. */
data class ZimBodyScanSummary(
    val entriesScanned:Long,
    val contentBlobsVisited:Long,
    val compressedBytesCharged:Long,
    val decompressedBytesCharged:Long
)

/**
 * Bounded progress snapshot for a running [ZimBodyScan]: charged-work
 * counters only, never entry or body content. [totalEntries] is the header's
 * known entry count. Snapshots are monotonic non-decreasing and at most one
 * is emitted per directory entry processed, so callback count is bounded by
 * the entry budget the caller supplied.
 */
data class ZimBodyScanProgress(
    val entriesScanned:Long,
    val contentBlobsVisited:Long,
    val compressedBytesCharged:Long,
    val decompressedBytesCharged:Long,
    val totalEntries:Long
)

/**
 * The body-reading seam for a future body index: one bounded pass over the
 * directory that delivers each content blob to [visit] exactly once, in
 * entry order, or fails deterministically. It builds and caches no index,
 * and [visit] receives one blob at a time; retaining more than the current
 * blob is the caller's responsibility, outside this seam.
 *
 * Callers must supply an already bound archive (through
 * `withInstalledArchive`/`BoundZimArchive`) with that archive's exact
 * fingerprint as [revision], so every delivered [ZimBlobRead] keeps the
 * registered package ID and content SHA-256 of the verified bytes. Only
 * auditing budgets are enforced here; normal single-blob reads through
 * [ZimCluster] without a budget are unchanged.
 */
object ZimBodyScan {
    fun scan(
        source:RandomAccessSource,
        header:ZimHeader,
        packageId:String,
        revision:String,
        budget:ZimBodyScanBudget,
        onProgress:(ZimBodyScanProgress)->Unit={},
        visit:(ZimBlobRead)->Unit
    ):ZimBodyScanSummary {
        fun progress(visited:Long)=ZimBodyScanProgress(
            budget.entriesCharged,
            visited,
            budget.compressedBytesCharged,
            budget.decompressedBytesCharged,
            header.entries
        )
        var visited=0L
        for(index in 0 until header.entries) {
            budget.reserveEntry()
            val entry=ZimDirectory.readEntry(source,header,index)
            if(entry.kind!=ZimEntryKind.CONTENT) {
                onProgress(progress(visited))
                continue
            }
            val read=ZimCluster.readBlobWithProvenance(
                source,header,entry,packageId,revision,budget=budget
            )
            budget.checkActive()
            visit(read)
            visited++
            onProgress(progress(visited))
        }
        return ZimBodyScanSummary(
            budget.entriesCharged,
            visited,
            budget.compressedBytesCharged,
            budget.decompressedBytesCharged
        )
    }
}
