---
name: fieldcapture-evaluation
description: Plan or run FieldCapture real-frame evaluation, quality thresholds, confidence checks, speech/recovery metrics, failure analysis, hardware research and cost/latency experiments.
---

# fieldcapture-evaluation

## Load only what applies
Read EVALUATION_PLAN and corresponding REQUIREMENTS gates; relevant ARCHITECTURE contracts and phases 4/7/8 of IMPLEMENTATION_PLAN. Preserve existing runs and frozen dataset.

## Workflow
1. Require developer-captured permitted scenes and manually verified ground truth. Minimum held-out 40 frames with 10 nameplates and 10 low-light shots; target 50 held-out + 20 dev. Keep fixtures separate. Record source, hashes, splits, readability, labels and config/version; avoid scene leakage. Never generate real evaluation evidence or numbers.
2. Tune thresholds and prompts on dev only. Freeze held-out configuration. Report quality precision/recall, false accepts/rejects, retakes, accepted-frame field accuracy and end-to-end yield with denominators, correct abstention, confidence bins, voice and recovery metrics as applicable.
3. Retain five actual worst failures: frame IDs, expected/actual, confidence, root-cause evidence, fix and retest status. Label hypotheses; don't hide failed runs or tune on frozen test without disclosure.
4. For stretch, compare identical workload baseline/optimized call counts, list-price and actual costs, median/p95 latency, completion and accuracy; aim to halve one metric, not claim it prematurely. For research, compare paired illumination scenes; distinguish proxy experiment from real glasses. Revise hardware recommendation if evidence contradicts it.
5. Save raw results and reproducible commands. Keep evaluation report factual, small-sample caveats explicit; update PROGRESS. Stop when human capture/annotation is needed.
