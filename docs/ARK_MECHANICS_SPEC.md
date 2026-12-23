# ARK canonical product mechanics

**Status:** canonical product-and-engineering mechanics reference, reconciled 2026-12-24<br>
**Branch baseline:** dev/phase1d at `3f1ec917b9af97dbd093ad6da5e064efdc04cfaf`; evidence-gate implementation checkpoint `db762d7b0b89fecb61a6902ba7c201254f1dd2e7`<br>
**Purpose:** translate ARK's product intent into explicit entities, contracts, state transitions, trust boundaries, failure behaviour and acceptance criteria. This document distinguishes current production behaviour from target mechanics. It does not claim that every target mechanic is implemented.

## Authority and conflict resolution

When documents disagree, use this order:

1. current production code and persisted data contracts;
2. executable tests and exact-SHA CI;
3. physical Motorola Edge 60 Fusion evidence where required;
4. subsystem contracts;
5. this document for the cross-system mechanics model;
6. ARK_PRODUCT_BIBLE.md and ARK_ROADMAP.md for product intent and ordering;
7. historical handovers, screenshots and chat messages.

A product requirement remains a requirement even when it is not implemented. A documented target is not evidence of a working capability.

This document supersedes the older wording that treated the proposed export/restore slice as the only post-Phase-1D product direction. Export/restore remains important, but the highest-leverage product slice after release acceptance is the grounded knowledge-to-action loop described below unless current code proves that loop is already complete.

## 1. Product definition

ARK is an offline-first personal continuity, knowledge and resilience platform.

The product is not a chatbot with downloads and not a list of unrelated resources. It is an evidence system with an optional local reasoning layer and a user-owned action layer.

The governing journey is:

configure user and region<br>
→ select relevant knowledge<br>
→ acquire or import it<br>
→ verify identity and integrity<br>
→ install verified content<br>
→ index it<br>
→ retrieve evidence<br>
→ classify the question and its risk<br>
→ construct a bounded model context<br>
→ generate a clearly labelled local draft<br>
→ validate citations and policy boundaries<br>
→ show sources, uncertainty and next actions<br>
→ open the original source<br>
→ let the user confirm a practical action<br>
→ persist that action in the household plan<br>
→ restore and recompute the state after restart.

The north-star test is not whether ARK has many screens. It is whether a user can move through this chain without ARK inventing state, hiding uncertainty or losing the source behind the answer.

## 2. Current baseline and truthful status

The prior product-context alignment baseline is `3f1ec917`. The later evidence-gate implementation at `db762d7` has 498 passing host tests (zero failures/errors and one pre-existing skip) and a debug APK; that is host/build evidence, not physical-device acceptance. Current CI and device acceptance remain separate evidence gates.

The current production baseline includes:

| Mechanic | Current state | Boundary |
|---|---|---|
| Field Desk and navigation | Implemented in the current alpha shell | UI quality and full cross-system state presentation still need acceptance |
| Region preference | Partial | Explicit user-selected region affects deterministic source ordering and emergency presentation; no GPS-derived situation model |
| Household emergency plan | Partial | User-entered plan persists and restores; it is not proof that supplies, contacts or tasks exist |
| Knowledge catalogue | Partial | Catalogue and Kiwix discovery exist; catalogue metadata is not installed evidence |
| Download/acquisition | Partial | Download/import paths and progress exist; transfer completion is not verification or installation |
| Archive verification/registration | Implemented, bounded | Structural and available publisher checks exist; publisher verification is conditional on actual publisher metadata |
| Reader | Implemented, bounded | Original material remains separate from generated text; compressed-ZIM physical performance remains a device gate |
| Search | Implemented, bounded | Exact title/path retrieval and bounded related-title behaviour exist; this is not semantic search |
| Body-term index | Implemented, bounded | Explicit Build/Rebuild for a ready pack creates a derived candidate index; postings contain no source authority or body text |
| Ask ARK retrieval | Partial | Title/path retrieval and optional body-index candidate retrieval re-read the bound archive for actual excerpts; a missing optional index is explicitly `NOT_BUILT`; with no excerpts ARK does not open/run the model and shows clean no-match, index-not-built/incomplete, or retrieval-issue state; no semantic retrieval claim |
| Local model | Implemented, bounded | Integrity/runtime lifecycle exists; local output is an explicitly unverified draft |
| Checked answers | Partial/fail-closed | Authority remains blocked unless the genuine edition-matched RULESET path is satisfied |
| Preparedness actions | Partial | Plan and user-entered continuity state exist; full evidence-to-confirmed-action lifecycle is incomplete |
| Export, backup and migration | Missing/partial | User-owned portability is not yet a complete user-facing mechanic |
| Physical acceptance | Not verified | ADB/emulator/physical Motorola evidence must be reported separately |

