# ARK product mechanics specification

**Status:** timeboxed evidence-based snapshot, 2026-12-23
**Baseline:** `9824730a9eacbac507bbabbbd49e41ec02b6d34a` (`dev/phase1d`)
**Purpose:** explain the user-visible mechanics that exist today, where they stop, and what one coherent next slice could be. This is not a roadmap, release claim, or authorization to start feature work.

## Evidence and status vocabulary

This snapshot uses production code and tests as its implementation evidence, with subsystem documents as contracts. **Implemented** means a production path exists; **partial** means a bounded path exists but the broader mechanic is incomplete; **missing** means no production mechanic was found; **proposed** is future design only. Host tests/build do not establish emulator, physical-device, or release acceptance. See `CONTINUATION.md` for exact verification status.

## Product loop

ARK's intended loop is **prepare → preserve resources → understand a situation → find trustworthy guidance → act → record what changed → revise the plan**. The current app implements useful pieces of preparation, knowledge acquisition, reading/search and optional local drafting. It does not yet connect them into a unified, persistent situation-and-action loop.

## Mechanics in the current product

| User mechanic | Current state | Concrete behavior and boundary |
|---|---|---|
| Get immediate help | **Partial** | The emergency strip remains available from the main shell, with a region-dependent call action. Local emergency information and regional source entry points exist. Accuracy, applicability and availability depend on configured region and installed knowledge; this is not a universal emergency service. |
| Configure region | **Partial** | A user-owned profile (Preparedness) stores the chosen catalogue region plus optional user-recorded household and environment context, with a visible summary and editor. The profile region is the existing region preference, so it affects emergency number presentation and deterministic source ordering: exact-region sources first; applicable parent/child sources and global sources share the next band (then topic/name ordering); other regions follow. This is not GPS-derived, a full jurisdiction hierarchy, or a freshness-aware location/situation model, and blank context is never inferred. |
| Find and acquire knowledge | **Partial** | The user can browse the available source catalogue and discover Kiwix English Wikipedia entries. A chosen item shows source/size details and requires confirmation before Android DownloadManager starts. Download completion, publisher-check status, structural inspection, Library registration and actual availability are separate states; a completed transfer is not installed knowledge. Local file import also enters through explicit selection and validation paths. |
| Check and register a knowledge archive | **Implemented, bounded** | ARK can inspect archive structure and content identity, distinguish publisher verification when exact publisher size/hash metadata exists, and register an archive after structural checks. The user can cancel structural scanning; cancellation fails closed before registration/index publication. Archives without publisher checksum metadata may still be added but remain publisher-unverified. |
| Read original material | **Implemented, bounded** | Registered archives can be read through the Reader, with source identity retained. Reader continuity features exist for supported article paths and exact package/content identity. Original source remains distinct from generated text. Compressed-ZIM target-device performance remains an unverified physical gate. |
| Search installed knowledge | **Implemented, bounded** | Search runs locally against installed archives: exact path/title matches are shown first, then up to five related titles per pack whose titles start with the query, resolved through redirects to content entries that were read successfully from the bound archive. Related hits are labelled “Related”, are not evidence, and are never repeated for the exact entry; a pack that cannot be opened or searched stays distinct from a genuine no-match. Results hand the exact source path plus separate display title to Reader. It does not require a model. Retrieval behavior and coverage are bounded by installed archives and the current search implementation; this is not broad semantic/full-text retrieval, and containing the query is not enough to qualify as related. |
| Ask ARK for a draft | **Partial** | With an eligible installed model and the relevant user-controlled access enabled, deterministic title/path retrieval, plus a bounded derived article-text index tier when an index exists for the exact bound archive (candidates only; excerpts still come from reading the bound article), selects bounded excerpts for a local LiteRT-LM draft. The result is explicitly **AI draft · unverified** and shown with retrieved excerpts. Model prose is not a citation, source claim, checked answer, or Library item. Missing/damaged/unavailable model paths must remain explicit. When retrieval yields no excerpts the model is not opened or run and no draft is generated; Ask ARK instead distinguishes clean no-match, missing/not-built index, incomplete index retrieval and actual read problems, with next actions to broaden the question and inspect/add offline knowledge. A missing optional index does not imply a pack is unreadable; title/path retrieval remains available. |
| Check an answer | **Partial / fail-closed** | The UI exposes answer checking and approved RULESET file lifecycle paths. Checked semantic authority remains unavailable until an exact-edition ruleset crosses the required verified and trusted authority bridge. Merely installing a structurally valid ruleset, or receiving fluent model output, does not make an answer checked. |
| Prepare a device | **Partial** | A deterministic readiness planner maps a scenario profile to ranked knowledge needs and explains package availability. The current preparation plan can be reviewed/saved; the broader roadmap's multi-package executable preparation and complete acquisition/verification orchestration are not present. |
| Record household continuity | **Partial** | A local emergency-plan model stores user-entered meeting place, contacts, medical needs and evacuation notes, with a completeness display. A separate situation report now stores a user-entered event, observation, uncertainty, configured region and record time, with a re-check cue after one hour. Neither record is independently verified or inferred; the report is not yet linked to recommendations or an action lifecycle. |
| Install/manage a local model | **Implemented, bounded** | Offline Intelligence presents model state and actions, device-fit compatibility, explicit preference-based recommendation, catalogue acquisition, and local import preflight. Queue states are distinct (queued/running/paused/complete/failed/unavailable); only running shows progress and completion means ready to verify, not installed. ModelStore remains the install authority: staged bytes are hashed, runtime compatibility is validated, and activation is atomic. Local self-hash is not publisher verification. |
| Preserve user ownership and recover | **Partial / missing** | Important state is local and the shell/knowledge/model resources are separate. Durable export, backup, migration, and device-to-device provisioning are not yet a complete user-facing mechanic. |

