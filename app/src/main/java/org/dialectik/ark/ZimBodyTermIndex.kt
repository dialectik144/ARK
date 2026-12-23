package org.dialectik.ark

import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID

private const val MIB: Long = 1024L * 1024L

/** Deterministic refusal when a derived body index would exceed a caller-chosen hard limit. */
internal class ZimBodyIndexLimitException(
    val dimension: String,
    val limit: Long,
    val alreadyCharged: Long,
    val refusedAdditional: Long
) : IllegalStateException(
    "Derived ZIM body index limit exceeded for " + dimension + ": limit " + limit +
        ", already charged " + alreadyCharged + ", refused additional " + refusedAdditional + "."
)

/**
 * Version-1 body tokenizer.
 *
 * Blob bytes are decoded as UTF-8 text exactly as stored (with the platform
 * UTF-8 replacement behaviour for malformed sequences); no HTML parsing or
 * tag stripping is performed in this slice. A token is a maximal run of
 * Unicode code points for which [Character.isLetterOrDigit] is true, of
 * 2..64 code points, lower-cased one code point at a time with
 * [Character.toLowerCase]. Every other code point is a separator, runs
 * longer than 64 code points are skipped rather than truncated, and tokens
 * are returned in first-occurrence order.
 */
internal object ZimBodyTokenizer {
    const val VERSION = 1
    const val MIN_TOKEN_CODEPOINTS = 2
    const val MAX_TOKEN_CODEPOINTS = 64
    const val MAX_QUERY_UTF16_UNITS = 4096

    fun tokenize(
        text: String,
        maxDistinctTerms: Int = Int.MAX_VALUE,
        checkActive: () -> Unit = {}
    ): Set<String> {
        require(maxDistinctTerms >= 0) { "Derived ZIM body index term limit must not be negative." }
        val result = LinkedHashSet<String>()
        val current = StringBuilder()
        var currentCodePoints = 0

        fun emit() {
            if (currentCodePoints in MIN_TOKEN_CODEPOINTS..MAX_TOKEN_CODEPOINTS) {
                val token = current.toString()
                if (token !in result) {
                    if (result.size >= maxDistinctTerms) {
                        throw ZimBodyIndexLimitException(
                            "terms per document", maxDistinctTerms.toLong(), result.size.toLong(), 1
                        )
                    }
                    result.add(token)
                }
            }
        }

        var index = 0
        var codePointsSeen = 0L
        while (index < text.length) {
            val codePoint = Character.codePointAt(text, index)
            codePointsSeen++
            if (codePointsSeen % 4096L == 0L) checkActive()
            if (Character.isLetterOrDigit(codePoint)) {
                currentCodePoints++
                if (currentCodePoints <= MAX_TOKEN_CODEPOINTS) {
                    current.appendCodePoint(Character.toLowerCase(codePoint))
                }
            } else {
                emit()
                current.setLength(0)
                currentCodePoints = 0
            }
            index += Character.charCount(codePoint)
        }
        emit()
        return result
    }

    /** The single normalized token for [term], or null when it is not exactly one valid token. */
    fun normalizeTerm(term: String): String? {
        if (term.length > MAX_QUERY_UTF16_UNITS) return null
        return try {
            tokenize(term, maxDistinctTerms = 1).singleOrNull()
        } catch (_: ZimBodyIndexLimitException) {
            null
        }
    }
}

/**
 * Hard bounds for one derived body-term index build. Every limit is checked
 * before the work or retained data it bounds is committed, and no limit may
 * exceed the absolute ceilings enforced in `init`, so a caller cannot widen
 * a build into an unbounded allocation by supplying extreme values.
 */
