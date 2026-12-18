# Streaming package integrity

Adds bounded-memory SHA-256 and exact length verification with cooperative cancellation and six synthetic tests. Caller owns the stream and must run off the UI thread. Not yet connected to package registration or downloads. Expected hashes must come from authenticated manifests; a match does not establish publisher trust. No large archive verification performed. CI pending.