## State transitions and invariants

### Knowledge source

`discovered → selected → confirmed → downloading → downloaded → (publisher check available? verified / unverified) → structural inspection → registered → readable/searchable`

- A failed, canceled, unsupported, or incomplete step must not silently advance the resource.
- Publisher verification is conditional on actual publisher metadata and is distinct from structural validity.
- Registration does not imply that every article is readable or that compressed decoding has passed physical-device acceptance.
- One damaged archive or derived index must not invalidate unrelated installed resources.

### Local model

`catalogue candidate or user file → eligibility/preflight → explicit confirmation → staged bytes → digest/runtime checks → atomic active installation → runtime initialization before use`

- Downloaded model and imported model have different provenance; a locally calculated hash is not a publisher assertion.
- Unknown required compatibility facts fail openly; recommendation does not start acquisition.
- Metadata presence is not proof of digest verification or current runtime readiness.
- Failed replacement preserves the prior active model; generated output never gains knowledge authority.

### Answer and evidence

`user question → deterministic bounded retrieval (or unavailable/partial result) → optional local unverified draft only when excerpts were retrieved; otherwise an honest no-evidence state and the model is not run`

Checked-answer authority is a separate path, not a stronger label applied to the draft. Claims must retain authorized origin and source identity; derived indexes/summaries are not source evidence. Current semantic assessment remains fail-closed where the trusted authority producer is absent.

### Preparedness and continuity

`user-provided scenario / recorded fields → deterministic plan or completeness state → user review`

The plan is not proof that supplies or contacts exist, and a complete form is not proof of readiness. There is no unified loop yet that re-evaluates actions as observations, resource availability, time, or infrastructure change.

## Product mechanics still missing or materially incomplete

These are gaps, not implied commitments:

1. **Situation as a first-class living state:** a bounded event/observation/uncertainty report and configured region/time now exist locally. Still missing are people, hazards, infrastructure and resource context, multi-observation history, and validated links from situation to guidance/actions. User reports remain USER-origin context, not source evidence.
2. **Action lifecycle:** explainable “now / next / later / contingency” actions with prerequisites, ownership, completion, changed conditions and safe re-evaluation.
3. **Resource-to-capability mechanics:** connect user-recorded inventory and resource calculations to actual capability, consumption, uncertainty and plans without treating inventory as physical proof.
4. **Cross-domain evidence use:** reliable links among source passages, regional applicability, preparedness inputs, recommendations and recorded outcomes; preserve disagreement and source freshness.
5. **Portable recovery:** inspectable export/backup/migration for user-owned state, with private household data excluded from shareable packages by default.
6. **Complete offline provisioning:** reusable package/capability contracts and safe acquisition/verification/registration across lawful knowledge sources, while keeping corpus and app shell independent.
7. **Acceptance evidence:** exact-SHA deterministic emulator smoke, signed update/data-preservation proof, full model acquisition/recovery/selection proof, and required physical-device checks remain distinct from host tests.

## Proposed next vertical slice — after Phase 1D acceptance

**Slice:** durable, versioned user-state export and validated restore for the existing household emergency plan only.

**Why this slice:** it gives one already-existing, sensitive local mechanic a concrete ownership/recovery path without pretending to solve whole-device backup or introducing a general Situation engine. It is one vertical thread: export current record → inspectable versioned file → validate and preview restore → explicit replacement → prove state survives process/app restart.

**Boundaries:** no cloud, account, automatic sharing, broad inventory export, package/model payloads, silent overwrite, or universal migration framework. Preserve unknown/empty values and timestamps honestly; make private-data sensitivity explicit.

**Acceptance outline:** deterministic schema/version and malformed-input rejection; exported values round-trip exactly; preview makes the target and replacement effect explicit; cancel leaves stored state unchanged; confirmed restore is atomic and survives restart; old/unsupported schema fails with a usable explanation; fixture and private state stay test-only. Any broader scope requires a new decision.

**Sequencing constraint:** this is a post-Phase-1D candidate, not the immediate execution task. `docs/ARK_ROADMAP.md` keeps Phase 1D acceptance first. Current exact-SHA emulator, signed-update, model-acquisition, release and physical-device gates must be completed or explicitly handed over before feature expansion.

## Traceability

- Product loop and intended responsibilities: `docs/ARK_PRODUCT_BIBLE.md`, `docs/ARCHITECTURE_NORTH_STAR.md`.
- Evidence and model authority: `docs/PROVENANCE_AND_INTELLIGENCE.md`, `docs/LOCAL_INTELLIGENCE.md`.
- Current acquisition and archive boundaries: `docs/KIWIX_ACQUISITION.md`, `docs/DOWNLOAD_VERIFICATION.md`, `docs/NATIVE_ACCESS.md`.
- Preparedness and plan scope: `docs/READINESS_MAP.md`, `app/src/main/java/org/dialectik/ark/EmergencyPlan.kt`.
- Current implementation baseline and confidence: `CONTINUATION.md`, especially the 2026-12-23 Offline Intelligence checkpoint.
- Current actual mechanics: `MainActivity.kt`, `ModelScreenPresentation.kt`, `ModelDownloadQueue.kt`, `LocalAssistant.kt`, `KiwixDownloadQueue.kt`, `ReadinessEngine.kt`, `EmergencyPlan.kt`, and their relevant tests.
