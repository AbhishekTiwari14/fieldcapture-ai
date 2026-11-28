import tempfile
import unittest
from pathlib import Path

from evaluation.frames import read, score, write


class ScoringTest(unittest.TestCase):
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
        serial = report["fields"]["nameplate.serial_number"]
        self.assertEqual((serial["correct_abstentions"], serial["unmeasured"]), (1, 2))
        self.assertEqual([failure["frame_id"] for failure in report["five_worst"]], ["b"])
