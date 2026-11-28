"""Compare Gemini candidates on the private developer-approved Phase 4 archive."""
import argparse
import base64
import hashlib
import json
import os
from datetime import datetime, timezone
from pathlib import Path
from time import perf_counter
from uuid import UUID

from dotenv import load_dotenv

from backend.app.extraction import extract
from backend.app.provider import GeminiProvider, ProviderError
from backend.app.schemas import CaptureInput

MODELS = ("gemini-2.5-flash", "gemini-3.1-flash-lite")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--archive", type=Path, required=True)
    parser.add_argument("--damage-room")
    parser.add_argument("--damage-surface")
    parser.add_argument("--nameplates-only", action="store_true")
    parser.add_argument("--models", nargs="+", choices=(*MODELS, "gemini-3.5-flash-lite"), default=MODELS)
    args = parser.parse_args()
    if not args.nameplates_only and not (args.damage_room and args.damage_surface):
        parser.error("Supply the original damage room and surface or select --nameplates-only.")
    load_dotenv()
    key = os.getenv("GEMINI_API_KEY", "").strip()
    if not key or os.getenv("FIELDCAPTURE_FREE_TIER_CONFIRMED", "").lower() != "true":
        parser.exit(2, "Configure a billing-disabled project key and confirm free-tier processing permission first.\n")
    archive = args.archive.resolve()
    private_dir = Path("private-media").resolve()
    if not archive.is_relative_to(private_dir):
        parser.error("Use an archive under the Git-ignored private-media directory.")
    archive_manifest = json.loads((archive / "manifest.json").read_text(encoding="utf-8"))
    captures = []
    for entry in archive_manifest["accepted"]:
        if args.nameplates_only and entry["capture_kind"] != "nameplate":
            continue
        image_path = (archive / entry["file"]).resolve()
        if not image_path.is_relative_to(archive):
            raise ValueError("Evidence path outside development archive")
        png = image_path.read_bytes()
        if hashlib.sha256(png).hexdigest() != entry["sha256"]:
            raise ValueError("Development image hash mismatch")
        kind = entry["capture_kind"]
        observation = {"type": kind}
        if kind == "damage":
            observation.update(room=args.damage_room, surface=args.damage_surface)
        image = {key: entry[key] for key in ("source", "sha256", "size_bytes", "width", "height", "presentation_time_us")}
        image["png_base64"] = base64.b64encode(png).decode("ascii")
        captures.append((entry, CaptureInput.model_validate({
            "schema_version": "1.0", "captured_at": entry["captured_at"], "quality_status": entry["quality"]["status"],
            "observation": observation, "image": image,
        })))
    output_dir = archive / "extraction"
    output_dir.mkdir(exist_ok=True)
    # Keep each run, including failed calls. The archive has no OCR lines or readability truth.
    output_file = output_dir / f"{datetime.now(timezone.utc):%Y%m%dT%H%M%S%fZ}.jsonl"
    with output_file.open("x", encoding="utf-8") as output:
        for model in args.models:
            provider = GeminiProvider(key, model)
            for entry, request in captures:
                row = {"model_requested": model, "capture_id": entry["capture_id"],
                       "capture_kind": entry["capture_kind"], "ocr_available": False, "ground_truth_verified": False}
                started = perf_counter()
                try:
                    result = extract(provider, UUID(entry["capture_id"]), request)
                    row["result"] = result.model_dump(mode="json")
                    status = result.usage.model_dump(exclude_none=True)
                except ProviderError as exc:
                    row["error"] = exc.code
                    status = {"error": exc.code}
                row["elapsed_ms"] = round((perf_counter() - started) * 1000)
                output.write(json.dumps(row) + "\n")
                output.flush()
                print(model, entry["capture_kind"], row["elapsed_ms"], status, flush=True)
    print(f"Private field results saved to {output_file}")


if __name__ == "__main__":
    main()
