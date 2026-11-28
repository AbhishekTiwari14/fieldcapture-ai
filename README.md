# FieldCapture
Hands-free field inspection prototype for Meta AI glasses using DAT 1.0.x and MockDeviceKit. Designed to turn voice-directed evidence capture into reviewable structured job records and draft estimate items.

**Status.** The Android app saves quality-checked DAT images and notes locally. WorkManager delivers saved observations to a configured FastAPI backend when connectivity is available. Review and job JSON show upload state, extraction results and draft estimates. [Verification results](docs/PROGRESS.md)

## Developer start
Open `android/` in Android Studio with JDK 17 and Android SDK 36. From that directory, download the model once and build with PowerShell. Gradle checks the archive SHA-256 and packages it in the APK, so the phone can install the speech model on first use while offline.

```powershell
curl.exe --fail --location --output app/src/main/assets/vosk-model-small-en-us-0.15.zip https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Run the storage integration tests on a connected Android phone with `gradlew.bat :app:connectedDebugAndroidTest`. [Phone verification](docs/PROGRESS.md), [Pinned Meta sample](https://github.com/meta/meta-wearables-dat-android/tree/f4371bc9f90249d51eb07d7f8a61e8d829294f16/samples/CameraAccess)

For an optional same-phone English model comparison, download the candidate into the debug assets before building. The regular build requires only the US English model. Each **Voice diagnostics** entry identifies the model that produced it.

```powershell
New-Item -ItemType Directory -Force app/src/debug/assets
curl.exe --fail --location --output app/src/debug/assets/vosk-model-small-en-in-0.4.zip https://alphacephei.com/vosk/models/vosk-model-small-en-in-0.4.zip
.\gradlew.bat :app:assembleDebug
```

## Manual inspection

1. Open FieldCapture and choose **Create job**. In the job workspace, allow Nearby devices, then choose **Enable mock**, **Register**, **Pair mock glasses** and **Power on**.
2. Allow phone camera access and choose **Use rear camera**. Choose **Grant next DAT request**, tap **Request DAT camera**, then tap **Start**. Once the live preview shows fresh frames, use **Capture nameplate** or **Capture damage**. Enter the room and surface for damage. **Add note** also works with the camera stopped.
3. Use **Review** to inspect saved records and open each saved image. Review also provides job rename and delete actions. After restarting the app, reopen the job from **All jobs**.
4. Choose **Export JSON** and save the document through Android’s file picker. Schema 1.0 includes capture IDs, capture times, image dimensions and checksums, and app-relative evidence paths. PNGs remain in private storage. Use **Review** to open them. Pending extraction fields are null, image quality reads `NOT_ASSESSED`, and draft items are empty.

## Hands-free inspection

Set up the job and DAT preview as above. Tap **Start voice**, allow microphone access and wait for **Listening for a command**. Speak each command as one utterance and wait for the spoken result before the next command. Use **Stop voice** when the walkthrough ends.

| Say | Saved observation |
| --- | --- |
| “Capture nameplate” | A fresh DAT image |
| “Capture damage kitchen north wall” | A fresh DAT image with room `kitchen` and surface `north wall` |
| “Note, subfloor soft by the cabinet” | The observation text after you say “save note” |

Common room and surface names such as `kitchen` and `north wall` work without a delimiter. For other locations, say “on” between the room and surface, as in “capture damage kitchen on the backsplash behind the sink.” If the app hears a damage request with an unclear location, say the requested room or surface by itself. After the location readback, say “confirm damage” when both values are right or “cancel” to start over. “Damage photo” starts the same guided capture. If the camera drops, voice stays active for notes and asks for a fresh view on image commands. Returning from the background resumes voice for the same job. The manual controls remain available in the workspace.

The app reads spoken notes back before saving. Say “save note” to accept the wording, “repeat note” to open an unrestricted dictation turn, or “cancel” to discard the draft. You can also start with “note” and dictate after the prompt. A new recognized command clears an unsaved draft. Confirmed notes retain the recognizer’s original final transcript in `original_transcript` in job JSON.

Open **Voice diagnostics** to see the selected and active provider, the native language or Vosk mic format and route, partial and final transcripts, parser decisions and feedback. A Vosk grammar suggestion needs a matching command word in the open transcript. Proposed captures require a separate “confirm” or the specific phrase in the readback. The microphone turn advances when a new turn is ready. Rejected transcripts stay in memory for the open job and clear when you leave it. [Offline walkthrough](docs/PROGRESS.md#phase-3-finalization)

**Automatic** is the default. It uses Android on-device recognition when the device exposes the service and Android 13 or newer confirms an installed offline English model. Install the speech recognition language pack while connected if your phone provides that option. The tested Android 16 phone already had `en-GB`. If Android cannot verify an installed English model or native startup still fails after a retry, the app opens bundled **US English** Vosk and shows the reason in diagnostics. The app requests only Android’s on-device service.

Stop voice to select **Android on-device**, **US English** Vosk or **Indian English** Vosk if the optional debug asset is bundled. A manual selection reports errors for that provider directly. If the app hears “captured nameplate,” say “confirm photo” after its readback or “cancel.” Diagnostics show elapsed time from microphone readiness to the final transcript, including the time spent speaking. Live offline testing produced a fresh DAT damage image and a confirmed note through Android recognition. [Android SpeechRecognizer](https://developer.android.com/reference/android/speech/SpeechRecognizer), [Native trial results and timings](docs/PROGRESS.md#phase-3-native-asr-trial)

Android needs an installed offline English text-to-speech voice. If the app asks for one, use Android’s **Text-to-speech output** settings to install English voice data while connected, then tap **Retry voice**. The app uses a foreground microphone session, so setup, backgrounding, and starting a new job interrupt listening. Voice resumes after feedback ends. [Android voice API](https://developer.android.com/reference/android/speech/tts/Voice)

The phone microphone supplies 16 kHz mono PCM to Vosk Android 0.3.75 with `vosk-model-small-en-us-0.15` (41,205,931-byte bundled archive, Apache 2.0). Vosk runs locally and provides English dictation. In live testing it passed a nameplate command but misheard damage locations and trade terms such as “subfloor.” Long pauses can end a Vosk utterance. The app keeps no audio recording. Comparative accuracy against Android native remains unmeasured. [Model and licensing](https://alphacephei.com/vosk/models), [DAT speech investigation](docs/SDK_FEASIBILITY.md)

Voice transcripts pass through `CommandParser`, which produces the same typed `JobCommand` the buttons submit. `JobViewModel` serializes job operations and `JobCommandExecutor` routes them to the DAT and store operations. `JobStore` writes the PNG first and commits its metadata and outbox entry in one Room transaction. Notes use only the database transaction. `SpokenFeedback` acknowledges the result after the save returns. Codex was used to implement and verify the Phase 2 storage and Phase 3 voice code. [Offline phone checklist](docs/PROGRESS.md#phase-3-offline-walkthrough)

Image captures check sharpness and exposure. Nameplates also need readable, well-positioned text according to the bundled offline recognizer. After a spoken rejection, correct the issue and say “retake” when the mic resumes, or say “cancel.” A successful damage retake uses the same room and surface. Saved images include the checks and thresholds in job JSON. The current thresholds are provisional pending labeled development captures. [Thresholds and walkthrough](docs/PROGRESS.md#phase-4--offline-image-quality-and-retakes)

## Extraction and draft estimates

From the project root on Windows, with Python 3.12 installed:

```powershell
python -m venv .venv
.venv\Scripts\python.exe -m pip install -r backend/requirements.txt
.venv\Scripts\python.exe -m uvicorn backend.app.main:from_env --factory --host 127.0.0.1 --port 8000
```

Configure `GEMINI_API_KEY` in the Git-ignored `.env` using `.env.example` as a template. Set `FIELDCAPTURE_FREE_TIER_CONFIRMED=true` only for a billing-disabled project and evidence approved for Google's free-tier processing. The provider is disabled without both values. The default is `gemini-3.5-flash-lite`, selected on the three-image development run. The backend accepts explicit local requests, and its SQLite file defaults to `runtime/fieldcapture.sqlite3`. [Gemini pricing and data-use terms](https://ai.google.dev/gemini-api/docs/pricing)

For USB debugging, run `adb reverse tcp:8000 tcp:8000` while Android has a network connection. The app queues existing pending observations and new captures automatically. Review shows upload and extraction separately, along with values, evidence provenance and uncalibrated confidence. Use **Retry synchronization** or **Retry extraction** on the relevant failed item. **Export JSON** includes the original observation, optional OCR lines, results and draft items with unknown quantities. Original evidence remains on the phone.

The local contract uses `PUT /v1/jobs/{job_id}/captures/{capture_id}` to durably accept the original payload, `POST …/extract` for independent extraction, and `GET` on the capture URL to read the current result. A replay with the same original evidence is idempotent. Reusing a capture ID for a different original returns HTTP 409. The debug APK permits HTTP only to loopback. Keep the development API bound to localhost. Enable cloud inference only for evidence approved for the configured provider.

## Intended architecture
```mermaid
flowchart TD
    M[MockDeviceKit via Meta DAT] --> A[Android capture coordinator]
    V[Offline speech + parser] --> A
    A --> Q[On-device quality gate + OCR]
    Q -->|Retake| T[Spoken feedback]
    Q -->|Accept| L[Room + private evidence files]
    L --> W[Persistent sync worker]
    W --> B[FastAPI + durable ingestion]
    B --> E[Vision / text extraction + validation]
    E --> R[Deterministic estimate rules]
    R --> J[Reviewable job JSON]
```

## Reviewer setup and deliverables (pending)
Replace this section with tested commands and measured clean-checkout setup time, APK if available, demo link (≤5 minutes), evaluation report with dataset, one-page research memo, three actual job records, AI tool disclosure, limitations and two-week roadmap. No unverified performance claims.

## Scope
Local-first Android and Python prototype; no Play Store publication required. Hosted API optional after core passes. See [technology choices](docs/TECH_STACK.md) and [decision log](docs/DECISIONS.md).
