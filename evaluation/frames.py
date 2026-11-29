"""Private DAT evaluation collection, labels, inference and scoring."""
import argparse
import base64
import hashlib
import json
import math
import os
from collections import Counter, defaultdict
from pathlib import Path
import shutil
import statistics
import subprocess
import time
from uuid import UUID

ROOT = Path("private-media/evaluation")
SPLITS = ("development", "held-out")
FIELDS = {
    "nameplate": ("make", "model", "serial_number", "manufacture_date"),
    "damage": ("room", "surface", "damage_type", "rough_size", "area_sq_ft"),
}
MODEL = "gemini-3.5-flash-lite"
CONDITIONS = ("low_light", "blur", "framing", "overexposure")


def read(path):
    return json.loads(path.read_text(encoding="utf-8"))


def encode(value):
    return json.dumps(value, sort_keys=True, ensure_ascii=False, indent=2).encode() + b"\n"


def write(path, value):
    temporary = path.with_suffix(path.suffix + ".tmp")
    temporary.write_bytes(encode(value))
    temporary.replace(path)


def digest(data):
    return hashlib.sha256(data).hexdigest()


def validate(frame, png):
    identifier = str(UUID(frame["frame_id"]))
    image = frame["image"]
    if (image["path"] != f"{identifier}.png" or image["source"] not in {"meta_dat", "meta_dat_mock"}
            or not png.startswith(b"\x89PNG\r\n\x1a\n") or len(png) != image["size_bytes"]
            or digest(png) != image["sha256"] or frame["observation"]["type"] not in FIELDS
            or frame["quality"]["status"] not in {"PASSED", "RETAKE"}):
        raise ValueError(f"Invalid DAT evidence for {identifier}")


def frames(folder):
    records = []
    for path in sorted((folder / "frames").glob("*.json")):
        frame = read(path)
        if path.stem != str(UUID(frame["frame_id"])) or frame["split"] != folder.name:
            raise ValueError(f"Frame ID or split mismatch in {path.name}")
        png = (path.parent / f"{path.stem}.png").read_bytes()
        validate(frame, png)
        records.append(frame)
    return records


def pull(folder):
    if (folder / "frozen.json").exists():
        raise ValueError("This split is frozen.")
    adb = shutil.which("adb") or str(Path(os.environ["LOCALAPPDATA"]) / "Android/Sdk/platform-tools/adb.exe")
    device = f"files/evaluation/{folder.name}"
    prefix = [adb, "exec-out", "run-as", "com.conzo.fieldcapture"]
    names = subprocess.check_output(prefix + ["ls", device], timeout=20).decode().split()
    dest = folder / "frames"
    dest.mkdir(parents=True, exist_ok=True)
    for name in names:
        if not name.endswith(".json"):
            continue
        identifier = str(UUID(Path(name).stem))
        if name != f"{identifier}.json":
            raise ValueError("Unexpected device archive filename")
        frame = json.loads(subprocess.check_output(prefix + ["cat", f"{device}/{name}"], timeout=20))
        png = subprocess.check_output(prefix + ["cat", f"{device}/{identifier}.png"], timeout=20)
        validate(frame, png)
        if frame["split"] != folder.name or frame["frame_id"] != identifier:
            raise ValueError("Device frame is in the wrong split")
        for path, data in ((dest / f"{identifier}.png", png), (dest / name, encode(frame))):
            if path.exists() and path.read_bytes() != data:
                raise ValueError(f"Local archive conflict for {identifier}")
            if not path.exists():
                path.write_bytes(data)
    print(f"{len(frames(folder))} verified frames in {dest}")


