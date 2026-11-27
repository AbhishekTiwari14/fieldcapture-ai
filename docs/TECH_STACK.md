# Technology selection and verification

All dependencies below are proposed until the relevant phase tests them. Do not install blindly or assume current main matches DAT 1.0.x. Choose supported stable versions, lock them, and record source links/commit/tag and exact dependency versions in SDK_FEASIBILITY.md and build files.

| Layer | Choice | Reason / fallback |
|---|---|---|
| Platform | Native Android Kotlin, Jetpack Compose | Official DAT Android SDK; fewer bridging risks than React Native; physical Android phone available. |
| Wearable | Meta DAT 1.0.1 preferred + MockDeviceKit | Brief asks DAT 1.0; use exact released 1.0.x artifact and compatible reference. Check whether registration/mock flows need client ID/token/developer mode and what real input options exist. |
| Build | Gradle wrapper, compatible JDK, SDK platform | Existing Java 25 + Gradle 9.6 works for smoke app, not automatically compatible with Meta sample. Use compatible JDK (e.g. 17/21 if required) rather than speculative upgrades. |
| Voice | Verified DAT speech path or phone mic + Vosk small English model | Offline, free-form notes, explicit fallback reason. Verify model assets/licensing and actual audio source. Android on-device recognizer only if offline availability and listening UX verified. |
| Feedback | Android TTS | Short spoken retakes/acknowledgements; test offline voice availability. |
| Quality/OCR | Kotlin lightweight grayscale metrics + bundled ML Kit text recognition | On-device fast checks; bundled OCR to avoid first-use model download offline. Avoid OpenCV unless necessary. |
| Android storage/sync | Room + private files + WorkManager | Durable local outbox, unique work, network constraints. |
| Backend | Python 3.11, FastAPI, Pydantic, SQLite, private evidence files | Familiar stack, simple single-process persistent worker. Use pinned requirements, no heavy inference locally. |
| AI | Gemini multimodal structured output, lightweight Flash-family candidate | Benchmark availability, schema support, quota, cost, latency, serial exact match. Candidate Gemini 3.1 Flash-Lite if available; use actual supported model ID. Provider interface permits alternative compatible model; no paid usage without approval. |
| Tests/eval | Kotlin/JUnit, targeted Android tests, pytest, Python scripts | Reproducible real dataset and failure drill. No invented metrics. |
| Distribution | GitHub source, optional signed demo APK, local backend first | No Play Store requirement. Optional hosted service only after core, with durable storage and security. |

## Official sources and inspirations to verify
- Meta developer docs: https://wearables.developer.meta.com/
- Official Android repo / version history / sample / coding skills: https://github.com/meta/meta-wearables-dat-android (inspect tags/releases, commit, license, matching CameraAccess; do not rely on current main). If available, use official coding skills. MCP optional, not necessary.
- Android tools: https://developer.android.com/studio ; https://developer.android.com/studio/run/device ; Gradle/JDK matrix https://docs.gradle.org/current/userguide/compatibility.html
- Kotlin: https://kotlinlang.org/docs/kotlin-tour-welcome.html ; Android coroutine docs https://developer.android.com/kotlin/coroutines
- ML Kit https://developers.google.com/ml-kit/vision/text-recognition/v2/android ; Room https://developer.android.com/training/data-storage/room ; WorkManager https://developer.android.com/topic/libraries/architecture/workmanager
- Vosk reference https://github.com/alphacep/vosk-android-demo ; model/license https://alphacephei.com/vosk/models
- Gemini models/pricing/quota https://ai.google.dev/gemini-api/docs/models ; https://ai.google.dev/gemini-api/docs/pricing ; https://ai.google.dev/gemini-api/docs/rate-limits
- Potential inspirations from planning discussion: VisionClaw (https://github.com/Intent-Lab/VisionClaw), GemGlasses (https://github.com/lpecom/GemGlasses), CompanyCam (https://companycam.com/), magicplan (https://www.magicplan.app/). Check availability, versions and licenses before using anything. Inspiration only; do not clone a whole inspection product. The official sample is the primary reference.

## Cost and hosting
Target ₹0: existing phone/laptop, mock glasses, free SDK/tools, on-device speech/OCR, local backend, free AI tier if available. No model price or quota guaranteed. Record actual provider model, usage metadata (input/output incl thinking if billed), price source/date, attempts, free-tier actual cash cost and equivalent paid list-price cost. Formula: sum(billable units × applicable unit price) across all calls per job, including retries. Track hosting separately; keep receipts if any paid spend approved. Brief ceiling $50 for APIs/parts. Free provider data policy must be checked; send only permitted, non-sensitive frames.

Local setup: FastAPI on laptop; ADB reverse or same LAN for Android connection. Use debug-only HTTP config for local host. Test offline via real unreachable endpoint/network; USB reverse can survive Wi-Fi loss. Optional cloud candidate Render or similar + durable DB/object storage (e.g. Supabase), never rely on ephemeral disk for accepted evidence; validate free tier, authentication, HTTPS, costs and cold start first. Do not migrate simply to add deployment polish. APK may require mock build and registration configuration; verify before promising easy reviewer install.
