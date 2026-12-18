# Phase 1A — active checkpoint

Starting main SHA: 589df9233294a2907fdd980d2049587287ace16e.
Canonical planning archive: ARK_v0.2_Complete_Project_Handover.txt. Existing README preserved.
DeepSeek scaffold adapted directly; incomplete Python generator not executed.
AGP 8.7.3, Kotlin 2.0.21, Gradle 8.10.2, JDK 17, compile/target SDK 35, min SDK 26 retained as conservative initial pins, not verified latest or compiled. CI generates wrapper from checksum-checked official distribution. Wrapper binaries not yet committed. Android system-bar insets added.
No licence selected; this is development source, not a public release. No ZIM, emergency corpus or AI. No permissions declared in source manifest.
Next: verify CI build, inspect merged manifest, obtain debug APK for founder testing, observe launch/version/note and offline behaviour on Motorola Edge 60 Fusion. Record evidence before closing Phase 1A. Do not begin Phase 1B. Individual governance documents still need separation from archive. No build or device test claimed at authoring.

## First CI attempt
Run 50337158208 failed before compilation: setup-android@v3 requested obsolete SDK package tools. Removed that action; use runner sdkmanager directly for SDK 35 and build tools 35.0.0. Retry pending; no APK or device test verified.

Second CI attempt 50337628490 failed at command -v sdkmanager (not on PATH). Locate SDK manager under runner SDK root explicitly and export ANDROID_HOME. Compilation remains unverified.

## Phase 1B — bounded storage probe
Phase 1A CI run 50337788731 succeeded; founder screenshot confirms launch. Offline cold start and manifest verification deferred, not passed. Founder authorised parallel Phase 1B preparation. Add SAF OpenDocument picker and bounded 80-byte ZIM header inspection off UI thread, no copying, no persistent access yet. Header magic is not integrity verification. Native libzim and article rendering remain outstanding. CI enabled on dev/phase1b. Device and CI tests pending.
