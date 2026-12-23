# ARK Constitution / Architecture North Star v1.0

Status: living architecture direction, reconciled 2026-12-24; provisionally v1.0.

## Reconciliation addendum — operational mechanics anchor

This constitution remains the durable architectural direction. The cross-system implementation contract
is now [docs/ARK_MECHANICS_SPEC.md](ARK_MECHANICS_SPEC.md); the execution sequence is
[docs/ARK_ROADMAP.md](ARK_ROADMAP.md); and observed implementation/device evidence is owned by
[../CONTINUATION.md](../CONTINUATION.md). Those documents must agree with this constitution, but
they serve different purposes and should not be collapsed into another speculative architecture rewrite.

The conceptual layers below map to five operational planes:

| Constitutional responsibility | Operational plane | Current responsibility |
|---|---|---|
| Experience | Presentation | Field Desk, Preparedness, Library, Reader, Search, Ask ARK and transparent states |
| Situation / continuity orchestration | Control + Action | profile, region, household plan, supplies, user-confirmed actions |
| Knowledge Engine | Knowledge | catalogue, acquisition, verification, installed corpus and index |
| Intelligence Engine | Intelligence | deterministic retrieval plus optional bounded local synthesis |
| Trust / provenance | Cross-cutting invariant | claim origin, source identity, verification, uncertainty and RULESET boundaries |

The target data flow is:

`user/region context → source selection → acquisition → verification → installation → indexing → retrieval → bounded model context → labelled draft → provenance/uncertainty → user-confirmed action`

This is a target contract, not a claim that every transition is complete. At the current production-code
baseline `3f1ec917d8c1c2aa97cc4e35b9a2a00c6a5f743e`, the body-text index is only a candidate-retrieval
aid, local model output is unverified unless a validated authority path exists, and Phase 1D release gates
remain authoritative. Do not refactor the architecture merely to make the diagram look complete: finish
the release gates, then implement one evidence-to-action vertical slice through the existing boundaries.


This document records ARK's identity and long-term architectural invariants. It guides future work; it does not override the execution contract in `AGENTS.md`, the evidence boundary in `docs/PROVENANCE_AND_INTELLIGENCE.md`, the ZIM reader boundary in `docs/NATIVE_ACCESS.md`, or development-control policy in `docs/DEVELOPMENT_CONTROL.md`. It describes responsibilities and direction, not mandatory Kotlin classes, modules or directory structure.

## 1. Identity

ARK is a personal continuity, knowledge and resilience platform. It should remain useful across the whole continuum:

Normal life → Preparedness → Disruption → Emergency → Prolonged off-grid operation → Recovery → Normal life

ARK is not merely a survival checklist, disaster app, chatbot, offline encyclopedia, maps app, inventory tracker or preparedness app. Those are capabilities inside a larger system.

The fundamental question ARK helps answer:

> Given what I have, where I am, what is happening, what infrastructure remains available, and what information can be trusted - what can I do now and what should I prepare to do next?

ARK's North Star: **Preserve knowledge. Empower humanity. Eliminate barriers.**

## 2. Architectural responsibilities

Conceptual layering:

```
ARK
│
EXPERIENCE
│
SITUATION / CONTINUITY ORCHESTRATION
│
Knowledge Engine · Intelligence Engine · Resilience Engine
│
Spatial Engine
│
TRUST / PROVENANCE
│
PACKAGE PLATFORM
│
DEVICE LAYER
```

These are responsibilities, not class names. ARK should increasingly be built from reusable primitives rather than isolated features: integrate once, use everywhere.

Current mapping (a starting point, not a final decomposition):

