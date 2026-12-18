# Reader foundation slice

This slice connects Android's Storage Access Framework to the archive parser without copying a selected ZIM. It validates the fixed-size header, URL/title/cluster directory table boundaries and the metadata-list offset using positional reads.

A ZIM is not considered readable merely because the header exists: ARK now rejects a structurally impossible directory before adding it to the library. The library UI distinguishes retained permission from a temporary share grant.

This remains a foundation, not article retrieval. The next reader slice must implement directory-entry decoding, redirect resolution, cluster decompression and safe HTML/text rendering. The reference implementation is libzim; production compatibility must be tested against real archives before any claim of article access.
