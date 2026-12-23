package org.dialectik.ark

import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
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

    // ---- bounded lookup ----

    @Test fun boundedFindReturnsDeterministicUtf8PrefixWithTruncationState() {
        // Insertion order differs from UTF-8 order: U+FFFD encodes EF BF BD
        // and U+10000 encodes F0 90 80 80, so UTF-8 order places U+FFFD
        // before U+10000 where UTF-16 code-unit order would not.
        val fixture = fixture(
            "\uD800\uDC00-shared" to "shared",
            "z-shared" to "shared",
            "a-shared" to "shared",
            "\uFFFD-shared" to "shared"
        )
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("bounded-find")
        published(build(root, bound))
        val loaded = available(ZimBodyTermIndexStore.load(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes))
        val ordered = listOf("a-shared", "z-shared", "\uFFFD-shared", "\uD800\uDC00-shared")

        // Exact limit and over-limit (including the absolute ceiling) are complete, not truncated.
        assertEquals(
            ZimBodyIndexBoundedLookup.Hits(ordered, truncated = false),
            loaded.findBounded("shared", ordered.size)
        )
        assertEquals(
            ZimBodyIndexBoundedLookup.Hits(ordered, truncated = false),
            loaded.findBounded("shared", ordered.size + 5)
        )
        assertEquals(
            ZimBodyIndexBoundedLookup.Hits(ordered, truncated = false),
            loaded.findBounded("shared", ZimBodyTermIndex.MAX_BOUNDED_LOOKUP_DOCUMENTS)
        )
        // Truncated results are the deterministic stored-order prefix, repeatably.
        assertEquals(
            ZimBodyIndexBoundedLookup.Hits(ordered.take(2), truncated = true),
            loaded.findBounded(" SHARED! ", 2)
        )
        assertEquals(
            ZimBodyIndexBoundedLookup.Hits(ordered.take(1), truncated = true),
            loaded.findBounded("shared", 1)
        )
        assertEquals(loaded.findBounded("shared", 2), loaded.findBounded("shared", 2))
        // The pre-existing unbounded lookup is unchanged.
        assertEquals(ZimBodyIndexLookup.Hits(ordered), loaded.find("shared"))
    }

    @Test fun boundedLookupKeepsNoMatchTruncatedAndUnavailableDistinct() {
        val fixture = fixture("hello" to "Hello world hello", "water" to "Water world")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("bounded-states")
        published(build(root, bound))
        val loaded = available(ZimBodyTermIndexStore.load(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes))

        assertEquals(ZimBodyIndexBoundedLookup.CompletedNoMatch, loaded.findBounded("missing", 10))
        assertEquals(ZimBodyIndexBoundedLookup.CompletedNoMatch, loaded.findBounded("two words", 10))
        assertEquals(
            ZimBodyIndexBoundedLookup.CompletedNoMatch,
            loaded.findBounded("x".repeat(ZimBodyTokenizer.MAX_QUERY_UTF16_UNITS + 1), 10)
        )
        assertEquals(
            ZimBodyIndexBoundedLookup.Hits(listOf("hello", "water"), truncated = false),
            ZimBodyTermIndexStore.lookupBounded(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes, "world", 10)
        )
        assertEquals(
            ZimBodyIndexBoundedLookup.Hits(listOf("hello"), truncated = true),
            ZimBodyTermIndexStore.lookupBounded(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes, "world", 1)
        )
        assertEquals(
            ZimBodyIndexBoundedLookup.CompletedNoMatch,
            ZimBodyTermIndexStore.lookupBounded(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes, "missing", 10)
        )

        // Unavailable via the store lookup is distinct from both a completed
        // no-match on a valid index and a truncated prefix.
        val missingRoot = storage.newFolder("bounded-missing")
        assertEquals(
            ZimBodyIndexBoundedLookup.Unavailable(ZimBodyIndexUnavailableReason.MISSING),
            ZimBodyTermIndexStore.lookupBounded(missingRoot, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes, "hello", 10)
        )

        // A valid but empty completed index is a no-match, not unavailable.
        val emptyFixture = fixture("symbols" to "!! -- __")
        val emptyBound = boundFor(emptyFixture.data)
        val emptyRoot = storage.newFolder("bounded-empty-body")
        published(build(emptyRoot, emptyBound))
        assertEquals(
            ZimBodyIndexBoundedLookup.CompletedNoMatch,
            ZimBodyTermIndexStore.lookupBounded(emptyRoot, "kiwix.test", emptyBound.fingerprint.sha256, emptyBound.fingerprint.bytes, "hello", 10)
        )
    }

    @Test fun boundedLookupRejectsNegativeZeroAndOversizedLimits() {
        val fixture = fixture("hello" to "hello world")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("bounded-limits")
        published(build(root, bound))
        val loaded = available(ZimBodyTermIndexStore.load(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes))

        val invalid = listOf(
            0, -1, Int.MIN_VALUE,
            ZimBodyTermIndex.MAX_BOUNDED_LOOKUP_DOCUMENTS + 1, Int.MAX_VALUE
        )
        for (bad in invalid) {
            assertThrows(IllegalArgumentException::class.java) { loaded.findBounded("hello", bad) }
            assertThrows(IllegalArgumentException::class.java) {
                ZimBodyTermIndex.boundedPrefix(listOf("a"), bad)
            }
        }
        // The store validates before loading: an invalid cap fails fast even
        // where the index is missing, instead of reporting unavailable.
        val missingRoot = storage.newFolder("bounded-limit-missing")
        for (bad in invalid) {
            assertThrows(IllegalArgumentException::class.java) {
                ZimBodyTermIndexStore.lookupBounded(
                    missingRoot, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes, "hello", bad
                )
            }
        }
        // The ceiling itself is accepted.
        assertEquals(
            ZimBodyIndexBoundedLookup.Hits(listOf("hello"), truncated = false),
            loaded.findBounded("hello", ZimBodyTermIndex.MAX_BOUNDED_LOOKUP_DOCUMENTS)
        )
    }

    @Test fun boundedPrefixIteratesNoFurtherThanTheLimit() {
        val documents = (0 until 100).map { "doc-" + it.toString().padStart(3, '0') }

        val truncatedTracking = CountingList(documents)
        assertEquals(
            ZimBodyIndexBoundedLookup.Hits(documents.take(3), truncated = true),
            ZimBodyTermIndex.boundedPrefix(truncatedTracking, 3)
        )
        // The seam records iterator steps: exactly the limit, never the full list.
        assertEquals(3, truncatedTracking.nextCount)

        val exactTracking = CountingList(documents)
        assertEquals(
            ZimBodyIndexBoundedLookup.Hits(documents, truncated = false),
            ZimBodyTermIndex.boundedPrefix(exactTracking, documents.size)
        )
        assertEquals(documents.size, exactTracking.nextCount)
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

    @Test fun buildProgressIsMonotonicBoundedAndOtherArchiveReplacesCacheIdentity() {
        val first = fixture("first" to "alpha")
        val second = fixture("second" to "beta", "third" to "beta gamma")
        val firstBound = boundFor(first.data)
        val secondBound = boundFor(second.data)
        val root = storage.newFolder("progress-replacement")
        published(build(root, firstBound))

        val snapshots = mutableListOf<ZimBodyScanProgress>()
        val result = published(build(root, secondBound, onProgress = { snapshots.add(it) }))
        assertTrue(snapshots.isNotEmpty())
        assertTrue(snapshots.size <= snapshots.last().totalEntries.toInt())
        for (index in 1 until snapshots.size) {
            val previous = snapshots[index - 1]
            val current = snapshots[index]
            assertTrue(current.entriesScanned >= previous.entriesScanned)
            assertTrue(current.contentBlobsVisited >= previous.contentBlobsVisited)
            assertTrue(current.compressedBytesCharged >= previous.compressedBytesCharged)
            assertTrue(current.decompressedBytesCharged >= previous.decompressedBytesCharged)
        }
        val last = snapshots.last()
        assertEquals(result.scanSummary.entriesScanned, last.entriesScanned)
        assertEquals(result.scanSummary.contentBlobsVisited, last.contentBlobsVisited)
        assertEquals(result.scanSummary.compressedBytesCharged, last.compressedBytesCharged)
        assertEquals(result.scanSummary.decompressedBytesCharged, last.decompressedBytesCharged)

        // The single cache now binds only the second archive; the first is stale.
        assertEquals(
            ZimBodyIndexUnavailableReason.KEY_MISMATCH,
            (ZimBodyTermIndexStore.load(
                root, "kiwix.test", firstBound.fingerprint.sha256, firstBound.fingerprint.bytes
            ) as ZimBodyIndexLoadResult.Unavailable).reason
        )
        assertEquals(
            ZimBodyIndexLookup.Hits(listOf("second", "third")),
            ZimBodyTermIndexStore.lookup(root, "kiwix.test", secondBound.fingerprint.sha256, secondBound.fingerprint.bytes, "beta")
        )
    }

    @Test fun progressCallbackCancellationPreservesPreviousCompleteIndex() {
        val fixture = fixture("hello" to "hello world", "water" to "water world")
        val bound = boundFor(fixture.data)
        val root = storage.newFolder("progress-cancelled-rebuild")
        published(build(root, bound))
        val before = indexFile(root).readBytes()

        val cancelled = AtomicBoolean(false)
        val snapshots = mutableListOf<ZimBodyScanProgress>()
        val result = build(
            root, bound,
            isCancelled = { cancelled.get() },
            onProgress = { snapshots.add(it); cancelled.set(true) }
        )
        assertEquals(
            ZimBodyIndexBuildResult.Unavailable(ZimBodyIndexUnavailableReason.CANCELLED), result
        )
        assertTrue(snapshots.isNotEmpty())
        assertTrue(before.contentEquals(indexFile(root).readBytes()))
        assertEquals(
            ZimBodyIndexLookup.Hits(listOf("hello")),
            ZimBodyTermIndexStore.lookup(root, "kiwix.test", bound.fingerprint.sha256, bound.fingerprint.bytes, "hello")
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

    /** Counts iterator steps so bounded-prefix tests can prove no full-list traversal. */
    private class CountingList(private val delegate: List<String>) : List<String> by delegate {
        var nextCount = 0

        override fun iterator(): Iterator<String> {
            val iterator = delegate.iterator()
            return object : Iterator<String> {
                override fun hasNext(): Boolean = iterator.hasNext()

                override fun next(): String {
                    nextCount++
                    return iterator.next()
                }
            }
        }
    }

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
        isCancelled: () -> Boolean = { Thread.currentThread().isInterrupted },
        onProgress: (ZimBodyScanProgress) -> Unit = {}
    ): ZimBodyIndexBuildResult = ZimBodyTermIndexStore.buildAndPublish(
        root, bound, packageId, limits, isCancelled, onProgress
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
