# Phase 7A collection and labeling

## Collect on the phone

1. Open FieldCapture, create or open a dedicated evaluation job, and leave it in **Live camera**. In the debug app, choose **Development** or **Held-out** under **Inspection tools → Evaluation capture**. The mode starts off and resets when leaving the job.
2. In **Camera setup → MockDeviceKit**, enable the mock, register and pair it if prompted, power it on, grant permissions, and select **Use rear camera**. Return to the preview and tap **Start camera**. Use permitted views and keep unrelated identifying details out of the frame.
3. Use the usual spoken commands, or tap **Nameplate** or **Damage** under **Manual capture**. For damage, provide the real room and surface. The mode retains one selected genuine DAT frame per completed quality decision, including rejections. Wait for the saved or retained message before the next attempt. Reposition for the next view. A stale or unavailable camera produces no frame. Production Review should stay unchanged. Choose **Off** before saving a regular observation or note.
4. For each shot, jot down the scene group, condition and intended subject independently of the app response. If you deliberately repeat a retake, take the improved view immediately after the failed view and note the pair. Keep quality rejects. Record privacy holds by frame ID in the local exclusion manifest.

## Household shot list

Use physical scene groups and leave previous development scenes in development. If the earlier development kitchen wall included the same surface, choose a different wall for held-out.

| Split | Scene | Shots | Variations |
| --- | --- | ---: | --- |
| Development | Washing-machine label | 6 | Clear, angle, dim, distant, clipped and movement. The earlier washing-machine archive also belongs to development. |
| Development | Previously photographed kitchen wall or a designated development wall | 6 | Clear, dim, close, wider, moving and reflective if naturally present. |
| Development | A designated cupboard door | 4 | Clear, shadow, partial, moving. |
| Development | A designated ceiling patch | 4 | Clear, dim, angle, partial. |
| Held-out | Fridge label and another previously unused, permitted appliance label if accessible | 12 | Bright readable controls, dim, angle, motion, partial framing and varying distance. Collect at least three low-light frames. Label the same physical appliance with the same group across all views. |
| Held-out | Two previously unused wall areas | 10 | Include textured/clean controls and any existing visible condition. At least three low-light frames. |
| Held-out | Different ceiling areas from development | 8 | Include wider context and poorly framed controls. At least two low-light frames. |
| Held-out | A different cupboard, including its interior if permitted | 10 | Include low-light, clear controls, movement and partial crops. At least four low-light frames. |

The current archive has **44 eligible frames and 11 nameplates**. Review at least ten of the 15 visually flagged low-light candidates before collecting more. Reusing physical scenes is allowed. Use the same scene group ID in both splits for repeat subjects. Keep computer screens and people out of the frame. A clean surface is a valid control. Leave damage type and extent absent when evidence supports no visible damage. Keep the rough extent relative to the visible surface and label physical area not applicable unless measured.

## Pull and label independently

From the repository root, run:

```powershell
.venv\Scripts\python.exe -m evaluation.frames pull development
.venv\Scripts\python.exe -m evaluation.frames labels development
.venv\Scripts\python.exe -m evaluation.frames pull held-out
.venv\Scripts\python.exe -m evaluation.frames labels held-out
```

In the matching Git-ignored `private-media/evaluation/<split>/`, open `label-review.html` in a browser. It shows original PNGs and no quality results or OCR. Use the optional visual draft to prefill clear fields and verify it from the original. Reuse scene group IDs for views of the same physical target. Enter overall usability and each condition. For every field, select `visible` and enter the verified value, or choose `unreadable`, `absent` or `not_applicable` and leave the value blank. Inspect the object to distinguish a missing field from one cropped or illegible in this frame. Record ambiguity and linked retakes in the notes. Model and serial comparisons preserve case, punctuation and leading zeros.

Use **Mark remaining conditions No** after checking the listed conditions. Choose **Verify this frame and continue**, then **Download reviewed labels** when done. Replace the split's `labels.json` with the downloaded `<split>-labels.json`. Partial downloads keep verified and unfinished labels separate. For direct JSON entry, set `"verified": true` only after independent review. Use private `exclusions.json` for privacy holds and `scene-overlap.json` for known scene matches, including older development captures. Each maps a frame ID to a reason. Keep every original. The runner uses repeat scene IDs and known matches to report overlap separately. It filters privacy holds before inference, scoring and freezing.

Run `.venv\Scripts\python.exe -m evaluation.frames freeze held-out` after collection and labeling. The app’s Held-out archive is the test split and may include shared scenes. Freeze checks the 40/10/10 coverage, duplicate images and analyzer version, then records the dataset hash and overlap membership. Keep threshold changes in development and disclose any later test policy change.

## Quota and scoring

Open the signed-in [AI Studio rate-limit dashboard](https://aistudio.google.com/rate-limit), select the exact API-key project, and record Gemini 3.5 Flash-Lite RPM, input TPM, and RPD usage and limits. Model availability is separate from remaining quota. Choose a request cap no greater than the remaining daily capacity and keep headroom for other calls. Pace requests for both RPM and TPM. Only quality-passed evaluation frames can call Gemini. No images are sent by collection, labeling, freezing, or scoring.

When the batch is approved for Google free-tier processing and the project limit is known, run the following with the two placeholders replaced by the verified remaining request budget and a safe interval in seconds:

```powershell
.venv\Scripts\python.exe -m evaluation.frames infer held-out --approve-media --limit <requests> --interval <seconds>
.venv\Scripts\python.exe -m evaluation.frames score held-out
```

The runner records one call per eligible frame and stops at quota, authorization or model availability errors. Existing successful results resume by frame ID. After confirming quota again, use `--retry-failed` to retry saved failures while retaining their first outcome. Development uses the same commands with `development` in place of `held-out`.

For an incomplete, unfrozen split, add `--preliminary` to `infer` or `score`. It uses only independently verified labels and writes `report.preliminary.json` with raw, excluded and verified counts. The test split also writes separate `scene-overlap` and `strict-held-out` reports. Development has its own report. These use the same evidence-bound prediction cache as the final run. Pull again when additional frames are captured, regenerate the label sheet, merge the new reference labels and continue. Obtain approval for any newly queued images before sending them.

`report.json` includes quality accept/reject counts, precision and recall, per-field exact match and end-to-end denominators, unreadable and absent abstentions, confidence buckets, timings, reported token usage, estimated cost, and up to five ranked actual failure frames. Pending and rejected observations remain in the end-to-end denominator. Unmeasured fields do not count as abstentions. Inspect each shortlisted original and fill `failure_notes.json` with the cause evidence, fix and retest state. Rerun `score` to include those notes. Keep images, labels, predictions and reports private.
