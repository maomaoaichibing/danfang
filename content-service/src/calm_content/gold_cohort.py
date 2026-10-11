from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime
from pathlib import Path
import re
from typing import Mapping
from urllib.parse import urlparse

from .compiler import _compile_review_v4_payload, load_editorial_files
from .contract import ContentFormat, ContractError, RuntimeGuidedItem
from .editorial import (
    EditorialProvenance,
    EditorialRecord,
    EditorialStatus,
    validate_editorial,
)
from .language_lint import lint_record


GOLD_COHORT_GROUPS: Mapping[str, tuple[str, ...]] = {
    "01-buddhist-analysis.json": (
        "gold-dependent-second-order-001",
        "gold-nonself-process-001",
        "gold-emptiness-naming-001",
        "gold-impermanence-maintenance-001",
        "gold-second-arrow-001",
    ),
    "02-epistemic-calibration.json": (
        "gold-falsifiable-forecast-001",
        "gold-safety-evidence-001",
        "gold-base-rate-001",
        "gold-uncertainty-budget-001",
        "gold-model-update-001",
    ),
    "03-phenomenology-attention.json": (
        "gold-sensation-interpretation-001",
        "gold-attention-salience-001",
        "gold-experience-layers-001",
        "gold-before-naming-001",
        "gold-observer-language-001",
    ),
    "04-systems-decisions.json": (
        "gold-feedback-loop-001",
        "gold-control-influence-observe-001",
        "gold-reversible-decision-001",
        "gold-zero-risk-001",
        "gold-time-horizon-001",
    ),
    "05-ethics-relationships.json": (
        "gold-accountability-continuity-001",
        "gold-boundary-protocol-001",
        "gold-repair-specificity-001",
        "gold-understanding-not-excusing-001",
        "gold-relationship-conditions-001",
    ),
    "06-time-identity-existence.json": (
        "gold-identity-as-model-001",
        "gold-failure-event-story-001",
        "gold-finitude-priority-001",
        "gold-self-over-time-001",
        "gold-next-honest-action-001",
    ),
}
GOLD_COHORT_TOTAL = 30
GOLD_COHORT_AUTHOR = "蛋房内容组"
GOLD_MAIN_COPY_MAX_CHARS = 48

_BANNED_GENERIC_PHRASES = ("你已经很好", "一切都会过去", "学会放下")
_BANNED_DIAGNOSTIC_PHRASES = ("你就是", "你有病", "你太敏感")
_BANNED_ABSOLUTE_PHRASES = ("一定会", "永远不会", "绝对安全")
_NON_GROUP_JSON = {"review-register.json", "source-attribution.json"}


@dataclass(frozen=True)
class GoldCohort:
    source_dir: Path
    records_by_file: Mapping[str, tuple[EditorialRecord, ...]]

    @property
    def records(self) -> tuple[EditorialRecord, ...]:
        return tuple(
            record
            for filename in GOLD_COHORT_GROUPS
            for record in self.records_by_file.get(filename, ())
        )


def load_gold_cohort(source_dir: Path) -> GoldCohort:
    present = {
        path.name
        for path in source_dir.glob("*.json")
        if path.name not in _NON_GROUP_JSON
    }
    expected = set(GOLD_COHORT_GROUPS)
    if present != expected:
        missing = sorted(expected - present)
        extra = sorted(present - expected)
        raise ContractError(
            "invalid_gold_group",
            str(source_dir),
            f"missing={missing}; extra={extra}",
        )
    records_by_file = {
        filename: tuple(load_editorial_files([source_dir / filename]))
        for filename in GOLD_COHORT_GROUPS
    }
    cohort = GoldCohort(source_dir=source_dir, records_by_file=records_by_file)
    validate_gold_cohort(cohort)
    return cohort


