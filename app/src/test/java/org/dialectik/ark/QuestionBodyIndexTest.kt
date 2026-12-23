package org.dialectik.ark

import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/**
 * Ask ARK body-index tier integration over generated bound archives.
 *
 * Genuine-index tests build the derived index with
 * [ZimBodyTermIndexStore.buildAndPublish] from the same bound archive used
 * for searching. Crafted-index tests write a store file for the exact
 * binding (real load path, [ZimBodyTermIndexStore.load]) so postings can
 * name paths a genuine scan would never emit (missing, redirect and
 * non-content entries); a posting only ever becomes an excerpt after the
 * bound archive entry is resolved and read.
 */
class QuestionBodyIndexTest {
    @get:Rule val storage = TemporaryFolder()

    private data class Spec(
        val path: String,
        val body: ByteArray? = null,
        val mime: Int = 0,
        val redirectTarget: String? = null
    )

    // ---- genuine index: second tier fills remaining slots, real SourceRefs ----

    @Test fun bodyCandidatesFillRemainingSlotsAfterTitlePathWithRealSourceRefs() {
        val data = archive(
            listOf(
                Spec("water-guide", "Boil the water before drinking it.".toByteArray()),
                Spec("storage", "Keep water stored safely indoors.".toByteArray()),
                Spec("alpha", "Unrelated filler text.".toByteArray())
            )
        )
        val bound = boundFor(data)
        val root = storage.newFolder("genuine-fill")
        published(build(root, bound))

        val result = search(bound, root, "water", listOf("water"), 3)

        assertEquals(QuestionBodyIndexStatus.COMPLETED_WITH_HITS, result.bodyIndexStatus)
        assertTrue(result.problems.isEmpty().toString(), result.problems.isEmpty())
        assertEquals(listOf("water-guide", "storage"), result.excerpts.map { it.source.documentId })
        assertEquals(listOf(false, true), result.excerpts.map { it.foundViaBodyIndex })
        val storageExcerpt = result.excerpts[1]
        assertEquals("Keep water stored safely indoors.", storageExcerpt.text)
        // The SourceRef is the actual bound read of the resolved entry:
        // blob 1 in the single generated cluster (alpha=0, storage=1, water-guide=2).
        assertEquals(
            SourceRef(PACKAGE_ID, "storage", bound.fingerprint.sha256, "cluster:0/blob:1"),
            storageExcerpt.source
        )
        assertEquals(
            SourceRef(PACKAGE_ID, "water-guide", bound.fingerprint.sha256, "cluster:0/blob:2"),
            result.excerpts[0].source
        )
    }

    @Test fun truncatedIndexRetainsTitleResultsAndReportsTruncatedState() {
        val specs = listOf(Spec("water-guide", "Guide water text.".toByteArray())) +
            (0..32).map { index -> Spec("s-%02d".format(index), "water text $index".toByteArray()) }
        val bound = boundFor(archive(specs))
        val root = storage.newFolder("genuine-truncated")
        published(build(root, bound))

        // 34 genuine postings for "water" (s-00..s-32, water-guide); the bounded
        // lookup returns the first 32 in stored order and reports truncation.
        val result = search(bound, root, "water", listOf("water"), 3)

        assertEquals(QuestionBodyIndexStatus.TRUNCATED, result.bodyIndexStatus)
        assertTrue(result.problems.isEmpty().toString(), result.problems.isEmpty())
        assertEquals(listOf("water-guide", "s-00", "s-01"), result.excerpts.map { it.source.documentId })
        assertEquals(listOf(false, true, true), result.excerpts.map { it.foundViaBodyIndex })
    }

    @Test fun completedNoMatchAddsNothingAndIsNotReportedAsProblem() {
        val bound = boundFor(
            archive(
                listOf(
                    Spec("alpha", "hello world today".toByteArray()),
                    Spec("beta", "plain text only".toByteArray())
                )
            )
        )
        val root = storage.newFolder("genuine-no-match")
        published(build(root, bound))

        val result = search(bound, root, "zebra", listOf("zebra"), 3)

        assertEquals(QuestionBodyIndexStatus.COMPLETED_NO_MATCH, result.bodyIndexStatus)
        assertTrue(result.excerpts.isEmpty())
        assertTrue(result.problems.isEmpty().toString(), result.problems.isEmpty())
    }

