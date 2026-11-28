# Assignment audit and submission checklist

**29 November 2026 IST.** Prepared for collection and recording. The submission still needs held-out results, a real demo, three walkthrough bundles and the final shareable revision. The brief allows genuine DAT MockDeviceKit testing with a phone feed. Real glasses remain a separate hardware validation task.

## Seven core requirements

| Core requirement | Verified evidence | Remaining check |
| --- | --- | --- |
| DAT lifecycle | Simulated registration, camera permission grant and denial, start, pause, resume, stop, stale-frame blocking and mock power-loss recovery on Android 16. | Recheck the final candidate on the demo phone and record actual transitions. Real Meta AI registration and physical glasses were untested. |
| Three hands-free commands | Real offline nameplate, damage and confirmed-note paths across the developer trials. Real spoken retake from Phase 4. | Record all three in one continuous walkthrough from the submission APK. Disclose the phone mic and installed offline language. |
| On-device quality | Genuine partial-frame and motion-blur rejection, unchanged Review on rejection, closer nameplate retake passed. Offline OCR also passed a separately identified device fixture. | Low-light, overexposure, damage retake and held-out threshold calibration remain open. OCR can reject exact model text when sources disagree. |
| Extraction | Live image extraction on three genuine development PNGs. Phone Review and JSON export showed original evidence, uncertainty, and the damage fields. Note extraction covered by fixtures. | Run a genuine confirmed note through the live provider. Collect independently verified label fields including readable serial/date where available. |
| JSON and draft estimates | Schema 1.0, stable IDs, hashes and provenance. Deterministic 12-code catalog. Phone exported an actual staining draft with unknown quantity and review required. | Submit three verified, share-approved genuine walkthroughs. |
| Evaluation | Debug capture controls and private, hash-checked collection, annotation and scoring tools are ready. There are three earlier development PNGs. | **Blocking.** Capture, independently label and freeze at least 40 held-out frames, including at least 10 nameplates and 10 low-light shots. Report per-field numbers and inspect the five worst actual failures. |
| Offline queue and recovery | Radio-off typed note survived cold relaunch with USB reverse removed. Restored connectivity and backend, background sync, prior genuine PNG hash checks, exact stored voice transcripts, idempotent replay and separate provider failure all verified. | Repeat with a new real DAT photo and newly spoken note during the same radio-off sequence. The duplicate replay test did not deliberately cut the first server response in flight. |

No blocking app crash or evidence loss appeared in the recorded test scenarios. The current release blockers are missing evidence and live coverage. Rehearse the final APK before recording. If a new regression prevents an accurate demo, retain its actual error and retest after a fix.

## Repository and setup audit

- A read-only shallow clone of the configured remote succeeded in 3.7 seconds under the developer account. Remote and local committed HEAD matched Phase 6 at `90a5a5c` during this audit. The evaluation infrastructure and preparation changes still need inclusion in an approved final revision. Verify reviewer access independently.
- The scoped tracked-file and all-ref history scan found zero matches for the selected Gemini, GitHub, AWS and private-key credential patterns. No historical private assignment, local config, runtime or private-media paths appeared. `.env`, Android `local.properties`, runtime databases and private evidence are ignored. `.env.example` is tracked with an empty credential. Review staged files again before sharing.
- OSV returned no advisories for the 18 installed Python packages and nine selected direct Android artifacts checked. This was a version-specific advisory lookup with partial Android coverage. Android SDK and plugin versions are explicit, and the Python 3.12 constraints pin the exact tested versions. The checked-in launcher JAR hash matches Gradle's published 8.8 wrapper. The distribution is separately pinned to Gradle 8.14.1 and now has its published ZIP checksum. [OSV](https://osv.dev/) · [Gradle checksums](https://gradle.org/release-checksums/)
- The backend binds to loopback and the debug app permits cleartext only to loopback. SQLite and evidence remain local. The current API has no authentication for public deployment. Keep the verification server local and approve media before enabling the Gemini free tier.
- The quick-start target is under 10 minutes with prerequisites already installed. A timed cold checkout and download on a reviewer machine remain open. The fresh Python environment and warm Android regression run are recorded in the progress log. No production-signed APK or hosted backend is needed to exercise the brief's mock path.

## Final submission checklist

- [ ] **Code:** approve and commit the final source and documentation, verify reviewer clone permissions and time the quick start with a clean checkout. Record the final commit and APK SHA-256. Keep private files and credentials out of Git.
- [x] **Hardware memo:** [one-page memo and five-technician plan](HARDWARE_MEMO.md).
- [ ] **Evaluation:** capture and label the held-out set, check signed-in Gemini quota and consent, run the evaluator, verify the five failure causes, and finalize the [report](../evaluation/REPORT.md) with the approved evidence.
- [ ] **Demo:** record a real walkthrough from that revision, with failure and recovery, readable output and audible feedback. Check playback and duration under five minutes. Add the share-approved viewer link using the [recording plan](DEMO_SCRIPT.md).
- [ ] **Samples:** export and hash-check three real jobs and their resolved originals. Approve each item for sharing and use the [walkthrough export instructions](WALKTHROUGH_RECORDS.md).
- [ ] **Handoff:** review permissions for the Git repo, video and evidence links from a reviewer account. Include the memo, final evaluation, demo and three JSON records. Submit only after the developer approves the package.
