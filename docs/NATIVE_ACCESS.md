# ZIM decompression path

## Current Phase 1B decision

ARK keeps one random-access Kotlin reader. Production cluster decompression is added inside that reader before blob extraction.

Current ZIM cluster handling:
- compression 0/1: existing uncompressed path;
- compression 4: XZ/LZMA2 via XZ for Java;
- compression 5: Zstandard via qyntrax unzstd;
- extended clusters: fail openly for now;
- unsupported/legacy compression: fail openly.

Both selected decoders are Java/JVM dependencies and do not require ARK to bridge SAF file descriptors into libzim. The existing SAF RandomAccessSource remains the only archive I/O path.

Compressed cluster reads are bounded before and after decompression. ARK currently rejects compressed clusters over 32 MiB and decompressed clusters over 64 MiB rather than risking uncontrolled memory growth. These are safety bounds, not ZIM format limits, and may be revised from measurements.

The last cluster is bounded by the ZIM checksum position; earlier clusters are bounded by the next cluster pointer.

Each provenance-aware blob read returns the content plus a SourceRef identifying package, document path, archive revision identity, and cluster/blob span.

## Dependency correction

Do not use Aircompressor for Android. Its current Java implementation requires JVM facilities that are not a safe fit for Android ART. ARK instead uses:
- org.tukaani:xz for XZ/LZMA2;
- com.qyntrax:unzstd for pure-Java Zstandard decoding.

## Native fallback

The official Kiwix Java binding's FileDescriptor support remains a valid future fallback or optimisation if real measurements show the Kotlin/JVM path is insufficient. It is no longer the immediate Phase 1B dependency.

## Empirical gate

Do not claim production compressed-ZIM support until real compressed articles are opened on the target Android device. The device test should sample at least ten articles from different clusters and record latency, memory behaviour and largest observed cluster.