    @Test fun unicodeQuestionTokensUseTheSameTokenizerAsIndexedBodyText() {
        val bound = boundFor(archive(listOf(Spec("guide", "İstanbul has useful local water guidance.".toByteArray()))))
        val root = storage.newFolder("unicode-query")
        published(build(root, bound))

        val terms = QuestionRetriever.tokens("İSTANBUL")
        val result = search(bound, root, "İSTANBUL", terms, 3)

        assertEquals(listOf("istanbul"), terms)
        assertEquals(QuestionBodyIndexStatus.COMPLETED_WITH_HITS, result.bodyIndexStatus)
        assertEquals(listOf("guide"), result.excerpts.map { it.source.documentId })
        assertTrue(result.excerpts.single().foundViaBodyIndex)
        assertEquals(bound.fingerprint.sha256, result.excerpts.single().source.revision)
    }

    // ---- not-built: title/path results retained without a false read failure ----

    @Test fun missingIndexRetainsTitleResultsAndReportsNotBuiltWithoutReadFailure() {
        val bound = boundFor(
            archive(
                listOf(
                    Spec("water-guide", "Boil water slowly.".toByteArray()),
                    Spec("storage", "water stored safely".toByteArray())
                )
            )
        )
        val root = storage.newFolder("missing-index")

        val direct = search(bound, root, "water", listOf("water"), 3)
        assertEquals(QuestionBodyIndexStatus.NOT_BUILT, direct.bodyIndexStatus)
        assertEquals(listOf("water-guide"), direct.excerpts.map { it.source.documentId })
        assertEquals(listOf(false), direct.excerpts.map { it.foundViaBodyIndex })
        assertTrue(direct.problems.isEmpty().toString(), direct.problems.isEmpty())

        val retrieval = QuestionRetriever.retrieve(
            "water",
            listOf(
                QuestionArchive("Pack") { fullQuery, terms ->
                    QuestionRetriever.searchArchive(
                        bound, bound.header, PACKAGE_ID, bound.fingerprint.sha256,
                        fullQuery, terms, 3, boundArchive = bound, bodyIndexRoot = root
                    )
                }
            )
        )
        assertEquals(listOf("water-guide"), retrieval.excerpts.map { it.source.documentId })
        assertTrue(retrieval.unavailable.isEmpty().toString(), retrieval.unavailable.isEmpty())
        assertEquals(
            listOf("Pack" to QuestionBodyIndexStatus.NOT_BUILT),
            retrieval.archiveBodyIndexStatuses
        )
        val noTitleMatch = QuestionRetriever.retrieve(
            "zxqvbnkj",
            listOf(
                QuestionArchive("Pack") { fullQuery, terms ->
                    QuestionRetriever.searchArchive(
                        bound, bound.header, PACKAGE_ID, bound.fingerprint.sha256,
                        fullQuery, terms, 3, boundArchive = bound, bodyIndexRoot = root
                    )
                }
            )
        )
        assertTrue(noTitleMatch.excerpts.isEmpty())
        assertTrue(noTitleMatch.unavailable.isEmpty())
        assertEquals(
            listOf("Pack" to QuestionBodyIndexStatus.NOT_BUILT),
            noTitleMatch.archiveBodyIndexStatuses
        )
        assertEquals(NoEvidenceKind.INDEX_NOT_BUILT, DraftEvidenceGate.noEvidenceState(noTitleMatch)?.kind)
    }

    // ---- exact binding: package + SHA-256 + byte length ----

