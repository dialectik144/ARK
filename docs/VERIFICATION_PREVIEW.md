# Verification preview

Extracted production header parser and added four synthetic unit tests covering unsigned entry count, version, truncated header, wrong magic and oversized input. CI runs tests before APK assembly. Synthetic fixtures do not establish real archive compatibility or integrity. v0.3 CI was still running at authoring. Native reader, persistent signing, real device and real ZIM verification remain outstanding.
