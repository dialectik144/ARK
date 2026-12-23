# ARK product bible

Status: durable product intent and feature contract.
This document explains what ARK is meant to be. It does not prove that every capability is implemented or verified.

## Operational product contract — reconciled 2026-12-24

The product bible defines user-facing intent. The executable cross-system mechanics live in
[docs/ARK_MECHANICS_SPEC.md](ARK_MECHANICS_SPEC.md), the implementation sequence lives in
[docs/ARK_ROADMAP.md](ARK_ROADMAP.md), and observed truth lives in
[../CONTINUATION.md](../CONTINUATION.md). Do not duplicate those contracts here or treat this
document as evidence that a feature exists.

ARK's product is one connected offline system, not a set of adjacent tools:

`configure profile and region → select relevant knowledge → acquire → verify → install → index → retrieve → ask within evidence boundaries → draft with citations and uncertainty → confirm an action → update preparedness state`

The three user-facing products are:

1. **Knowledge:** a relevant, inspectable offline corpus that remains useful without AI.
2. **Bounded intelligence:** deterministic retrieval plus optional local synthesis that is subordinate to installed evidence.
3. **Action:** a user-owned plan, supplies and confirmed tasks that turn knowledge into practical continuity.

### Reconciled product boundaries

- Wikipedia is the broad foundational corpus, not a claim that Wikipedia is automatically installed.
- Specialist packs deepen survival, first aid and medical reference, water, food production and preservation, shelter, fire, sanitation, repair and engineering, plants, animals, navigation, communications, energy, hazards and regional guidance.
- Regional profile data affects ranking and recommendations only when the user provides it or explicitly selects it. Unknown location remains unknown; ARK never silently infers jurisdiction.
- Generic resources such as food-recall feeds may be useful optional sources, but they are not the default centre of ARK's offline survival collection.
- A catalogue entry is not an installed source. A downloaded file is not installed until integrity and metadata checks succeed. A model is not a knowledge authority.
- Ask ARK may explain, compare and organise retrieved evidence, but it must label drafts, show source identity, disclose uncertainty and escalate urgent/high-risk situations rather than manufacture certainty.
- Preparedness state is user-authored or deterministically derived from stored user/device/source facts. ARK may recommend a next action; it may not claim the action happened without user confirmation.

### Current product position

The latest documented production-code baseline is `3f1ec917b9af97dbd093ad6da5e064efdc04cfaf`. The branch may contain later documentation-only reconciliation commits. Field Desk, navigation, household emergency-plan persistence and the current catalogue work are part of the documented baseline, but Phase 1D remains gated by smoke, update, model acquisition, exact-SHA and physical-device evidence. The next implementation target after those gates is the grounded knowledge-to-action loop:

`verified installed source → deterministic retrieval → bounded local draft → visible provenance/Reader entry → user-confirmed preparedness action`

This section resolves product-language conflicts; it does not expand the current alpha scope or replace the acceptance contract.

## 1. Identity

ARK is a free, open-source, offline-first personal continuity, knowledge and resilience platform.

North Star:

> Preserve knowledge. Empower humanity. Eliminate barriers.

ARK should be useful across the full continuum:

Normal life → preparedness → disruption → emergency → prolonged off-grid operation → recovery → normal life.

ARK is not merely a survival checklist, disaster app, chatbot, offline encyclopedia, maps app or inventory tracker. Those are capabilities inside a larger system.

The core question is:

> Given what I have, where I am, what is happening, what infrastructure remains available, and what information can be trusted, what can I do now and what should I prepare to do next?

## 2. Product promise

ARK gives people durable access to knowledge and practical decision support when internet access, electricity, services or conventional infrastructure are unreliable.

The essential product promise is:

- knowledge remains useful without continuous internet;
- installed sources remain readable and searchable without AI;
- local intelligence enhances knowledge instead of replacing it;
- recommendations disclose their evidence, inputs, assumptions, freshness and uncertainty;
- user-owned state remains portable and recoverable;
- no capability is presented as available when it is not actually available.