    @Test fun shaMismatchAgainstStoredIndexIsUnavailableAndYieldsNoBodyExcerpts() {
        val boundA = boundFor(
            archive(
                listOf(
                    Spec("water-guide", "Guide alpha body.".toByteArray()),
                    Spec("storage", "water alpha storage".toByteArray())
                )
            )
        )
        val root = storage.newFolder("bound-a")
        published(build(root, boundA))
        val boundB = boundFor(
            archive(
                listOf(
                    Spec("water-guide", "Guide bravo body differs.".toByteArray()),
                    Spec("storage", "water bravo storage".toByteArray())
                )
            )
        )
        assertTrue(boundA.fingerprint.sha256 != boundB.fingerprint.sha256)

        val result = search(boundB, root, "water", listOf("water"), 3)

        assertEquals(QuestionBodyIndexStatus.UNAVAILABLE, result.bodyIndexStatus)
        assertEquals(listOf("Article text index unavailable (KEY_MISMATCH)."), result.problems)
        assertEquals(listOf("water-guide"), result.excerpts.map { it.source.documentId })
        assertTrue(result.excerpts.none { it.foundViaBodyIndex })
        assertEquals("Guide bravo body differs.", result.excerpts.single().text)
    }

    @Test fun byteLengthMismatchAloneIsUnavailable() {
        val bound = boundFor(
            archive(
                listOf(
                    Spec("water-guide", "Guide body text.".toByteArray()),
                    Spec("storage", "water storage body".toByteArray())
                )
            )
        )
        val root = storage.newFolder("length-mismatch")
        writeCraftedIndex(root, bound, mapOf("water" to listOf("storage")), archiveBytes = bound.fingerprint.bytes + 1)

        val result = search(bound, root, "water", listOf("water"), 3)

        assertEquals(QuestionBodyIndexStatus.UNAVAILABLE, result.bodyIndexStatus)
        assertTrue(result.problems.any { it.contains("(KEY_MISMATCH)") }.toString(), result.problems.any { it.contains("(KEY_MISMATCH)") })
        assertEquals(listOf("water-guide"), result.excerpts.map { it.source.documentId })
    }

    @Test fun packageMismatchAndRevisionMismatchAreUnavailableWithoutHidingTitleResults() {
        val bound = boundFor(
            archive(
                listOf(
                    Spec("water-guide", "Guide body text.".toByteArray()),
                    Spec("storage", "water storage body".toByteArray())
                )
            )
        )
        val root = storage.newFolder("package-mismatch")
        published(build(root, bound))

        val wrongPackage = search(bound, root, "water", listOf("water"), 3, packageId = "kiwix.other")
        assertEquals(QuestionBodyIndexStatus.UNAVAILABLE, wrongPackage.bodyIndexStatus)
        assertTrue(wrongPackage.problems.any { it.contains("(KEY_MISMATCH)") })
        assertEquals(listOf("water-guide"), wrongPackage.excerpts.map { it.source.documentId })

        val wrongRevision = search(
            bound, root, "water", listOf("water"), 3, revision = "f".repeat(64)
        )
        assertEquals(QuestionBodyIndexStatus.UNAVAILABLE, wrongRevision.bodyIndexStatus)
        assertEquals(listOf("Article text index unavailable: archive binding mismatch."), wrongRevision.problems)
        assertEquals(listOf("water-guide"), wrongRevision.excerpts.map { it.source.documentId })
        assertTrue(wrongRevision.excerpts.none { it.foundViaBodyIndex })
    }

    // ---- attempts bound: title tier first, body only with remaining attempts ----

    @Test fun resolveReadAttemptsAreBoundedByLimitAcrossBothTiers() {
        val bound = boundFor(
            archive(
                listOf(
                    Spec("water-a", "Water A readable text.".toByteArray()),
                    Spec("water-b", byteArrayOf(0x61, 0x00, 0x62)),
                    Spec("water-c", "Water C readable text.".toByteArray()),
                    Spec("storage", "water in storage text".toByteArray())
                )
            )
        )
        val root = storage.newFolder("attempts-bound")
        published(build(root, bound))

        // Limit 2: water-a succeeds (attempt 1), water-b is unreadable text
        // (attempt 2). The attempt budget is spent, so neither the deeper
        // title candidate water-c nor the body candidate storage is read.
        val result = search(bound, root, "water", listOf("water"), 2)

        assertEquals(listOf("water-a"), result.excerpts.map { it.source.documentId })
        assertTrue(result.excerpts.none { it.foundViaBodyIndex })
        assertTrue(result.problems.any { it.contains("water-b") && it.contains("not readable text") })
        assertEquals(QuestionBodyIndexStatus.NOT_ATTEMPTED, result.bodyIndexStatus)
    }

