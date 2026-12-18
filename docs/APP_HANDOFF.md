# App-to-ARK knowledge handoff

ARK accepts user-initiated Android SEND and VIEW intents for ZIM-compatible content. Incoming URIs go through the same bounded header validation as files selected inside ARK. No archive is copied.

Access semantics matter: a share grant is commonly temporary. ARK only attempts persistent URI access when the incoming intent advertises persistable permission. Otherwise it registers the current file but tells the user to select it through ARK if access should survive a restart. This avoids claiming permanent access that Android did not grant.

This is generic Android interoperability, not a private Kiwix API integration and not proof that every Kiwix version exposes its archives through SEND/VIEW. Native article reading remains separate.
