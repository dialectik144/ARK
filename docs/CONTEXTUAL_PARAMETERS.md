# Context-adaptive calculator parameters

Founder requirement: each context supplies relevant predefined parameters and allows user-defined additions.

Use stable typed parameter identifiers, units, applicability rules, provenance, optional ranges, unknown values and explicit overrides. Shared household and environmental context may prefill fields with consent. Distinguish observed, user-entered, estimated and sourced values. Never silently treat unknown as zero.

Initial contexts: water (temperature, humidity, activity, household composition, replenishment); food (dietary needs, activity, storage, spoilage, cooking equipment); energy (capacity, load, efficiency, generation); agriculture (soil, rainfall, season, area, crop); shelter (weather, insulation, occupancy); fuel (equipment, consumption, duration, reserve).

Custom parameters are typed user data, not executable expressions. Show whether each parameter affects a validated calculation or is informational only. No automatic safety-critical adjustments without a sourced and reviewed calculation model. Expose assumptions, units, missing inputs and uncertainty. Support simple and advanced disclosure, offline persistence and context-specific overrides. No mandatory location or personal profile.

Acceptance: selecting a scenario reveals relevant defaults; users can add/remove custom fields, override inherited values and leave fields unknown; shared context can be reused; unsupported custom parameters never silently alter outputs. This document specifies future behavior, not implemented functionality.