- Experience: `MainActivity`, `ArkUi`, `ConsumerPresentation`, `ReaderActivity`.
- Knowledge: `BoundZimArchive`, `ZimHeader`, `ZimDirectory`, `ZimCluster`, `KnowledgeCatalog`, `Kiwix*`.
- Intelligence: `ModelStore`, `ModelCatalog`, `LocalAssistant`, `SynthesisOrchestrator`, `LiteRtLmSynthesisRuntime`.
- Resilience: `Supplies`, `SupplyCatalog`, `ReadinessEngine`, `ResourceMath`.
- Spatial: not implemented yet; `KnowledgeTopic.MAPS` is reserved.
- Trust / provenance: `Provenance`, `ExactEvidenceSelector`, `Ruleset*` authority pipeline, `ArchiveVerificationIndex`.
- Package platform: `PackageManifest`, `PackageIntegrity`, `RulesetInstaller`, Kiwix acquisition.
- Device layer: `DeviceProfileCollector`, Android storage/download APIs, `SafRandomAccessSource`.

## 3. Constitutional principles

### 1. Offline sovereignty

Essential ARK operation must not require continuous external infrastructure. Where required local resources exist, users must be able to configure, read, search, plan, manage resources, run local intelligence, administer and recover without internet access. Internet enhances ARK; it does not define whether ARK exists.

### 2. Local ownership and portability

Users own their locally generated ARK state. Important user data must not become hostage to an account, subscription, cloud service, vendor or ARK server. Provide documented export and migration paths where practical, and prefer documented/open formats over opaque internal representations. Distinguish personal backups from shareable capability packages, especially where household state is sensitive.

### 3. Offline bootstrap and capability replication

A compatible new device should eventually become operational from locally available ARK resources without contacting ARK infrastructure. A provisioned ARK device should be able to help provision another where technically and legally permitted: shareable setup, household backup, full migration or custom bundles. General resources must not automatically carry private household information, and the receiver must validate integrity, compatibility, storage, device capability and package/model requirements, adapting rather than blindly cloning.

### 4. Survivability beyond the project

ARK should remain usable if ARK's servers, organisation, original maintainers or primary distribution channels disappear. Users should retain the ability to run installed ARK, access installed knowledge, export important state, transfer compatible resources, reinstall preserved packages, understand package formats and rebuild from open source.

Knowledge survivability is part of the mission: where licensing permits, ARK-compatible knowledge should remain recoverable independently of the ARK application. The mission is not merely "preserve ARK"; it is "preserve knowledge".

### 5. No permanent single point of dependency

Avoid architectural dependence on exactly one model vendor, inference runtime, knowledge publisher, map provider, file format, update service, ARK server, distribution channel or original maintainer. Important boundaries should remain replaceable where practical.

### 6. Graceful degradation and restoration

Loss of one capability must not unnecessarily destroy unrelated capabilities:

- No internet → installed knowledge remains.
- No local AI → search, reader and planning remain.
- No GPS → manual location remains.
- No maps → knowledge remains.
- One corrupt package → other packages remain.
- Weak hardware → essential capabilities remain while expensive ones reduce.

ARK must never require its most sophisticated component to keep its basic components useful. Recovery is equally important: when connectivity, power, packages, models or storage return, capabilities should be restored coherently without destroying offline state.

### 7. Critical-path independence and safe partial operation

Emergency-critical functionality should have minimal dependency depth. Accessing essential guidance must not depend on AI, embeddings, an online account or a remote API when installed authoritative guidance exists. Incomplete or corrupted resources should be isolated: report what failed, what remains available, what remains trustworthy, and what can be repaired. One damaged subsystem must not poison the application.

### 8. Deterministic core, probabilistic enhancement

Where a problem can be solved deterministically, prefer deterministic mechanisms: integrity verification, resource arithmetic, package state, capability availability, lifecycle transitions, storage accounting, compatibility and configuration. AI enhances interpretation, retrieval, synthesis, natural interaction and reasoning; it does not replace deterministic truth. Important deterministic outputs should remain reproducible from the same inputs and rules. ARK must be useful with today's technology: future models may improve it, but are never required to rescue poor foundations.

### 9. Evidence before eloquence

A fluent AI response must never outrank better evidence merely because it sounds convincing. Optimise for grounded usefulness over persuasive prose. The model is an intelligence component, not an authority.

