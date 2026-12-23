# ZIM decompression path

## Current Phase 1B decision

ARK keeps one random-access Kotlin reader. Production cluster decompression is added inside that reader before blob extraction.

Current ZIM cluster handling:
- compression 1: uncompressed path;
- compression 2: legacy zip, rejected explicitly;
- compression 3: legacy bzip2, rejected explicitly;
- compression 4: XZ/LZMA2 via XZ for Java;
- compression 5: Zstandard via zstd-jni (native libzstd, configured to reject windows above `windowLog=27` / 128 MiB; qyntrax unzstd rejected frames declaring windows above 8 MiB, which Kiwix archives use);
- extended clusters: 8-byte blob offsets are supported (uncompressed, XZ and Zstandard);
- unsupported/legacy compression: fail openly.

Both selected decoders are Java/JVM dependencies and do not require ARK to bridge SAF file descriptors into libzim. The existing SAF RandomAccessSource remains the only archive I/O path.

Compressed cluster reads are bounded before and after decompression. ARK currently rejects compressed clusters over 32 MiB and decompressed clusters over 64 MiB rather than risking uncontrolled memory growth. These are safety bounds, not ZIM format limits, and may be revised from measurements.

A cumulative-seam exception exists only where a caller supplies a single-owner `ZimBodyScanBudget` to the blob-read boundary (`ZimBodyScan`): known cluster extents are reserved before the body is read, compressed decompression is refused per streamed chunk before that chunk is retained, and entry/compressed/decompressed totals plus cancellation fail deterministically. The budget does not cap decoder-internal window/dictionary memory: XZ has a 128 MiB memory limit and Zstandard a 128 MiB window-log cap, in addition to the per-cluster 32 MiB compressed / 64 MiB decompressed bounds. Budget-less reads (Search, Reader, Ask ARK) are unchanged. A separate derived body-term index builder (`ZimBodyTermIndexStore`) consumes `ZimBodyScan` under its own hard limits for scan work, documents, per-document terms, terms/postings and serialized bytes; it accumulates postings privately and publishes one versioned cache file by atomic rename only after a complete scan and final pre-rename cancellation check. Successful builds replace the previous cache; builds are serialized and remove orphaned temp files before rebuilding. Each serialized index/temp is capped, though a crash can leave one capped temp beside the previous complete index until the next build. Loads validate the exact package ID, SHA-256 and archive length plus schema/tokenizer versions, strict UTF-8 and counts/order, and treat missing, mismatched, corrupt, unsupported or refused indexes as unavailable rather than a completed no-match. The index maps terms only to document paths and is not evidence. Ask ARK question retrieval (`QuestionRetriever.searchArchive`) now consumes it as a bounded second candidate tier after title/path matching: at most 8 distinct question terms, 32 posting paths per bounded lookup and 64 distinct candidate paths per archive, exact package ID + SHA-256 + byte-length binding from the bound archive, total resolve/read attempts bounded by the per-archive result limit, and per-archive status (not attempted / completed no-match / completed with hits / truncated / unavailable) kept distinct from title/path problems. A body-index path becomes an excerpt only when it resolves in the same bound archive to a content entry (redirects followed, non-content and missing paths rejected, duplicates by resolved entry skipped) and that entry is read through the bound archive producing the actual `SourceRef`; the deterministic posting prefix carries no ranking or semantic claim. Search, Reader and RULESET are unchanged. A production build trigger now exists only as the explicit user-triggered Build/Rebuild body-term index action in Library pack details for a ready pack: it discloses the offline scan of readable article bodies, the bounded derived term-to-path cache stored in app-private storage (no body text), and the single-pack cache that building for another pack replaces; it runs on the existing foreground worker through the exact bound archive (`withInstalledArchive`) with a cancellable job token and progress from charged entry/byte counters only (no fabricated percentage), preserves a previous complete cache on refusal or cancellation, and does not affect pack readability when only cache/store work fails. The scan/store progress seam carries charged counters only, never entry or body content, and emits at most one snapshot per directory entry. No index is built automatically on import, install or Ask ARK, and no background work service is used; cancelling the foreground action or destroying the activity cancels the token. Until that action has been run for a pack (or the single cache currently holds another pack), the index reports unavailable rather than a no-match.

The last cluster is bounded by the ZIM checksum position; earlier clusters are bounded by the next cluster pointer. Reference libzim treats checksumPos as the start of the trailing 16-byte checksum, so no checksum subtraction belongs in the cluster extent.

Installed ZIM entries bind their package ID to the archive's byte length and SHA-256. Exact search and library previews scan the reopened SAF document against that binding and check the chunks they actually parse. They use the archive SHA-256 as the source revision. Files stay in place. Existing entries without a binding require re-import. Downloads previously verified by a saved flag alone require publisher checksum verification again before verified registration. Local imports establish a content binding under the user's local selection policy. Publisher-verified registration additionally matches the recorded publisher size and digest against the same content.

## Repeated archive access

A full content scan is required once to establish the exact length, SHA-256 and per-chunk identity of an installed archive. ARK persists that chunk identity in app storage keyed by the exact archive SHA-256 and length. Later openings of the same bound content load the identity and validate each 1 MiB chunk as it is actually read, instead of rescanning a multi-gigabyte archive. The index is never trust by itself: it is accepted only for the exact stored content identity, every read chunk is still checked, and a missing, truncated, stale or mismatched index falls back to a full scan. A failed chunk check discards the index and reports revalidation required. Progress and interruption are observed during a full scan.

Each provenance-aware blob read returns extracted blob bytes (after cluster decompression where applicable) plus a SourceRef identifying package, document path, archive revision identity, and cluster/blob span. The library currently presents a bounded UTF-8 decoded source preview (up to 4,000 characters, potentially with replacement characters for invalid UTF-8), separately from the control-character-normalized and trimmed readable preview. Neither is byte-for-byte archive storage or a full original-document renderer; neither is synthesis. The archive remains unchanged.

## Dependency correction

Do not use Aircompressor for Android. Its current Java implementation requires JVM facilities that are not a safe fit for Android ART. ARK instead uses:
- org.tukaani:xz for XZ/LZMA2;
- com.github.luben:zstd-jni (AAR) for Zstandard. Replaced com.qyntrax:unzstd, whose hard 8 MiB window cap failed on real archives.

## Native fallback

The official Kiwix Java binding's FileDescriptor support remains a valid future fallback or optimisation if real measurements show the Kotlin/JVM path is insufficient. It is no longer the immediate Phase 1B dependency.

## Empirical gate

Do not claim production compressed-ZIM support until real compressed articles are opened on the target Android device. The device test should sample at least ten articles from different clusters and record latency, memory behaviour, largest observed cluster, and failures/anomalies.


## Reference-format arbitration

Before changing the reader from external review notes, ARK checked current reference libzim:
- cluster offset entries are absolute ordered offsets, not delta-encoded sizes;
- compression type 4 is decoded through liblzma's stream decoder, matching an XZ container stream rather than a raw LZMA2-only decoder;
- checksumPos identifies the start of the trailing 16-byte checksum and is the correct end boundary for the final cluster.

These decisions follow the reference implementation rather than secondary descriptions.
