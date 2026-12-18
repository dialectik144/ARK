# Active ARK checkpoint

Canonical foundation: ARK_v0.2_Complete_Project_Handover.txt. Active branch dev/phase1b.

Current reconciliation adds explicit provenance and model trust boundaries without restarting the architecture. The existing Charter already required provenance, disagreement visibility, optional AI, deterministic fallback, original archive preservation and no silent adaptation.

Mechanically enforced in this checkpoint:
- factual claim origin types including PACKAGE, USER, DEVICE, SYSTEM_DERIVED, MODEL_UNVERIFIED and USER_SAVED_SYNTHESIS;
- package claims cannot validate as grounded unless their SourceRef is present in the supplied deterministic EvidenceBundle;
- MODEL_UNVERIFIED claims cannot masquerade as sourced package claims;
- SYSTEM_DERIVED claims require a versioned rule and traceable input claim IDs;
- package payload typing reuses the existing lifecycle for knowledge/model/index/language/ruleset payloads; runtime/tool executable payloads remain blocked;
- model eligibility uses available RAM, storage margin, ABI and Android API, fails openly on unknown required facts, and is separate from explicit-preference ranking;
- recommendation remains non-acquiring.

Specification-level only at this phase:
- package-declared sensitivity aggregation and canonical parameter registry;
- full deterministic retrieval, conflict detection, coverage computation, prerequisites and span extraction;
- model runtime and structured generation;
- post-generation UI rendering and one-tap original-source navigation;
- explicit USER_SAVED_SYNTHESIS persistence;
- real model package metadata/benchmarks and thermal measurements.

Do not build a parallel model lifecycle. Do not let prompt instructions substitute for deterministic grounding validation. Do not treat SituationFields as a founder-curated universal questionnaire.

Next highest-leverage bounded task remains real offline article retrieval/search over registered ZIM content with stable package/document provenance. That work should emit EvidenceItems directly so later synthesis cannot bypass retrieval.

Manual device testing remains deferred by founder until a meaningful milestone. Preserve main and previous commits.


## Native reader investigation — 2026-12-19

The production compressed-ZIM direction is now narrowed to the official Kiwix Java/Kotlin binding. Upstream org.kiwix.libzim.Archive accepts FileDescriptor directly, including embedded and multi-descriptor forms. This removes the need to assume /proc/self/fd path compatibility and gives ARK a direct conceptual SAF bridge while retaining the no-copy goal.

Do not add a mystery prebuilt AAR. Next checkpoint: pin an upstream revision and make the native AAR acquisition/build reproducible and integrity-verifiable in CI; then add an Android adapter that owns the ParcelFileDescriptor for the native archive lifetime. Physical SAF/native compatibility remains empirical.


## Compressed cluster implementation — 2026-12-19

Immediate reader direction changed after format/dependency verification: preserve the existing Kotlin RandomAccessSource/ZimCluster reader and add decompression inside it. Modern ZIM compression values used here are 4 = XZ/LZMA2 and 5 = Zstandard. Aircompressor was rejected for Android compatibility; XZ for Java and qyntrax unzstd are the selected JVM decoders.

The implementation bounds compressed/decompressed cluster memory, rejects extended clusters explicitly, derives cluster extent from the next cluster pointer/checksum position, and returns provenance-bearing reads. Native libzim remains fallback/optimisation only.

CI must pass before this checkpoint is considered valid. Physical compressed-ZIM support remains unproven until device testing.
