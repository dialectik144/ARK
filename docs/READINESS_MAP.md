# Readiness Map and knowledge bundles


## Cross-system ownership and next integration

This document owns the current readiness/situation mapping. The full mechanics of how a retrieved
source becomes a user-confirmed action are owned by
[ARK_MECHANICS_SPEC.md](ARK_MECHANICS_SPEC.md); the next implementation order is owned by
[ARK_ROADMAP.md](ARK_ROADMAP.md).

The intended handoff is explicit:

`user/region context → ranked need → relevant source → verified installed evidence → retrieved guidance → user-confirmed task → saved household action → updated supplies/coverage → next recommendation`

A plan being saved does not mean its supplies are covered. A source being catalogued does not mean it
is installed. A model draft does not mutate readiness state. The readiness engine may derive coverage
from stored user inputs and installed source metadata, but any household fact or completed task must
remain user-authored or user-confirmed. The current Phase 1D baseline contains the plan/situation
foundations; the grounded evidence-to-action linkage remains the next post-gate vertical slice.


ARK's intelligence spine is deterministic and inspectable. A starting situation selects a ranked set of fundamental needs. Those needs map to declared knowledge packages, each with its source, size where known, availability and plain-language reason for recommendation.

The initial catalogue has one actionable source: Kiwix's Wikipedia library. Its reported size is a planning estimate for a large English Wikipedia archive, not a promise that every Kiwix file is that size. ARK must show the chosen file's actual size, source, licence and storage use before any transfer.

Other packages are deliberately marked planned rather than fabricated downloads. The current app can build and save a preparation plan only. Package acquisition, licence/attribution handling, resumable download and integrity enforcement must be implemented before “Prepare this device” can execute downloads.

The engine runs locally, takes no location automatically and does not infer personal conditions. Future user-provided parameters can change ranking, but every recommendation must retain an inspectable reason.

## Household emergency plan (Phase 1D alpha)

ARK now provides an offline household emergency plan editor under Preparedness, Emergency and Home. The user records a meeting place, out-of-area contact, local emergency contact, medical or access needs and optional evacuation notes. These fields are user-entered continuity state stored only on this device in additive `readiness` preference keys using a synchronous commit so they survive restart. ARK never fills in contacts or a meeting place, never claims the plan is ready while core fields are blank, and never includes the plan in downloads or shared packages. Purity and honest-status rules are covered by `EmergencyPlanTest`. The Emergency page also shows a read-only card of the saved details (populated fields only, with an explicit no-details message when empty) alongside the existing Open emergency plan action; editing remains in the plan editor.

The Preparedness Safety domain also reflects the saved plan's real core-field status and links directly to create, continue or open it. Supplies and installed knowledge remain separate signals and cannot make an emergency plan appear ready; optional evacuation notes do not count toward the four core fields.

## User-authored situation report

Preparedness and Emergency expose a separate offline situation report. The user enters a situation label, what they observed or were told, what is uncertain, and chooses a configured region; ARK records the device time. Text and region are committed locally and survive restart. Reports are labelled as user-recorded and not independently verified; after one hour the UI asks the user to re-check conditions. The time cue is not proof that anything remains current. Reports do not change readiness calculations, source authority, or Ask ARK context, and do not replace the household plan.

## User and region profile

Preparedness shows a visible summary of a separate user-owned profile and links to its editor. The user chooses a region from the existing catalogue regions (no GPS, no detected location) and may add optional household and environment context as their own text. Saving uses one synchronous commit in the existing catalogue preferences: the profile region is the same `region` preference that drives the emergency number and regional source ordering (exact region first; applicable parent/child and Global sources in the next band, then other regions; topic/name tie-break), so those behaviours update together and a region saved before profiles existed is preserved. Blank context stays blank and is shown as not recorded; nothing is inferred. The profile is labelled as recorded by the user, is not evidence and is not proof of readiness, and does not change the emergency plan, a situation report, recommendation authority, or Ask ARK context.

## User-confirmed preparedness actions

Ask ARK retrieved excerpt cards now provide a `Save action` control that opens an explicit confirmation bottom sheet (`Confirm preparedness action`) carrying the read-only exact `SourceRef` identity (`packageId`, `revision`, `documentId`, optional `spanId`, plus display `articleTitle`). Nothing is saved until the user reviews/edits the action title, optional notes and preparedness domain and explicitly taps `Confirm and save action`. Local AI drafts never create, edit or complete actions automatically.

Confirmed actions are stored only on this device in `readiness` preferences under the additive `confirmed_actions_v1` key using synchronous `commit()` (`PreparednessAction.kt`). Preparedness renders a `Confirmed actions` card listing open (`Confirmed · open`) and user-completed (`Completed · user-confirmed`) actions with explicit `Mark completed`, `Reopen action`, `Remove action` and `Add confirmed action` controls, and reflects per-domain open/completed counts in `Readiness domains` without implying that supplies are stocked or an emergency plan is ready. When an action carries a source binding, Preparedness offers `Read source` only if the exact matching package ID and content SHA-256 edition is currently installed and ready; otherwise it states honestly that the original source edition is not currently installed rather than rebinding to a different archive.
