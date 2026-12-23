# Derived body-term index builder/cache (uncommitted working-tree slice, 2026-12-23)

- BASELINE: `c432b994a5fc1bfb59e8c489b88b9f8e3349206b`, clean/pushed before this slice. Builder-implemented for parent review; not committed by this step.
- IMPLEMENTED: `ZimBodyTermIndexStore` builds one versioned (schema 1/tokenizer 1) derived term-to-document-path index only from `BoundZimArchive`, accumulating postings in private bounded state and atomically publishing a single cache file (`derived-body-index/body-terms.idx`) by synced temp-file rename only after the full scan, a post-scan cancellation check and a final pre-rename cancellation check. Hard limits bound scan entries/compressed/decompressed bytes plus documents, terms, postings, per-document terms/bytes/path bytes/term bytes and serialized estimate/actual bytes, with absolute ceilings. The v1 tokenizer emits 2–64-code-point Unicode letter/digit runs lower-cased per code point; query normalization rejects inputs over 4,096 UTF-16 units and exits on a second distinct token. Loads validate exact package ID + SHA-256 + archive length, schema/tokenizer versions, strict UTF-8, counts and strictly sorted terms/documents with no trailing data; missing/mismatched/corrupt/unsupported/refused/cancelled are `Unavailable`, distinct from a completed no-match on a valid (even empty) index. Failed/cancelled builds publish nothing and leave a previous complete index intact; builds serialize and remove orphaned temp files before rebuilding. A crash may leave one capped temp beside the prior complete cache until the next build. Store failures cannot affect archive reads because no read path consults the store. The index contains no body text or `SourceRef` authority and is not integrated into Search, Reader, Ask ARK or RULESET.
- TESTED: `ZimBodyTermIndexTest` (26 tests: deterministic tokenizer/serialization, build/load/find, every cap family, cancellation before/mid-scan/after-final-document, failed-rebuild preservation, key/version/corruption/truncation/mismatch rejection, invalid bound header, replacement and crash-temp cleanup, empty-index versus missing, and store-failure cleanup with archive read intact, all on generated ZIM fixtures in temp storage). Main-agent final `:app:testDebugUnitTest :app:assembleDebug` passed: 58 classes, 467 tests, 0 failures, 0 errors, 1 pre-existing skipped.
- SELF-VERIFIED: reviewed the new symbols and verified no MainActivity/Search/Reader/Ask ARK/RULESET wiring; changed build API to require `BoundZimArchive` so source bytes and SHA/length are not caller-supplied separately; bounded query normalization and added crash-temp cleanup; refusal details carry dimensions only, never body content; partial visits from refused/cancelled scans are discarded and cache-store obstruction leaves normal archive reads working.
- REVIEW: Muse Ember 1.1 implemented. DeepSeek V4.1 Flash reviewed initial diff, hardening delta, and final invalid-header failure path; no blockers. It flagged unbounded query tokenization and orphaned crash temp files, now hardened; confirmed decoder/object memory ceilings are documented and build requires `BoundZimArchive`.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,385,218 bytes, SHA-256 `e7bb3a14519899191c72472119a163377641e775e5911cab943f06cbb7bb54ea`.
- INDEPENDENTLY AUDITED: YES — focused independent reviews of index construction/persistence and final hardening, no blockers. PHYSICALLY DEVICE-VERIFIED: NO.
- NEXT: a future retrieval slice may look up terms here only as candidate document paths, then re-read each candidate from the bound archive and use the actual `SourceRef` from that read as evidence; do not claim body retrieval or evidence from this derived index.

# Body-scan work budget seam (uncommitted working-tree slice, 2026-12-23)

- BASELINE: `b9625d16de5aef84c3a60154b0a62c32cb38695a`, clean before this slice. Builder-implemented for parent review; not committed by this step.
- IMPLEMENTED: pure `ZimBodyScanBudget` (max entries/compressed/decompressed bytes + cancellation, typed deterministic refusals, charges committed before work and unchanged on refusal) wired into `ZimCluster.readBlobWithProvenance` behind a default-null budget, plus `ZimBodyScan.scan`, a one-blob-at-a-time seam over a bound archive that builds/caches no index. Known cluster extents (and uncompressed decompressed size) are reserved before the body read; compressed decompression reads are capped at remaining+1 and refused before the crossing chunk is written. Decoder-internal window/dictionary exposure stays under the existing per-cluster XZ/zstd limits; budget-less Search/Reader/Ask ARK reads are unchanged.
- TESTED: new `ZimBodyScanBudgetTest` (15 tests: pure accounting, pre-read refusal proven by counting source, zstd/XZ streamed refusal, cumulative second-read refusal, cancellation, entry-budget refusal before reading the next entry, scanner accounting, and SHA preservation through `BoundZimArchive` on a generated valid-header fixture). Main-agent final `:app:testDebugUnitTest :app:assembleDebug` passed: 57 classes, 441 tests, 0 failures, 0 errors, 1 pre-existing skipped; `git diff --check` clean.
- SELF-VERIFIED: inspected decoder read contracts (both decoders decode into the caller-sized buffer per read), confirmed null-budget behaviour is the prior code path, and that no index, Search, Ask ARK or retrieval route changed. Documented that budget instances are single-owner and that decoder window/dictionary allocation is governed by the separate existing per-cluster caps.
- REVIEW: Muse Ember 1.1 implemented. DeepSeek V4.1 Flash independently reviewed the actual archive budget path. No blockers found; confirmed pre-allocation reservations, per-chunk decompression refusal, accounting and default behavior. Review's focused Gradle rerun hit host AAPT2 startup failure; existing test-result XML showed `ZimBodyScanBudgetTest` 15/15 and `ZimClusterTest` 11/11. Reviewer identified the stale zstd-cap documentation, now corrected.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,365,613 bytes, SHA-256 `3456ecd0593fc7a89a1180dca1fa0db0dde7fa6e690b8152ce15ce29a031fac4`.
- INDEPENDENTLY AUDITED: YES — focused independent review of the HIGH-risk archive budget path; no blocking findings. PHYSICALLY DEVICE-VERIFIED: NO.
- NEXT: a future body-index builder may consume `ZimBodyScan` under a caller-chosen budget bound to packageId+SHA; do not claim body retrieval from this seam.

# Installed-content related-title search (Knowledge Fabric slice 3, 2026-12-23)

- BASELINE: `c5073386dfd2eac9c21b0d3e69b320d4011088b6` on `dev/phase1d`, clean/pushed before this slice.
- IMPLEMENTED: a bounded deterministic Related tier now accompanies the existing exact installed-article matches. Search uses the archive's existing legacy title pointer table or modern `X/listing/titleOrdered/v1`, strict UTF-8 title-prefix matching only; containing the query is not enough. Results are capped, resolved through redirects to content entries, deduplicated, read from the already bound installed archive, and labelled Related · installed · readable only after text payload is readable. Related hits remain presentation-only and never enter the exact evidence selector, Ask ARK retrieval, semantic coverage or checked-answer path.
- IDENTITY/HANDOFF: related hit `SourceRef` comes from `ZimCluster.readBlobWithProvenance` on the resolved content entry, retaining exact package ID, content SHA revision and document path. Search opens Reader with that exact document path; title remains separate presentation metadata. Existing access and binding gate remains `withInstalledArchive`; unreadable packs/entries remain distinct from a clean no-match.
- MISSING INDEX: absent modern title listing now produces an explicit related-search problem instead of a clean no-match; exact path lookup remains usable and any exact result is preserved. Malformed listings and unreadable related content also surface as per-pack problems.
- LIMIT: related retrieval is title-prefix-only and bounded; no fuzzy/weak ranking, full-text search, embeddings or semantic retrieval is claimed. Modern archives without a title listing cannot provide the Related tier, and the UI marks that limitation rather than inventing a no-match.
- TESTED: final `:app:testDebugUnitTest :app:assembleDebug` passed: 56 classes, 426 tests, 0 failures, 0 errors, 1 pre-existing skipped. Focused `ZimDirectoryTest` 12, `ModernZimFormatTest` 6 (1 pre-existing skip), `SearchPresentationTest` 6 passed; `git diff --check` clean.
- REVIEW: Muse Ember 1.1 implemented. DeepSeek V4.1 Flash reviewed the actual archive/search diff, ran focused tests and found one blocker: absent modern title index was treated as clean no-match. Luna changed it to explicit related-search unavailable while preserving exact path lookup; DeepSeek follow-up confirmed blocker resolved and the UI surfaces the problem separately.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,362,505 bytes, SHA-256 `68ed8206499500416afdec9558f5ade1c1276aac69cf48a819d8880820ac6df6`.
- SELF-VERIFIED: checked index range lookup against UTF-8 comparator, redirect/content filtering, bounded hit reads, exact exclusion, SourceRef and Reader path/title split, and stale search clearing. No Search→Reader emulator run is claimed; `adb` is absent. HIGH-risk archive/retrieval slice remains independent-audit-required; PHYSICALLY DEVICE-VERIFIED: NO.

# Profile-priority readiness ranking (2026-12-23)

- BASELINE: `33b834bad67e016492e241a834048b231545913d` on `dev/phase1d`, clean worktree. Implemented in the working tree for parent review; not committed by this step.
- IMPLEMENTED: additive `UserProfile.domainPriorities` persisted as `profile_domain_priorities` in the existing single catalogue-preferences profile commit; empty means unset, stored decoding drops unknown/blank/duplicate names, and saves without the key load as empty so existing profiles, scenario choice and household/environment context are preserved. `ReadinessEngine.plan` gains defaulted `domainPriorities`/`configuredRegion` parameters: an explicit list ranks first with the situation order filling unlisted areas (the long-standing Wikipedia lead applies only to the unset default), ties keep title then package-ID order, and installed-package family exclusion via `KnowledgeIdentity.matchesFamily` is unchanged. `PreparationPlan` now carries `effectivePriorities`, `usesExplicitPriorities`, `configuredRegion` and `rankingExplanation`; recommendations carry `matchedArea`/`matchedByUserPriority`. The PROFILE editor lets the user add, move up/down, remove or clear priority domains; plan UI explains the effective ordering. Global/blank/unknown regions produce the same stable order. Identity/provenance, Reader, Search, RULESET and model paths are untouched.
- REGION RANKING BLOCKER (record once): production `KnowledgePackage` entries have no region-applicability metadata. The separate `KnowledgeCatalog.sources` region tags are not package applicability, so joining them would fabricate that a planned package applies to a region. Region is displayed as context and never changes readiness-package order or availability until package applicability is real production metadata.
- TESTED (builder host): focused with pinned Gradle 8.10.2 and the Android 35 aapt2 override — `ReadinessEngineTest` 10 tests, `UserProfileTest` 20 tests and `KnowledgeIdentityTest` 12 tests passed (empty/default, explicit reorder, stable title ties, duplicate collapse, installed exclusion, region/availability invariance, persistence round-trip and invalid stored values); related `ConsumerPresentationTest` (4), `EmergencyPlanTest` (11), `KnowledgeCatalogTest` (14), `KnowledgeSetupTest` (13), `LocalIntelligenceTest` (5) and `SituationRecordTest` (7) also passed. Final full `:app:testDebugUnitTest :app:assembleDebug` passed: 56 classes, 415 tests, 0 failures, 0 errors, 1 pre-existing skipped.
- SELF-VERIFIED: diff-audited touched files; confirmed the other profile save path (`copy(region = …)`) preserves priorities, no existing preference key was renamed or cleared, and priority/region text never upgrades `PackageAvailability` or claims installed/verified/ready state. Corrected the empty-priority UI copy to retain the existing Wikipedia-first default. Builder self-verification is not independent audit.
- REVIEW: Muse Ember 1.1 implemented. DeepSeek V4.1 Flash reviewed actual diff and focused tests (10 `ReadinessEngineTest`, 20 `UserProfileTest`), no blocker. It confirmed region ranking cannot be safely added without package applicability metadata and found the default-order copy nit, which was corrected.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,354,852 bytes, SHA-256 `20b54657e4b753a5df41847801b8e02e96868e167d8308d101c289a712676763`.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO.

# Canonical archive identity contract (2026-12-23)

- BASELINE: `19cc65bb84a0a5e9de537fdcef1eb6bc4339b3cf` on `dev/phase1d`. Implemented in the working tree for parent review; not committed by this step.
- IMPLEMENTED: pure `CanonicalArchiveIdentity` value (canonical package ID + lowercase 64-char SHA-256 revision), `KnowledgeIdentity.isCanonicalPackageId`, and sealed normalization results (`ImportedArchiveIdentityNormalization`, `ArchiveIdentityNormalization`) in `KnowledgeIdentity.kt`. Canonical Kiwix IDs mirror the lowercasing producer (`kiwix.` + `[a-z0-9._-]{1,100}`); canonical manual IDs mirror the case-preserving producer (`zim.` + `[A-Za-z0-9._-]{1,120}`). `migrateImportedPackageId` now delegates to `normalizeImportedArchiveIdentity`, and `MainActivity.migrateArchiveIdentities()` routes the stored-archive JSON migration through it, writing only the `packageId` field. Legacy policy is preserved (manual prefix only, edition inferred from the archive filename, nonblank archive identifier required, current manual ID need not be canonical because migration is its repair path, inferred Kiwix ID must be canonical). Content revision/bytes and publisher/structural verification fields are neither inputs nor outputs of the migration contract.
- SAFEST-SLICE BOUNDARY: runtime readiness/open paths (`archiveHasBinding`, `withInstalledArchive`) and exact Search/Reader matching (`matchesArchive`) are deliberately unchanged. Existing evidence shows canonical registered-archive form cannot be imposed on provenance generally: test-shaped `SourceRef`s use package IDs such as `test.openzim`, revisions such as `sha256:test`, and 32-char archive IDs, while registered manual producer output preserves case. Tightening those paths could make previously readable archives unreadable or change exact matching; the canonical contract governs migration and new identity construction only. No catalogue schema, package lifecycle, archive registration, Search/Reader behaviour, RULESET, provenance authority, indexing or semantic retrieval changed; a title is never a canonical identity.
- TESTED (builder host): focused `KnowledgeIdentityTest` (12 tests: valid Kiwix/manual producer forms incl. compact `kiwix.wikipedia.en` and case-preserved manual, invalid/noncanonical package IDs and digests, deterministic/idempotent migration and preserved no-migration cases, Canonical/Migrated/Unsupported classification, pure Search/Reader lifecycle) and `KnowledgeAndModelLifecycleTest` (3 tests: real-fixture legacy manual → migrated identity retains exact blob `SourceRef` match, bound fingerprint/revision and `ReaderArchiveIdentity`). Final `:app:testDebugUnitTest :app:assembleDebug` passed: 56 classes, 402 tests, 0 failures, 0 errors, 1 pre-existing skipped.
- SELF-VERIFIED: old/new `migrateImportedPackageId` equivalence checked case-by-case (edition extraction guarantees the inferred ID is canonical, so the added canonical gate cannot change a legacy outcome); diff-audited that only `packageId` is written by the JSON migration and no provenance/RULESET/Search/Reader code changed. Builder self-verification is not independent audit.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,344,654 bytes, SHA-256 `59b5ebb4013a51cb855a97f6a0c1623bcdc55db19e4f77d0f1432e05ecd31c1d`.
- REVIEW: Muse Ember 1.1 implemented. DeepSeek V4.1 Flash reviewed the actual delta and reran focused tests (15 passed, no failures/errors/skips); no blocker. Review confirmed existing noncanonical `SourceRef` forms were not globally restricted, migration writes only `packageId`, and exact fixture Search/Reader identity survives. No APK/device run was claimed by reviewer.
- SELF-VERIFIED: compared old/new migration policy case-by-case and inspected the production JSON loop to verify that only `packageId` is rewritten. Full host suite/build passed. No `adb` is installed here, so there is no emulator or physical evidence.
- INDEPENDENTLY AUDITED: NO — independent audit required before accepting this HIGH-risk identity/provenance layer. PHYSICALLY DEVICE-VERIFIED: NO.

# Relevant knowledge setup vertical slice (Slice 2, 2026-12-23)

- BASELINE: `c2dd3c328d75aadb645d84113e7854b06e0c9f67` on `dev/phase1d`. Implemented in the working tree for parent review; not committed by this step.
- IMPLEMENTED: new pure `KnowledgeSetupRules` (roles, grouping, states, reasons and metadata labels) plus a guided Acquire screen: Step 1 foundational offline knowledge (existing Kiwix download/collection/language and ZIM import handlers, unchanged), Step 2 region-relevant sources for the configured user-profile region (full directory cards, or a choose-region prompt when Global), Step 3 every remaining specialist/global/other-region source as optional rows opening its full directory card. Browse-by-domain, the full knowledge directory and saved sources remain reachable after the steps; nothing is hidden and catalogue ordering within each group is the existing `KnowledgeCatalog.search` order. Directory and Emergency source cards now show setup role, honest state and reason, access, format, provider link, and Size/Licence as Unknown (the catalogue has no structured size/licence fields). The Kiwix download confirmation likewise labels licence Unknown and size Unknown when the provider reports none.
- HONEST STATES: installed/ready only when a registered pack is actually ready (`readyPacks()` with access+binding) — for the in-app source, only ready packs whose package ID is a Kiwix edition ID; a manually imported non-Kiwix pack is reported as ready imported knowledge without claiming a Kiwix/Wikipedia pack. A completed transfer is "Downloaded · not yet added" (explicitly not verified/installed/readable), an active transfer "Downloading · not yet added", a failed/unavailable transfer "Unavailable · not installed". Online and manual-import catalogue sources can never be presented as installed. Provenance, RULESET, model lifecycle, Reader/Search identity and package verification are untouched; no production corpus is bundled or assumed.
- TESTED (builder host): focused `KnowledgeSetupTest` (13 tests: foundational/installed derivation, online-never-installed, transfer completion ≠ installed, failure state, pending precedence, profile-region roles including subdivisions, partition/order/Global-visibility for every region, Unknown licence/size, manual import) plus `KnowledgeCatalogTest` and `AcquisitionPresentationTest` passed. Full `:app:testDebugUnitTest :app:assembleDebug`: 56 classes, 394 tests, 0 failures, 0 errors, 1 pre-existing skipped. Python smoke syntax and helper tests (6) passed; `git diff --check` clean. Debug APK `app/build/outputs/apk/debug/app-debug.apk`, 59,342,145 bytes, SHA-256 `f28062b9b891d9cfc7d42ae219eb67a123454e340e3e14cbe4f125e6b44a17b4`.
- SMOKE (scripted, not run locally): deterministic `consumer-flow` finds the Step 1 heading on Acquire, then Step 2/Step 3 headings; after profile region Australia and fixture import it reopens Acquire, verifies the Step 2 Australia heading and Australian Red Cross card, then checks the Step 1 Kiwix label begins "Ready offline now:" and explicitly says no Kiwix collection is registered. This avoids a generic recommended chip that could match the regional card. Step 3 remains asserted; the live Wikipedia tap uses a scroll-tolerant selector. `adb` is absent on this host, so no emulator evidence exists for this slice.
- SELF-VERIFIED: diff-audited all touched handlers (Kiwix choose/resolve/confirm/downloadPanel and directory open-source actions unchanged; only presentation, state derivation and the confirmation licence/size lines changed); confirmed the grouping partitions the ordered catalogue with Global visible for every region and no source dropped or duplicated; confirmed no preference key, verification, provenance or Reader/Search path changed.
- REVIEW: Muse Ember 1.1 implemented. DeepSeek V4.1 Flash reviewed the actual diff and ran focused setup/catalogue/acquisition tests; no blockers. It found the initial smoke assertion for "Recommended · not installed" was too generic; Luna replaced it with the foundational Kiwix-specific "Ready offline now:" selector and rechecked the final harness.
- INDEPENDENTLY AUDITED: NO (focused review completed; no blocking findings). PHYSICALLY DEVICE-VERIFIED: NO.

# User and region profile vertical slice (2026-12-23)

