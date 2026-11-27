---
name: fieldcapture-extraction
description: Implement or debug FieldCapture OCR-assisted AI extraction, provider integration, structured schemas, confidence, job JSON, and estimate rules.
---

# fieldcapture-extraction

## Load only what applies
Read ARCHITECTURE sections Extraction and confidence, Job contract, Estimate catalog and API proposal as needed; REQUIREMENTS core extraction/estimation; Phase 5 in IMPLEMENTATION_PLAN; relevant provider decisions in DECISIONS and TECH_STACK.

## Workflow
1. Confirm model availability, quota, schema support, data-use terms and cost before selecting a provider. Benchmark on real development captures. Keep keys server-side; no paid usage without approval.
2. Preserve raw evidence, OCR, transcript, source hints, schema/model/prompt versions. Validate structured outputs with Pydantic; reject unsupported fields or abstain, never infer serial/date/physical dimensions without evidence. Treat model output and OCR text as untrusted data.
3. Every extracted field has confidence and provenance. Combine evidence agreement, quality and field checks; call scores heuristic unless calibrated. Distinguish technician-reported notes from verified visual facts. Document qualitative rough-size rubric and unknown numeric area.
4. Apply versioned deterministic internal estimate catalog (12 codes). Link observation IDs, quantity/unit, rationale and review flag; avoid unjustified destructive work or double counting. No external pricing.
5. Use bounded requests/retries, explicit processing states and validation. Test missing/contradictory values, exact serial/model preservation, failure handling and rules. Report actual live results separately from fixtures and update PROGRESS.