def label_sheet(folder, records):
    path = folder / "labels.json"
    labels = read(path) if path.exists() else {}
    for frame in records:
        identifier = frame["frame_id"]
        labels.setdefault(identifier, {
            "scene_group": "", "usable": None, "conditions": dict.fromkeys(CONDITIONS),
            "fields": {key: {"readability": None, "value": None} for key in FIELDS[frame["observation"]["type"]]},
            "notes": "",
        })
    write(path, labels)
    queue = [{"id": f["frame_id"], "type": f["observation"]["type"], "time": f["captured_at"]}
             for f in sorted(records, key=lambda item: item["captured_at"])]
    draft_path = folder / "draft-references.json"
    bundle = {"split": folder.name, "frames": queue, "labels": labels,
              "drafts": read(draft_path) if draft_path.exists() else {}, "exclusions": exclusions(folder, records)}
    (folder / "label-queue.js").write_bytes(b"window.fieldCaptureLabels = " + encode(bundle))
    shutil.copyfile(Path(__file__).with_name("labels.html"), folder / "label-review.html")


def check_labels(records, labels):
    if set(labels) != {frame["frame_id"] for frame in records}:
        raise ValueError("The label sheet must match the frame IDs.")
    for frame in records:
        identifier = frame["frame_id"]
        label = labels[identifier]
        if not label["scene_group"].strip() or type(label["usable"]) is not bool:
            raise ValueError(f"Missing independent quality label for {identifier}")
        if set(label["conditions"]) != set(CONDITIONS) or any(type(x) is not bool for x in label["conditions"].values()):
            raise ValueError(f"Unlabeled conditions for {identifier}")
        if set(label["fields"]) != set(FIELDS[frame["observation"]["type"]]):
            raise ValueError(f"Incomplete field labels for {identifier}")
        for field in label["fields"].values():
            state = field["readability"]
            if state not in {"visible", "unreadable", "absent", "not_applicable"} or (
                (state == "visible") != (field["value"] is not None)
            ):
                raise ValueError(f"Unlabeled field or invalid value for {identifier}")


def signature(records, labels):
    return digest(encode({"frames": records, "labels": labels}))


def exclusions(folder, records):
    path = folder / "exclusions.json"
    items = read(path) if path.exists() else {}
    if set(items) - {f["frame_id"] for f in records} or any(not reason.strip() for reason in items.values()):
        raise ValueError("Exclusions need a recorded reason and an archived frame ID.")
    return items


def scene_overlap(folder, records, labels):
    path = folder.with_name("development") / "labels.json"
    development = read(path) if path.exists() else {}
    groups = {item["scene_group"].strip().casefold() for item in development.values() if item["scene_group"].strip()}
    path = folder / "scene-overlap.json"
    known = read(path) if path.exists() else {}
    return sorted(f["frame_id"] for f in records if f["frame_id"] in known or
                  labels[f["frame_id"]]["scene_group"].strip().casefold() in groups)


def preliminary_set(folder, records, labels):
    selected = [f for f in records if labels.get(f["frame_id"], {}).get("verified") is True]
    if not selected:
        raise ValueError("No frames have independently verified labels.")
    labels = {f["frame_id"]: labels[f["frame_id"]] for f in selected}
    check_labels(selected, labels)
    other = folder.with_name("development" if folder.name == "held-out" else "held-out")
    other_frames = frames(other)
    hashes = {f["image"]["sha256"] for f in selected}
    if hashes & {f["image"]["sha256"] for f in other_frames}:
        raise ValueError("Development and evaluation share an identical frame.")
    return selected, labels


def freeze(folder, records, labels):
    if folder.name != "held-out" or len(records) < 40:
        raise ValueError("Freeze requires at least 40 evaluation frames, including shared and unseen scenes.")
    if len({f["image"]["sha256"] for f in records}) != len(records):
        raise ValueError("Evaluation contains identical frames.")
    if (sum(f["observation"]["type"] == "nameplate" for f in records) < 10
            or sum(item["conditions"]["low_light"] for item in labels.values()) < 10):
        raise ValueError("Freeze needs at least 10 nameplates and 10 low-light frames.")
    other = folder.with_name("development")
    other_frames = frames(other)
    if other_frames:
        other_exclusions = exclusions(other, other_frames)
        other_frames = [f for f in other_frames if f["frame_id"] not in other_exclusions]
        if {f["image"]["sha256"] for f in records} & {f["image"]["sha256"] for f in other_frames}:
            raise ValueError("Development and evaluation share an identical frame.")
    versions = sorted({frame["quality"]["assessment_version"] for frame in records})
    if len(versions) != 1:
        raise ValueError("Use one analyzer version for held-out collection.")
    stamp = {"dataset_sha256": signature(records, labels), "frames": len(records), "analyzer_versions": versions,
             "scene_overlap_ids": scene_overlap(folder, records, labels)}
    path = folder / "frozen.json"
    if path.exists() and read(path) != stamp:
        raise ValueError("The frozen dataset changed.")
    write(path, stamp)


