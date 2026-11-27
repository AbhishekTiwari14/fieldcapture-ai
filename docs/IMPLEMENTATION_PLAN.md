# Implementation plan and Codex budget

Deadline 29 Nov 2026, 17:00 IST; target submission by noon. Brief expects 16–20 hours; additional learning/setup and buffer are planned, not an excuse for scope creep. Environment setup passed. One phase at a time. Estimates below are budgets, not guaranteed agent consumption or elapsed time. User monitors actual weekly and shorter-window usage after each phase.

| Phase | Active effort (rough) | Weekly allocation | Cumulative target | Gate / commit suggestion |
|---|---:|---:|---:|---|
| 0 Environment | done | 0% | 0% | Smoke app build/install/logs, verified tools |
| 1A SDK feasibility | 60–90 min | 5% | 5% | Exact official reference builds/installs; real mock feed manual gate; document evidence |
| 1B DAT integration | 1–2 h | 10% | 15% | Own app genuine lifecycle/permission/disconnect; `feat: integrate DAT mock lifecycle` |
| 2 Foundation | 1.5 h | 10% | 25% | Job lifecycle, durable capture, restore; `feat: add local inspection storage` |
| 3 Voice | 2 h | 12% | 37% | All 3 real voice paths offline, TTS; `feat: implement hands-free commands` |
| 4 Quality | 2 h | 10% | 47% | Blur/dark/framing reject and retake; metrics; `feat: add local quality gate` |
| 5 AI/estimate | 2.5–3 h | 14% | 61% | Real extraction, confidence, rule catalog, valid JSON; `feat: add AI extraction and estimates` |
| 6 Sync/recovery | 2 h | 10% | 71% | Network outage, restart, retries, no measured loss/duplicates; `feat: add durable sync` |
| 7 Eval/research | 3–4 h | 10% | 81% | Frozen real dataset, metrics, failures, hardware evidence; `test: add reproducible evaluation` |
| 8 Hardening/stretch | 1.5–2 h | 9% | 90% | Cost/latency experiment, core regressions, optional deployment; `perf: optimize processing` |
| 9 Submission | 2 h | 5% | 95% | All 6 deliverables, fresh checkout, demo; `docs: finalize submission` |
| Reserve | as needed | 5% | 100% | Submission blockers only |

## 1A — current task
Use PHASE_1A_PROMPT.md. Clone official version-matched reference outside repo. Verify JDK/Gradle compatibility, build and install official CameraAccess (or actual matching official sample), investigate mock permissions/registration/feed/disconnect, speech path and documented limitations. Real phone manual results must be recorded before starting 1B. No custom app/backend yet. Write SDK_FEASIBILITY.md; do not rewrite AGENTS.md. If official sample fails, reproduce and diagnose before changing dependencies. Use real version-tag documentation; if SDK inaccessible, report exact blocker rather than faking success.

## 1B — own app
Initialize version-compatible Android project. Genuine DAT adapter, application state, mock debug controls, stream preview and fresh frames. Tests: registration, denied permission, start/pause/resume/stop, drop/reconnect, stale frame, repeated lifecycle, release. App-level pause/resume on 1.0.x if native unavailable; document semantics. Keep existing official sample code/licensing attribution as appropriate.

## 2 — foundation
Room + private image files, UUID job/capture IDs, durable acceptance API, basic Compose screens. Add outbox rows in same transaction as capture metadata from beginning even before worker implemented. Reconcile file/database interruptions. Manual gate: real DAT image persists, app relaunch restores job, no fake media. Unit/integration tests for persistence.

## 3 — voice
Real microphone path (DAT or documented fallback); offline model and TTS; deterministic parser and isolated handlers; free-form notes, ambiguous location clarification, repeated command handling. Test with network unavailable, quiet and some noise. TTS feedback must not self-trigger. UI start/stop allowed at boundaries; no touch for normal capture. Avoid overbuilding NLP.

## 4 — quality
Implement bounded fresh frame selection, local quality metrics and type-specific framing, bundled OCR. Collect development set now; tune thresholds and save metrics. Manual rejection + retake for all three categories. Report limitations for low-texture scenes. Preserve accepted originals. Test stale frames and cancellation.

## 5 — extraction/estimation
FastAPI ingestion and typed schema, durable SQLite, provider benchmark (real small development set), model selection, OCR+vision hybrid, confidence/provenance, note handling, versioned deterministic rules, export with completeness. Tests malformed response, missing fields, wrong serial, unknown area, duplicate IDs and contradictory evidence. Protect credentials. Do not lock to a model until live availability proven.

## 6 — offline sync
WorkManager, server idempotency, ACK and extraction state separation, persisted retries, restart recovery, close manifest, status display. Test independently: glasses loss, Wi-Fi/backend loss, interruption during upload, ACK loss, process death, 429/5xx, permanent validation error. Verify accepted IDs/hash counts locally vs server and no duplicates. Network test must not accidentally use surviving USB tunnel.

## 7 — evaluation and research
Collect self-captured held-out ≥40 (target 50; ≥10 nameplates and ≥10 low-light), label manually, lock data and prompt/threshold versions. Run EVALUATION_PLAN; publish raw results and five worst failures. Paired existing-light vs supplemental light experiment for hardware memo. Report field-level metrics and denominators, confidence and abstention. No fabricated data/measurements. Developer handles captures and verification; agent builds scripts only.

## 8 — hardening and stretch
First rerun core gates; cost/latency baseline vs optimization with same dataset and completeness/accuracy, measure actual effect. Optional printed marker size experiment only if all deliverables protected. Optional hosting only if time/security/persistence allow. UI polish minimal. No second stretch if usage ≥75–80% before core completion. Cut hosting and visual flourishes first. Never cut evaluation or genuine DAT.

## 9 — delivery
Three real walkthrough records + permitted evidence, final README with measured setup (clean checkout), one-page memo, evaluation report and reproducibility, video ≤5 min from same final build. Demo plan: connection, three voice commands, failed frame retake, offline queue and sync, device disconnect/recovery, JSON review and measured findings. Optional APK from tested commit, release checksum. Verify clone access, secrets, file references, links. Record code commit/build ID in demo/report. User approves push/submission. Preserve contingency before 17:00.

## Calendar checkpoints (IST; adjust to actual progress)
- Nov 27 morning/early afternoon: 1A+1B working genuine stream; prioritize this. By evening: foundation and voice; quality development captures by night.
- Nov 28 morning: extraction and sync; aim all core working by early afternoon. Afternoon/evening: held-out evaluation and original hardware experiment; report, stretch only if core stable, sample records.
- Nov 29 morning: fresh install, demo, deliverables, final review; target noon submission, reserve until 17:00.

## Agent budget practices
Use High reasoning for DAT/lifecycle, durable sync and difficult bugs; Medium for routine feature/test work; Low/Medium for simple edits. Keep one scoped prompt per phase; read only relevant docs, prefer focused builds/tests, reuse verified modules; avoid large context dumps, repetitive builds and architectural churn. User checks usage at every gate. If 75–80% reached before core done, cancel optional work and use remaining capacity for core and evaluation tooling; draft docs and annotate manually. Avoid claiming exact consumption from agent estimates. Use chat for learning, decision review, README prose and demo script. Actual elapsed time and allowance go in PROGRESS.
