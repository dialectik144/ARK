# Fresh-context audit brief — evidence/retrieval/coverage boundary

Audit target: `af124671b9715b0c2cbc6c6d5fa4f0e8bf19cc01..5fad65cb37db74c9e8a881db70be4bc59e644f49`

This brief is a handoff, not an audit result. The builder context that authored the target range must not mark its own work independently audited.

## Scope

Review only the accumulated evidence/retrieval/coverage delta in the target range plus the minimum governing context needed to judge it:

- `AGENTS.md`
- `docs/DEVELOPMENT_CONTROL.md`
- `docs/PROVENANCE_AND_INTELLIGENCE.md`
- `CONTINUATION.md`
- changed production/test files in the target range.

Do not perform a repository-wide redesign.

## Required adversarial checks

1. **Provenance identity** — prove evidence IDs cannot collide across packages/archives in supported construction paths; identify any remaining ambiguous identity or revision semantics.
2. **Bounded conversion** — inspect byte → UTF-8/normalized evidence conversion, truncation behavior and whether markup/binary/non-text payloads can be misrepresented as semantic evidence.
3. **Failure preservation** — verify no-match, unavailable/read failure and partial retrieval remain distinguishable through the production path.
4. **Retrieval vs coverage** — prove COMPLETE retrieval cannot imply SUPPORTED semantic coverage.
5. **Assessment authority** — prove missing, foreign, duplicate, ambiguous or UNKNOWN EvidenceAssessment records cannot promote coverage.
6. **Conflict preservation** — verify contradictory assessed evidence remains inspectable and cannot be silently collapsed.
7. **Grounding boundary** — verify model/unverified/saved-synthesis material cannot become package authority or seed grounded derivations.
8. **Production wiring** — confirm no current production path fabricates EvidenceAssessment or semantic support from keyword/text/model heuristics.
9. **Tests vs implementation** — look specifically for tests that merely restate implementation instead of attacking trust-boundary failure modes.
10. **Documentation truthfulness** — confidence labels must distinguish IMPLEMENTED, TESTED, SELF-VERIFIED, INDEPENDENTLY AUDITED and PHYSICALLY DEVICE-VERIFIED.

## Audit output

For each finding provide:

- severity: CRITICAL / HIGH / MEDIUM / LOW;
- exact file/symbol;
- exploit/failure path;
- violated invariant;
- smallest generalisable correction;
- regression test required.

Then give one disposition:

- PASS — no trust-boundary defect found;
- PASS WITH NONBLOCKING FINDINGS;
- FAIL — remediation required before extending semantic authority.

If the auditor edits code to fix a finding, the edited result becomes SELF-VERIFIED and requires another fresh independent audit before being labelled INDEPENDENTLY AUDITED.

Physical compressed-ZIM device verification is outside this audit and remains a separate gate.
