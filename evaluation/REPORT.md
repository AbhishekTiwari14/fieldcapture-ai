# FieldCapture evaluation report

**Submission evaluation status, 29 November 2026 IST.** Development was scored on 11 verified reference frames, with Gemini results on all five approved gate-passed frames. The frozen test set has 44 reviewed frames, 11 nameplates and 15 reviewed low-light views. It meets all three dataset minima. Gemini completed all 12 approved test requests. Seven other gate-passed frames remain unmeasured for extraction because they lack cloud approval.

## Verified archive inventory

| Recorded split | Frames | Composition | Gate passed | Gate requested retake | Gate time median / p95 |
| --- | ---: | --- | ---: | ---: | --- |
| Development | 11 | 9 washing-machine nameplates, 2 water-dispenser nameplates | 5 | 6 | 645 / 1,257 ms (n=11) |
| Test archive, including holds | 51 | 14 nameplates, 37 damage images | 23 | 28 | 464 / 816 ms (n=51) |
| Eligible test | 44 | 11 nameplates, 33 damage images | 19 | 25 | 463 / 736 ms (n=44) |
| Scene-overlapping test | 12 | 8 nameplates, 4 damage images | 7 | 5 | 615.5 / 849 ms (n=12) |
| Provisionally strictly held-out test | 32 | 3 nameplates, 29 damage images | 12 | 20 | 441.5 / 709 ms (n=32) |

All 62 original PNGs matched their handset SHA-256, byte length, dimensions, frame ID and split. No identical PNG hashes were found. The latest pull added 21 damage images. One new floor view with visible feet joins six earlier privacy holds. Those originals remain local and outside the evaluation counts. Rejected frames remain in the archive and the eligible quality-gate denominator. Some location labels, including a ceiling command with a floor-level view, need independent review.

- The 12 scene-overlapping test frames show the development water-dispenser label (8) or the earlier development kitchen wall (4). The gate passed 7 and requested retakes on 5. Repeated targets can inflate measured performance and reduce diversity. Report this group separately and interpret results as performance on new views of familiar targets.
- The 32 provisionally strictly held-out test frames include 3 fridge views, 9 previous cupboard views and 20 new damage views. Review the scene groups before treating the non-overlap cohort as strictly held-out.
- No additional captures are needed for the 40/10/10 dataset minimum. The developer reviewed 15 low-light references.

The latest batch returned 15 retakes. Fourteen reported low light and 14 reported blur, with overlap between reasons. Independent labels will determine which gate decisions were errors. Thresholds and prompts were unchanged.

## Annotation and inference status

Imported `development-labels (1).json` and verified its 11 frame IDs and reference states against the archived development set. One development view was labeled low-light. Separately validated and imported the latest held-out-labels.json. All 44 eligible references were marked reviewed. All five development inference inputs matched the media approval manifest by frame ID and hash. The model was `gemini-3.5-flash-lite` with prompt `fieldcapture-evidence-1`. Test scores are reported separately below.