    @Test fun spentTitleAttemptBudgetDoesNotLoadOrReportMissingBodyIndex() {
        val bound = boundFor(archive(listOf(Spec("water-guide", "Readable water guidance.".toByteArray()))))
        val missingRoot = storage.newFolder("skip-unneeded-body-index")

        val result = search(bound, missingRoot, "water", listOf("water"), 1)

        assertEquals(QuestionBodyIndexStatus.NOT_ATTEMPTED, result.bodyIndexStatus)
        assertEquals(listOf("water-guide"), result.excerpts.map { it.source.documentId })
        assertTrue(result.problems.isEmpty())
    }

    // ---- crafted store: multi-term dedupe/order and caps ----

    @Test fun multiTermDedupeInsertionOrderPerTermCapAndAggregateCap() {
        val specs = (0..39).map { index -> Spec("a-%02d".format(index), "Readable body a$index.".toByteArray()) } +
            (0..39).map { index -> Spec("b-%02d".format(index), "Readable body b$index.".toByteArray()) } +
            (0..31).map { index -> Spec("c-%02d".format(index), "Readable body c$index.".toByteArray()) }
        val bound = boundFor(archive(specs))
        val root = storage.newFolder("multi-term")
        writeCraftedIndex(
            root, bound,
            mapOf(
                "alpha" to (0..39).map { index -> "a-%02d".format(index) },
                "beta" to (16..31).map { index -> "a-%02d".format(index) } +
                    (0..39).map { index -> "b-%02d".format(index) },
                "gamma" to (0..31).map { index -> "c-%02d".format(index) }
            )
        )

        val result = search(bound, root, "alpha beta gamma", listOf("alpha", "beta", "gamma"), 100)

        // alpha: first 32 postings (per-term cap). beta: overlap deduped, then
        // b-00..b-15. gamma: c-00..c-15 fills the 64-path aggregate cap.
        val expected = (0..31).map { "a-%02d".format(it) } +
            (0..15).map { "b-%02d".format(it) } +
            (0..15).map { "c-%02d".format(it) }
        assertEquals(QuestionBodyIndexStatus.TRUNCATED, result.bodyIndexStatus)
        assertTrue(result.problems.isEmpty().toString(), result.problems.isEmpty())
        assertEquals(expected, result.excerpts.map { it.source.documentId })
        assertEquals(64, result.excerpts.size)
        assertTrue(result.excerpts.all { it.foundViaBodyIndex })
        assertEquals("Readable body a0.", result.excerpts.first().text)
        assertEquals("Readable body c15.", result.excerpts.last().text)
    }

    @Test fun onlyFirstEightDistinctTermsAreQueried() {
        val bound = boundFor(
            archive(
                listOf(
                    Spec("tdoc", "First term document body.".toByteArray()),
                    Spec("tdoc2", "Ninth term document body.".toByteArray())
                )
            )
        )
        val root = storage.newFolder("eight-terms")
        writeCraftedIndex(
            root, bound,
            mapOf(
                "term00" to listOf("tdoc"),
                "term09" to listOf("tdoc2")
            )
        )
        val terms = (0..9).map { index -> "term%02d".format(index) }

        val result = search(bound, root, "term00 term09", terms, 3)

        assertEquals(listOf("tdoc"), result.excerpts.map { it.source.documentId })
        assertEquals(QuestionBodyIndexStatus.COMPLETED_WITH_HITS, result.bodyIndexStatus)
    }

    // ---- crafted store: rejected paths, redirects, non-content ----