## 3. Primary users and conditions

ARK is designed for ordinary Android users, including people with limited technical skill, limited connectivity, disability, stress, low battery, low storage or reduced attention during emergencies.

The primary acceptance device is the Motorola Edge 60 Fusion with 12 GB RAM, but essential capabilities must degrade to lower hardware rather than excluding it.

The user should not need to understand packages, models, ZIM files, provenance or runtime compatibility to complete a normal task. Those details remain available through progressive disclosure for advanced users and troubleshooting.

## 4. Core capability groups

### Knowledge and Library

Users choose knowledge sources, and ARK:

1. discovers or imports the source;
2. checks publisher metadata, licence and compatibility;
3. downloads or receives the content with visible progress;
4. verifies size, checksum and format;
5. installs or registers it without unnecessary duplicate copies;
6. obtains authoritative metadata;
7. exposes it in Library;
8. makes it readable and searchable offline;
9. carries package/document/revision provenance into retrieval and answers.

A pack is never shown as installed, trusted or ready before verification succeeds.

Expected knowledge domains include:

- broad reference knowledge such as Wikipedia;
- essential medical information;
- survival and sustainable living;
- engineering and mechanics;
- agriculture and food production;
- Australian and regional preparedness;
- science and education;
- maps and spatial knowledge;
- equipment manuals and household knowledge.

The catalogue is modular. New lawful, compatible sources should be addable without rewriting every consumer feature.

### Reader

Reader is a first-class capability, not an AI display surface.

It must preserve exact article/content identity, bookmarks, history and continuity where supported. It must remain useful with no model, no internet and no generated synthesis. Original source content remains accessible, and source/original views must not be simulated by merely relabelling derived content.

### Search

Search should work deterministically over installed material and catalogue metadata. AI may improve interpretation or ranking later, but search must not require a model.

Search should show the source and verification state of results, support relevant regional/source filters and make recent or saved material inspectable without turning derived summaries into source evidence.

### Ask ARK and local intelligence

Ask ARK is an optional local synthesis layer.

The deterministic core builds a bounded EvidenceBundle from authorised installed sources, user-provided parameters and device facts. The model receives only the permitted bounded context.

Generated prose is an unverified draft unless it passes the separate approved checking path. Model weights are not installed knowledge. Model output cannot create citations, source claims or authoritative Library entries by itself.

A verified local model must be:

- downloaded from an approved direct source;
- checked for expected size and SHA-256;
- installed atomically;
- validated by the supported runtime;
- recognised by ARK;
- explicitly selected or made active through an honest state transition.

If the model is missing, damaged, incompatible or unverified, Ask ARK must explain that state rather than silently falling back.

Checked answers require a genuine edition-matched RULESET and approved checking material. That requirement must not be weakened to make the feature appear finished.

### Preparedness and resilience

Preparedness turns knowledge into practical context without pretending to know facts the user has not provided.

It should help users record and reason about:

- water;
- food;
- medical needs;
- power;
- communications;
- shelter;
- navigation;
- safety;
- household needs;
- equipment and supplies;
- people and dependants;
- location and jurisdiction;
- constraints, time and resource consumption.

Resource calculations must disclose assumptions. A recorded supply is not proof that it exists physically; a recommendation is not a guarantee.

Preparedness is a reusable resilience engine, not a collection of disconnected disaster screens.

### Situation and continuity

A future Situation layer should connect knowledge, intelligence, preparedness, spatial data, provenance, packages and device facts.

It should represent incomplete operational context such as event, severity, location, people, injuries, supplies, power, communications, transport, shelter, hazards, observations, freshness and uncertainty.

It should produce a living action roadmap:

- now;
- next few hours;
- tonight or next period;
- next 24 hours;
- contingencies if conditions worsen or improve;
- information to refresh when connectivity returns.