def infer(folder, records, args):
    from dotenv import load_dotenv
    from backend.app.extraction import extract
    from backend.app.provider import GeminiProvider, ProviderError
    from backend.app.schemas import CaptureInput

    load_dotenv()
    key = os.getenv("GEMINI_API_KEY", "").strip()
    if not args.approve_media or not key or os.getenv("FIELDCAPTURE_FREE_TIER_CONFIRMED", "").lower() != "true":
        raise ValueError("Confirm the free-tier project and approve this batch of images first.")
    provider = GeminiProvider(key, MODEL, max_attempts=1)
    output = folder / "predictions"
    output.mkdir(exist_ok=True)
    queued = [f for f in records if f["quality"]["status"] == "PASSED" and not f.get("extraction")]
    sent = 0
    for frame in queued:
        identifier = frame["frame_id"]
        dest = output / f"{identifier}.json"
        if dest.exists():
            previous = read(dest)
            if previous["frame_id"] != identifier or previous["sha256"] != frame["image"]["sha256"]:
                raise ValueError(f"Prediction evidence mismatch for {identifier}")
            if not args.retry_failed or previous.get("result"):
                continue
        raw = (folder / "frames" / frame["image"]["path"]).read_bytes()
        image = {key: val for key, val in frame["image"].items() if key not in {"path", "availability"}}
        image["png_base64"] = base64.b64encode(raw).decode()
        observation = {key: val for key, val in frame["observation"].items() if key != "fields"}
        request = CaptureInput.model_validate(dict(schema_version="1.0", captured_at=frame["captured_at"],
            observation=observation, image=image, ocr_lines=frame["ocr_lines"], quality_status="PASSED"))
        if sent:
            time.sleep(args.interval)
        started = time.monotonic()
        entry = {"frame_id": identifier, "sha256": image["sha256"], "model_requested": MODEL}
        try:
            entry["result"] = extract(provider, UUID(identifier), request).model_dump(mode="json")
        except ProviderError as failure:
            entry["error"] = failure.code
        entry["elapsed_ms"] = round((time.monotonic() - started) * 1000)
        if dest.exists():
            history = output / "history"
            history.mkdir(exist_ok=True)
            write(history / f"{identifier}-{time.time_ns()}.json", read(dest))
        write(dest, entry)
        sent += 1
        if sent >= args.limit or entry.get("error") in {"provider_quota", "provider_authorization", "model_unavailable"}:
            break
    print(f"Recorded {sent} request outcomes in {output}")


def normal(field, value):
    if field in {"model", "serial_number"}:
        return str(value).strip()
    text = " ".join(str(value).strip().split())
    return text.casefold() if field in {"make", "room", "surface", "damage_type", "rough_size"} else text


def latency(values):
    ordered = sorted(values)
    return {"n": len(values), "median_ms": statistics.median(ordered) if ordered else None,
            "p95_ms": ordered[math.ceil(.95 * len(ordered)) - 1] if ordered else None}


