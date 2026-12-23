# Executable Kiwix acquisition

ARK uses Kiwix's public OPDS v2 catalogue for discovery rather than hard-coded, dated ZIM filenames. The current implementation asks for English Wikipedia entries, displays returned size/source information and only sends a selected URL to Android's DownloadManager after explicit confirmation.

Downloads go to ARK's app-scoped external downloads directory. This avoids broad storage permissions. Completion does not silently claim knowledge coverage: the user must add the downloaded file to the library, at which point ARK validates its structure. Publisher checksum verification is available only when publisher checksum metadata exists; a download without one can still be added, but it remains publisher-unverified. Only an exact publisher size-and-hash match is labelled publisher-verified.

On the Acquire screen this download/import path is Step 1 (foundational offline knowledge), before the optional region-relevant and specialist online sources. The download confirmation shows the provider source URL and the catalogue-reported size when known (otherwise Unknown) and labels the collection licence Unknown, since licences vary by collection and are not carried in catalogue metadata. A completed transfer is presented as downloaded-not-yet-added until the user verifies (where publisher metadata exists) and adds it; only a pack registered in the library and ready to read is called installed.

While ARK is visible on Acquire or Library, active DownloadManager tasks refresh their status in place. A percentage is shown only while Android reports a running transfer with a positive total size; queued, paused, unknown-size, failed and completed states remain distinct. Verification and library registration are still separate explicit actions.

This is intentionally limited:
- Catalogue access requires Internet permission and a user action.
- ARK does not auto-start a large download, choose a language or use mobile data without confirmation.
- Checksum verification is an explicit step, available only when publisher checksum metadata exists; it is not applied automatically to every download, and a pack without a publisher checksum can still be added as publisher-unverified.
- Downloaded content remains subject to publisher licences and attribution requirements.
- The reader's compressed-cluster capability is still incomplete, so a completed download is not yet a guarantee that ARK can render its articles.
