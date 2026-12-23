# ARK universal context

Status: stable cross-branch product and engineering context, reconciled 2026-12-24.

This file is safe to carry across `main`, phase branches and future development branches. It defines
the durable ARK product contract. It does not claim that the current branch implements every mechanic.
For live implementation evidence, read the current branch's `CONTINUATION.md`, production code, tests,
CI and device evidence.

## North star

> Preserve knowledge. Empower humanity. Eliminate barriers.

ARK is a free, open-source, offline-first field companion for people facing uncertainty, emergencies or
disrupted internet. It is one connected system:

`configure user and region → select relevant knowledge → acquire → verify → install → index → retrieve
→ ask a bounded question → generate a labelled draft → show evidence and uncertainty → save a
user-confirmed action → update preparedness state`

ARK is not merely a chatbot, a list of links, a survival checklist, an offline encyclopedia or an
inventory tracker. Those are parts of a trustworthy offline continuity system.

## Five product planes

1. **Control:** profile, region, settings, capability status and explicit user choices.
2. **Knowledge:** catalogue, acquisition, verification, installation, metadata and offline corpus.
3. **Intelligence:** deterministic retrieval plus optional local synthesis bounded by installed evidence.
4. **Action:** household plan, supplies, coverage, user-confirmed tasks and next actions.
5. **Presentation:** Field Desk, Preparedness, Library, Reader, Search, Ask ARK and honest states.

## Non-negotiable invariants

- Installed knowledge remains useful without AI or network access.
- Catalogue visibility is not installation.
- A downloaded file is not installed until integrity and metadata verification succeeds.
- Every factual answer traces to installed verified source evidence, user input, device fact or a clearly
  labelled system derivation.
- A local model is a synthesis tool, not a source authority.
- Unverified drafts never masquerade as checked answers.
- Unknown location, source, model compatibility, availability or household state remains unknown.
- Preparedness state is user-authored or deterministically derived; ARK never invents completed actions.
- Reader, Library, Search, RULESET, provenance, package verification, model verification, persistence
  and offline behaviour must not be weakened.

## Knowledge focus

Wikipedia is the broad foundational corpus when lawfully available and actually verified locally.
Specialist and regional sources add survival, first aid/medical reference, water, food production and
preservation, shelter, fire, sanitation, repair/engineering, plants, animals, navigation, communications,
energy, hazards and jurisdictional guidance. Generic feeds such as food recalls can be optional online
resources but are not the default definition of ARK's offline survival collection.

Every source should declare its role, topic, region, language, licence, size/checksum status, access
mode, installation state and verification state. Online catalogue entries are discovery only until a
real acquisition and verification path promotes them into the offline knowledge plane.

## Ask ARK contract

The intended pipeline is:

`question → intent/risk classification → retrieve installed evidence → select bounded passages →
construct model context → generate labelled draft → attach citations → apply RULESET/safety checks →
show answer, uncertainty, source actions and next steps`

If relevant installed evidence is absent, ARK must say so and offer a useful next action such as
searching the Library, opening a source, selecting a pack or seeking urgent human help. It must not
pretend that a model's general memory is an installed ARK source.

## Branch and status rule

Stable product intent and mechanics travel with the universal context layer. Current implementation,
test, CI, APK and device evidence are branch-local. A phase name in a document never proves that the
same code exists on another branch.

Read [BRANCH_CONTEXT_POLICY.md](BRANCH_CONTEXT_POLICY.md) for the sync procedure. Read
[OPENCODE_AGENT_PLAYBOOK.md](OPENCODE_AGENT_PLAYBOOK.md) for the adaptive four-agent workflow.

## Minimal startup for any agent

1. Verify the repository, branch and current HEAD.
2. Read this file and `AGENTS.md`.
3. Read the top of the current branch's `CONTINUATION.md), if present.
4. Read the branch's mechanics, roadmap and acceptance documents when present.
5. Inspect current code/tests before making claims.
6. Choose one bounded vertical slice, implement it completely, verify it and record the evidence.

The current active development line at the time this context was written is `dev/phase1d`. That is
a branch-local status note, not a requirement that future work remain on 1D.