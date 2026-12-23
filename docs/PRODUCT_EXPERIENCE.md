# Product-wide experience principles


## Reconciliation addendum — connected field-tool experience

These principles are implemented against the mechanics contract in
[ARK_MECHANICS_SPEC.md](ARK_MECHANICS_SPEC.md), not as an invitation to add disconnected cards.
The primary product reference for information architecture and task flow is **Survival: Offline Field
Guide**. Use **Kiwix** as the reference for offline knowledge-library navigation, **Survival Manual**
for survival-content organisation and **PocketPal AI** for local-model management. Borrow interaction
quality and information hierarchy only; do not copy branding, assets or code.

ARK should feel like one field tool:

`orient → configure region → choose relevant sources → verify/install → read/search → ask with bounded evidence → save a confirmed action`

That means:

- Field Desk is an orientation and next-action surface, not a grid of generic cards.
- Library and Reader answer “what is actually installed and what can I read now?”
- Search answers “what evidence is available locally?”
- Ask ARK answers “what can the selected evidence support, and what remains uncertain?”
- Preparedness answers “what did I confirm for my household, and what should I do next?”
- Offline setup answers “which model and source capabilities are genuinely available on this device?”

Avoid primitive grey-box stacks, inactive primary controls and decorative status. Use compact, state-bearing
surfaces with one clear action, meaningful empty/loading/error/unavailable states and progressive
disclosure for technical details. A reference product is a quality bar, not evidence that ARK has
implemented the same capability.


Founder directive: intelligent defaults, seamless extensibility, progressive disclosure, minimal clutter. Apply across all ARK components, not just calculators.

Use ordinary task-oriented language rather than internal architecture terms. Preserve precise technical details in accessible details, source, troubleshooting and advanced views. Never hide safety warnings, material assumptions, costs, permissions, limitations or trust status behind optional disclosure.

Show the primary task and essential information first. Reveal relevant options contextually. Keep secondary actions within easy reach through clearly labelled expandable sections or menus; avoid unnecessary navigation depth, duplicate controls, mandatory onboarding and decorative dashboards. Maintain accessibility, readable text, meaningful screen-reader labels, keyboard navigation and generous touch targets.

Prepopulate relevant fields without inventing user values. Unknown remains unknown. User-added fields appear in the same list as predefined fields, with a labelled plus icon beside the list heading, not a separate Custom parameters section. Apply the same pattern to inventories, checklists, context, collections and other extensible lists where appropriate. Distinguish computationally supported inputs from informational inputs when it matters to the result.

Use task labels such as Download, Add to library, Check file, Your situation, Search, Sources, Required files, Share nearby. Technical terms may be used where the audience or task requires them. Avoid euphemisms that obscure risks.

Acceptance: a first-time user can complete core tasks without understanding the architecture; an experienced user can inspect sources, assumptions, settings and diagnostics without switching to a separate product. Emergency remains immediately accessible. No critical safety or privacy information is concealed. Evaluate with real users and accessibility tests before release.

This is a design requirement, not a claim of implemented or verified UI.
