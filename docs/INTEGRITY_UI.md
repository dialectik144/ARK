# Archive verification UI

Library now offers user-supplied expected byte length and SHA-256 verification, streaming directly from SAF on the worker executor. Cancellation is cooperative and cannot interrupt every blocked provider read. Results are transient and do not promote archives to trusted state. No automatic publisher authentication or verified manifest acquisition. CI and physical tests pending. Prior catalogue and manifest CI runs 50341210706 and 50341347724 succeeded. Native reader remains the highest-priority blocker.
