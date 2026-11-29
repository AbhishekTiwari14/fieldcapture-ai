# FieldCapture
Hands-free field inspection prototype for Meta AI glasses using DAT 1.0.x and MockDeviceKit. Designed to turn voice-directed evidence capture into reviewable structured job records and draft estimate items.

**Status.** The Android app saves quality-checked DAT images and notes locally. WorkManager delivers saved observations to a configured FastAPI backend when connectivity is available. Review and job JSON show upload state, extraction results and draft estimates. [Verification results](docs/PROGRESS.md)

**Submission.** The recorded demo runs **4:45.455**. The verified evidence ZIP contains three genuine job exports and their five original DAT images, the evaluation evidence and report, and the hardware memo. The video and ZIP are separate private submission artifacts. [Submission audit](docs/SUBMISSION_CHECKLIST.md)

## Reviewer quick start

**The target is under 10 minutes with prerequisites installed.** Use Windows PowerShell, JDK 17, Android SDK Platform 36, Build Tools 35.0.0, platform-tools on PATH, Python 3.12, and a USB-authorized Android 12 or newer phone. Android Studio can install the SDK components and accept their licenses. A cached Android verification build took 58.7 seconds, and a fresh Python environment installed from cached packages in 6.2 seconds. The full clean-checkout time, including first downloads, remains unmeasured. [Setup audit](docs/SUBMISSION_CHECKLIST.md#repository-and-setup-audit)

Clone the GitHub URL from the submission invitation and open PowerShell in the checkout. Set `JAVA_HOME` and `ANDROID_HOME` to your installed paths. Use the debug build for the MockDeviceKit controls. The DAT 1.0.1 dependencies resolve from Maven Central and require no download token. The Vosk model is required even on devices with Android on-device recognition. Gradle verifies its archive hash.

```powershell
Set-Location android
curl.exe --fail --location --output app/src/main/assets/vosk-model-small-en-us-0.15.zip https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip
if ($LASTEXITCODE -ne 0) { throw "Vosk download failed" }
.\gradlew.bat :app:assembleDebug
if ($LASTEXITCODE -ne 0) { throw "Android build failed" }
adb devices -l
adb install -r app/build/outputs/apk/debug/app-debug.apk
Set-Location ..
```

Open the app and follow **Manual inspection** below to confirm an advancing DAT preview. Follow **Extraction and draft estimates** for the local backend and optional Gemini setup. Run `cd android; .\gradlew.bat :app:testDebugUnitTest :app:connectedDebugAndroidTest` for Android tests. [Phone verification](docs/PROGRESS.md) · [Pinned Meta sample](https://github.com/meta/meta-wearables-dat-android/tree/f4371bc9f90249d51eb07d7f8a61e8d829294f16/samples/CameraAccess)

For an optional same-phone English model comparison, download the candidate into the debug assets before building. The regular build requires only the US English model. Each **Voice diagnostics** entry identifies the model that produced it.

```powershell
New-Item -ItemType Directory -Force app/src/debug/assets
curl.exe --fail --location --output app/src/debug/assets/vosk-model-small-en-in-0.4.zip https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip
.\gradlew.bat :app:assembleDebug
```

## Manual inspection

1. Open FieldCapture and choose **New job**. In **Live camera**, tap **Camera setup** beneath the preview, then open **MockDeviceKit**. Allow Nearby devices if prompted, enable the mock, then choose **Register**, **Pair mock glasses** and **Power on**.
2. Allow phone camera access and choose **Use rear camera**. Choose **Grant next DAT request**, then **Request DAT camera**. Return to the preview and tap **Start camera**. Once frames are live, use **Nameplate** or **Damage** under **Manual capture**. Enter the room and surface for damage. **Add note** also works with the camera stopped.
3. Use the **Review** tab to inspect saved records. Tap a thumbnail for the original photo or expand **Extracted fields**. Rename and delete are under **Job actions**. After restarting the app, reopen the job from **All jobs**.
4. Choose **Export JSON** and save the document through Android’s file picker. Schema 1.0 includes capture IDs, quality checks, image checksums and app-relative evidence paths. PNGs remain in private storage. Use **Review** to open them. Extracted fields and evidence-linked draft items appear as processing completes. [Export three walkthrough records](docs/WALKTHROUGH_RECORDS.md)

## Hands-free inspection

Set up the job and DAT preview as above. Tap **Start voice**, allow microphone access and wait for **Listening**. Speak each command as one utterance and wait for the spoken result before the next command. Use **Stop voice** when the walkthrough ends.

| Say | Saved observation |
| --- | --- |
| “Capture nameplate” | A fresh DAT image |
| “Capture damage kitchen north wall” | A fresh DAT image with room `kitchen` and surface `north wall` |
| “Note, subfloor soft by the cabinet” | The observation text after you say “save note” |

Common room and surface names such as `kitchen` and `north wall` work without a delimiter. For other locations, say “on” between the room and surface, as in “capture damage kitchen on the backsplash behind the sink.” If the app hears a damage request with an unclear location, say the requested room or surface by itself. After the location readback, say “confirm damage” when both values are right or “cancel” to start over. “Damage photo” starts the same guided capture. If the camera drops, voice stays active for notes and asks for a fresh view on image commands. Returning from the background resumes voice for the same job. The manual controls remain available in the workspace.

The app reads spoken notes back before saving. Say “save note” to accept the wording, “repeat note” to open an unrestricted dictation turn, or “cancel” to discard the draft. You can also start with “note” and dictate after the prompt. A new recognized command clears an unsaved draft. Confirmed notes retain the recognizer’s original final transcript in `original_transcript` in job JSON.

Open **Live camera → Inspection tools → Voice diagnostics** to see the selected and active provider, the native language or Vosk mic format and route, partial and final transcripts, parser decisions and feedback. A Vosk grammar suggestion needs a matching command word in the open transcript. Proposed captures require a separate “confirm” or the specific phrase in the readback. The microphone turn advances when a new turn is ready. Rejected transcripts stay in memory for the open job and clear when you leave it. [Offline walkthrough](docs/PROGRESS.md#phase-3-finalization)

**Automatic** is the default. It uses Android on-device recognition when the device exposes the service and Android 13 or newer confirms an installed offline English model. Install the speech recognition language pack while connected if your phone provides that option. The tested Android 16 phone already had `en-GB`. If Android cannot verify an installed English model or native startup still fails after a retry, the app opens bundled **US English** Vosk and shows the reason in diagnostics. The app requests only Android’s on-device service.

Stop voice to select **Android on-device**, **US English** Vosk or **Indian English** Vosk if the optional debug asset is bundled. A manual selection reports errors for that provider directly. If the app hears “captured nameplate,” say “confirm photo” after its readback or “cancel.” Diagnostics show elapsed time from microphone readiness to the final transcript, including the time spent speaking. Live offline testing produced a fresh DAT damage image and a confirmed note through Android recognition. [Android SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer), [Native trial results and timings](docs/PROGRESS.md#phase-3-native-asr-trial)

Android needs an installed offline English text-to-speech voice. If the app asks for one, use Android’s **Text-to-speech output** settings to install English voice data while connected, then tap **Retry voice**. The app uses a foreground microphone session, so setup, backgrounding, and starting a new job interrupt listening. Voice resumes after feedback ends. [Android voice API](https://developer.android.com/reference/android/speech/tts/Voice)

The phone microphone supplies 16 kHz mono PCM to Vosk Android 0.3.75 with `vosk-model-small-en-us-0.15` (41,205,931-byte bundled archive, Apache 2.0). Vosk runs locally and provides English dictation. In live testing it passed a nameplate command but misheard damage locations and trade terms such as “subfloor.” Long pauses can end a Vosk utterance. The app keeps no audio recording. Comparative accuracy against Android native remains unmeasured. [Model and licensing](https://alphacephei.com/vosk/models), [DAT speech investigation](docs/SDK_FEASIBILITY.md)

Voice transcripts pass through `CommandParser`, which produces the same typed `JobCommand` the buttons submit. `JobViewModel` serializes job operations and `JobCommandExecutor` routes them to the DAT and store operations. `JobStore` writes the PNG first and commits its metadata and outbox entry in one Room transaction. Notes use only the database transaction. `SpokenFeedback` acknowledges the result after the save returns. Codex was used to implement and verify the Phase 2 storage and Phase 3 voice code. [Offline phone checklist](docs/PROGRESS.md#phase-3-offline-walkthrough)

Image captures check sharpness and exposure. Nameplates also need readable, well-positioned text according to the bundled offline recognizer. After a spoken rejection, correct the issue and say “retake” when the mic resumes, or say “cancel.” A successful damage retake uses the same room and surface. Saved images include the checks and thresholds in job JSON. The test set measures the provisional gate thresholds. [Thresholds and walkthrough](docs/PROGRESS.md#phase-4--offline-image-quality-and-retakes) · [Evaluation](evaluation/REPORT.md)

## Extraction and draft estimates

From the project root on Windows, with Python 3.12 installed:

```powershell
python -m venv .venv
.venv\Scripts\python.exe -m pip install -r backend/requirements.txt -c backend/constraints-py312.txt
.venv\Scripts\python.exe -m uvicorn backend.app.main:from_env --factory --host 127.0.0.1 --port 8000
```

Configure `GEMINI_API_KEY` in the Git-ignored `.env` using `.env.example` as a template. Set `FIELDCAPTURE_FREE_TIER_CONFIRMED=true` only for a billing-disabled project and evidence approved for Google's free-tier processing. The provider is disabled without both values. The default is `gemini-3.5-flash-lite`, selected on the three-image development run. The backend accepts explicit local requests, and its SQLite file defaults to `runtime/fieldcapture.sqlite3`. [Gemini pricing and data-use terms](https://ai.google.dev/gemini-api/docs/pricing)

For USB debugging, run `adb reverse tcp:8000 tcp:8000` while Android has a network connection. The app queues existing pending observations and new captures automatically. Review shows upload and extraction separately, along with values, evidence provenance and uncalibrated confidence. Use **Retry synchronization** or **Retry extraction** on the relevant failed item. **Export JSON** includes the original observation, optional OCR lines, results and draft items with unknown quantities. Original evidence remains on the phone.

The local contract uses `PUT /v1/jobs/{job_id}/captures/{capture_id}` to durably accept the original payload, `POST …/extract` for independent extraction, and `GET` on the capture URL to read the current result. A replay with the same original evidence is idempotent. Reusing a capture ID for a different original returns HTTP 409. The debug APK permits HTTP only to loopback. Keep the development API bound to localhost. Enable cloud inference only for evidence approved for the configured provider.

## Architecture

```mermaid
flowchart TD
    M[MockDeviceKit via Meta DAT] --> A[Android capture coordinator]
    V[Offline speech + parser] --> A
    A --> Q[On-device quality gate + OCR]
    A -->|Confirmed note| L[Room + private evidence files]
    Q -->|Retake| T[Spoken feedback]
    Q -->|Accept| L[Room + private evidence files]
    Q -->|Opt-in evaluation| EV[Private development or held-out frames]
    L -->|Durable local save| T
    L --> W[Persistent sync worker]
    W --> B[FastAPI + durable ingestion]
    B -->|Durable upload acknowledgement| L
    B --> E[Vision / text extraction + validation]
    E --> R[Deterministic estimate rules]
    R --> L
    L --> J[Review and job JSON]
```

## Technology and AI tools

- Kotlin and Compose run the verified DAT 1.0.1 handset mock. Room and WorkManager separate local acceptance, durable upload and extraction.
- Android on-device recognition with bundled Vosk fallback keeps commands offline. Bundled ML Kit supplies label OCR. FastAPI and SQLite keep the prototype backend local. Gemini 3.5 Flash-Lite supplies structured suggestions, and local rules map supported observations to 12 draft codes. [Technology decisions](docs/TECH_STACK.md) · [Decision log](docs/DECISIONS.md)
- OpenAI Codex assisted with implementation, regression tests, device checks, scripts and documentation, and suggested draft values and lighting labels for some evaluation frames. The developer captured the scenes, performed the spoken trials and reviewed the reference labels against the originals. Gemini generated the evaluated extraction outputs. Inter-rater agreement was unmeasured.

## Measured usage and limitations

- The frozen test set contains **44 reviewed frames**, including **11 nameplates and 15 low-light frames**. Gate accept precision was **18/19 (94.7%)** and recall was **18/26 (69.2%)**. The gate rejected all 15 low-light frames. All **12 approved** Gemini calls completed. They reported **16,141 tokens**, **2.75 s median / 8.56 s p95** provider latency and **$0.00 estimated free-tier cost**. Seven gate-passed frames lacked cloud approval and remain unscored for extraction. [Evaluation report](evaluation/REPORT.md)
- Make and model each scored **3/3** on accepted views of a single scene-overlapping dispenser and **3/11** end to end. The gate rejected all three strictly held-out nameplates. Exact damage scores were **9/9 room**, **1/9 surface**, **0/5 visible damage type** and **2/5 rough extent**. Room and surface are technician-reported slots. Exact scoring includes target mismatches and vocabulary differences. The test had no readable serial or manufacture-date references with completed predictions, and both fields correctly abstained in all three scored cases. The report lists the five worst failures and separates development, overlapping scenes and strictly held-out scenes. [Per-field results and failures](evaluation/REPORT.md#per-field-extraction-and-abstention)
- Verified hardware is one Android 16 phone with MockDeviceKit. Physical glasses optics, microphone behavior, battery and field link recovery are open. Android speech needs a compatible installed language pack or Vosk fallback. Vosk can mishear trade words and locations.
- Nameplate OCR can disagree with vision, causing conservative abstention. Quality thresholds remain provisional. Images support visible conditions and qualitative extent. Measured area, repair scope, quantities and prices require separate evidence. Confidence is uncalibrated.
- The debug backend is local-only and unauthenticated. WorkManager can be deferred by Android. Phone sync was verified with the reverse tunnel removed during the offline leg and restored for the online leg. [Recovery results](docs/PROGRESS.md#phase-6--durable-offline-synchronization)
- Stretch goals remain incomplete. The per-image time and cost measurements establish a baseline. Whole-job cost and latency and the proposed 50% reduction were unmeasured. Marker-based area estimation was not implemented.

## Two more weeks

- **Week 1:** Recheck close-label, low-light and sync failures on fresh scenes. Run the planned five-technician glasses pilot if equipment and consent are available.
- **Week 2:** Fix the highest-impact measured failures, including any exact-text or recovery problems. Reassess confidence and retakes on untouched scenes. Verify a clean reviewer setup and retest production prerequisites for real glasses.

## Submission materials

- [One-page hardware memo](docs/HARDWARE_MEMO.md)
- [Final evaluation report](evaluation/REPORT.md) · [Collection and labeling](evaluation/COLLECTION.md)
- [Demo walkthrough plan](docs/DEMO_SCRIPT.md) · [Walkthrough export method](docs/WALKTHROUGH_RECORDS.md)
- [Assignment audit and final checklist](docs/SUBMISSION_CHECKLIST.md) · [Progress and actual verification](docs/PROGRESS.md)