internal data class ZimBodyIndexLimits(
    val maxScanEntries: Long = 1_000_000L,
    val maxScanCompressedBytes: Long = 512L * MIB,
    val maxScanDecompressedBytes: Long = 512L * MIB,
    val maxDocuments: Long = 1_000_000L,
    val maxTerms: Long = 1_000_000L,
    val maxPostings: Long = 4_000_000L,
    val maxTermsPerDocument: Int = 10_000,
    val maxDocumentBytes: Int = (8L * MIB).toInt(),
    val maxDocumentPathBytes: Int = 2_048,
    val maxTermBytes: Int = ZimBodyTokenizer.MAX_TOKEN_CODEPOINTS * 4,
    val maxSerializedBytes: Long = 64L * MIB
) {
    init {
        require(maxScanEntries in 0..MAX_SCAN_ENTRIES_CEILING && maxDocuments in 0..MAX_DOCUMENTS_CEILING &&
            maxScanCompressedBytes in 0..MAX_SCAN_BYTES_CEILING &&
            maxScanDecompressedBytes in 0..MAX_SCAN_BYTES_CEILING &&
            maxTerms in 0..MAX_TERMS_CEILING && maxPostings in 0..MAX_POSTINGS_CEILING &&
            maxTermsPerDocument in 0..MAX_TERMS_PER_DOCUMENT_CEILING &&
            maxDocumentBytes in 0..MAX_DOCUMENT_BYTES_CEILING &&
            maxDocumentPathBytes in 0..MAX_DOCUMENT_PATH_BYTES_CEILING &&
            maxTermBytes in 0..MAX_TERM_BYTES_CEILING &&
            maxSerializedBytes in 0..MAX_SERIALIZED_BYTES_CEILING) {
            "Derived ZIM body index limits are out of range."
        }
    }

    companion object {
        const val MAX_SCAN_ENTRIES_CEILING = 10_000_000L
        const val MAX_SCAN_BYTES_CEILING = 2L * 1024L * MIB
        const val MAX_DOCUMENTS_CEILING = 10_000_000L
        const val MAX_TERMS_CEILING = 10_000_000L
        const val MAX_POSTINGS_CEILING = 50_000_000L
        const val MAX_TERMS_PER_DOCUMENT_CEILING = 1_000_000
        const val MAX_DOCUMENT_BYTES_CEILING = (64L * MIB).toInt()
        const val MAX_DOCUMENT_PATH_BYTES_CEILING = 8_192
        const val MAX_TERM_BYTES_CEILING = ZimBodyTokenizer.MAX_TOKEN_CODEPOINTS * 4
        const val MAX_SERIALIZED_BYTES_CEILING = 256L * MIB
    }
}

/** Why a derived body index is unavailable; never conflated with a completed no-match. */
internal enum class ZimBodyIndexUnavailableReason {
    MISSING, KEY_MISMATCH, CORRUPT, UNSUPPORTED_VERSION, LIMIT_REFUSED, SCAN_REFUSED, CANCELLED, STORE_FAILED
}

internal sealed interface ZimBodyIndexBuildResult {
    data class Published(
        val index: ZimBodyTermIndex,
        val scanSummary: ZimBodyScanSummary
    ) : ZimBodyIndexBuildResult

    data class Unavailable(
        val reason: ZimBodyIndexUnavailableReason,
        val detail: String? = null
    ) : ZimBodyIndexBuildResult
}

internal sealed interface ZimBodyIndexLoadResult {
    data class Available(val index: ZimBodyTermIndex) : ZimBodyIndexLoadResult
    data class Unavailable(
        val reason: ZimBodyIndexUnavailableReason,
        val detail: String? = null
    ) : ZimBodyIndexLoadResult
}

internal sealed interface ZimBodyIndexLookup {
    /** Document paths only. A hit is not evidence and carries no factual claim. */
    data class Hits(val documentIds: List<String>) : ZimBodyIndexLookup

    /** The index loaded and completed, but has no posting for the term. */
    data object CompletedNoMatch : ZimBodyIndexLookup

    data class Unavailable(
        val reason: ZimBodyIndexUnavailableReason,
        val detail: String? = null
    ) : ZimBodyIndexLookup
}

/**
 * Result of a bounded posting lookup. Distinct from [ZimBodyIndexLookup] so
 * a caller choosing the bounded API cannot mistake a truncated prefix for a
 * complete posting list: [Hits.truncated] is true exactly when the index
 * holds further postings for the term beyond the returned prefix.
 */
internal sealed interface ZimBodyIndexBoundedLookup {
    /**
     * Document paths only, in the index's deterministic UTF-8 order.
     * [documentIds] is the prefix of at most the caller-chosen limit;
     * [truncated] is true iff more postings exist beyond that prefix.
     * A hit is not evidence and carries no factual claim.
     */
    data class Hits(
        val documentIds: List<String>,
        val truncated: Boolean
    ) : ZimBodyIndexBoundedLookup

