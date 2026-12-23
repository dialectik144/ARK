# Optional local intelligence


## Mechanics ownership — reconciled 2026-12-24

The complete Ask ARK pipeline and model lifecycle are specified in
[ARK_MECHANICS_SPEC.md](ARK_MECHANICS_SPEC.md). This document owns the local-intelligence boundary:
models are optional synthesis tools, never source authority. In the current alpha, title/path
retrieval and body-index candidates are useful discovery aids but are not semantic retrieval and do
not by themselves justify a grounded or checked answer. A model being installed or passing a local
integrity check also does not prove physical-device acceptance, medical correctness or source
authority. Keep those distinctions visible in UI, tests and continuation evidence.


ARK's deterministic core remains primary and useful without a model. A future local assistant is an opt-in synthesis layer, not a knowledge authority.

## Device fit

Model eligibility and model ranking are separate. Eligibility uses device facts relevant to runtime compatibility: currently available RAM, free storage including a working margin, Android API level and ABI. Unknown required facts fail openly. Charging state does not change compatibility; it may later affect when an approved acquisition runs.

If more than one tier is eligible, ARK does not recommend one until the user explicitly selects what matters most: quality, speed, battery efficiency, storage footprint or context capacity. Recommendation never starts a download.

The current model planner compatibility tiers remain a low-level planning utility; the consumer model screen ranks real publisher entries resolved at request time using actual file sizes for storage eligibility and user-priority ordering. No measured benchmark is claimed.

## Grounding boundary

The assistant must receive a bounded deterministic EvidenceBundle rather than unrestricted library access. Package evidence carries package/document/revision/span provenance where available. Model output is validated against that bundle before it may be rendered as grounded synthesis.

Unverified local drafts are separate: with an installed model and library reading enabled, Ask ARK retrieves a small deterministic set of title/path-matching excerpts, plus bounded article-text-index candidates when an index exists for the exact bound archive (postings only suggest documents; every excerpt is read from the bound article and carries that read's `SourceRef`), and sends a bounded prompt to the local LiteRT-LM runtime. The prompt uses policy `ARK_REASONING_POLICY_V1`: it labels excerpts `[S1]..[Sn]`, removes the legacy allowance to treat general model knowledge as background evidence, passes deterministic `QUERY_INTERPRETATION` and body-index `EVIDENCE_LIMITATIONS`, and instructs the model to cite only supplied `[S1]..[Sn]` IDs. Inline bracketed references in the returned draft are checked by `DraftCitationValidator`: out-of-range source IDs (such as `[S0]` or `[S9]`) and checked-answer IDs (`[E1]`) are flagged explicitly rather than mapped or silently accepted. The returned prose is always labelled "AI draft · unverified", never presented as checked or source-verified, and shown alongside the exact excerpts ARK retrieved. If deterministic retrieval returns no excerpts, Ask ARK does not open or run the local model and generates no draft; it distinguishes a clean no-match, a missing/not-built optional body index, incomplete index retrieval, and actual pack/article read problems. A missing index is not reported as an unreadable pack, and title/path retrieval remains available. Plain next actions help broaden the question and inspect or add offline knowledge. Model text creates no source claims, citations or library entries. Checked answers continue to require the validated semantic-authority path and approved checking files for the exact pack edition.

Deterministic query interpretation (`QueryInterpreter` in `QueryInterpretation.kt`) classifies intent, preparedness domain, urgency, risk level, missing context, and uncertainty without hardcoded scenario answer handlers. High-risk queries (acute medical/life-safety/hazard terms or text-only plant/mushroom/animal/chemical identification requests) surface a region-aware emergency safety notice (`emergencyNumberLabel(region)`) on both draft and no-evidence results and prepend urgent escalation to no-evidence next actions. Classification is keyword triage only, not clinical or specialist assessment.

Information originating from model weights is MODEL_UNVERIFIED and cannot masquerade as installed knowledge. Original source material remains accessible without AI. Generated material does not enter the authoritative corpus; a future explicit save operation must preserve it separately as USER_SAVED_SYNTHESIS.

## User-controlled assistant access

The current Assistant area exposes independent choices for selected situation, knowledge references and resource inventory. Resource inventory is off by default. These controls limit what may later enter deterministic evidence construction; they do not grant a model independent retrieval authority.

No current screen transmits personal information. The setup screen resolves publisher model metadata and can represent an installed model from verified local metadata, but runtime readiness is established only by integrity verification and local runtime initialization before use.
