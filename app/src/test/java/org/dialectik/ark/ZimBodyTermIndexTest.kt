package org.dialectik.ark

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ZimBodyTermIndexTest {
    @get:Rule val storage = TemporaryFolder()

    // ---- deterministic tokenizer ----

    @Test fun tokenizeUsesDeterministicUnicodeRunsAndSeparators() {
        val tokens = ZimBodyTokenizer.tokenize("Hello, HELLO world! don't café_naïve123 x abc 12345")
        assertEquals(listOf("hello", "world", "don", "café", "naïve123", "abc", "12345"), tokens.toList())
        assertEquals(listOf("äö", "ümläut"), ZimBodyTokenizer.tokenize("ÄÖ ÜMLÄUT").toList())
    }

    @Test fun tokenizeSkipsSingleCodePointAndOverlongRunsWithoutTruncating() {
        val exactlyMax = "y".repeat(ZimBodyTokenizer.MAX_TOKEN_CODEPOINTS)
        val overlong = "x".repeat(ZimBodyTokenizer.MAX_TOKEN_CODEPOINTS + 1)
        val tokens = ZimBodyTokenizer.tokenize("a ab $exactlyMax $overlong xy")
        assertEquals(listOf("ab", exactlyMax, "xy"), tokens.toList())
    }

    @Test fun normalizeTermAcceptsExactlyOneValidToken() {
        assertEquals("hello", ZimBodyTokenizer.normalizeTerm(" HELLO! "))
        assertEquals("café", ZimBodyTokenizer.normalizeTerm("café"))
        assertEquals(null, ZimBodyTokenizer.normalizeTerm("hello world"))
        assertEquals(null, ZimBodyTokenizer.normalizeTerm("x"))
        assertEquals(null, ZimBodyTokenizer.normalizeTerm("x".repeat(65)))
        assertEquals(null, ZimBodyTokenizer.normalizeTerm("!!"))
        assertEquals(null, ZimBodyTokenizer.normalizeTerm("hello ".repeat(1_000)))
        assertEquals(null, ZimBodyTokenizer.normalizeTerm("x".repeat(ZimBodyTokenizer.MAX_QUERY_UTF16_UNITS + 1)))
    }

    @Test fun tokenizeDistinctCapRefusesOnlyNewTerms() {
        assertEquals(setOf("hello"), ZimBodyTokenizer.tokenize("hello hello", maxDistinctTerms = 1))
        val failure = assertThrows(ZimBodyIndexLimitException::class.java) {
            ZimBodyTokenizer.tokenize("hello world", maxDistinctTerms = 1)
        }
        assertEquals("terms per document", failure.dimension)
    }

    @Test fun limitsRejectNegativeAndBeyondCeilingValues() {
        assertThrows(IllegalArgumentException::class.java) { ZimBodyIndexLimits(maxTerms = -1) }
        assertThrows(IllegalArgumentException::class.java) {
            ZimBodyIndexLimits(maxSerializedBytes = ZimBodyIndexLimits.MAX_SERIALIZED_BYTES_CEILING + 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ZimBodyIndexLimits(maxTermBytes = ZimBodyIndexLimits.MAX_TERM_BYTES_CEILING + 1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ZimBodyIndexLimits(maxScanEntries = ZimBodyIndexLimits.MAX_SCAN_ENTRIES_CEILING + 1)
        }
        assertThrows(IllegalArgumentException::class.java) { ZimBodyIndexLimits(maxDocumentBytes = -1) }
    }

    // ---- build, load and lookup ----

    @Test fun buildsLoadsAndFindsTermsAsDocumentPathsOnly() {
        val fixture = fixture("hello" to "Hello world hello", "water" to "Water world")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("build")
        val published = published(build(root, bound))
        assertEquals("kiwix.test", published.index.packageId)
        assertEquals(bound.fingerprint.sha256, published.index.sha256)
        assertEquals(bound.fingerprint.bytes, published.index.archiveBytes)
        assertEquals(ZimBodyTermIndexStore.SCHEMA_VERSION, published.index.schemaVersion)
        assertEquals(ZimBodyTokenizer.VERSION, published.index.tokenizerVersion)
        assertEquals(3, published.index.termCount)
        assertEquals(4L, published.index.postingCount)
        assertEquals(indexFile(root).length(), published.index.serializedBytes)
        assertEquals(2L, published.scanSummary.contentBlobsVisited)

        val loaded = available(ZimBodyTermIndexStore.load(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes))
        assertEquals(published.index.termCount, loaded.termCount)
        assertEquals(published.index.postingCount, loaded.postingCount)
        assertEquals(
            ZimBodyIndexLookup.Hits(listOf("hello", "water")),
            loaded.find(" WORLD! ")
        )
        assertEquals(ZimBodyIndexLookup.Hits(listOf("hello")), loaded.find("hello"))
        assertEquals(ZimBodyIndexLookup.CompletedNoMatch, loaded.find("missing"))
        assertEquals(ZimBodyIndexLookup.CompletedNoMatch, loaded.find("two words"))
        assertEquals(
            ZimBodyIndexLookup.Hits(listOf("water")),
            ZimBodyTermIndexStore.lookup(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes, "water")
        )
    }

    @Test fun serializedBytesAreDeterministicAcrossRoots() {
        val fixture = fixture("b-path" to "shared beta", "a-path" to "shared alpha")
        val bound = boundFor(fixture.data)
        val first = storage.newFolder("first")
        val second = storage.newFolder("second")
        published(build(first, bound))
        published(build(second, bound))
        assertTrue(indexFile(first).readBytes().contentEquals(indexFile(second).readBytes()))
    }

    @Test fun missingIndexIsUnavailableNeverCompletedNoMatch() {
        val fixture = fixture("hello" to "hello")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("empty")
        val reason = (ZimBodyTermIndexStore.load(
            root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes
        ) as ZimBodyIndexLoadResult.Unavailable).reason
        assertEquals(ZimBodyIndexUnavailableReason.MISSING, reason)
        assertEquals(
            ZimBodyIndexLookup.Unavailable(ZimBodyIndexUnavailableReason.MISSING),
            ZimBodyTermIndexStore.lookup(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes, "hello")
        )
    }

    @Test fun invalidBoundArchiveHeaderIsUnavailableWithoutPublishing() {
        val bound = boundFor(byteArrayOf(1, 2, 3, 4))
        val root = storage.newFolder("invalid-bound-header")
        val result = build(root, bound)
        assertTrue(result is ZimBodyIndexBuildResult.Unavailable)
        assertEquals(ZimBodyIndexUnavailableReason.SCAN_REFUSED, (result as ZimBodyIndexBuildResult.Unavailable).reason)
        assertFalse(indexFile(root).exists())
    }

    @Test fun emptyCompletedIndexIsDistinctFromUnavailable() {
        val fixture = fixture("symbols" to "!! -- __")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("empty-body")
        val published = published(build(root, bound))
        assertEquals(0, published.index.termCount)
        assertEquals(0L, published.index.postingCount)
        assertEquals(
            ZimBodyIndexLookup.CompletedNoMatch,
            ZimBodyTermIndexStore.lookup(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes, "hello")
        )
    }

    @Test fun successfulReplacementEvictsThePreviousArchivesIndex() {
        val first = fixture("first" to "alpha")
        val second = fixture("second" to "beta")
        val firstBound = boundFor(first.data)
        val secondBound = boundFor(second.data)
        val root = storage.newFolder("shared-cache")
        published(build(root, firstBound))
        published(build(root, secondBound))

        assertEquals(1, root.walkTopDown().count { it.isFile })
        assertEquals(
            ZimBodyIndexUnavailableReason.KEY_MISMATCH,
            (ZimBodyTermIndexStore.load(
                root, "kiwix.test", firstBound.fingerprint.sha256, firstBound.fingerprint.bytes
            ) as ZimBodyIndexLoadResult.Unavailable).reason
        )
        assertEquals(
            ZimBodyIndexLookup.Unavailable(ZimBodyIndexUnavailableReason.KEY_MISMATCH),
            ZimBodyTermIndexStore.lookup(root, "kiwix.test", firstBound.fingerprint.sha256, firstBound.fingerprint.bytes, "alpha")
        )
        assertEquals(
            ZimBodyIndexLookup.Hits(listOf("second")),
            ZimBodyTermIndexStore.lookup(root, "kiwix.test", secondBound.fingerprint.sha256, secondBound.fingerprint.bytes, "beta")
        )
    }

    @Test fun loadRejectsPackageShaAndByteLengthMismatches() {
        val fixture = fixture("hello" to "hello")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("keys")
        published(build(root, bound))

        fun reason(packageId: String, sha256: String, bytes: Long) =
            (ZimBodyTermIndexStore.load(root, packageId, sha256, bytes)
                as ZimBodyIndexLoadResult.Unavailable).reason

        assertEquals(
            ZimBodyIndexUnavailableReason.KEY_MISMATCH,
            reason("kiwix.other", bound.fingerprint.sha256, bound.fingerprint.bytes)
        )
        assertEquals(
            ZimBodyIndexUnavailableReason.KEY_MISMATCH,
            reason("kiwix.test", "b".repeat(64), bound.fingerprint.bytes)
        )
        assertEquals(
            ZimBodyIndexUnavailableReason.KEY_MISMATCH,
            reason("kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes + 1)
        )
    }

    // ---- corruption and version rejection ----

    @Test fun corruptMagicTruncationTrailingAndCountMismatchAreRejected() {
        val fixture = fixture("hello" to "hello world")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("corrupt")
        published(build(root, bound))
        val valid = indexFile(root).readBytes()

        fun corruptReason(bytes: ByteArray): ZimBodyIndexUnavailableReason {
            indexFile(root).writeBytes(bytes)
            return (ZimBodyTermIndexStore.load(
                root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes
            ) as ZimBodyIndexLoadResult.Unavailable).reason
        }

        assertEquals(
            ZimBodyIndexUnavailableReason.CORRUPT,
            corruptReason(valid.copyOf().also { it[0] = (it[0].toInt() xor 0xff).toByte() })
        )
        assertEquals(
            ZimBodyIndexUnavailableReason.CORRUPT,
            corruptReason(valid.copyOf(valid.size - 1))
        )
        assertEquals(
            ZimBodyIndexUnavailableReason.CORRUPT,
            corruptReason(valid + byteArrayOf(0))
        )
        val postingCountOffset = 4 + 4 + 4 + 4 + "kiwix.test".length + 4 + 64 + 8 + 4
        val wrongPostingCount = valid.copyOf()
        ByteBuffer.wrap(wrongPostingCount).putLong(
            postingCountOffset, ByteBuffer.wrap(valid).getLong(postingCountOffset) + 1
        )
        assertEquals(ZimBodyIndexUnavailableReason.CORRUPT, corruptReason(wrongPostingCount))

        indexFile(root).writeBytes(valid)
        assertNotNull(ZimBodyTermIndexStore.load(
            root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes
        ) as? ZimBodyIndexLoadResult.Available)
    }

    @Test fun schemaAndTokenizerVersionMismatchesAreUnsupported() {
        val fixture = fixture("hello" to "hello")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("versions")
        published(build(root, bound))
        val valid = indexFile(root).readBytes()

        fun reason(bytes: ByteArray): ZimBodyIndexUnavailableReason {
            indexFile(root).writeBytes(bytes)
            return (ZimBodyTermIndexStore.load(
                root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes
            ) as ZimBodyIndexLoadResult.Unavailable).reason
        }

        val wrongSchema = valid.copyOf()
        ByteBuffer.wrap(wrongSchema).putInt(4, 999)
        assertEquals(ZimBodyIndexUnavailableReason.UNSUPPORTED_VERSION, reason(wrongSchema))
        val wrongTokenizer = valid.copyOf()
        ByteBuffer.wrap(wrongTokenizer).putInt(8, 999)
        assertEquals(ZimBodyIndexUnavailableReason.UNSUPPORTED_VERSION, reason(wrongTokenizer))
    }

    @Test fun loadRejectsIndexBeyondCallerSerializedLimit() {
        val fixture = fixture("hello" to "hello")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("bounded-load")
        val published = published(build(root, bound))
        val reason = (ZimBodyTermIndexStore.load(
            root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes,
            ZimBodyIndexLimits(maxSerializedBytes = published.index.serializedBytes - 1)
        ) as ZimBodyIndexLoadResult.Unavailable).reason
        assertEquals(ZimBodyIndexUnavailableReason.CORRUPT, reason)
    }

    // ---- hard caps: refusal publishes nothing ----

    @Test fun scanEntryCapRefusesAndPublishesNothing() {
        val fixture = fixture("one" to "apple", "two" to "banana")
        assertRefusedBuild(
            "entries-cap", fixture, ZimBodyIndexLimits(maxScanEntries = 1),
            ZimBodyIndexUnavailableReason.SCAN_REFUSED, "entries"
        )
    }

    @Test fun scanByteCapsRefuseAndPublishNothing() {
        val fixture = fixture("one" to "apple", "two" to "banana")
        assertRefusedBuild(
            "compressed-cap", fixture, ZimBodyIndexLimits(maxScanCompressedBytes = 1),
            ZimBodyIndexUnavailableReason.SCAN_REFUSED, "compressed bytes"
        )
        assertRefusedBuild(
            "decompressed-cap", fixture, ZimBodyIndexLimits(maxScanDecompressedBytes = 1),
            ZimBodyIndexUnavailableReason.SCAN_REFUSED, "decompressed bytes"
        )
    }

    @Test fun perDocumentAndDocumentCapsRefuseAndPublishNothing() {
        assertRefusedBuild(
            "per-document-terms", fixture("one" to "apple banana"),
            ZimBodyIndexLimits(maxTermsPerDocument = 1),
            ZimBodyIndexUnavailableReason.LIMIT_REFUSED, "terms per document"
        )
        assertRefusedBuild(
            "documents", fixture("one" to "apple", "two" to "banana"),
            ZimBodyIndexLimits(maxDocuments = 1),
            ZimBodyIndexUnavailableReason.LIMIT_REFUSED, "documents"
        )
        assertRefusedBuild(
            "document-bytes", fixture("one" to "applepie"),
            ZimBodyIndexLimits(maxDocumentBytes = 4),
            ZimBodyIndexUnavailableReason.LIMIT_REFUSED, "document bytes"
        )
        assertRefusedBuild(
            "document-path-bytes", fixture("longpath" to "apple"),
            ZimBodyIndexLimits(maxDocumentPathBytes = 4),
            ZimBodyIndexUnavailableReason.LIMIT_REFUSED, "document path bytes"
        )
    }

    @Test fun globalTermPostingAndTermByteCapsRefuseAndPublishNothing() {
        assertRefusedBuild(
            "terms", fixture("one" to "apple", "two" to "banana"),
            ZimBodyIndexLimits(maxTerms = 1),
            ZimBodyIndexUnavailableReason.LIMIT_REFUSED, "terms"
        )
        assertRefusedBuild(
            "postings", fixture("one" to "shared apple", "two" to "shared banana"),
            ZimBodyIndexLimits(maxPostings = 1),
            ZimBodyIndexUnavailableReason.LIMIT_REFUSED, "postings"
        )
        assertRefusedBuild(
            "term-bytes", fixture("one" to "apple"),
            ZimBodyIndexLimits(maxTermBytes = 4),
            ZimBodyIndexUnavailableReason.LIMIT_REFUSED, "term bytes"
        )
    }

    @Test fun serializedBytesCapRefusesAndPublishesNothing() {
        val fixture = fixture("hello" to "hello world")
        val bound = boundFor(fixture.data)
        val probeRoot = storage.newFolder("serialized-probe")
        val serialized = published(build(probeRoot, bound)).index.serializedBytes
        assertRefusedBuild(
            "serialized-bytes", fixture,
            ZimBodyIndexLimits(maxSerializedBytes = serialized - 1),
            ZimBodyIndexUnavailableReason.LIMIT_REFUSED, "serialized bytes"
        )
    }

    // ---- cancellation and atomic publication ----

    @Test fun cancellationBeforeScanPublishesNothing() {
        val fixture = fixture("hello" to "hello")
        val root = storage.newFolder("cancelled-before")
        val result = build(root, boundFor(fixture.data), isCancelled = { true })
        assertEquals(
            ZimBodyIndexBuildResult.Unavailable(ZimBodyIndexUnavailableReason.CANCELLED), result
        )
        assertFalse(indexFile(root).exists())
    }

    @Test fun cancellationMidScanDiscardsPartiallyBuiltIndex() {
        val fixture = fixture("one" to "apple", "two" to "banana")
        val bound = boundFor(fixture.data)
        var probeCalls = 0
        val probeRoot = storage.newFolder("cancel-mid-probe")
        published(build(probeRoot, bound, isCancelled = { probeCalls++; false }))
        val cancelAt = (probeCalls / 2).coerceAtLeast(2)
        var calls = 0
        val root = storage.newFolder("cancelled-mid-scan")
        val result = build(root, bound, isCancelled = { calls++; calls >= cancelAt })
        assertEquals(
            ZimBodyIndexBuildResult.Unavailable(ZimBodyIndexUnavailableReason.CANCELLED), result
        )
        assertTrue(calls < probeCalls)
        assertFalse(indexFile(root).exists())
    }

    @Test fun cancellationAfterFinalDocumentBeforePublishPublishesNothing() {
        val fixture = fixture("one" to "apple", "two" to "banana")
        val bound = boundFor(fixture.data)
        val probeRoot = storage.newFolder("cancel-probe")
        var probeCalls = 0
        published(build(probeRoot, bound, isCancelled = { probeCalls++; false }))
        assertTrue(probeCalls > 0)

        // The probe counts every budget check in a successful build. Returning
        // true only on that final check therefore cancels after the last
        // document has been visited and serialized, at the pre-rename gate.
        var calls = 0
        val root = storage.newFolder("cancelled-after-final")
        val result = build(root, bound, isCancelled = { calls++; calls >= probeCalls })
        assertEquals(probeCalls, calls)
        assertEquals(
            ZimBodyIndexBuildResult.Unavailable(ZimBodyIndexUnavailableReason.CANCELLED), result
        )
        assertFalse(indexFile(root).exists())
    }

    @Test fun failedRebuildLeavesPreviousCompleteIndexIntact() {
        val fixture = fixture("hello" to "hello world")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("rebuild-failure")
        published(build(root, bound))
        val before = indexFile(root).readBytes()

        val result = build(root, bound, isCancelled = { true })
        assertEquals(
            ZimBodyIndexBuildResult.Unavailable(ZimBodyIndexUnavailableReason.CANCELLED), result
        )
        assertTrue(before.contentEquals(indexFile(root).readBytes()))
        assertEquals(
            ZimBodyIndexLookup.Hits(listOf("hello")),
            ZimBodyTermIndexStore.lookup(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes, "world")
        )
    }

    @Test fun storeFailureCleansTemporaryFileAndDoesNotAffectArchiveRead() {
        val fixture = fixture("hello" to "hello world")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("store-failure")
        val obstructedTarget = File(root, "derived-body-index/body-terms.idx").apply { mkdirs() }
        val result = build(root, bound)
        assertEquals(
            ZimBodyIndexBuildResult.Unavailable(ZimBodyIndexUnavailableReason.STORE_FAILED), result
        )
        assertTrue(obstructedTarget.isDirectory)
        assertFalse(root.walkTopDown().any { it.isFile && it.name.contains(".tmp-") })

        val header = ZimHeader.parse(fixture.data.copyOfRange(0, 80))
        val entry = ZimDirectory.readEntry(source(fixture.data), header, 0)
        assertEquals("hello world", String(ZimCluster.readBlob(source(fixture.data), header, entry)))
    }

    @Test fun nextBuildRemovesCrashLeftTemporaryFiles() {
        val fixture = fixture("hello" to "hello world")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("orphan-temp")
        val directory = File(root, "derived-body-index").apply { mkdirs() }
        val orphan = File(directory, "body-terms.idx.tmp-crash-leftover").apply {
            writeBytes(ByteArray(4096))
        }
        assertTrue(orphan.exists())

        published(build(root, bound))

        assertFalse(orphan.exists())
        assertTrue(indexFile(root).isFile)
        assertFalse(directory.listFiles()!!.any { it.name.contains(".tmp-") })
    }

    // ---- helpers ----

    private fun published(result: ZimBodyIndexBuildResult): ZimBodyIndexBuildResult.Published {
        assertTrue("expected Published but was $result", result is ZimBodyIndexBuildResult.Published)
        return result as ZimBodyIndexBuildResult.Published
    }

    private fun available(result: ZimBodyIndexLoadResult): ZimBodyTermIndex {
        assertTrue("expected Available but was $result", result is ZimBodyIndexLoadResult.Available)
        return (result as ZimBodyIndexLoadResult.Available).index
    }

    private fun assertRefusedBuild(
        name: String,
        fixture: Fixture,
        limits: ZimBodyIndexLimits,
        reason: ZimBodyIndexUnavailableReason,
        detail: String
    ) {
        val root = storage.newFolder(name)
        val result = build(root, boundFor(fixture.data), limits = limits)
        assertEquals(ZimBodyIndexBuildResult.Unavailable(reason, detail), result)
        assertFalse("refused build published an index for $name", indexFile(root).exists())
    }

    private fun indexFile(root: File) = File(root, "derived-body-index/body-terms.idx")

    private fun build(
        root: File,
        bound: BoundZimArchive,
        packageId: String = "kiwix.test",
        limits: ZimBodyIndexLimits = ZimBodyIndexLimits(),
        isCancelled: () -> Boolean = { Thread.currentThread().isInterrupted }
    ): ZimBodyIndexBuildResult = ZimBodyTermIndexStore.buildAndPublish(
        root, bound, packageId, limits, isCancelled
    )

    private fun source(data: ByteArray) = RandomAccessSource { position, destination ->
        if (position < 0 || position >= data.size) -1 else {
            val count = minOf(destination.size, data.size - position.toInt())
            data.copyInto(destination, 0, position.toInt(), position.toInt() + count)
            count
        }
    }

    private fun boundFor(data: ByteArray): BoundZimArchive = BoundZimArchive.open(source(data))

    private data class Fixture(val data: ByteArray, val clusterStart: Int)

    /** Generated valid ZIM fixture: content entries in one uncompressed cluster. */
    private fun fixture(vararg documents: Pair<String, String>): Fixture {
        val urlPointerPosition = 80L
        val clusterPointerPosition = urlPointerPosition + 8L * documents.size
        val mimeListPosition = clusterPointerPosition + 8L
        var recordPosition = mimeListPosition + 8L
        val recordPositions = documents.map { (path, _) ->
            val position = recordPosition
            recordPosition += 16L + path.toByteArray(Charsets.UTF_8).size + 1 + path.toByteArray(Charsets.UTF_8).size + 1
            position
        }
        val clusterStart = recordPosition.toInt()
        val bodies = documents.map { (_, body) -> body.toByteArray(Charsets.UTF_8) }
        val decompressedClusterLength = 4 * (documents.size + 1) + bodies.sumOf { it.size }
        val checksumPosition = clusterStart + 1L + decompressedClusterLength
        val data = ByteArray((checksumPosition + 16L).toInt())
        val bytes = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putInt(0, 0x044d495a)
        bytes.putShort(4, 6)
        bytes.putShort(6, 0)
        bytes.putInt(24, documents.size)
        bytes.putInt(28, 1)
        bytes.putLong(32, urlPointerPosition)
        bytes.putLong(40, -1L)
        bytes.putLong(48, clusterPointerPosition)
        bytes.putLong(56, mimeListPosition)
        bytes.putLong(72, checksumPosition)
        recordPositions.forEachIndexed { index, position ->
            bytes.putLong((urlPointerPosition + 8L * index).toInt(), position)
        }
        bytes.putLong(clusterPointerPosition.toInt(), clusterStart.toLong())
        documents.forEachIndexed { index, (path, _) ->
            val at = recordPositions[index].toInt()
            bytes.putShort(at, 0)
            data[at + 2] = 0
            data[at + 3] = 'C'.code.toByte()
            bytes.putInt(at + 8, 0)
            bytes.putInt(at + 12, index)
            val pathBytes = path.toByteArray(Charsets.UTF_8)
            pathBytes.copyInto(data, at + 16)
            pathBytes.copyInto(data, at + 16 + pathBytes.size + 1)
        }
        data[clusterStart] = 1
        val offsetsPosition = clusterStart + 1
        var blobPosition = 4 * (documents.size + 1)
        bytes.putInt(offsetsPosition, blobPosition)
        bodies.forEachIndexed { index, body ->
            blobPosition += body.size
            bytes.putInt(offsetsPosition + 4 * (index + 1), blobPosition)
        }
        var copyPosition = offsetsPosition + 4 * (documents.size + 1)
        bodies.forEach { body ->
            body.copyInto(data, copyPosition)
            copyPosition += body.size
        }
        return Fixture(data, clusterStart)
    }
}