    /** The index loaded and completed, but has no posting for the term. */
    data object CompletedNoMatch : ZimBodyIndexBoundedLookup

    data class Unavailable(
        val reason: ZimBodyIndexUnavailableReason,
        val detail: String? = null
    ) : ZimBodyIndexBoundedLookup
}

/**
 * An immutable, derived term-to-document-path index for one exact archive
 * binding (package ID + content SHA-256 + archive length).
 *
 * This is not source evidence: postings contain only document paths, never
 * body text. A future factual result must re-read the bound source document
 * for the path and use the actual [SourceRef] from that read.
 */
internal class ZimBodyTermIndex internal constructor(
    val packageId: String,
    val sha256: String,
    val archiveBytes: Long,
    val schemaVersion: Int,
    val tokenizerVersion: Int,
    val serializedBytes: Long,
    postings: Map<String, List<String>>
) {
    internal val postingsByTerm: Map<String, List<String>> =
        postings.mapValues { (_, documents) -> documents.toList() }

    val termCount: Int = postingsByTerm.size
    val postingCount: Long = postingsByTerm.values.sumOf { it.size.toLong() }

    /**
     * Looks up one term after normalizing it with the index tokenizer.
     * Input that is not exactly one valid token cannot be in the index and
     * is a completed no-match; callers needing several terms perform one
     * lookup per term. This never refuses for an unavailable index: an
     * already-loaded index is complete and valid by construction.
     *
     * This returns the entire posting list for the term, which a common
     * term can make arbitrarily large. Consumers gathering candidates
     * should prefer [findBounded], which caps the returned paths before
     * materializing them; [find] is retained for existing callers.
     */
    fun find(term: String): ZimBodyIndexLookup {
        val normalized = ZimBodyTokenizer.normalizeTerm(term) ?: return ZimBodyIndexLookup.CompletedNoMatch
        val documents = postingsByTerm[normalized] ?: return ZimBodyIndexLookup.CompletedNoMatch
        return ZimBodyIndexLookup.Hits(documents)
    }

    /**
     * Bounded form of [find]: returns at most [maxDocuments] document paths
     * for one normalized term, selected as the deterministic UTF-8-order
     * prefix of the stored posting list (no scoring or re-ranking), with
     * explicit truncation state. At most [maxDocuments] postings are
     * iterated before the result list is built, so a common term cannot
     * materialize an unbounded candidate list here. [maxDocuments] must
     * be in `1..MAX_BOUNDED_LOOKUP_DOCUMENTS`; the ceiling cannot be
     * bypassed, so no caller can widen this into a full-list copy by
     * supplying an extreme value. Input that is not exactly one valid
     * token, or a term with no postings, is a completed no-match, distinct
     * from truncation and from an unavailable index (see the store-level
     * bounded lookup for the unavailable case).
     */
    fun findBounded(term: String, maxDocuments: Int): ZimBodyIndexBoundedLookup {
        requireBoundedLookupLimit(maxDocuments)
        val normalized = ZimBodyTokenizer.normalizeTerm(term)
            ?: return ZimBodyIndexBoundedLookup.CompletedNoMatch
        val documents = postingsByTerm[normalized]
            ?: return ZimBodyIndexBoundedLookup.CompletedNoMatch
        return boundedPrefix(documents, maxDocuments)
    }

    internal companion object {
        /**
         * Absolute ceiling on document paths one bounded lookup may
         * return. Callers choose their own smaller per-lookup (and, in a
         * future integration, per-archive) cap within this ceiling.
         */
        const val MAX_BOUNDED_LOOKUP_DOCUMENTS = 4096

        internal fun requireBoundedLookupLimit(maxDocuments: Int) {
            require(maxDocuments in 1..MAX_BOUNDED_LOOKUP_DOCUMENTS) {
                "Derived ZIM body index bounded lookup limit must be in 1..$MAX_BOUNDED_LOOKUP_DOCUMENTS."
            }
        }

        /**
         * Testable backing seam for [findBounded]: copies at most
         * [maxDocuments] entries from [documents] in order and reports
         * truncation via one `hasNext` probe, never iterating or copying
         * the remainder of the posting list.
         */
        internal fun boundedPrefix(
            documents: List<String>,
            maxDocuments: Int
        ): ZimBodyIndexBoundedLookup.Hits {
            requireBoundedLookupLimit(maxDocuments)
            val iterator = documents.iterator()
            val selected = ArrayList<String>()
            while (selected.size < maxDocuments && iterator.hasNext()) {
                selected.add(iterator.next())
            }
            return ZimBodyIndexBoundedLookup.Hits(selected, iterator.hasNext())
        }
    }
}

