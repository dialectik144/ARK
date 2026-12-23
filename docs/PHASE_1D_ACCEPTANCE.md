# Phase 1D acceptance contract

Status: release gate, not a claim that the gate has passed.

The latest documented production-code baseline during the current mechanics reconciliation is
`3f1ec917d8c1c2aa97cc4e35b9a2a00c6a5f743e`. The branch may contain later documentation-only
commits. Always verify the live branch and exact CI SHA before treating any result as current.

## Current gate position

The repository has a documented host-test/APK checkpoint, but that is not acceptance evidence by
itself. The latest continuation record reports 495 host tests with one pre-existing skip and a
successful debug build; exact-SHA Android smoke, stable-signature update testing, offline-model
acquisition, and Motorola Edge 60 Fusion acceptance remain separate gates. Documentation changes
cannot satisfy any of those gates. Keep this status visible until the named evidence exists.


## Evidence labels

- IMPLEMENTED: source code or configuration exists.
- TESTED: named automated test passed.
- SELF-VERIFIED: builder deliberately checked likely failure modes.
- INDEPENDENTLY AUDITED: fresh review context examined the result.
- PHYSICALLY DEVICE-VERIFIED: behaviour was exercised on the Motorola Edge 60 Fusion.

CI or a screenshot never substitutes for a physical-device gate.

## Gate A — UI and smoke

The exact-SHA Android smoke suite must pass:

- consumer flow;
- model lifecycle;
- state restoration;
- knowledge catalogue;
- model catalogue;
- Reader/source navigation;
- download interruption/recovery;
- grounded Ask ARK draft flow where configured.

The smoke harness must use stable semantic selectors and deterministic waits. It must not pass by removing meaningful assertions.

## Gate B — APK updates

Verify:

- package/application identity is unchanged;
- current versionCode is higher than the installed prior stable release;
- APK is signed with the same stable certificate as the prior stable release;
- release source and asset naming are valid;
- updater rejects incompatible signer/version/source states clearly;
- Android package installer completes the user-approved update;
- existing ARK data remains present after update;
- the test uses two stable-signed releases, not an unrecoverable hosted debug keystore.

A legacy debug-signed install may require a one-time migration. That limitation must be stated, not hidden.

## Gate C — offline model acquisition

Verify:

- approved direct source resolution;
- expected size and SHA-256;
- visible progress;
- persisted DownloadManager task state;
- process death/interruption recovery;
- accurate failure state;
- atomic staging and publication;
- runtime compatibility and initialisation;
- model recognition after restart;
- removal and repair of damaged state;
- no false “ready” or “installed” state.

## Gate D — model authority

Verify:

- explicit user selection;
- persistence after restart;
- active model identity is unambiguous;
- Ask ARK uses the selected verified model;
- missing/damaged selected model cannot silently fall back;
- catalogue state and active model state remain consistent.

## Gate E — trust and regression

Verify that the change preserves:

- Reader identity, continuity and original-source behaviour;
- Library registration and search;
- package verification;
- provenance and evidence boundaries;
- RULESET approval/authority;
- unverified draft versus checked-answer distinction;
- offline behaviour;
- installed user state.

Do not enable checked answers without genuine edition-matched checking material.

## Gate F — release and exact SHA

Before publication:

1. Run focused tests.
2. Run the broader relevant test/build suite.
3. Run Android smoke.
4. Record the exact commit SHA.
5. Verify the workflow tested that exact SHA.
6. Confirm release APK signature/version/asset metadata.
7. Publish only the current tested release.

## Gate G — Motorola Edge 60 Fusion

The owner must physically test:

- fresh stable installation;
- stable-to-stable APK update;
- data preservation;
- pack acquisition and restart recovery;
- model acquisition/progress/verification;
- model selection and Ask ARK use;
- offline restart;
- Reader and search;
- damaged-model repair/removal;
- low-storage and interruption behaviour;
- visible error and trust states.

## Required handover

A completion report must list:

- repository, branch and exact SHA;
- changed files;
- tests and exact results;
- workflow URL and conclusion;
- release tag and APK;
- signer/version evidence;
- physical tests completed;
- remaining blockers.

Phase 1D is not GREEN while any release-critical gate is only assumed.
