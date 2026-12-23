# ARK

Offline-first human knowledge preservation, discovery and distribution.

**Status:** v0.1 specification; no working application yet.

Cross-branch product intent and agent guidance live in
[docs/ARK_UNIVERSAL_CONTEXT.md](docs/ARK_UNIVERSAL_CONTEXT.md),
[docs/BRANCH_CONTEXT_POLICY.md](docs/BRANCH_CONTEXT_POLICY.md) and
[docs/OPENCODE_AGENT_PLAYBOOK.md](docs/OPENCODE_AGENT_PLAYBOOK.md). They are durable context, not
proof that this old branch implements the active Android work.
## Mission
Preserve knowledge, democratise access and propagate understanding. Enable people to access and voluntarily redistribute lawful knowledge without internet, accounts or central servers.

## Initial target
Android, with local browser access for other platforms. Reuse existing ZIM archives through libzim/libkiwix where feasible; validate Android storage permissions before selecting integration architecture. Never require duplicate archives.

## Knowledge packs
Wikipedia (illustrated), essential medical references, survival and sustainable living, engineering and mechanics, agriculture and food production, Australian maps, science and education, offline AI. Initial illustrative budget 150 GB including Wikipedia; actual sizes and licences must be verified.

## Components
- Core: application and offline lifecycle.
- Vault: archive registry, reading and search.
- Acquire: consent-based downloads, storage preflight, resume, integrity checks, source and licence manifest.
- Relay: local browser serving, selective sharing, resumable transfer, signed installer distribution and offline verification. No automatic sharing of private data.
- Intelligence: optional local retrieval-grounded AI, citations, dependency mapping and explicit missing or unverified knowledge.

## Distribution
Seed, Survival, Core and Complete tiers. Every recipient may redistribute permitted public content. Prefer local Wi-Fi and removable media; evaluate Wi-Fi Direct. Browser reading must not require app installation. Transfers must be opt-in, bounded and verified. Keep private data outside export manifests. No silent installation or execution.

## Development sequence
1. Validate archive access on Android using a small test ZIM and an existing large archive without duplication.
2. Build acquisition and registry with resumable downloads and verified manifests.
3. Provide offline reading and full-text search.
4. Build local browser sharing and resumable pack transfer; test with two devices and no internet.
5. Add optional local AI and source-grounded retrieval.
6. Add dependency graph, learning pathways and gap detection progressively; avoid mandatory full-corpus embeddings.
7. Test low-power use, storage exhaustion, interrupted transfers, corruption, backups and offline installation.
8. Release only after acceptance tests and licensing review.

## Acceptance principles
Core reading, search and sharing work without AI or WAN. Missing knowledge is disclosed, not invented. Medical and safety-critical guidance prioritises authoritative sources. No credentials, personal documents or user archives committed. No claims of verified functionality until tested. Source-code licence to be selected before public distribution; third-party content retains its own terms.
