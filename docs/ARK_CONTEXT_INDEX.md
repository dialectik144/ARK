# ARK context index

Status: durable navigation layer for ARK product and engineering context.
Last curated: 2026-12-23.
Repository: dialectik144/ARK.
Target branch: dev/phase1d.

## Purpose

This file is the first routing point for AI agents and contributors. It connects ARK's product intent, architecture, subsystem contracts, roadmap and current evidence without requiring the entire chat history or every document to be loaded for every task.

It is a navigation layer, not proof of implementation. The production source, executable tests, exact-SHA CI and physical-device evidence outrank this file and all other descriptive documents.

## Required startup sequence

1. Verify the live remote repository, target branch, current HEAD and working tree.
2. Read AGENTS.md.
3. Read this index.
4. Read docs/DEVELOPMENT_CONTROL.md and the relevant current section of CONTINUATION.md.
5. Use the routing table below to load only the documents relevant to the task.
6. Inspect the actual production implementation and tests before changing code.
7. Classify the result as IMPLEMENTED, TESTED, SELF-VERIFIED, INDEPENDENTLY AUDITED or PHYSICALLY DEVICE-VERIFIED. Do not silently promote one level to another.

## Authority order

When information conflicts, use this order:

1. Current production code and persisted data contracts.
2. Executable tests and exact-SHA CI results.
3. Physical evidence from the Motorola Edge 60 Fusion where required.
4. Subsystem documentation.
5. AGENTS.md and development-control policy.
6. ARK_PRODUCT_BIBLE.md and ARK_ROADMAP.md.
7. Historical handovers, old commits, screenshots and chat messages.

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
| Android sharing/storage | APP_HANDOFF.md, NATIVE_ACCESS.md | SAF, Android intents and storage code |
| Build, release, signing, migration or acceptance | PHASE_1D_ACCEPTANCE.md, DEVELOPMENT_CONTROL.md | build workflow, Gradle, update code, artifacts and device evidence |
| Historical intent only | ARK_v0.2_Complete_Project_Handover.txt | current code and current docs |

## Current snapshot

The following is a snapshot, not live proof. Re-verify it before relying on it:

- The active work is Phase 1D on dev/phase1d.
- The last verified baseline before the functional-alpha slice was HEAD d0dcf0fe0035c4aca7f86436566899eb5b582ceb (see CONTINUATION.md for the latest slice evidence).
- The latest known workflow at curation was run 51333731981, whose build and android-update-smoke jobs passed but whose Android smoke job failed on a smoke scroll-harness timeout; the harness fix and product slice are recorded in CONTINUATION.md.
- The latest known published release was ark-apk-12 (build 12); the working tree is build 14 and publication awaits exact-SHA CI.
- Physical Motorola Edge 60 Fusion acceptance was not complete.
- Checked answers remain bounded by the genuine edition-matched RULESET requirement.

## Context rules

- Do not paste API keys, tokens, keystores, passwords or private credentials into this repository.
- Do not turn this file into a transcript. Put durable product intent in ARK_PRODUCT_BIBLE.md, current status in CONTINUATION.md and technical truth in subsystem documents.
- When a feature changes, update the owning subsystem document and the relevant status/acceptance record.
- Prefer a short prompt that points to this index over repeating the whole project history.