/**
 * Builds, atomically publishes, loads and queries the single cached derived
 * body-term index for an explicitly bound archive.
 *
 * Building is private-by-construction: [ZimBodyScan] visits happen before a
 * scan refusal is known, so postings accumulate only in a bounded in-memory
 * map inside one build call and are discarded whole on any refusal,
 * cancellation or archive failure. Publication is a single atomic rename of
 * a fully synced temporary file, only after the scan has completed and a
 * final cancellation check has passed, so no partial index is ever readable
 * and a failed rebuild leaves any previous complete index untouched. The
 * single cache file is replaced wholesale by the next successful build.
 * Builds are serialized and orphaned temp files are removed before rebuilding.
 * A crash may leave one capped temporary file beside the previous complete
 * index until the next build; temp files cannot accumulate across rebuilds.
 *
 * The caller must supply an already bound archive through
 * `withInstalledArchive`/`BoundZimArchive` with that archive's exact
 * fingerprint, as with [ZimBodyScan]. Cache and index failures are reported
 * as [ZimBodyIndexBuildResult.Unavailable] and cannot affect archive reads,
 * which never consult this store.
 */
internal object ZimBodyTermIndexStore {
    const val SCHEMA_VERSION = 1

    private const val MAGIC = 0x41524B42 // "ARKB"
    private const val INDEX_DIR = "derived-body-index"
    private const val INDEX_FILE = "body-terms.idx"
    private const val MAX_PACKAGE_ID_BYTES = 1024
    private val SHA256 = Regex("[a-f0-9]{64}")

    internal fun indexFile(root: File): File = File(File(root, INDEX_DIR), INDEX_FILE)

