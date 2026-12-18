# Executable Kiwix acquisition

ARK uses Kiwix's public OPDS v2 catalogue for discovery rather than hard-coded, dated ZIM filenames. The current implementation asks for English Wikipedia entries, displays returned size/source information and only sends a selected URL to Android's DownloadManager after explicit confirmation.

Downloads go to ARK's app-scoped external downloads directory. This avoids broad storage permissions. Completion does not silently claim knowledge coverage: the user must add the downloaded file to the library, at which point ARK validates its structure.

This is intentionally limited:
- Catalogue access requires Internet permission and a user action.
- ARK does not auto-start a large download, choose a language or use mobile data without confirmation.
- Checksums are parsed but not yet verified automatically after download.
- Downloaded content remains subject to publisher licences and attribution requirements.
- The reader's compressed-cluster capability is still incomplete, so a completed download is not yet a guarantee that ARK can render its articles.