The production code and tests outrank this summary. Re-check affected files before changing implementation.

## 3. Resolved contradictions

### Phase 1D versus future product expansion

Phase 1D release gates remain first:

- exact-SHA deterministic and Android smoke evidence;
- stable-signed APK update behaviour;
- preserved application data;
- offline model acquisition and runtime recognition;
- explicit persistent model selection;
- Reader, Library, Search, provenance and RULESET regression safety;
- Motorola Edge 60 Fusion acceptance where required;
- checked-answer authority remaining fail-closed.

The mechanics below define the product that ARK is becoming. They do not authorise skipping Phase 1D acceptance or claiming the phase is green.

### Wikipedia versus specialist knowledge

Wikipedia is the broad foundational corpus. It is not the only source, not automatically the best source and not automatically installed.

Specialist and regional packs should complement it across:

- first aid and medical information;
- water;
- food and preservation;
- shelter;
- fire and heat;
- tools and repair;
- engineering;
- plants and animals;
- navigation;
- communications;
- energy and power;
- weather and hazards;
- regional risks;
- equipment manuals;
- preparedness.

A catalogue item such as food recalls may be useful as an optional food-safety source, but it must not dominate the default survival configuration. Recommendations must be driven by profile, region, domain, risk priorities, storage and explicit user choices.

### Derived indexes versus evidence

The body-term index is a deterministic candidate generator only.

It does not:

- contain authoritative body text;
- prove that an article answers a question;
- rank semantic relevance;
- create a citation;
- replace the archive;
- make the model checked.

Every candidate path must be re-read from the bound verified archive. Only that archive read creates the evidence excerpt and SourceRef.

### Local model versus knowledge

The model is a reasoning and language layer. Knowledge comes from verified installed sources, explicit user input and device facts.

A model draft is never automatically a checked answer. Model weights are not a knowledge pack. A model cannot cite sources it did not receive, retrieve arbitrary network content during an offline response or promote its own memory to ARK knowledge.

### Situation engine versus scenario screens

ARK should eventually represent situations using reusable primitives, not separate hardcoded modes for snake bites, outages, floods, camping or travel.

The reusable primitives are:

- Situation;
- Observation;
- Resource;
- Capability;
- Condition;
- Constraint;
- Evidence;
- Action;
- Dependency;
- Timeline;
- Jurisdiction;
- Freshness;
- Uncertainty.

Specific scenarios are validation cases for the same mechanics, not separate implementations.

### Reference apps versus copying

Survival: Offline Field Guide, Kiwix, Survival Manual and PocketPal AI are product references. ARK may learn from their information architecture and interaction clarity, but must not copy branding, assets or code.

## 4. System architecture

ARK has five cooperating planes.

1. Control plane — profile, region, household context, source scope, model selection, storage and preferences.
2. Knowledge plane — catalogue, acquisition, verification, installation, indexing, Reader and Search.
3. Intelligence plane — query interpretation, retrieval, context construction, local generation, citation validation and RULESET enforcement.
4. Action plane — emergency plan, supplies, tasks, confirmed actions, coverage and next steps.
5. Presentation plane — Field Desk, Library, Search, Reader, Ask ARK, Preparedness and Offline Setup.

The planes communicate through persisted domain contracts, not through screen state.

