# FieldCapture progress log

## Current phase: 1A — feasibility gate passed

The pinned official CameraAccess sample built and installed on the Android phone. The developer confirmed that the live MockDeviceKit rear-camera view followed phone movement. ADB verified mock pairing, Android camera permission recovery, the active-stream lifecycle and recovery to fresh frames after mock device loss. The official DAT camera-denial test passed. [Feasibility report and walkthrough](SDK_FEASIBILITY.md)

## Phase 0 — environment smoke test PASS (developer reported)
| Check | Observed status |
|---|---|
| Windows 10 10.0 amd64, 8 GB RAM / HDD | Development environment context |
| Android Studio + API 36 platform | Installed; android-36/android.jar Test-Path True |
| ADB | 37.0.3; authorized device, `adb devices` reports device |
| Phone | CPH2717, Android 16, API 36 |
| Java | OpenJDK 25.0.4.1 JetBrains runtime |
| Smoke Gradle | 9.6.0, embedded Kotlin 2.3.21, JVM 25 |
| Smoke app | AndroidSetupTest, launched on phone per developer |
| Terminal build | `assembleDebug` BUILD SUCCESSFUL in 6m57s, native strip warning non-blocking |
| Terminal install | `installDebug` BUILD SUCCESSFUL in 11s, installed on one device |
| ADB logs | `adb logcat -d -t 10` succeeded (system log, not app-specific validation) |
| Git | 2.52.0.windows.1; FieldCapture workspace initialized |
| Python | 3.15.2 default, separate CPython 3.11.18 detected via `py -0p`; use 3.11 for backend after confirming path |
| Disk | C: 33.45 GB free at last check |
| Accounts | Developer reports account-access checks completed; app registration not verified |

Local workspace: FieldCapture under AndroidStudioProjects; smoke project sibling AndroidSetupTest. Do not commit device serials, secrets or absolute local paths. Kotlin learning status not confirmed; environment only is verified. Meta-specific Gradle/JDK compatibility remains open. Codex weekly allowance stated as full at start; no Codex used in setup according to plan; dashboard not independently inspected. Expenditure target ₹0; no paid spend reported.

## Phase gates
| Phase | Status | Evidence |
|---|---|---|
| 0 | PASS (environment) | Developer outputs above |
| 1A | PASS | Official DAT 1.0.1 CameraAccess. Verified rear-camera preview, handset grant recovery, simulated DAT camera denial, pause/resume, stop and manual recovery to fresh frames. |
| 1B | NOT STARTED | Genuine custom app lifecycle |
| 2 | NOT STARTED | Persistence and restore |
| 3 | NOT STARTED | Real three voice commands |
| 4 | NOT STARTED | On-device quality and retake |
| 5 | NOT STARTED | Live extraction, confidence, draft rules |
| 6 | NOT STARTED | Offline synchronization and recovery |
| 7 | NOT STARTED | Real evaluation and original findings |
| 8 | NOT STARTED | Hardening/stretch |
| 9 | NOT STARTED | Deliverables |

## Update template (append after each phase)
- Date/time IST, phase, commit/hash if available, actual agent usage before/after (user reports), elapsed time.
- Changes and key decisions (link DECISIONS entries).
- Exact commands and results; evidence/log paths, SDK/model versions.
- Automated checks vs physical manual checks vs documented-only capabilities.
- Failed/pending checks and root cause; no invented PASS.
- Next phase gate, risks and cut decisions. User approval before advancing.

Deadline Nov 29 2026 17:00 IST; target noon. Preserve buffer. No private data or secrets in progress notes.

## Phase 1A — 27 November 2026 IST