def score(folder, records, labels, *, preliminary=None, cohort=None):
    quality, status, fields, bins = Counter(), Counter(), defaultdict(Counter), defaultdict(Counter)
    condition_quality = defaultdict(Counter)
    failures, provider_times, wall_times, usage = [], [], [], Counter()
    for frame in records:
        fid = frame["frame_id"]
        label = labels[fid]
        accepted = frame["quality"]["status"] == "PASSED"
        verdict = ("true_accept" if label["usable"] else "false_accept") if accepted else (
            "false_reject" if label["usable"] else "true_reject")
        quality[verdict] += 1
        for condition, present in label.get("conditions", {}).items():
            if present:
                condition_quality[condition][verdict] += 1
        issues = []
        if verdict.startswith("false_"):
            issues.append({"issue": verdict, "expected_usable": label["usable"], "quality": frame["quality"]})
        path = folder / "predictions" / f"{fid}.json"
        prediction = read(path) if path.exists() else {}
        if prediction and (prediction["sha256"] != frame["image"]["sha256"] or prediction["frame_id"] != fid):
            raise ValueError(f"Prediction evidence mismatch for {fid}")
        result = (prediction.get("result") or frame.get("extraction")) if accepted else None
        status["rejected" if not accepted else "complete" if result else prediction.get("error", "pending")] += 1
        if "elapsed_ms" in prediction:
            wall_times.append(prediction["elapsed_ms"])
        if result:
            meter = result["usage"]
            provider_times.append(meter["provider_ms"])
            for key in ("input_tokens", "output_tokens", "thinking_tokens", "total_tokens", "estimated_cost_usd"):
                if meter.get(key) is not None:
                    usage[key] += meter[key]
        for key, truth in label["fields"].items():
            readability = truth["readability"]
            if readability == "not_applicable":
                continue
            measured = fields[f"{frame['observation']['type']}.{key}"]
            visible = readability == "visible"
            measured["visible_total" if visible else "unknown_total"] += 1
            measured["visible_accepted"] += int(visible and accepted)
            measured["usable_visible_total"] += int(visible and label["usable"])
            if not result or key not in result["fields"]:
                measured["unmeasured"] += 1
                continue
            extracted = result["fields"][key]
            value, confidence = extracted["value"], extracted["confidence"]
            correct = visible and value is not None and normal(key, value) == normal(key, truth["value"])
            measured["visible_scored" if visible else "unknown_scored"] += 1
            measured["exact_matches"] += int(correct)
            measured["usable_exact_matches"] += int(correct and label["usable"])
            measured["abstentions"] += int(value is None)
            measured["correct_abstentions"] += int(not visible and value is None)
            measured["unsupported_claims"] += int(not visible and value is not None)
            if value is not None:
                bucket = "0.00–0.49" if confidence < .5 else "0.50–0.79" if confidence < .8 else "0.80–1.00"
                bins[bucket]["predictions"] += 1
                bins[bucket]["correct"] += int(correct)
            if (visible and not correct) or (not visible and value is not None):
                issues.append(dict(issue="field_error", field=key, expected=truth, actual=value, confidence=confidence,
                                   evidence=extracted.get("evidence", []), reason=extracted.get("reason")))
        if issues:
            severity = sum(3 if e["issue"] == "false_accept" else 2 if e["issue"] == "false_reject"
                           else 1 + (e["confidence"] or 0) for e in issues)
            failures.append(dict(frame_id=fid, image=frame["image"]["path"], severity=severity, issues=issues))
    def ratio(numerator, denominator):
        return numerator / denominator if denominator else None
    for measured in fields.values():
        measured["exact_accuracy"] = ratio(measured["exact_matches"], measured["visible_scored"])
        measured["accepted_visible_coverage"] = ratio(measured["visible_scored"], measured["visible_accepted"])
        measured["end_to_end_visible_yield"] = ratio(measured["exact_matches"], measured["visible_total"])
        measured["end_to_end_usable_visible_yield"] = ratio(measured["usable_exact_matches"], measured["usable_visible_total"])
        measured["unknown_abstention_rate"] = ratio(measured["correct_abstentions"], measured["unknown_scored"])
    for bucket in bins.values():
        bucket["accuracy"] = ratio(bucket["correct"], bucket["predictions"])
    ranked = sorted(failures, key=lambda item: (-item["severity"], item["frame_id"]))
    notes_path = folder / "failure_notes.json"
    notes = read(notes_path) if notes_path.exists() else {}
    for failure in ranked[:5]:
        notes.setdefault(failure["frame_id"], {"cause_evidence": "", "fix": "", "retest_status": ""})
        failure["annotation"] = notes[failure["frame_id"]]
    write(notes_path, notes)
    report = dict(frame_count=len(records), quality=dict(quality), condition_quality=condition_quality,
                  extraction_status=status, fields=fields,
                  confidence_bins=bins, quality_latency=latency([f["gate_ms"] for f in records]),
                  provider_latency=latency(provider_times), extraction_elapsed=latency(wall_times),
                  reported_usage=usage, five_worst=ranked[:5])
    report["quality"]["accept_precision"] = ratio(quality["true_accept"], quality["true_accept"] + quality["false_accept"])
    report["quality"]["accept_recall"] = ratio(quality["true_accept"], quality["true_accept"] + quality["false_reject"])
    if preliminary is not None:
        report["preliminary"] = preliminary
    suffix = ".preliminary" if preliminary is not None else ""
    if cohort:
        report["cohort"] = cohort
        suffix += f".{cohort}"
    report_path = folder / f"report{suffix}.json"
    write(report_path, report)
    print(f"Report in {report_path}")