~~~mermaid
flowchart TD
    P[Profile and region] --> S[Source scope]
    S --> K[Verified installed knowledge]
    K --> R[Retrieval and evidence]
    R --> A[Bounded local draft]
    A --> C[Citations and uncertainty]
    C --> T[User-confirmed action]
    T --> H[Persisted household state]
~~~

The core provenance graph is:

KnowledgePackVersion<br>
→ InstalledArtifact<br>
→ IndexedDocument<br>
→ EvidencePassage<br>
→ RetrievalResult<br>
→ GroundedAnswerClaim<br>
→ UserConfirmedAction.

If a node does not exist, ARK must not pretend a downstream node exists.

## 5. Canonical domain contracts

Reuse existing production types wherever possible. Do not create competing parallel models.

### UserProfile

The profile stores explicit user-owned context:

- country;
- state, province or region;
- optional locality;
- environment types;
- household size;
- optional dependants, pets and special needs;
- language and units;
- risk priorities;
- storage budget;
- created/updated timestamps;
- profile schema version.

Location is optional. ARK must not silently infer or upload it. If the region is unknown, use a global baseline and state that regional ranking is unavailable. Changing the region re-ranks recommendations without deleting existing knowledge or household state.

### KnowledgePackManifest

A pack manifest describes a possible source:

- pack identity;
- publisher or source;
- title and purpose;
- edition and version;
- language;
- licence;
- source URI;
- artifact format;
- byte size;
- SHA-256;
- signature or trust metadata where available;
- domains;
- regions and jurisdictions;
- dependencies;
- capabilities;
- update information.

A catalogue manifest is not an InstalledPack.

### InstalledPack

An installed pack binds:

- pack identity and version;
- local artifact path;
- verified digest and size;
- installation time;
- verification time;
- Reader capability;
- index identity and state;
- retrieval capability;
- enabled/source-scope state.

### EvidencePassage

An evidence passage binds:

- deterministic evidence ID;
- pack identity and version;
- document identity;
- canonical locator;
- title;
- passage text;
- passage or section span;
- domain and region metadata;
- retrieval method;
- index/source version;
- relevance information.

Titles alone are never sufficient source identity.

### RetrievalRequest and RetrievalBundle

A request contains the raw question plus interpreted intent, risk, domain, region, source scope, constraints and clarification state.

A bundle contains only evidence selected from verified installed indexed content, together with source summaries, warnings, index versions and no-evidence reasons.

### GroundedAnswer

An answer contains:

- answer mode;
- query identity;
- model identity where relevant;
- ruleset version;
- source scope;
- claims;
- immediate actions;
- cautions;
- clarification questions;
- uncertainty;
- citations;
- safety flags;
- answer status.

Answer modes include:

- retrieval-only;
- local-model-draft;
- checked-answer;
- no-evidence;
- model-unavailable;
- index-unavailable;
- generation-failed.

### PreparednessAction

An action retains:

- action identity;
- household plan identity;
- user-visible text;
- category;
- source/evidence IDs where available;
- originating answer;
- status;
- user-confirmed state;
- timestamps.

A model suggestion is not a completed action.

## 6. Knowledge acquisition mechanics

The knowledge lifecycle is:

CATALOGUED<br>
→ QUEUED<br>
→ DOWNLOADING<br>
→ PAUSED or INTERRUPTED<br>
→ DOWNLOADED_CANDIDATE<br>
→ VERIFYING<br>
→ VERIFIED<br>
→ INSTALLING<br>
→ INSTALLED<br>
→ INDEX_QUEUED<br>
→ INDEXING<br>
→ READY.

Failure states are explicit:

- download failed;
- verification failed;
- install failed;
- index failed;
- corrupt;
- low storage;
- permission denied;
- source unavailable;
- cancelled;
- removed;
- stale.

Rules:

- partial files are never readable as installed knowledge;
- checksum failure quarantines or removes the candidate safely;
- verification precedes installation;
- installation is atomic;
- an update cannot destroy the currently working version before replacement is verified and installed;
- cancelled or interrupted work is resumable or restartable;
- process death does not reset progress to a false initial state;
- catalogue unavailability shows last-known metadata with an offline/stale label;
- one damaged pack does not poison unrelated packs.

