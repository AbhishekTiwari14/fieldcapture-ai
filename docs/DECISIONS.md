# Decisions, assumptions and open risks

Accepted planning direction does not establish implementation success. Status: proposed unless verified in PROGRESS or SDK_FEASIBILITY.

| ID | Decision / assumption | Reason and verification |
|---|---|---|
| D01 | Native Android Kotlin/Compose over React Native | Official native SDK, less bridging; unfamiliar Kotlin mitigated via focused learning, simple modules. |
| D02 | DAT 1.0.1 preferred | Brief DAT 1.0; patch version candidate. Verify exact tag/artifact and sample. Latest documentation may use 1.1 features. Do not silently upgrade. |
| D03 | Application pause/resume on DAT 1.0.1 | Pause closes the camera capability and clears its frame while preserving a usable DAT session. Resume attaches a new camera capability. Backgrounding releases the session and preserves the user's start/pause/stop intent in memory. Native device-reported pauses suspend the frame watchdog. |
| D04 | Genuine MockDeviceKit | No glasses required; use actual phone camera or own recorded video fed through SDK, not bypass. Mock cannot validate real optics/radio/battery/thermal/PPE. |
| D05 | Phone mic offline fallback | Brief permits if mock audio unavailable; verify real speech vs injected event; document fallback cause. Vosk candidate, bundled assets/license checked. |
| D06 | Offline-first with local quality gate | Immediate durable ACK before cloud; Room + private files + outbox, server idempotency. No claims of absolute zero loss. |
| D07 | OCR+vision with schema validation and confidence | OCR evidence and cross-checks, no hallucinated fields. Provider/model provisional until benchmark. |
| D08 | Rough size qualitative | Brief says rough size; no depth or guaranteed scale. Define relative visible-extent rubric, unknown numeric area, optional reference marker. Note interpretation openly. |
| D09 | Deterministic 12-code catalog | No external estimation system or pricing; draft review, no unsafe conclusions from image alone. |
| D10 | FastAPI + SQLite local backend | Familiar and easy to reproduce, durable storage; optional cloud only after core and with durable storage/security. |
| D11 | No agents/RAG/microservices | Predictable pipeline; complexity not justified. |
| D12 | Cost/latency stretch first | Directly measures engineering benefit; optional size second only if capacity remains. |
| D13 | Work light hardware hypothesis | Test paired illumination and revise if unsupported; no real glasses performance claims. |
| D14 | Initial setup and post-job review may use phone | Walkthrough normal captures hands-free. Lifecycle/debug controls can be tapped for testing and labelled. Screen-on foreground baseline; document limitations. |
| D15 | User supplies real data and ground truth | No fake demo/evaluation; test fixtures only isolated. No people/property without permission. |
| D16 | Target zero spend | $50 brief cap, receipts if approved; no billing/paid services without approval. |
| D17 | Local brief ignored by Git | Original unchanged and text reference available to Codex locally. Publish only with permission; requirements and architecture can be committed. |
| D18 | Monorepo and scoped agent tasks | Clear module boundaries, incremental commits, reviewable and live-change friendly. |
| D19 | Detect stale frames from monotonic arrival time | The app watches for 3 seconds without a new DAT frame and checks frame age again at capture. Recovery waits for the old session to stop and makes at most three automatic attempts, with 1, 2 and 4 second backoff. Three seconds of fresh frames restore the budget. A failed recovery offers an explicit retry. Thresholds are initial integration settings. |
| D20 | Room rows and private PNG evidence | Room 2.8.4 uses a versioned database with foreign keys for jobs, captures and the outbox. Synchronized PNG writes and atomic rename precede the capture and outbox transaction. Startup removes orphan files and reads surface absent or truncated evidence while preserving capture metadata. |
| D21 | Versioned typed JSON and Android document export | Kotlin serialization encodes typed observations and explicit nulls. Damage location entered by the technician stays separate from extracted fields. The file picker exports JSON with relative private evidence references and SHA-256 hashes. The Phase 2 workspace opens those images locally. |

## Open risks to close
- Exact SDK artifact/revision, JDK/AGP/Gradle matrix, official sample build, registration, permission and MockDeviceKit audio/video paths. Resolve Phase 1A. Java 25 works only for verified smoke project; alternate JDK may be needed.
- Phone real mic/TTS offline, manufacturer restrictions, frame rotation/format/backpressure. Resolve 1A/3/4.
- Generic damage framing and rough extent uncertainty. Resolve with type-specific measured heuristics and limitations; no fake semantic detection.
- API free quota, model schema support, latency, data-use policy. Resolve Phase 5 with real dev captures; no payment unapproved.
- Durable persistence across interrupted file/DB operations; network failure independent of USB tunnel. Resolve 2/6.
- Enough distinct permitted images/visible dates/damage ground truth; collect early, report denominators. Resolve 4/7.
- Reviewer registration and clean setup under 10 min; optional APK/hosting not assumed. Resolve 1A/9.
- Codex allowance and slow HDD; monitor each phase, use physical device, cut optional work early.

## Decision record template
Date / ID / status (proposed, accepted, superseded) / observed evidence / options considered / decision / rationale / consequences / verification / owner. Never rewrite history to hide failures.
