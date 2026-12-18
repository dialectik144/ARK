# Cluster-reader slice

The active Phase 1B reader follows ZIM directory entries into bounded clusters, validates blob offset tables, extracts blobs, and can decode the currently selected modern compression paths through the JVM reader. The authoritative compression architecture, codec choices, memory bounds, format arbitration and physical-device gate live in `docs/NATIVE_ACCESS.md`.

This slice must not be used to claim production compressed-ZIM support by itself. CI/fixture coverage and physical target-device verification are distinct evidence layers. The physical compressed-ZIM gate in `docs/NATIVE_ACCESS.md` remains outstanding until recorded otherwise in `CONTINUATION.md`.

Together with the directory and provenance work, article reads can feed provenance-bearing evidence while a separate decoded source preview remains available (limits in `docs/NATIVE_ACCESS.md`). Unsupported or malformed archive structures must fail openly rather than silently degrading provenance.
