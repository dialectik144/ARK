# ARK

Offline-first human knowledge preservation, grounded local intelligence and practical preparedness.

**Status:** active Android alpha on `dev/phase1d`. Phase 1D is **not declared green**. The live evidence record is `CONTINUATION.md`; the release gates are `docs/PHASE_1D_ACCEPTANCE.md`. A branch name, unit-test count or APK build never substitutes for exact-SHA smoke testing and Motorola Edge 60 Fusion acceptance.

## North star

> Preserve knowledge. Empower humanity. Eliminate barriers.

ARK is a calm, phone-first field companion for ordinary people facing uncertainty, emergencies or disrupted internet. Its purpose is not to be a generic chatbot, a pile of links or a decorative preparedness dashboard. It should turn trusted, installed knowledge into understandable decisions and user-confirmed actions while remaining useful when AI, network access or a particular source is unavailable.

The connected journey is:

`configure user and region → choose relevant knowledge → acquire → verify → install → index → retrieve → ask a bounded question → generate a labelled draft → show evidence and uncertainty → save a user-confirmed action → update preparedness state`

The system must never silently skip a trust boundary. Catalogue visibility is not installation; a downloaded file is not verified knowledge; a model draft is not an authoritative answer; a recommendation is not a household fact until the user confirms it.

## Read this repository in order

For any new agent, contributor or future context window:

1. [AGENTS.md](AGENTS.md) — operating rules and document routing.
2. [CONTINUATION.md](CONTINUATION.md) — current checkpoint, evidence, blockers and next exact slice.
3. [docs/ARK_UNIVERSAL_CONTEXT.md](docs/ARK_UNIVERSAL_CONTEXT.md) — stable context shared across branches.
4. [docs/BRANCH_CONTEXT_POLICY.md](docs/BRANCH_CONTEXT_POLICY.md) — universal versus phase-local evidence.
5. [docs/ARK_CONTEXT_INDEX.md](docs/ARK_CONTEXT_INDEX.md) — compact repository map.
6. [docs/ARK_MECHANICS_SPEC.md](docs/ARK_MECHANICS_SPEC.md) — cross-system mechanics, contracts and state transitions.
7. [docs/ARK_PRODUCT_BIBLE.md](docs/ARK_PRODUCT_BIBLE.md) — user-facing product intent and boundaries.
8. [docs/ARK_ROADMAP.md](docs/ARK_ROADMAP.md) — implementation sequence and deferred work.
9. [docs/PHASE_1D_ACCEPTANCE.md](docs/PHASE_1D_ACCEPTANCE.md) — current release gate.
10. [docs/OPENCODE_AGENT_PLAYBOOK.md](docs/OPENCODE_AGENT_PLAYBOOK.md) — adaptive four-role OpenCode workflow.
11. Relevant subsystem documents named by the context index — do not ingest the whole history by default.

When documents disagree, use this order:

`current production code/tests/device evidence > CONTINUATION.md > acceptance contract > mechanics specification > subsystem contract > product bible/north star > roadmap proposals > historical documents`

The mechanics specification explains what the connected system must do. It does not prove that a mechanism exists. The continuation record explains what has actually been observed. Do not create a competing bible, roadmap or mechanics document.


## OpenCode execution

OpenCode has a dedicated [agent playbook](docs/OPENCODE_AGENT_PLAYBOOK.md). It keeps future prompts
short while preserving the important operating model: the selected main model orchestrates four
sequential bounded roles, using two OpenCode Go agents and two free agents when available. Model names
are preferences, not permanent dependencies; OpenCode must inspect `/models`, choose exact live IDs
and adapt to capability, cost, speed and task fit. The main model still owns integration, trust
decisions, tests, checkpoints and delivery.

## Current implementation anchor

The latest documented production-code baseline is `3f1ec917b9af97dbd093ad6da5e064efdc04cfaf`. The branch may contain later documentation-only reconciliation commits. The current state is therefore:

