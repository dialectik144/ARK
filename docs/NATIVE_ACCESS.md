# Native ZIM access

## Selected integration direction

ARK should use the official Kiwix Java/Kotlin libzim/libkiwix binding rather than implement production compression codecs itself.

The current upstream binding exposes org.kiwix.libzim.Archive constructors that accept a java.io.FileDescriptor directly, plus descriptor + offset/size and FdInput[] forms. This is materially better for ARK than assuming libzim requires a filesystem path.

Android SAF can provide a read-only ParcelFileDescriptor. The intended adapter therefore owns the ParcelFileDescriptor for at least as long as the native Archive uses its FileDescriptor. The descriptor must not be closed immediately after construction unless upstream lifetime semantics are proven to permit that.

Conceptual boundary:

content URI -> ContentResolver.openFileDescriptor(uri, read-only) -> held ParcelFileDescriptor -> FileDescriptor -> libzim Archive

No archive copy is introduced by this design.

## Why not integrate a binary blindly

Upstream documents building its Android AAR and importing the generated AAR. ARK does not currently pin or reproduce that native artifact. A native binary must not be committed or downloaded without a pinned upstream revision, licence record, integrity hash and reproducible CI acquisition/build procedure.

The next native checkpoint is therefore to pin an upstream java-libkiwix/libzim revision and make CI produce or verify the AAR, then introduce the Android adapter behind an interface.

## Empirical requirements

Even though the API accepts FileDescriptor, these remain device experiments rather than assumptions:

- a SAF provider's descriptor remains seekable for real compressed reads;
- the descriptor remains valid for the complete Archive lifetime;
- reopen after process restart works from a persisted URI grant;
- very large archives behave correctly under Android storage/provider constraints;
- split ZIM archives work through the chosen descriptor form;
- memory/cache settings are safe under real pressure.

ARK's existing random-access diagnostic remains useful, but it is not proof of native compatibility.

## Current fallback

The pure Kotlin reader remains available for header/directory inspection and bounded uncompressed blobs. Compressed clusters continue to fail explicitly until the reviewed native path is actually integrated.
