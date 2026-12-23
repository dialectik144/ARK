# Download verification and registration

A completed Android download is not treated as trusted knowledge. When the OPDS entry includes a publisher checksum link and stated byte size, ARK offers a separate explicit verification step. It retrieves the SHA-256 over HTTPS, then streams the local archive through the existing bounded verifier.

Only a size-and-hash match receives the publisher-verified local status. This confirms equality with the value served from that checksum URL; it does not independently establish the publisher's identity or make a safety claim about the content. If no publisher checksum is exposed by the catalogue, the UI calls that out and leaves the package unverified.

Registration remains separate from verification: after verification, ARK must still structurally inspect the ZIM through SAF/positional access before it can enter the library and contribute package coverage. That inspection reports real scanned bytes against the known total when available and can be cancelled; a cancelled or failed structural scan stores no chunk index and does not register the file, leaving any prior publisher-verified download status unchanged for retry.
