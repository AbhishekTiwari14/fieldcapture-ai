import re
from dataclasses import dataclass
from uuid import UUID

from .schemas import CaptureInput, Damage, DraftItem, ExtractedField, Note

CATALOG_VERSION = "fieldcapture-restoration-1"


@dataclass(frozen=True)
class Rule:
    code: str
    description: str
    unit: str
    condition: str
    surfaces: tuple[str, ...]


CATALOG = (
    Rule("FC-WALL-STAIN", "Assess stained wall finish for cleaning or sealing", "sq_ft", "STAINING", ("wall", "drywall")),
    Rule("FC-CEIL-STAIN", "Assess stained ceiling finish", "sq_ft", "STAINING", ("ceiling",)),
    Rule("FC-FLOOR-STAIN", "Test localized floor finish cleaning", "sq_ft", "STAINING", ("floor", "flooring")),
    Rule("FC-WALL-PEEL", "Assess loose wall coating and finish preparation", "sq_ft", "PEELING", ("wall", "drywall")),
    Rule("FC-CEIL-PEEL", "Assess loose ceiling coating and finish preparation", "sq_ft", "PEELING", ("ceiling",)),
    Rule("FC-WALL-CRACK", "Inspect wall finish cracking before scoping repairs", "linear_ft", "CRACKING", ("wall", "drywall")),
    Rule("FC-FLOOR-WARP", "Assess distorted floor finish and transition clearances", "sq_ft", "WARPING", ("floor", "flooring")),
    Rule("FC-CAB-SWELL", "Inspect swollen cabinet components for repair options", "each", "SWELLING", ("cabinet", "cabinetry")),
    Rule("FC-TRIM-SWELL", "Assess swollen trim for repair options", "linear_ft", "SWELLING", ("trim", "baseboard")),
    Rule("FC-CAB-DELAM", "Assess delaminated cabinet finish or panels", "each", "DELAMINATION", ("cabinet", "cabinetry")),
    Rule("FC-SUBFLOOR-CHECK", "Inspect reported soft subfloor and verify condition", "location", "REPORTED_SOFT_SUBFLOOR", ()),
    Rule("FC-MOISTURE-CHECK", "Verify moisture at explicitly reported wet location", "location", "REPORTED_WET", ()),
)


def draft_items(capture_id: UUID, capture: CaptureInput, fields: dict[str, ExtractedField]) -> list[DraftItem]:
    observation = capture.observation
    rule = None
    if isinstance(observation, Damage):
        damage = fields["damage_type"]
        if damage.confidence >= 0.60 and damage.source == "observed":
            surface = set(re.findall(r"[a-z]+", observation.surface.casefold()))
            rule = next((entry for entry in CATALOG if damage.value == entry.condition and surface.intersection(entry.surfaces)), None)
        rationale = "Visible condition on the technician-confirmed surface. Verify scope and quantity on site."
    elif isinstance(observation, Note):
        note = observation.text.casefold()
        # Limit reported triggers to simple affirmative phrases. Preserve uncertainty and
        # negation by withholding a rule when the clause is qualified.
        qualifier = re.compile(r"\b(?:no|not|never|denies|denied|possibly|maybe|might|could|suspect\w*|appears|check|test|if|dry|dried|was|previously)\b|[?]")
        for clause in re.split(r"[.!;\n]+", note):
            if qualifier.search(clause):
                continue
            if re.search(r"\b(?:soft subfloor|subfloor (?:is |feels )?soft)\b", clause):
                rule = CATALOG[10]
            elif rule is None and re.search(r"\b(?:standing water|(?:floor|wall|ceiling|subfloor) (?:is )?wet)\b", clause):
                rule = CATALOG[11]
        rationale = "Technician-reported condition. Verify on site before scoping work."
    if rule is None:
        return []
    return [DraftItem(item_id=f"{rule.code}:{capture_id}", code=rule.code, description=rule.description,
                      unit=rule.unit, rationale=rationale, capture_ids=[capture_id])]
