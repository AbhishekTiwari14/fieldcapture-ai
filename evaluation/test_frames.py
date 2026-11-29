import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch

from evaluation.frames import CONDITIONS, FIELDS, infer, preliminary_set, read, score, score_split, write


class ScoringTest(unittest.TestCase):
    def test_resume_preserves_success_and_rejects_mismatched_evidence(self):
        record = dict(frame_id="prior", quality={"status": "PASSED"}, image={"sha256": "original"})
        options = SimpleNamespace(approve_media=True, retry_failed=True, limit=1, interval=0)
        with tempfile.TemporaryDirectory() as directory:
            folder = Path(directory)
            (folder / "predictions").mkdir()
            dest = folder / "predictions/prior.json"
            entry = {"frame_id": "prior", "sha256": "original", "result": {"fields": {}}}
            write(dest, entry)
            with patch.dict("os.environ", {"GEMINI_API_KEY": "unit-fixture", "FIELDCAPTURE_FREE_TIER_CONFIRMED": "true"}), \
                    patch("dotenv.load_dotenv"), patch("backend.app.extraction.extract") as extract:
                infer(folder, [record], options)
                extract.assert_not_called()
                self.assertEqual(read(dest), entry)
                record["image"]["sha256"] = "changed"
                with self.assertRaisesRegex(ValueError, "Prediction evidence mismatch"):
                    infer(folder, [record], options)
                extract.assert_not_called()

    def test_preliminary_scoring_uses_verified_frames_only_and_keeps_final_report_separate(self):
        records = [
            dict(frame_id=identifier, image={"path": f"{identifier}.png", "sha256": identifier},
                 observation={"type": "nameplate"}, quality={"status": "PASSED"}, gate_ms=20)
            for identifier in ("reviewed", "draft")
        ]
        verified = dict(verified=True, scene_group="fridge", usable=True,
                        conditions=dict.fromkeys(CONDITIONS, False),
                        fields={key: {"readability": "unreadable", "value": None} for key in FIELDS["nameplate"]})
        labels = {"reviewed": verified, "draft": {"verified": False}}
        with tempfile.TemporaryDirectory() as directory:
            folder = Path(directory) / "held-out"
            folder.mkdir()
            other = folder.with_name("development")
            other.mkdir()
            write(other / "labels.json", {"other": {"verified": True, "scene_group": " FRIDGE "}})
            with self.assertRaisesRegex(ValueError, "No frames have independently verified labels"):
                preliminary_set(folder, records, {})
            selected, selected_labels = preliminary_set(folder, records, labels)
            score_split(folder, selected, selected_labels, preliminary={"archive_frames": 2, "verified_frames": 1})
            report = read(folder / "report.preliminary.json")
            self.assertEqual(report["frame_count"], 1)
            self.assertEqual(report["preliminary"], {"archive_frames": 2, "verified_frames": 1})
            self.assertEqual(read(folder / "report.preliminary.scene-overlap.json")["frame_count"], 1)
            self.assertEqual(read(folder / "report.preliminary.strict-held-out.json")["frame_count"], 0)
            self.assertFalse((folder / "report.json").exists())

    def test_rejects_remain_in_denominator_and_missing_predictions_are_not_abstentions(self):
        # Metadata fixtures only. No images are created or added to the evaluation dataset.
        records = [
            dict(frame_id=identifier, image={"path": f"{identifier}.png", "sha256": identifier},
                 observation={"type": "nameplate"}, quality={"status": status}, gate_ms=20)
            for identifier, status in [("a", "PASSED"), ("b", "RETAKE"), ("c", "PASSED")]
        ]
        labels = {
            f["frame_id"]: {"usable": True, "fields": {
                "model": {"readability": "visible", "value": "001-X"},
                "serial_number": {"readability": "unreadable", "value": None},
            }} for f in records
        }
        result = {"fields": {"model": {"value": "001-X", "confidence": .8},
                             "serial_number": {"value": None, "confidence": 0}},
                  "usage": {"provider_ms": 10, "input_tokens": 8}}
        with tempfile.TemporaryDirectory() as directory:
            folder = Path(directory)
            (folder / "predictions").mkdir()
            write(folder / "predictions/a.json", {"frame_id": "a", "sha256": "a", "result": result})
            score(folder, records, labels)
            report = read(folder / "report.json")
        self.assertEqual(report["fields"]["nameplate.model"]["exact_accuracy"], 1)
        self.assertEqual(report["fields"]["nameplate.model"]["end_to_end_visible_yield"], 1 / 3)
        self.assertEqual(report["fields"]["nameplate.model"]["end_to_end_usable_visible_yield"], 1 / 3)
        self.assertEqual(report["fields"]["nameplate.model"]["visible_accepted"], 2)
        serial = report["fields"]["nameplate.serial_number"]
        self.assertEqual((serial["correct_abstentions"], serial["unmeasured"]), (1, 2))
        self.assertEqual([failure["frame_id"] for failure in report["five_worst"]], ["b"])