- Field Desk/Home, navigation, household emergency-plan persistence and catalogue work are present in the documented baseline.
- The mechanics contract now defines the intended profile → knowledge → retrieval → bounded draft → action flow.
- The current body-text index is a candidate-retrieval aid, not semantic evidence by itself.
- Local AI output remains explicitly unverified unless a future validated authority path proves otherwise.
- Phase 1D acceptance still depends on smoke, update, offline-model, exact-SHA and physical-device evidence.
- The next product code after Phase 1D is the grounded knowledge-to-action vertical slice, not a broad feature expansion.

See [CONTINUATION.md](CONTINUATION.md) for the exact current branch head, test/build evidence and blockers.

## Product planes

ARK is one connected system with five operational planes:

1. **Control plane** — profile, region, settings, capability status and user choices.
2. **Knowledge plane** — catalogue, acquisition, verification, installation, metadata and offline corpus.
3. **Intelligence plane** — deterministic retrieval plus optional local synthesis bounded by retrieved evidence.
4. **Action plane** — household plan, supplies, coverage, user-confirmed tasks and next actions.
5. **Presentation plane** — Field Desk, Library, Reader, Search, Ask ARK and transparent status/error states.

Removing the model must not remove reading, search, provenance or preparedness. Removing the network must not remove installed knowledge. Removing an unverified source must not leave behind a claim that it is available.

## Knowledge focus

The default catalogue should serve offline continuity and survival rather than generic internet miscellany. Core areas are survival fundamentals, first aid and medical reference, water, food production and preservation, shelter, fire, sanitation, repair and engineering, plants and animals, navigation, communications, energy, disaster hazards and regional guidance. Wikipedia is the broad foundational corpus; specialist and regional packs add depth and jurisdictional relevance. Items such as generic food-recall feeds may be valid optional online resources but are not the default definition of ARK's survival corpus.

Every source must expose its role, region, access mode, installation state, verification state and honest limitations. Online catalogue entries are discovery only until a real offline acquisition and verification path exists.

## Existing product areas

- **Field Desk/Home:** orient the user and expose real current state.
- **Preparedness:** household context, supplies, coverage and saved actions.
- **Knowledge sources / Acquire:** choose relevant sources and manage acquisition honestly.
- **Library:** show genuinely installed verified knowledge.
- **Reader:** open the original source with provenance.
- **Search:** retrieve from installed local knowledge.
- **Ask ARK:** produce bounded, labelled drafts from selected installed evidence; never silently turn model output into verified fact.
- **More / Offline setup:** region, model lifecycle, answer-checking status and portability controls.

## Development principles

- Prefer one complete vertical slice over many partial screens.
- Preserve Reader, Library, Search, RULESET, provenance, package verification, model verification, persistence and offline guarantees.
- Use real repositories, state and persistence; never invent downloads, verification, metadata or success.
- Keep deterministic mechanics inspectable and model behaviour subordinate to evidence.
- Treat empty, loading, unavailable, interrupted, corrupt and recovery states as product behaviour.
- Use plain task language, progressive disclosure, accessible controls and meaningful status.
- Do not claim release readiness, Phase 1D green or physical acceptance without the evidence required by the acceptance contract.

## Architecture

The durable architecture is in [docs/ARCHITECTURE_NORTH_STAR.md](docs/ARCHITECTURE_NORTH_STAR.md). Subsystem-specific truth remains in the routed documents, especially:

- [docs/PROVENANCE_AND_INTELLIGENCE.md](docs/PROVENANCE_AND_INTELLIGENCE.md)
- [docs/LOCAL_INTELLIGENCE.md](docs/LOCAL_INTELLIGENCE.md)
- [docs/SOURCE_CATALOGUE.md](docs/SOURCE_CATALOGUE.md)
- [docs/READINESS_MAP.md](docs/READINESS_MAP.md)
- [docs/NATIVE_ACCESS.md](docs/NATIVE_ACCESS.md)

## Build and verification

Use the repository's documented or CI-compatible Gradle bootstrap. The current checkout may not contain a Gradle wrapper, so do not silently substitute an unrelated build tool. Report the exact command, result, APK path and any unavailable device/emulator evidence in `CONTINUATION.md`.

For implementation work, update the owning subsystem document only when mechanics or boundaries change, update `CONTINUATION.md` with evidence, run focused tests, run the full host suite, build the debug APK, and leave a small reviewable checkpoint.