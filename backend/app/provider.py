import json
import re
import time
from dataclasses import dataclass
from typing import Protocol

import httpx
from pydantic import BaseModel, ValidationError

from .schemas import CaptureInput, Usage


class ProviderError(Exception):
    def __init__(self, code: str, retryable: bool = False):
        super().__init__(code)
        self.code = code
        self.retryable = retryable


@dataclass
class ModelResult:
    output: BaseModel
    provider: str
    model: str
    usage: Usage


class Provider(Protocol):
    def generate(self, capture: CaptureInput, prompt: str, schema: type[BaseModel]) -> ModelResult: ...


class GeminiProvider:
    def __init__(self, key: str, model: str, *, client: httpx.Client | None = None, max_attempts: int = 2):
        if not re.fullmatch(r"gemini-[a-z0-9.-]+", model):
            raise ValueError("Invalid Gemini model ID")
        self.key = key
        self.model = model
        self.client = client
        if max_attempts not in (1, 2):
            raise ValueError("Gemini attempts must be one or two")
        self.max_attempts = max_attempts

    def generate(self, capture: CaptureInput, prompt: str, schema: type[BaseModel]) -> ModelResult:
        # Keep instructions separate from untrusted text found in the evidence.
        parts = [{"text": json.dumps({
            "observation": capture.observation.model_dump(exclude={"original_transcript"}),
            "ocr_lines": capture.ocr_lines,
        })}]
        if capture.image:
            parts.append({"inlineData": {"mimeType": "image/png", "data": capture.image.png_base64}})
        config = {
            "responseMimeType": "application/json", "responseJsonSchema": schema.model_json_schema(),
            "maxOutputTokens": 1400,
        }
        if self.model.startswith("gemini-2.5-flash"):
            config["thinkingConfig"] = {"thinkingBudget": 0}
        body = {
            "systemInstruction": {"parts": [{"text": prompt}]},
            "contents": [{"role": "user", "parts": parts}],
            "generationConfig": config,
        }
        started = time.monotonic()
        client = self.client or httpx.Client(timeout=httpx.Timeout(12, connect=4))
        try:
            for attempt in range(1, self.max_attempts + 1):
                try:
                    response = client.post(
                        f"https://generativelanguage.googleapis.com/v1beta/models/{self.model}:generateContent",
                        headers={"x-goog-api-key": self.key}, json=body,
                    )
                except httpx.TimeoutException as exc:
                    failure = ProviderError("provider_timeout", True)
                    if attempt == self.max_attempts:
                        raise failure from exc
                except httpx.TransportError as exc:
                    failure = ProviderError("provider_unreachable", True)
                    if attempt == self.max_attempts:
                        raise failure from exc
                else:
                    if response.is_success:
                        return self._decode(response, schema, started, attempt)
                    status = response.status_code
                    # Quota errors need an operator retry after quota replenishes.
                    if status == 429:
                        raise ProviderError("provider_quota", True)
                    if status in (401, 403):
                        raise ProviderError("provider_authorization")
                    if status == 404:
                        raise ProviderError("model_unavailable")
                    if status < 500 or attempt == self.max_attempts:
                        raise ProviderError("provider_request_failed", status >= 500)
                time.sleep(0.3)
        finally:
            if self.client is None:
                client.close()
        raise AssertionError("Provider retry loop did not return")

    def _decode(self, response: httpx.Response, schema: type[BaseModel], started: float, attempts: int) -> ModelResult:
        try:
            envelope = response.json()
            candidate = envelope["candidates"][0]
            if candidate["finishReason"] != "STOP":
                raise ProviderError("model_output_incomplete")
            text = "".join(part.get("text", "") for part in candidate["content"]["parts"] if not part.get("thought"))
            output = schema.model_validate_json(text)
            usage = envelope.get("usageMetadata", {})
            return ModelResult(
                output, "gemini", envelope.get("modelVersion", self.model),
                Usage(input_tokens=usage.get("promptTokenCount"), output_tokens=usage.get("candidatesTokenCount"),
                      thinking_tokens=usage.get("thoughtsTokenCount"), total_tokens=usage.get("totalTokenCount"),
                      provider_ms=round((time.monotonic() - started) * 1000), attempts=attempts,
                      estimated_cost_usd=0.0),
            )
        except (ValidationError, ValueError, KeyError, TypeError, IndexError, AttributeError) as exc:
            raise ProviderError("invalid_model_output") from exc
