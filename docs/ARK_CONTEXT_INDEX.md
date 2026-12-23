# ARK context index

Status: durable navigation layer for ARK product and engineering context.
Last curated: 2026-12-24.
Repository: dialectik144/ARK.
Target branch: dev/phase1d.

## Purpose

This file is the first routing point for AI agents and contributors. It connects ARK's product intent, architecture, subsystem contracts, roadmap and current evidence without requiring the entire chat history or every document to be loaded for every task.

It is a navigation layer, not proof of implementation. The production source, executable tests, exact-SHA CI and physical-device evidence outrank this file and all other descriptive documents.

## Canonical mechanics reference

docs/ARK_MECHANICS_SPEC.md is the canonical cross-system translation of ARK's product mechanics. It separates current production behaviour from target contracts and resolves conflicts between the north-star product intent, Phase 1D release gates and future feature proposals. It must not be read as proof that target mechanics are implemented.

## Required startup sequence

1. Verify the live remote repository, target branch, current HEAD and working tree.
2. Read README.md, AGENTS.md, docs/ARK_UNIVERSAL_CONTEXT.md and this index.
3. Read docs/BRANCH_CONTEXT_POLICY.md, then the current top checkpoint in CONTINUATION.md and docs/DEVELOPMENT_CONTROL.md.
4. Read docs/ARK_MECHANICS_SPEC.md, docs/ARK_ROADMAP.md and docs/PHASE_1D_ACCEPTANCE.md when the task changes product mechanics or phase scope.
5. If using OpenCode, read docs/OPENCODE_AGENT_PLAYBOOK.md before launching subagents.
6. Use the routing table below to load only the documents relevant to the task.
7. Inspect the actual production implementation and tests before changing code.
8. Classify the result as IMPLEMENTED, TESTED, SELF-VERIFIED, INDEPENDENTLY AUDITED or PHYSICALLY DEVICE-VERIFIED. Do not silently promote one level to another.

## Authority order

When information conflicts, use this order:

1. Current production code and persisted data contracts.
2. Executable tests and exact-SHA CI results.
3. Physical evidence from the Motorola Edge 60 Fusion where required.
4. Subsystem documentation.
5. AGENTS.md and development-control policy.
6. ARK_MECHANICS_SPEC.md and PHASE_1D_ACCEPTANCE.md for cross-system contracts and release gates.
7. ARK_PRODUCT_BIBLE.md, ARCHITECTURE_NORTH_STAR.md and ARK_ROADMAP.md for intent and proposed sequence.
8. Historical handovers, old commits, screenshots and chat messages.

A product requirement remains a requirement even when it is not implemented. A documented capability is not a verified capability.

## Routing table

| Task | Read first | Then inspect |
|---|---|---|
| Product intent, whole feature model or reference products | ARK_PRODUCT_BIBLE.md | ARCHITECTURE_NORTH_STAR.md, PRODUCT_EXPERIENCE.md, relevant subsystem docs |
| Current user-facing mechanics and implementation gaps | ARK_MECHANICS_SPEC.md | CONTINUATION.md and the cited production code/tests |
| Current phase, priority or next implementation | ARK_ROADMAP.md, PHASE_1D_ACCEPTANCE.md | CONTINUATION.md, latest workflow and changed files |
| Evidence, citations, checked answers or RULESET | PROVENANCE_AND_INTELLIGENCE.md | ruleset implementation, tests and current package state |
| ZIM, Reader, archive access or compressed data | NATIVE_ACCESS.md, READER_FOUNDATION.md | archive implementation and tests |
| Kiwix/source acquisition | KIWIX_ACQUISITION.md, SOURCE_CATALOGUE.md, DOWNLOAD_VERIFICATION.md | acquisition and verification code |
| Offline AI/model lifecycle | LOCAL_INTELLIGENCE.md | ModelCatalog, ModelDownloadQueue, ModelStore, Ask ARK and tests |
| Preparedness, supplies or resource calculations | READINESS_MAP.md, PREPAREDNESS_CHECKLIST.md, RESOURCE_INVENTORY.md, RESOURCE_CALCULATOR.md | production readiness/supply code and tests |
| UI/UX/navigation | PRODUCT_EXPERIENCE.md, ARCHITECTURE_NORTH_STAR.md | MainActivity, ArkUi, presentation code and smoke tests |
| OpenCode orchestration and model routing | OPENCODE_AGENT_PLAYBOOK.md | live `/models` list, agent reports and the selected slice brief |
| Cross-branch context and phase inheritance | ARK_UNIVERSAL_CONTEXT.md, BRANCH_CONTEXT_POLICY.md | current branch, parent branch and phase-local evidence |
| Android sharing/storage | APP_HANDOFF.md, NATIVE_ACCESS.md | SAF, Android intents and storage code |
| Build, release, signing, migration or acceptance | PHASE_1D_ACCEPTANCE.md, DEVELOPMENT_CONTROL.md | build workflow, Gradle, update code, artifacts and device evidence |
| Historical intent only | ARK_v0.2_Complete_Project_Handover.txt | current code and current docs |

## Current snapshot

The following is a snapshot, not live proof. Re-verify it before relying on it:

- The active work is Phase 1D on dev/phase1d.
- The last production-code baseline is 3f1ec917b9af97dbd093ad6da5e064efdc04cfaf, whose latest production change adds an explicit Library body-index build action. The current branch HEAD may be newer because of documentation-only reconciliation commits; verify it before implementation.
- The current mechanics reference was reconciled at this baseline and distinguishes implemented, bounded, partial and proposed mechanics.
- CONTINUATION.md records the latest host verification as 495 tests, zero failures, zero errors and one pre-existing skip, plus a debug APK. This remains host evidence only.
- The derived body-term index is a bounded candidate mechanism: it contains no authoritative body text or citations, and Ask ARK must re-read candidate articles from the bound archive.
- Ask ARK local output remains an explicitly unverified draft unless the genuine edition-matched RULESET authority path is satisfied.
- Phase 1D is not green until its exact-SHA smoke, signed update, offline model, regression and Motorola acceptance gates are satisfied or explicitly handed over.
- Physical Motorola Edge 60 Fusion acceptance remains incomplete unless current evidence says otherwise.
- The next product expansion after Phase 1D is the grounded knowledge-to-action loop, followed by regional relevance, acquisition recovery, index/retrieval quality, model lifecycle, preparedness linkage and portability.

## Context rules

- Do not paste API keys, tokens, keystores, passwords or private credentials into this repository.
- Do not turn this file into a transcript. Put durable product intent in ARK_PRODUCT_BIBLE.md, current status in CONTINUATION.md and technical truth in subsystem documents.
- When a feature changes, update the owning subsystem document and the relevant status/acceptance record.
- Prefer a short prompt that points to this index over repeating the whole project history.
