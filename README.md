# FieldCapture
Hands-free field inspection prototype for Meta AI glasses using DAT 1.0.x and MockDeviceKit. Designed to turn voice-directed evidence capture into reviewable structured job records and draft estimate items.

**Status: planning complete; environment smoke test passed; DAT integration not yet verified.** No app, backend, benchmark or APK exists in this repository yet.

## Developer start
Read [requirements](docs/REQUIREMENTS.md), [architecture](docs/ARCHITECTURE.md), [implementation plan](docs/IMPLEMENTATION_PLAN.md) and [progress](docs/PROGRESS.md). Start only with [Phase 1A](docs/PHASE_1A_PROMPT.md). `AGENTS.md` governs coding tasks. The local original assignment and text reference are ignored by Git by default; share them only if authorized.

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