    @Test fun invalidRedirectAndNonContentPostingsNeverBecomeExcerpts() {
        val bound = boundFor(
            archive(
                listOf(
                    Spec("gone", mime = 0xfffd),
                    Spec("linkdoc", mime = 0xfffe),
                    Spec("loop", mime = 0xffff, redirectTarget = "loop"),
                    Spec("old-target", mime = 0xffff, redirectTarget = "targetdoc"),
                    Spec("redirect-dead", mime = 0xffff, redirectTarget = "linkdoc"),
                    Spec("targetdoc", "Target document body text.".toByteArray()),
                    Spec("water-guide", "Guide body text.".toByteArray())
                )
            )
        )
        val root = storage.newFolder("rejected-paths")
        writeCraftedIndex(
            root, bound,
            mapOf(
                "water" to listOf(
                    "gone", "linkdoc", "loop", "no-such-doc",
                    "old-target", "redirect-dead", "targetdoc"
                )
            )
        )

        val result = search(bound, root, "water", listOf("water"), 10)

        assertEquals(QuestionBodyIndexStatus.COMPLETED_WITH_HITS, result.bodyIndexStatus)
        assertEquals(listOf("water-guide", "targetdoc"), result.excerpts.map { it.source.documentId })
        assertEquals(listOf(false, true), result.excerpts.map { it.foundViaBodyIndex })
        val target = result.excerpts.single { it.foundViaBodyIndex }
        assertEquals("Target document body text.", target.text)
        // Resolved entry read (targetdoc is blob 0), not the redirect path.
        assertEquals(
            SourceRef(PACKAGE_ID, "targetdoc", bound.fingerprint.sha256, "cluster:0/blob:0"),
            target.source
        )
        for (rejected in listOf("gone", "linkdoc", "loop", "no-such-doc", "redirect-dead")) {
            assertTrue(
                "expected a problem for $rejected but was ${result.problems}",
                result.problems.any { it.contains(rejected) }
            )
        }
        assertTrue(result.excerpts.none { it.source.documentId == "old-target" })
    }

    // ---- opt-in seam states ----

    @Test fun missingBoundOrRootIsNotAttemptedOrExplicitlyUnavailable() {
        val bound = boundFor(
            archive(
                listOf(
                    Spec("water-guide", "Guide body text.".toByteArray()),
                    Spec("storage", "water storage body".toByteArray())
                )
            )
        )
        val root = storage.newFolder("seam-states")
        published(build(root, bound))

        val neither = search(bound, null, "water", listOf("water"), 3, boundArchive = null)
        assertEquals(QuestionBodyIndexStatus.NOT_ATTEMPTED, neither.bodyIndexStatus)
        assertEquals(listOf("water-guide"), neither.excerpts.map { it.source.documentId })
        assertTrue(neither.problems.isEmpty().toString(), neither.problems.isEmpty())

        val boundOnly = search(bound, null, "water", listOf("water"), 3)
        assertEquals(QuestionBodyIndexStatus.UNAVAILABLE, boundOnly.bodyIndexStatus)
        assertEquals(listOf("Article text index unavailable: index binding incomplete."), boundOnly.problems)
        assertEquals(listOf("water-guide"), boundOnly.excerpts.map { it.source.documentId })

        val rootOnly = search(bound, root, "water", listOf("water"), 3, boundArchive = null)
        assertEquals(QuestionBodyIndexStatus.UNAVAILABLE, rootOnly.bodyIndexStatus)
        assertEquals(listOf("Article text index unavailable: index binding incomplete."), rootOnly.problems)
        assertEquals(listOf("water-guide"), rootOnly.excerpts.map { it.source.documentId })
    }

    // ---- retrieve(): tier precedence over the legacy title ranking ----

