from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime
from enum import Enum

from .contract import ContractError, RuntimeContentItem, RuntimeGuidedItem


class EditorialStatus(str, Enum):
    DRAFT = "draft"
    EDITORIAL_REVIEW = "editorial_review"
    SAFETY_REVIEW = "safety_review"
    SOURCE_REVIEW = "source_review"
    READY = "ready"
    PUBLISHED = "published"
    WITHDRAWN = "withdrawn"


class EditorialProvenance(str, Enum):
    ORIGINAL_SYNTHESIS = "original_synthesis"
    PRIMARY_SOURCE_INTERPRETATION = "primary_source_interpretation"


@dataclass(frozen=True)
class ReviewEvidence:
    editorial_decision: str | None
    safety_decision: str | None
    reviewer_role: str | None
    review_date: datetime | None
    source_decision: str | None


@dataclass(frozen=True)
class EditorialRecord:
    item: RuntimeContentItem
    status: EditorialStatus
    author: str
    method_rationale: str
    risk_notes: tuple[str, ...]
    review_evidence: ReviewEvidence
    cognitive_load: str | None = None
    provenance: EditorialProvenance | None = None


def validate_editorial(record: EditorialRecord) -> ContractError | None:
    path = f"$editorial[{record.item.id}]"
    if not record.item.id.strip() or record.item.revision < 1:
        return ContractError("invalid_editorial_identity", path, "item ID and revision are required")
    if not record.author.strip():
        return ContractError("missing_author", f"{path}.author", "author is required")
    if not record.method_rationale.strip():
        return ContractError(
            "missing_method_rationale",
            f"{path}.methodRationale",
            "method rationale is required",
        )
    if not record.risk_notes or any(not note.strip() for note in record.risk_notes):
        return ContractError("missing_risk_notes", f"{path}.riskNotes", "risk notes are required")
    if record.status is not EditorialStatus.READY:
        return None

    evidence = record.review_evidence
    if not all(
        (
            evidence.editorial_decision and evidence.editorial_decision.strip(),
            evidence.safety_decision and evidence.safety_decision.strip(),
            evidence.reviewer_role and evidence.reviewer_role.strip(),
            evidence.review_date,
        )
    ):
        return ContractError(
            "missing_review_evidence",
            f"{path}.reviewEvidence",
            "ready content requires editorial and safety review evidence",
        )
    if evidence.review_date is not None and evidence.review_date.tzinfo is None:
        return ContractError(
            "invalid_review_date",
            f"{path}.reviewEvidence.reviewDate",
            "timezone is required",
        )
    if (
        isinstance(record.item, RuntimeGuidedItem)
        and record.item.source is not None
        and not (evidence.source_decision and evidence.source_decision.strip())
    ):
        return ContractError(
            "missing_source_decision",
            f"{path}.reviewEvidence.sourceDecision",
            "sourced content requires a source decision",
        )
    return None
