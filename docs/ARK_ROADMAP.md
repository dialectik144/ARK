# ARK roadmap and implementation order

Status: execution roadmap reconciled with the canonical mechanics contract.
Branch: dev/phase1d.

This roadmap governs implementation order. The product mechanics document defines how ARK is meant to work; this file defines what must happen first.

## Operating rule

One agent edits the active branch at a time. A second agent may review a pushed commit, but must not edit concurrently or overwrite unpushed work.

Each push must have one bounded objective, focused tests and a clear handover. Do not run broad audits while release-critical implementation is failing unless the audit is required to unblock the implementation.

## NOW — close Phase 1D

Phase 1D is not complete until all of these are true:

1. Current Field Desk/UI smoke failures are fixed for the production path or the smoke harness uses stable semantic selectors without weakening coverage.
2. The current exact commit builds and passes unit/regression tests.
3. Android smoke passes on that exact SHA.
4. A stable-signed current APK is published from that exact SHA.
5. Stable-to-stable APK update is proven with unchanged application identity, higher versionCode, matching signer and preserved data.
6. Offline model acquisition is proven with progress, interruption/recovery, exact verification, runtime validation and Ask ARK recognition.
7. Model selection is explicit, persistent and authoritative.
8. Reader, Library, Search, provenance and RULESET regression behaviour remains intact.
9. The Motorola Edge 60 Fusion physical acceptance checklist is completed or every missing human gate is explicitly reported.
10. Checked answers remain blocked unless the real edition-matched RULESET requirement is met.

Do not begin broad future feature expansion merely because host tests pass.

## NEXT — after Phase 1D acceptance

The first post-Phase-1D product slice is the grounded knowledge-to-action loop:

verified installed source
→ honest index state
→ generic query interpretation
→ deterministic evidence retrieval
→ bounded local draft
→ validated citations
→ Reader opening
→ user-confirmed preparedness action
→ persisted restored state.

This is not a snake-bite feature, outage feature or hardcoded scenario collection. Those are validation domains for one reusable mechanism.

The next slices are:

1. **Profile and regional relevance**
   - explicit user/region/environment configuration;
   - relevant source ranking;
   - region-aware emergency metadata;
   - honest unknown-location behaviour.

2. **Focused knowledge configuration**
   - foundational Wikipedia selection;
   - specialist survival, first aid, water, food, shelter, repair, navigation, communications and regional packs;
   - relevant versus optional catalogue separation;
   - storage-aware recommendations.

3. **Acquisition and recovery**
   - resumable downloads/imports;
   - visible progress;
   - interruption and low-storage recovery;
   - transactional update replacement.

4. **Index and retrieval quality**
   - explicit index capability states;
   - deterministic full-text coverage where supported;
   - conflict visibility;
   - exact source identity;
   - no semantic claims without semantic implementation.

5. **Model lifecycle**
   - import/download;
   - SHA-256 and metadata validation;
   - compatibility;
   - runtime initialisation;
   - active-model replacement and rollback;
   - honest unavailable/damaged states.

6. **Preparedness linkage**
   - evidence-backed proposed actions;
   - explicit confirmation;
   - supply/task linkage;
   - coverage and next-action state;
   - restart persistence.

7. **Portability**
   - versioned export;
   - validated preview/restore;
   - backup and device migration;
   - private household data excluded from shareable packages by default.

Each slice must be independently bounded, tested and checkpointed. Do not build a giant Situation manager or a mandatory full-corpus embedding system.

## LATER / RESEARCH

- multilingual and culturally specific expansion;
- broader local model/runtime support;
- offline maps and advanced spatial routing;
- local sharing/relay;
- richer Situation timelines;
- institutional deployments;
- expanded lawful knowledge distribution;
- community resilience features.

These remain subordinate to offline sovereignty, provenance, portability, graceful degradation and trustworthy evidence.

## Explicitly deferred

- Phase 2 expansion before Phase 1D acceptance;
- decorative UI rewrites without a real information-architecture need;
- cloud dependence for essential functions;
- unverified checked answers;
- silent APK installation;
- automatic sharing of private household state;
- claims of benchmark quality without measured evidence;
- hardcoded scenario-specific answer handlers;
- treating derived indexes, summaries or model prose as source evidence.