    @Test fun retrieveKeepsTitleTierBeforeBodyTierAndPropagatesStatuses() {
        val sha = "a".repeat(64)
        val bodyExcerpt = RetrievedExcerpt(
            "Water storage handbook", SourceRef("pack.body", "bodydoc", sha, "cluster:0/blob:0"),
            "body text", true
        )
        val titleExcerpt = RetrievedExcerpt(
            "Zebra", SourceRef("pack.title", "titledoc", sha, "cluster:0/blob:0"), "title text"
        )
        val retrieval = QuestionRetriever.retrieve(
            "water storage",
            listOf(
                QuestionArchive("BodyPack") { _, _ ->
                    ArchiveSearchResult(
                        listOf(bodyExcerpt), emptyList(), QuestionBodyIndexStatus.COMPLETED_WITH_HITS
                    )
                },
                QuestionArchive("TitlePack") { _, _ ->
                    ArchiveSearchResult(listOf(titleExcerpt))
                }
            )
        )

        // The legacy ranking alone would put the body excerpt first (its title
        // contains both question terms); tier precedence overrides that.
        assertEquals(listOf("titledoc", "bodydoc"), retrieval.excerpts.map { it.source.documentId })
        assertEquals(
            listOf(
                "BodyPack" to QuestionBodyIndexStatus.COMPLETED_WITH_HITS,
                "TitlePack" to QuestionBodyIndexStatus.NOT_ATTEMPTED
            ),
            retrieval.archiveBodyIndexStatuses
        )
        assertTrue(retrieval.unavailable.isEmpty())
    }

    // ---- helpers ----

    private fun search(
        bound: BoundZimArchive,
        root: File?,
        fullQuery: String,
        terms: List<String>,
        limit: Int,
        packageId: String = PACKAGE_ID,
        revision: String? = null,
        boundArchive: BoundZimArchive? = bound
    ): ArchiveSearchResult = QuestionRetriever.searchArchive(
        bound, bound.header, packageId, revision ?: bound.fingerprint.sha256,
        fullQuery, terms, limit, boundArchive = boundArchive, bodyIndexRoot = root
    )

    private fun published(result: ZimBodyIndexBuildResult): ZimBodyIndexBuildResult.Published {
        assertTrue("expected Published but was $result", result is ZimBodyIndexBuildResult.Published)
        return result as ZimBodyIndexBuildResult.Published
    }

    private fun build(root: File, bound: BoundZimArchive): ZimBodyIndexBuildResult =
        ZimBodyTermIndexStore.buildAndPublish(root, bound, PACKAGE_ID)

    private fun source(data: ByteArray) = RandomAccessSource { position, destination ->
        if (position < 0 || position >= data.size) -1 else {
            val count = minOf(destination.size, data.size - position.toInt())
            data.copyInto(destination, 0, position.toInt(), position.toInt() + count)
            count
        }
    }

    private fun boundFor(data: ByteArray): BoundZimArchive = BoundZimArchive.open(source(data))

