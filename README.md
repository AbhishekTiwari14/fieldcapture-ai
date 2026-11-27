# FieldCapture
Hands-free field inspection prototype for Meta AI glasses using DAT 1.0.x and MockDeviceKit. Designed to turn voice-directed evidence capture into reviewable structured job records and draft estimate items.

**Status.** The Android app saves manual inspection jobs, DAT nameplate and damage images, and text notes. Jobs are stored locally and can be reviewed and exported as JSON. Voice commands, quality checks, extraction, estimates and upload are later phases. [Progress](docs/PROGRESS.md)

## Developer start
Open `android/` in Android Studio with JDK 17 and Android SDK 36. From that directory, run `gradlew.bat :app:testDebugUnitTest :app:assembleDebug` on Windows. Install with `adb install -r app/build/outputs/apk/debug/app-debug.apk`. Run the storage integration tests on a connected Android phone with `gradlew.bat :app:connectedDebugAndroidTest`. [Phone verification](docs/PROGRESS.md), [Pinned Meta sample](https://github.com/meta/meta-wearables-dat-android/tree/f4371bc9f90249d51eb07d7f8a61e8d829294f16/samples/CameraAccess)

## Manual inspection

1. Open FieldCapture and choose **Create job**. In the job workspace, allow Nearby devices, then choose **Enable mock**, **Register**, **Pair mock glasses** and **Power on**.
2. Allow phone camera access and choose **Use rear camera**. Choose **Grant next DAT request**, tap **Request DAT camera**, then tap **Start**. Once the live preview shows fresh frames, use **Capture nameplate** or **Capture damage**. Enter the room and surface for damage. **Add note** also works with the camera stopped.
3. Use **Review** to inspect saved records and open each saved image. Review also provides job rename and delete actions. After restarting the app, reopen the job from **All jobs**.
4. Choose **Export JSON** and save the document through Android’s file picker. Schema 1.0 includes capture IDs, capture times, image dimensions and checksums, and app-relative evidence paths. PNGs remain in private storage. Use **Review** to open them. Pending extraction fields are null, image quality reads `NOT_ASSESSED`, and draft items are empty.

The Android UI submits typed commands to `JobViewModel`. `JobStore` writes the PNG first and commits its metadata and outbox entry in one Room transaction. Notes use only the database transaction. This Phase 2 implementation and its verification used Codex.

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