    @Synchronized
    fun buildAndPublish(
        root: File,
        bound: BoundZimArchive,
        packageId: String,
        limits: ZimBodyIndexLimits = ZimBodyIndexLimits(),
        isCancelled: () -> Boolean = { Thread.currentThread().isInterrupted },
        onProgress: (ZimBodyScanProgress) -> Unit = {}
    ): ZimBodyIndexBuildResult {
        val source = bound
        val header = try {
            bound.header
        } catch (failure: Exception) {
            return ZimBodyIndexBuildResult.Unavailable(
                ZimBodyIndexUnavailableReason.SCAN_REFUSED, failure.javaClass.simpleName
            )
        }
        val sha256 = bound.fingerprint.sha256
        val archiveBytes = bound.fingerprint.bytes
        if (!validIdentity(packageId, sha256, archiveBytes)) {
            return ZimBodyIndexBuildResult.Unavailable(ZimBodyIndexUnavailableReason.KEY_MISMATCH, "archive identity")
        }
        val packageIdBytes = packageId.toByteArray(Charsets.UTF_8)
        val shaBytes = sha256.toByteArray(Charsets.UTF_8)
        if (packageIdBytes.size > MAX_PACKAGE_ID_BYTES) {
            return ZimBodyIndexBuildResult.Unavailable(ZimBodyIndexUnavailableReason.KEY_MISMATCH, "package identity")
        }
        var estimatedSerializedBytes = headerBytes(packageIdBytes.size, shaBytes.size)
        if (estimatedSerializedBytes > limits.maxSerializedBytes) {
            return ZimBodyIndexBuildResult.Unavailable(
                ZimBodyIndexUnavailableReason.LIMIT_REFUSED, "serialized bytes"
            )
        }
        if (!removeOrphanTemporaryFiles(root)) {
            return ZimBodyIndexBuildResult.Unavailable(
                ZimBodyIndexUnavailableReason.STORE_FAILED, "temporary cleanup"
            )
        }

        val budget = ZimBodyScanBudget(
            limits.maxScanEntries,
            limits.maxScanCompressedBytes,
            limits.maxScanDecompressedBytes,
            isCancelled
        )
        val postings = mutableMapOf<String, MutableSet<String>>()
        var postingCount = 0L
        var documents = 0L
        val scanSummary: ZimBodyScanSummary
        try {
            scanSummary = ZimBodyScan.scan(source, header, packageId, sha256, budget, onProgress) { read ->
                if (read.sourceRef.packageId != packageId || read.sourceRef.revision != sha256) {
                    throw IllegalStateException("Body scan delivered a different archive identity.")
                }
                documents++
                if (documents > limits.maxDocuments) {
                    throw ZimBodyIndexLimitException("documents", limits.maxDocuments, documents - 1, 1)
                }
                if (read.bytes.size > limits.maxDocumentBytes) {
                    throw ZimBodyIndexLimitException(
                        "document bytes", limits.maxDocumentBytes.toLong(), read.bytes.size.toLong(), 1
                    )
                }
                val documentId = read.sourceRef.documentId
                val documentBytes = documentId.toByteArray(Charsets.UTF_8).size
                if (documentBytes > limits.maxDocumentPathBytes) {
                    throw ZimBodyIndexLimitException(
                        "document path bytes", limits.maxDocumentPathBytes.toLong(), documentBytes.toLong(), 1
                    )
                }
                val terms = ZimBodyTokenizer.tokenize(
                    String(read.bytes, Charsets.UTF_8), limits.maxTermsPerDocument
                ) { budget.checkActive() }
                for (term in terms) {
                    val termBytes = term.toByteArray(Charsets.UTF_8).size
                    if (termBytes > limits.maxTermBytes) {
                        throw ZimBodyIndexLimitException(
                            "term bytes", limits.maxTermBytes.toLong(), termBytes.toLong(), 1
                        )
                    }
                    val existing = postings[term]
                    if (existing == null) {
                        if (postings.size.toLong() >= limits.maxTerms) {
                            throw ZimBodyIndexLimitException("terms", limits.maxTerms, postings.size.toLong(), 1)
                        }
                        if (postingCount >= limits.maxPostings) {
                            throw ZimBodyIndexLimitException("postings", limits.maxPostings, postingCount, 1)
                        }
                        val delta = 4L + termBytes + 4L + 4L + documentBytes
                        if (delta > limits.maxSerializedBytes - estimatedSerializedBytes) {
                            throw ZimBodyIndexLimitException(
                                "serialized bytes", limits.maxSerializedBytes, estimatedSerializedBytes, delta
                            )
                        }
                        postings[term] = mutableSetOf(documentId)
                        postingCount++
                        estimatedSerializedBytes += delta
                    } else if (documentId !in existing) {
                        if (postingCount >= limits.maxPostings) {
                            throw ZimBodyIndexLimitException("postings", limits.maxPostings, postingCount, 1)
                        }
                        val delta = 4L + documentBytes
                        if (delta > limits.maxSerializedBytes - estimatedSerializedBytes) {
                            throw ZimBodyIndexLimitException(
                                "serialized bytes", limits.maxSerializedBytes, estimatedSerializedBytes, delta
                            )
                        }
                        existing.add(documentId)
                        postingCount++
                        estimatedSerializedBytes += delta
                    }
                }
                budget.checkActive()
            }
            // Post-scan cancellation gate. Publication repeats this check
            // immediately before the atomic rename, so cancellation arriving
            // during sorting or serialization also blocks publication.
            budget.checkActive()
        } catch (failure: ZimBodyIndexLimitException) {
            return ZimBodyIndexBuildResult.Unavailable(
                ZimBodyIndexUnavailableReason.LIMIT_REFUSED, failure.dimension
            )
        } catch (failure: ZimBodyScanCancelledException) {
            return ZimBodyIndexBuildResult.Unavailable(ZimBodyIndexUnavailableReason.CANCELLED)
        } catch (failure: ZimBodyScanBudgetExceededException) {
            return ZimBodyIndexBuildResult.Unavailable(
                ZimBodyIndexUnavailableReason.SCAN_REFUSED, failure.dimension
            )
        } catch (failure: Exception) {
            return ZimBodyIndexBuildResult.Unavailable(
                ZimBodyIndexUnavailableReason.SCAN_REFUSED, failure.javaClass.simpleName
            )
        }

        val sortedPostings = LinkedHashMap<String, List<String>>(postings.size)
        for (term in postings.keys.sortedWith { a, b -> ZimDirectory.compareUtf8(a, b) }) {
            sortedPostings[term] = postings.getValue(term)
                .sortedWith { a, b -> ZimDirectory.compareUtf8(a, b) }
        }
        val serialized: ByteArray
        try {
            serialized = serialize(packageIdBytes, shaBytes, archiveBytes, sortedPostings, postingCount)
        } catch (failure: Exception) {
            return ZimBodyIndexBuildResult.Unavailable(
                ZimBodyIndexUnavailableReason.STORE_FAILED, failure.javaClass.simpleName
            )
        }
        if (serialized.size.toLong() != estimatedSerializedBytes ||
            serialized.size.toLong() > limits.maxSerializedBytes) {
            return ZimBodyIndexBuildResult.Unavailable(
                ZimBodyIndexUnavailableReason.STORE_FAILED, "serialized size"
            )
        }
        try {
            if (!publishAtomically(root, serialized) { budget.checkActive() }) {
                return ZimBodyIndexBuildResult.Unavailable(ZimBodyIndexUnavailableReason.STORE_FAILED)
            }
        } catch (failure: ZimBodyScanCancelledException) {
            return ZimBodyIndexBuildResult.Unavailable(ZimBodyIndexUnavailableReason.CANCELLED)
        }
        return ZimBodyIndexBuildResult.Published(
            ZimBodyTermIndex(
                packageId, sha256, archiveBytes, SCHEMA_VERSION, ZimBodyTokenizer.VERSION,
                serialized.size.toLong(), sortedPostings
            ),
            scanSummary
        )
    }

