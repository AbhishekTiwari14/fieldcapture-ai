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
| 2 | PASS (physical phone) | Genuine DAT captures, Room persistence and outbox, restart and JSON export |
| 3 | OPEN | Both models still had live recognition failures. Guarded command grammar and note-draft recovery APK installed. Live offline retest pending. |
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

## Phase 3 — offline voice commands, 27 November 2026 IST

- Read the original brief and the pinned BirdSpotter source and inspected the MockDeviceKit 1.0.1 AAR speech path. The live source uses Android’s on-device `SpeechRecognizer` on API 31 and higher and requests a supported language model through Android. Typed speech in BirdSpotter uses a separate injected source. [SDK investigation](SDK_FEASIBILITY.md#phase-3-speech-investigation)
- Built and installed the unmodified BirdSpotter at the pinned Meta commit. With the phone offline, **Test ASR** waited for camera frames before attaching speech. Adding the upstream CameraAccess HEVC test fixture allowed it to reach **Connected / Listening**. The check produced no final spoken result, and BirdSpotter AppOps did not show active mic use. The live microphone path through DAT still needs a spoken test. [Sample build, results and reproduction steps](SDK_FEASIBILITY.md#phase-3-speech-investigation)
- Added Vosk Android 0.3.75 and the bundled `vosk-model-small-en-us-0.15` model. Android `AudioRecord` supplies 16 kHz mono PCM. First use unpacks the archive from the APK into private storage. The model archive is 41,205,931 bytes with SHA-256 `30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498`. The Vosk library and model use Apache 2.0. [D22–D24](DECISIONS.md), [Vosk model list](https://alphacephei.com/vosk/models)
- Manual buttons and final voice transcripts use the same typed job executor and local save operations. Voice feedback waits for the save result. The mic closes before TTS and reopens after audio finishes. Notes remain available while DAT recovers. Android TTS requires an installed offline English voice. Recognition startup, punctuation, accuracy in noise and unfamiliar accents depend on the handset and model. Codex allowance was not measured.
- The first FieldCapture gate run reported two parser test failures. The corrected parser strips the article in `on the north wall` and asks for a boundary when it cannot identify a room. With dependencies cached, `gradlew.bat --offline --no-daemon --max-workers=2 :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest` returned `BUILD SUCCESSFUL in 7m 8s` with 17 tasks executed and 58 up to date. All 18 JVM tests passed, including nine Phase 3 tests for parsing, clarification, duplicate and partial callback handling, routing, save completion and failures. The SDK XML warning was non-blocking. The native Vosk and JNA libraries were packaged with their symbols because the build could not strip them.
- The debug APK is 145,281,321 bytes and has SHA-256 `8828f7a598ad7383ee4686b62af65029d4549bb381329bbd5050a405dcbcce76`. Archive inspection found the pinned model, its license notices and the ARM64 Vosk and JNA libraries. `adb install -r` and `adb install -r -t` installed the app and instrumentation APKs on the CPH2717 (Android 16, API 36). `adb shell am instrument -w -r -e class com.conzo.fieldcapture.jobs.JobStoreTest com.conzo.fieldcapture.test/androidx.test.runner.AndroidJUnitRunner` returned `OK (3 tests)` with isolated storage fixtures. The app cold-launched with `Status: ok`.
- ADB used the Android mic permission dialog to deny audio once, then confirmed the app showed the permission error and the **Add note** button remained available. With Wi-Fi and mobile data both off, `adb shell dumpsys connectivity` showed `Active default network: none`. Granted the microphone through **Allow microphone**. First-use model extraction completed and **Listening for a command** appeared. `adb shell cmd appops get com.conzo.fieldcapture RECORD_AUDIO` reported an active microphone operation, then a completed operation in the background. Returning to the app resumed listening. **Stop voice** showed **Voice paused** and ended the mic operation again. Both radios were restored to their original enabled settings. The verification job still showed **Review (0)**. No live command or spoken acknowledgement was verified in this run.

### Phase 3 offline walkthrough

1. Install the Phase 3 APK with `adb install -r app/build/outputs/apk/debug/app-debug.apk` from `android/`. If Android lacks English offline TTS data, install it in **Text-to-speech output** settings before disconnecting. Keep media volume audible. In FieldCapture create a new job, enable the mock, connect its rear camera through DAT, and start preview. Confirm fresh frames and aim the phone at permitted scenes.
2. Turn off **Wi-Fi** and **Mobile data**. With USB ADB, `adb shell dumpsys connectivity` should show `Active default network: none`. Tap **Start voice**. On a fresh setup, deny the first microphone permission request and confirm the error and working manual controls. Then choose **Allow microphone** and grant **While using the app**. If Android no longer prompts, grant **Microphone** in **App settings**. With permission granted, wait for **Listening for a command**.
3. Say “capture nameplate” while aiming at a nameplate. Wait for “Image saved.” Point at a different permitted scene and say “capture damage kitchen north wall.” Wait for “Image saved.” Say “note, subfloor soft by the cabinet” and wait for “Note saved.” Wait at least five seconds after a reply without further speech. Check **Review** for exactly the two intended images and one note. Open both images, confirm the distinct scenes, and verify `kitchen`, `north wall` and the note content. Record any word substitutions.
4. Return to **Live camera** and say “capture damage kitchen,” then “capture damage north wall,” then an unrelated sentence. Hear the surface, room and unrecognized-command feedback. Wait for **Listening for a command** between attempts. Confirm the record count stays at three. Now say “capture nameplate” twice, waiting for **Listening for a command** after each reply. Expect exactly two new records.
5. With preview active, tap mock **Power off** and wait over three seconds. Say “capture nameplate.” Expect camera-unavailable feedback and no new image. Say “note, device temporarily disconnected.” Expect a saved note. Turn mock power back on and tap **Retry** if the automatic recovery window has elapsed. Wait for a fresh view, say “capture nameplate” again, and confirm one new image.
6. Press **Home**, then return. The microphone indicator should disappear in the background and **Listening for a command** should reappear for the same job. Tap **Stop voice** and confirm that another spoken command creates no record. Confirm the camera or note buttons still work.
7. While still offline, run `adb shell am force-stop com.conzo.fieldcapture`, reopen the app and reopen the job. Confirm every accepted record survives. Export JSON and check damage metadata, distinct image hashes and pending status. Restore the handset’s original network settings. Record which replies were audible and any failures before marking the gate passed.

For a noise check, repeat the first three commands while offline with ordinary room noise present. Record correct intents, exact damage slots, note word substitutions, retries and any extra records caused by ambient speech or feedback.

Phase 3 stops at the live phone walkthrough. The installed APK and empty **Phase 3 microphone check** job are available for it. The gate still needs actual spoken commands, audible offline feedback, image and note review after restart, and the stale-frame and feedback replay checks. Phase 4 requires approval after that gate.

## Phase 3 voice failure follow-up — 28 November 2026 IST

- The developer’s real offline speech run passed “capture nameplate.” “Capture damage kitchen north wall” gave an unrecognized-command response or clarification. “Capture damage kitchen wall,” “capture damage bedroom ceiling,” “capture damage kitchen floor,” “capture damage,” and “note subfloor soft by the cabinet” gave an unrecognized-command response. The prior APK retained no rejected final or partial transcripts, so the reported phrases are the speaker’s inputs. Rejected ASR output could not be recovered from ADB.
- A JVM probe ran the prior build’s compiled Kotlin parser against all seven reported phrases. It produced the expected nameplate, four damage commands with the expected room and surface, one location clarification for bare `capture damage`, and the expected note. That rules out rejection of the exact reported strings. The old recognizer used Vosk’s full English vocabulary, with a 0.5-second shortest trailing-silence rule scaled by 1.5 under `LONG`. The resulting 0.75-second minimum could close a segment during a natural pause. A changed transcription and a split utterance remain plausible until live diagnostics capture the final text. [Vosk endpoint implementation](https://github.com/alphacep/vosk-api/blob/master/src/recognizer.cc), [D25](DECISIONS.md)
- The corrected app uses a 1.25-second shortest trailing-silence rule, with 1.75- and 2.25-second companion rules. It supports compound surface names, optional spoken separators, a small set of near-exact command variants, and unrestricted note content after the command prefix. Partial transcripts display in diagnostics and execution still requires a nonblank final. Short or ambiguous damage inputs ask for clarification. The note acknowledgement is now “Observation saved,” which is outside the note command syntax.
- The new **Voice diagnostics** panel shows up to five final transcripts, the parsed command or rejection, the playback result and the microphone turn count. The count only advances once the microphone returns audio. Diagnostics stay in memory for the open job. After TTS completes, the app waits 300 ms, reopens the microphone, and marks the next listening turn after the first successful audio read.
- `gradlew.bat --offline --no-daemon --max-workers=2 :app:testDebugUnitTest :app:assembleDebug` returned `BUILD SUCCESSFUL in 4m 38s`. All 22 JVM tests passed. The new tests cover the reported spoken phrases as parser inputs, narrow variations, unrelated or negated speech, and microphone rearm after completed feedback with test doubles. The developer’s actual failing Vosk finals were unavailable for regression cases. The corrected APK SHA-256 is `030dac665f3dde764bb00b59d33753f75d7f28acae0e3961baccf07ae51861ac`. `adb install -r` succeeded and the app cold-launched while Android reported `Active default network: none`.
- On the installed APK, opening diagnostics and starting voice advanced **Microphone turn 0** to **Microphone turn 1** after audio input became available. Android AppOps showed `RECORD_AUDIO` running while offline and ended the operation after **Stop voice**. The panel showed **No final transcript yet**. This verified offline mic startup and release on the handset. Live post-TTS rearm and spoken recognition remain part of the retest.

### Phase 3 voice retest

1. Open the corrected FieldCapture build in a fresh test job. Set up the DAT rear-camera preview and use permitted scenes. Set media volume so replies are audible. Turn both Wi-Fi and mobile data off and confirm `Active default network: none` through `adb shell dumpsys connectivity` over USB.
2. Tap **Voice diagnostics** and **Start voice**. Wait for **Listening for a command** and confirm a microphone turn number. Speak `capture nameplate`, `capture damage kitchen north wall`, and `note subfloor soft by the cabinet`, one phrase per listening turn. After each reply, wait for the microphone turn to advance before the next phrase. For a failed attempt, record the exact **Final** text, **Parser** line and **Feedback** result before retrying. Use the partial line to check whether Vosk heard words that disappeared from the final.
3. Repeat `capture damage kitchen wall`, `capture damage bedroom ceiling`, and `capture damage kitchen floor`. Expect one genuine DAT capture with the corresponding room and surface each time. Say `capture damage` by itself. Expect location clarification and no added record. Say `do not capture damage kitchen wall`. Expect rejection and no added record.
4. After a successful reply, wait five seconds without speaking. Confirm that playback completed, the mic turn advanced once, and the app created no extra record. Then repeat a valid command intentionally. Confirm that a new turn produced exactly one new record. Review the saved note and images, then reopen the job after a cold restart while offline. Use the original walkthrough above for the stale-frame and disconnect checks.

Phase 3 remains open pending an offline pass for all three spoken commands. Real failing final transcripts can be added to the regression suite as they become available.

## Phase 3 targeted ASR follow-up — 28 November 2026 IST

- The developer reported a live offline nameplate pass. For `capture damage kitchen north wall`, Vosk returned `capture damage kitchen not one`, `jeb jeb image pigeon northward`, and `jeb jeb damaged goods you not on`. For `note subfloor soft by the cabinet`, it returned `note sub flowed solved by the cabinet`. The note executed with the inaccurate text. These reported finals isolate a transcription error before parsing and now have regression coverage.
- The app still reads 16 kHz mono PCM16 from Android `VOICE_RECOGNITION` in 1,600-sample blocking reads. It passes the actual short-sample count to the Vosk 16 kHz recognizer, uses at least Android’s minimum buffer size, and keeps the 1.25-second minimum trailing silence. It now checks the negotiated PCM format and exposes recorder format, route, recorder buffer size and silenced status in diagnostics. [Android AudioRecord reference](https://developer.android.com/reference/android/media/AudioRecord)
- The open decoder handles commands and notes. After an audible damage intent with unclear arguments, a follow-up turn can use a bounded in-memory re-decode with Vosk’s room or surface vocabulary and `[unk]`. The constrained output can only propose a value. A separate, exact open-vocabulary confirmation approves the readback. The two unrecognizable command beginnings still produce rejection. Repaired captures select a fresh DAT frame at confirmation time. [Vosk vocabulary adaptation](https://alphacephei.com/vosk/adaptation), [D26–D28](DECISIONS.md)
- The app reads back every spoken note before saving. The user can save, replace, or cancel the draft by voice. The confirmed observation retains the original accepted Vosk final in an optional JSON field. The existing file, Room, and outbox operations remain the persistence path. Unaccepted attempts stay in the open job’s temporary diagnostics, and the app keeps no recordings.
- The DAT SDK initialization guard now belongs to `FieldCaptureApplication`. The camera controller continues to own observers, sessions and frame freshness. A failed SDK initialization can retry while a successful initialization is shared on activity recreation.
- Ran `gradlew.bat --offline --no-daemon --max-workers=2 :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest`. The final build after the vocabulary correction returned `BUILD SUCCESSFUL in 2m 9s` with 11 tasks executed and 64 up to date. All 27 JVM tests passed. The SHA-256 of the installed APK is `353a52a9eaa6e301ca3a2862ec7a351b930fe96aaa68becb744ad638f0b8c3a0`.
- Both APK installs succeeded on the CPH2717 (Android 16, API 36). `adb shell am instrument -w -r -e class com.conzo.fieldcapture.jobs.JobStoreTest com.conzo.fieldcapture.test/androidx.test.runner.AndroidJUnitRunner` returned `OK (3 tests)`. The persistence fixture includes the note’s original transcript and checks equality after reopening and JSON export. A cold Activity launch followed by `adb shell am start -W -f 0x10008000 -n com.conzo.fieldcapture/.MainActivity` used the same PID and logged one process-wide DAT initialization.
- The installed APK reported `16000 Hz mono PCM16 · built-in mic · 3200 buffer frames · 1600 samples per read`. Diagnostics showed a note readback completing on turn 2 and a new recorded final on turn 3. The network was active during that observation, so it verifies recorder configuration and rearm on the handset. The offline command gate still requires the developer’s observed results.

### Indian English model comparison

Ran both models locally on the same 14 published Indian-accent clips from Yang et al. The set contains 12 UTD-4Accents clips and two L2-ARCTIC clips from speaker TNI, totaling 110 reference words. The benchmark used Vosk Windows 0.3.45 with CPython 3.11.18, normalized both inputs to 16 kHz PCM16 mono and fed 100 ms chunks. The first WAV reader rejected float-encoded input, so the completed run used SoundFile for decoding. Word error counts use case-insensitive word edit distance. The 36 MB Indian English archive was 37,573,330 bytes with SHA-256 `20663dcac4d5cb783a579c54d98339344a688e4ec6e1b4a4b059fd1235454cc7`. [Public audio and reference words](https://mu-y.github.io/speech_samples/mdd_IS22/), [Vosk models and Apache 2.0 licensing](https://alphacephei.com/vosk/models)

| Model | Word errors | WER | Exact clips |
| --- | --- | --- | --- |
| `vosk-model-small-en-us-0.15` | 19 / 110 | 17.3% | 4 / 14 |
| `vosk-model-small-en-in-0.4` | 16 / 110 | 14.5% | 4 / 14 |

The Indian English candidate removed three word edits on this set and tied on exact clips. The recordings are read speech with different wording and recording conditions from the inspection. The app retains the bundled model pending a same-audio comparison on consented FieldCapture commands and notes. The bundled US model’s grammar probe reported that `subfloor` is outside its vocabulary, so the surface list offers `sub floor`. No note words are rewritten from the observed failures.

The same 14 clips, played into each final slot decoder offline as PCM, produced `[unk]` on all 14 and zero exact room or surface candidates. The set contains unrelated speech and does not estimate false acceptance in the field. The app also requires a prior open-vocabulary damage intent and an independent confirmation before a constrained proposal can save an image.

To reproduce the comparison, use Python 3.11 with `vosk==0.3.45`, `soundfile==0.13.1`, and `numpy==2.4.2`. Download the 14 corresponding WAVs from the authors’ sample page and create a local JSON array with `wav` and `reference` keys for each clip. Download and extract both model archives from the Vosk model list. Run `python evaluation/voice_benchmark.py manifest.json vosk-model-small-en-us-0.15 vosk-model-small-en-in-0.4`. Keep the WAVs and the detailed JSON output local. The same tool accepts a manifest of consented command and note recordings for a task-specific comparison.

### Phase 3 guided voice retest

1. Open the installed FieldCapture APK, create a clean test job, and start the DAT mock preview with a permitted rear-camera view. Set the media volume so readbacks are audible. Turn off both Wi-Fi and mobile data. USB ADB `adb shell dumpsys connectivity` should show `Active default network: none`.
2. Open **Voice diagnostics** and tap **Start voice**. Wait for **Listening for a command** and a new microphone turn. Record the PCM and route line. Aim at a permitted nameplate and say `capture nameplate`. Check exactly one genuine image and the audible save response.
3. Say `capture damage kitchen north wall`. If the app asks for a slot, say only the requested value, such as `kitchen` or `north wall`. Verify the room and surface in the readback. Say `confirm damage` or `confirm` only if both are right, or `cancel` if a value is wrong. If the first command is unrecognized, try `damage photo` and record both outcomes. Test `capture damage` alone and confirm that it asks for a room without saving. Record the **Final**, **Grammar suggestion**, **Parser**, and **Feedback** lines after any failure.
4. Say `note subfloor soft by the cabinet`. Listen to the readback. If a word is wrong, say `repeat note` or `repeat`, wait for the dictation prompt and next mic turn, then speak only the observation. Say `save note` or `save` when the wording is correct. You can also start with `note` alone and wait for the same dictation prompt. In Review, confirm one note with the approved wording. Export JSON and check `original_transcript` against the accepted final.
5. Say an unrelated sentence and confirm that the record count stays the same. Start a damage clarification and give an unrelated reply or say `cancel`; check that it never writes an image before confirmation. After any reply, wait five seconds to confirm the mic reopens once without an echo-triggered record. Repeat one successful command intentionally, then restart the app while offline and review the saved evidence. Restore the original radio settings.

Phase 3 remains open pending correct nameplate, damage and note results from real offline speech on this build.

### Same-phone offline model comparison

The developer reported that the guided US-model retest returned unrecognized commands for every attempted command. During that offline session the diagnostics showed finals including `captured nameplate`, `a german name plate` and `abdul nameplate`. The model still corrupted command prefixes before the location dialogue could start. The comparison build treats only the exact past-tense `captured nameplate` variant as a proposed nameplate capture. `confirm photo` is required for that proposal. The other observed variants remain unrecognized.

The comparison build presents the candidate beside the default in debug diagnostics. Both receive the same 16 kHz mono PCM from the phone. The candidate’s published archive config uses 8 kHz features, and Vosk enables downsampling for that feature pipeline. Its dynamic room and surface graphs loaded locally with all 17 room and 22 surface phrases plus `[unk]`. [Vosk model frontend](https://github.com/alphacep/vosk-api/blob/master/src/model.cc)

Ran `gradlew.bat --offline --no-daemon --max-workers=2 :app:testDebugUnitTest :app:assembleDebug`. The comparison build succeeded in `3m 31s` with 13 tasks executed and 33 up to date. All 28 JVM tests passed. Verified both model archives in the debug APK and installed it with `adb install -r`. Its SHA-256 is `24cd415a217e9976007a3f5c23c54344122648897c0fb4a0c9bbc7c5b19c697a`. The three on-device storage tests also passed against this installed APK. Diagnostics showed both model choices and defaulted to US English. The developer has the offline handset for live retest.

During the follow-up the handset confirmed `Active default network: none` while the diagnostics showed Indian English using 16 kHz mono PCM16 from the built-in mic. The candidate returned `note out by the cabinet`, played the note readback, and recorded the next turn. This exercises real offline audio input and rearm. The observed readback still needed correction so this does not establish a successful note walkthrough.

Keep the phone offline and use two clean test jobs on the same handset. In **Voice diagnostics** select **US English** while paused, then perform the three original commands and the unrelated-speech check above. Record the final, any slot proposals, feedback, and whether the right record was saved. Tap **Stop voice**, select **Indian English**, and repeat with the same speaker, mic position, noise level and wording. Wait until the microphone turn advances after each reply. Repeat the comparison for `damage photo` and a differently phrased note if needed. Keep confirmed evidence in its own test job for each model. Report both sets of results, including the final transcript for any failed attempt, before choosing a default.

### Guarded command and note-draft follow-up

On the offline comparison build the developer reported the same issues. Indian English diagnostics showed `flora soft by the cabinet` and `captured` while an earlier note draft was pending. The old dialogue repeated the draft text for both replies. That confirmed a dialogue recovery issue alongside the ASR errors.

With the new dialogue, “repeat note” opens an unrestricted dictation turn and a recognized new command clears the draft. A first unclear reply gives a short instruction and a second clears it. The new top-level grammar generates proposals for known command phrases, apart from the unrestricted decoder. A proposal needs a corroborating command word in the unrestricted final, and a negated or `[unk]`-marked result is ineligible. Captures proposed by the grammar still require a separate “confirm” or its specific form. The microphone remains closed during feedback. [D30](DECISIONS.md)

On the same 14 unrelated public clips the complete command grammar returned zero exact permitted commands for either model. The US decoder marked 14 finals with `[unk]` and the Indian English decoder marked two. This small negative test does not measure the field false-accept rate. Regression cases also exercise the open-transcript guard, confirmation, the actual stale-draft replies, and unrestricted replacement dictation.

`gradlew.bat --offline --no-daemon --max-workers=2 :app:testDebugUnitTest :app:assembleDebug` returned `BUILD SUCCESSFUL in 2m 30s`, with 11 tasks executed and 35 up to date. All 30 JVM tests passed. `adb install -r` and the activity launch succeeded. The APK’s SHA-256 is `2ae1d9aa4fd5f83e7a30bf43e83dfc315aa03d4990612ef4836a664bfff69692`. The latest live offline verification remains open for all three commands.

### Phase 3 native ASR trial

- ADB identified Google Android System Intelligence as the phone’s configured on-device recognition service. With Wi-Fi and mobile data off and `Active default network: none`, the instrumented probe returned `isOnDeviceRecognitionAvailable=true`. Android reported `en-GB` as its only installed English model. It reported `en-US` and `en-IN` as supported for download and no pending languages. The same device run returned `OK (4 tests)`, including the three storage tests. [Android SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer)
- Added **Android on-device** as a diagnostic selection. It calls `createOnDeviceSpeechRecognizer`, chooses an installed English locale when Android reports the inventory, and uses finite listening turns. The microphone session is destroyed before the app parses a final and plays feedback. No-match and speech timeouts start a fresh turn. Other service errors are visible and the user can stop voice to select Vosk. Diagnostics time listening readiness to final, which includes time spent speaking. Command parsing, handlers, DAT and storage use the same path as before. [D31](DECISIONS.md)
- The installed-English build returned Android error 11, `ERROR_SERVER_DISCONNECTED`, before the listening-ready callback. The handset reproduced it with no default network and again with the default network active. The microphone-turn count stayed at zero and no final transcript arrived in either run. Vosk remains the default. [Android error codes](https://developer.android.com/reference/android/speech/SpeechRecognizer#ERROR_SERVER_DISCONNECTED)
- Reusing one recognizer for the support check and the first listen resolved the startup symptom on the next offline run. With both radios off the provider reported `Android on-device recognition · en-GB`. Three successive microphone turns reached ready during the silent test, and Android reported `RECORD_AUDIO` running. This establishes offline startup and idle rearm. It supplies no accuracy, end-to-end command or post-TTS measurements.
- Final build command `gradlew.bat --offline --no-daemon --max-workers=2 :app:testDebugUnitTest :app:assembleDebug` returned `BUILD SUCCESSFUL in 2m 42s`. All 30 JVM tests passed. `adb install -r` succeeded. The installed APK SHA-256 is `d5b9c9d5b3934671666d577c4fdc2bf0ab81fc92abfcac88c883cf2777f51b5a`.
- A live offline handset run returned `Capture damage kitchen north wall` with the expected two slots. The first trial reported camera unavailable at 4,511 ms from ready to final. With the DAT preview active, the repeat returned the same words at 5,162 ms and reported `Image saved`. The recognizer advanced to a newer listening turn after both spoken replies. Ready-to-final includes time spent speaking and waiting, so these values are not matched recognizer runtime measurements.
- A separate live guided attempt reached the expected `kitchen` and `north wall` slots. `Confirm damage` returned after 1,925 ms from ready to final, followed by `Image saved` and a renewed listening turn. Android still reported no default network.
- During the same offline trial, a free-form note was read back and the next turn returned `Save note`. FieldCapture reported `Observation saved` and rearmed. The observation wording differed from the prescribed comparison phrase, so this verifies the live note-save lifecycle without furnishing a matched accuracy sample.

**Whisper.cpp fallback feasibility.** Upstream includes an Android sample. The handset reports `arm64-v8a`. Upstream lists Tiny at 75 MiB on disk and about 273 MB of memory, and Base at 142 MiB and about 388 MB. Quantization can reduce model size. This is a plausible offline candidate, with separate VAD, JNI lifecycle and on-device timing work for a hands-free rollout. No Whisper library, model or NDK was installed for this trial, and audio quality and latency were not measured. [Upstream Android example and model footprint](https://github.com/ggml-org/whisper.cpp)

For a live trial, keep Wi-Fi and mobile data off, start the DAT preview in a test job, and open **Voice diagnostics**. Select **Android on-device** while paused, tap **Start voice**, and wait for the locale and mic turn. Say `capture nameplate`, `capture damage kitchen north wall`, and `note subfloor soft by the cabinet`. Wait for each reply and the next microphone turn. Confirm a damage proposal or save the note only after a correct readback. Repeat using **US English** and **Indian English** with the same wording and conditions. Capture the final, latency, parser decision, feedback, and review count per attempt. A matched-audio accuracy comparison requires the same consented clips for each provider.

### Phase 3 finalization

- The developer requested Phase 3 closeout following manual verification. The documented phone evidence includes the earlier Vosk live nameplate pass and the Android native offline DAT damage captures and confirmed note save. In the native trial the microphone rearmed after spoken feedback. Ready-to-final measurements were 4,511 ms for the damage request with the camera unavailable, 5,162 ms for the successful direct capture, and 1,925 ms for the guided damage confirmation. These samples include human speech and waiting time. No matched native-versus-Vosk accuracy or latency benchmark was run.
- **Automatic** now prefers Android’s on-device recognizer when Android 13 or newer reports a compatible installed English model. The Android 16 test handset had `en-GB` installed. Automatic uses bundled US English Vosk if the service or installed model is unavailable or native initialization still fails after one retry. Manual provider choices remain in **Voice diagnostics**, along with the active recognizer and any automatic fallback reason. A failure after native becomes ready is reported in the active session without switching providers.
- The bundled Vosk 0.3.75 path still runs with a 16 kHz mono phone microphone and a 41,205,931-byte Apache 2.0 US English model. Live Vosk testing misheard some damage commands and trade terms, including “subfloor.” The optional Indian English model remains selectable when bundled in debug. The existing dialect sample did not measure accuracy on the required commands or compare against Android native.
- `gradlew.bat --offline --no-daemon --max-workers=2 :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest` succeeded in 3m 13s. All 37 JVM tests passed, including seven new provider routing tests. Both Vosk model archives were present in the final debug APK. `adb install -r` installed it on the CPH2717 (Android 16, API 36). The installed and local APKs matched SHA-256 `a9923ec5fe2d68b0f8f93b5b60897c029a8aa75da289b8627265bc72c30dee5b`.
- The final device run passed four instrumentation tests with the phone’s network settings left as found. The native support probe again reported `en-GB` as the only installed English model, and all three Room and evidence persistence tests passed. This run checked model availability and storage. The earlier walkthrough supplies the actual offline microphone and feedback evidence.

**Repeatable phone check.** With a test job open and fresh DAT preview visible, disable Wi-Fi and mobile data. In **Voice diagnostics**, choose **Automatic** while paused and start voice. Wait for the active recognizer and microphone turn. Speak the three commands in the [walkthrough](#phase-3-offline-walkthrough), confirm the note only after a correct readback, and wait for the next microphone turn after each spoken reply. Check the new images, room, surface and note in Review after reopening the app. Use **US English** in diagnostics if you need to check the bundled fallback path explicitly.

Phase 4 is the next gate, pending approval. It covers bounded fresh-frame selection, local quality checks, spoken retakes and preservation of the accepted original evidence. Suggested commit `feat: finalize offline hands-free voice commands`.

## Phase 4 — offline image quality and retakes

- Both touch and voice use the same capture operation. It collects up to three distinct new frames in a 450 ms window, ranks candidates by fewest failure reasons and then highest Laplacian variance, and verifies the selected frame’s age and DAT generation again before saving. Accepted PNGs keep their original dimensions and existing hash and outbox semantics. A rejected frame creates no capture, evidence or outbox entry. Debug builds keep up to 100 separate app-private rejection reports with metrics and DAT provenance. They omit rejected images.
- `ImageQualityAnalyzer` is independent of Android UI, voice and storage. It evaluates 8-bit luma at an aspect-preserving long edge capped at 320 px. Dark pixels have luma ≤35 and bright pixels ≥245. Nameplate candidates passing photometry also use the bundled Latin ML Kit text recognizer 16.0.1 for line count, median text height, line-box area coverage and proximity to frame edges. OCR input is capped at 960 px, and text content is discarded. Damage uses photometry only. It cannot judge whether the damage itself is fully in frame. [Bundled ML Kit text recognition](https://developers.google.com/ml-kit/vision/text-recognition/v2/android)
- Manual rejection shows and speaks the first actionable reason. A voice rejection offers “retake” or “cancel,” with room and surface carried forward for the redo. The 30-second reply window begins when the mic reopens. Capture success is announced after local storage commits.
- The first compile found an untyped OCR coroutine result. After specifying the result type, `gradlew.bat --offline --no-daemon --max-workers=2 :app:assembleDebug :app:assembleDebugAndroidTest :app:testDebugUnitTest` succeeded in 5m 35s. All 42 JVM tests passed. The debug APK installed on the connected CPH2717 (Android 16, API 36) and matched the local SHA-256 `c5dfa1daad1db12f6daa3fcf226e50d462b2d188ebc516023c966908f3dd07ff`. The universal debug APK is 229,519,069 bytes, an increase of 46,257,899 bytes from Phase 3 with OCR model assets and native libraries for four ABIs.
- With Wi-Fi and mobile data both at `0` and `Active default network: none`, instrumentation returned `OK (6 tests)`. Bundled OCR detected three centered Latin lines in a generated bitmap fixture on the handset. Four Room and evidence tests passed, including quality metadata after database reopen and no outbox entry on rejection. The native support probe still detected `en-GB`. Restored the original radio settings after the run.

### Initial threshold profiles

| Metric | Nameplate | Damage |
| --- | ---: | ---: |
| Minimum Laplacian variance | 100 | 45 |
| Minimum mean luma | 45 | 40 |
| Maximum dark pixel ratio | 0.70 | 0.75 |
| Maximum bright pixel ratio | 0.35 | 0.50 |
| Minimum OCR lines | 2 | — |
| Minimum median OCR line height / image height | 0.025 | — |
| Minimum summed OCR line box area / frame area | 0.030 | — |
| Maximum fraction of detected lines within 2% of an edge | 0 | — |

The nameplate sharpness and luminance start from the architecture hypotheses. The lower damage cutoffs account for smoother surfaces. The clip limits allow some highlights and shadows while rejecting large saturated or dark regions. The OCR thresholds prefer multiple readable lines with a margin. These are provisional thresholds configured in `QualityThresholds`. Smooth damage can resemble blur, unrelated text can satisfy the nameplate checks, and partially cropped text can escape OCR edge checks. The framing score is a geometry heuristic. Single-line plates may be rejected.

### Developer walkthrough results

Phase 4 implementation is complete, with partial manual verification on the installed APK. These are the developer’s observations.

| Attempt | Observed result |
| --- | --- |
| Clear washing machine nameplate | Image saved. |
| Partially visible nameplate | “Nameplate text is too small. Move closer.” Review stayed at 1. |
| Motion-blurred image | “Image lacks sharp detail. Hold still and let the camera focus. Say retake when ready, or cancel.” |
| Hands-free retake | Two further text-size rejections. Moving the phone very close led to a successful hands-free retake. |
| Normal damage view | Image saved. |

The retake sequence confirms that listening resumed and accepted a spoken retry. Low light, overexposure and a damage rejection followed by a retake were deferred. The stale-frame scenario and full quality calibration remain open.

### Walkthrough metrics and threshold decision

Read the stored capture and rejection reports from the same job on the phone. All nine records identify `meta_dat_mock`. The accepted images are 480 × 640. The reported median line heights below are percentages of image height, coverage is summed OCR line-box area as a percentage of frame area, and edge is the percentage of detected lines near an edge. Times are IST on 28 November 2026.

| Time | Result | Laplacian variance | Median line height | Coverage | Edge |
| --- | --- | ---: | ---: | ---: | ---: |
| 19:40:55 | Clear nameplate accepted | 629.47 | 2.97% | 7.73% | 0% |
| 19:43:11 | Text height, coverage and edge failed | 300.26 | 1.56% | 1.18% | 83.33% |
| 19:44:24 | Text height and edge failed | 561.60 | 1.41% | 3.71% | 81.82% |
| 19:48:29 | Blur rejection | 51.48 | — | — | — |
| 19:51:16 | Blur rejection | 15.90 | — | — | — |
| 19:51:33 | Text height alone failed | 1,212.72 | 1.95% | 7.83% | 0% |
| 19:51:45 | Text height and edge failed | 1,375.68 | 2.11% | 8.97% | 12.50% |
| 19:51:56 | Close nameplate retake accepted | 1,062.25 | 3.05% | 15.65% | 0% |
| 19:54:54 | Normal damage accepted | 279.93 | — | — | — |

The 2.5% median height cutoff was decisive on one sharp, centered attempt with 14 detected lines. The other three text-size rejections would still fail the coverage or edge checks if the height cutoff were relaxed. The first actionable prompt can therefore mention text size while the report also contains an edge failure. The sole height-only reject warrants checking readability around the cutoff. The debug journal keeps metrics without rejected PNGs, so the small text cannot be independently judged for legibility. Both accepted nameplates cleared the cutoff. Keep the threshold unchanged and provisional. Calibrate on new permitted near-cutoff examples with a manual per-field readability label and original frames, grouped by physical label. A single label and this walkthrough cannot establish the false-reject rate.

Preserved the three accepted PNGs and six raw rejection reports with a manifest under the Git-ignored `private-media/phase4-development/2026-11-28-walkthrough/` directory. The extracted PNG byte sizes, dimensions, and SHA-256 hashes matched the Room evidence records. These are development samples. Keep the same physical scenes out of the held-out dataset and keep the files private.

### Phone verification and development calibration

1. Keep the phone offline with Wi-Fi and mobile data off. Open a dedicated development job and use **Enable mock → Register → Pair mock glasses → Power on → Use rear camera**. Grant DAT camera access if prompted. Start the preview and wait for fresh frames. Use a permitted real appliance label and a permitted textured damage scene.
2. Record the starting **Review** count. Tap **Capture nameplate** on a dim or badly framed view. Verify actionable text and audible guidance, and check that the count does not change. Repeat on a centered, readable label to confirm one durable image.
3. Start voice and wait for **Listening**. Aim at the permitted damage scene in low light and say “capture damage kitchen north wall.” Hear the retake guidance. Check that diagnostics advances the microphone turn without executing a command from the app’s feedback. Improve the light and say “retake” after listening resumes. Review exactly one new damage image with the original metadata. Reopen the app and verify the accepted images, JSON quality checks and pending counts.
4. Capture labeled development examples for sharp, motion-blurred, dark, overexposed and clipped or distant nameplate views and a smooth damage surface. Write down expected usability, scene group, capture type, time, and observed result before reading the scores. Accepted reports are in job JSON. Debug rejected reports are available with `adb shell run-as com.conzo.fieldcapture ls files/quality-rejections` and `adb exec-out run-as com.conzo.fieldcapture cat files/quality-rejections/<filename>`. Keep this development log and any approved media separate from held-out evaluation scenes. Tune cutoffs from labeled development false accepts and false rejects and freeze the resulting version before held-out evaluation.
5. Pause the DAT preview for more than three seconds and speak an image command. Verify the camera-unavailable prompt and unchanged Review count. Resume preview and verify capture recovers on a fresh frame.

The completed local gate and the saved nameplate and damage captures are ready for Phase 5 extraction work when approved. The remaining quality checks and threshold calibration carry forward. Suggested commit `feat: add offline capture quality and spoken retakes`.