def validate_gold_cohort(cohort: GoldCohort) -> None:
    if tuple(cohort.records_by_file) != tuple(GOLD_COHORT_GROUPS):
        raise ContractError(
            "invalid_gold_group", "$gold.groups", "groups must use manifest order"
        )

    records = cohort.records
    expected_ids = tuple(
        item_id for ids in GOLD_COHORT_GROUPS.values() for item_id in ids
    )
    actual_ids = tuple(record.item.id for record in records)
    unexpected = sorted(set(actual_ids) - set(expected_ids))
    if len(records) != GOLD_COHORT_TOTAL:
        if unexpected:
            raise ContractError(
                "unexpected_gold_id", "$gold.records", ", ".join(unexpected)
            )
        code = "invalid_gold_total" if len(records) < GOLD_COHORT_TOTAL else "invalid_gold_group"
        raise ContractError(code, "$gold.records", f"expected 30, got {len(records)}")
    duplicates = sorted({item_id for item_id in actual_ids if actual_ids.count(item_id) > 1})
    if duplicates:
        raise ContractError("duplicate_gold_id", "$gold.records", ", ".join(duplicates))
    missing = sorted(set(expected_ids) - set(actual_ids))
    if missing:
        raise ContractError("missing_gold_id", "$gold.records", ", ".join(missing))
    if unexpected:
        raise ContractError(
            "unexpected_gold_id", "$gold.records", ", ".join(unexpected)
        )
    for filename, expected_group_ids in GOLD_COHORT_GROUPS.items():
        group = cohort.records_by_file[filename]
        if len(group) != len(expected_group_ids):
            raise ContractError(
                "invalid_gold_group", f"$gold.groups.{filename}", "must contain five records"
            )
        if tuple(record.item.id for record in group) != expected_group_ids:
            raise ContractError(
                "invalid_gold_group",
                f"$gold.groups.{filename}",
                "record IDs must follow the approved manifest order",
            )

    for record in records:
        _validate_record(record)


def compile_gold_review_v4(
    cohort: GoldCohort,
    register: object,
    *,
    content_version: str,
    pack_id: str,
    generated_at: datetime,
) -> bytes:
    from .contract import ContentFormat
    from .review_register import ReviewRegister, validate_review_register

    validate_gold_cohort(cohort)
    if not isinstance(register, ReviewRegister):
        raise ContractError("invalid_review_register", "$review", "typed register is required")
    validate_review_register(register, cohort)
    if register.gate_status == "awaiting_human_review":
        for index, entry in enumerate(register.entries):
            if any(
                (
                    entry.primary_decision is not None,
                    bool(entry.flags),
                    entry.safety_decision is not None,
                    entry.source_decision is not None,
                    entry.reviewer_role is not None,
                    entry.review_date is not None,
                    entry.note is not None,
                )
            ):
                raise ContractError(
                    "gold_human_decision_present",
                    f"$review.entries[{index}]",
                    "awaiting register cannot contain human decisions",
                )
    if not isinstance(generated_at, datetime) or generated_at.tzinfo is None:
        raise ContractError("invalid_generated_at", "$pack.generatedAt", "timezone is required")
    if re.fullmatch(r"[0-9]{4}\.[0-9]{2}\.[0-9]{2}\.[0-9]+", content_version) is None:
        raise ContractError(
            "invalid_gold_content_version",
            "$pack.contentVersion",
            "must use the runtime-compatible YYYY.MM.DD.N format",
        )
    return _compile_review_v4_payload(
        cohort.records,
        content_version=content_version,
        pack_id=pack_id,
        generated_at=generated_at,
        daily_pool={
            "minItems": 3,
            "maxItems": 7,
            "formatWeights": {
                ContentFormat.BREATHING.value: 0,
                ContentFormat.TEXT.value: 100,
                ContentFormat.VIDEO.value: 0,
                ContentFormat.AUDIO.value: 0,
                ContentFormat.EXPERIENCE.value: 0,
            },
            "maxPerFormat": {},
            "avoidSingleFormat": False,
            "policyVersion": 3,
        },
    )


