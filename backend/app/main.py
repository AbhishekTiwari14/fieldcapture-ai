import logging
import os
from pathlib import Path
from uuid import UUID

from dotenv import load_dotenv
from fastapi import FastAPI, HTTPException, Request
from pydantic import ValidationError
from starlette.concurrency import run_in_threadpool

from .extraction import extract
from .provider import GeminiProvider, Provider, ProviderError
from .schemas import MAX_REQUEST_BYTES, CaptureInput, CaptureResult
from .store import Conflict, Store

logger = logging.getLogger(__name__)


def create_app(store: Store, provider: Provider | None = None) -> FastAPI:
    app = FastAPI(title="FieldCapture", version="1.0")

    @app.get("/health")
    def health():
        return {"status": "ok", "provider_configured": provider is not None}

    @app.put("/v1/jobs/{job_id}/captures/{capture_id}", response_model=CaptureResult)
    async def ingest(job_id: UUID, capture_id: UUID, request: Request):
        body = bytearray()
        async for chunk in request.stream():
            if len(body) + len(chunk) > MAX_REQUEST_BYTES:
                raise HTTPException(413, "capture_too_large")
            body.extend(chunk)
        try:
            capture = CaptureInput.model_validate_json(body)
        except ValidationError as exc:
            raise HTTPException(422, "invalid_capture_or_evidence") from exc
        try:
            return await run_in_threadpool(store.ingest, job_id, capture_id, capture)
        except Conflict as exc:
            raise HTTPException(409, "capture_identity_conflict") from exc

    @app.get("/v1/jobs/{job_id}/captures/{capture_id}", response_model=CaptureResult)
    def status(job_id: UUID, capture_id: UUID):
        result = store.get(job_id, capture_id)
        if result is None:
            raise HTTPException(404, "capture_not_found")
        return result

    @app.post("/v1/jobs/{job_id}/captures/{capture_id}/extract", response_model=CaptureResult)
    def run_extraction(job_id: UUID, capture_id: UUID):
        claim = store.claim(job_id, capture_id)
        if claim is None:
            raise HTTPException(404, "capture_not_found")
        current, attempt, capture = claim
        if capture is None:
            return current
        try:
            if provider is None:
                raise ProviderError("provider_not_configured")
            extraction = extract(provider, capture_id, capture)
            needs_review = any(field.requires_review for field in extraction.fields.values())
            result = CaptureResult(capture_id=capture_id, processing="NEEDS_REVIEW" if needs_review else "COMPLETE",
                                   extraction=extraction)
        except ProviderError as exc:
            result = CaptureResult(capture_id=capture_id, processing="FAILED", error=exc.code, retryable=exc.retryable)
        except ValidationError:
            result = CaptureResult(capture_id=capture_id, processing="FAILED", error="invalid_model_output")
        except Exception:
            logger.error("Extraction failed unexpectedly")
            result = CaptureResult(capture_id=capture_id, processing="FAILED", error="extraction_failed", retryable=True)
        return store.finish(job_id, result, attempt)

    return app


def from_env() -> FastAPI:
    load_dotenv()
    key = os.getenv("GEMINI_API_KEY", "").strip()
    model = os.getenv("GEMINI_MODEL", "gemini-3.5-flash-lite")
    free_tier = os.getenv("FIELDCAPTURE_FREE_TIER_CONFIRMED", "").lower() == "true"
    provider = GeminiProvider(key, model) if key and free_tier else None
    return create_app(Store(Path(os.getenv("FIELDCAPTURE_DB", "runtime/fieldcapture.sqlite3"))), provider)
