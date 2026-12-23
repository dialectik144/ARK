# Provenance and deterministic intelligence boundary


## Mechanics ownership — reconciled 2026-12-24

This document owns ARK's evidence, provenance, RULESET and intelligence-authority boundary.
[ARK_MECHANICS_SPEC.md](ARK_MECHANICS_SPEC.md) owns the cross-system orchestration and state
transitions; [CONTINUATION.md](../CONTINUATION.md) owns observed implementation evidence. The
current Phase 1D code must be described at its real capability level: exact retrieval and candidate
indexing are not the same as semantic retrieval, and a model draft is not a checked answer.


This document reconciles the current ARK implementation with the Charter's existing requirements for provenance, optional AI, disagreement visibility and graceful degradation. It is an architectural invariant, not a claim that later retrieval or model-runtime phases are implemented.

## Four planes

1. **Knowledge plane** — installed human-readable source material plus package/document metadata and provenance.
2. **Deterministic plane** — parameters, retrieval, filtering, prerequisites, coverage, conflicts, compatibility, ranking and derivations.
3. **Intelligence plane** — optional models operating only on evidence supplied by the deterministic plane.
4. **Presentation plane** — original documents, deterministic results, provenance panels and clearly labelled optional synthesis.

Removing every model must leave package management, retrieval, parameters, filtering/ranking, prerequisites, provenance, conflict display, deterministic recommendations and original source access useful.

## Claim provenance

Every factual claim rendered by ARK must carry one explicit origin:

- PACKAGE
- USER
- DEVICE
- SYSTEM_DERIVED
- MODEL_UNVERIFIED
- USER_SAVED_SYNTHESIS

PACKAGE claims require a source reference. The target granularity is package ID → document/article ID → revision → span ID where the source format supports stable spans.

SYSTEM_DERIVED claims require a versioned rule identifier and traceable input claim IDs. The validator rejects duplicate claim IDs and collisions with external parameter IDs; only unique, nonblank external parameter IDs supplied by the trusted deterministic caller may seed derivations. Saving model material does not make it grounded. USER and DEVICE origins and parameter IDs must be supplied by trusted application code, not accepted as model assertions; validation of references alone does not prove semantic entailment or rule execution.

MODEL_UNVERIFIED is never displayed as installed or grounded knowledge. Generated material does not become authoritative corpus material. A later explicit save action may preserve it as USER_SAVED_SYNTHESIS, retaining its provenance.

The current code introduces these claim/source types and a deterministic grounding validator. No model runtime is connected yet.

## Deterministic evidence bundle

Future retrieval must produce a bounded EvidenceBundle before optional synthesis. It carries classified intent, explicit parameter claim IDs, selected evidence and source references, prerequisites, coverage, conflicts and uncertainty flags. Selection reasons and relevance scores belong to evidence items.

Coverage states are SUPPORTED, PARTIAL, CONFLICTED, MISSING and NOT_APPLICABLE.

Retrieval completeness is a separate deterministic property from semantic coverage. Current exact retrieval may report COMPLETE, PARTIAL, EMPTY or UNAVAILABLE based on whether registered archives were successfully searched/read. COMPLETE means the bounded exact-retrieval operation completed without archive failures; it does not mean the evidence answers the user's question. Exact retrieval keeps EvidenceBundle.coverage at NOT_APPLICABLE. A deterministic semantic coverage evaluator exists, but semantic promotion is currently fail-closed: ordinary caller-constructed EvidenceAssessment objects cannot establish SUPPORTS, CONFLICTS or IRRELEVANT authority. No authoritative semantic-assessment producer is currently enabled. A structurally valid manifest plus a caller-supplied AVAILABLE state does not prove that semantic rules came from the integrity-checked RULESET payload, and a detached EvidenceAssessment does not prove that any trusted rule produced it. An exact-byte RULESET integrity verifier validates a structurally valid RULESET manifest, declared byte length and SHA-256 before producing an immutable package/version/digest-bound integrity fact. Verified bytes can now be passed through a strict version-1 RULESET parser/registration boundary: strict UTF-8, exact schema fields, duplicate-key/rule rejection, deterministic SourceRef/support parsing, and full-input consumption are required before an integrity-registered ruleset is produced. Verified and registered representations have private constructors so ordinary callers cannot manufacture them as data objects. This registration is deliberately not semantic authority. RULESET lifecycle traversal is now instance-bound: an integrity-registered RULESET creates the INTEGRITY_CHECKED capability for that exact package/version/digest; an accepted deterministic trust assessment advances that same capability to TRUST_ASSESSED; only that capability can advance to REGISTERED. The trust assessment input remains caller-supplied policy evidence rather than a separately proven publisher/signature trust engine, so lifecycle registration still does not grant semantic authority. DeterministicAssessmentProducer remains disabled and semantic coverage remains NOT_APPLICABLE whenever evidence is present until a separately audited authority bridge consumes sufficiently trusted lifecycle-registered rules.

