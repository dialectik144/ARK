# Resource inventory

Local persistent household supplies stored in the existing `resources/items` JSON preference, preserving legacy name/quantity/unit records. Items support a searchable list, common supply picker (searchable built-in examples with preset unit), custom add/edit form, optional expiry date (`YYYY-MM-DD` validated), optional location (80-character bound), deterministic category inference from name/unit and a bounded 500-item list. Quantities can be adjusted by +/-1 without negative results.

Coverage summaries are deterministic planning estimates grouped by category for a locally configured household size (default 4, editable 1-12). Water duration assumes 4 litres per person per day and is explicitly labelled a planning estimate, not a safe ration. Unknown-unit water items are reported without inventing a volume. No network or personal details are required and supplies remain on the device.

Inventory records are user-entered, not physical verification. No reviewed emergency guidance or medically validated ration is claimed. CI/device verification of this slice is pending.
