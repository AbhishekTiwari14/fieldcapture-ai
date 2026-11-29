# Assignment audit and submission checklist

**29 November 2026 IST.** The recorded demo, frozen evaluation and three genuine walkthrough exports are complete. The recording and evidence ZIP are private submission artifacts. The brief allows DAT MockDeviceKit with a phone feed. Physical glasses remain outside the verified scope.

## Core requirements and actual verification

| Requirement | Verified evidence | Coverage limits |
| --- | --- | --- |
| DAT lifecycle | MockDeviceKit registration, camera permission grant and denial, start, pause, resume, stop, stale-frame blocking and mock power-loss recovery on Android 16. The recording shows the live handset preview and the recovery sequence. | Real Meta AI registration, physical glasses and their radio, battery and optics were untested. |
| Hands-free commands | Developer trials exercised offline nameplate, damage and confirmed-note capture. The recording shows the nameplate retake prompt, live damage view and note readback. The setup uses the phone microphone and installed offline English recognition. | Audio track presence and sampled visuals were checked. Full spoken playback and exact build identity were unverified in this audit. |
| On-device quality | Genuine clipping and motion-blur rejections and a successful closer spoken retake. The frozen test gate rejected all 15 reviewed low-light frames, 14 with an explicit low-light reason. | Only one reviewed overexposure frame was in the test set. No measured paired retake recovery time or broadly calibrated thresholds. |
| Extraction | The recording shows nameplate and spoken-note extraction in Review. On the test set, 12 approved, gate-passed image requests completed. Existing walkthrough exports preserve available extraction and pending states. | OCR can veto exact model text. Strict nameplates were all gate-rejected; no unseen nameplate extraction accuracy or scored live-note accuracy. Physical quantities are unavailable without measurements. |
| JSON and draft estimates | Three schema 1.0 exports and five original DAT PNGs verified against their embedded hashes, sizes and dimensions. The development walkthrough includes three extraction results and an evidence-linked staining draft with unknown quantity. Kitchen and Bedroom each include a confirmed spoken note. The demo shows JSON export. | Kitchen and Bedroom extraction was pending at export. The Bedroom original incidentally shows the developer’s feet, included with explicit consent and disclosure. |
| Evaluation | Frozen set of 44 reviewed test frames, 11 nameplates and 15 low-light frames. Gate precision 18/19 (94.7%) and recall 18/26 (69.2%). Twelve approved calls completed, 16,141 tokens, median/p95 2.75/8.56 s, estimated free-tier cost $0.00. Five actual failures are documented. | Seven gate-passed frames lacked specific Gemini approval. Repeated scenes, AI-assisted reference drafts reviewed by the developer, one human pass and uncalibrated confidence limit interpretation. |
| Offline queue and recovery | Radio-off typed note survived force-stop and cold launch with USB reverse removed. It synchronized after backend recovery. Genuine uploaded PNG hashes, exact saved transcripts, duplicates and separate provider failure were checked. Demo samples show restored connectivity and uploaded records. | The timed restart test used a typed note. A lost server response in flight was not deliberately injected. |

Exact test damage scores were **9/9 room, 1/9 surface, 0/5 visible damage type and 2/5 rough extent**. Make and model were each **3/3** on one shared dispenser and **3/11** end to end. Room and surface reflect reported slots. The evaluated serial and manufacture-date fields correctly abstained on all three unavailable references. [Full per-field results and failure analysis](../evaluation/REPORT.md)

Stretch work remains incomplete. The test provides per-image cost and latency baselines. Whole-job cost and latency and the proposed 50% improvement were unmeasured. Marker-based area estimation was not implemented.

## Repository and setup audit

- The current tracked tree and all-ref history had zero matches in the scoped Gemini, OpenAI, GitHub, AWS, Slack and private-key pattern scan. No private-media, runtime databases, local environment files, assignment copies, signing keys or inspection media paths were found in the tracked tree or history. Local secrets and evidence remain Git-ignored. Pattern coverage is limited to the formats scanned.
- An earlier read-only clone succeeded in 3.7 seconds under the developer account. The cached Android build took 58.7 seconds and cached Python dependency installation took 6.2 seconds. Full cold reviewer setup and independent reviewer access remain unverified. The Phase 8 Android regression pass covered 46 JVM and eight handset tests. The final evaluation regression pass covered three evaluator and ten backend tests. This documentation audit did not rebuild the APK.
- A version-scoped OSV check found no advisories in 18 installed Python packages and nine selected Android artifacts. Python 3.12 constraints and the Gradle 8.14.1 distribution checksum are pinned. The local backend binds to loopback and has no public-deployment authentication.

## Final submission checklist

- [x] **Hardware memo** — [One-page research memo and five-technician plan](HARDWARE_MEMO.md).
- [x] **Evaluation** — [Final report](../evaluation/REPORT.md), frozen references, approved extraction results, and five inspected failures. The inner evidence ZIP opens, matches its SHA-256 and contains 55 originals across development and test.
- [x] **Demo** — `FieldCapture_Demo_Final.mp4` is **4:45.455**, with video and audio tracks. Nine decoded frame samples cover mock setup, nameplate retake, damage and note, recovery, connectivity restoration, extraction, JSON export and evaluation summary. SHA-256 `5f6b76105723c19c20cc9be8690433339dddfa072f64d43613419100e6e538bf`.
- [x] **Walkthroughs and submission archive** — `FieldCapture-submission.zip` opens and matches SHA-256 `e4383e116f9e9f61875b58bd6f9947295729e61b97eee7f1973181392c605378`. It contains the three original job JSONs, five matching DAT PNGs, the checksummed evaluation ZIP, the evaluation report and the hardware memo. The demo is a separate file.
- [x] **Repository content** — audit scoped to source and documentation. The ZIP, video and private originals remain outside Git.
- [ ] **Reviewer handoff** — verify repository and artifact access from a reviewer account, confirm full audio playback, and attach the approved video and ZIP through the submission channel. This audit did not test those permissions or perform the external submission.