The model must not independently retrieve after receiving the bundle. Model-produced PACKAGE claims are accepted as grounded only when every cited SourceRef exists in the supplied bundle. Invented references are rejected. MODEL_UNVERIFIED output follows a separate visibly uncertain presentation path or is omitted.

Prompt wording is not the security boundary; deterministic validation is.

Original source material remains accessible without AI processing. Synthesis is an optional view over evidence, never a replacement for it.

## Conflicts

Deterministic retrieval must preserve relevant disagreement between installed sources. It must not collapse conflicting positions into one answer. CONFLICTED coverage keeps both positions and their provenance inspectable. A model may explain a supplied conflict but cannot create an authoritative resolution.

Conflict detection and cross-package retrieval remain partial/future in the current Phase 1D implementation; the mechanics specification defines the target contract. Do not describe this as a Phase 1B-only status.

## Parameters

Packages declare sensitivities using canonical parameter IDs where available. ARK aggregates declarations from installed packages; only relevant declared parameters surface. Namespaced extensions are allowed for concepts outside the canonical registry.

Missing user values mean unconstrained. Values are never inferred from behaviour. Prompts for missing values must be based on deterministic utility, not tracking. Explicit user values remain editable.

The current SituationFields prototype is a UI/data-model experiment, not the future authoritative universal questionnaire. Package-declared sensitivity aggregation and the canonical parameter registry belong to the contextual retrieval phase and remain specification-level.

## Package semantics

The existing PackageLifecycle remains the single lifecycle. PackageManifest now has a payload type so knowledge, model, index, language and ruleset payloads can share discovery → acquisition → integrity → trust → registration → availability semantics.

MODEL currently permits GGUF as a declarative payload. RUNTIME and TOOL payload types are reserved but deliberately accept no executable format yet: the Charter forbids arbitrary executable package capability. A reviewed future runtime mechanism must extend the base package contract safely rather than bypass it.

## Model eligibility and ranking

Eligibility is deterministic and separate from ranking. Current eligibility checks use currently available RAM, free storage plus working margin, Android API and ABI. Unknown required facts fail openly instead of being treated as compatible.

Ranking occurs only after an explicit user preference: quality, speed, efficiency, storage footprint or context capacity. The same inputs and rules produce the same result. Charging state is not compatibility. Recommendation never initiates acquisition.

Current model tiers are planning placeholders, not benchmarked model packages. Real model metadata, runtime requirements, measured benchmarks and thermal constraints must be introduced only with actual candidate packages and evidence.

## Trust boundary

A model has no authority to mutate installed source contents, authoritative provenance, user parameters, deterministic rules, compatibility facts, package integrity state or source-selection records. Future model-enabled actions require explicit permission plus deterministic validation.

Architectural test: a hallucinating, incompetent or adversarial model must be unable to corrupt what ARK knows.


### Minimum RULESET trust policy

A lifecycle-registered RULESET may now be evaluated by a deterministic minimum trust policy. The resulting private-construction capability is bound to the exact lifecycle predecessor and exact package ID/version/payload digest. The only claim currently justified is **integrity-bound identity**. ARK does not currently possess a RULESET publisher-signature/authorship proof, so the capability explicitly does not establish publisher authenticity and is not eligible for semantic authority. Caller-supplied acceptance flags, policy identifiers, trust levels, local-import claims, or publisher claims are not inputs to this policy evaluator. The semantic assessment producer and coverage evaluator remain fail-closed.
