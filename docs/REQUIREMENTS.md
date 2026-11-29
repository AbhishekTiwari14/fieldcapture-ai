# Requirements and acceptance criteria

Source: Conzo AI, Hands-Free Field Capture on AI Glasses (local `ASSIGNMENT.docx`). Requirements below reflect the brief; acceptance tests and targets are our proposed engineering interpretation, not completed results. Deadline supplied by developer: 29 Nov 2026 17:00 IST. Brief expects 16–20 working hours; setup/learning overhead tracked separately. Internal ambition 90+/100, not a prediction.

## Product goal
A technician starts an inspection, then uses speech to capture an appliance nameplate, damage with room/surface, and free-form notes. The app checks evidence before the technician leaves, saves locally before acknowledging, survives device/network disruptions and yields one structured, reviewable job with evidence and draft estimate items. Initial setup and post-walk review may require touch; no phone interaction during normal capture/retake. Mock controls may require manual test interaction, explicitly identify this in demo.

## Seven core requirements (P0)
| ID | Brief requirement | Acceptance gate |
|---|---|---|
| R1 | DAT 1.0 app registration, permissions, start/pause/resume/stop, recovery from device loss on MockDeviceKit | Version-pinned genuine DAT mock; exercise actual registration/permission path supported by mock, note limitations; show fresh DAT frames; pause disables capture; resume restores it; drop while walking, recover into same job; stop releases resources. Test denied permission and stale frames. |
| R2 | Voice commands `capture nameplate`, `capture damage [room] [surface]`, `note: [free text]` | Speak all three through real microphone, not typed/injected text. Phone mic allowed if mock audio unavailable; document why. Parse room/surface, clarify ambiguity verbally, preserve note transcript. Local speech remains usable offline; retake and completion feedback spoken. |
| R3 | On-device checks for blur, darkness, bad framing; ask for retake before moving on; explain thresholds | Metrics run locally on actual DAT frames. Show all three failures and successful retakes; reject stale/missing frame; choose thresholds from development set, report measured trade-offs. Nameplate and damage framing differ. |
| R4 | Nameplate make, model, serial number, manufacture date; damage room, surface, type, rough size; structured notes; confidence per field | Validate typed fields with value, confidence and provenance. Unknowns null, not fabricated. OCR/vision agreement and ambiguity assessed. Review flags, date readability, rough size semantics explicit. |
| R5 | One JSON job record against designed schema, map observations to 10–15 defined line-item codes | Versioned schema, 12 internal codes, deterministic evidence-linked rules, quantities/units or unknown and review flags; export real records. |
| R6 | At least 40 self-captured frames, ≥10 nameplates and ≥10 low-light shots; per-field accuracy and five worst failures with causes | Frozen annotated test set meeting minima; separate development, scene-overlapping and strictly held-out results; exact field denominators; retained failed cases, raw results, confidence and causes. No internet images or synthetic data as eval. |
| R7 | Captures queue on device and upload when signal returns; nothing lost | Durable evidence/outbox before spoken acknowledgement; test real network interruption, restart, retry, lost ACK and duplicates; eventual synchronization; no accepted capture lost in measured tests. Permanent errors retained and surfaced. |

## Stretch and scope
P1: cost and latency — measure cost/job and capture-to-record delay, demonstrate a measured ~50% reduction in at least one with accuracy/completion comparison. P2 only after core: marker-based planar size estimate with tape-measure error. No mock-vs-phone hardware claim or physical sensor build. No web dashboard, auth SaaS, custom training, RAG/agents, microservices, billing or Play Store. Basic review screen and export included. Core rough size means a clearly defined qualitative observed extent (plus numeric area only with reliable scale); no fabricated physical area. Document this interpretation prominently.

## Scoring rubric and evidence
| Area | Points | Evidence |
|---|---:|---|
| End to end | 20 | Real walkthrough, no normal capture taps, recovery |
| Extraction and evaluation | 20 | Per-field metrics, confidence vs correctness, failures |
| SDK depth | 15 | Real integration, lifecycle edge cases, mock limitations |
| Research/hardware judgment | 15 | Original observations + measured hardware recommendation |
| Capture quality engineering | 10 | Threshold experiment, retake behavior |
| Product judgment | 10 | Offline, gloves/no signal UX, explicit cuts |
| Code and README | 10 | Tests, readable code, setup under 10 minutes |

## Required submission gates
- D1 GitHub repo cloneable by reviewers, meaningful incremental commits. Confirm repository access.
- D2 README: reproducible setup under 10 min on clean machine, architecture in one diagram, two-week roadmap, model/cost, AI coding tools used, assumptions/limitations. Measure setup honestly; distinguish prerequisites and downloads. APK is optional convenience.
- D3 ≤5 min demo from submitted build, one full real walkthrough and recovered failure; show all three commands, quality, disconnect/offline and export where possible. No fake footage.
- D4 Eval report, actual dataset, accuracy per field, five worst failures and causes; code to reproduce.
- D5 One-page research memo: today’s Meta glasses capabilities/limits, original SDK findings beyond docs, first hardware modification backed by own evidence.
- D6 Three JSON job records from real walkthroughs, with resolvable permitted evidence references and appropriate review state.

## Ground rules and live session
No off-the-shelf inspection/estimation product performing whole task; libraries/models allowed. All demo and evaluation frames must be own captures; no filming people or property without permission. No more than $50 APIs/parts (reimbursable with receipts); our target ₹0, paid expenditure requires approval. Document assumptions; no questions answered during brief window. Disclose what doesn't work. Disqualifiers: fabricated demo/results or inability to explain code.

Live session 90 min: walkthrough 20, fourth command live change 30, failure drill 20, hardware/research 20. Keep parser/handlers extensible; prepare reproducible failure cases, code map and realistic week-one pilot for five technicians.