def score_split(folder, records, labels, *, preliminary=None, overlap=None):
    score(folder, records, labels, preliminary=preliminary)
    if folder.name == "held-out":
        overlap = set(scene_overlap(folder, records, labels) if overlap is None else overlap)
        for cohort, shared in (("scene-overlap", True), ("strict-held-out", False)):
            rows = [f for f in records if (f["frame_id"] in overlap) == shared]
            score(folder, rows, labels, preliminary=preliminary, cohort=cohort)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=("pull", "labels", "freeze", "infer", "score"))
    parser.add_argument("split", choices=SPLITS)
    parser.add_argument("--limit", type=int, help="Maximum generation requests for this invocation")
    parser.add_argument("--interval", type=float, help="Minimum seconds between generation requests")
    parser.add_argument("--approve-media", action="store_true")
    parser.add_argument("--retry-failed", action="store_true")
    parser.add_argument("--preliminary", action="store_true", help="Use only verified labels before the final freeze")
    args = parser.parse_args()
    folder = ROOT / args.split
    if args.command == "pull":
        return pull(folder)
    records = frames(folder)
    if not records:
        parser.error("No collected frames.")
    if args.command == "labels":
        if (folder / "frozen.json").exists():
            parser.error("Labels are frozen.")
        return label_sheet(folder, records)
    labels = read(folder / "labels.json")
    archived_count = len(records)
    excluded = exclusions(folder, records)
    records = [f for f in records if f["frame_id"] not in excluded]
    labels = {fid: label for fid, label in labels.items() if fid not in excluded}
    if not records:
        parser.error("All archived frames are excluded from evaluation.")
    if args.preliminary:
        if args.command not in {"infer", "score"} or (folder / "frozen.json").exists():
            parser.error("Preliminary inference and scoring require an unfrozen split.")
        selected, labels = preliminary_set(folder, records, labels)
        if args.command == "score":
            return score_split(folder, selected, labels, preliminary={
                "archive_frames": archived_count, "excluded_frames": len(excluded), "verified_frames": len(selected),
                "verified_subset_sha256": signature(selected, labels),
                "unverified_frames": len(records) - len(selected),
            })
        records = selected
    else:
        check_labels(records, labels)
        if args.command == "freeze":
            return freeze(folder, records, labels)
        if args.split == "held-out" and read(folder / "frozen.json")["dataset_sha256"] != signature(records, labels):
            parser.error("Held-out data differ from the frozen hash.")
    if args.command == "infer":
        if args.limit is None or args.limit < 1 or args.interval is None or not math.isfinite(args.interval) or args.interval < 0:
            parser.error("Set --limit and --interval from the project quota.")
        return infer(folder, records, args)
    overlap = read(folder / "frozen.json").get("scene_overlap_ids") if args.split == "held-out" else None
    return score_split(folder, records, labels, overlap=overlap)


if __name__ == "__main__":
    main()
