# Architecture — proposed baseline

Status: design only; SDK API names, toolchain and device behavior must be verified in Phase 1A. No implementation or measurements claimed. Prefer a single Android app module and a small Python service. Keep boundaries logical, not excessive boilerplate.

## High-level design
```mermaid
flowchart LR
  subgraph Device
    D[DAT + MockDeviceKit] --> C[Capture coordinator]
    M[Mic + offline STT] --> P[Command parser] --> C
    C --> Q[Frame quality / OCR]
    Q -->|reject| T[TTS retake]
    Q -->|accept| S[Private evidence files + Room]
    P -->|note handler| S
    S --> T
    S --> W[WorkManager outbox]
  end
  W -->|Idempotent REST| I[FastAPI durable ingestion]
  I --> B[SQLite + evidence storage]
  I --> X[Bounded extraction worker]
  X --> A[Vision / text provider]
  A --> F[Validation + confidence]
  F --> R[Estimate rules]
  R --> B
  B --> J[Job JSON / review]
  J --> W
```

Android owns capture truth and unsynced evidence; server owns accepted ingestion and AI-derived results. A job may be locally finished while server enrichment is pending. No network call on capture acknowledgement path. No raw continuous cloud video. Store only permitted selected evidence; keep evaluation rejected frames separately with explicit opt-in.

## Android modules
| Package | Responsibility / contract |
|---|---|
| wearable | `WearableDevice` abstraction exposes connection state, fresh frame flow, start/stop and app-level pause/resume; concrete DAT adapter uses official APIs verified in 1A. Own one session/stream and subscriptions. |
| voice | `SpeechEngine` abstraction exposes final transcripts, optional recognition scores, start/stop; real DAT path if proven, otherwise offline phone mic (Vosk candidate). Parser returns typed commands or clarification; command handlers isolated. |
| capture | Coordinator serializes commands, tags command/capture IDs, selects fresh frames, calls quality gate, saves or prompts retake. Reject stale session generations. |
| quality | Pure image metrics with fixed analysis dimensions; OCR adapter with bounding boxes; type-specific heuristics; versioned thresholds and reason codes. |
| storage | Room entities and repositories; app-private file writes, SHA-256, durable outbox and startup reconciliation. |
| sync | Network-constrained WorkManager, unique work, idempotent API, retries/reconciliation, polling results. |
| domain/ui | Job state, evidence review, export, ViewModel + Compose. UI does not directly control SDK/DB. |

Prefer structured coroutines, bounded frame buffer (e.g. latest 3–5 frames), off-main image processing, cancellation, no duplicate collectors, no unbounded queues. Do not keep full frames indefinitely. Foreground inspection with screen on is the baseline; explicitly document background/screen-off limits unless tested. TTS suppresses mic recognition during playback and resumes when appropriate; avoid feedback triggering a capture. Stop audio/camera on job finish, release lifecycle resources; preserve inspection state on device loss.

## Lifecycle and command flow
Separate job state (`ACTIVE`, `PAUSED`, `FINISHED_LOCAL`, `READY`, `NEEDS_REVIEW`) from device state (`UNREGISTERED`, `CONNECTING`, `STREAMING`, `PAUSED`, `DISCONNECTED`, `STOPPED`) and sync state. Names are application concepts, not native DAT enums. State transitions serialized; no reconnect if manually stopped/paused. On device loss invalidate frame buffer and pending capture token; announce disconnection, retry with bounded backoff or await device availability, restore same active job. Never fabricate a frame or use a stale image. Notes can continue with phone mic while disconnected if safe and explicitly indicated. Start/stop and permission state must use actual SDK behavior. DAT 1.0 pause/resume likely needs application-level stream control; verify version before coding.

Command types: `CaptureNameplate`, `CaptureDamage(room,surface)`, `AddNote(text)`. Normalize speech punctuation/case; use comma/known room and surface vocabulary, ask clarification for ambiguity. Preserve raw transcript. Avoid duplicate final transcript events; allow intentional repeat with a new command ID. Handler registry or simple sealed interface + dispatch; extend through parser, handler, schema, rules, tests for fourth command. Optional pause/resume/finish voice commands only if low-cost; if required for hands-free retake, accept repeated capture command or spoken retry. A paused speech engine cannot hear resume unless a separate control listener exists; initial baseline uses UI controls for lifecycle, voice during active inspection.

