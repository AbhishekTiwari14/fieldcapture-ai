import base64
import hashlib
import json
import tempfile
import unittest
from pathlib import Path
from uuid import uuid4

import httpx
from fastapi.testclient import TestClient
from pydantic import ValidationError

from backend.app.estimates import CATALOG
from backend.app.extraction import extract
from backend.app.main import create_app
from backend.app.provider import GeminiProvider, ModelResult, ProviderError
from backend.app.schemas import CaptureInput, DamageOutput, NoteOutput, PlateOutput, Usage
from backend.app.store import Store

PNG = base64.b64decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+kWZkAAAAASUVORK5CYII=")


def payload(kind="nameplate", **changes):
    observation = {"type": kind}
    if kind == "damage":
        observation.update(room="Kitchen", surface="North wall")
    if kind == "note":
        observation.update(text="Subfloor soft by the cabinet. Check the cabinet base.",
                           original_transcript="note sub floor soft by the cabinet")
    data = dict(schema_version="1.0", captured_at="2026-11-28T02:00:00Z", observation=observation)
    if kind != "note":
        data.update(image=dict(source="meta_dat_mock", png_base64=base64.b64encode(PNG).decode(),
                               sha256=hashlib.sha256(PNG).hexdigest(), width=1, height=1, size_bytes=len(PNG),
                               presentation_time_us=42), quality_status="PASSED")
    return data | changes


def candidate(value, evidence, score=0.99):
    return {"value": value, "evidence": evidence, "model_confidence": score}


class FixtureProvider:
    def __init__(self, output):
        self.output = output
        self.calls = 0

    def generate(self, capture, prompt, schema):
        self.calls += 1
        if isinstance(self.output, Exception):
            raise self.output
        return ModelResult(schema.model_validate(self.output), "test_double", "fixture", Usage(provider_ms=1, attempts=1))


class ExtractionTests(unittest.TestCase):
    def run_extraction(self, kind, output, **changes):
        return extract(FixtureProvider(output), uuid4(), CaptureInput.model_validate(payload(kind, **changes)))

    def test_missing_and_conflicting_values(self):
        result = self.run_extraction("nameplate", {
            "model": candidate("ZX-14", "Model: ZX-14"),
            "serial_number": candidate("00-A19", "S/N: 00-A19"),
            "manufacture_date": candidate("2024", "Copyright 2024"),
        }, ocr_lines=["Model: ZX-11", "S/N: 00-A19"])
        self.assertIsNone(result.fields["make"].value)
        self.assertIsNone(result.fields["model"].value)
        self.assertIn("conflicts", result.fields["model"].reason)
        self.assertEqual(result.fields["serial_number"].value, "00-A19")
        self.assertEqual(result.fields["serial_number"].confidence, 0.88)
        self.assertIsNone(result.fields["manufacture_date"].value)

    def test_ocr_only_explicit_label_and_partial_date(self):
        result = self.run_extraction("nameplate", {}, ocr_lines=["MFG DATE: 2024-03", "Brand: ACME"])
        self.assertEqual(result.fields["manufacture_date"].value, "2024-03")
        self.assertTrue(result.fields["manufacture_date"].requires_review)
        self.assertEqual(result.fields["make"].source, "observed")

    def test_reports_no_hidden_claims_or_area(self):
        result = self.run_extraction("damage", {
            "damage_type": candidate("STAINING", "Hidden mold behind the wall"),
            "rough_size": candidate("LARGE", "Entire room"),
        })
        self.assertEqual(result.fields["room"].value, "Kitchen")
        self.assertEqual(result.fields["surface"].source, "reported")
        for key in ("damage_type", "rough_size", "area_sq_ft"):
            self.assertIsNone(result.fields[key].value)
        self.assertEqual(result.draft_line_items, [])
        with self.assertRaises(ValidationError):
            DamageOutput.model_validate({"area_sq_ft": 15, "damage_type": candidate("MOLD", "Mold")})

    def test_low_score_withholds_estimate_and_high_score_maps_once(self):
        for confidence, expected in ((0.35, []), (0.91, ["FC-WALL-STAIN"])):
            result = self.run_extraction("damage", {
                "damage_type": candidate("STAINING", "Brown discoloration at the base of the wall", confidence),
                "rough_size": candidate("SMALL", "Localized patch bounded in view"),
            })
            self.assertTrue(result.fields["damage_type"].requires_review)
            self.assertEqual([row.code for row in result.draft_line_items], expected)
            self.assertTrue(all(row.quantity is None and row.requires_review and row.capture_ids
                                for row in result.draft_line_items))
        self.assertEqual(len({rule.code for rule in CATALOG}), 12)

    def test_note_only_uses_exact_confirmed_words_and_reported_rules(self):
        result = self.run_extraction("note", {
            "location": candidate("by the cabinet", "by the cabinet"),
            "category": candidate("reported_symptom", "Subfloor soft"),
            "follow_up": candidate("Replace floor", "Replace floor"),
        })
        self.assertEqual(result.fields["observation"].value, payload("note")["observation"]["text"])
        self.assertEqual(result.fields["location"].source, "reported")
        self.assertEqual(result.fields["category"].source, "inferred")
        self.assertIsNone(result.fields["follow_up"].value)
        self.assertEqual(result.draft_line_items[0].code, "FC-SUBFLOOR-CHECK")
        for text in ("No soft subfloor.", "Check if wall is wet.", "Floor was wet.", "Maybe soft subfloor."):
            with self.subTest(text=text):
                result = self.run_extraction("note", {}, observation={"type": "note", "text": text})
                self.assertFalse(result.draft_line_items)


class ApiTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.path = Path(self.directory.name) / "test.sqlite3"
        self.url = f"/v1/jobs/{uuid4()}/captures/{uuid4()}"

    def test_durable_ingest_and_replay_resume_without_repeat_provider_calls(self):
        provider = FixtureProvider({"model": candidate("ZX-002", "Model: ZX-002")})
        with TestClient(create_app(Store(self.path), provider)) as client:
            self.assertFalse(client.put(self.url, json=payload()).json()["extraction"])
            self.assertEqual(provider.calls, 0)
        with TestClient(create_app(Store(self.path), provider)) as client:
            first = client.post(f"{self.url}/extract").json()
            self.assertEqual(first["extraction"]["fields"]["model"]["value"], "ZX-002")
            self.assertEqual(client.put(self.url, json=payload(ocr_lines=["Model ZX-002"])).json(), first)
            self.assertEqual(client.post(f"{self.url}/extract").json(), first)
            self.assertEqual(client.put(self.url, json=payload("damage")).status_code, 409)
            self.assertEqual(provider.calls, 1)

    def test_provider_failure_keeps_record_and_explicit_retry_recovers(self):
        provider = FixtureProvider(ProviderError("provider_timeout", True))
        with TestClient(create_app(Store(self.path), provider)) as client:
            self.assertEqual(client.put(self.url, json=payload("note")).status_code, 200)
            failure = client.post(f"{self.url}/extract").json()
            self.assertEqual(failure["processing"], "FAILED")
            self.assertTrue(failure["retryable"])
            self.assertEqual(client.get(self.url).json(), failure)
            provider.output = {}
            self.assertEqual(client.post(f"{self.url}/extract").json()["processing"], "NEEDS_REVIEW")

    def test_bad_hash_and_malformed_output_fail_safely(self):
        provider = FixtureProvider({"unexpected": "value"})
        with TestClient(create_app(Store(self.path), provider)) as client:
            invalid = payload()
            invalid["image"]["sha256"] = "0" * 64
            self.assertEqual(client.put(self.url, json=invalid).status_code, 422)
            self.assertEqual(client.get(self.url).status_code, 404)
            self.assertEqual(client.put(self.url, json=payload()).status_code, 200)
            self.assertEqual(client.post(f"{self.url}/extract").json()["error"], "invalid_model_output")


class ProviderTests(unittest.TestCase):
    def test_retries_transport_failure_and_rejects_malformed_json(self):
        calls = []

        def mock(request):
            calls.append(json.loads(request.content))
            if len(calls) == 1:
                raise httpx.ReadTimeout("fixture")
            return httpx.Response(200, json={"candidates": [{"finishReason": "STOP", "content": {"parts": [{"text": "{"}]}}]})

        with httpx.Client(transport=httpx.MockTransport(mock)) as client:
            provider = GeminiProvider("fixture", "gemini-2.5-flash", client=client)
            with self.assertRaisesRegex(ProviderError, "invalid_model_output"):
                provider.generate(CaptureInput.model_validate(payload()), "fixture prompt", PlateOutput)
        self.assertEqual(len(calls), 2)
        self.assertEqual(calls[0]["generationConfig"]["responseMimeType"], "application/json")

    def test_quota_is_typed_and_free_tier_does_not_loop(self):
        def quota(_request):
            return httpx.Response(429)

        with httpx.Client(transport=httpx.MockTransport(quota)) as client:
            with self.assertRaises(ProviderError) as failure:
                GeminiProvider("fixture", "gemini-2.5-flash", client=client).generate(
                    CaptureInput.model_validate(payload("note")), "fixture prompt", NoteOutput,
                )
        self.assertEqual(failure.exception.code, "provider_quota")
