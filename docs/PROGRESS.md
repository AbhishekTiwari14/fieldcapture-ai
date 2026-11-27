# FieldCapture progress log

## Current phase: 1B — FieldCapture DAT integration passed on MockDeviceKit

FieldCapture now has its own Android app and diagnostic screen. Phase 1A's official CameraAccess results remain documented separately. [Feasibility report and walkthrough](SDK_FEASIBILITY.md)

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
| 1B | PASS (MockDeviceKit on physical phone) | FieldCapture APK installed, seven focused tests passed, and phone lifecycle and recovery checks completed |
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

## Phase 1B — 27 November 2026 IST

- Added a single Kotlin/Compose app under `android/` (package `com.conzo.fieldcapture`). Pinned DAT core, camera and MockDeviceKit to 1.0.1 and followed the CameraAccess setup, permission contract and compressed HEVC stream patterns at `f4371bc9f90249d51eb07d7f8a61e8d829294f16`. The app decodes the SDK frames to bitmaps with Android MediaCodec, so the preview and capture use the same decoded source. [Pinned Meta sample](https://github.com/meta/meta-wearables-dat-android/tree/f4371bc9f90249d51eb07d7f8a61e8d829294f16/samples/CameraAccess)
- The diagnostic screen shows Android and DAT permissions separately from device, session, stream and frame state. Its manual shutter takes one in-memory snapshot for review. A frame's age starts at DAT arrival using `SystemClock.elapsedRealtime()`. The 3-second watchdog runs independently of the SDK's stream flag, and pause and foreground changes invalidate the capture buffer. Recovery tears down the old session and observes `STOPPED` before creating another. [D03 and D19](DECISIONS.md)
- Used JDK 17.0.19+10, Gradle 8.14.1, AGP 8.11.1, Kotlin 2.2.21, compile/target API 36 and min API 31. The sandbox could read the common Gradle cache but could not acquire its wrapper lock. The approved Gradle invocation used the existing toolchain and cached dependencies offline.
- The unregistered mock reported `UNAVAILABLE`, so the Register action now follows the sample's permission-based gating. The DAT camera permission check now waits for an active device. The first decoder returned 480×640 bitmaps on the phone, then overflowed its input queue. The revised decoder keeps the compressed stream intact and bounds the rate of conversion to preview bitmaps.
- The phase-gate command `gradlew.bat --offline --no-daemon --max-workers=2 :app:testDebugUnitTest :app:assembleDebug` returned `BUILD SUCCESSFUL in 2m 10s` with 8 tasks executed and 35 up to date. The XML reports list 4 frame-watch and 3 recovery-budget tests, with zero failures or errors. The Android SDK XML version warning was non-blocking. The initial build also reported native symbol stripping warnings.
- Installed the resulting APK with `adb install -r android/app/build/outputs/apk/debug/app-debug.apk` on the connected CPH2717 (Android 16, API 36). Installation returned `Success` and the activity launch returned `Status: ok`. APK SHA-256: `25c394943b0996dc112ee4c39f5b1a66cb5c6137a12ddad594ee1dd0259a0e4b`.

### Phone observations

| Check | Actual result |
|---|---|
| Registration and discovery | The mock started unregistered. Tapping **Register** moved the SDK to `REGISTERED`. Pairing discovered one device, and power on exposed a connected simulated Ray-Ban Meta. This exercised explicit simulated registration through DAT. |
| Android permission | Granted Nearby devices in the Android prompt. Set the app's Camera permission to **Ask every time**, selected **Don't allow**, and observed **Phone camera: Required**. Requested again and selected **While using the app**, then observed **Granted** and configured the rear-camera feed. |
| DAT permission | Configured the mock deny response, requested DAT camera access, and observed `DENIED` with **Start** disabled. Changed the mock request result and repeated the DAT permission contract. The app showed `GRANTED` and started streaming. |
| Genuine camera and capture | The handset camera service listed FieldCapture as the active client of camera 0. The debug screen showed a live DAT preview. Two 480×640 captures on the installed APK displayed PTS values of `12266533` and `22266433` µs. **View last capture** opened the still-image dialog. |
| App pause and resume | **Pause** kept the session at `STARTED`, cleared the stream, and kept capture disabled after more than 3 seconds. **Resume** restored `STREAMING`, fresh decoded frames and an enabled shutter. |
| Stale frame and automatic recovery | After mock **Power off**, `FieldCaptureDAT` logged `Frames stale: SDK stream is STREAMING with no new frames.` Capture was disabled during recovery. The first two retries found no active device. After **Power on**, the third retry created a new session and decoded a fresh 480×640 frame. The UI showed `Recovered: fresh frames from a new session.` and enabled capture. |
| Retry after exhaustion | Kept mock power off through the retry window. No session or stream remained. The shutter stayed disabled and **Retry** became available after mock power returned. Tapping it produced a new session with fresh frames and both manual captures succeeded. |
| Foreground and background | Going Home during active capture left the handset camera service with an empty active-client list. Returning restored a fresh preview. Going Home from a manual pause released the session and preserved `PAUSED` on return. Explicit **Resume** restored streaming. |
| Stop and release | After **Stop**, the UI showed no session, no stream, inactive frames and a disabled shutter. `adb shell dumpsys media.camera` showed an empty active-client list. |

Direct visual confirmation of scene changes in FieldCapture remains a manual check. Phone evidence above came from ADB, the real handset camera service, and decoded frames through MockDeviceKit. Real Meta AI account registration, physical smart glasses, and live offline speech remain unverified. The next phase gate is durable local capture and restore, pending approval. Codex allowance was not measured.

### Reproduce on a physical Android phone

1. In `android/`, run `gradlew.bat --offline --no-daemon --max-workers=2 :app:testDebugUnitTest :app:assembleDebug` with the dependencies already cached. Use the same command without `--offline` for the first dependency download. Install with `adb install -r app/build/outputs/apk/debug/app-debug.apk` and launch with `adb shell am start -W -n com.conzo.fieldcapture/.MainActivity`.
2. Allow **Nearby devices**, then tap **Enable mock → Register → Pair mock glasses → Power on**. The simulated registration should read `REGISTERED` and the device should show `CONNECTED`. If the handset permission is already granted, open Android settings for FieldCapture and set **Camera → Ask every time**. Tap **Allow phone camera**, deny once, then request again and choose **While using the app**. Tap **Use rear camera**.
3. Tap **Deny DAT camera**, then **Request DAT camera**. Confirm `DENIED` and a disabled **Start**. Tap **Grant next DAT request** and request again. Confirm `GRANTED`. Tap **Start**, point at two distinct permitted views, and use **Capture frame** after each. Check the live view, the increasing capture timestamps and **View last capture**.
4. Tap **Pause** and wait over three seconds. Capture should be disabled while the camera stream is released. Tap **Resume**, wait for fresh frames, and capture again.
5. While streaming, tap **Power off**. Wait for the stale message and check that capture is disabled. Tap **Power on** during automatic recovery and wait for a new session and a fresh frame. For the manual path, repeat the dropout and keep power off until automatic recovery exhausts its three attempts. Restore power, then tap **Retry** and check for fresh frames.
6. While streaming, go Home for more than three seconds and return. Confirm new frames and capture. Repeat while manually paused and confirm the app stays paused on return. Tap **Stop** to release the session and camera. The filtered app diagnostic log is available with `adb logcat -d -s FieldCaptureDAT`.

## Phase 2 — job records and durable local capture, 27 Nov 2026

- Added Compose job creation, workspace, image and note review, rename, delete and JSON export. The workspace uses the Phase 1B DAT controller for its live preview and manual shutter. DAT and MockDeviceKit remain pinned to 1.0.1.
- Added Room 2.8.4, KSP 2.2.21-2.0.4 and Kotlin serialization JSON 1.9.0. The generated version 1 Room schema is included alongside the app. The job and capture IDs are UUIDs. The private evidence store writes a lossless PNG of the decoded DAT frame, then commits capture metadata and a pending outbox row together. Startup removes orphan files and missing evidence stays visible in review and export.
- Touch controls submit typed commands. The storage API accepts typed quality results, and the job contract defines typed extraction fields, provenance, draft items and processing status. Image quality is currently `NOT_ASSESSED`, extraction fields are null and the outbox has no upload worker. JSON exports include private file references and checksums. Images can be opened in the app.
- The default Android Studio JBR 25.0.4.1 invocation failed at startup. The first JDK 17 build resolved the dependencies and surfaced an unavailable Android directory flag. The build succeeded after using Android's public read-only file flag for directory sync.
- With Temurin 17.0.19+10, Gradle 8.14.1, AGP 8.11.1, Kotlin 2.2.21 and Android API 36, `gradlew.bat --offline --no-daemon --max-workers=2 :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest` returned `BUILD SUCCESSFUL in 4m` (26 tasks executed, 48 up to date). Nine JVM tests passed, including two JSON contract tests and the seven existing DAT freshness and recovery tests. The SDK XML version and initial native symbol stripping warnings were non-blocking.
- `adb install -r android/app/build/outputs/apk/debug/app-debug.apk` succeeded on the connected CPH2717 (Android 16, API 36). SHA-256 `6f9a89747cb9afefc7aea3e2ab85f6c79daac72cc0e53fc2168212d7699ec8a3`. Installed the instrumentation APK with `adb install -r -t`, then ran `adb shell am instrument -w -r -e class com.conzo.fieldcapture.jobs.JobStoreTest com.conzo.fieldcapture.test/androidx.test.runner.AndroidJUnitRunner`. All three storage tests passed. They cover reopen, rename and cascade deletion, evidence checksum and decoding, missing files, orphan cleanup and rollback on failed file or outbox writes. The tests use synthetic fixtures in isolated databases.

### Phone observations

| Check | Actual result |
| --- | --- |
| Create job and save from DAT | Created a job through the app and used genuine MockDeviceKit with the handset rear camera. Android's camera service listed FieldCapture as the active client of camera 0. The job workspace saved a nameplate, a damage capture with room and surface, and a text note. All three appeared in Review. |
| DAT dropout and recovery | Mock power off produced the stale-frame log and the preview showed no current frame. The first two retries reported no active device. After mock power on, automatic attempt 3 started a new DAT session, decoded a fresh 480×640 frame, and restored the live preview in the same job. The UI reported fresh frames from a new session. |
| Offline create, capture and restart | With Wi-Fi off and mobile data temporarily disabled, Android reported `Active default network: none`. Created a second job and saved a genuine DAT nameplate image. After `adb shell am force-stop com.conzo.fieldcapture` and a cold launch into a new process, reopened the job and rendered the saved image. The default network was still absent. Restored the handset's prior network settings. |
| Restore original inspection | In the new process, reopened the original job. Review showed the saved note and damage location, and rendered both saved DAT images. |
| JSON export | Saved through Android's document picker to Downloads. Parsed the exported file as JSON and checked schema 1.0, the job ID, three pending observations, explicit null extraction fields and an empty draft estimate. The nameplate and damage PNGs were 480×640, with presentation timestamps of 21233111 and 32999666 µs. Both exported SHA-256 hashes and byte counts matched the private files on the phone. |

Phase 2 passed on the physical phone. ADB verified the camera client, fresh DAT frame delivery, saved-image rendering and file integrity. Visual inspection of the scene contents remains a manual check. The APK and verification jobs remain on the phone. The next gate is Phase 3 voice integration, pending approval. Codex allowance was not measured.
