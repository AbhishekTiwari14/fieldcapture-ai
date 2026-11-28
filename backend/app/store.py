import hashlib
import json
import sqlite3
import time
from contextlib import closing, contextmanager
from pathlib import Path
from uuid import UUID

from .schemas import CaptureInput, CaptureResult

LEASE_SECONDS = 90


class Conflict(Exception):
    pass


class Store:
    def __init__(self, path: Path):
        self.path = path
        path.parent.mkdir(parents=True, exist_ok=True)
        with closing(sqlite3.connect(path)) as db:
            db.execute("PRAGMA journal_mode=WAL")
            db.execute("""CREATE TABLE IF NOT EXISTS captures (
                id TEXT PRIMARY KEY, job_id TEXT NOT NULL, fingerprint TEXT NOT NULL,
                evidence_json TEXT NOT NULL, result_json TEXT NOT NULL,
                attempt INTEGER NOT NULL DEFAULT 0, lease_until REAL NOT NULL DEFAULT 0
            )""")

    @contextmanager
    def transaction(self):
        with closing(sqlite3.connect(self.path, timeout=5)) as db, db:
            db.row_factory = sqlite3.Row
            db.execute("BEGIN IMMEDIATE")
            yield db

    def ingest(self, job: UUID, capture_id: UUID, capture: CaptureInput) -> CaptureResult:
        # OCR is derived on-device. A retry must match the original observation and image.
        fingerprint = hashlib.sha256(json.dumps(capture.model_dump(mode="json", exclude={"ocr_lines"}),
                                               sort_keys=True).encode()).hexdigest()
        result = CaptureResult(capture_id=capture_id, processing="PENDING")
        with self.transaction() as db:
            row = db.execute("SELECT * FROM captures WHERE id=?", (str(capture_id),)).fetchone()
            if row is not None:
                if row["job_id"] != str(job) or row["fingerprint"] != fingerprint:
                    raise Conflict
                return CaptureResult.model_validate_json(row["result_json"])
            db.execute("INSERT INTO captures(id,job_id,fingerprint,evidence_json,result_json) VALUES(?,?,?,?,?)",
                       (str(capture_id), str(job), fingerprint, capture.model_dump_json(), result.model_dump_json()))
        return result

    def get(self, job: UUID, capture: UUID) -> CaptureResult | None:
        with closing(sqlite3.connect(self.path)) as db:
            row = db.execute("SELECT result_json FROM captures WHERE job_id=? AND id=?", (str(job), str(capture))).fetchone()
        return CaptureResult.model_validate_json(row[0]) if row else None

    def claim(self, job: UUID, capture: UUID) -> tuple[CaptureResult, int, CaptureInput | None] | None:
        with self.transaction() as db:
            row = db.execute("SELECT * FROM captures WHERE job_id=? AND id=?", (str(job), str(capture))).fetchone()
            if row is None:
                return None
            current = CaptureResult.model_validate_json(row["result_json"])
            if current.processing in {"COMPLETE", "NEEDS_REVIEW"} or (
                current.processing == "PROCESSING" and row["lease_until"] > time.time()
            ):
                return current, row["attempt"], None
            next_result = CaptureResult(capture_id=capture, processing="PROCESSING")
            attempt = row["attempt"] + 1
            db.execute("UPDATE captures SET result_json=?, attempt=?, lease_until=? WHERE id=?",
                       (next_result.model_dump_json(), attempt, time.time() + LEASE_SECONDS, str(capture)))
            return next_result, attempt, CaptureInput.model_validate_json(row["evidence_json"])

    def finish(self, job: UUID, result: CaptureResult, attempt: int) -> CaptureResult:
        with self.transaction() as db:
            db.execute("UPDATE captures SET result_json=?, lease_until=0 WHERE job_id=? AND id=? AND attempt=?",
                       (result.model_dump_json(), str(job), str(result.capture_id), attempt))
            row = db.execute("SELECT result_json FROM captures WHERE id=? AND job_id=?",
                             (str(result.capture_id), str(job))).fetchone()
            return CaptureResult.model_validate_json(row["result_json"])