    /**
     * Writes a store file for the exact binding with the given postings,
     * using the production serialization layout so the real strict loader
     * ([ZimBodyTermIndexStore.load]) validates it. Terms and documents are
     * stored in deterministic UTF-8 order, as a genuine build stores them.
     */
    private fun writeCraftedIndex(
        root: File,
        bound: BoundZimArchive,
        postings: Map<String, List<String>>,
        archiveBytes: Long = bound.fingerprint.bytes
    ) {
        val byUtf8 = Comparator<String> { a, b -> ZimDirectory.compareUtf8(a, b) }
        val sortedPostings = postings.entries
            .sortedBy { it.key }
            .associate { (term, documents) -> term to documents.sortedWith(byUtf8) }
            .entries
            .sortedWith(Comparator { a, b -> byUtf8.compare(a.key, b.key) })
        val totalPostings = sortedPostings.sumOf { it.value.size }.toLong()
        val directory = File(root, "derived-body-index").apply { mkdirs() }
        DataOutputStream(FileOutputStream(File(directory, "body-terms.idx"))).use { data ->
            data.writeInt(0x41524B42)
            data.writeInt(ZimBodyTermIndexStore.SCHEMA_VERSION)
            data.writeInt(ZimBodyTokenizer.VERSION)
            val packageBytes = PACKAGE_ID.toByteArray(Charsets.UTF_8)
            data.writeInt(packageBytes.size)
            data.write(packageBytes)
            val shaBytes = bound.fingerprint.sha256.toByteArray(Charsets.UTF_8)
            data.writeInt(shaBytes.size)
            data.write(shaBytes)
            data.writeLong(archiveBytes)
            data.writeInt(sortedPostings.size)
            data.writeLong(totalPostings)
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
    }

    /**
     * Generated valid ZIM fixture: entries in (namespace, UTF-8 path) order
     * in one uncompressed cluster, modern header (no legacy title table).
     * Content entries take the next cluster blob in entry order; redirect,
     * link-target and deleted entries mirror the production record kinds.
     */
    private fun archive(specs: List<Spec>): ByteArray {
        val ordered = specs.sortedWith(Comparator { a, b -> ZimDirectory.compareUtf8(a.path, b.path) })
        val indexByPath = ordered.withIndex().associate { (index, spec) -> spec.path to index.toLong() }
        val blobIndexByPath = mutableMapOf<String, Int>()
        val bodies = mutableListOf<ByteArray>()
        for (spec in ordered) {
            if (spec.mime == 0) {
                blobIndexByPath[spec.path] = bodies.size
                bodies.add(checkNotNull(spec.body) { "Content spec ${spec.path} needs a body." })
            }
        }
        val urlPointerPosition = 80L
        val clusterPointerPosition = urlPointerPosition + 8L * ordered.size
        val mimeListPosition = clusterPointerPosition + 8L
        var recordPosition = mimeListPosition + 8L
        val recordPositions = ordered.map { spec ->
            val position = recordPosition
            val fixed = if (spec.mime == 0) 16L else 12L
            recordPosition += fixed + spec.path.toByteArray(Charsets.UTF_8).size + 1 +
                spec.path.toByteArray(Charsets.UTF_8).size + 1
            position
        }
        val clusterStart = recordPosition.toInt()
        val firstOffset = 4 * (bodies.size + 1)
        val clusterBody = ByteArray(firstOffset + bodies.sumOf { it.size })
        val clusterBuffer = ByteBuffer.wrap(clusterBody).order(ByteOrder.LITTLE_ENDIAN)
        var blobPosition = firstOffset
        bodies.forEachIndexed { index, body ->
            clusterBuffer.putInt(index * 4, blobPosition)
            body.copyInto(clusterBody, blobPosition)
            blobPosition += body.size
        }
        clusterBuffer.putInt(bodies.size * 4, blobPosition)
        val checksumPosition = clusterStart + 1L + clusterBody.size
        val data = ByteArray((checksumPosition + 16L).toInt())
        val bytes = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putInt(0, 0x044d495a)
        bytes.putShort(4, 6)
        bytes.putShort(6, 0)
        bytes.putInt(24, ordered.size)
        bytes.putInt(28, 1)
        bytes.putLong(32, urlPointerPosition)
        bytes.putLong(40, -1L)
        bytes.putLong(48, clusterPointerPosition)
        bytes.putLong(56, mimeListPosition)
        bytes.putLong(72, checksumPosition)
        ordered.forEachIndexed { index, _ ->
            bytes.putLong((urlPointerPosition + 8L * index).toInt(), recordPositions[index])
        }
        bytes.putLong(clusterPointerPosition.toInt(), clusterStart.toLong())
        ordered.forEachIndexed { index, spec ->
            val at = recordPositions[index].toInt()
            bytes.putShort(at, spec.mime.toShort())
            data[at + 2] = 0
            data[at + 3] = 'C'.code.toByte()
            val pathStart = if (spec.mime == 0) {
                bytes.putInt(at + 8, 0)
                bytes.putInt(at + 12, checkNotNull(blobIndexByPath[spec.path]))
                at + 16
            } else {
                if (spec.mime == 0xffff) {
                    val target = checkNotNull(spec.redirectTarget) { "Redirect spec ${spec.path} needs a target." }
                    bytes.putInt(at + 8, checkNotNull(indexByPath[target]).toInt())
                }
                at + 12
            }
            val pathBytes = spec.path.toByteArray(Charsets.UTF_8)
            pathBytes.copyInto(data, pathStart)
            pathBytes.copyInto(data, pathStart + pathBytes.size + 1)
        }
        data[clusterStart] = 1
        clusterBody.copyInto(data, clusterStart + 1)
        return data
    }

    private companion object {
        const val PACKAGE_ID = "kiwix.test"
    }
}