The app must distinguish:

- catalogue available;
- candidate downloaded;
- publisher metadata checked;
- structurally valid;
- verified;
- installed;
- indexed;
- searchable;
- readable;
- usable by Ask ARK.

## 7. Index mechanics

Index state is separate from installation:

- NONE;
- QUEUED;
- BUILDING;
- PARTIAL;
- READY;
- STALE;
- FAILED;
- CANCELLED;
- REBUILD_REQUIRED.

An index records:

- exact source pack identity;
- archive digest and byte length;
- schema/tokenizer version;
- build time;
- document count;
- capabilities;
- checkpoint/progress;
- failure state.

The current body-term index is derived, bounded and single-cache. Its build is explicit, offline and cancellable. It stores term-to-document-path postings without body text. Publication is atomic. Failed or cancelled builds publish nothing and preserve a previous complete cache.

The index can suggest candidate paths. It cannot create evidence. Ask ARK must re-read candidate documents from the exact bound archive and use the read result’s SourceRef.

Do not claim semantic retrieval, embeddings, full-text coverage or relevance ranking unless those mechanics genuinely exist and are tested.

## 8. Profile, region and relevance mechanics

Profile configuration should be a first-run or clearly accessible setup journey, not a buried technical setting.

The user may configure:

- region/jurisdiction;
- environment;
- household context;
- priority domains;
- language/units;
- storage limits;
- desired balance of broad reference versus focused packs.

Recommendation ranking uses:

- explicit region;
- environment;
- household context;
- selected priorities;
- pack domain and region metadata;
- storage and dependencies;
- installed state;
- source quality metadata;
- user choices.

Unknown values remain unknown. ARK must not infer household size, medical needs, supplies, capabilities or location from behaviour.

When a profile changes:

- preserve existing installed content;
- recompute recommendations;
- mark affected recommendations stale if necessary;
- explain the reason for changed ordering;
- never silently download or remove content.

Emergency contacts must be jurisdiction-aware. Do not hardcode one emergency number as universal. If the region is unknown or the contact source is unavailable, say so.

## 9. Retrieval mechanics

The retrieval pipeline is:

raw question<br>
→ normalise<br>
→ classify intent, risk, domain, region and constraints<br>
→ determine source scope<br>
→ filter to verified installed indexed content<br>
→ generate deterministic candidates<br>
→ rank candidates<br>
→ select bounded passages<br>
→ preserve identity and conflicts<br>
→ construct RetrievalBundle<br>
→ optionally pass it to the local model.

Candidate generation may use:

1. exact canonical identity;
2. exact title;
3. title token matching;
4. phrase matching;
5. full-text keyword matching;
6. category/domain metadata;
7. regional metadata;
8. semantic similarity only when actually implemented.

Ranking must preserve:

- exactness;
- term coverage;
- phrase proximity;
- domain relevance;
- region relevance;
- source scope;
- diversity;
- duplicate suppression;
- known edition/freshness metadata.

Catalogue-only, unverified, corrupt, partial or non-installed packs are excluded.

If no evidence meets the threshold, return NO_EVIDENCE or ask for clarification. Never fill the gap with model memory.

If sources conflict, preserve the disagreement and source identities. The model may explain supplied disagreement but may not silently resolve it as authoritative.

## 10. Query interpretation and risk

Create one reusable query representation containing:

- intent;
- domain;
- urgency;
- risk level;
- region;
- entities;
- requested outcome;
- user-provided facts;
- missing facts;
- constraints;
- clarification state;
- uncertainty.

Use deterministic interpretation first where practical. A local model may help classify language, but it cannot inject unsupported facts.

High-risk questions require:

- visible safety state;
- source-backed immediate guidance where available;
- appropriate escalation to professional or emergency help;
- concise clarification questions;
- no unsupported diagnosis or identification certainty;
- no delay of obvious urgent guidance while waiting for optional details.

Medical, animal-identification, poisoning, fire, structural and similar scenarios are generic test domains, not hardcoded answer handlers.

