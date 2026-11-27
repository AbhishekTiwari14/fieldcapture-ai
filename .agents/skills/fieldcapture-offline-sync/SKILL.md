---
name: fieldcapture-offline-sync
description: Implement or debug FieldCapture Room persistence, private evidence files, WorkManager, API ingestion, durable outbox, idempotency and recovery.
---

# fieldcapture-offline-sync

## Load only what applies
Read ARCHITECTURE sections Persistence and reliability, API proposal and Lifecycle and command flow; REQUIREMENTS offline and SDK recovery gates; phases 2/6 in IMPLEMENTATION_PLAN. Read SDK_FEASIBILITY only if device behavior is relevant.

## Workflow
1. Preserve UUIDs, payload hashes, capture metadata and source. Write and close evidence file via temporary file and atomic rename, then commit capture and outbox in Room. Acknowledge only after both succeed. Reconcile filesystem/DB mismatch and stale leases after restart; notes use DB-only transaction.
2. Use network-constrained unique WorkManager work; bounded retry/backoff, visible permanent errors, and durable states. Keep local evidence through confirmed sync. Server ACK only after durable ingestion, same ID/same payload idempotent, conflicting payload rejected. Separate ingestion from AI processing.
3. Preserve job on device disconnect; distinguish network outage and SDK loss. Close job with expected capture IDs/manifest so delayed captures cannot be omitted. Show pending/failed extraction explicitly.
4. Test offline capture, restart, interrupted upload, lost ACK, repeated ID and conflict, rate limits, and reconnect. Compare accepted IDs/hashes before and after; do not claim absolute zero loss. ADB reverse is not a sufficient internet outage test. Document actual evidence and manual steps in PROGRESS.