It must preserve user authority and never silently invent observations or overwrite user state.

### Updates, portability and sharing

ARK updates must remain separate from knowledge and models:

- updating ARK must not require replacing installed knowledge;
- updating knowledge must not require updating the app;
- updating a model must not invalidate the Library;
- updating maps must not destroy preparedness state.

APK updates must use Android's normal signed-package rules: unchanged application identity, increasing versionCode and the same stable signing certificate. Installation may be handed to Android's package installer; ARK must report accurately whether an update is available, compatible or blocked.

Long-term distribution should support lawful opt-in sharing and migration through local browser access, local Wi-Fi or removable media where technically and legally permitted. Private household state must not be included in public packages by default. All imports require integrity, compatibility, storage and provenance checks.

## 5. Trust and failure behaviour

ARK is designed for degraded environments. The following are normal states, not exceptional surprises:

- no internet;
- interrupted download;
- process death or reboot;
- low storage;
- low battery;
- corrupt archive;
- stale or conflicting information;
- unavailable GPS;
- incompatible model;
- damaged index;
- unavailable external service.

Each state must expose:

- what failed;
- what remains available;
- what remains trustworthy;
- what can be repaired;
- what action the user can take next.

One damaged package must not poison unrelated capabilities.

## 6. Experience principles

The interface is phone-first, calm and practical:

- immediate emergency access;
- plain task language;
- large meaningful actions;
- progressive disclosure;
- visible source and verification state;
- minimal typing;
- no generic dated dashboard feel;
- no decorative complexity that hides state;
- meaningful accessibility labels and touch targets;
- technical depth available without forcing ordinary users through it.

ARK should feel alive because the state is meaningful and interactive—not because it is covered in decorative animation.

## 7. Reference products and what ARK learns from them

These are reference points, not dependencies or instructions to copy their interfaces.

| Reference | Useful lesson | ARK boundary |
|---|---|---|
| Kiwix and ZIM-based offline reading | large offline knowledge can be distributed and read locally | ARK adds its own package lifecycle, provenance, verification and resilience context |
| Wikipedia and other open knowledge corpora | broad, lawful reference material can remain useful offline | a corpus is not automatically current, local, authoritative or sufficient for every decision |
| Obsidian-style local knowledge vaults | local ownership, durable files, links and user portability | ARK is not a note-taking app; personal state and public knowledge remain distinct |
| Android package installer and Play Store conventions | signed packages, version codes and explicit user installation are safer than silent replacement | ARK must preserve Android signing rules and accurately explain migration/update limits |
| Local model managers such as Ollama or LM Studio | models need visible lifecycle, compatibility, storage and runtime state | ARK must remain Android-native, source-bounded and useful without a model |
| Official regional systems such as NSW emergency authorities | jurisdiction and local relevance materially affect preparedness guidance | ARK must cite and verify the applicable source; it must not pretend to provide live emergency response unless it truly can |
| F-Droid/open distribution practices | free/open software can remain redistributable without a single commercial gatekeeper | third-party content licences and Android signing still apply |

## 8. Non-goals

ARK is not intended to:

- become a cloud-only assistant;
- make unsupported claims sound authoritative;
- silently contact emergency services or people;
- replace medical, emergency or professional judgement;
- require paid access for core resilience;
- bundle every possible corpus into the APK;
- make AI mandatory for basic reading/search;
- hide uncertainty, freshness or jurisdiction;
- begin a feature because it sounds impressive when a smaller reusable primitive is missing.

## 9. Feature status vocabulary

Every feature must be labelled separately as:

- PLANNED — product requirement exists;
- IMPLEMENTED — code exists;
- TESTED — stated machine checks passed;
- SELF-VERIFIED — builder checked likely failure modes;
- INDEPENDENTLY AUDITED — fresh review completed;
- PHYSICALLY DEVICE-VERIFIED — tested on the target Motorola.

Never collapse these into one “done” label.
