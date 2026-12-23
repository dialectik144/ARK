# ARK roadmap and implementation order

Status: execution roadmap derived from the product bible and current release gates.
This is not permission to skip current acceptance blockers.

## Operating rule

One agent edits the active branch at a time. A second agent may review a pushed commit, but must not edit concurrently or overwrite unpushed work.

Each push must have one bounded objective, focused tests and a clear handover. Do not run broad audits while release-critical implementation is still failing unless the audit is needed to unblock the implementation.

## NOW — close Phase 1D

Phase 1D is not complete until all of these are true:

1. Current Field Desk/UI smoke failures are fixed for the production path or the smoke harness is corrected to use stable semantic selectors without weakening coverage.
2. The current exact commit builds and passes unit/regression tests.
3. Android smoke passes on the exact same SHA.
4. A stable-signed current APK is published from that exact SHA.
5. Stable-to-stable APK update is proven with unchanged application identity, higher versionCode, matching signer and preserved data.
6. Offline model acquisition is proven with progress, interruption/recovery, exact verification, runtime validation and Ask ARK recognition.
7. Model selection is explicit, persistent and authoritative.
8. Reader, Library, Search, provenance and RULESET regression behaviour remains intact.
9. The Motorola Edge 60 Fusion physical acceptance checklist is completed or each missing human gate is explicitly reported.
10. Checked answers remain blocked unless the real edition-matched RULESET requirement is met.

## NEXT — build leverage after Phase 1D

After Phase 1D is genuinely green, implement the smallest high-leverage primitives in this order:

1. durable package manifest and capability contracts;
2. stronger user-owned export, backup and migration paths;
3. regional source configuration and freshness/jurisdiction presentation;
4. offline map/spatial foundation;
5. local sharing/relay and device-to-device provisioning;
6. richer Situation/continuity orchestration using reusable Observation, Resource, Capability, Evidence, Action and Dependency primitives;
7. dependency-aware retrieval, learning pathways and gap detection;
8. expanded lawful knowledge catalogue and source-specific verification.

Each item needs a bounded design slice and acceptance criteria. Do not build a giant Situation manager or a mandatory full-corpus embedding system.

## LATER / RESEARCH

- multilingual and culturally specific expansion;
- broader local model/runtime support;
- advanced map/routing capabilities;
- household capability packages;
- selective public-content redistribution tiers;
- richer resilience simulation and scenario planning;
- community or institutional deployment.

These remain subordinate to offline sovereignty, provenance, portability and graceful degradation.

## Explicitly deferred

- Phase 2 feature expansion before Phase 1D acceptance;
- decorative UI rewrites without a real information-architecture need;
- cloud dependence for essential functions;
- unverified checked answers;
- silent APK installation;
- automatic sharing of private household state;
- claims of benchmark quality without measured evidence.
