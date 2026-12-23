# ARK development control

This is the canonical development-control policy. It coordinates existing architecture rather than replacing it.

## Governance ownership

| Responsibility | Canonical location |
|---|---|
| Agent/development instructions | `AGENTS.md` |
| Core evidence/intelligence invariants | `docs/PROVENANCE_AND_INTELLIGENCE.md`; project-wide product principles remain in `README.md` |
| Current ZIM decompression architecture | `docs/NATIVE_ACCESS.md` |
| Other subsystem architecture | relevant `docs/*.md`; historical charter only when current docs are insufficient |
| Current verified/confidence state | `CONTINUATION.md` |
| Cross-system product mechanics and state transitions | `docs/ARK_MECHANICS_SPEC.md` |
| Product intent and long-term architecture | `docs/ARK_PRODUCT_BIBLE.md`; `docs/ARCHITECTURE_NORTH_STAR.md` |
| Implementation sequence and deferred scope | `docs/ARK_ROADMAP.md` |
| Phase 1D release gates | `docs/PHASE_1D_ACCEPTANCE.md` |
| Development workflow, risk, verification and completion policy | this file |
| Architectural decisions/rationale not already owned by a subsystem doc | Decision register in this file |
| Reusable implementation/AI failure patterns | Failure corpus in this file, preferably backed by tests |
| Evaluation requirements | Evaluation policy in this file plus executable tests/CI |
| Model/reasoning-effort guidance | Model routing in this file; OpenCode orchestration is `docs/OPENCODE_AGENT_PLAYBOOK.md` |
| Human/device-only gates | Human-required register in this file; live status is mirrored in `CONTINUATION.md` |

Do not duplicate full doctrine across files. Subsystem docs own technical truth for their subsystem; this file owns how future agents operate and where truth lives.

## Intent compilation

For every request derive internally:
- objective and affected subsystem(s);
- relevant invariants and current trusted baseline;
- explicit in-scope/out-of-scope boundaries;
- LOW / MEDIUM / HIGH risk;
- acceptance criteria and required tests;
- verification depth and independent-audit requirement;
- whether any action genuinely requires a human.

Ask only when ambiguity changes implementation materially or requires an irreversible decision.

## Trusted baselines and confidence

Latest HEAD is not automatically trusted. Track separately when relevant:
- current HEAD;
- tested HEAD;
- provisionally accepted HEAD;
- independently audited baseline;
- device-verified baseline.

Never silently promote confidence.

Completion metadata uses these meanings:
- IMPLEMENTED — code/documentation exists.
- TESTED — stated machine checks passed for the stated commit.
- SELF-VERIFIED — builder deliberately attempted to falsify its work.
- INDEPENDENTLY AUDITED — a fresh review context completed an independent audit.
- PHYSICALLY DEVICE-VERIFIED — required behaviour was exercised on physical target hardware.

## Risk and verification

LOW: local, reversible, established pattern. Targeted machine checks are normally sufficient.

MEDIUM: cross-component behaviour, retrieval, persistence, indexing, package handling or significant UI/data interaction. Run affected regression suites and adversarial builder self-verification.

HIGH: evidence boundaries, provenance, archive parsing, security, knowledge integrity, deterministic selection, model authority or foundational architecture. Require strong machine evidence and adversarial self-verification. If independent review is required or architectural uncertainty remains, hand over as **INDEPENDENT AUDIT REQUIRED** rather than implying completion of that layer.

Verification layers:
1. Machine verification — tests, builds, static analysis, benchmarks and reproducible fixtures.
2. Builder self-verification — actively look for wrong-problem fixes, requirement drift, regressions, provenance loss, source/derived confusion, fixture-specific success, mocks bypassing production paths, stale docs, hidden assumptions, silent fallbacks and tests asserting the wrong behaviour.
3. Independent audit — fresh reasoning context/model without builder assumptions where practical.

Do not manufacture findings. Evidence decides.

## Delta-first execution

Start from baseline → changed files → affected dependencies → relevant invariants → relevant tests. Expand only when dependency structure, uncertainty or evidence requires it. Retrieve history only when current behaviour or intent cannot otherwise be established.

## Evaluation policy

Every change needs acceptance criteria proportional to risk. Prefer executable evidence.

For code changes, run targeted tests first. Run the relevant broader suite/build when risk or affected surface warrants it. CI success proves only what the workflow actually executes.

Tests using fixtures must not be represented as physical-device evidence or as proof of an unexercised production path. Mocks must not be the sole evidence for a behaviour whose risk lies in platform/file/archive integration.

A meaningful defect should become regression coverage where practical.

Before handover check documentation for contradictions introduced or exposed by the change.