- BASELINE: `607ae50177c3affcc2e44768835b0188c261892c` on `dev/phase1d`, clean worktree. Overnight priority SLICE 1 (user override of the mechanics spec's proposed export slice).
- IMPLEMENTED: new pure `UserProfile`/`UserProfileRules` (region from the exact `KnowledgeCatalog.regions`, optional trimmed/bounded household and environment context as user text, honest Global/blank defaults, display/summary projections that never claim readiness). Preparedness shows a visible "Your profile" summary card; a dedicated `PROFILE` editor page (parent Preparedness) offers a region spinner plus optional context fields and a saved-profile card. The profile region is stored under the existing catalogue `region` preference in one synchronous `commit()` together with the new additive `profile_*` keys, so emergency number and regional ordering (relevant → global → other) update with the same write; a pre-profile saved region is preserved on load. The existing region dialog now also commits synchronously and reports failure honestly. Household emergency plan, situation report snapshot, supplies household size, recommendation authority and Ask ARK context are untouched; profile context is labelled user-recorded, not verified evidence or proof of readiness, and no GPS/inference is used.
- TESTED (builder host): focused `UserProfileTest` (13 tests: default/invalid region, sanitization/bounds, blank context, existing-region preservation, persist/load round-trip, emergency-number/source-ordering integration, page routing) plus `SituationRecordTest`, `EmergencyPlanTest`, `ConsumerPresentationTest`, `KnowledgeCatalogTest` passed. Luna reran final `:app:testDebugUnitTest :app:assembleDebug`: 55 classes, 381 tests, 0 failures, 0 errors, 1 pre-existing skipped. Python smoke syntax and helper tests (6) passed; `git diff --check` clean. Debug APK `app/build/outputs/apk/debug/app-debug.apk`, 59,332,193 bytes, SHA-256 `d30fe137c6c6061ba596a6a2cf0f5cb4de89064b1a40e56b972ffed66a2e9258`.
- SMOKE (scripted, not run locally): deterministic `consumer-flow` now selects Australia and records household/environment context in the profile editor, verifies the saved summary and `Emergency · call 000` strip, force-stops/restarts and re-verifies the visible Preparedness summary and strip, then reuses the profile-set region in the existing knowledge-directory region assertions. `adb` is absent on this host, so no emulator evidence exists for this slice.
- REVIEW: Muse Ember 1.1 implemented. DeepSeek V4.1 Flash reviewed the actual diff and reported no blocking findings; it noted that `commit() == false` should not imply rollback and that region-order wording was imprecise. Luna changed failure handling to show the last confirmed in-memory value with an explicit unconfirmed notice and routed all region changes through the profile commit. DeepSeek's focused follow-up found no blocker. Ordering docs now reflect exact-region first; applicable parent/child and global sources in the same next band (topic/name tie-break); then other regions.
- SELF-VERIFIED: diff-audited all touched handlers; confirmed profile context is read only by its summary/editor (no route into Ask ARK prompts, readiness/recommendation inputs, situation or plan state); confirmed no existing preference key was renamed or cleared. On failed profile/situation commits, the UI no longer claims the new values persisted and summary retains the prior confirmed in-memory snapshot for the current activity.
- INDEPENDENTLY AUDITED: NO (focused independent code review completed; no blocking findings). PHYSICALLY DEVICE-VERIFIED: NO.

# Phase 1D — Offline Intelligence hub and separated Android smoke suites (2026-12-23)

Starting HEAD: `0d0a03bd1b3f94b0074a9245cd9009d824dbf9b8` on `dev/phase1d`; implementation began with a clean worktree and remote matching HEAD.

- IMPLEMENTED: `assistantSettings()` is now an Offline Intelligence control surface: compact model identity/integrity/storage/runtime status, one state-derived primary action, contextual model actions, active downloads, a real planner-backed recommendation, then unchanged Answer checking and Ask ARK information-access controls. The existing emergency strip and bottom navigation are untouched.
- DOWNLOAD STATUS: `ModelDownloadQueue` and the presenter distinguish queued, running, paused, complete, failed and unavailable. Only a real running transfer shows progress; only completed download shows Verify and install. Completion is explicitly “ready to verify”, not installed or verified.
- IMPLEMENTED: model actions, model chooser, download confirmation, compatibility details, and import preflight use labelled Material bottom sheets. Import shows filename, reported size or Unknown, `.litertlm` support, publisher-SHA availability, and the honest boundary between a local self-calculated SHA-256 and publisher verification. Unknown/unsupported names cannot show Import. Cancel before import does not invoke `ModelStore.install`.
- PRESERVED: `ModelStore.install` remains the only installation path; it hashes staged local bytes, validates the runtime before atomic activation, and preserves the previous pointer on failure. Downloaded models still require exact publisher byte-size and SHA-256 plus runtime initialization. No metadata-only state is shown as digest-verified; runtime readiness is not persisted or inferred. Recommendation remains based on current/cache catalogue data and the existing deterministic planner. No Reader, Search, RULESET, provenance or Ask ARK authority changes.
- TESTED (builder host): focused `:app:testDebugUnitTest --tests '*Model*Test'` passed (DeepSeek reran the final model filter with `--rerun-tasks`; 44 tests, 0 failures/errors/skips). Full `:app:testDebugUnitTest` passed: 53 classes, 361 tests, 0 failures, 0 errors, 1 pre-existing skipped test. Python smoke helper suite: 6 tests passed; `android_ui_smoke.py` syntax/help checks passed. `git diff --check` clean.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,319,080 bytes, SHA-256 `0765e493b62f6de54e890d3685345f53376b4dfed23e0ced81749f76e749e084`. Built with pinned Gradle 8.10.2 and the existing Android 35 aapt2 override; repository wrapper is absent.
- REFERENCE STUDY: OpenAI GPT-6.3 Astra studied current official product material read-only. Primary: Survival: Offline Field Guide, `https://tripperdeelabs.com/survival/` (field guide, practical checklists, regional downloads); additional direction: Survival Manual, `https://survivalmanual.github.io/` (offline practical content), PocketPal AI, `https://github.com/a-ghorbani/pocketpal-ai` (local model/download/load/device flow), Kiwix, `https://get.kiwix.org/applications/kiwix-reader/` (offline library/content packs). Earlier references also consulted: Organic Maps, OsmAnd Maps & Resources, and Obsidian Mobile. Patterns only; no brand, assets, layout or code copied.
- MODEL REVIEW: Muse Ember 1.1 implemented the bounded UI/presenter/tests. DeepSeek V4.1 Flash reviewed the actual diff and focused tests; no model lifecycle/trust blocker. It identified stale smoke selectors and the first failure in the prior completed run as a harness scroll issue. Luna updated selectors and separated suite execution.
- SMOKE STRATEGY: deterministic fixture/private-state flows are now the default `android-smoke` gate and include navigation, local knowledge import/integrity, model states/preflight cancellation/unsupported format, Ask ARK, and saved-state restoration. Real Kiwix/Hugging Face/DownloadManager journeys are a separately named `android-live-integration` job, opt-in on workflow dispatch; failures remain non-zero, and diagnostics/screenshots/logcat upload separately.
- FAILURE CLASSIFICATION (latest completed prior smoke): run `51370452596`, HEAD `0d0a03bd1b3f94b0074a9245cd9009d824dbf9b8`. Build and update smoke passed; deterministic `consumer-flow`, `model-lifecycle`, `state-restore` passed. First failure was in live `knowledge-catalogue`: UI hierarchy dump was empty, then ADB reported `device offline`; the model-catalogue suite could not start on that emulator. **EMULATOR/TIMING INFRASTRUCTURE FAILURE**, not a product or live-service assertion result. Earlier run `51365869029` first failed the deterministic `Check for updates` selector because `find(scroll=True)` reversed back toward the top; model lifecycle, restoration and live catalogue tests subsequently passed. **DETERMINISTIC SMOKE SCROLL DEFECT**, fixed by using the existing down-only semantic selector reveal for this deep target.
- VERIFICATION LIMIT: the final worktree has not yet run on an emulator; `adb` is not installed locally. `actionlint`/YAML parser are unavailable; workflow syntax and job condition were inspected but not independently validated by a workflow linter. No physical Motorola Edge 60 Fusion evidence.
- SELF-VERIFIED: inspected state/action mapping, import cancellation and atomic replacement flow, SHA/runtime gates, recommendation source and suite exit behavior. `run_test` now catches setup-stage ADB failure so the suite reports failure rather than aborting before aggregate status; it still never passes a failed test.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO. Phase 1D is not claimed green or accepted.
- NEXT (queued by user): after this implementation is committed/pushed, produce one timeboxed `docs/ARK_MECHANICS_SPEC.md` based on current production evidence, clearly separating implemented/partial/missing/proposed mechanics and ending with one next vertical slice. Do not expand features during that specification pass.

# ARK product mechanics specification (documentation-only, 2026-12-23)

- BASELINE: `9824730a9eacbac507bbabbbd49e41ec02b6d34a` on `dev/phase1d`, pushed to `origin/dev/phase1d`; worktree was clean before this doc-only pass.
- IMPLEMENTED: `docs/ARK_MECHANICS_SPEC.md` maps current user-facing mechanics to concrete implementation boundaries; distinguishes implemented, partial, missing and proposed; spells out knowledge/model/evidence/preparedness transitions and trust invariants; lists material product gaps; and ends with one bounded post-Phase-1D candidate (versioned export/validated restore of the existing household emergency plan).
- SCOPE: documentation only. No production code, tests, architecture, roadmap priority, or acceptance gate changed. The candidate is explicitly not an authorization to start work; current Phase 1D acceptance remains first.
- NAVIGATION: `docs/ARK_CONTEXT_INDEX.md` now routes whole-product mechanics questions to the specification. It is a map, not implementation proof.
- SELF-VERIFIED: checked claims against the current product bible, roadmap, provenance/intelligence and subsystem docs, the latest continuation checkpoint, and cited production paths. Preserved uncertainty around unrun emulator smoke, RULESET semantic authority, compressed-ZIM device behavior, and physical acceptance.
- IMPLEMENTED / TESTED: documentation exists; no code tests were rerun because no code changed. `git diff --check` remains the required documentation sanity check before commit.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: not applicable to this documentation change; product/device gates remain open as stated above.

# Situation report vertical slice (2026-12-23)

- BASELINE: `d0d94d7e07551933975c5e071df898d94cc27848` on `dev/phase1d`, pushed and clean before this slice.
- OBJECTIVE: implement a complete bounded part of the specification's highest-listed incomplete mechanic: user-authored, region-aware, time-stamped current situation state. This does not claim to complete the broader Situation system.
- IMPLEMENTED: new `SituationRecord` model and pure rules; Preparedness and Emergency show the saved report or honest empty state; a dedicated editor captures situation label, observation, optional uncertainty, explicit configured region (not detected location), and device record time. Save/clear use synchronous local preference commits. Reports survive process restart, can be edited/cleared with confirmation, and are never fed into Ask ARK, readiness ranking, source authority, or package state.
- HONEST STATE: UI says “recorded by you” and “not independently verified.” A one-hour re-check cue is only a review prompt, not a claim that conditions are current. Future timestamps/unknown timestamps do not receive a recent status. A situation label and observation are required; no observation or region is inferred.
- REGRESSION: `SituationRecordTest` covers required/empty state, sanitization/bounds, explicit uncertainty display, allowed-region fallback, persistence loading, and freshness boundaries. Deterministic Android smoke journey now saves and checks a situation report after force-stop/restart; it was not executable locally because `adb` is absent.
- DOCS: updated `docs/READINESS_MAP.md` and the mechanics spec's current-state/gap statements. Did not change the roadmap or Phase 1D acceptance contract.
- TESTED: focused `SituationRecordTest`, `EmergencyPlanTest`, `FieldDeskTest` passed; full `:app:testDebugUnitTest :app:assembleDebug` passed: 54 classes, 368 tests, 0 failures, 0 errors, 1 skipped. Python smoke helper tests: 6 passed; Python syntax check passed. `git diff --check` passed before final documentation update (rerun before commit).
- APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,326,593 bytes, SHA-256 `bb66bc69a579eafc71aa1ccbaf42adf58a09bdb97dad28fd3986e7efb8722556`.
- SELF-VERIFIED: reviewed persistence/update/clear paths and checked the new state has no route into model prompts, answer evidence, deterministic recommendation inputs, or source/verification status. Existing emergency-plan keys and behavior are unchanged.
- BLOCKER: local emulator smoke unavailable because `adb` is not installed. This is recorded once; no device verification is claimed.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO.

# Phase 1D — Cancellable structural revalidation before Library registration (2026-12-23)

Starting HEAD: `5b090b2892b4338442667d90d80e7563806e0d79` on `dev/phase1d`; fetched `origin/dev/phase1d` matched and the working tree was clean.

- IMPLEMENTED: after a user chooses Add to Library, `inspect()` now shows real bytes scanned and a known total when available while `BoundZimArchive.open` performs its existing full digest/chunk scan. The user can cancel during that scan. Cancellation returns false through the existing callback and fails closed; the UI reports that the file was not added.
- PRESERVED: the same publisher fingerprint is passed to `BoundZimArchive.open`; exact byte/hash comparison and structural checks are unchanged. Chunk index storage and archive registration happen only after the scan, structure probe and metadata construction succeed and cancellation has been checked. A canceled scan leaves the downloaded task and prior publisher-verified status retryable; it never creates Library readiness.
- RACE HARDENING: cancellation is accepted only while the structural scan is active. A cancel request before scan completion is checked before index storage; after completion the UI shows finalization instead. Queued progress updates are ignored after cancellation, so they cannot overwrite the cancel state.
- DOCUMENTED: `docs/DOWNLOAD_VERIFICATION.md` records real scan progress, cancellation and fail-closed registration.
- REGRESSION COVERAGE: `BoundZimArchiveTest.cancellingProgressCallbackAbortsScanAndProducesNoArchive` cancels after real 16 MiB progress and asserts the scan throws before returning a bound archive.
- MODEL PIPELINE: MiniMax M3.1 Flash (`opencode-go/minimax-m3.1-flash`) read-only scout identified the frozen structural scan as the smallest missing post-download link. Muse Ember 1.1 (`opencode-go/muse-ember-1.1`) implemented the bounded UI wiring/test/doc change. DeepSeek V4.1 Flash (`opencode-go/deepseek-v4.1-flash`) reviewed actual diff and focused test, finding a cancellation/index-store race and late-progress UI race. Luna fixed both and removed message-string-based cancellation detection.
- TESTED (builder host): focused `BoundZimArchiveTest` passed; full `:app:testDebugUnitTest` — BUILD SUCCESSFUL; 52 test classes, 345 tests, 0 failures, 0 errors, 1 pre-existing skipped test. `:app:assembleDebug` succeeded; `git diff --check` clean.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,295,543 bytes, SHA-256 `7e11b11c094e68988e285e6bcf782d05fbb1140a4d421ffdf14d51c81621da58`. Built with pinned host Gradle because no wrapper is committed.
- SELF-VERIFIED: inspected ordering: scan and fingerprint comparison → cancellation gate → header/metadata → index store → UI registration. Confirmed verification labels, publisher fingerprint and existing registration are unchanged. No emulator/device smoke run.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO.
- NEXT: emulator smoke of the download → verify → cancellable structural registration → Library → Reader/Search journey; this environment previously lacked `adb`. Do not claim Phase 1D green or physical acceptance.

# Phase 1D — Honest conditional publisher-verification guidance (2026-12-23)

Starting HEAD: `34ff30129b9b2571b6a39577900605c2b4b8798d` on `dev/phase1d`; fetched `origin/dev/phase1d` matched and the working tree was clean.

- IMPLEMENTED: Acquire's two publisher-verification descriptions now state that checksum verification is available only when publisher checksum metadata exists. They explicitly explain that a file without such metadata may still be added but remains `publisher-unverified`.
- PRESERVED: no download, checksum fetch, verification, size/hash, structural registration, Library status, provenance or RULESET logic changed. `publisher-verified` still requires the existing exact publisher size-and-hash match; a no-checksum addition still uses the existing unverified integrity label.
- DOCUMENTED: `docs/KIWIX_ACQUISITION.md` distinguishes optional explicit publisher checksum verification from structural registration and records the no-checksum path accurately.
- REGRESSION COVERAGE: `AcquisitionPresentationTest` checks the exact production guidance helper, rejects the former universal-claim phrases, and requires conditional metadata and publisher-unverified language in both strings.
- MODEL PIPELINE: Muse Ember 1.1 (`opencode-go/muse-ember-1.1`) implemented the bounded copy/test/doc change. DeepSeek V4.1 Flash (`opencode-go/deepseek-v4.1-flash`) reviewed the actual diff against the real add/verify path and reran focused tests; no defect found.
- TESTED (builder host): focused `AcquisitionPresentationTest` passed; full `:app:testDebugUnitTest` — BUILD SUCCESSFUL; 52 test classes, 344 tests, 0 failures, 0 errors, 1 pre-existing skipped test. `:app:assembleDebug` succeeded; `git diff --check` clean.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,294,064 bytes, SHA-256 `0cc041d8ca92896170b0006ade0e870cc57aecbfc8fd5568864b0902f511eeea`. Built with pinned host Gradle because no wrapper is committed.
- SELF-VERIFIED: checked new UI copy against the conditional Verify/Add branches and confirmed all verification and registration logic remained untouched. No emulator or physical-device smoke run.
- EMULATOR BLOCKER: `adb devices -l` could not run because `adb` is not installed in this environment. No emulator smoke evidence is available for the live progress or Search → Reader UI transitions.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO.
- NEXT: targeted emulator smoke for the live DownloadManager progress and Search→Reader title handoff; these UI transitions have host-side pure tests but were not exercised on an emulator in this run. Do not claim Phase 1D green or physical acceptance.

# Phase 1D — Preserve article titles across Search → Reader (2026-12-23)

Starting HEAD: `03176942ce2e8fc9d8eae84a46afe4814b45e20c` on `dev/phase1d`; fetched remote matched and the working tree was clean.

- IMPLEMENTED: exact Search results keep their original ZIM path as `SourceRef.documentId` / `EXTRA_ENTRY_PATH`, while the resolved `ZimEntry.title` is carried separately as presentation-only metadata for the result card, Reader toolbar title and saved-source label. A blank title falls back to the unchanged path.
- STALE-STATE CONTROL: `SearchDisplayTitles` keys by full `SourceRef` (package/revision/document/span); each new search replaces the complete map, and new/recent searches plus leaving Search clear it. No title can leak across package revisions or a prior result.
- PRESERVED: no changes to `SourceRef`, `EvidenceItem`, evidence text, provenance identity, archive matching, verification, Reader path canonicalization or offline behavior. The smoke fixture currently has title==path, so no stable distinct-title UI assertion was added there.
- REGRESSION COVERAGE: `SearchPresentationTest` covers distinct title/path, null/blank fallback, full-source identity isolation and stale-state clear/replace behavior.
- MODEL PIPELINE: MiniMax M3.1 Flash (`opencode-go/minimax-m3.1-flash`) read-only scout found the path/title defect. Muse Ember 1.1 (`opencode-go/muse-ember-1.1`) implemented the bounded slice. DeepSeek V4.1 Flash (`opencode-go/deepseek-v4.1-flash`) reviewed the actual diff and ran focused tests; no defect found.
- TESTED (builder host): focused `SearchPresentationTest` + `KnowledgeAndModelLifecycleTest` passed. Full `:app:testDebugUnitTest` — BUILD SUCCESSFUL; 52 test classes, 343 tests, 0 failures, 0 errors, 1 pre-existing skipped test. `:app:assembleDebug` succeeded; `git diff --check` clean.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,293,832 bytes, SHA-256 `22c06d1de7622285bbd5e754a175080dc53d02e2e024fb417cba6c0693cf33ed`. Built using the pinned host Gradle install because no wrapper is committed.
- SELF-VERIFIED: inspected actual Search result + Reader handoff and confirmed exact `documentId` remains the path; display title map is only used for user-facing headings. No emulator/device smoke run.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO.
- NEXT: correct the Acquire screen copy that currently implies every downloaded pack must be publisher-verified before addition, although checksum-unavailable downloads remain addable with an honest unverified status; add a small regression check if a pure presentation seam is practical.

# Phase 1D — Live, honest Kiwix download progress (2026-12-23)

Starting HEAD: `9a0644cf7a978fda9a3d045481227c576a2ab3ee` on `dev/phase1d`; fetched `origin/dev/phase1d` matched and the working tree was clean.

- IMPLEMENTED: Kiwix DownloadManager progress now has explicit PENDING/RUNNING/PAUSED/SUCCESSFUL/FAILED/UNAVAILABLE states. Only a running task with a positive Android-reported total gets a bounded determinate percent; unknown totals remain indeterminate, pending says queued, paused reasons are shown, and failure messages include storage/HTTP/Android reason where known. Unknown status/vanished records are unavailable, not asserted failed.
- IMPLEMENTED: Acquire and Library download cards update in place every two seconds while attached and lifecycle STARTED; determinate progress appears only while RUNNING. Completion/failure triggers one render to reveal the existing Verify/Add/Retry action. Manual “Refresh downloads” remains. Returning to Acquire now refreshes and resumes polling.
- PRESERVED: real DownloadManager remains the source of progress; no expected size or checksum is fabricated. No source selection, queue persistence, publisher verification, byte/hash checking, structural inspection, library registration, provenance, RULESET or offline behavior was changed. Existing action labels/smoke anchors remain.
- DOCUMENTED: `docs/KIWIX_ACQUISITION.md` records live status semantics and the explicit verification/registration boundary.
- REGRESSION COVERAGE: `AcquisitionPresentationTest` exercises pending, running/unknown total, percent bounds and overflow, pause reasons, completion, storage/HTTP failures and unavailable records.
- MODEL PIPELINE: MiniMax M3.1 Flash (`opencode-go/minimax-m3.1-flash`) read-only scout confirmed the progress gap. Muse Ember 1.1 (`opencode-go/muse-ember-1.1`) implemented the bounded change. DeepSeek V4.1 Flash (`opencode-go/deepseek-v4.1-flash`) reviewed the actual diff and reran focused tests; Luna corrected wrapped HTTP reason mapping (`4404` → HTTP 404), hid the bar for queued/paused states, treated unknown status as unavailable, and removed a safe-call warning.
- TESTED (builder host): focused `AcquisitionPresentationTest` passed; full `/tmp/ark-tools/gradle-8.10.2/bin/gradle :app:testDebugUnitTest --no-daemon -Pandroid.aapt2FromMavenOverride=/tmp/ark-tools/android-sdk/build-tools/35.0.0/aapt2` — BUILD SUCCESSFUL; 51 test classes, 340 tests, 0 failures, 0 errors, 1 pre-existing skipped test. `:app:assembleDebug` succeeded; `git diff --check` clean.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,293,001 bytes, SHA-256 `85059e1308df432a6a9c9817c7d0b2f450b7a9da48061d2d070708385470ad65`. Built with the pinned host Gradle install because this repo has no Gradle wrapper.
- SELF-VERIFIED: checked that only RUNNING + known total receives a percentage, paused/pending bars are hidden, polling avoids full-page render until a terminal transition, final actions still route through existing paths, and no verification/registration state can be set by progress. No emulator or physical device was exercised.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO.
- NEXT: inspect only the remaining verification → structural registration → Library → Reader/Search path for the next concrete incomplete journey; do not repeat acquisition-progress work or broaden to unrelated surfaces.

# Phase 1D — Read saved household details on the Emergency surface (2026-12-23)

Starting HEAD: `fadaa73d22ec41385e102c5f0b79e838d4590033` on `dev/phase1d` (the Preparedness Safety-domain slice was pushed before this work; initial working tree clean).

- IMPLEMENTED: the Emergency page now renders a read-only “Household emergency plan” section from a pure `EmergencyPlanRules.display()` projection. It shows populated user-entered values in stable label order and omits blank fields; an empty plan says “No saved details yet. Add them in your emergency plan.” The existing Open emergency plan action remains the edit route.
- PRESERVED: no new persistence or sharing/export path; existing synchronous local save, editor, emergency call/service warning, and plan status remain unchanged. Display values use the same cleaning rules as save/load and are not invented.
- DOCUMENTED: `docs/READINESS_MAP.md` now records the read-only Emergency-page card and edit boundary.
- REGRESSION COVERAGE: `EmergencyPlanTest` covers empty/default, partial, full-with-notes and whitespace/blank-notes display projections.
- MODEL PIPELINE: Muse Ember 1.1 (`opencode-go/muse-ember-1.1`) implemented this bounded UI slice based on the MiniMax scout’s recommendation; Luna inspected and verified the actual diff. No additional specialist review was needed for this low-scope display projection.
- TESTED (builder host): `/tmp/ark-tools/gradle-8.10.2/bin/gradle :app:testDebugUnitTest --no-daemon -Pandroid.aapt2FromMavenOverride=/tmp/ark-tools/android-sdk/build-tools/35.0.0/aapt2` — BUILD SUCCESSFUL; 51 test classes, 336 tests, 0 failures, 0 errors, 1 pre-existing skipped test. `:app:assembleDebug` also BUILD SUCCESSFUL; `git diff --check` clean.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,289,713 bytes, SHA-256 `be82a7036dfc54cbf5951468ecd0fa4567d78d2088f599a8026764d3201211f1`. Built with pinned host Gradle because no Gradle wrapper is committed.
- SELF-VERIFIED: checked that only populated values are projected/rendered, empty state is explicit, and no save/export/share or emergency-call behavior was changed. No emulator or physical-device smoke was run.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO.
- NEXT: no further independent product slice was selected from the bounded scout findings; plan backup/export remains later roadmap scope and physical target-device acceptance is an owner/device gate. Do not claim Phase 1D green.

# Phase 1D — Preparedness Safety domain reflects the saved household plan (2026-12-23)

Starting HEAD: `d28faa745a723c1a4441bee789b5ff35578f37b5` on `dev/phase1d`; fetched `origin/dev/phase1d` matched at start and the working tree was clean.

- IMPLEMENTED: the Preparedness Safety domain now receives the actual locally loaded emergency plan and uses `EmergencyPlanRules.status()` to show no plan, partial core-field count plus exact missing fields, or ready (4 of 4). It offers Create / Continue / Open emergency plan actions. Only Safety receives plan status; supply and installed-knowledge signals remain useful but cannot make the plan ready. Optional evacuation notes do not count toward the four required fields.
- PRESERVED: existing additive `readiness` keys and synchronous `commit()` persistence; plan remains user-entered and device-local. No archive, source, download, model, RULESET, provenance or offline behavior changed.
- DOCUMENTED: `docs/READINESS_MAP.md` now describes Safety-domain status/action behavior.
- REGRESSION COVERAGE: `FieldDeskTest` covers complete plan without supplies or packs, partial count and missing fields/action, and empty or notes-only plans where supplies/packs alone cannot imply readiness. `EmergencyPlanTest` continues to cover core status and normalization.
- MODEL PIPELINE: SubQ Savant 1.4 Free (`opencode-go/subq-savant-1.4-free`) reviewed the selected journey; focused tests passed. Muse Ember 1.1 (`opencode-go/muse-ember-1.1`) implemented the bounded slice. DeepSeek V4.1 Flash (`opencode-go/deepseek-v4.1-flash`) reviewed the actual diff and reran focused checks; no production defect found. MiniMax M3.1 Flash (`opencode-go/minimax-m3.1-flash`) completed the read-only scout. Hy4 Flash Free (`opencode/hy4-flash-free`) was unavailable because the runtime required OpenCode Go; no Hy4 Go substitution was made.
- TESTED (builder host): `/tmp/ark-tools/gradle-8.10.2/bin/gradle :app:testDebugUnitTest --no-daemon -Pandroid.aapt2FromMavenOverride=/tmp/ark-tools/android-sdk/build-tools/35.0.0/aapt2` — BUILD SUCCESSFUL; 51 test classes, 332 tests, 0 failures, 0 errors, 1 pre-existing skipped test. Focused `FieldDeskTest` + `EmergencyPlanTest` also passed. `git diff --check` clean.
- DEBUG APK: `app/build/outputs/apk/debug/app-debug.apk`, 59,287,944 bytes, SHA-256 `0c158e161ca23e8112826b8a97dbf4c94be267b5b20b8e979e69eecfc5cc9196`. `:app:assembleDebug` succeeded using the pinned host Gradle install because this repository has no Gradle wrapper.
- SELF-VERIFIED: actual diff inspected; test for a complete plan was corrected to pass no installed packs, matching its assertion; confirmed existing supply-only/pack-only behavior remains non-ready and verified the built APK exists. This is not physical-device verification.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO. No emulator smoke was run in this slice.
- NEXT: make the saved household plan readable from the in-emergency surface without opening editable fields, as identified by the read-only scout; keep user data private and omit blank values.

# Phase 1D — Functional alpha convergence: UI shell, emergency plan, catalogue and smoke scroll fix (2026-12-23)

Starting HEAD: `d0dcf0fe0035c4aca7f86436566899eb5b582ceb` on `dev/phase1d` (live `origin/dev/phase1d` verified identical before changes; session-start working tree clean). A concurrent session had begun UI/emergency-plan edits in the same working tree during this run; those edits were preserved, reviewed, completed and verified rather than discarded.

- RECORDED CI ONCE (session start): run `51333731981` at `d0dcf0fe0035c4aca7f86436566899eb5b582ceb` concluded **failure**. `build` succeeded; `android-update-smoke` succeeded; `android-smoke` failed on two smoke-harness selector timeouts (`Open preparedness`, `Not downloaded yet.`) even though the targets were visible in the final UI dump; `publish-phase1d-apk` was skipped. Root cause established in the smoke scroll schedule (12 consecutive swipes in one direction and exiting on deadline before checking the post-swipe hierarchy), not a missing product element; live knowledge-catalogue and live model-catalogue checks had passed in that run.
- IMPLEMENTED — UI ARCHITECTURE/VISUAL SYSTEM: `ArkUi` rewritten into a coherent modern system (quiet field-desk palette, hero/lead surfaces, elevated cards, two-column quick-action tiles, state chips, filter pills, compact toolbar controls, selected-pill bottom navigation with icon + label). Added 9 vector icons (`ic_home`, `ic_library`, `ic_search`, `ic_ask`, `ic_more`, `ic_emergency`, `ic_add`, `ic_shield`, `ic_reader`). Home is now a Field Desk lead card with live state chip and next actions, live quick actions (Library, Search, Ask ARK, Preparedness, Add knowledge, Emergency), emergency card, continue-reading, library/domain/AI/preparedness/region cards. Library gained working domain filter chips and Home domain rows now actually open Library filtered by that domain. More is grouped into Safety & preparedness, Knowledge & offline setup and About. Reader toolbar and contents/error pages now follow the same design system and light/dark palette (identity, continuity, bookmark, zoom and offline-only serving logic unchanged).
- IMPLEMENTED — HOUSEHOLD EMERGENCY PLAN (complete working flow): new pure `EmergencyPlan.kt` model/rules plus dedicated `EMERGENCY_PLAN` page reachable from Home, Emergency, Preparedness and More. User enters meeting place, out-of-area contact, local emergency contact, medical/access needs and optional evacuation notes; saved to additive `readiness` preference keys (`plan_*`) with synchronous `commit()` so it survives force-stop/restart. Status is honest (`No emergency plan yet` → `Emergency plan started · N of 4 recorded` → `Household emergency plan ready`) and ARK never invents contacts or a meeting place. The plan is not bundled in downloads or shared packages. Covered by 7 new `EmergencyPlanTest` tests and an expanded emulator smoke persistence step.
- IMPLEMENTED — LAWFUL KNOWLEDGE CATALOGUE: `KnowledgeCatalog` expanded from 12 to 26 verified official sources (added 2026-12-23: BOM, Victoria SES, Australian Dept of Health, FSANZ, US FEMA, US NWS, US EPA Drinking Water, PHAC Canada, Environment Canada Weather, NHS UK, UK Met Office, ECDC, OpenStax, Appropedia). URLs live-checked; entries remain online-collection links with truthful access/format/licence notes, no fabricated offline claims. Acquisition now exposes 13 verified Kiwix OPDS collections (Wikipedia, Wiktionary, Wikibooks, Wikivoyage, Wikiversity, Wikisource, Wikinews, Wikiquote, Project Gutenberg, Stack Exchange, TED, PhET, Other) through the existing download→verify→install→read path.
- IMPLEMENTED — FIXES AND LIFECYCLE: Ask ARK now shows the repair state for a metadata-only model known to have failed full SHA-256 (previously it could fall through to a draft failure); Home AI state/chip/action agree on repair; storage sufficiency check now accepts exact-fit downloads; `onResume` refreshes Home/Library/Setup state after returning from Reader or external screens; Library filter chips and empty/clear states are coherent; Reader contents list styling no longer hardcodes light-only colours.
- IMPLEMENTED — SMOKE HARNESS: `tools/smoke_scroll.py` centralises bidirectional sweep scheduling (3 steps one way, then 8-step alternating sweeps), content-safe gestures and post-swipe hierarchy checks; both `tools/android_ui_smoke.py` and `tools/android_update_smoke.py` use it; all existing semantic selectors/assertions preserved. Added pure `tools/test_smoke_helpers.py` (6 tests) and an emulator emergency-plan save/restart persistence check in the consumer flow (after restart the check enters More, where `Open preparedness` is near the top, rather than scrolling the longer Home page). Failure class recorded in `docs/DEVELOPMENT_CONTROL.md`.
- VERSION: `versionCode` 13 → 14, `versionName` `0.4.2-phase1d` → `0.4.3-phase1d`.
- PRESERVED (diff-audited): Reader bound-archive identity/continuity/bookmark/zoom and offline-only request handling; RULESET approval/install/authority; exact-evidence and checked-answer pipelines; Kiwix/model download queues and verification; APK update check; existing preference keys and content (only additive `plan_*` readiness keys added). No knowledge bundled in the APK; no verification, provenance or trust boundary weakened.
- TESTED (builder host, final source tree): `/tmp/ark-tools/gradle-8.10.2/bin/gradle :app:testDebugUnitTest :app:assembleDebug :app:assembleRelease --no-daemon -Pandroid.aapt2FromMavenOverride=/tmp/ark-tools/android-sdk/build-tools/35.0.0/aapt2` — BUILD SUCCESSFUL; 51 test classes, **329 tests, 0 failures, 0 errors, 1 skipped** (pre-existing `ModernZimFormatTest` skip), including 7 `EmergencyPlanTest` and 3 additional `KnowledgeCatalogTest` tests. `python3 -m py_compile` on all smoke tools and `python3 tools/test_smoke_helpers.py -v` — 6/6 OK. Catalogue URL check on all 26 entries: 20 HTTP 200; IFRC/CDC/FEMA 403 bot-blocks (previously confirmed via text-rendering fetch); Canada public-health home page had a transient fetch failure while its source remains the official canada.ca path verified by the catalogue agent; no URLs were invented.
- APK CANDIDATE (builder host): `app/build/outputs/apk/debug/app-debug.apk` — package `org.dialectik.ark`, versionCode 14, versionName `0.4.3-phase1d`, minSdk 26, targetSdk 35, native-code arm64-v8a/armeabi-v7a/x86/x86_64, SHA-256 `72ced7f585c19aaa774c41576d127fc7b73de9875088d1b2a24ef847da9e028d`, signed with the host debug certificate `84b211b2…621dca` (usable for fresh install/emulator testing; not an in-place update for the legacy Motorola install or the stable CI chain). `app/build/outputs/apk/release/app-release-unsigned.apk` SHA-256 `c842abfe696923e3b0e06288ef49b602e7c0e0db05c49e7029ace539230a0810` (unsigned locally; CI signs the release with the stable secrets).
- SELF-VERIFIED: selector audit of every existing emulator anchor (`Your offline knowledge library`, `Open preparedness`, `Open knowledge sources`, `Open offline setup`, `Check for updates`, `Region: …`, `Download offline AI`, `Needs repair`, `Not downloaded yet.`, Reader `A+`/bookmark controls, acquisition labels); traced the new emergency-plan smoke steps against the implementation and additive preference keys; checked quick tiles/chips/tabs expose text and clickable/selected semantics; verified no existing preference key was renamed/cleared and no source URL/checksum was fabricated. Builder self-verification is not independent audit.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO. Android emulator smoke/update-smoke for this exact commit awaits the CI run triggered by pushing this commit; the builder host did not run an emulator.
- REMAINING BLOCKERS (unchanged): exact-SHA CI build + Android smoke + update smoke + publication must be green before release 14 can be published; checked answers remain blocked (no genuine edition-matched RULESET); compressed-ZIM physical-device gate remains outstanding; the one-time legacy Motorola signer migration remains required; Motorola Edge 60 Fusion physical acceptance is not complete. Phase 1D is **not GREEN**.

# Phase 1D — APK install/update release path closeout (2026-12-23)

Starting HEAD: `dd7dc836de320d6a145b4c61ae2750e5ee5cb74c` on `dev/phase1d` (live `origin/dev/phase1d` verified identical before changes; working tree clean). Durable context baseline remains `81d36ba7aa8ff5d37b0ec4f7548a975b2b929eb7`.

- RECORDED CI ONCE: run `51327633700` at `dd7dc836de320d6a145b4c61ae2750e5ee5cb74c` concluded **failure**. The `build` job succeeded including unit tests and **Assemble signed release APK**; the `android-smoke` job failed (consumer-flow `Open preparedness` scroll timeout, model-lifecycle `Not downloaded yet.` scroll timeout, live model-catalogue `Couldn't start the model download`); `publish-phase1d-apk` was skipped because it requires `android-smoke`. Per scope this run did not redo the smoke scroll fix or re-investigate the model download failure.
- STABLE SIGNING / RELEASE CHAIN VERIFIED (static, builder host): `ARK_KEYSTORE_BASE64`, `ARK_KEYSTORE_PASSWORD`, `ARK_KEY_ALIAS`, `ARK_KEY_PASSWORD` are configured in GitHub Actions. Release `ark-apk-12` is published from `468b39bb21642b18ea750be09a08a91e200b03f9` with asset `ARK-12-0cf9aeb5ee63da5bbc29fcebee6236dbffa454ad991bcc3e35b89f748d68a471.apk`. The signed release artifact uploaded by run `51327633700` (`app-release.apk`, versionCode 13) has the **same stable single signer** `0cf9aeb5ee63da5bbc29fcebee6236dbffa454ad991bcc3e35b89f748d68a471` (`CN=ARK Release, O=Dialectik, C=AU`). Both APKs have applicationId `org.dialectik.ark`, minSdk 26, targetSdk 35, versionName `0.4.1-phase1d` → `0.4.2-phase1d`, versionCode 12 → 13, and are not debuggable. Both package native code for `arm64-v8a`, `armeabi-v7a`, `x86` and `x86_64`; do not call this universal — the offline model planner still requires `arm64-v8a` or `x86_64` and model runtime compatibility is checked at install.
- IMPLEMENTED: `tools/android_update_smoke.py` — emulator proof of fresh install of the previous stable release, UI-created user state (Water 12 L and Region Australia; release builds are not debuggable so no `run-as` seeding), stable-to-stable update via the Android package manager (`adb install -r`), assertion that a same-signer older build is rejected (`VERSION_DOWNGRADE`) without changing the installed build, UI verification that updated build 13 retains the saved supply/region, and a clean fresh install of the current release with empty user state.
- IMPLEMENTED: `.github/workflows/build.yml` — `android-update-smoke` job discovers the newest published release below the current versionCode carrying the same stable signer, downloads that real release asset, statically verifies package id/versionCode/non-debuggable/single signer, then runs the update smoke; `publish-phase1d-apk` now requires `[build, android-smoke, android-update-smoke]`, refuses debuggable APKs, refuses a versionCode lower than any published release, and refuses publication when the APK signer does not match the prior stable release signer (so an update can never silently break in-place data preservation). Idempotent exact-commit/documentation-only publication handling from `7f0e5fe` is retained. The build job now also records release badging, signer and SHA-256 in its log.
- IMPLEMENTED: `ArkAppUpdatesTest` adds explicit build 12 → 13 compatible-update selection and current/different-signer edge coverage.
- TESTED (builder host, exact final tree): `:app:testDebugUnitTest` with `-Pandroid.aapt2FromMavenOverride=/tmp/ark-tools/android-sdk/build-tools/35.0.0/aapt2` — BUILD SUCCESSFUL; 317 tests, 0 failures, 0 errors, 1 skipped (pre-existing `ModernZimFormatTest` skip), including 3 `ArkAppUpdatesTest` tests. Workflow YAML parsed successfully; all embedded `run:` scripts passed `bash -n`; the publication signer-chain precheck was rehearsed read-only against the live `ark-apk-12` metadata and accepted the matching signer.
- SELF-VERIFIED: confirmed both real APK files (`ark-apk-12` asset and run `51327633700` release artifact) with `aapt dump badging` and `apksigner verify --print-certs`; checked update-smoke selectors against both the release 12 UI and current UI; checked the publisher refuses downgrade/signer-chain breaks rather than publishing an update that cannot preserve data. Builder self-verification is not independent audit.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO. The new emulator update smoke still requires the exact-SHA CI run for this commit; the Android package-installer user confirmation and Motorola Gate G remain physical-device gates. Release 13 is prepared and signed but **not published** yet because publication correctly requires the exact-tested-commit Android smoke gate, which run `51327633700` failed.
- ONE-TIME MIGRATION REQUIREMENT (unchanged): the legacy Motorola install certificate `dce6c45c276f9b1293a13d2ea5b47813d764b8a697f8f15cd245471d4d7442b2` came from an ephemeral hosted debug keystore whose private key is unrecoverable. No APK can update that installation in place; the owner-approved extraction/restore migration documented in the 2026-12-22 entry is still required once. The stable-signed release chain is release 12 (`0cf9aeb5…`) → release 13 (`0cf9aeb5…`); never create a replacement key and claim update compatibility.
- REMAINING RELEASE BLOCKERS: exact-SHA `android-smoke` failure on the UI scroll selectors / live model download prevents publication by design; release 13 publication awaits a green run after that smoke issue is resolved. Checked answers remain BLOCKED (no genuine edition-matched RULESET); compressed-ZIM physical-device gate remains outstanding; Phase 1D is not GREEN.

# Phase 1D — Architectural UI/UX rebuild: Field Desk shell (2026-12-23)

Starting HEAD: `468b39bb21642b18ea750be09a08a91e200b03f9` on `dev/phase1d`. This is a UI architecture pass only; it does not resolve the APK-update or offline-model-download blockers below and Phase 1D is **not GREEN**.

- IMPLEMENTED: New app shell in `MainActivity`/`ArkUi` — persistent region-aware emergency strip and Emergency page (dialer intent via `ACTION_DIAL`, back-to-origin), page subtitles, restyled bottom navigation, state chips (ready/working/blocked/neutral), rows, progress bars and a single emergency colour. Home is now a Field Desk driven entirely by real state (`FieldDesk.kt` pure logic + live pack/model/download/region/checking counts): readiness headline, blockers with next actions, continue-reading from exact Reader continuity marks, library size/verification summary, knowledge-domain grouping, AI and region cards. Library is domain-grouped with a filter field, per-pack state chips and a source-detail sheet (reader/check-access/entries/original-source/checksum/technical-details/remove). Ask ARK opens with an honest "can use" status (installed packs, model name/size identified by full inspection state, checking availability, selected model priority when chosen), pack-based suggestions, and the existing unverified-draft and checked-answer flows unchanged. Search groups installed articles, pack names, available online sources and saved sources, records recent searches (new `catalogue.recent_searches` key), and supports saving excerpts (new additive `saved_sources` preferences store; nothing existing overwritten). Preparedness is reorganised into practical domains (Water, Food, Medical, Power, Communications, Shelter, Navigation, Safety, Household) showing recorded supplies, installed knowledge and honest missing states, linked to the existing supplies/directory flows. Downloads show state cards with progress and retry/alternatives; every pre-existing action label and handler was preserved (smoke anchors audited). Version code 12 → 13 (`0.4.2-phase1d`) so the in-app updater can offer this build.
- PRESERVED (diff-audited): Reader (`ReaderActivity` untouched), RULESET approval/install/authority paths, exact-evidence and checked-answer pipelines, Kiwix/model download queues and verification, model selection/install/check/remove, APK update check, and all existing preference keys/content. The only persistence additions are the two new additive stores above; no existing keys were renamed, cleared or re-interpreted.
- TESTED (builder host, exact final tree): `:app:testDebugUnitTest :app:assembleDebug :app:assembleRelease` — BUILD SUCCESSFUL; 313 unit tests, 0 failures, 0 errors, 1 skipped (pre-existing `ModernZimFormatTest` skip), including 10 new `FieldDeskTest` tests for domains, source states, summary honesty, emergency numbers, preparedness states, saved sources and recents. The host is arm64 with x86_64 SDK tools emulated via qemu wrappers and `-Pandroid.aapt2FromMavenOverride`; CI on x86_64 remains the authoritative build/smoke evidence.
- SELF-VERIFIED: builder diff audit of every touched function handler (identical continuations re-attached in new containers), smoke-anchor audit of all exact labels the emulator journey taps, and adversarial checks that no summary can claim readiness without real pack/model state. Builder self-verification is not independent audit.
- INDEPENDENTLY AUDITED: NO. PHYSICALLY DEVICE-VERIFIED: NO. An in-place install attempt on the Motorola from the builder host was refused by the shell context (`INTERACT_ACROSS_USERS_FULL`) before any signature check, and the locally built debug APK (`84b211b2…`) cannot update the legacy install (`dce6c45c…`) in place in any case; the legacy installation was not touched. Visual/device acceptance requires the CI Android smoke on the exact commit plus owner inspection on the Motorola.
- REMAINING BLOCKERS (unchanged): stable-signing GitHub secrets unset so publish remains skipped and no APK can update the legacy Motorola install in place (owner migration path in the 2026-12-22 entry below); checked answers remain unavailable (no genuine edition-matched RULESET publisher package); compressed-ZIM physical-device gate still outstanding.

# Phase 1D — Release/signing reconciliation and real-source verification (2026-12-22)

Starting HEAD: `aacb808b120350192fc34f752a4f8f85d16f51d3` (CI #203 `50654324288` PASS: build + Android smoke; publish skipped; no GitHub Releases).

PUBLISHING BLOCKER (established from workflow + logs + artifacts):
- Workflow wiring is correct: build job declares `outputs.stable_signing` from the signing step, and publish requires it to be `true` on a push to `dev/phase1d`.
- `gh secret list` is empty, and the #203 artifact is signed with the auto-generated Android Debug certificate (`17478a49…12bdd`), so `ARK_KEYSTORE_BASE64` is unset. That is the sole reason publish was skipped.
- Every CI artifact carries a different ephemeral debug certificate because each runner generates its own debug keystore: #199 `65f5576e…41966`, #200 `9f0a23b3…0b19a2d088685bca0db`, #202 `dce6c45c…471d4d7442b2`, #203 `17478a49…670cd12bdd`. Any install made from those artifacts can therefore never be updated in place by a later CI build — this is the mechanism behind the forced uninstalls on the Motorola, not an app defect.
- OWNER ACTION: identify the installed build's public certificate fingerprint (read-only Termux procedure in the handover report; return only the fingerprint + About version/build). If its private key is retained (e.g. a local debug keystore), configure `ARK_KEYSTORE_BASE64`, `ARK_KEYSTORE_PASSWORD`, `ARK_KEY_ALIAS`, `ARK_KEY_PASSWORD` from that keystore in GitHub Actions secrets and dispatch the workflow on `dev/phase1d`; publish now also runs on `workflow_dispatch`. If the key is unavailable, no APK can update that install in place and an owner-approved one-time migration is required (inventory below). Never paste secrets into chat or commit them.

DATA INVENTORY IF THE LEGACY KEY IS UNAVAILABLE (uninstall loses internal storage; `allowBackup=false`, no export UI exists):
- Lost: supplies/household/region/settings (`readiness`, `resources`, `catalogue`, `assistant_scope` preferences), reader bookmarks/history incl. legacy unbound records (`reader` preferences), archives registry (`library` preferences), in-progress/completed app downloads and managed downloaded ZIM copies (`Android/data/org.dialectik.ark/files/Downloads`), installed model generations (`files/models`), archive verification indexes, installed RULESET payloads and approvals (`files/rulesets`, `files/ruleset-approvals`).
- Survives physically (user-supplied originals outside app storage): SAF-imported ZIM files, manually supplied `.litertlm` files, RULESET package files. After reinstall these must be re-imported/re-selected by the user; SAF permissions are re-granted via the picker, content bindings are re-established by scan, and RULESET approval must be explicitly re-confirmed for the exact bytes (approval validation is not weakened to ease migration).
- Re-downloadable: catalogue knowledge packs and catalogue models (publisher-signed metadata re-verified on install).

REAL-SOURCE VERIFICATION PERFORMED ON THE BUILDER HOST (2026-12-22, not device evidence):
- All three catalogue models are public and not account-gated (HF API `gated=false`): SmolLM2-135M 142,819,328 B SHA-256 `ccdc5c85…969c37`; SmolLM2-1.7B 1,730,949,280 B `3c3e6931…f8f1`; Gemma 4 E2B 2,481,831,936 B `3bbd6af6…7415`. Range requests return `LITERTLM` magic and totals matching the API, exactly as ARK's `verifyDownloadSource` requires.
- Full 135M publisher download completed here and its SHA-256 matches the publisher LFS oid exactly.
- LiteRT-LM Android 0.18.1 AAR ships both `arm64-v8a` and `x86_64` natives.
- Real Kiwix edition `wikipedia_en_nollywood_maxi_2026-10` resolved through the app's OPDS+metalink path: exact size 22,470,069 B, SHA-256 `faa53e0c…f72aa3`. Full download matches the meta4 SHA-256, and ARK's own JVM reader (bound archive + directory + provenance blob reads) opened the expected "Nollywood" article and decoded 12 further compressed articles from the real archive (one-off probe, not committed).

CHANGES IN THIS REMEDIATION:
- `ca2ba64`: model-load and generation deadlines separated (init 300s, generation 180s); engine loading no longer shares the single-response budget.
- `d82e94c`: live smoke now imports the fixture pack after installing the 135M model, asks a grounded question, requires the unverified-draft card with retrieved excerpts, and opens the citation in the Reader (generation was previously exercised nowhere).
- `cc601b0` (after CI #205 reproduced the draft failure on the emulator): generation now passes an explicit `maxOutputToken` bound derived from ARK's output contract; previously a small model could decode unbounded until the caller deadline refused the whole response. `28680ce` captures the exact failure text via View details in smoke diagnostics; `5ad912b` scrolls down-only to the excerpts section below a full-length answer.
- Exact-SHA CI #207 (`51177078965`) on `5ad912b`: PASS (build + full Android smoke incl. live 135M download → verify/install → grounded Ask generation → excerpt citation → Reader). Publish still skipped: stable-signing secrets remain unset (owner action above).
- One-product journey walk (2026-12-23): OPDS now often advertises a direct `.zim` link with no checksum, which silently skipped publisher verification ("Publisher SHA-256 unavailable" in the confirmation dialog, CI #210 screenshot). Fixed by synthesizing the beside-the-file `.zim.meta4` URL for `*.kiwix.org` hosts at parse time (`bcd342f`, +3 parser tests: direct-kiwix, direct-non-kiwix, explicit-meta4). Live smoke now performs the real acquisition journey (`67ae981`): smallest catalogue pack (Nollywood, 22 MB) → confirmation shows "Publisher checksum available." → Download → force-stop mid-transfer → reopen → publisher verify → Library → search → Reader. CI #211 exposed that the interruption raced tap/task persistence; download task records in both queues now use synchronous `commit()` (`9af0fa9`) so a process kill cannot orphan a live DownloadManager download, and smoke waits for task registration before force-stopping (`52de2b8`, smoke job cap raised to 25m). Exact-SHA CI #212 (`51223449367`) on `52de2b8`: PASS — build + full smoke incl. real Kiwix acquisition and grounded Ask generation. Evidence levels: emulator + unit tests + builder-host real-archive reads; Motorola physical acceptance still outstanding. Checked Answers remain BLOCKED (no genuine edition-matched RULESET); unverified-draft distinction preserved.
- Release/debug separation hardening: the build job now also assembles the **release** variant (signed only when the stable-signing secrets are present) and uploads it as `ark-release-apk`; the publish job publishes that release APK — never the debug artifact — with an explicit `app-release.apk` presence guard (an unsigned build would be `app-release-unsigned.apk` and fail safe). Publish-job signer parsing was made format-robust (accepts both `Signer #1 certificate …` and `V2/V3 Signer: certificate …`, requires exactly one signer), after a local rehearsal showed the old `^Signer #1` pattern would not match current apksigner output. Rehearsal (throwaway key in `/tmp`, deleted afterwards; never committed): release Kotlin compiles with signing env present; a throwaway-signed APK passes the exact publish verification snippet (versionCode parse, single-signer extraction, `ARK-<code>-<digest>.apk` naming compatible with `selectArkUpdate`). Live publication still requires the owner to configure the four GitHub Actions secrets and dispatch — until then publish remains skipped by design.

LEGACY SIGNER DETERMINATION (2026-12-22, owner-measured on the Motorola):
- Installed ARK certificate SHA-256 `dce6c45c276f9b1293a13d2ea5b47813d764b8a697f8f15cd245471d4d7442b2` — exact match with CI #202's ephemeral Android Debug certificate.
- The corresponding private key is **unrecoverable**: #202's build job ran on a hosted ephemeral runner (job log: "Hosted Compute Agent", `ARK_KEYSTORE_BASE64:` empty), Gradle generated `~/.android/debug.keystore` on that VM, no keystore was uploaded (artifacts are only `ark-debug-apk` + `ark-android-smoke`), and the workflow uses no cache. No keystore files exist in the repository or on the builder host. Therefore no APK can ever update the legacy install in place; Android's signature check is mathematical, not a policy setting.
- The legacy build is debuggable (`android:debuggable=true` verified on the #202 APK via `aapt`), so its internal state can be extracted read-only with `adb shell run-as` before any migration.
- SAFEST MIGRATION (owner-executed, nothing uninstalled yet):
  1. Generate a new permanent keystore on the owner's machine (RSA 4096, long validity), back it up in two places (password manager + offline copy) — losing it repeats this migration. Configure `ARK_KEYSTORE_BASE64` (base64 of the file), `ARK_KEYSTORE_PASSWORD`, `ARK_KEY_ALIAS`, `ARK_KEY_PASSWORD` in GitHub Actions secrets only; never chat/commit.
  2. Dispatch *Build debug APK* on `dev/phase1d`; publish creates Release `ark-apk-12` asset `ARK-12-<new-cert-digest>.apk`. Verify the asset digest equals the new keystore's public certificate.
  3. Extract from the legacy install via adb while it is still installed: `shared_prefs/reader.xml`, `readiness.xml`, `resources.xml`, `catalogue.xml`, `assistant_scope.xml`, and optionally the whole `files/models/` tree (pointer + generation metadata + model file). Record supplies/settings from the UI as a sanity cross-check.
  4. Restore subset into the new stable-signed (still debuggable CI) install via `run-as ... dd of=...` before trusting it: reader continuity (bookmarks/history are keyed by packageId+content SHA-256, so they reattach when the same content is re-registered), readiness/resources/catalogue/assistant_scope preferences, and `files/models/` (ModelStore re-verifies pointer, metadata identity, length and full digest before any use). Do **not** restore `library.xml` (dead SAF grants and deleted managed paths — re-import originals instead; identity is deterministic), download-queue preferences (stale DownloadManager ids), or RULESET approvals/payloads (fresh explicit user confirmation is required by design; approval validation is not weakened).
  5. Only then uninstall the legacy build, install the stable-signed APK, push the extracted subset, launch and verify: region/supplies/household present, re-import ZIM originals (or re-download), bookmark reattaches on the identical article, model verifies or is re-downloaded from the catalogue, RULESET re-approved only if a genuine package is supplied.
  6. Prove permanence afterwards with the next build (`versionCode` 13): More → Check for updates → in-place update with data retained.
- Until step 1 is done the legacy install stays exactly as it is; no destructive action has been taken or is recommended before the owner reviews this path.
- This commit: publish job also runs on `workflow_dispatch`; `versionCode` 11 → 12 so the next stable-signed build supersedes the debug-signed 11.

EVIDENCE LEVELS: unit tests and emulator smoke (CI) cover catalogue resolution, 135M download→verify→runtime-init→restart, fixture-based reading and (from this change) grounded generation; builder-host checks above cover publisher sources and the real small ZIM through ARK's reader. PHYSICALLY DEVICE-VERIFIED: NO. Genuine Ask ARK inference on the Motorola, real Kiwix acquisition on device, legacy in-place update, and checked answers (blocked: no genuine edition-matched RULESET publisher package exists) remain outstanding. Phase 1D is NOT GREEN; Phase 2 has not started.

# Phase 1D — APK updates and direct offline AI acquisition

- Baseline: `5008a89dc7c6489222f6271bfae2f2d9e9c23973` (CI #202). Application ID remains `org.dialectik.ark`; this build is version code 11.
- IMPLEMENTED: More → Check for updates finds newer official GitHub APKs with the installed signing certificate. Android handles user confirmation and enforces signing and version compatibility during install. The original app and its data stay in place when no compatible update is offered.
- IMPLEMENTED: CI can publish an exact tested APK as a Phase 1D prerelease after build and smoke succeed and stable signing is configured. Set `ARK_KEYSTORE_BASE64`, `ARK_KEYSTORE_PASSWORD`, `ARK_KEY_ALIAS` and `ARK_KEY_PASSWORD` using the existing certificate for the installation being upgraded. Default debug APKs remain CI test artifacts. A previous APK signed with an unavailable key cannot be upgraded in place by changing the version code.
- IMPLEMENTED: The catalogue uses the public SmolLM2 135M and 1.7B bundles and native Gemma 4 E2B, replacing the account-gated lightweight model and the Web-specific expanded bundle. A bounded request checks the pinned binary URL, size and format before Android queues the download. Installation still checks the complete publisher SHA-256 and initializes LiteRT-LM before replacing the active model.
- SELF-VERIFIED: Anonymous range requests returned the LiteRT-LM signature and publisher sizes for all three configured files. The full SmolLM2 135M download matched its 142,819,328-byte size and publisher SHA-256. The pinned Android LiteRT-LM AAR packages arm64-v8a and x86_64 runtimes.
- TESTING: Exact-commit CI runs the existing unit tests and emulator smoke, including a live lightweight model download and runtime-checked installation, plus the live Kiwix catalogue. Use the run on the commit containing this entry for its observed status.
- INDEPENDENTLY AUDITED and PHYSICALLY DEVICE-VERIFIED: Pending for this change. Verify an in-place upgrade using matching APK signatures and repeat real model download, generation and offline library grounding on the Motorola Edge 60 Fusion. Phase 1D remains pending.

# Phase 1D — In-app acquisition foundation\n\nActive development branch: dev/phase1d\nBaseline: Phase 1C HEAD 613147591b3136fa5861cfb7d9583875a2a4d4ad.\n\nGoal: make normal setup download offline AI models and knowledge packs inside ARK while preserving existing verification/install boundaries. Manual file import remains an Advanced fallback. Do not call Phase 1D GREEN before independent audit.\n\n# Active ARK checkpoint

Active branch dev/phase1c. Canonical development control: AGENTS.md + docs/DEVELOPMENT_CONTROL.md.

## Phase 1C — Consumer Experience Foundation

- BASELINE: dev/phase1b at `dc7a594c0886a55fefee038684b9d737223c1c55`, CI #143. This entry covers the consumer UI branch only.
- IMPLEMENTED: Home, Library, Search, Ask ARK and More tabs. Setup and preparedness have their own screens. The library presents offline knowledge packs and keeps original previews and file checks accessible. Exact search separates saved articles, pack names and online sources.
- IMPLEMENTED: Answer blocks render the existing validated lines with one evidence-bound button per source. Opening a source shows that exact excerpt and source identity. Refusals replace the previous answer and controls. Leaving Search or Ask ARK drops the visible result, so an earlier session’s matches and source actions cannot reappear after a pack or model changes. Knowledge rules still require approval of the exact file, with its checksum shown at confirmation.
- IMPLEMENTED: Shared day and night styles, scrollable layouts with a width cap, keyboard insets, larger touch targets and plain-language labels. Technical diagnostics remain accessible through details.
- SELF-VERIFIED: Reviewed the screen paths and compared the unchanged handlers for archive binding, model publication, rules installation and answer generation with the baseline. The four focused consumer presentation tests passed independently with Kotlin/JUnit. The first CI run caught an Android view/background property ambiguity in the new palette code, corrected in the current implementation.
- TESTING: The build workflow targets this branch and runs the existing unit suite, including consumer navigation and first-run presentation tests, then packages a debug APK. Check the exact implementation SHA for the CI result.
- EMULATOR SMOKE: CI installs the exact build artifact on Android 35 and checks Home, Library, Search, Ask ARK, settings, More, preparedness, dark mode, and larger text. Results and screenshots are attached to the CI run. The smoke test uses a fresh install with no knowledge packs or AI model.
- INDEPENDENTLY AUDITED and PHYSICALLY DEVICE-VERIFIED: Pending for Phase 1C. Review the narrow-screen layout, keyboard, empty/populated library, source buttons and post-refusal state on the target phone before promoting confidence.

## Confidence state — 2026-12-19 fresh independent evidence-boundary audit

Independent audit target: 4777f3e6d2ba2531e0681e407037d2679fa47eb5.

- DISPOSITION: PASS. No trust-boundary defect was found in the scoped evidence/retrieval/coverage boundary.
- TESTED: CI #60 completed successfully on the exact audited commit.
- INDEPENDENTLY AUDITED: YES for 4777f3e6d2ba2531e0681e407037d2679fa47eb5. The fresh audit treated implementation, tests, comments and prior handover claims as untrusted and re-checked the governed invariants.
- EVIDENCE IDENTITY: ZimBlobRead.evidenceItem frames package/document/revision/span identity and explicitly distinguishes null from present spans, including empty strings and delimiter/Unicode-bearing values.
- TEXT EVIDENCE BOUNDARY: ExactEvidenceSelector uses strict UTF-8 decoding, rejects NUL and disallowed C0/DEL/C1 controls, accepts valid literal U+FFFD and multilingual/supplementary Unicode, and bounds excerpts without splitting a surrogate pair.
- FAILURE PRESERVATION: malformed/truncated UTF-8, unsafe controls, empty decoded payloads and archive read failures remain explicit Unavailable outcomes/uncertainty rather than no-match or semantic evidence.
- RETRIEVAL/COVERAGE SEPARATION: exact retrieval leaves coverage NOT_APPLICABLE; COMPLETE retrieval does not imply SUPPORT. EvidenceAssessment is not produced by the current production path.
- ASSESSMENT AUTHORITY: missing, foreign, duplicate, ambiguous and UNKNOWN assessments fail closed; contradictory assessments preserve CONFLICTED state and conflicting evidence IDs.
- GROUNDING AUTHORITY: PACKAGE claims must cite SourceRefs present in the supplied EvidenceBundle; MODEL_UNVERIFIED and USER_SAVED_SYNTHESIS remain ungrounded and cannot seed SYSTEM_DERIVED grounding; ambiguous claim/parameter identities fail closed.
- PRODUCTION WIRING: the audited production path selects provenance-bearing evidence but does not fabricate EvidenceAssessment records or derive semantic support from retrieval, text, keywords or model output.
- TEST QUALITY: focused regressions attack the trust-boundary failure classes directly, including delimiter/revision/nullability identity collisions, malformed/truncated UTF-8, controls, valid Unicode, surrogate-boundary truncation, explicit unavailable outcomes, retrieval/coverage separation, assessment ambiguity and grounding-chain ambiguity.
- PHYSICALLY DEVICE-VERIFIED: NOT ESTABLISHED for real compressed ZIM; outside this audit and non-blocking for this disposition.

## NEXT

1. The evidence/retrieval/coverage boundary at 4777f3e6d2ba2531e0681e407037d2679fa47eb5 is safe to promote as the independently audited baseline.
2. Any later implementation that introduces an authoritative EvidenceAssessment producer or expands semantic authority must receive verification appropriate to that new trust-boundary change.
3. Do not treat this audit as physical compressed-ZIM device verification.

Physical compressed-ZIM device gate remains non-blocking and outstanding.


## Fresh independent audit — semantic-assessment authority slice
Audit target: b9131c51dbcbcf4b791d89d3e41761eca71f63a3. CI #62 was reported successful on that exact SHA.

- DISPOSITION ON AUDIT TARGET: FAIL.
- BLOCKING FINDING: `AvailableRuleset` was freely caller-constructible from a structurally valid manifest, caller-supplied `state = AVAILABLE`, and detached `SemanticEvidenceRule` records. `PackageManifest.problems()` validates metadata shape only; it does not establish that those rule records were parsed from the SHA-256/integrity-checked RULESET payload.
- FAILURE PATH: arbitrary detached rules could borrow an unrelated valid RULESET manifest and cause the producer to emit SUPPORTS, CONFLICTS or IRRELEVANT for exactly bound evidence, which could then promote `DeterministicCoverageEvaluator` despite no demonstrated package-payload authority.
- VIOLATED INVARIANT: semantic authority must derive from integrity/trust-checked installed package payload, not from an object that merely claims AVAILABLE RULESET state.
- REMEDIATION: fail closed. The producer now emits no assessments from caller-constructed rule structures. A future RULESET parsing/registration slice must introduce an integrity-bound, non-forgeable authority derived from the checked payload before semantic assessments can be enabled.
- REGRESSION COVERAGE: directly verifies that caller-constructed AVAILABLE rulesets with structurally valid manifests cannot fabricate SUPPORTS, CONFLICTS or IRRELEVANT or promote coverage.
- SELF-VERIFIED: remediation is structurally reviewed here; targeted CI is required on the final remediation SHA.
- INDEPENDENTLY AUDITED: NO for the corrected result. The audit found the defect; the correction was made in this same context and therefore requires another fresh independent audit.
- RULESET PARSING/REGISTRATION: NOT STARTED.


## Fresh independent re-audit — corrected semantic-authority commit

Audit target: `243681cdfb56c8e16724d1a3ea3b8082766dc8bc`. CI #66 passed on that exact SHA.

- DISPOSITION ON AUDIT TARGET: FAIL.
- NEW BLOCKING FINDING: `EvidenceAssessment` remained freely caller-constructible and `DeterministicCoverageEvaluator.evaluate` accepted those detached objects directly. A caller could bypass the disabled producer and manufacture SUPPORTS/CONFLICTS/IRRELEVANT semantic authority.
- FAILURE PATH: construct `EvidenceAssessment("selected-id", SUPPORTS)` for selected evidence and pass it directly to the evaluator; the audited target returned SUPPORTED without any integrity/trust-checked RULESET payload or deterministic authority path.
- VIOLATED INVARIANT: possessing or constructing ordinary Kotlin objects must not by itself grant semantic authority. Authority must be traceable to the integrity/trust-checked RULESET payload and deterministic validation path.
- REMEDIATION: semantic coverage now fails closed whenever evidence is present. Detached `EvidenceAssessment` values are structural candidates only and cannot promote coverage until a future non-forgeable integrity-bound RULESET authority path exists. Empty evidence remains structurally MISSING.
- REGRESSION COVERAGE: directly attacks detached SUPPORTS/CONFLICTS/IRRELEVANT/UNKNOWN objects, foreign/duplicate/incomplete assessment shapes and ambiguous evidence identity; none can promote semantic coverage.
- SELF-VERIFIED: code and regression intent reviewed in this remediation context; CI is required on the remediation SHA.
- INDEPENDENTLY AUDITED: NO for the corrected result. This context found and corrected the defect, so another fresh independent audit is required.
- RULESET PARSING/REGISTRATION: NOT STARTED.


## Fresh independent re-audit — semantic-authority fail-closed boundary

Audit target: `c74839fd4ae34bfe916973eab165ad9e485c0150`. CI #67 passed successfully on this exact SHA.

- DISPOSITION: PASS.
- INDEPENDENTLY AUDITED: YES for the corrected semantic-authority fail-closed boundary at the audit target.
- GOVERNING INVARIANT: ordinary caller-constructible Kotlin objects do not grant semantic SUPPORTS / CONFLICTS / IRRELEVANT authority; semantic authority must eventually be traceable to an integrity/trust-checked RULESET payload and authorised lifecycle path.
- ADVERSARIAL RESULT: no semantic-authority bypass was found in the bounded audited surface. `DeterministicAssessmentProducer.produce` emits no assessments from caller-constructed `AvailableRuleset` / `SemanticEvidenceRule` structures. `DeterministicCoverageEvaluator.evaluate` returns NOT_APPLICABLE whenever evidence is present regardless of detached SUPPORTS, CONFLICTS, IRRELEVANT or UNKNOWN assessments. Empty evidence remains structurally MISSING.
- CONSEQUENCE: fabricated AVAILABLE state; detached/injected/stale/substituted rules; package/version/payload, rule/proposition, evidence/SourceRef or document/revision/span mismatches; duplicate/ambiguous identities; foreign evidence; incomplete/partial assessments; retrieval/text/keyword/model output; and caller-controlled structures cannot currently promote semantic coverage because the authority-producing and authority-consuming paths fail closed before those values can acquire authority.
- INTEGRITY BINDING: authoritative RULESET parsing/registration remains NOT STARTED. This PASS does not assert that future RULESET bytes are correctly bound; it establishes that semantic authority is unavailable until such a non-forgeable binding path is implemented and separately verified/audited.
- REGRESSION COVERAGE: focused tests exercise detached AVAILABLE rulesets, caller-controlled semantic support, detached assessment support values, foreign/duplicate/incomplete assessment shapes and ambiguous evidence identity. CI #67 passed the committed suite.
- SCOPE: bounded semantic-authority re-audit only; no repository-wide audit and no physical-device claim.
- NEXT: do not treat this PASS as permission to skip audit of the future RULESET parsing/registration authority path. Any implementation that enables semantic assessments or semantic coverage promotion reopens this HIGH-risk trust boundary.


## RULESET exact-byte integrity root — builder slice

Starting HEAD: `03ecd959ed86ed86a804a9659ad4e93811641292`.

- IMPLEMENTED: exact RULESET payload integrity verification now requires a valid RULESET manifest, non-empty payload, exact declared byte length and SHA-256 over the exact bytes. Successful verification binds package ID, package version, digest and a defensive copy of the verified bytes.
- AUTHORITY LIMIT: the verified payload is an integrity fact only. It is not PackageLifecycle trust/registration/availability and cannot produce semantic assessments or promote coverage.
- FAIL-CLOSED COVERAGE: one-byte mutation, wrong digest, non-RULESET type, invalid manifest, empty/size-mismatched payload and byte-different equivalent-looking payloads are rejected in focused regression coverage.
- SEMANTIC BOUNDARY: caller-created AvailableRuleset, SemanticEvidenceRule and EvidenceAssessment values remain unable to grant SUPPORTS / CONFLICTS / IRRELEVANT authority.
- RULESET PARSING/REGISTRATION: NOT IMPLEMENTED in this slice.
- PHYSICALLY DEVICE-VERIFIED: NOT ESTABLISHED; compressed-ZIM device gate remains separate and outstanding.
- CONFIDENCE: IMPLEMENTED in builder context. TESTED/SELF-VERIFIED require CI on the final commit. INDEPENDENTLY AUDITED: NO; fresh independent audit required before this root is trusted downstream.


## Fresh independent re-audit — corrected RULESET exact-byte integrity

Audit target: `37ec8414809c010b7228a4c0a44beb3d08480a74`. CI #70 passed successfully on this exact SHA.

- DISPOSITION: PASS. No blocking or nonblocking trust-boundary defect was found in the bounded exact-byte RULESET integrity surface.
- INDEPENDENTLY AUDITED: YES for the exact-byte integrity boundary at the audit target.
- PROVEN BOUNDARY: a structurally valid RULESET manifest plus exact non-empty payload bytes must match the manifest's exact byte length and SHA-256 before an integrity fact is produced. SHA-256 comparison accepts valid uppercase/lowercase manifest hex by canonicalising the expected digest, while the produced digest is canonical lowercase.
- IMMUTABILITY / ALIASING: the verifier hashes the caller's exact ByteArray before any decoding or parsing, then VerifiedRulesetPayload takes its own private defensive copy. Its payloadBytes accessor returns a new copy on every access. Mutation of the original input or any returned byte array cannot mutate the private verified snapshot, digest/package identity, equality or hash code.
- CONSTRUCTION BOUNDARY: VerifiedRulesetPayload has an internal constructor, so ordinary external callers cannot directly construct the verified representation through its public API. This audit does not treat Kotlin module-internal visibility as future semantic authority; the object remains an integrity fact only.
- IDENTITY BINDING: successful verification binds package ID, package version, canonical payload digest and the verified byte snapshot. A payload cannot borrow integrity from another manifest unless its declared length and SHA-256 exactly match those same bytes; non-RULESET payload types and invalid manifests are rejected.
- ADVERSARIAL CASES: empty payloads, size mismatches, wrong digests, one-byte mutations, byte-different equivalent-looking payloads, invalid manifests and non-RULESET types fail closed. Package/version substitution changes the resulting identity rather than silently preserving the original package identity.
- AUTHORITY LIMIT: this integrity result is not PackageLifecycle trust, registration or availability. Caller-created AvailableRuleset, SemanticEvidenceRule, EvidenceAssessment, PackageState.AVAILABLE or other ordinary Kotlin objects cannot borrow it to manufacture semantic authority. DeterministicAssessmentProducer remains fail-closed and DeterministicCoverageEvaluator remains NOT_APPLICABLE whenever evidence exists; no production path audited here can promote semantic coverage to SUPPORTED/PARTIAL/CONFLICTED from this integrity primitive. Empty evidence remains structurally MISSING independently of RULESET integrity.
- RULESET PARSING/REGISTRATION: NOT IMPLEMENTED and not claimed by this audit.
- SCOPE: bounded exact-byte integrity re-audit only; no repository-wide correctness claim and no physical-device claim.
- CONFIDENCE: TESTED — YES (CI #70); SELF-VERIFIED — builder evidence exists but was not promoted by this audit; INDEPENDENTLY AUDITED — YES at `37ec8414809c010b7228a4c0a44beb3d08480a74`; PHYSICALLY DEVICE-VERIFIED — NO / not established.


## RULESET strict parsing / integrity registration — builder slice

Starting HEAD: `91b74c36e5da3df1526fa50c7fab46c8b5b02842`.

- IMPLEMENTED: immutable verified RULESET bytes now feed a strict version-1 parser and integrity-registration boundary.
- STRICT PARSE: malformed UTF-8, duplicate JSON keys, unknown/missing schema fields, unsupported schema versions, non-integer schema values, duplicate rule IDs, blank required identities, invalid support values, malformed surrogate escapes and trailing data fail closed.
- IDENTITY: successful registration retains the verified package ID, package version and exact payload SHA-256 while parsing deterministic rule/source fields, including preserving null versus empty span IDs.
- CONSTRUCTION BOUNDARY: verified and integrity-registered representations use private constructors; ordinary callers must pass through exact-byte verification and strict registration rather than constructing equivalent public data objects.
- AUTHORITY LIMIT: integrity registration is not PackageLifecycle trust/availability and does not grant semantic authority. `DeterministicAssessmentProducer` remains disabled and `DeterministicCoverageEvaluator` remains fail-closed for evidence.
- OUT OF SCOPE: semantic-authority reconnection, lifecycle-authorised ruleset availability, conflict/coverage promotion and physical-device verification.
- CONFIDENCE: IMPLEMENTED in builder context. TESTED/SELF-VERIFIED require CI on the final commit. INDEPENDENTLY AUDITED: NO; fresh independent audit required.


## Fresh independent audit — RULESET strict parsing / integrity registration

Audit target: `4094dbd385ce5039fcac5f6e117c1bc2054bcd86`. Exact-SHA CI #72 completed successfully.

- DISPOSITION: PASS. No demonstrated trust-boundary defect was found in the bounded RULESET parsing/integrity-registration surface.
- PROVEN BOUNDARY: exact RULESET bytes must first pass manifest/type/length/SHA-256 verification into an immutable `VerifiedRulesetPayload`; only those verified bytes can enter strict deterministic parsing and produce an `IntegrityRegisteredRuleset` bound to the verified package ID, package version and payload digest.
- CONSTRUCTION / CAPABILITY: `VerifiedRulesetPayload` and `IntegrityRegisteredRuleset` have private constructors. Ordinary production callers cannot directly manufacture either capability through Kotlin source; registration consumes the verified capability. Reflection is outside this audit by scope.
- PARSER: strict UTF-8 decoding precedes JSON parsing; malformed/truncated/overlong UTF-8 fails closed. JSON parsing consumes the full document, rejects malformed/truncated structures, duplicate decoded object keys at all levels, unknown/missing fields, wrong types, unsupported/non-integral/negative/oversized/leading-zero schema values, duplicate rule IDs, blank required identities, invalid/case-altered support values and malformed/unpaired surrogate escapes. Escaped and literal Unicode decode to the same string identity. Null and empty `spanId` remain distinct. An empty rules array is structurally accepted; no audited schema invariant requires at least one rule, and registration alone carries no semantic authority.
- IDENTITY / SUBSTITUTION / ALIASING: registration copies parsed rule collections and exposes copies; rule/source values are immutable data. Parsed rules cannot be substituted into another integrity-registered capability through an ordinary constructor. The registered package ID/version/digest come from the same verified payload capability whose defensive byte snapshot is parsed.
- LIFECYCLE SEPARATION: integrity registration does not establish `PackageLifecycle` TRUST_ASSESSED, REGISTERED or AVAILABLE. Caller-created `PackageState.AVAILABLE`, `AvailableRuleset`, `SemanticEvidenceRule`, `EvidenceAssessment`, retrieval/text/model output or other ordinary structures do not acquire authority from this primitive.
- SEMANTIC FAIL-CLOSED: `DeterministicAssessmentProducer` still emits no assessments. `DeterministicCoverageEvaluator` still returns NOT_APPLICABLE whenever evidence exists, irrespective of detached assessment values; this new registration primitive has no audited production route to SUPPORTED, PARTIAL or CONFLICTED.
- SCOPE / UNPROVEN: this PASS does not prove lifecycle-authorised RULESET availability, semantic-assessment authority, semantic coverage correctness, AI synthesis correctness, physical-device verification or repository-wide correctness.
- CONFIDENCE: TESTED — YES (exact-SHA CI #72); SELF-VERIFIED — builder evidence exists but is distinct from this audit; INDEPENDENTLY AUDITED — YES for the bounded parsing/integrity-registration boundary at `4094dbd385ce5039fcac5f6e117c1bc2054bcd86`; PHYSICALLY DEVICE-VERIFIED — NO / not established.


## RULESET lifecycle-registration capability — builder slice

Starting HEAD: `9cb7c574e46246afeb4f3eb15a3033f9202a4dde`.

- IMPLEMENTED: a private-construction lifecycle-registration capability can be produced only from an integrity-registered RULESET whose package ID, version and digest exactly match a valid RULESET manifest and whose explicit trust assessment is accepted.
- LIFECYCLE: the gate checks the canonical `INTEGRITY_CHECKED → TRUST_ASSESSED → REGISTERED` transitions rather than accepting a caller-supplied `PackageState.AVAILABLE` as authority.
- FAIL CLOSED: rejected trust and package/version/digest substitution are rejected.
- TRUST LIMIT: `RulesetTrustAssessment` is explicit caller-supplied deterministic policy evidence. This slice does NOT claim to implement or prove a publisher/signature trust engine, and the resulting capability is deliberately NOT semantic authority.
- SEMANTIC LIMIT: `DeterministicAssessmentProducer` remains disabled; detached assessments still cannot promote coverage.
- NEXT: independently audit this lifecycle-registration gate, then define the minimum separately justified trust policy required before connecting it to semantic assessment authority.
- CONFIDENCE: IMPLEMENTED in builder context; exact-SHA CI and fresh independent audit still required.


## RULESET lifecycle-registration remediation — builder slice

Audit finding remediated from target `1825759469dbf56ffb1d930cf3ee2186b9efe4fb`.

- FIX: removed the shortcut that inferred package-instance traversal merely from global `PackageLifecycle.allows(...)` checks plus caller inputs.
- INSTANCE BINDING: an `IntegrityRegisteredRuleset` now creates the `IntegrityCheckedRuleset` capability for its exact package/version/digest. Accepted trust advances that same capability to `TrustAssessedRuleset`; only that capability can advance to `LifecycleRegisteredRuleset`.
- IDENTITY: manifest package ID/version/digest are rechecked at the trust transition; substitution fails closed.
- TRUST LIMIT: accepted `RulesetTrustAssessment` remains explicit caller-supplied policy evidence, not publisher/signature trust.
- SEMANTIC LIMIT: lifecycle registration remains non-semantic; assessment production and semantic coverage promotion remain fail-closed.
- CONFIDENCE: IMPLEMENTED remediation; exact-SHA CI and fresh independent re-audit required.


## RULESET lifecycle capability constructor-forgery remediation

Starting SHA: `8c20f546597e124c39e8274746c78b1200a820f6`.

- AUDIT FINDING: fresh independent re-audit found that `TrustAssessedRuleset` and `LifecycleRegisteredRuleset` used Kotlin `internal` constructors, allowing ordinary production code in the app module to manufacture lifecycle capabilities without traversing the exact instance-bound `INTEGRITY_CHECKED → TRUST_ASSESSED → REGISTERED` chain.
- FILES CHANGED: `app/src/main/java/org/dialectik/ark/RulesetLifecycleRegistry.kt` and this relevant `CONTINUATION.md` handover section only.
- REMEDIATION: both privileged capability constructors are now private. `TrustAssessedRuleset` retains the exact preceding `IntegrityCheckedRuleset` capability and can be created only by the checked trust transition, which validates the matching RULESET manifest identity, accepted trust assessment and lifecycle legality. `LifecycleRegisteredRuleset` retains the exact preceding `TrustAssessedRuleset` capability and can be created only from that capability after the TRUST_ASSESSED → REGISTERED legality check. Package ID, version, payload digest and exposed rules therefore flow through the retained predecessor objects rather than caller-supplied replacement fields.
- TRUST LIMIT: `RulesetTrustAssessment` remains caller-supplied deterministic policy evidence only. No publisher/signature trust engine is claimed.
- SEMANTIC LIMIT: this remediation grants no semantic authority. `DeterministicAssessmentProducer` remains fail-closed and semantic coverage promotion remains fail-closed.
- REGRESSION/VERIFICATION: existing focused lifecycle regressions exercise accepted same-instance traversal, rejected trust, package/version/digest substitution and the semantic fail-closed boundary. On remediation implementation SHA `7d5938818056b4e73c5fdd92fa38abd54ebf847c`, GitHub Actions workflow #78 completed successfully running `./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon`.
- FINAL REMEDIATION IMPLEMENTATION SHA: `7d5938818056b4e73c5fdd92fa38abd54ebf847c`. The following documentation-only handover commit records this result.
- CONFIDENCE: IMPLEMENTED and TESTED. FRESH INDEPENDENT RE-AUDIT IS STILL REQUIRED. Do not call this slice GREEN and do not proceed to the trust-policy/semantic-authority NEXT slice until that re-audit passes.

## Phase 1B recent-development audit remediation

Starting SHA: `44d5ec2a162001e0aa80b636f5d06edd99dc994c`. The fresh independent phase-level audit returned **FAIL** at this SHA despite exact-SHA CI #79 passing.

| Blocking finding | Remediation |
|---|---|
| RULESET verification hashed mutable input before retaining its bytes | The verifier owns one snapshot before checking length and SHA-256. The private capability keeps that same snapshot and returns copies to callers. |
| A persisted SAF URI could lend an installed package ID to replacement ZIM content | Registration stores the archive size and SHA-256 with its package identity. Exact search and previews share one reopened-archive gate, validate the full content binding, and authenticate the chunks delivered to the reader. Source revisions use the archive digest. Local imports use the user-selected content binding. Publisher-verified downloads additionally match the recorded publisher size and digest at registration. |
| JSON Unicode escapes accepted non-ASCII hexadecimal digits | Escape decoding accepts only ASCII 0–9, A–F and a–f. Other input returns typed registration rejection. |
| Excessive JSON nesting could exhaust the stack before schema validation | Schema v1 allows four nested containers. Both object and array descent enforce this limit before recursion. Excessive nesting returns typed registration rejection. |

- IMPLEMENTATION FILES: `BoundZimArchive.kt`, `KiwixDownloadQueue.kt`, `MainActivity.kt`, `RulesetIntegrityVerifier.kt`, `RulesetRegistry.kt`, `BoundZimArchiveTest.kt`, `RulesetIntegrityVerifierTest.kt`, `RulesetRegistryTest.kt`, `docs/DEVELOPMENT_CONTROL.md` and `docs/NATIVE_ACCESS.md`. This handover is a separate documentation commit.
- TESTED: Focused standalone JUnit verification passed 40 tests first, followed by all 117 JVM tests. The local Android Gradle invocation could not acquire the Gradle cache lock. The exact implementation workflow completed the required `./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon` verification and uploaded the debug APK.
- IMPLEMENTATION SHA: `a546aa3c805818e76880e5edfb46848c995aa6bc`.
- EXACT-SHA CI: [GitHub Actions #80](https://github.com/dialectik144/ARK/actions/runs/50388535511) completed successfully on the implementation SHA.
- SELF-VERIFIED: checked concurrent RULESET snapshot consistency, same-URI/same-size/same-header replacement, mutation after archive open, valid ASCII escapes, invalid non-ASCII escape digits, and the depth boundary for both container types. Lifecycle predecessor binding and semantic fail-closed behavior are covered by their existing regressions.
- LIMITS: existing unbound entries require re-import. Legacy download verification flags require checksum verification again. Reads scan the full archive without retaining a second archive copy. Physical Android SAF behavior and large-archive latency remain unverified.
- CONFIDENCE: a fresh independent re-audit of the implementation and final remote HEAD is required. Leave the green audit designation and the trust-policy and semantic-authority slices pending.


## Minimum deterministic RULESET trust-policy boundary — builder slice

Starting SHA: `d8bd10d3f2ce58781de15d705b8bebbf72d49bf6`.

- IMPLEMENTED: a deterministic `RulesetTrustPolicy` evaluates an exact `LifecycleRegisteredRuleset` plus its matching valid RULESET manifest and can issue a private-construction `PolicyAuthorizedRuleset` retaining that exact lifecycle predecessor.
- POLICY CLAIM: current repository evidence justifies only `INTEGRITY_BOUND_IDENTITY`. The capability exposes the exact package ID/version/payload digest and fixed policy ID derived by the evaluator.
- FAIL CLOSED: manifest/package/version/digest substitution is rejected. The evaluator accepts no caller-supplied acceptance flag, policy ID, trust level, local-import claim, publisher claim, or replacement predecessor.
- AUTHENTICITY LIMIT: SHA-256/integrity does not establish publisher or authorship authenticity. Current RULESET flow has no signature/PKI publisher proof, so `publisherAuthenticityEstablished` is false and stronger trust remains unavailable.
- INSTANCE BINDING: the policy capability has a private constructor and retains the exact `LifecycleRegisteredRuleset`; authorisations are therefore instance-specific rather than transferable caller data.
- SEMANTIC LIMIT: `semanticAuthorityEligible` is false. `DeterministicAssessmentProducer` remains fail-closed and `DeterministicCoverageEvaluator` remains fail-closed. No semantic-authority bridge is implemented.
- TESTS ADDED: deterministic exact-identity authorisation, package/version/digest substitution rejection, separate-instance predecessor retention, no publisher/local-import authenticity elevation, and semantic fail-closed after successful policy evaluation.
- CONFIDENCE: IMPLEMENTED in builder context. Exact-SHA CI and later retrospective Sol audit remain required before downstream semantic-authority work is trusted.


## Semantic-authority bridge — builder slice

Starting SHA: `b341f88912f71bcb9f8679bb37f39cf33d6394c2` (CI #82 passed).

- IMPLEMENTED: a private-construction `SemanticAuthorityRuleset` can be minted only by `SemanticAuthorityPolicy` from the exact `PolicyAuthorizedRuleset` predecessor. It copies no caller-supplied rules or identity; rules come from the retained lifecycle predecessor.
- ASSESSMENT BINDING: authoritative assessment production requires the semantic capability and matches proposition ID, evidence ID, and exact `SourceRef`. Ambiguous evidence IDs are excluded.
- COVERAGE BINDING: authoritative coverage requires assessments privately minted for the exact same semantic authority instance. Detached or cross-instance assessments fail closed.
- LEGACY FAIL-CLOSED PATHS: caller-constructible `AvailableRuleset` still produces zero assessments. The existing two-argument coverage evaluator still returns NOT_APPLICABLE for present evidence regardless of caller-created assessments.
- AUTHENTICITY LIMIT: this bridge does not add publisher/authorship authenticity. It consumes only the previously established integrity-bound policy capability.
- TESTS ADDED: exact authority produces SUPPORTS/SUPPORTED; detached rules/assessments remain fail-closed; SourceRef replacement cannot borrow evidence identity; cross-instance authority swapping is rejected; ambiguous evidence IDs fail closed.
- RETROSPECTIVE AUDIT: this Instant-built slice remains inside the later Sol audit range beginning at `d8bd10d3f2ce58781de15d705b8bebbf72d49bf6`.


## Phase 1B targeted re-audit remediation — implementation handover

Failed audit target: `c267bdf1604102d56263809b076bbec2e6ee4377`.

- APPROVAL/AUTHORITY: exact user approval and the two semantic capability layers now use opaque interfaces backed by file-private implementations. Approval is created only by `RulesetApprovalStore.approveExact` after exact payload verification; reload reconstructs only an exact stored approval. Policy and semantic authority re-check exact package/version/digest and eligibility inside their production construction paths.
- EVIDENCE SNAPSHOT: authoritative evaluation owns copied evidence/source/list state before assessment. Assessments bind proposition ID, exact source, text digest and semantic-authority instance. Production coverage requires the exact proposition and rejects stale, foreign, changed or ambiguous evidence.
- SYNTHESIS PRESENTATION: model output remains a SELECT-only control signal. ARK renders source text without appending citation-looking text into the quote; generated source controls are displayed separately with citation ID, support and exact source identity. Conflict state directs the user to the source cards.
- RUNTIME: request deadline/cancellation remains caller-visible and fail-closed. LiteRT-LM close is non-blocking for the Assistant result path; active generation owns its conversation, and engine cleanup is scheduled only after active calls finish.
- MODEL PUBLICATION: validated models are published as immutable digest-named generations. A single atomically replaced active-generation pointer is the commit point. Candidate validation occurs before publication; reload verifies generation identity, metadata, size and full SHA-256.
- RULESET REPLACEMENT: Android exposes an import/replace approval flow. A candidate is verified before confirmation, installed only after exact approval, and catalogue publication replaces the prior active entry with the same package lineage only after successful installation. Cancellation/failure leaves the prior catalogue entry active.
- REGRESSIONS: updated model-store, trust-policy, semantic-authority, synthesis-output and catalogue tests cover explicit candidate validation, same-length model tampering, failed-candidate preservation, proposition-bound assessments, literal citation-like source text and single-active-entry RULESET replacement.
- IMPLEMENTATION HEAD: `258412cc5eade97a7e9ad9793a0fa2b64d0f93e3`.
- EXACT-SHA CI: workflow #141 completed successfully with `./gradlew :app:testDebugUnitTest :app:assembleDebug --no-daemon`.
- STATUS: implementation and configured tests are green. Phase 1B is NOT declared complete here; a fresh independent targeted re-audit is still required. Phase 2 has not started.


## Phase 1B targeted follow-up — active cancellation and line-specific sources

Starting HEAD: `1a6dbb0bc0daf3344c0632d405cf73b772932bd8`.

- RUNTIME: `ManagedRuntimeAdapter` now observes cancellation during active generation in short bounded wait slices. Cancellation or deadline expiry determines the caller result, signals the worker, and cannot be replaced by late output; a backend that continues running retains worker-owned completion and cleanup.
- PRESENTATION: Android now renders the existing structured synthesis lines directly. Each ARK-created `Source E#` control is attached to the exact evidence for its line and opens only that source. Citation-like text inside displayed material remains ordinary text. Refusal/failure clears prior interaction state.
- DISAGREEMENT: the deterministic disagreement line carries the assessed supporting and conflicting sides so their individual source controls remain inspectable.
- REGRESSIONS: focused coverage includes cancellation during genuinely non-cooperative generation, deadline return before late completion, exact line/source mapping, literal `[E#]` text and two-sided disagreement sources.
- LOCAL VERIFICATION: focused Kotlin/JUnit compilation and execution passed 21 tests. The normal Gradle command was attempted, but this workspace could not resolve the Android Gradle plugin from its restricted network and had no cached copy; exact-SHA CI remains required for the full unit suite and debug APK build.
- CONFIDENCE: IMPLEMENTED and focused TESTED in builder context. Full Gradle/Android build and fresh independent review remain outstanding. PHYSICALLY DEVICE-VERIFIED: NO. Phase 1B is not declared complete. Phase 2 has not started.


## Phase 1D acquisition and consumer-state remediation — builder checkpoint

Starting implementation: `e0aaee1a0f054399d78a3cea2847c83d7190a37f` (CI #152 built the APK but failed obsolete Android smoke expectations).

- IMPLEMENTED: use Kiwix's OPDS endpoint, resolve Metalink descriptors to actual knowledge-file downloads, retain whole-file size/SHA-256 when supplied and use advertised HTTPS mirrors. The existing verified archive binding and explicit library-add path remain in force. Added collection choices, retry/discard controls, unique destinations and honest completion copy.
- IMPLEMENTED: request Hugging Face file metadata, select the actual LiteRT-LM artifact at its immutable revision, and verify catalogue identity against the exact staged installation candidate before runtime validation and publication. Check space for both copies and reclaim the completed download only after installation. Manual model import is visible in setup.
- IMPLEMENTED: checked-answer readiness requires exactly one reconstructed authority with a supported/conflicting rule for a locally recorded pack identity/revision. The request still follows the existing exact evidence, proposition, assessment and synthesis validation path. Source presentation is unchanged. Fixed access dialog list visibility and identify situation/supplies as setup-preview inputs.
- OUTSTANDING BLOCKER: no genuine edition-matched consumer answer-checking catalogue/package publisher has been provided. Do not create synthetic production assessments for Wikipedia or imply that importing an arbitrary ZIM makes checked answers possible. The setup screen exposes the existing explicit file import and states this limitation. Search and original source access remain available.
- TESTS: added deterministic OPDS/Metalink, model URL, and exact approved-authority readiness regressions. Reworked Android smoke to cover current labels, file picker, real OpenZIM fixture, source details, scope controls, checklist/supplies persistence, calculator, restart, large text/dark mode and live provider discovery/confirmation. Live smoke cancels before multi-gigabyte downloads.
- VERIFICATION: Python smoke syntax checked locally. This workspace has no Android SDK/Gradle or full checkout; exact-SHA build, JVM tests, emulator and live catalogue checks are delegated to the existing CI workflow. A complete production model and knowledge download, valid checked answer, and physical-device review still require evidence.
- CONFIDENCE: implementation only until exact-SHA results are recorded; independent audit and corpus availability remain outstanding. Phase 1D is not GREEN. Phase 2 has not started.

CI #153 on `fca7a1789fcf393dcc5012439ab05a8279a00a0f` passed the unit tests and debug APK build, and installed the APK on Android 35. The new smoke run failed in the document-picker cancellation step: screenshot/XML confirmed DocumentsUI opened after the test had sent Back. Synchronize on picker visibility before canceling and keep UI dumps outside user document storage. Full smoke and live catalogue confirmation remain outstanding.

CI #154 on `78431addfe3644435a3743bb195b0e98fc1b55ca` again passed the JVM suite/build and emulator install. Screenshots confirmed Home, empty Library, acquisition, search/keyboard, empty Ask/setup, access selection and preparedness were exercised. The smoke test reached successful supply creation and then expected `12.0 L` where Android actually displayed `12 L`. Aligned the test with the real presentation, independently run the two live catalogues even if another smoke section fails, and removed the duplicate Offline setup heading. The actual provider checks and the rest of the emulator flow are pending.

CI #155 on `1f4eac0502a07cf1e7c0f40cd0fd7051e3021c26` passed unit/build and emulator installation; the live Hugging Face metadata and model selection/confirmation smoke passed. Actual Android import of the existing OpenZIM fixture succeeded but the exact-source search returned an unavailable outcome. The live OPDS catalogue returned real entries but the selected Metalink did not reach confirmation. The live OPDS advertised sizes in whole KiB; allow only sub-KiB rounding differences between that estimate and exact filename-bound Metalink size, keeping the exact download identity checks. The browser could not display the selected Metalink endpoint; the actual failure cause remains unconfirmed. The smoke now records the actual app error dialogs on either failure. No source-reader bypass or synthetic answer authority is being introduced.


### Founder requirements — APK delivery and visual identity (2026-12-19)

- Every new distributable APK must install as an in-place update to the existing ARK app, retaining application ID, compatible signing identity, and user data. Increase versionCode for each new distributed version; test upgrade from the previous distributed APK. Do not require uninstalling or clearing data. Preserve signing material securely; do not commit private keys.
- Provide a directly accessible APK download for each new distributable version wherever supported, with a versioned artifact and clear verification status.
- Refine the Android launcher icon/thumbnail into a sophisticated, distinctive, premium-looking ARK identity; use adaptive icon assets, legibility at small sizes, and coherent light/dark treatment. Do not change the application ID for the redesign.
- These are ongoing product requirements, not evidence of completed implementation or Phase 1D approval.


### Physical-device regression — knowledge installation (2026-12-19)

Founder screenshot shows Wiktionary in Simple English marked Downloaded; tapping Add verified Wiktionary in Simple English to library fails with Activity details: “The archive directory is incomplete or outside the reported file.” Library remains empty. A separate screenshot shows “Couldn’t read download details. Tap for details.” Exact selected edition, file length, digest and installed APK identity remain unconfirmed. Investigate archive directory interpretation, actual file length and download completeness using real provider archives; retain existing validation. Preserve downloaded files for diagnosis where possible. Add regression coverage for real download → verification → installation → offline search/read, not merely catalogue confirmation. Phase 1D remains NOT GREEN.


### Physical-device report — downloaded AI model unavailable

Founder reports an AI model had previously downloaded but did not appear accessible for use. Model identity, exact error, installation status and runtime initialization are not yet confirmed. Investigate download persistence, verification, registration, selection, runtime compatibility and initialization, including restart and in-place APK upgrade. Require a real downloaded supported model to become selectable and produce an offline response through Ask ARK; catalogue confirmation alone is insufficient. Provide actionable status and retry without unnecessary redownload. Do not mark Phase 1D GREEN until the consumer path is verified.


### Physical-device report — model recommendation and Ask ARK readiness

Founder reports the recommended AI model remains identical regardless of selected priority, and Ask ARK appeared unchanged after model download. Investigate priority state propagation, candidate eligibility, ranking and refresh; recommendations should respond to actual priority tradeoffs where eligible alternatives exist, and explain when the same model remains best or is the only compatible option. Verify downloaded model registration, active selection, runtime initialization and reactive readiness updates in Ask ARK, including restart and upgrade. Show distinct downloading, downloaded, verifying, installed, initializing, ready and failure states as applicable. Test priority changes against multiple eligible candidates and actual download-to-offline-response on Android. These are reported symptoms, not confirmed root causes or completed fixes.


### Founder UX feedback — visual identity and redundant preparedness checklist

Founder rejects current generic, soulless UI and redundant household checklist shown in physical-device screenshot. Redesign preparedness around actual household records, supplies and offline readiness; derive statuses from available records where justified, distinguish recorded from physically verified, and reserve manual confirmation for facts the app cannot establish. Remove duplicate entry and unnecessary modal interactions without losing useful functionality. Establish a coherent sophisticated ARK visual identity across launcher icon, typography, spacing, navigation, dialogs, controls, iconography and screen hierarchy. Proposed direction (not founder-approved final palette): restrained graphite/jade, subtle cartographic motifs, compact purposeful layouts; avoid repetitive oversized outlined cards and stock-looking dialogs. Preserve accessibility, offline functionality and existing data. Prioritize functional integration blockers before or alongside presentation changes; do not claim design implementation complete.


### Founder UX feedback — household essentials depth and navigation

Household essentials currently feels like preselected checkbox options or headings without deeper context. Replace shallow static categories with navigable thematic sections, relevant subcategories, contextual explanations, household records, inventory and links to available offline knowledge and Ask ARK. Examples: water, food, medical, energy, shelter/safety and communications; taxonomy is illustrative, not final. Use progressive disclosure, contextual recommendations and evidence-backed readiness where possible; distinguish missing content from available guidance and do not fabricate sources. Avoid duplicate data entry and preserve existing records. This is a product requirement, not implemented functionality.


### Founder-wide product design mandate — intuitive, seamless, professional ARK

Founder rejects the shallow supplies name/quantity/unit form and requests an intuitive, seamless experience across the entire app: user-friendly professional terminology, context only when useful, self-explanatory interactions, no bloatware or obvious explanatory filler, accessible to all ages and varying levels of expertise. Apply progressive disclosure, coherent visual identity, clear navigation, meaningful empty/loading/error states, accessible typography and touch targets, and useful cross-feature integration. Audit every screen, not only supplies. Supplies should support searchable common items, sensible category/unit defaults, quick quantity adjustments, optional expiry/location, custom entries, household-aware coverage estimates with explicit assumptions and limitations, and links to preparedness and offline guidance. Avoid invented inventory, false readiness, mandatory unnecessary fields, duplicate data entry, and features without demonstrated utility. Preserve local-first privacy and existing data. Treat these as founder requirements; illustrative UI/taxonomy is not final design approval. Validate representative first-time and returning-user flows on Android, including different text sizes and offline operation. Functional acquisition/runtime blockers remain release gates; this note does not claim implementation.


### Founder UX feedback — knowledge source directory

Replace the static More knowledge sources text dialog with a searchable, categorized, actionable directory. Each source must link directly to relevant official resource collections or supported downloads, not generic homepages; distinguish online browsing, supported in-app acquisition and manual import. Expand coverage across preparedness, health, water, sanitation, food/agriculture, repair, education, maps and regional resources. Candidate direct collections verified during feedback: https://www.redcross.org.au/emergencies/prepare/resources/ ; https://www.ses.nsw.gov.au/plan-and-prepare/emergency-planning-checklists ; https://www.cdc.gov/emergency/ . Retain and improve existing Kiwix, WHO, IFRC, FAO and Gutenberg entries; verify exact URLs and licensing before integration. Add source language, region, format, edition and availability where useful, link validation and graceful offline behavior. Do not imply external resources are installed or importable unless supported. This is a requirement, not an implemented change.


### Founder requirement — regional intelligence and future offline maps

ARK must support user-configurable country and region/state, optional consent-based location detection, manual override, travel/region changes and offline persistence. Localize relevant emergency contacts, official assistance, preparedness guidance, hazards, units and knowledge discovery by jurisdiction; e.g. NSW SES is relevant to NSW, not a default recommendation for US users. Keep global knowledge accessible, distinguish jurisdiction-specific from global sources, verify official links and emergency information, show source freshness and avoid assuming location when unavailable. Do not require precise location or continuous tracking; keep location local by default and explain any network use. Future roadmap: downloadable offline maps with selectable regional coverage, storage estimates, attribution/licensing, update management, offline search and location display where supported; assess offline routing separately. Integrate maps with preparedness and local resources without implying live hazard or emergency-service availability offline. Maps are a future feature, not a Phase 1D implementation requirement; regional UX requirements should inform architecture without displacing current functional release gates.


### Founder principle — universal and equitable access

ARK should provide uniform access to core functionality and information for everyone to the greatest practical extent. Regional personalization changes relevance and defaults, not entitlement or access to global knowledge; users can browse other regions and override filters. Maintain a common core experience across countries, ages, languages, accessibility needs, device capabilities and connectivity levels. Prefer multilingual and accessible presentation, low-resource/offline paths, transparent coverage gaps and consistent evidence standards. Avoid unnecessary account, location, payment or hardware barriers to core knowledge; respect lawful distribution, actual device limitations and source availability without promising identical content everywhere. Treat regional and language coverage gaps as improvement targets rather than hiding them. This is an ongoing founder principle, not a claim of implemented universal coverage.


## Phase 1D functional slices 1–4 — builder checkpoint (2026-12-19)

Starting SHA: `1923fd5` (CI #167 passed on the prior archive-reading slice).

- Slice 1 (`2010d7a`): Kiwix OPDS package identity now uses the exact archive filename stem (`kiwix.wikipedia_en_all_nopic_2026-06`, etc.) so flavours/snapshots reused under one `<name>` do not collide; edition identity consistency accepts installed Wikipedia edition stems in readiness planning. Catalogue client supports language-parameterized category queries with validated codes/counts; checksum client follows bounded HTTPS redirects; check/regression coverage updated.
- Slice 2 (`0e12643`): Hugging Face model resolution now ranks multiple real `litert-community` LiteRT-LM artifacts (`Balanced offline AI` preferred, backed by actual file size/SHA-256/revision resolved at request time; one unavailable candidate does not hide others). `ModelCatalogPlanner` combines device/API/ABI/storage eligibility with user priority; UI explains single-option and ordering rationales. `ModelStore.installedMetadata` supports lightweight UI rendering while `ModelStore.active` still verifies full digest before use.
- Slice 3 (`4a7a91f`): Ask ARK now uses an installed verified model to produce a separately labelled `AI draft · unverified` response from deterministic title/path-retrieved library excerpts (shown separately with exact source metadata). This is not checked or source-verified; the strict validated checked-answer path remains separate. `ZimDirectory.findPathPrefix` and retriever searches use exact-case plus lowercase/titlecase/uppercase variants for modern path ordering.
- Slice 4 (`c877125`): Replaced the static checklist and modal source list with a searchable, topic- and region-filtered Knowledge source directory (12 official/regional entries, selected region ordered first, global sources always retained, local persisted region preference, explicit in-app/online/manual distinctions and direct prepared-source URLs). Supplies inventory is now a searchable persistent list with common-supply picker, custom add/edit, +/-1 quantity controls, optional validated expiry/location, deterministic category inference, editable household size and deterministic category coverage; water coverage is explicitly a 4 L/person/day planning estimate, not a safe ration. Preparedness overview/categories and More/Acquire link into the directory. Smoke flow updated to exercise directory region selection, common supply reflection, persistence, quantity adjustment and removal. Docs updated for the directory, supplies and removal of the old checklist.

VERIFICATION BOUNDARIES:
- IMPLEMENTED: all four code slices above are committed on `dev/phase1d` up to `c877125`.
- TESTED (builder context only): Python smoke syntax compiled; targeted unit tests added for package identity, catalogue validation/checksums, model ranking/resolution helpers, readiness edition matching, retrieval/prompt safety, source directory search/global retention, and supply catalogue/inventory behaviour. No local Java/Kotlin/Gradle/Android SDK exists in this workspace, so unit tests and APK build have not run locally.
- SELF-VERIFIED: static builder review only (compile-shape checks, existing test/API compatibility review, diff checks). Builder self-verification is not independent audit.
- INDEPENDENTLY AUDITED: NO — fresh independent cumulative audit of Phase 1D slices and boundaries is still required.
- PHYSICALLY DEVICE-VERIFIED: NO — real multi-GB Kiwix/model download, verification, installation, restart/upgrade, on-device inference and full smoke remain unverified by this builder; CI emulator smoke cancels before downloads. Exact-SHA CI for commit `c877125` is pending.
- Known limitations: source directory URLs were checked where reachable (IFRC confirmed via rendered title; Cloudflare blocks simple HEAD); no runtime link checker/freshness timestamp; regional/language/repair/sanitation/maps source coverage remains incomplete; no jurisdiction-specific emergency contacts yet; covered answers still lack a real edition-matched checking package publisher; static checklist preference remains stored but is no longer displayed.

CONFIDENCE: IMPLEMENTED in builder context; exact-SHA CI and fresh independent audit required. Phase 1D is NOT GREEN and Phase 2 has not started.

CI run `50466092277` on `bee6efb` passed Kotlin/Java compilation and the APK debug build, and ran 227 JVM tests; 1 failed (`SupplyCatalogTest.legacyStoredItemsRemainReadable...`) because Android's `org.json.JSONObject` is an unmocked JVM test stub. Fixed by extracting pure `SupplyCatalog.fromFields` validation/defaulting for JVM coverage and documenting the failure class in `docs/DEVELOPMENT_CONTROL.md`. Exact-SHA build/unit/smoke verification remains pending on the follow-up commit.


## Phase 1D consumer-path repair, lifecycle completion and audit checkpoint (2026-12-20)

Starting HEAD: `5b066d5` (CI #169 failed). Last code SHA in this checkpoint: `cf64592` (CI #182 passed). This handover commit is documentation-only.

- CI RESTORED: #169 failed in android-smoke for two real UI defects. Supply cards render below the fold, so the smoke now scrolls to them; and AppCompat suppresses `AlertDialog.setItems` whenever `setMessage` is set, so the model chooser showed only its explanation and Cancel. The chooser now renders an explicit scrollable list of labelled buttons (`f46486d`).
- KNOWLEDGE DIRECTORY CRASH: opening Knowledge sources added every card to its parent twice because `ui.card` already attaches it. Fixed, and the helper is named for its side effect (`e37476c`). CI now captures logcat for smoke failures.
- STABLE SIGNING / VERSION: debug and release builds use a keystore from `ARK_KEYSTORE_FILE` when CI secrets provide one; `versionCode` is 9; signing material and build caches are ignored (`f7a486c`). Required repository secrets: `ARK_KEYSTORE_BASE64`, `ARK_KEYSTORE_PASSWORD`, `ARK_KEY_ALIAS`, `ARK_KEY_PASSWORD`. They are not configured, so CI artifacts are still debug-signed and cannot be assumed to update a previous installation.
- MODEL LIFECYCLE: legacy `models/active.litertlm` installations migrate into the verified generation layout on first digest-verified read; interrupted migrations are adopted; corrupt generations can be reinstalled; orphan generations and legacy files are reclaimed; replacement prunes superseded generations; installs use unique staging and restore the previous pointer if post-commit verification fails; Offline setup can remove the installed model (`9c76349`, `4bee350`).
- ASK ARK: semantic coverage is PARTIAL when any selected evidence lacks an authorised assessment; retrieval reports matched-but-unreadable entries instead of claiming no title matched; excerpts are strict UTF-8 text only; the model is opened only after the deterministic gate; the cancellation flag is volatile; truncation is surrogate-safe (`2e4988f`, `4bee350`).
- DOWNLOADS: catalogue estimates are distinguished from exact sizes; hash-only publisher verification records the measured size as exact; failed downloads can be retried; managed files are tracked by real path and download id, deleted on discard/removal, and unreadable library entries offer a recovery action (`2e4988f`, `ac8f1e7`, `5392c91`, `24302f8`).
- LIBRARY ACCESS: usability is checked against the actual file/permission rather than stored metadata; answer-checking readiness and preparation plans use the same check; re-imports deduplicate by content digest and retire the replaced grant/download (`ac8f1e7`, `5392c91`).
- SUPPLIES / UX: the supply form validates before dismissing and supports an explicit category; the duration calculator offers recorded water and shows household size; topics without sources are not offered; the search hint matches exact-title behaviour; the unimplemented Sharing destination was removed (`dc706d1`).
- ARCHIVE BOUNDARY: the checksum trailer must fit the file and follow the directory tables/MIME list; zero-progress decompression fails explicitly (`cf64592`).

EXACT-SHA CI for this session (all on pushed commits): #170 failed (directory crash) → #171 passed; #172 passed; #173 passed; #174 passed; #175 passed; #176 passed; #177 failed (nullable access-check compile) → #178 passed; #179 failed (decoder test unresolved) → #180 passed; #181 failed (smoke selector after hint change) → #182 passed. Every failure above was a real defect in the change, corrected in a follow-up commit.

INDEPENDENT REVIEWS: a five-track read-only audit of `9586fc1` (knowledge system, model lifecycle, Ask ARK/intelligence, consumer UX, test/release readiness) plus two adversarial read-only reviews of the slices. Confirmed findings were either fixed in the commits above or are recorded below. Sub-agent review is not independent audit of the final result.

OPEN VERIFIED FINDINGS (not fixed here):
1. TRUST BOUNDARY (HIGH, structural): `RulesetApproval`, `RulesetAuthorityPipelineResult.Authorized` and `SemanticAuthorityRuleset` are open, caller-implementable types, so ordinary app code could in principle mint semantic authority without a persisted user approval. Current production wiring does not do so. This needs a dedicated capability-hardening slice and a fresh independent audit.
2. The same knowledge edition can receive different package IDs by acquisition path (`kiwix.<filename stem>` for downloads vs `zim.<archiveId>` for imports), which breaks checking-file and readiness matching across paths.
3. Modern title listing is re-read and re-decompressed per lookup; a large listing can be slow or exceed the 64 MiB decompressed bound.
4. Zstandard frame window size is not bounded before decoding; only decompressed output is capped.
5. Model compatibility ranks API/ABI/storage but not RAM; runtime initialization remains the only memory check.
6. Home/Ask model readiness uses lightweight unverified metadata; a tampered same-length model still displays as installed until use.
7. No instrumented UI tests. The smoke covers the UI on Android 35 but depends on live Kiwix/Hugging Face catalogues for the live checks, and it cancels real downloads. There is no end-to-end regression for real download → verify → install → offline search/read or model download → offline answer.
8. No committed Gradle wrapper; CI downloads a pinned Gradle distribution. Artifact delivery is an expiring Actions debug APK, not a signed release asset.
9. Stable signing secrets are not configured (see above), so in-place update continuity is prepared but not established.
10. No edition-matched answer-checking RULESET publisher is available; checked answers remain unavailable without a user-approved file.
11. Physical compressed-ZIM device gate and full physical-device review remain outstanding.

CONFIDENCE: IMPLEMENTED and TESTED by exact-SHA CI for the commits above; SELF-VERIFIED by builder review and adversarial sub-agent review; INDEPENDENTLY AUDITED: NO for these new slices (the `9586fc1` review is a read-only investigation, not a final audit); PHYSICALLY DEVICE-VERIFIED: NO. Phase 1D is NOT GREEN and Phase 2 has not started.


## Phase 1D archive performance, reader and external-audit response (2026-12-20, later session)

Starting HEAD: `ceb7f9d` (CI #183 green). Last code SHA: `9e12922` (CI #185 green). This handover commit is documentation-only.

- LARGE-ARCHIVE PERFORMANCE (`0d2f51c`, CI #184): reopening a bound archive used to hash the whole file before every search or preview. The first fully verified scan now persists its per-chunk SHA-256 identity in app storage, keyed by the exact archive length and content digest. Later opens validate each 1 MiB chunk as it is read instead of rescanning. The index is accepted only for that exact identity, every read chunk is still checked, a stale or corrupt index is discarded, and a missing/mismatched index falls back to a full scan. Full scans report throttled progress and honour interruption. Import persists the index immediately. The modern title listing is resolved and decompressed once per query instead of once per spelling variant.
- MEASURED EVIDENCE: `BoundZimArchiveTest.cachedChunkIdentitySkipsTheScanButStillChecksEveryRead` proves zero bytes are read at open when the chunk identity is cached, and that a 16-byte read touches only the first chunk; `cachedChunkIdentityStillRejectsChangedContent` proves a mutated chunk still fails. `ArchiveVerificationIndexTest` covers exact-fingerprint round-trip, wrong chunk count, truncation and selective deletion. No wall-clock benchmark was measured in this environment; do not claim a speed number.
- CONSUMER READER (`9e12922`, CI #185): new `ReaderActivity` renders installed ZIM articles as formatted offline WebView pages. JavaScript is disabled, network loads are blocked, file/content access is off, and only `https://ark.reader` resources are served from the bound archive with its verified chunk identity. Internal links stay in the reader, history and system back work, text zoom persists, missing/unsupported/error content is explained, and Library plus search results open a contents page or a specific article. An independent read-only review of the implementation was reconciled before pushing (namespace resolution, `+` decoding, teardown race, progress, stale index, origin checks, unsupported MIME, smoke assertions).

EXACT-SHA CI: #184 on `0d2f51c` success; #185 on `9e12922` success (build, JVM suite, debug APK, Android 35 smoke). Links: https://github.com/dialectik144/ARK/actions/runs/50610934225 and https://github.com/dialectik144/ARK/actions/runs/50613541260

APK DOWNLOAD (current, expiring Actions artifact): https://api.github.com/repos/dialectik144/ARK/actions/artifacts/17360219531/zip (name `ark-debug-apk`; unzip for `app-debug.apk`, versionCode 9). It is debug-signed with the CI runner key and cannot update a previous installation until the signing secrets are configured.

OWNER ACTIONS STILL REQUIRED:
- Provide a stable keystore through repository secrets `ARK_KEYSTORE_BASE64`, `ARK_KEYSTORE_PASSWORD`, `ARK_KEY_ALIAS`, `ARK_KEY_PASSWORD`. The build already consumes them. Without them, installs over an existing ARK fail with a signature conflict; the first stably signed APK may still need one uninstall unless the original key exists.
- Physical-device verification of real Kiwix download -> verify -> install -> search/read, real model download -> install -> Ask ARK response, reader rendering on the target phone, restart and in-place upgrade with data retention.
- A genuine edition-matched answer-checking RULESET publisher/package remains unavailable; do not synthesize one.

OUTSTANDING VERIFIED FINDINGS (carried forward, plus this session):
1. Structural HIGH trust boundary: `RulesetApproval`, `RulesetAuthorityPipelineResult.Authorized` and `SemanticAuthorityRuleset` remain open caller-implementable types. Needs a dedicated capability-hardening slice and fresh independent audit.
2. The same knowledge edition can receive different package IDs by acquisition path (`kiwix.<stem>` vs `zim.<archiveId>`), breaking checking-file and readiness matching across paths.
3. Zstandard frame window size is still not bounded before decoding; only decompressed output is capped.
4. Model compatibility ranks API/ABI/storage but not RAM; runtime initialization remains the only memory check.
5. Home/Ask readiness still uses lightweight unverified model metadata.
6. No instrumented UI tests; the Android smoke is the only UI coverage and the live catalogue checks depend on network. There is still no end-to-end regression for a real download -> install -> read or a model download -> offline answer.
7. No committed Gradle wrapper; artifact delivery is an expiring debug APK, not a signed release asset.
8. Reader is a first consumer slice: no cross-article index/search inside the reader, no reading history, no table-of-contents browsing beyond the first entries, and no image/style asset auditing on real packs.
9. Physical compressed-ZIM device gate and full physical-device review remain outstanding.

CONFIDENCE: IMPLEMENTED and TESTED by exact-SHA CI for `0d2f51c` and `9e12922`; SELF-VERIFIED by builder review and adversarial sub-agent review; INDEPENDENTLY AUDITED: NO for these new slices; PHYSICALLY DEVICE-VERIFIED: NO. Phase 1D is NOT GREEN and Phase 2 has not started. Recommended next phase after external audit: close the trust-boundary capability finding, unify knowledge package identity across acquisition paths, then reconcile the continuity/North Star architecture with the existing engines.


## Phase 1D cumulative handover after the development mandate (2026-12-20)

Starting HEAD for this mandate: `22f1120` (CI #188). Last code SHA: `0cc5e18` (CI #191). This handover commit is documentation-only.

COMPLETED SINCE THE PREVIOUS CHECKPOINT (`bc9db23`):
- `b1eaf9b`: durable `docs/ARCHITECTURE_NORTH_STAR.md` (ARK Constitution v1.0) consolidating identity, responsibility layers, twenty constitutional principles, continuity primitives, package-platform direction and implementation discipline. `AGENTS.md` points to it as direction without overriding the execution contract.
- `22f1120`: model recommendations now add advisory RAM-fit notes from the measured device profile, label speed expectations as file-size estimates, state which inputs are measured versus estimated, show the notes in the download confirmation, and mark/refuse an already installed model instead of silently re-downloading it.
- `198d015`: My supplies counts items past their recorded expiry and items expiring within 30 days, ignores zero-quantity and unparseable dates, and states that it makes no safety claim.
- `2f9ce75`: North-Star supplements (free/open core, freshness and withdrawal, multilingual support, measurable resource budgets, offline accessibility, backup versus shareable capability, durable interfaces) and a corrected README branch reference.
- `754d285`: reader continuity - per-pack last article and scroll position, "Continue reading" on the contents page, persistent bookmarks with a toggle in the reading bar.
- `0cc5e18`: hierarchical regional relevance - country/subdivision applicability (Australia includes NSW sources and vice versa), NSW SES tagged to New South Wales, exact region then applicable then global then other ordering, global sources never hidden.

EXACT-SHA CI: #186 `bc9db23` success; #187 `b1eaf9b` success; #188 `22f1120` success; #189 `2f9ce75` success; #190 `754d285` success; #191 `0cc5e18` success. Each run executed the JVM suite, debug APK build and Android 35 emulator smoke. Links follow the pattern https://github.com/dialectik144/ARK/actions/runs/<id>; #191 is https://github.com/dialectik144/ARK/actions/runs/50620785841

APK DOWNLOAD (current, expiring Actions artifact from CI #191): https://api.github.com/repos/dialectik144/ARK/actions/artifacts/17363584833/zip (`ark-debug-apk`; versionCode 9). It is debug-signed with the CI runner key and cannot update a previous installation until signing secrets are configured.

OWNER ACTIONS STILL REQUIRED:
- Stable keystore secrets: `ARK_KEYSTORE_BASE64`, `ARK_KEYSTORE_PASSWORD`, `ARK_KEY_ALIAS`, `ARK_KEY_PASSWORD`. Without them every CI APK has a different signature and in-place update is impossible.
- Physical-device acceptance: real Kiwix download -> verify -> install -> search/read; real model download -> install -> Ask ARK answer; reader rendering and links; restart; in-place upgrade with data retention; low-storage and interrupted-download recovery.
- A genuine edition-matched answer-checking RULESET package/publisher remains unavailable.

OUTSTANDING VERIFIED FINDINGS:
1. Structural HIGH trust boundary: `RulesetApproval`, `RulesetAuthorityPipelineResult.Authorized` and `SemanticAuthorityRuleset` remain open caller-implementable types; a dedicated hardening slice and fresh audit are required.
2. Knowledge edition identity still differs between catalogue downloads (`kiwix.<stem>`) and manual imports (`zim.<archiveId>`), which can break checking-file and readiness matching.
3. Zstandard frame window size is still unbounded before decoding; only output is capped.
4. No instrumented UI tests; no end-to-end regression for a real download -> install -> read or model download -> offline answer. Live catalogue smoke depends on network.
5. No committed Gradle wrapper; artifacts are expiring debug APKs rather than signed release assets.
6. Reader needs within-article find, full table-of-contents paging, asset auditing on real packs and measured responsiveness on a large archive.
7. Physical compressed-ZIM device gate and full device acceptance remain outstanding.

ALPHA-READINESS ASSESSMENT: not consumer-alpha-ready. The core offline engine is credible and emulator-verified: archive binding, exact search, formatted reading, local supplies/preparedness, knowledge directory, regional relevance, model lifecycle and unverified local drafts. What is missing for alpha is end-to-end evidence on real devices with real multi-gigabyte packs and models, stable signing for updates, and a genuine answer-checking content source. Treat it as a developer alpha suitable for structured device testing, not a general release.

NEXT HIGHEST-VALUE TASKS: (1) configure stable signing and add an upgrade/data-retention smoke; (2) close the trust-boundary capability finding with a fresh audit; (3) unify knowledge edition identity across acquisition paths; (4) add a deterministic end-to-end acquisition/read/inference regression; (5) then begin Phase 2A canonical primitives from the North Star, evidence permitting.

CONFIDENCE: IMPLEMENTED and TESTED by exact-SHA CI through `0cc5e18`; SELF-VERIFIED by builder review plus adversarial sub-agent reviews; INDEPENDENTLY AUDITED: NO for these slices; PHYSICALLY DEVICE-VERIFIED: NO. Phase 1D is NOT GREEN and Phase 2 has not started.


## Phase 1D remediation closure handover (2026-12-20, cumulative audit response)

Starting audited baseline: `e8471b5b0f1a1a1b0d708e8ea80d4476b750741b` (CI #192 / run `50622076667` green). Implementation HEAD before this documentation/version commit: `b61290571b8e9e8f1602f8254c8fac688f777e7a`. This handover commit increments `versionCode` from 9 to 10 and adds documentation only; it is the pushed branch HEAD.

COMMITS FROM THE AUDITED BASELINE:
- `53e5fce`: reader continuity is bound to exact package + content SHA-256 identity, persists/removes legacy keys, validates canonical `https://ark.reader` article paths, deduplicates bookmarks, restores scroll only for the matching canonical path, disables bookmarks on index/transient pages, and resolves requested article paths off the UI thread.
- `faeb04c`: shared knowledge identity now gives Kiwix downloads and filename-recognised manual imports the same `kiwix.<edition>` package ID, validates exact 64-hex revisions, matches exact package + content digest across search/Ask/citations/reader links, migrates legacy `zim.` identities, and keeps family matching for readiness.
- `d5b2cc4`: RULESET authority requires a persisted exact-user-approval capability derived from verified payload bytes; approval, trust, lifecycle, policy and semantic-authority representations have private constructors and re-bind exact manifest/package/version/digest/policy identity. Legacy caller trust booleans are rejected.
- `7deb787`: model store distinguishes ABSENT / METADATA_ONLY / VERIFIED / DAMAGED, reports damaged expected identity, excludes damaged models from installed metadata and active use, restores a previous model on failed replacement, and UI/recommendation text separates measured publisher/device facts from size heuristics and unbenchmarked expectations.
- `0824aa3`: Zstandard frame window log and XZ decompressor memory are explicitly bounded before/during decode, progress is reported, interruption is honoured, modern title-listing size/count is validated, and a missing/corrupt/stale persisted verification index is deleted and rebuilt from one full verified scan while changed content still fails the binding.
- `b612905`: deterministic bundled-OpenZIM/model lifecycle integration tests were added; after a failed full digest check the exact failed model identity remains actionable for same-model repair; Android 35 smoke now covers invalid-import rejection, stale-index corruption/recovery, bookmark/zoom persistence across restart, persisted region selection, and damaged-model check/repair/removal via fixture/private-state injection.

AUDIT FINDING STATUS:
| Finding | Status | Evidence |
|---|---|---|
| Reader continuity durability/identity/performance boundaries | FIXED (builder implementation + local tests; CI cumulative on `7deb787`) | `ReaderContinuityTest`; `ReaderActivity`; smoke bookmark persistence across `force-stop`. Physical latency remains separately unverified. |
| Knowledge identity consistency across acquisition/library/search/Ask/reader/bookmarks/citations/readiness | FIXED | `KnowledgeIdentityTest`; `KnowledgeAndModelLifecycleTest`; smoke exact search/source/reader flow. |
| Model recommendations measured vs estimated and damaged-model truth | FIXED | `ModelCatalogPlannerTest`; `ModelStoreTest`; `KnowledgeAndModelLifecycleTest`; smoke `model-lifecycle` metadata-only → digest failure → repair/removal state. |
| Regional relevance subdivision/global ordering and persistence | FIXED | Existing `KnowledgeCatalogTest` plus smoke restart preserving Australia and NSW relevance. |
| RULESET owner-approved semantic-authority trust boundary | FIXED (capability hardening) | `RulesetTrustBoundaryTest`, `RulesetTrustPolicyTest`, `RulesetAuthorityPipelineTest`, `RulesetInstallerTest`; legacy trust booleans reject. Fresh independent audit required. |
| Archive resource bounds and verification-index recovery | FIXED | `ZimClusterTest`; `ModernZimFormatTest`; `ArchiveVerificationIndexTest`; `KnowledgeAndModelLifecycleTest`; smoke corrupted-index recovery. |
| Real knowledge download/install/read lifecycle | PARTIALLY FIXED / PHYSICAL DEVICE REQUIRED | Deterministic OpenZIM fixture lifecycle + expanded emulator smoke; real multi-GB Kiwix download and device checks not performed. |
| Real local-AI download/install/inference lifecycle | PARTIALLY FIXED / PHYSICAL DEVICE REQUIRED | ModelStore lifecycle and damaged-model smoke; actual huge model download, runtime inference and physical-device checks not performed. |
| Stable signing and in-place upgrades | OWNER ACTION REQUIRED | Build consumes `ARK_KEYSTORE_FILE` provided from secrets; `versionCode` is now 10. Secrets are still unconfigured, so CI artifacts are debug-signed and cannot update a previous installation. |
| Genuine edition-matched answer-checking RULESET availability | OWNER ACTION REQUIRED / DEFERRED | No genuine publisher package is available; checked answers remain fail-closed and unavailable. Do not synthesize one. |

LOCAL VERIFICATION (builder machine):
- Standard `./gradlew :app:testDebugUnitTest` cannot run on this aarch64 host because downloaded x86_64 Android SDK `aapt2` cannot execute. A manual Kotlin compile against the debug class output plus all 47 JUnit test classes run via `/tmp/run-ark-tests.sh` passed **283/283 tests** on the final working tree. This is builder local verification, not CI or device evidence.
- Python smoke syntax check passes (`python3 -m py_compile tools/android_ui_smoke.py`). The expanded smoke requires Android 35 emulator execution in CI.

EXACT-SHA CI (GitHub Actions workflow `Build debug APK`):
- `50629595775` on `7deb7874a2508e5a1e24a79a08b9e04ec0481796`: **success** (build, Gradle unit tests, APK, Android 35 smoke). https://github.com/dialectik144/ARK/actions/runs/50629595775
- `50632340939` on `0824aa3ec4a94b6f399b011f6d06b6af1308e17c`: **success** (build, Gradle unit tests, APK, Android 35 smoke). https://github.com/dialectik144/ARK/actions/runs/50632340939
- `50633977034` on `b61290571b8e9e8f1602f8254c8fac688f777e7a`: final result recorded on the run page; pending at initial documentation drafting. https://github.com/dialectik144/ARK/actions/runs/50633977034
- The final documentation/version commit containing this section triggers its own exact-SHA CI run on the pushed branch HEAD; consult the commit checks / final handover report for that run number, conclusion and APK artifact URL.
- Earlier intermediate commits `53e5fce`, `faeb04c`, `d5b2cc4` were pushed in rapid sequence and do not have separate workflow runs; their changes are included in the exact-SHA CI runs above and passed local tests.

APK / ARTIFACT LOCATION:
- The workflow uploads `ark-debug-apk` (containing `app-debug.apk`, now `versionCode 10`) as an expiring GitHub Actions artifact on the latest green run for the final HEAD. Download via the run page or GitHub API `/repos/dialectik144/ARK/actions/runs/<run>/artifacts`; the final exact URL/number is provided in the completion report. It remains debug-signed until the owner configures the stable keystore secrets.

CONFIDENCE STATE:
- IMPLEMENTED: all remediation commits above; `versionCode 10` and this handover are in this final documentation commit.
- TESTED: local 283/283 JUnit tests pass; exact-SHA CI passed on `7deb787` and `0824aa3`; final CI on `b612905` and this documentation/version HEAD must be checked on the run pages/final report.
- SELF-VERIFIED: builder regression analysis, adversarial edge-case tests and smoke assertions; builder self-verification is not independent audit.
- INDEPENDENTLY AUDITED: **NO** for this remediation set. A fresh independent cumulative audit of the final remediation HEAD is required before Phase 1D can be called GREEN.
- PHYSICALLY DEVICE-VERIFIED: **NO**. No physical Android device evidence exists for real compressed ZIMs, real model inference, reader rendering/inputs, restarts or upgrades.

REMAINING BLOCKERS / OWNER ACTIONS:
1. Configure repository secrets `ARK_KEYSTORE_BASE64`, `ARK_KEYSTORE_PASSWORD`, `ARK_KEY_ALIAS`, `ARK_KEY_PASSWORD` with a stable private keystore (never commit it); verify the resulting APK updates an existing install in place with data retained. Without these secrets CI continues producing non-upgradable debug-signed APKs.
2. Physically device-verify real Kiwix download → verify/install → library/search/reader → restart; real LiteRT-LM download → verify/install → Ask ARK draft → restart; reader bookmark/scroll/zoom persistence; interrupted/low-storage downloads; and in-place upgrade with library/model/user data retention.
3. Physical compressed-ZIM gate per `docs/NATIVE_ACCESS.md`: open at least ten real compressed articles across clusters and record latency, memory, largest observed cluster and anomalies.
4. Provide a genuine edition-matched answer-checking RULESET publisher/package if checked answers are required; until then checked answers remain unavailable by design.
5. Obtain fresh independent audit of the remediation HEAD; Phase 1D is **NOT GREEN** and Phase 2 has not started. No physical/device, independent-audit or release-production claims are made here.


## Phase 1D — Targeted Final Source-Assurance Remediation (2026-12-20)

Starting HEAD: `c63d101abc993a3764642957f4e8bdb6c9309ada` (exact-SHA CI #199 PASS).

- FINDING 1 (Legacy Reader Continuity Ownership):
  - `ReaderContinuity` now defines explicit `ReaderContinuityOwnership` (`Exact(identity)` vs `LegacyUnbound(legacyUri)`), `ReaderContinuityEntry`, `ReaderContinuityState`, and `ReaderContinuityStorage`.
  - `ReaderContinuity.migrateLegacyUri` migrates legacy URI-only keys (`last:<uri>`, `bookmarks:<uri>`) strictly into explicitly unbound historical storage (`legacy.last.u1.<b64>`, `legacy.bookmarks.u1.<b64>`) without ever attributing them to an exact archive identity.
  - `ReaderActivity` uses exact-identity storage for newly created history/bookmarks and renders any unbound legacy records in a separate historical section without merging them into exact bookmarks/history or restoring scroll from unverified legacy records.
  - Deterministic regressions in `ReaderContinuityTest` cover modern exact ownership, legacy URI-only preservation as unbound, same-URI archive replacement isolation, restart/re-migration idempotence, and ownership-preserving deduplication.
- FINDING 2 (Explicit RULESET Confirmation Lifecycle):
  - Added `RulesetUserConfirmation` (explicit `confirmed: Boolean` bound to exact `packageId`, `packageVersion`, `payloadSha256`, and `policyId`), separate from manifest validation, exact-byte integrity verification, and structural validation.
  - `RulesetApproval` now requires `explicitlyConfirmed == true` at construction and persists/revalidates `explicitlyConfirmed=true` on reload (`loadPersistedExact`).
  - `RulesetApprovalStore.approveExact` and `RulesetApproval.fromVerifiedExact` require a matching, explicitly confirmed `RulesetUserConfirmation`; no overload exists that constructs approval from technical verification alone.
  - `MainActivity.stageRulesetImport` constructs `RulesetUserConfirmation.confirmExact(...)` only inside the explicit user `"Approve"` dialog callback.
  - `RulesetAuthorityPipeline`, `RulesetLifecycleRegistry`, `RulesetTrustPolicy`, and `RulesetInstaller` enforce `approval.explicitlyConfirmed`; deprecated `RulesetTrustAssessment` remains rejected.
  - Deterministic regressions in `RulesetTrustBoundaryTest` cover Cases A–G (verified-but-unconfirmed, verified-and-confirmed, identity/policy mismatch, post-confirmation digest change, version mismatch, persistence/reload confirmation revalidation, and legacy caller-trust rejection).
- LOCAL VERIFICATION: `gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon --rerun-tasks` passed (294 tests, 0 failures, 0 errors, 1 env-gated optional test skipped; `app-debug.apk` built).
- EXACT-SHA CI #200 (`50643567547`) on `8843ac9d2c9bab2d7f912b9446cad2e198e74d85`: PASS (`build` + `android-smoke`).
- INDEPENDENT TARGETED AUDIT ON `8843ac9d2c9bab2d7f912b9446cad2e198e74d85`: Finding 1 (Legacy Reader continuity ownership) **PASS**; Finding 2 (Explicit RULESET confirmation lifecycle) **FAIL** — `RulesetUserConfirmation` was caller-constructible and did not prove origin in a genuine user-confirmation lifecycle.

### Finding 2 Confirmation-Provenance Remediation (2026-12-20)

Starting HEAD: `8843ac9d2c9bab2d7f912b9446cad2e198e74d85` (CI #200 PASS).

- IMPLEMENTED:
  - Replaced the public `RulesetUserConfirmation` data class in `RulesetApprovalStore.kt` with a non-forgeable, single-use confirmation lifecycle:
    - `RulesetConfirmationPrompt` (final, private constructor, created only by `RulesetApprovalStore.beginConfirmation(manifest, payloadBytes)` after manifest, exact-byte integrity, and structural validation; starts `PENDING`, never grants approval).
    - `RulesetConfirmationPrompt.confirm()` atomically transitions `PENDING → CONFIRMED` once and mints a single-use `RulesetUserConfirmation` (final, private constructor, no public constructor or `copy()`).
    - `RulesetConfirmationPrompt.decline()` and `cancel()` atomically transition `PENDING → DECLINED` / `CANCELLED`, permanently blocking `confirm()`.
    - `RulesetApprovalStore.approveExact` / `RulesetApproval.fromVerifiedExact` require a non-null `RulesetUserConfirmation`, re-verify manifest + exact bytes + structure + policy + exact identity, and consume the confirmation single-use via `consumeForApproval(...)` so it cannot be replayed.
    - `MainActivity.stageRulesetImport` stages via `RulesetApprovalStore.beginConfirmation(manifest, bytes)`, displays `prompt.title` and `prompt.payloadSha256`, calls `prompt.cancel()` on Cancel and dialog dismissal (`setOnCancelListener`), and calls `prompt.confirm()` only inside the explicit `"Approve"` button callback.
  - Preserved persisted approval revalidation (`explicitlyConfirmed=true`, `id`, `version`, `sha256`, `policyId`), downstream `RulesetAuthorityPipeline`/`RulesetLifecycleRegistry`/`RulesetTrustPolicy`/`RulesetInstaller` checks, legacy `RulesetTrustAssessment` rejection, and all Reader continuity behavior unchanged.
- TESTS:
  - Updated `RulesetTrustBoundaryTest` to assert `RulesetConfirmationPrompt` and `RulesetUserConfirmation` are final private-constructor capabilities, and to exercise the real `PENDING → CONFIRMED / DECLINED / CANCELLED` prompt lifecycle, double-confirm rejection, single-use replay rejection, identity/version/digest mismatch rejection, persisted reload revalidation, and legacy caller-trust rejection.
  - Updated surrounding RULESET tests to obtain confirmation through `RulesetApprovalStore.beginConfirmation(manifest, payload).confirm()`.
- LOCAL VERIFICATION: `gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon --rerun-tasks` passed (294 tests, 0 failures, 0 errors, 1 env-gated optional test skipped; `app-debug.apk` built).
- EXACT-SHA CI #201 (`50646449735`) on `9f7341680febae6053aeee3f18e992301d667af0`: PASS (`build` + `android-smoke`).

### Confirmation-Interaction Boundary Hardening (2026-12-20)

Starting HEAD: `9f7341680febae6053aeee3f18e992301d667af0` (CI #201 PASS).

- ASSESSMENT & HARDENING:
  - Audited `RulesetApprovalStore.kt` and `MainActivity.stageRulesetImport` under the supported production-path consent boundary.
  - Added `RulesetConfirmationDecision`, `RulesetConfirmationInteraction`, `RulesetConfirmationFlowResult`, `RulesetApprovalStore.resolveDecision`, and `RulesetApprovalStore.runConfirmationFlow` to bind prompt presentation, explicit user decision, single-use confirmation minting, and `approveExact`.
  - Updated `MainActivity.stageRulesetImport` to mint confirmation synchronously inside the `"Approve"` button click callback via `resolveDecision(prompt, Approve)` (eliminating the UI/worker race) and to close pending prompts on Cancel, dialog cancel, and dialog dismiss (`setOnDismissListener`).
  - Added 3 regression tests in `RulesetTrustBoundaryTest` exercising the production confirmation-interaction lifecycle (presenting without decision, cancel/decline terminal non-authority, explicit approve single-use authorization + post-approve dismiss handling).
- LOCAL VERIFICATION: `gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon --rerun-tasks` passed (297 tests, 0 failures, 0 errors, 1 env-gated optional test skipped; `app-debug.apk` built).
- CONFIDENCE STATE: IMPLEMENTED and locally TESTED; exact-SHA CI pending push. INDEPENDENTLY AUDITED: **NO** for this commit (ready for independent targeted review). PHYSICALLY DEVICE-VERIFIED: **NO**. Phase 1D is **NOT GREEN** and Phase 2 has not started.



