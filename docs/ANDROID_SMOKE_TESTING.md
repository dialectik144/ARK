# Android smoke testing

ARK separates deterministic Android UI regression from live-service integration. Both suites use stable visible text/content-description selectors and fail the process when an assertion fails. A later passing test does not hide an earlier failure.

## Deterministic Android smoke

The `android-smoke` CI job runs `tools/android_ui_smoke.py --suite deterministic` against the built APK on an Android 35 emulator. It does not request live Kiwix or Hugging Face catalogue data. It covers:

- app launch and primary navigation, including Field Desk/Home;
- Library, Search, Reader and the bounded Ask ARK unavailable/draft presentation;
- local ZIM fixture import, rejection, structural verification, Library registration, index recovery and Reader/Search paths;
- Offline Intelligence/model lifecycle states seeded with local private-state fixtures: metadata-only, integrity failure, repair/removal, and absent state;
- compatibility and model action-sheet labels;
- preparedness, household plan persistence and saved-state restoration.

The committed test ZIM is a test fixture used by the emulator test only; production corpus remains independently installed and is not bundled as required knowledge.

Run the deterministic Python smoke helpers without an emulator:

```sh
python3 -m unittest discover -s tools -p 'test_*.py'
```

The actual deterministic UI suite requires an Android emulator and ADB:

```sh
python3 tools/android_ui_smoke.py /tmp/ark-ui --suite deterministic
```

## Live-service Android integration

The separate `android-live-integration` workflow job runs only when manually dispatched on `dev/phase1d` with the `run_live_integration` input enabled. It uses real Kiwix and model catalogue/download paths, Android DownloadManager, publisher verification, structural knowledge installation, model runtime initialization, and the resulting Library/Ask ARK flows. It is not a deterministic regression gate.

Failures from catalogue access, publisher metadata, network, DownloadManager, checksum mismatch, installation, runtime initialization, or assertions remain failures. The harness records each named test independently and exits non-zero if any fails; it does not turn unavailable services or failed downloads into passes. Screenshots, hierarchy XML, emulator logs and Android logcat are retained as a distinct `ark-android-live-integration` artifact for 14 days. A live integration failure must be reported with its stage and diagnostics, not attributed to deterministic product regressions without evidence.

Workflow dispatch:

1. Leave `run_live_integration` unchecked for deterministic regression only.
2. Enable it to run real catalogue/download journeys as an additional optional integration job.

## Emulator and physical-device boundary

An Android 35 emulator run is emulator evidence only. It does not establish performance, compatibility, compressed-ZIM behavior, local-model fit, accessibility quality or acceptance on the Motorola Edge 60 Fusion. Physical acceptance requires the separate device checks recorded in `CONTINUATION.md` and relevant subsystem documents.

## Recent failure classification

- Run `51370452596` on `0d0a03bd1b3f94b0074a9245cd9009d824dbf9b8`: build and `android-update-smoke` passed; `consumer-flow`, `model-lifecycle` and `state-restore` passed. The first failure occurred in `knowledge-catalogue` while checking the Reader page: `adb uiautomator dump` returned an empty hierarchy (`ParseError: no element found`), immediately followed by `adb: device offline`. The later `model-catalogue` could not start because the same emulator was offline. Classification: **emulator/timing infrastructure failure**, not a production assertion or live catalogue result. The log does not establish that model-catalogue itself failed.
- Earlier run `51365869029` on `5b090b2892b4338442667d90d80e7563806e0d79`: deterministic `consumer-flow` timed out on the real “Check for updates” selector while the More screen remained near the top. Model lifecycle, state restore and both live catalogue journeys then passed. Classification: **deterministic smoke scroll-schedule defect**; the selector and control exist below the fold. The deterministic flow now uses a down-only reveal for this deep target.

## Selector stability

Selectors must target visible semantic text or content descriptions. Bottom-sheet actions are selected by their labels (for example `Model actions` → `Test compatibility`); tests must not replace semantic assertions with fixed tap coordinates. Scroll gestures may be used to reveal off-screen controls, but a selector still must match the actual UI node.
