# FieldCapture — repository instructions

Build Conzo AI’s hands-free field inspection Android app. Deadline: 29 Nov 2026, 17:00 IST. Prioritize all seven core requirements and real evaluation; cost/latency is the primary stretch. The original brief wins over plans.

## Context
- Read the requested phase prompt, then only relevant sections of `docs/PROGRESS.md`, `docs/IMPLEMENTATION_PLAN.md`, `docs/REQUIREMENTS.md` and `docs/ARCHITECTURE.md`. Consult `docs/DECISIONS.md` / `docs/TECH_STACK.md` for changes. Original local brief: `docs/ASSIGNMENT_TEXT.md` / `docs/ASSIGNMENT.docx`; if absent, use REQUIREMENTS and flag ambiguity.
- Use only applicable skills in `.agents/skills/`; prefer exact-version official Meta guidance for SDK APIs. Do not preload unrelated skills or docs.

## Rules
- Genuine DAT 1.0.x + MockDeviceKit; prefer verified 1.0.1. No invented APIs, camera bypass, SDK upgrade or architecture deviation without approval. Keep Kotlin/Compose + Python/FastAPI simple; no unnecessary dependencies, agents or RAG.
- Preserve durable local acceptance, hands-free operation, automatic sync, evidence provenance and reviewable estimates. Never fabricate fields, captures, metrics, test passes or demo evidence. Label test doubles; never use them as real evidence.
- No paid services, deployment, emulator, hardware purchases or remote push without approval. Protect keys, private brief, machine paths and consented media; no secrets or unauthorized footage. Developer is new to Kotlin: explain important code and manual actions plainly.

## Workflow
- One approved phase per task. Inspect relevant code; avoid unrelated refactors and redundant builds. Run focused tests plus phase-gate build; stop at manual blockers.
- Update PROGRESS with actual commands/results, pending manual checks, versions, failures and next gate; log changed decisions. Compilation is not runtime proof. Report limitations and suggested commit; commit only when approved. Never invent Codex usage. Do not overwrite the brief or duplicate documentation.
