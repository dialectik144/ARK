# Native access preparation

The library exposes a read-only SAF descriptor diagnostic. It reports seekability, regular-file status and provider-reported size without copying archive contents. A successful seek is not proof of libzim compatibility; descriptor ownership, offset semantics, split archives and actual native reads still require verification. No native dependency has been selected or integrated.
