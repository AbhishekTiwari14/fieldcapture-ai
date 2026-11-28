# FieldCapture evaluation report

**Collection is deferred.** The held-out dataset, labels, inference run and final metrics are pending. This report structure contains measured development context only.

## Measured development context

- Three archived genuine DAT images came from two nameplate views of the same washing-machine label and one damage view. Six additional quality-rejection reports preserve measurements without rejected PNGs. The phone recorded a successful spoken nameplate retake after closer framing. These observations inform test design.
- On those three accepted images, Gemini 3.5 Flash-Lite returned structured outputs in 3/3 calls, in 1.54–3.31 seconds per image. It reported 3,627 input tokens and 350 output tokens. Estimated free-tier cost was $0.00. Exact field accuracy is not established by these calls. The phone’s OCR disagreed with the model number in both nameplate views, and the app withheld that field.
- In the separate recovery run, the typed offline note retained its identity through force-stop and cold launch. The online worker synchronized it after backend recovery. Three saved DAT images matched server bytes, and two previously spoken notes preserved exact transcripts. These checks do not enter held-out accuracy. [Development and recovery evidence](../docs/PROGRESS.md)

## Dataset and method

| Item | Submission result |
| --- | --- |
| Frozen held-out manifest SHA-256, revision, analyzer, provider, model and prompt versions | Pending |
| Total held-out images, of which nameplate, damage and low-light | Pending. Brief minima are 40, at least 10 nameplates and at least 10 low-light. |
| Distinct scene groups and capture modes | Pending |
| Annotators, independently established reference values and exclusions | Pending |
| Approved frame IDs for sharing and reproducibility | Pending |

Capture genuine DAT views of permitted scenes. Keep the previously photographed washing-machine label and kitchen wall in development. Use distinct target groups for held-out. Label overall usability, conditions and field readability from the original frame and object before reviewing predictions. Freeze the held-out data and quality thresholds, and record any later changes. Use exact model and serial matching with punctuation, case and leading zeros preserved. Normalize whitespace and case for make and location. Use the printed date precision and match damage extent against the stated rubric. Unknown or unreadable fields use null. [Collection plan](COLLECTION.md)

## Quality gate

| Metric | Held-out result |
| --- | --- |
| True accepts, false accepts, true rejects and false rejects | Pending |
| Accept precision and recall, with denominator | Pending |
| Counts by low light, blur, framing and overexposure | Pending |
| Recorded retakes, recovered retakes and recovery elapsed time | Pending |
| Decision latency sample size, median and p95 | Pending |

## Extraction and abstention

For each field report readable examples, readable examples with a completed prediction, exact matches, explicit abstentions, correct abstentions where unreadable or absent, unsupported claims, and unmeasured results. Report accepted-frame exact accuracy with a completed-prediction denominator and end-to-end correct yield with all readable opportunities, including gate rejects and unfinished extraction. Exclude fields marked not applicable. Separate technician-reported fields from observed and inferred fields.

| Observation | Fields | Held-out result |
| --- | --- | --- |
| Nameplate | Make, model, serial, manufacture date | Pending |
| Damage | Room, surface, visible type, rough extent | Pending |
| Physical area | Report abstention where applicable with verified scale. | Pending. Current pipeline leaves area null. |
| Spoken note | Observation fidelity, location, category, follow-up | Pending. The frame runner covers images. Score notes from separate real utterances and independently reviewed transcripts. |

Report measured accuracy by confidence bucket and the number of predictions in each bucket. Report provider latency and elapsed inference separately. Include input, output and thinking tokens where returned, estimated cost, quota errors and missing usage. Include the number of images and completed results. Treat confidence as heuristic. Full-job cost and latency require full-job measurements.

## Five worst actual failures

**Pending held-out scoring.** The runner ranks actual quality and field errors, then writes a shortlist and an editable notes file. Verify each entry against the original, identify evidence for the likely cause, and document any fix or retest. If fewer than five are available, state the actual count.

| Rank | Frame ID and image | Expected and observed result | Confidence | Cause evidence or hypothesis | Fix and retest |
| --- | --- | --- | --- | --- | --- |
| 1–5 | Pending | Pending | Pending | Pending | Pending |

## Reproduce

Use the commands in the collection guide to pull, label, freeze, infer and score. Review the approved archive, `frozen.json`, predictions, `report.json` and `failure_notes.json` alongside the exact build and provider configuration. Verify quota and media approval before inference. [Collection and commands](COLLECTION.md)