## Failure corpus

Record generalisable classes, not every bug. Link them to tests/docs when possible.

- **ZIM pointer-width conflation:** not all ZIM pointer tables share one width. The title pointer table uses 4-byte indexes while URL/cluster pointer tables use 8-byte offsets. Do not generalise one table representation across the format.
- **Archive-tail boundary confusion:** cluster extent and checksum handling must follow the current reference-format interpretation in `docs/NATIVE_ACCESS.md`; do not subtract checksum bytes from `checksumPos` when bounding the final cluster.
- **Fixture/production-path conflation:** a real archive fixture can validate archive parsing without exercising compressed decoding. Codec regression tests and real-archive tests are separate gates; physical compressed-ZIM support remains a device gate.
- **Stale capability documentation:** implementation can advance while slice docs retain an earlier limitation. Completion includes checking affected docs so old “not implemented” claims do not silently override newer evidence.
- **Source/derived-data confusion:** synthesized/readable/derived representations must not replace untouched original source access or become evidence merely because they improve retrieval.
- **Empty-evidence synthesis:** an optional model can still produce plausible but ungrounded output when deterministic retrieval returns zero evidence. Gate runtime invocation on a nonempty retrieved evidence set; show a no-evidence outcome instead and keep not-built/incomplete indexes distinct from unreadable installed sources. Regression: `LocalAssistantTest` and `QuestionBodyIndexTest`.
- **Declared-lineage without validated lineage:** a SYSTEM_DERIVED claim is not grounded merely because it names input IDs. Every declared input must resolve to an already grounded claim or an authorised parameter claim, including through derived-claim chains.
- **Ambiguous lineage identity:** duplicate claim IDs or collisions with external parameter IDs can lend grounding to rejected claims or seed cycles. Reject ambiguous identities before resolving dependencies; saved synthesis must not seed grounded derivations. Regression: `ProvenanceTest`.
- **Nullable provenance identity collapse:** serialising nullable provenance fields by replacing null with an ordinary string value can collapse distinct supported references. Encode nullability explicitly and frame every identity component unambiguously.
- **Partial text-safety filters:** rejecting malformed UTF-8 and only a subset of C0 controls can still admit DEL/C1 controls; truncating UTF-16 by code unit can split a surrogate pair. Text evidence conversion must reject disallowed ISO controls and preserve Unicode scalar boundaries when bounding excerpts.
- **Unbound content identity:** hashing mutable caller bytes and retaining a later copy can attach a digest to different bytes. Treat SAF locators as mutable too: bind the installed size and digest, and supply validated bytes to every parser read. Regressions: `RulesetIntegrityVerifierTest` and `BoundZimArchiveTest`.
- **Implicit parser grammar and recursion:** general Unicode digit helpers can accept characters outside the JSON escape grammar, and schema validation follows parsing. Enforce ASCII escape digits and bound container depth at descent. Regression: `RulesetRegistryTest`.
- **UI mode flag without behavioural separation:** a source/original-view control must exercise a distinct source-preserving path; accepting a mode flag and ignoring it creates a false capability boundary.
- **Single-wait cancellation blindness:** placing bounded work on a worker does not make mid-operation cancellation prompt if the caller performs one deadline-length wait. Observe cancellation during bounded wait slices, decide the caller result once, and leave late completion plus cleanup worker-owned.
- **Flattened citation association:** retaining structured line/source relationships in validation is insufficient if presentation flattens them into one answer plus one packet-wide source action. Render controls from the structured lines and never infer controls by parsing displayed source text.