### 10. Uncertainty, time, jurisdiction and disagreement are first-class

Do not collapse unknown, estimated, stale, conflicting, user-reported, inferred, verified and unavailable into simplistic true/false state. Preserve when information was observed or retrieved, not only what is known; never imply stale information is current. Jurisdiction (country, state/province, local authority, institution) is part of applicability and provenance, not merely a search keyword. Global knowledge remains available while locally applicable information is prioritised.

When credible sources disagree, preserve the disagreement with context (jurisdiction, edition, evidence quality, incompleteness) instead of forcing artificial consensus or letting a model blend contradictions into a confident paragraph.

Content freshness, withdrawal and replacement are first-class: a withdrawn or superseded edition must not silently remain authoritative. Multilingual and culturally appropriate expansion must be architecturally supported rather than retrofitted screen by screen, and jurisdiction should carry language and terminology where relevant.

### 11. Capability and resource dependency awareness

Capabilities have prerequisites: generator without fuel is not reliable electrical capability; map without routing data is not routing; model without compatible runtime is not AI; downloaded package without verification is not trusted knowledge. Model resources as dependencies, and treat storage as a value hierarchy: critical knowledge and user-generated state outrank optional libraries, models, reproducible indexes, caches and temporary files. Never casually delete irreplaceable information to preserve disposable data. Performance, memory, battery and storage efficiency require measurable budgets rather than claims.

### 12. Explain consequential recommendations

For important recommendations, the user must be able to inspect why ARK recommended something: evidence, inputs, assumptions, calculations, freshness, jurisdiction and uncertainty. Keep the default surface simple; expose depth through progressive disclosure.

### 13. Reversible change and recoverability

Where practical, prefer rollback, atomic replacement, recovery, migration and resumability over irreversible mutation. This applies especially to packages, models, configuration, migrations, updates, Situation state and user data.

### 14. Stress-first consumer experience

Emergency workflows must assume reduced attention, fear, exhaustion, shaking hands, poor lighting, disability, limited time, battery and connectivity. Prefer large meaningful actions, minimal typing, clear hierarchy, reuse of known information, calm language, explicit uncertainty, obvious freshness and progressive disclosure. Sophisticated architecture must produce simpler interaction, not more technical UI. Accessibility commitments apply equally when the device is offline.

### 15. Progressive capability, not device exclusion

Degrade capability according to hardware rather than excluding lower-end devices. A weak phone may not run a strong model but should still provide reader, search, essential knowledge, inventory and deterministic planning where feasible. The hardware floor for essential ARK must remain much lower than for maximum ARK.

### 16. Content/engine separation and interoperability

Updating knowledge must not require updating ARK itself; updating ARK must not require replacing knowledge; updating a model must not invalidate the library; updating maps must not invalidate preparedness configuration. Keep content, engines and user state appropriately separable, and treat import/export and portability as architectural concerns. Document coherent interfaces for future developers: they should inherit contracts, not disconnected feature implementations.

### 17. User authority

ARK advises; the human remains in control. Automatic adaptation must not silently invent observations, overwrite user state, hide alternatives, make consequential external decisions, or present uncertain inference as user-confirmed fact.

### 18. Privacy proportional to sensitivity

Distinguish public downloaded knowledge, ordinary preferences, household inventory, location history, Situation history, emergency contacts, medical/dependency information and private documents. Apply stronger protection as sensitivity increases. Privacy must not depend on connectivity.

### 19. No fabricated availability

ARK must never claim it can perform an action or access information unless that capability exists in the current environment. It must distinguish available locally, last known, user reported, currently verified and unavailable. It does not call emergency services, contact people, obtain live weather, verify road status, locate operating shelters or retrieve current hazard information unless it actually can. Authoritative emergency guidance and appropriate escalation must stay clear, and ARK must never imply that it can summon help on the user's behalf.

### 20. Failure paths are first-class