## Capture quality
Select a small burst of fresh DAT frames from command window; choose best usable candidate, then reject with one actionable reason if none. Retake is bounded, can be cancelled, and keeps location context. Quality computation happens offline. Initial hypotheses only: grayscale variance of Laplacian ~100 at a fixed analysis resolution, mean luminance ~45/255 plus dark-pixel fraction. Fix analysis size, rotation and color handling before threshold tuning. Nameplate framing: OCR text coverage, legible character scale, edge clipping, center/ROI; glare/reflectivity optional. Damage framing: subject coverage/edge cropping and usable context heuristics, with explicit uncertainty for textureless walls; don't pretend generic semantics can be guaranteed by contrast. Tune per capture type and report false rejects/accepts. Keep full-resolution accepted evidence and OCR data; do not announce success before durable save. Log quality metrics and rejection reasons for evaluation.

## Persistence and reliability
| Entity | Essential fields |
|---|---|
| Job | id UUID, schema version, local status, created/finished timestamps, source mode |
| Capture | id UUID, job id, type, transcript, room/surface hints, timestamp, evidence path/hash/size, quality metrics/version, state |
| Outbox (mobile) | capture id unique, attempts, retry time, lease/status, last error |
| Extraction (server/mobile cached) | capture id, typed field results, model/prompt version, review status, latency/token usage |
| DraftLineItem | job id, stable item id/code, quantity nullable, unit, rationale, linked observation IDs, review flag |

Use temporary file + close/atomic rename within private directory, then Room transaction for capture+outbox. Filesystem and DB are not a single atomic transaction: reconcile orphan/temp files and missing evidence on restart; never acknowledge before both durable operations succeed. Notes use DB-only transaction. Outbox survives process death; stale leases recovered. Server validates bytes and hash, durably stores payload and unique capture ID, returns ACK only after persistence. Same ID+same payload returns original status; conflicting payload returns 409. Model work independent of upload; persist pending/processing state and recover abandoned processing on restart. Bounded worker, provider timeout, retries/backoff (429/5xx/network), terminal validation errors surfaced. Retain local evidence until confirmed sync (retain for review by default). No claim of zero loss under storage failure/device destruction; test defined scenarios.

Upload states are PENDING, UPLOADING, RECEIVED and FAILED. Extraction has independent pending, processing, complete, review and failure states. WorkManager runs unique network-constrained work per capture, starting backoff at 10 seconds. A matching durable PUT acknowledgement advances upload to RECEIVED before POST extraction. The existing capture API binds stable capture IDs to their job ID. Close manifests and public deployment are outside this implementation. ADB reverse can persist without internet, so remove the reverse mapping during the offline verification leg.

## API proposal
| Method/path | Contract |
|---|---|
| GET /health | service readiness |
| PUT /v1/jobs/{id} | idempotent create/update allowed metadata |
| PUT /v1/captures/{id} | multipart metadata + optional image; validated hash/type/size; durable accepted response, 409 conflict |
| GET /v1/captures/{id} | processing state, fields, errors |
| GET /v1/jobs/{id} | current record, pending/failed counts |
| POST /v1/jobs/{id}/complete | idempotent close with capture manifest |
| GET /v1/jobs/{id}/export | schema-versioned JSON, completeness/review flags |

Use explicit request/response Pydantic schemas, bounded upload and decoding limits, sane timeout, SQLite transactions and unique IDs. Store secrets server-side in env. Local debug HTTP only with narrow configuration; HTTPS + authentication/access control mandatory before remote public deployment. No keys in APK. Avoid logging sensitive transcripts or image contents. For local USB use ADB reverse; configurable backend base URL. Local setup is baseline; remote deployment is optional.