## 11. Ask ARK mechanics

The production pipeline is:

user question<br>
→ classify intent/risk<br>
→ determine installed source scope<br>
→ retrieve evidence<br>
→ rank and limit passages<br>
→ build bounded context<br>
→ invoke local model if ready<br>
→ parse output<br>
→ validate citation IDs<br>
→ apply RULESET/safety checks<br>
→ render answer, evidence, uncertainty and next actions.

The context envelope contains:

- question;
- minimal relevant profile context;
- query interpretation;
- selected source scope;
- retrieved passages;
- exact source identities;
- evidence limitations;
- versioned ARK reasoning policy;
- output schema;
- ruleset version.

The embedded reasoning policy may teach the model to:

- prioritise immediate safety;
- distinguish evidence from inference;
- ask for missing details;
- use only supplied evidence for factual claims;
- state uncertainty;
- preserve citations;
- recommend opening the source;
- refuse unsupported certainty;
- never claim unavailable sources were used.

The policy is not a substitute for factual knowledge.

The model must never:

- cite a source it did not receive;
- claim an uninstalled pack was consulted;
- treat model memory as installed ARK knowledge;
- turn speculation into a fact;
- hide that the result is an unverified draft;
- silently mutate preparedness state.

If structured output fails, do not fabricate a citation map. Show a safe unverified draft or retrieval-only evidence with a failure explanation.

If no model is ready, Reader and Search remain useful and Ask ARK reports MODEL_UNAVAILABLE.

If the index is unavailable, the model must not answer from memory as if it had retrieved ARK evidence.

## 12. Provenance and checked answers

Every factual claim must have an explicit origin:

- PACKAGE;
- USER;
- DEVICE;
- SYSTEM_DERIVED;
- MODEL_UNVERIFIED;
- USER_SAVED_SYNTHESIS.

PACKAGE claims require source identity. SYSTEM_DERIVED claims require versioned rules and traceable inputs. USER and DEVICE facts must originate from trusted app paths, not model assertions.

A derived index, summary, embedding, graph or cache is not source evidence by itself.

A checked answer requires the existing trusted edition-matched RULESET path. A fluent model response, structurally valid ruleset or locally calculated digest does not create checked-answer authority.

If a claim cannot be tied to an authorised origin, it must be omitted, labelled uncertain or shown as unverified model output.

## 13. Preparedness and action mechanics

The action flow is:

retrieved guidance<br>
→ proposed action<br>
→ user review<br>
→ explicit confirmation<br>
→ saved household action<br>
→ optional supply/task linkage<br>
→ coverage update<br>
→ next recommendation.

ARK must not infer:

- that a supply exists;
- that a task is complete;
- that a household is safe;
- that a person has a capability;
- that a recommendation was accepted.

Preparedness summaries must use actual persisted values and must distinguish:

- not recorded;
- partial;
- user-confirmed;
- complete;
- stale;
- unknown.

An action retains evidence identity where possible. On restart, it restores exactly as persisted.

The future Situation layer should connect observations, resources, capabilities, conditions, constraints, evidence, actions and timelines. It should recalculate as user-entered conditions change while preserving what changed and when. It must not become a giant scenario-specific state machine.

## 14. Local model lifecycle

Model acquisition and knowledge acquisition are separate.

Model lifecycle:

CATALOGUED<br>
→ IMPORTING or DOWNLOADING<br>
→ COPIED_TO_TEMP<br>
→ HASHING<br>
→ METADATA_VALIDATION<br>
→ COMPATIBILITY_CHECK<br>
→ RUNTIME_INITIALISING<br>
→ READY<br>
→ ACTIVE.

Failure states include:

- invalid hash;
- invalid metadata;
- incompatible runtime;
- insufficient memory;
- insufficient storage;
- initialisation failed;
- damaged;
- removed;
- unavailable.

Rules:

- verify before activation;
- keep the prior active model during replacement;
- swap only after the replacement initialises successfully;
- roll back on failure;
- persist active model identity;
- show actual model and integrity state;
- separate model readiness from knowledge readiness;
- do not claim benchmark quality without measured device evidence.