    fun load(
        root: File,
        packageId: String,
        sha256: String,
        archiveBytes: Long,
        limits: ZimBodyIndexLimits = ZimBodyIndexLimits()
    ): ZimBodyIndexLoadResult {
        if (!validIdentity(packageId, sha256, archiveBytes)) {
            return ZimBodyIndexLoadResult.Unavailable(
                ZimBodyIndexUnavailableReason.KEY_MISMATCH, "archive identity"
            )
        }
        val file = indexFile(root)
        if (!file.exists()) {
            return ZimBodyIndexLoadResult.Unavailable(ZimBodyIndexUnavailableReason.MISSING)
        }
        if (!file.isFile) {
            return ZimBodyIndexLoadResult.Unavailable(ZimBodyIndexUnavailableReason.CORRUPT, "index path")
        }
        val fileLength = file.length()
        if (fileLength > limits.maxSerializedBytes) {
            return ZimBodyIndexLoadResult.Unavailable(ZimBodyIndexUnavailableReason.CORRUPT, "serialized size")
        }
        return try {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                if (input.readInt() != MAGIC) {
                    return ZimBodyIndexLoadResult.Unavailable(ZimBodyIndexUnavailableReason.CORRUPT, "magic")
                }
                val schemaVersion = input.readInt()
                val tokenizerVersion = input.readInt()
                if (schemaVersion != SCHEMA_VERSION || tokenizerVersion != ZimBodyTokenizer.VERSION) {
                    return ZimBodyIndexLoadResult.Unavailable(
                        ZimBodyIndexUnavailableReason.UNSUPPORTED_VERSION
                    )
                }
                val storedPackageId = decodeUtf8Strict(
                    readLengthPrefixed(input, MAX_PACKAGE_ID_BYTES)
                ) ?: throw CorruptLoadException("package identity encoding")
                val storedSha = decodeUtf8Strict(
                    readLengthPrefixed(input, 64)
                ) ?: throw CorruptLoadException("archive identity encoding")
                if (storedPackageId != packageId || storedSha != sha256) {
                    return ZimBodyIndexLoadResult.Unavailable(ZimBodyIndexUnavailableReason.KEY_MISMATCH)
                }
                if (input.readLong() != archiveBytes) {
                    return ZimBodyIndexLoadResult.Unavailable(ZimBodyIndexUnavailableReason.KEY_MISMATCH)
                }
                val termCount = input.readInt()
                if (termCount < 0 || termCount.toLong() > limits.maxTerms) {
                    throw CorruptLoadException("term count")
                }
                val postingCount = input.readLong()
                if (postingCount < 0L || postingCount > limits.maxPostings) {
                    throw CorruptLoadException("posting count")
                }
                val postings = LinkedHashMap<String, List<String>>()
                var actualPostings = 0L
                var previousTerm: ByteArray? = null
                repeat(termCount) {
                    val termBytes = readLengthPrefixed(input, limits.maxTermBytes)
                    val before = previousTerm
                    if (before != null && compareUnsignedBytes(before, termBytes) >= 0) {
                        throw CorruptLoadException("term order")
                    }
                    val term = decodeUtf8Strict(termBytes) ?: throw CorruptLoadException("term encoding")
                    if (term.isBlank() || ZimBodyTokenizer.normalizeTerm(term) != term) {
                        throw CorruptLoadException("term token")
                    }
                    val documentCount = input.readInt()
                    if (documentCount <= 0 ||
                        documentCount.toLong() > limits.maxPostings - actualPostings) {
                        throw CorruptLoadException("document count")
                    }
                    val documents = mutableListOf<String>()
                    var previousDocument: ByteArray? = null
                    repeat(documentCount) {
                        val documentBytes = readLengthPrefixed(input, limits.maxDocumentPathBytes)
                        val beforeDocument = previousDocument
                        if (beforeDocument != null &&
                            compareUnsignedBytes(beforeDocument, documentBytes) >= 0) {
                            throw CorruptLoadException("document order")
                        }
                        val document = decodeUtf8Strict(documentBytes)
                            ?: throw CorruptLoadException("document encoding")
                        if (document.isBlank()) throw CorruptLoadException("document identity")
                        documents.add(document)
                        previousDocument = documentBytes
                    }
                    actualPostings += documentCount
                    postings[term] = documents
                    previousTerm = termBytes
                }
                if (actualPostings != postingCount) throw CorruptLoadException("posting count")
                if (input.read() != -1) throw CorruptLoadException("trailing data")
                ZimBodyIndexLoadResult.Available(
                    ZimBodyTermIndex(
                        packageId, sha256, archiveBytes, SCHEMA_VERSION, ZimBodyTokenizer.VERSION,
                        fileLength, postings
                    )
                )
            }
        } catch (failure: CorruptLoadException) {
            ZimBodyIndexLoadResult.Unavailable(
                ZimBodyIndexUnavailableReason.CORRUPT, failure.message
            )
        } catch (failure: EOFException) {
            ZimBodyIndexLoadResult.Unavailable(ZimBodyIndexUnavailableReason.CORRUPT, "truncated index")
        } catch (failure: IOException) {
            ZimBodyIndexLoadResult.Unavailable(
                ZimBodyIndexUnavailableReason.CORRUPT, failure.javaClass.simpleName
            )
        } catch (failure: Exception) {
            ZimBodyIndexLoadResult.Unavailable(
                ZimBodyIndexUnavailableReason.CORRUPT, failure.javaClass.simpleName
            )
        }
    }

    /** Loads the cached index for the exact binding; any load failure is unavailable, never a no-match. */
    fun lookup(
        root: File,
        packageId: String,
        sha256: String,
        archiveBytes: Long,
        term: String,
        limits: ZimBodyIndexLimits = ZimBodyIndexLimits()
    ): ZimBodyIndexLookup = when (val loaded = load(root, packageId, sha256, archiveBytes, limits)) {
        is ZimBodyIndexLoadResult.Available -> loaded.index.find(term)
        is ZimBodyIndexLoadResult.Unavailable -> ZimBodyIndexLookup.Unavailable(loaded.reason, loaded.detail)
    }

    /**
     * Bounded form of [lookup] for candidate gathering: loads the cached
     * index for the exact binding and returns at most [maxDocuments]
     * paths via [ZimBodyTermIndex.findBounded]. The limit is validated
     * before any store access, so an invalid limit fails fast and cannot
     * be used to widen the lookup into a full posting-list copy. Any load
     * failure is unavailable, never a completed no-match or a truncated
     * prefix.
     */
    fun lookupBounded(
        root: File,
        packageId: String,
        sha256: String,
        archiveBytes: Long,
        term: String,
        maxDocuments: Int,
        limits: ZimBodyIndexLimits = ZimBodyIndexLimits()
    ): ZimBodyIndexBoundedLookup {
        ZimBodyTermIndex.requireBoundedLookupLimit(maxDocuments)
        return when (val loaded = load(root, packageId, sha256, archiveBytes, limits)) {
            is ZimBodyIndexLoadResult.Available -> loaded.index.findBounded(term, maxDocuments)
            is ZimBodyIndexLoadResult.Unavailable ->
                ZimBodyIndexBoundedLookup.Unavailable(loaded.reason, loaded.detail)
        }
    }

    private class CorruptLoadException(detail: String) : Exception(detail)

    private fun validIdentity(packageId: String, sha256: String, archiveBytes: Long): Boolean =
        packageId.isNotBlank() && archiveBytes > 0 && SHA256.matches(sha256)

    private fun headerBytes(packageIdBytes: Int, shaBytes: Int): Long =
        4L + 4L + 4L + 4L + packageIdBytes + 4L + shaBytes + 8L + 4L + 8L

    private fun serialize(
        packageIdBytes: ByteArray,
        shaBytes: ByteArray,
        archiveBytes: Long,
        sortedPostings: Map<String, List<String>>,
        postingCount: Long
    ): ByteArray {
        val output = ByteArrayOutputStream()
        DataOutputStream(BufferedOutputStream(output)).use { data ->
            data.writeInt(MAGIC)
            data.writeInt(SCHEMA_VERSION)
            data.writeInt(ZimBodyTokenizer.VERSION)
            data.writeInt(packageIdBytes.size)
            data.write(packageIdBytes)
            data.writeInt(shaBytes.size)
            data.write(shaBytes)
            data.writeLong(archiveBytes)
            data.writeInt(sortedPostings.size)
            data.writeLong(postingCount)
            for ((term, documents) in sortedPostings) {
                val termBytes = term.toByteArray(Charsets.UTF_8)
                data.writeInt(termBytes.size)
                data.write(termBytes)
                data.writeInt(documents.size)
                for (document in documents) {
                    val documentBytes = document.toByteArray(Charsets.UTF_8)
                    data.writeInt(documentBytes.size)
                    data.write(documentBytes)
                }
            }
            data.flush()
        }
        return output.toByteArray()
    }

    private fun publishAtomically(root: File, bytes: ByteArray, checkActive: () -> Unit): Boolean {
        var temporary: File? = null
        try {
            val directory = File(root, INDEX_DIR)
            require(directory.exists() || directory.mkdirs()) { "Derived body index directory is unavailable." }
            temporary = File(directory, INDEX_FILE + ".tmp-" + UUID.randomUUID().toString())
            FileOutputStream(temporary).use { output ->
                output.write(bytes)
                output.flush()
                output.fd.sync()
            }
            // Last cancellation gate, immediately before the rename that
            // makes this index readable.
            checkActive()
            Files.move(
                temporary.toPath(), indexFile(root).toPath(),
                StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE
            )
            temporary = null
            return true
        } catch (failure: ZimBodyScanCancelledException) {
            throw failure
        } catch (failure: Exception) {
            return false
        } finally {
            temporary?.delete()
        }
    }

    /**
     * A process may die before the atomic rename and leave its private temp
     * file behind. Builds are serialized in-process; remove only our own
     * reserved temp-name pattern before starting the next one.
     */
    private fun removeOrphanTemporaryFiles(root: File): Boolean {
        val directory = File(root, INDEX_DIR)
        if (!directory.exists()) return true
        if (!directory.isDirectory) return false
        val temporaryFiles = directory.listFiles { file ->
            file.isFile && file.name.startsWith(INDEX_FILE + ".tmp-")
        } ?: return false
        return temporaryFiles.all { it.delete() }
    }

    private fun readLengthPrefixed(input: DataInputStream, maxBytes: Int): ByteArray {
        val length = input.readInt()
        if (length <= 0 || length > maxBytes) throw CorruptLoadException("field length")
        return ByteArray(length).also { input.readFully(it) }
    }

    private fun decodeUtf8Strict(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    } catch (failure: CharacterCodingException) {
        null
    }

    private fun compareUnsignedBytes(a: ByteArray, b: ByteArray): Int {
        val shared = minOf(a.size, b.size)
        for (index in 0 until shared) {
            val difference = (a[index].toInt() and 0xff) - (b[index].toInt() and 0xff)
            if (difference != 0) return difference
        }
        return a.size - b.size
    }
}