## Extraction and confidence
Nameplates: bundled on-device ML Kit OCR (offline) gives text and bounding boxes; vision receives evidence plus OCR; compare field candidates to normalized evidence. For model/serial preserve meaningful punctuation and exact characters, do not infer missing dates; if readable date incomplete, preserve precision. Damage: room/surface primarily from command, type from image, rough extent qualitative using rubric (small localized patch / medium localized region / large widespread region, relative to visible surface); if framing prevents assessment, unknown. No scale means physical area unknown. Notes: observation, location, category, follow-up; preserve original text and technician-reported provenance, not visually verified. Validate enum/field types, response limits and invalid JSON; provider text is untrusted data, not instructions. Confidence for every extracted field: value, score 0–1, source, evidence references, reason, review flag. Score is heuristic unless calibrated on sufficient labelled data; evaluate bins. Unknown value confidence 0 (separately evaluate correct abstention). Agreement, quality, OCR evidence and field validation drive scores; do not trust model self-score alone. Explicitly mark contradictions/review; no silent guessing.

## Job contract (illustrative only, not sample evidence)
```json
{
  "schema_version": "1.0",
  "job_id": "<uuid>",
  "status": "needs_review",
  "source": "meta_dat_mock",
  "captures": [{"capture_id":"<uuid>","type":"damage","evidence":{"path":"<relative path>","sha256":"<hash>"},"fields":{"room":{"value":"<spoken room>","confidence":0.0,"source":"speech","requires_review":true},"surface":{"value":null,"confidence":0.0,"source":"unknown","requires_review":true},"damage_type":{"value":null,"confidence":0.0,"source":"unknown","requires_review":true},"rough_size":{"value":null,"confidence":0.0,"source":"unknown","requires_review":true}},"area_sq_ft":null}],
  "draft_line_items": [],
  "sync":{"expected_captures":1,"pending_captures":1}
}
```
Final typed contract adds timestamps, original transcript, quality metrics, source IDs, model/prompt version, error and completeness status. Evidence references must resolve in delivered samples. All examples in docs are placeholders only.

## Estimate catalog (12 proposed internal codes, not Xactimate)
| Code | Description | Unit |
|---|---|---|
| DW-REM | Remove damaged drywall | sq ft |
| DW-REP | Replace drywall | sq ft |
| PT-SEAL | Stain-blocking primer | sq ft |
| PT-PAINT | Repaint affected surface | sq ft |
| FL-REM | Remove damaged flooring | sq ft |
| FL-REP | Replace flooring | sq ft |
| SF-INSP | Inspect affected subfloor | each |
| SF-REP | Replace confirmed damaged subfloor | sq ft |
| IN-REM | Remove wet insulation | sq ft |
| IN-REP | Replace insulation | sq ft |
| PL-INSP | Inspect suspected plumbing leak | each |
| MO-TEST | Perform moisture assessment | each |

Version rules/config, pure deterministic mapping. Staining → moisture assessment, conditional painting review; reported soft subfloor → inspect; confirmed deterioration may yield removal/replacement drafts with review. Nameplate alone never implies replacement. Unknown physical area stays null. Do not imply hidden moisture/structural condition from RGB. Avoid double counting overlapping observations; merge only with clear evidence or flag duplicates for review. No prices necessary. Test rule mapping and abstention.

## UI minimum
Setup (mock connect/job start), active (preview, listening, status, last feedback), evidence/history (pending/rejected/processed, recovery status), report/review (fields, confidence, draft line items, export). Mock debug controls clearly labelled. Prioritize large readable status, minimal taps, spoken feedback. No full web dashboard.

## Repository layout (future)
`android/` (single app, wearable/voice/capture/quality/storage/sync/domain/ui), `backend/app/` (api/schemas/services/storage), `backend/tests/`, `evaluation/` (frames, annotations, runner, results, REPORT), `config/` (line items and thresholds), `samples/` (3 actual jobs + evidence), `docs/`, `.env.example`, `README.md`. Keep official SDK reference in sibling directory, not in repo. A small checked-in debug APK via release is optional, never substitute for source.
