# Directory-reader slice

ARK now reads bounded ZIM directory entries through Android SAF positional access. It can preview the first indexed records and distinguish content, redirects, links and deleted entries. Redirect chains are resolved with a cycle guard and a fixed hop limit.

The parser deliberately reads only a bounded directory record (8 KiB maximum) and treats malformed pointers, missing NUL terminators and integer overflow as failures. It does not decode clusters or render payloads.

The on-disk directory rules were checked against the openZIM libzim reference implementation: the path pointer table contains 64-bit record offsets; a direct entry includes a MIME type, namespace, revision, cluster/blob coordinates and NUL-terminated path/title; redirects contain an entry index instead. The next slice is cluster-pointer lookup and codec support.