## 15. UI mechanics

The user-facing architecture should be:

### Field Desk

Orient the user. Show region, emergency access, knowledge readiness, model readiness, index readiness, preparedness coverage and one or two meaningful next actions.

### Library

Show installed packs, verification, indexing, readability, progress, failures, recovery and removal/update actions.

### Search

Show search scope, source identity, verification state, index capability and exact Reader opening.

### Reader

Show original content, pack/version, article identity, locator and source state. It must remain useful without AI.

### Ask ARK

Show model state, selected source scope, index state, question, grounded draft or retrieval-only result, citations, uncertainty, source-opening controls and save-action controls.

### Preparedness

Show actual household plan, supplies, quantities, confirmed tasks, proposed actions, coverage and next steps.

### Offline Setup

Show model lifecycle, import/change/remove, integrity, compatibility, source scope, answer-checking state and storage/runtime limitations.

Do not implement every feature as a large generic grey card. Use meaningful status rows, contextual actions, progressive disclosure, source chips and clear primary actions. Every visible primary control must work.

## 16. Failure and recovery contract

These are normal product states:

- no internet;
- catalogue unavailable;
- interrupted transfer;
- process death;
- low storage;
- low battery;
- corrupt archive;
- stale index;
- conflicting sources;
- unavailable model;
- incompatible runtime;
- missing evidence;
- failed generation;
- unavailable emergency metadata.

For every failure, show:

- what failed;
- what remains available;
- what remains trustworthy;
- what can be repaired;
- the next user action.

Never convert an error into an empty success state.

## 17. Execution order

Phase 1D release acceptance remains NOW and must be completed first.

After Phase 1D acceptance, use this product order:

1. complete the grounded knowledge-to-action loop;
2. complete profile/region-driven source relevance;
3. improve focused survival catalogue and pack recommendations;
4. improve acquisition interruption/recovery;
5. improve index lifecycle and deterministic retrieval coverage;
6. improve model import, compatibility, replacement and recovery;
7. connect evidence to confirmed preparedness actions and supply coverage;
8. improve Field Desk state composition and UI hierarchy;
9. repair deterministic Android smoke paths;
10. implement export/backup/migration as a separate portability slice.

Do not implement all ten at once. Each slice must have one complete user outcome and its own acceptance evidence.

## 18. Acceptance criteria

The primary grounded-loop slice is complete only when a deterministic fixture or real verified pack can demonstrate:

1. a catalogue entry is not treated as installed evidence;
2. a verified installed source is indexed with an honest capability state;
3. a general question is interpreted without a one-off scenario handler;
4. retrieval returns evidence with exact source identity;
5. derived index candidates are re-read from the bound archive;
6. the model receives only bounded selected evidence;
7. the answer is labelled retrieval-only, unverified draft or checked answer correctly;
8. invalid citations are rejected or flagged;
9. the user can open the exact source in Reader;
10. no evidence, no model and no index states are usable and honest;
11. a user-confirmed action persists after restart;
12. changing region changes recommendations without deleting state.

Also test:

- duplicate article titles across packs;
- conflicting source passages;
- interrupted/cancelled acquisition;
- checksum failure;
- index cancellation and rebuild;
- model replacement rollback;
- low storage;
- process death;
- offline Reader/Search;
- smoke selectors and stable interaction semantics.

Host tests, CI, emulator smoke and physical-device acceptance are separate evidence layers.

## 19. Documentation and implementation discipline

Do not use this document as permission for a broad rewrite.

For every implementation task, record:

- objective;
- affected planes;
- exact files;
- protected invariants;
- current baseline;
- scope;
- acceptance criteria;
- tests;
- verification depth;
- human/device gates.

Mark each mechanic as:

- PLANNED;
- IMPLEMENTED;
- TESTED;
- SELF-VERIFIED;
- INDEPENDENTLY AUDITED;
- PHYSICALLY DEVICE-VERIFIED.

Never collapse these statuses into “done”.

When code, tests and documentation conflict, identify the contradiction and resolve it from evidence. Do not silently choose the easiest wording.
