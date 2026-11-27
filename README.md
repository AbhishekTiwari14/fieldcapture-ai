# FieldCapture
Hands-free field inspection prototype for Meta AI glasses using DAT 1.0.x and MockDeviceKit. Designed to turn voice-directed evidence capture into reviewable structured job records and draft estimate items.

**Status.** The Android diagnostic app integrates DAT 1.0.1 and MockDeviceKit. The progress log records the current build and phone verification. [Progress](docs/PROGRESS.md)

## Developer start
Open `android/` in Android Studio with JDK 17 and Android SDK 36. From that directory, run `gradlew.bat :app:testDebugUnitTest :app:assembleDebug` on Windows. The debug app provides a MockDeviceKit screen and uses the phone's rear camera after Android permission is granted. [Phone verification](docs/PROGRESS.md), [Pinned Meta sample](https://github.com/meta/meta-wearables-dat-android/tree/f4371bc9f90249d51eb07d7f8a61e8d829294f16/samples/CameraAccess)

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
