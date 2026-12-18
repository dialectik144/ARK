# Archive access vertical slice

This slice establishes the next reader boundary without claiming article reading. ARK now models the ZIM header's directory offsets and probes them through a small random-access interface. The interface is platform-neutral so SAF/FileChannel adaptation can be tested separately from parsing.

The probe validates only structural access: it does not authenticate a publisher, decode clusters, resolve URLs or render articles. Those remain explicit next steps.
