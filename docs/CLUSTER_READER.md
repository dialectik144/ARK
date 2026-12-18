# Cluster-reader slice

ARK can now follow a ZIM directory entry into an uncompressed cluster, validate that cluster's offset table, select the requested blob and return it under a 2 MiB preview limit. The reader rejects malformed pointers, unordered offsets, oversized entries and unsupported codecs.

This is intentionally not a pretend implementation of compressed Wikipedia reading. Current mainstream ZIM archives commonly use zstd or LZMA; the openZIM reference library handles those codecs through libzim. ARK reports that boundary plainly until a native implementation is integrated and tested on the target device.

Together with the directory slice, an uncompressed archive can now move from SAF URI → validated header → directory entry → cluster/blob → displayed text without a copy into app storage.