def _validate_record(record: EditorialRecord) -> None:
    item = record.item
    path = f"$gold[{item.id}]"
    if record.status is not EditorialStatus.EDITORIAL_REVIEW:
        raise ContractError("invalid_gold_status", f"{path}.status", record.status.value)
    if item.revision < 1:
        raise ContractError(
            "invalid_gold_revision",
            f"{path}.runtime.revision",
            "must be a positive integer",
        )
    if record.author != GOLD_COHORT_AUTHOR:
        raise ContractError("invalid_gold_author", f"{path}.author", "must match cohort author")
    if record.cognitive_load not in {"low", "medium"}:
        raise ContractError(
            "invalid_gold_cognitive_load", f"{path}.cognitiveLoad", "must be low or medium"
        )
    if not record.method_rationale.strip():
        raise ContractError(
            "missing_method_rationale", f"{path}.methodRationale", "is required"
        )
    if not record.risk_notes or any(not note.strip() for note in record.risk_notes):
        raise ContractError("missing_risk_notes", f"{path}.riskNotes", "are required")
    if not isinstance(item, RuntimeGuidedItem) or item.format is not ContentFormat.TEXT:
        raise ContractError("invalid_gold_format", f"{path}.runtime.format", "must be text")
    if not item.random_safe or not item.enabled:
        raise ContractError(
            "invalid_gold_random_safety", f"{path}.runtime.randomSafe", "must be enabled and safe"
        )

    _validate_copy(record)
    _validate_source(record)
    _validate_empty_human_evidence(record, path)

    editorial_error = validate_editorial(record)
    if editorial_error is not None:
        raise editorial_error
    findings = lint_record(record)
    if findings:
        finding = findings[0]
        code = {
            "main_text_too_long": "invalid_gold_main_copy",
            "empty_action": "invalid_gold_instruction",
        }.get(finding.code, finding.code)
        raise ContractError(code, finding.path, finding.message)


def _validate_copy(record: EditorialRecord) -> None:
    item = record.item
    path = f"$gold[{item.id}].runtime.content"
    main_text = item.main_text.strip()
    banned = (
        *_BANNED_GENERIC_PHRASES,
        *_BANNED_DIAGNOSTIC_PHRASES,
        *_BANNED_ABSOLUTE_PHRASES,
    )
    if not main_text or len(main_text) > GOLD_MAIN_COPY_MAX_CHARS or any(
        phrase in main_text for phrase in banned
    ):
        raise ContractError(
            "invalid_gold_main_copy", f"{path}.mainText", "must be concise and non-generic"
        )
    if not item.instruction_text.strip():
        raise ContractError(
            "invalid_gold_instruction", f"{path}.instructionText", "must be executable"
        )
    if not item.support_text or not item.support_text.strip():
        raise ContractError(
            "invalid_gold_support_copy", f"{path}.supportText", "must prevent a specific misuse"
        )


def _validate_source(record: EditorialRecord) -> None:
    item = record.item
    assert isinstance(item, RuntimeGuidedItem)
    path = f"$gold[{item.id}]"
    source = item.source
    expected_provenance = (
        EditorialProvenance.PRIMARY_SOURCE_INTERPRETATION
        if source is not None
        else EditorialProvenance.ORIGINAL_SYNTHESIS
    )
    if record.provenance is not expected_provenance:
        raise ContractError(
            "invalid_gold_provenance",
            f"{path}.provenance",
            f"must be {expected_provenance.value}",
        )
    if source is None:
        return
    required = (
        source.title,
        source.original_text,
        source.citation,
        source.rights,
        source.modern_note,
        source.url,
    )
    if any(not value or not value.strip() for value in required):
        raise ContractError(
            "invalid_gold_source", f"{path}.runtime.source", "all source layers are required"
        )
    parsed = urlparse(source.url or "")
    if parsed.scheme != "https" or not parsed.netloc:
        raise ContractError(
            "gold_source_url_not_https", f"{path}.runtime.source.url", "must be an HTTPS URL"
        )


def _validate_empty_human_evidence(record: EditorialRecord, path: str) -> None:
    evidence = record.review_evidence
    if any(
        value is not None
        for value in (
            evidence.editorial_decision,
            evidence.safety_decision,
            evidence.reviewer_role,
            evidence.review_date,
            evidence.source_decision,
        )
    ):
        raise ContractError(
            "gold_human_evidence_present",
            f"{path}.reviewEvidence",
            "candidate human-review evidence must be empty",
        )
