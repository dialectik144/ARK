# ARK agent instructions

ARK is an offline-first knowledge system. Preserve its evidence, provenance, deterministic-selection, corpus/shell separation, and explicit-confidence boundaries.

## Start here

For development work, read only the smallest relevant set:
1. AGENTS.md.
2. docs/DEVELOPMENT_CONTROL.md for workflow, risk, verification, evaluation, decisions/failures and governance ownership.
3. CONTINUATION.md for the current checkpoint and confidence state.
4. Relevant subsystem documentation and tests. Read ARK_v0.2_Complete_Project_Handover.txt only when current documents do not resolve historical architectural intent.

For long-term product or architecture direction, docs/ARCHITECTURE_NORTH_STAR.md is the durable reference. It guides design decisions but does not override the execution contract here or subsystem boundaries.

docs/PROVENANCE_AND_INTELLIGENCE.md is authoritative for the evidence/intelligence boundary. docs/NATIVE_ACCESS.md is authoritative for the current ZIM decompression path.

## Product intent and context routing

For product intent, complete feature behaviour, cross-feature nuances and reference products, read docs/ARK_CONTEXT_INDEX.md. It routes to docs/ARK_PRODUCT_BIBLE.md, docs/ARK_ROADMAP.md and the existing subsystem documents without requiring an agent to ingest the entire project history.

The product bible describes intended behaviour and does not override production code, tests, CI or device evidence. The context index is a navigation layer, not proof that a capability is implemented.


## Canonical repository context

Do not create a competing product bible, north star, mechanics specification or roadmap. For every
new task, use the following compact routing:

- **Intent:** `docs/ARK_PRODUCT_BIBLE.md` and `docs/ARCHITECTURE_NORTH_STAR.md`.
- **Mechanics:** `docs/ARK_MECHANICS_SPEC.md`.
- **Sequence:** `docs/ARK_ROADMAP.md`.
- **Release gates:** `docs/PHASE_1D_ACCEPTANCE.md`.
- **Subsystem truth:** the documents routed by `docs/ARK_CONTEXT_INDEX.md`.
- **Observed truth:** `CONTINUATION.md`, current code, tests, CI and device evidence.
- **Cross-branch context:** `docs/ARK_UNIVERSAL_CONTEXT.md` and `docs/BRANCH_CONTEXT_POLICY.md`.

If a product mechanic changes, update its owning subsystem document and the mechanics spec only when
the cross-system contract changes; always update `CONTINUATION.md` with what was actually verified.
Do not turn a documentation task into a production-code change, and do not turn a product proposal
into an implementation claim. Unknown, partial, unavailable and unverified are valid states and must
remain visible.

For OpenCode execution, read `docs/OPENCODE_AGENT_PLAYBOOK.md`. It defines the default four-role
sequential pipeline, dynamic model selection, compact handoffs, edit permissions and token-efficient
prompting. Do not hard-code a model brand when the live `/models` list offers a better fit.

## Execution contract

Compile natural-language intent into a bounded task: objective, affected subsystems, relevant invariants, trusted baseline, scope, risk, acceptance criteria, tests, verification depth, audit requirement, and genuinely human-only actions.

Ask only when ambiguity materially changes implementation or requires an irreversible owner decision. Otherwise proceed.

Use delta-first inspection from a trusted baseline. Do not perform repository-wide audits by default.

Risk controls:
- LOW: targeted machine verification; self-check proportional to the change.
- MEDIUM: broader regression verification plus adversarial builder self-verification.
- HIGH: strong adversarial verification. Evidence/provenance, archive parsing, security, knowledge integrity, deterministic selection, model authority, and foundational architecture are HIGH unless a narrower classification is justified. Mark independent audit required when policy or unresolved architectural risk requires it.

Builder self-verification is never independent audit. Never claim physical/device verification without physical evidence.

When a meaningful defect is found: reproduce it, fix the general failure where practical, add regression coverage, and record a reusable failure class in docs/DEVELOPMENT_CONTROL.md when it can recur.

Do not let test fixtures become production corpus dependencies. Production knowledge remains independently installable/removable/replaceable and must not be assumed bundled in the APK.

Derived indexes, embeddings, summaries, graphs, clusters, expansions and caches are not source evidence. Grounded factual claims must remain traceable to an authorised source class.

Classify incidental ideas as NOW / NEXT / LATER / RESEARCH; do not expand scope merely because an idea is attractive.

Before completion, update CONTINUATION.md with evidence-backed state and explicitly distinguish IMPLEMENTED, TESTED, SELF-VERIFIED, INDEPENDENTLY AUDITED and PHYSICALLY DEVICE-VERIFIED where relevant. Commit coherent work and provide an operational handover.

When docs, tests, instructions and implementation conflict, identify the contradiction and resolve authority from project policy plus evidence. Do not silently choose the easiest interpretation.