- **Catalogue descriptor versus downloadable asset:** a provider listing may describe a website, Metalink or model repository rather than an installable binary. Resolve the actual supported file and its publisher metadata before queueing; bind verification to the staged bytes used for publication. A download completion is not a library registration or model installation.
- **View-parent double attachment:** a UI helper that adds a view to a parent and returns it must not have its return value added to that same parent again; Android rejects a child that already has a parent. Name helpers by their side effect and keep a single attachment site. Regression: the Android smoke opens the knowledge source directory.
- **Android framework stubs in plain JVM tests:** `org.json.JSONObject`/`JSONArray` are Android stubs under local unit tests and throw at runtime even when test compilation and the APK build succeed. Keep JSON adapters thin and test pure validation/logic separately (or provide a JVM test implementation); do not assume a compiled test exercised JSON handling. Regression: `SupplyCatalogTest`.
- **Path-keyed or post-render reader state:** reader history/bookmarks keyed only by a mutable SAF URI can collide across replaced archives, and recording a path before the WebView actually serves the main-frame article can bookmark error/index pages. Bind continuity to exact package+content identity, only accept canonical `https://ark.reader` article paths, and record/restore scroll only when the currently served path matches. Regression: `ReaderContinuityTest` and `ReaderActivity`.
- **Lightweight metadata masking failed full-digest checks:** a same-length tampered model still looks `METADATA_ONLY` until its full SHA-256 is read; a one-off check result that is not retained lets the UI offer "already installed" instead of same-model repair. Remember the failed exact expected identity after a full check and keep damaged models out of installed/active surfaces. Regression: `ModelStoreTest`, `KnowledgeAndModelLifecycleTest`, and smoke `model-lifecycle`.
- **Decompressor memory versus output bounds:** capping decompressed output does not bound a Zstandard frame window or XZ dictionary before allocation. Set explicit zstd long-distance window and XZ memory limits, report progress and honour interruption, and validate title-listing size/count before binary searching. Regression: `ZimClusterTest` and `ModernZimFormatTest`.
- **Unrecoverable corrupt/stale verification indexes:** a corrupt, truncated, deleted or stale chunk index must not permanently block a re-verified archive; delete and rebuild from one full scan while still rejecting changed archive content. Regression: `ArchiveVerificationIndexTest` and smoke stale-index corruption.
- **Partial derived-index publication:** a streaming scan visitor runs before a later refusal or cancellation is known, so derived-index data must accumulate only in private bounded state and publish atomically after a final cancellation check; refused/cancelled builds must leave any previous complete index untouched and never create a readable partial, and an unavailable derived index must stay distinct from a completed no-match. Regression: `ZimBodyTermIndexTest`.
- **Browser-only smoke missing state transitions:** fixture imports, reader bookmarks/zoom, region preference, damaged model repair and rejection paths can regress without live network downloads. Extend deterministic emulator smoke with fixture/private-state injection and keep live catalogue checks optional. Regression: `tools/android_ui_smoke.py`.
- **Smoke scroll direction and deadline-exit blindness:** a fixed swipe count can reverse before a long page reaches its target; checking the hierarchy only before a swipe/deadline can miss the final visible target. In deterministic UI smoke, compare visible app content after each swipe and reverse at an unchanged viewport; retain a final hierarchy dump for diagnosis. Update smoke still uses the bounded bidirectional schedule. Regression: `tools/smoke_scroll.py` and `tools/test_smoke_helpers.py`.

## Decision register

Use this only for cross-cutting decisions without a better subsystem owner.

- **2026-12-19 — repository-native control loop:** keep `AGENTS.md` concise, keep live confidence in `CONTINUATION.md`, preserve subsystem architecture in existing docs, and centralise development-control policy plus reusable decision/failure registers here. Rationale: minimum duplication and minimum context reconstruction.
- **2026-12-19 — confidence is evidence-based:** HEAD, CI-tested, self-verified, independently audited and device-verified states are distinct. Rationale: prevent accidental trust promotion across agent handovers.

## Model routing

Spend reasoning according to uncertainty and consequence, not prestige.

Use efficient execution for bounded edits, repetitive changes, established patterns and routine tests. Increase reasoning for ambiguous architecture, provenance/evidence boundaries, security, cross-system regressions, conflicting requirements and adversarial verification.

Prefer a capable efficient builder + objective tests + selective fresh independent audit over maximum reasoning on every operation. Repository doctrine exists so models do not reconstruct project history repeatedly.

## Human-required register

Escalate only for evidence/actions unavailable to the agent: physical-device interaction, unavailable permissions/material, credentials or explicit consent, subjective UX judgment, or irreversible owner decisions. Request the smallest exact action and resume afterwards.

Current explicit empirical gate:
- **Compressed ZIM on target Android hardware:** open at least ten real compressed articles from different clusters and record latency, memory behaviour, largest observed cluster and failures/anomalies, as specified in `docs/NATIVE_ACCESS.md`. Until this occurs, do not mark the compressed production path PHYSICALLY DEVICE-VERIFIED.

## Shell, corpus and evidence

The application shell and knowledge corpus are separate. Do not require bundled production knowledge, permanent test corpora, fixed corpus paths, one archive, mandatory WAN, or knowledge inside the APK.

Derived artifacts may aid retrieval/reasoning but are not automatically evidence. Preserve lineage sufficient to recover the authorised underlying source where provenance matters.

## Scope control and handover

Classify discoveries NOW / NEXT / LATER / RESEARCH. Only NOW items necessary for acceptance expand the active task.

A useful final handover records: starting baseline, final commit, objective, materially changed files, tests/evaluations and results, demonstrated limitations, human verification outstanding, independent-audit status, regression protection, and relevant deferred items.

