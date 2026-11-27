---
name: fieldcapture-android
description: Implement or troubleshoot FieldCapture Android, DAT/MockDeviceKit, Kotlin/Compose, voice commands, or on-device capture quality.
---

# fieldcapture-android

## Load only what applies
- For Phase 1A, follow `docs/PHASE_1A_PROMPT.md` first; do not implement the app yet.
- For later Android work, read matching sections of REQUIREMENTS and IMPLEMENTATION_PLAN, plus ARCHITECTURE: Android modules, Lifecycle and command flow, Capture quality, or UI minimum as needed.
- Once created, consult `docs/SDK_FEASIBILITY.md` for verified SDK versions, device procedures and limitations. Locate official reference using the recorded commit; never assume current main is compatible.

## Workflow
1. Check actual DAT API signatures and dependency matrix before changing SDK code. Use real MockDeviceKit through DAT. Separate job, device and sync states; maintain one stream/collector, invalidate stale frames and respect manual pause/stop.
2. Keep voice parsing deterministic and handlers extensible; verify real audio vs injected events. Use offline phone mic only when mock audio cannot meet the brief; document why. Suppress recognition during TTS.
3. For capture quality, use fixed-resolution, capture-type-specific blur/light/framing metrics, fresh bounded frame selection and actionable spoken retakes. Tune only on development data; no cloud dependency on acceptance. Preserve full-resolution accepted evidence.
4. Test relevant transitions and parsing/metrics, then compile and verify actual device behavior using ADB. Report precise manual steps when agent cannot interact. Distinguish mock from real glasses and record observations in PROGRESS.

For persistence/sync use `fieldcapture-offline-sync`; for evaluation use `fieldcapture-evaluation` only when the task requires it.
