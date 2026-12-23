# Knowledge source directory


## Relevance policy — reconciled 2026-12-24

The catalogue exists to configure an offline continuity library, not to mirror every useful public
feed. The default survival corpus should prioritise:

- foundational reference: Wikipedia or another broad, lawfully distributable offline corpus;
- survival fundamentals: water, food production/preservation, shelter, fire, sanitation and tools;
- first aid and medical reference, with clear jurisdiction and emergency limitations;
- repair, engineering, energy, navigation, communications and disaster response;
- plants, animals and environmental hazards;
- regional hazards, emergency procedures, infrastructure and local conditions where authoritative
  offline material exists.

Food recalls and similar time-sensitive services may remain optional online resources, but they are
not core default recommendations for an offline encyclopedic survival collection. New catalogue
entries must declare one of `CORE`, `REGIONAL`, `SPECIALIST`, `OPTIONAL`, `ONLINE_ONLY` or
`OFFLINE_CAPABLE` roles, plus topic, region, language, source, licence status, size/checksum
availability and setup purpose. Unknown metadata stays unknown.

A catalogue card may help the user discover a source. It must not imply that the source is installed,
verified, searchable or usable by Ask ARK. Only a real acquisition → integrity verification →
installation → indexing path may promote a source into the offline knowledge plane. Ask ARK must
retrieve only from that installed set and must show when no relevant installed evidence exists.


The static "More knowledge sources" text dialog has been replaced by a searchable directory under More, Acquire and preparedness categories. Sources are filtered by free-text terms and topic, and ordered with the user's locally persisted region first while global and other-region collections remain visible.

Each entry states its topic, region, access path and format note. In-app entries (Kiwix ZIM downloads) lead to the existing acquisition screen. Online entries open the official HTTPS collection in a browser and require network access. Manual entries (Project Gutenberg) state that licensing and availability vary and that import is not automatically performed. Nothing in the directory is bundled knowledge, an installed pack or a reviewed emergency corpus.

The Acquire screen ("Build your offline library") presents the same catalogue as a guided setup in three steps, with the existing catalogue region ordering preserved inside each step and no source hidden: Step 1 is the foundational offline path (Kiwix collections and ZIM import — the only routes that can register knowledge in the library); Step 2 lists sources relevant to the region configured in the user profile (or prompts to choose one); Step 3 lists the remaining specialist, global and other-region sources as optional rows that open their full directory cards. Directory cards now also show each source's setup role, an honest state and reason, its format note, and its provider link. Licence and size are shown as Unknown for catalogue entries because the catalogue carries no structured licence or size field; they are never invented. A source is called installed/ready only when a registered pack is actually ready on the device: opening an online source installs nothing, and a finished download transfer is reported as downloaded-not-yet-added, not verified, installed or readable. Global sources remain visible for every configured region.

The catalogue now holds 26 entries. The original 12 cover Kiwix, WHO, IFRC, FAO, Project Gutenberg, Australian Red Cross, NSW SES, US CDC, US Ready.gov, Get Prepared Canada, GOV.UK and EU Civil Protection. Added on 2026-12-23: Australian Bureau of Meteorology, Victoria SES, Australian Government Department of Health, Food Standards Australia New Zealand, US FEMA, US National Weather Service, US EPA Drinking Water, Public Health Agency of Canada, Environment Canada Weather, NHS health information, UK Met Office, European Centre for Disease Prevention and Control, OpenStax open textbooks and Appropedia (open technology/repair wiki). These add Australia national and state, United States, Canada, United Kingdom, Europe and Global coverage across preparedness, health, water, food, education and maps topics. All new entries are online-collection links, not verified in-app ZIM downloads, and Appropedia/OpenStax note that licences and availability vary by page or title.

New URLs were live-checked on 2026-12-23: 13 returned HTTP 200 (Appropedia redirected to its welcome page; that is expected). US FEMA returned 403 to command-line requests as a bot block, so its home page was confirmed through a text-rendering fetch of the official FEMA.gov site. Earlier, IFRC blocked automated HEAD requests but its preparedness page was confirmed by title through a text-rendering fetch. Links can change over time and there is no runtime link checker or freshness timestamp yet. Regional and language coverage remains incomplete; founders request further repair, sanitation and offline map sources as well as jurisdiction-level emergency contacts as future work.

All 26 catalogue entries now declare an explicit `KnowledgeCatalogueRole` (`CORE`, `REGIONAL`, `SPECIALIST`, `OPTIONAL`, `ONLINE_ONLY`, or `OFFLINE_CAPABLE`) together with `language`, `licenceStatus`, `checksumStatus` and `setupPurpose` in `KnowledgeCatalog.kt`. `KnowledgeSetupRules` keeps `OPTIONAL` and `ONLINE_ONLY` sources (such as FSANZ food recalls) in Step 3 (`Optional · not installed`) even when they match the configured region, rather than promoting time-sensitive feeds into default Step 2 regional recommendations. Unknown licence, size and checksum fields remain labelled `Unknown` and are surfaced alongside role, language and setup purpose on directory source cards.
