import base64
import binascii
import hashlib
from typing import Annotated, Literal
from uuid import UUID

from pydantic import AwareDatetime, BaseModel, ConfigDict, Field, StringConstraints, model_validator

MAX_IMAGE_BYTES = 4 * 1024 * 1024
MAX_REQUEST_BYTES = 6 * 1024 * 1024
Text = Annotated[str, StringConstraints(strip_whitespace=True, min_length=1, max_length=300)]
Transcript = Annotated[str, StringConstraints(min_length=1, max_length=12_000)]
DamageType = Literal["STAINING", "PEELING", "CRACKING", "WARPING", "SWELLING", "DELAMINATION", "SURFACE_DEPOSITS", "MATERIAL_LOSS"]
RoughSize = Literal["SMALL", "MEDIUM", "LARGE"]


class StrictModel(BaseModel):
    model_config = ConfigDict(extra="forbid", allow_inf_nan=False)


class Nameplate(StrictModel):
    type: Literal["nameplate"]


class Damage(StrictModel):
    type: Literal["damage"]
    room: Text
    surface: Text


class Note(StrictModel):
    type: Literal["note"]
    text: Transcript
    original_transcript: Transcript | None = None

    @model_validator(mode="after")
    def verify_note(self):
        if not self.text.strip():
            raise ValueError("Confirmed note is blank")
        return self


class Image(StrictModel):
    source: Literal["meta_dat_mock", "meta_dat"]
    sha256: Annotated[str, StringConstraints(pattern=r"^[0-9a-f]{64}$")]
    size_bytes: int = Field(ge=33, le=MAX_IMAGE_BYTES)
    width: int = Field(gt=0, le=4096)
    height: int = Field(gt=0, le=4096)
    presentation_time_us: int
    png_base64: str = Field(max_length=4 * ((MAX_IMAGE_BYTES + 2) // 3))

    @model_validator(mode="after")
    def verify_bytes(self):
        try:
            png = base64.b64decode(self.png_base64, validate=True)
        except (ValueError, binascii.Error) as exc:
            raise ValueError("Invalid PNG encoding") from exc
        if len(png) != self.size_bytes or hashlib.sha256(png).hexdigest() != self.sha256:
            raise ValueError("Evidence hash or size does not match")
        dimensions = (int.from_bytes(png[16:20], "big"), int.from_bytes(png[20:24], "big"))
        if png[:16] != b"\x89PNG\r\n\x1a\n\x00\x00\x00\rIHDR" or dimensions != (self.width, self.height):
            raise ValueError("PNG header or dimensions do not match")
        return self


class CaptureInput(StrictModel):
    schema_version: Literal["1.0"]
    captured_at: AwareDatetime
    observation: Annotated[Nameplate | Damage | Note, Field(discriminator="type")]
    image: Image | None = None
    ocr_lines: list[Text] = Field(default_factory=list, max_length=64)
    quality_status: Literal["PASSED", "NOT_ASSESSED"] | None = None

    @model_validator(mode="after")
    def verify_evidence(self):
        if (self.image is None) != isinstance(self.observation, Note):
            raise ValueError("Images are required for photo captures and excluded from notes")
        if self.ocr_lines and not isinstance(self.observation, Nameplate):
            raise ValueError("OCR is used only for nameplates")
        return self


class Candidate[T](StrictModel):
    value: T
    evidence: Text
    model_confidence: float = Field(ge=0, le=1)


class PlateOutput(StrictModel):
    make: Candidate[Text] | None = None
    model: Candidate[Text] | None = None
    serial_number: Candidate[Text] | None = None
    manufacture_date: Candidate[Text] | None = None


class DamageOutput(StrictModel):
    damage_type: Candidate[DamageType] | None = None
    rough_size: Candidate[RoughSize] | None = None


class NoteOutput(StrictModel):
    location: Candidate[Text] | None = None
    category: Candidate[Literal["visible_condition", "reported_symptom", "access", "safety", "follow_up"]] | None = None
    follow_up: Candidate[Text] | None = None


class EvidenceRef(StrictModel):
    capture_id: UUID
    excerpt: str | None = None


class ExtractedField(StrictModel):
    value: str | float | None
    confidence: float = Field(ge=0, le=1)
    source: Literal["reported", "observed", "inferred", "unavailable"]
    evidence: list[EvidenceRef]
    reason: str
    requires_review: bool


class DraftItem(StrictModel):
    item_id: str
    code: str
    description: str
    quantity: None = None
    unit: str
    rationale: str
    capture_ids: list[UUID]
    requires_review: Literal[True] = True


class Usage(StrictModel):
    input_tokens: int | None = None
    output_tokens: int | None = None
    thinking_tokens: int | None = None
    total_tokens: int | None = None
    provider_ms: int
    attempts: int
    estimated_cost_usd: float | None = None


class Extraction(StrictModel):
    fields: dict[str, ExtractedField]
    draft_line_items: list[DraftItem]
    provider: str
    model: str
    prompt_version: str
    catalog_version: str
    usage: Usage


class CaptureResult(StrictModel):
    capture_id: UUID
    processing: Literal["PENDING", "PROCESSING", "COMPLETE", "NEEDS_REVIEW", "FAILED"]
    extraction: Extraction | None = None
    error: str | None = None
    retryable: bool = False