- Pinned Meta’s `Release 1.0.1` commit `f4371bc9f90249d51eb07d7f8a61e8d829294f16` in the sibling reference checkout. The official Git remote listed no tags. Maven Central served the pinned artifacts without an access token, and Gradle resolved all three CameraAccess DAT AARs at 1.0.1. Consulted the pinned Meta skills in the sibling checkout. No change to the existing D02, D03 or D05 decisions was required.
- Ran `gradlew.bat --no-daemon --max-workers=2 :app:assembleDebug` with Temurin 17.0.19+10, Gradle 8.14.1, AGP 8.11.1, Kotlin 2.2.21, Android API 36, minSdk 31 and targetSdk 36. `BUILD SUCCESSFUL in 22m 56s` with 37 tasks executed. AGP installed Build Tools 35.0.0 under the existing accepted license. SDK XML and native symbol stripping warnings did not block the build.
- Ran `adb install -r app/build/outputs/apk/debug/app-debug.apk` on CPH2717 (API 36), which returned `Success`. `pm path` found the package and `am start -W` returned `Status: ok` with the first-run permission activity. ADB UI inspection found `mKeyguardShowing=true`. No mock interaction or on-device instrumentation test ran after the lock screen was identified.
- Published AAR inspection confirmed the handset/URI feed overloads, frame timestamps, SDK-reported pause states, and live handset ASR versus injected transcripts. The 1.0.1 public session API has start/stop. App-callable session pause/resume arrived in 1.1.0. Phone footage, device lifecycle, DAT permission results and live/offline speech remain pending. [Feasibility evidence and manual steps](SDK_FEASIBILITY.md)
- Unlock the phone and complete the CameraAccess mock walkthrough before advancing. Phase 1B remains gated. Actual Codex weekly usage was unavailable.

### Unlocked phone follow-up — 27 November 2026 IST

- The developer granted the first-run permission. `adb shell dumpsys activity activities` reported `mKeyguardShowing=false`. `adb shell dumpsys package com.meta.wearable.dat.externalsampleapps.cameraaccess` reported `BLUETOOTH_CONNECT: granted=true` and originally `CAMERA: granted=false`.
- Used `adb shell am start -W -f 0x14000000 -n com.meta.wearable.dat.externalsampleapps.cameraaccess/.MainActivity` and targeted `uiautomator dump` / `input tap` checks. Enabled MockDeviceKit, paired one Ray-Ban Meta, and observed **Session started** before selecting any camera source. **End session** returned to **Start session**.
- Selected **Back camera**, denied the Android camera prompt, and observed **Camera access required** with **Open Settings**. Retried rear-camera selection, granted foreground camera permission, and observed **Camera source: Back camera** and `CAMERA: granted=true`. This was Android’s camera grant. The stock mock still used pre-granted DAT camera permission.
- Observed `Session: started` and `Stream: streaming` with the rear camera selected. `adb shell dumpsys SurfaceFlinger --latency` on the CameraAccess preview layer showed advancing frame presentation timestamps across two samples. The pause attempt reached the captured-photo screen before it could send a mock tap. The developer’s visual confirmation and the active pause/resume, stop and drop/recovery checks remain pending.

### Live view follow-up — 27 November 2026 IST

- The developer confirmed that moving the phone changed the live preview. ADB reopened the mock controls and used **Capacitive touch events → Tap** to verify `Stream: paused`, the **Paused** overlay, and a disabled photo shutter. A second tap restored `Stream: streaming`.
- **Stop preview** was disabled during an active video recording. Waited for the recording to finish before continuing the lifecycle tests.
- After the developer authorized closing the recording preview, **Stop preview** stopped the stream while preserving the session. Starting preview again worked. Mock **Power** off stopped frame presentation but left stale `started` and `streaming` status. Powering back on and donning the mock did not advance the old preview. Ending and recreating the session restored advancing frames.
- Folding the powered mock stopped both session and stream. Unfolding, donning and recreating the session restored advancing frames. **End session** while streaming stopped both states and removed the preview surface. These tests exercised the genuine SDK mock on the connected phone. The stock sample has no inspection job state.
- Ran `gradlew.bat --no-daemon --max-workers=2 :app:assembleDebugAndroidTest`. `BUILD SUCCESSFUL in 5m 10s` with 29 tasks executed and 19 up to date. The stock test sources emitted Compose test-rule deprecation warnings. `adb install -r` returned `Success` for the test APK, and `adb shell am instrument -w -e class` ran the official `cameraPermissionDeniedKeepsSessionReady` case in 3.758 seconds with `OK (1 test)`.
- Phase 1A completed. Explicit DAT registration and a denied-to-granted DAT retry, recorded-file input, network isolation and live/offline speech are still unverified. A stale preview can persist with a streaming status after mock power loss, so FieldCapture must check frame freshness independently. Phase 1B awaits user approval.
