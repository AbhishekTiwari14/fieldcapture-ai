# Three genuine walkthrough JSON records

Collect three fresh, distinct jobs using the final candidate build. These steps create the records. Existing development exports and the sync test notes remain development evidence.

## On the phone

1. Confirm **Live camera → Inspection tools → Evaluation capture → Off**, the final APK and Git revision, approved scenes, and available provider quota if requesting extraction. Set up the MockDeviceKit rear camera and offline English speech using the README.
2. Create a new job for each walkthrough below. Use the spoken commands and review the saved original after each image. Provide the actual room and surface. Speak only observations you can confirm.

   | Job | Suggested genuine observations |
   | --- | --- |
   | Appliance and wall inspection | A readable appliance label, a real visible wall condition or clean control, and a spoken observation about what you saw. |
   | Cupboard and kitchen inspection | A different available label if useful, a permitted cabinet or cupboard surface, and a spoken note about its visible condition or access. |
   | Ceiling or utility inspection | A ceiling or utility surface and a spoken observation. Include another actual label or view if it belongs to the walkthrough. |

3. Save at least one DAT image and one confirmed spoken note in each job. Across the three jobs show every supported observation type. If the actual evidence triggers a draft line item, retain the estimate with its evidence reference and review flag. Unavailable fields and quantities stay null. If possible, allow synchronization and extraction; preserve and label any genuinely pending or failed state.
4. Open **Review** and confirm the record counts and previews. Tap **Export JSON**, choose **Downloads**, leave the default `fieldcapture-<job-uuid>.json` filename, and tap **Save**. Use a new file for the final export. Record the three exact filenames.

## Copy and verify the bundle

Run this from the project root in Windows PowerShell. It prompts for the three exact filenames, copies the original document bytes and resolves each relative evidence path into a private per-job folder. It prints job UUIDs and verification status without printing note text or extracted serial numbers.

```powershell
$env:FIELDCAPTURE_WALKTHROUGH_EXPORTS = ConvertTo-Json -InputObject @(
    (Read-Host "Exact Downloads filename for walkthrough 1"),
    (Read-Host "Exact Downloads filename for walkthrough 2"),
    (Read-Host "Exact Downloads filename for walkthrough 3")
) -Compress
@'
import hashlib, json, os, shutil, subprocess
from pathlib import Path
from uuid import UUID

adb = shutil.which("adb") or str(Path(os.environ["LOCALAPPDATA"]) /
    "Android/Sdk/platform-tools/adb.exe")

def read(*args):
    return subprocess.check_output([adb, "exec-out", *args], timeout=30)

def preserve(path, contents):
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists() and path.read_bytes() != contents:
        raise SystemExit(f"Existing bundle differs for {path.name}")
    if not path.exists():
        path.write_bytes(contents)

jobs = set()
filenames = json.loads(os.environ["FIELDCAPTURE_WALKTHROUGH_EXPORTS"])
assert len(filenames) == 3 and len(set(filenames)) == 3
for filename in filenames:
    job_id = str(UUID(filename.removeprefix("fieldcapture-").removesuffix(".json")))
    if filename != f"fieldcapture-{job_id}.json" or job_id in jobs:
        raise SystemExit("Expected three distinct default export filenames.")
    document = read("cat", f"/sdcard/Download/{filename}")
    job = json.loads(document)
    assert job["job_id"] == job_id and job["schema_version"] == "1.0"
    folder = Path("private-media/submission-walkthroughs") / job_id
    image_count = 0
    spoken_count = 0
    capture_ids = set()
    for capture in job["captures"]:
        capture_id = str(UUID(capture["capture_id"]))
        assert capture_id not in capture_ids
        capture_ids.add(capture_id)
        spoken_count += bool(capture["observation"].get("original_transcript"))
        evidence = capture.get("evidence")
        if not evidence:
            continue
        relative = f"evidence/{capture_id}.png"
        assert evidence["path"] == relative and evidence["source"] in ("meta_dat", "meta_dat_mock")
        png = read("run-as", "com.conzo.fieldcapture", "cat", f"files/{relative}")
        assert len(png) == evidence["size_bytes"] and hashlib.sha256(png).hexdigest() == evidence["sha256"]
        preserve(folder / relative, png)
        image_count += 1
    assert image_count and spoken_count, "Each job needs a DAT image and a confirmed spoken note."
    assert all(set(item["capture_ids"]) <= capture_ids for item in job["draft_line_items"])
    preserve(folder / filename, document)
    jobs.add(job_id)
    print(f"Verified {job_id}, {image_count} images and {spoken_count} spoken notes")
'@ | .venv\Scripts\python.exe -
Remove-Item Env:FIELDCAPTURE_WALKTHROUGH_EXPORTS
```

Keep each job JSON beside its `evidence/` folder. Open every copy and verify permissions to share the photographed scene, text and original transcript. Share only the approved bundle, using the agreed submission channel. Keep the original private archive intact.