The five new gate-passed test views and seven scene-overlapping views were sent after reference and hash verification. The seven gate-passed cupboard views from the intervening pull lack specific cloud approval and were not sent. The previous free-tier dashboard showed 495 daily requests available at that check. [Gemini rate-limit dashboard](https://aistudio.google.com/rate-limit)

## Measured development evaluation

The gate accepted 3 usable and 2 unusable frames. It rejected 4 usable and 2 unusable frames. Accept precision was **3/5 (60.0%)**, and recall was **3/7 (42.9%)**. Median/p95 gate time was **645/1,257 ms** over 11 frames. All five completed predictions were views of one washing machine. The two dispenser views were rejected by the gate.

| Field | Exact among readable gate-passed fields | End-to-end exact on usable readable fields | Abstention on absent or unreadable references |
| --- | ---: | ---: | ---: |
| Make | No readable references | No readable references | 0/5 |
| Model | 0/3 | 0/6 | 1/2 |
| Serial number | No readable references | No readable references | 5/5 |
| Manufacture date | No readable references | No readable references | 5/5 |

The run withheld the exact model on all three accepted views with a readable model reference. It returned an exact model on one view labeled unreadable. The reference sheet marked every make absent, yet Samsung is visible in several originals and OCR corroborated it on three frames. Raw scoring therefore marks five make outputs unsupported. The unresolved reference discrepancy prevents a make accuracy or hallucination conclusion. Reference labels are preserved as submitted. The raw confidence bins show zero exact matches among three non-null predictions at 0.50–0.79 and three at 0.80–1.00, with five of the six predictions affected by the make reference discrepancy. These are small-sample, uncalibrated scores.

Five structured results came from six requests. One `provider_request_failed` recovered on a single retry; the failure's token usage was unavailable. Provider median/p95 was **3,094/3,328 ms** and extraction median/p95 was **3,109/3,343 ms** across the five successful calls. They reported **6,375 input + 578 output = 6,953 tokens**. Estimated free-tier cost was **$0.00**. Retry history and the evidence-bound raw results are retained privately.

### Five highest-ranked development cases

| Frame prefix | Measured result | Evidence and likely cause |
| --- | --- | --- |
| `bf5bcaad` | False gate accept; returned model at 0.72 despite an unreadable reference | A wide view left small text. The pipeline accepted a vision-only exact identifier. Check field-level readability and corroboration. |
| `17abb0aa` | False gate accept; model withheld | A garbled model line passed the overall framing gate. Check whether the actual identifier is readable. |
| `775e9bf7` | Readable model withheld at 0.00 | Explicit OCR disagreed with the reference on `8/B`, `0/O` and `B/8`. The conflict rule abstained. |
| `8cc70674` | Readable model withheld at 0.00 | The OCR model prefix used `B/O` where the reference used `8/0`. The conflict rule abstained. |
| `ff4056df` | Readable model withheld at 0.00 | The dim view had the same OCR prefix substitutions. The conflict rule abstained. |

The ranked cases also include the make-reference discrepancy. Separately, all four false rejects triggered both text-size and edge-text rules even though the reviewer considered them usable. No prompt or threshold changes were made, and proposed fixes have not been retested. These development failures do not substitute for held-out failure analysis.

## Measured development context

- Three archived genuine DAT images came from two nameplate views of the same washing-machine label and one damage view. Six additional quality-rejection reports preserve measurements without rejected PNGs. The phone recorded a successful spoken nameplate retake after closer framing. These observations inform test design.
- On those three accepted images, Gemini 3.5 Flash-Lite returned structured outputs in 3/3 calls, in 1.54–3.31 seconds per image. It reported 3,627 input tokens and 350 output tokens. Estimated free-tier cost was $0.00. Exact field accuracy is not established by these calls. The phone’s OCR disagreed with the model number in both nameplate views, and the app withheld that field.
- In the separate recovery run, the typed offline note retained its identity through force-stop and cold launch. The online worker synchronized it after backend recovery. Three saved DAT images matched server bytes, and two previously spoken notes preserved exact transcripts. These checks do not enter held-out accuracy. [Development and recovery evidence](../docs/PROGRESS.md)

## Test dataset and method

Frozen dataset SHA-256: `f3956e7b3e67e88e5a4b15d6982e00f0b6c14953a037c1adf6eb002c3ba175b3`. Analyzer `1.0-provisional`. Gemini `gemini-3.5-flash-lite`, prompt `fieldcapture-evidence-1`. All inputs came from a phone-camera DAT MockDeviceKit feed. Seven privacy-held test originals were excluded. The developer verified the reference labels after reviewing the originals. AI-assisted visual suggestions were available for some fields and lighting judgments. There was one human review pass; inter-rater agreement is unmeasured. Frozen cohort assignments reflect labeled scene groups and known overlaps. Shared subjects and repeated views limit independence and can inflate apparent accuracy.

### Quality gate

| Group | True accepts | False accepts | True rejects | False rejects | Accept precision | Accept recall |
| --- | ---: | ---: | ---: | ---: | ---: | ---: |
| All test | 18 | 1 | 17 | 8 | 18/19 (94.7%) | 18/26 (69.2%) |
| Scene-overlapping | 7 | 0 | 0 | 5 | 7/7 (100%) | 7/12 (58.3%) |
| Strictly held-out | 11 | 1 | 17 | 3 | 11/12 (91.7%) | 11/14 (78.6%) |

The gate rejected all 15 reviewer-labeled low-light frames. Fourteen had an explicit low-light reason and one was rejected for blur. Reviewer condition counts were 15 low-light, 8 blur, 13 framing and 1 overexposure, with possible overlap. The median/p95 decision latency was **463/736 ms** across 44 frames. Paired retake recovery timings were outside this run.

### Per-field extraction and abstention

Exact match is over readable completed predictions. End-to-end yield is over all independently usable, readable frames, including gate rejects and frames without cloud results. The scene-overlap and strict columns use the same exact-match definition. A dash denotes zero applicable examples. Room and surface are technician-reported slots, not independently inferred locations. Exact scoring preserves compound-label and slot-specificity differences.

| Field | Exact after gate | End-to-end | Scene-overlap exact | Strict exact | Correct abstention on absent or unreadable fields |
| --- | ---: | ---: | ---: | ---: | ---: |
| Make | 3/3 | 3/11 | 3/3 | ? | ? |
| Model | 3/3 | 3/11 | 3/3 | ? | ? |
| Serial number | ? | ? | ? | ? | 3/3 |
| Manufacture date | ? | ? | ? | ? | 3/3 |
| Damage room | 9/9 | 8/15 | 4/4 | 5/5 | ? |
| Damage surface | 1/9 | 1/15 | 0/4 | 1/5 | ? |
| Visible damage type | 0/5 | 0/11 | 0/4 | 0/1 | 2/4 |
| Rough extent | 2/5 | 2/11 | 2/4 | 0/1 | 0/1 |

No physical area or spoken-note accuracy was measured in this image run. Across 12 completed frames, there were 12 scored null field outputs, eight correct abstentions on unavailable fields and three non-null outputs where a reference was unavailable. Test completion was **12/19** accepted frames (7/7 scene-overlap, 5/12 strict); 25 frames were gate-rejected. All three completed nameplates show the same development-overlap dispenser, so the 3/3 make and model results do not establish generalization to unseen appliances. All three strict nameplates were rejected.

Among non-null predictions, exact scores were **2/9 (22.2%)** at confidence 0.50?0.79 and **16/24 (66.7%)** at 0.80?1.00. The upper bin includes technician-reported room and surface, repeated scenes and genuine target mismatches. Confidence is uncalibrated and these are descriptive counts.

| Cohort | Successful calls | Provider median / p95 | Inference elapsed median / p95 | Input | Output | Total | Estimated free-tier cost |
| --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Test overall | 12/12 | 2,750.5 / 8,563 ms | 2,750.5 / 8,563 ms | 15,204 | 937 | 16,141 | $0.00 |
| Scene-overlapping | 7/7 | 2,547 / 8,563 ms | 2,547 / 8,563 ms | 9,003 | 666 | 9,669 | $0.00 |
| Strictly held-out | 5/5 | 4,016 / 6,594 ms | 4,016 / 6,609 ms | 6,201 | 271 | 6,472 | $0.00 |

These are scoped image-call times and estimates. The free-tier run made no paid calls. Thinking token counts were not returned.

### Five highest-ranked actual test failures

Originals were inspected against the verified references and recorded outputs. Exact-match discrepancies and plausible causes are distinguished below. No changes were made or retested on these frames.

| Frame prefix | Expected and actual | Evidence and likely cause |
| --- | --- | --- |
| `d41ad70d` | Unusable floor evidence passed; staining 0.78, small 0.65 and reported table 1.00 | Soft, mixed floor/table/bedding view. The device slot and labeled target disagree. Reframe on one surface and verify the slot. |
| `b4bb3fc4` | Staining/discoloration, medium, wall ? staining 0.78, large 0.65, reported North wall 1.00 | Discoloration is visible around outlets. Compound category and slot specificity affect exact scoring; extent also differs. Check the extent rubric. |
| `23d27ba1` | Staining and small ? both withheld at 0.00; wall ? reported North wall 1.00 | Wide shot contains fixtures and limited target detail. Retest a tight wall view alongside the context view. |
| `661ef97f` | No visible floor damage ? staining at 0.78; floor ? reported table 1.00 | The adjacent tabletop contains visible marks and dominates the reported target. Verify the slot and frame only the intended surface. |
| `6c2d3592` | Staining/discoloration ? staining at 0.78; wall ? reported North wall 1.00 | Visible discoloration supports the narrower category. The exact mismatch mixes vocabulary and reported location specificity. |

## Reproduce

Use the commands in the [collection guide](COLLECTION.md). The local evidence bundle contains the 44 eligible test and 11 development originals, sidecars, reviewed labels, frozen manifest, score files and predictions. It omits privacy-held images. Recompute both splits offline from the evidence bundle and matching repository revision. Confirm recipient permissions before sharing the private bundle.