ARK is intended for degraded environments, so interrupted downloads, lost connectivity, low battery, low storage, process death, reboot during work, corrupt archives, partial files, stale information, unavailable GPS, incompatible models, damaged indexes and unavailable external services are normal operating conditions. Test them as seriously as successful flows.

### 21. Free and open core

The essential ARK application and its core resilience capabilities are intended to remain free and open source. Core emergency functionality must not depend on paid access, accounts or an internet connection. Formal software licensing decisions remain subject to owner approval, and third-party knowledge retains its own terms.

## 4. Situation and continuity

Situation is an orchestration concept connecting existing and future engines, not one giant manager or a set of hard-coded disaster screens. It consumes capabilities from Knowledge, Intelligence, Resilience, Spatial, Provenance, Package Platform and the Device layer, and must not duplicate them.

A Situation represents the user's operational context and may be incomplete. Inputs may include event type and severity, location/jurisdiction, people and dependants, injuries, supplies, medications, equipment, power, communications, transport, shelter, hazards, user observations, installed knowledge and maps, last-known external information, uncertainty and time since observation.

Prefer reusable primitives: Situation, Observation, Resource, Capability, Condition, Constraint, Evidence, Action, Dependency, Timeline, Jurisdiction, Freshness, Uncertainty. Specific scenarios - outage, flood, bushfire, travel, camping, prolonged off-grid living - are represented using those primitives, not separate app modes.

A living action roadmap may organise actions into now, next few hours, tonight/next period, next 24 hours, contingencies if conditions worsen or improve, and information to refresh when connectivity returns. It recalculates as conditions change and preserves a timeline of what changed, when, which assumptions became invalid, what was consumed and what was completed.

## 5. Knowledge, intelligence and package platform

Installed knowledge and evidence are the durable information layer. Models are interchangeable reasoning, synthesis and interface components operating over that information. Upgrading intelligence must not mean rebuilding knowledge, and knowledge must remain useful without any model.

A package should eventually describe identity, version/edition, publisher, language, region/jurisdiction, licence, format, integrity, dependencies, capabilities, update information, indexing requirements, provenance and compatibility declaratively. Adding a well-formed compatible source should approach: declare/import → verify → catalogue → index → Search discovers it → Reader understands it → Ask ARK retrieves it → provenance follows it → relevant ARK domains consume it, without bespoke integration for every consumer.

Retrieval should remain useful without AI. A serious offline pipeline is: query understanding → lexical retrieval → semantic retrieval where available → metadata/region filtering → ranking/reranking → evidence selection → context construction → local inference → citations → uncertainty. Weak devices get excellent deterministic access; capable devices get stronger intelligence over the same knowledge.

## 6. Everyday use

ARK must not feel like software waiting for catastrophe. Everyday use includes knowledge, search, reader, local AI, household supplies, equipment and manuals, learning, maintenance, maps, travel and off-grid planning. Everyday usefulness → better preparedness → better Situation context → better emergency assistance. ARK should support extreme scenarios without presenting itself as fear-driven software: calm, practical, evidence-oriented and accessible.

## 7. Architectural heuristic

Build one primitive that unlocks twenty capabilities rather than twenty isolated features. Before adding a subsystem, ask whether an existing engine or primitive can carry the responsibility, whether the change is reversible, and whether it preserves independently verified behaviour.

## 8. Implementation discipline

- Prefer evolutionary architecture over reimplementation. Preserve what works.
- Do not perform broad refactors to make the repository resemble a diagram.
- Do not create speculative abstractions before a real consumer needs them.
- Introduce architectural change through coherent, testable slices.
- Distinguish implemented, locally tested, exact-SHA CI verified, independently audited and physically device verified.
- Exact-SHA CI and independent audit are required for meaningful trust-boundary or architectural changes.
- Consumer-critical workflows must be physically verified on real devices.

This document does not authorize any migration by itself. It is the reference for deciding which smallest missing abstraction has the highest future leverage when the current release-critical work is complete.
