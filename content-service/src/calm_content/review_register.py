from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime
from enum import Enum
import json
from pathlib import Path
from typing import Any, Mapping

from .contract import ContractError, RuntimeGuidedItem
from .gold_cohort import GOLD_COHORT_GROUPS, GoldCohort


class PrimaryDecision(str, Enum):
    KEEP = "keep"
    REVISE = "revise"
    REMOVE = "remove"


class ReviewFlag(str, Enum):
    SOURCE_CHECK = "source_check"
    SAFETY_CHECK = "safety_check"
    AUDIO_LATER = "audio_later"


@dataclass(frozen=True)
class ReviewRegisterEntry:
    item_id: str
    source_file: str
    source_review_required: bool
    primary_decision: PrimaryDecision | None
    flags: tuple[ReviewFlag, ...]
    safety_decision: str | None
    source_decision: str | None
    reviewer_role: str | None
    review_date: datetime | None
    note: str | None


@dataclass(frozen=True)
class ReviewRegister:
    schema_version: int
    library_revision: str
    gate_status: str
    entries: tuple[ReviewRegisterEntry, ...]


_ROOT_KEYS = {"schemaVersion", "libraryRevision", "gateStatus", "entries"}
_ENTRY_KEYS = {
    "itemId",
    "sourceFile",
    "sourceReviewRequired",
    "primaryDecision",
    "flags",
    "safetyDecision",
    "sourceDecision",
    "reviewerRole",
    "reviewDate",
    "note",
}


def load_review_register(path: Path) -> ReviewRegister:
    try:
        root = json.loads(path.read_text(encoding="utf-8"))
    except (OSError, UnicodeDecodeError, json.JSONDecodeError) as error:
        raise ContractError("invalid_review_json", str(path), str(error)) from error
    if not isinstance(root, dict):
        raise ContractError("invalid_review_register", "$review", "must be an object")
    _reject_unknown_keys(root, _ROOT_KEYS, "$review")
    schema_version = root.get("schemaVersion")
    if type(schema_version) is not int:
        raise ContractError("invalid_review_schema", "$review.schemaVersion", "must be an integer")
    raw_entries = root.get("entries")
    if not isinstance(raw_entries, list):
        raise ContractError("invalid_review_entries", "$review.entries", "must be an array")
    return ReviewRegister(
        schema_version=schema_version,
        library_revision=_required_string(root, "libraryRevision", "$review"),
        gate_status=_required_string(root, "gateStatus", "$review"),
        entries=tuple(
            _decode_entry(value, f"$review.entries[{index}]")
            for index, value in enumerate(raw_entries)
        ),
    )


def validate_review_register(register: ReviewRegister, cohort: GoldCohort) -> None:
    if register.schema_version != 1:
        raise ContractError("invalid_review_schema", "$review.schemaVersion", "must be 1")
    if register.library_revision != "gold-cohort-01":
        raise ContractError(
            "invalid_library_revision", "$review.libraryRevision", "must be gold-cohort-01"
        )
    if register.gate_status not in {"awaiting_human_review", "in_review", "reviewed"}:
        raise ContractError("invalid_gate_status", "$review.gateStatus", "unsupported status")

    actual_ids = tuple(entry.item_id for entry in register.entries)
    expected_ids = tuple(record.item.id for record in cohort.records)
    duplicates = sorted({item_id for item_id in actual_ids if actual_ids.count(item_id) > 1})
    if duplicates:
        raise ContractError("duplicate_review_id", "$review.entries", ", ".join(duplicates))
    unexpected = sorted(set(actual_ids) - set(expected_ids))
    if unexpected:
        raise ContractError("unexpected_review_id", "$review.entries", ", ".join(unexpected))
    missing = sorted(set(expected_ids) - set(actual_ids))
    if missing:
        raise ContractError("missing_review_id", "$review.entries", ", ".join(missing))
    if actual_ids != expected_ids:
        raise ContractError(
            "invalid_review_order", "$review.entries", "must follow cohort manifest order"
        )

    expected_file_by_id = {
        item_id: filename
        for filename, ids in GOLD_COHORT_GROUPS.items()
        for item_id in ids
    }
    records_by_id = {record.item.id: record for record in cohort.records}
    for index, entry in enumerate(register.entries):
        path = f"$review.entries[{index}]"
        if entry.source_file != expected_file_by_id[entry.item_id]:
            raise ContractError(
                "review_source_file_mismatch", f"{path}.sourceFile", entry.item_id
            )
        record = records_by_id[entry.item_id]
        source_required = (
            isinstance(record.item, RuntimeGuidedItem) and record.item.source is not None
        )
        if entry.source_review_required is not source_required:
            raise ContractError(
                "review_source_requirement_mismatch",
                f"{path}.sourceReviewRequired",
                entry.item_id,
            )


def render_reader_review(cohort: GoldCohort, register: ReviewRegister) -> bytes:
    validate_review_register(register, cohort)
    entries = {entry.item_id: entry for entry in register.entries}
    lines = [
        "# 蛋房金标准内容读者审阅稿",
        "",
        "自动结构检查不代表人工编辑、安全或来源审核通过。所有决定以 review-register.json 为准。",
        "",
    ]
    for filename in GOLD_COHORT_GROUPS:
        lines.extend((f"# {filename}", ""))
        for record in cohort.records_by_file[filename]:
            item = record.item
            assert isinstance(item, RuntimeGuidedItem)
            entry = entries[item.id]
            lines.extend(
                (
                    f"## {item.id}",
                    "",
                    f"- 主句：{item.main_text}",
                    f"- 动作：{item.instruction_text}",
                    f"- 轻提示：{item.support_text}",
                    f"- 方法依据：{record.method_rationale}",
                    f"- 风险提示：{'；'.join(record.risk_notes)}",
                    f"- 认知负荷：{record.cognitive_load}",
                    f"- 来源复核必需：{'是' if entry.source_review_required else '否'}",
                )
            )
            if item.source is not None:
                lines.extend(
                    (
                        f"- 原文标题：{item.source.title}",
                        f"- 原文：{item.source.original_text}",
                        f"- 出处：{item.source.citation}",
                        f"- 来源链接：{item.source.url}",
                        f"- 权利状态：{item.source.rights}",
                        f"- 现代解释：{item.source.modern_note}",
                    )
                )
            lines.extend(
                (
                    f"- 主决定：{entry.primary_decision.value if entry.primary_decision else '待审'}",
                    f"- 复核标记：{', '.join(flag.value for flag in entry.flags) or '无'}",
                    f"- 安全决定：{entry.safety_decision or '待审'}",
                    f"- 来源决定：{entry.source_decision or '待审'}",
                    f"- 审核角色：{entry.reviewer_role or '待填'}",
                    f"- 审核日期：{entry.review_date.isoformat() if entry.review_date else '待填'}",
                    f"- 审核备注：{entry.note or '无'}",
                    "",
                )
            )
    return ("\n".join(lines).rstrip() + "\n").encode("utf-8")


def _decode_entry(value: Any, path: str) -> ReviewRegisterEntry:
    if not isinstance(value, dict):
        raise ContractError("invalid_review_entry", path, "must be an object")
    _reject_unknown_keys(value, _ENTRY_KEYS, path)
    source_review_required = value.get("sourceReviewRequired")
    if type(source_review_required) is not bool:
        raise ContractError(
            "invalid_source_review_required", f"{path}.sourceReviewRequired", "must be boolean"
        )
    primary_decision: PrimaryDecision | None = None
    raw_decision = value.get("primaryDecision")
    if raw_decision is not None:
        if not isinstance(raw_decision, str):
            raise ContractError(
                "invalid_primary_decision", f"{path}.primaryDecision", "must be a string"
            )
        try:
            primary_decision = PrimaryDecision(raw_decision)
        except ValueError as error:
            raise ContractError(
                "invalid_primary_decision", f"{path}.primaryDecision", raw_decision
            ) from error
    raw_flags = value.get("flags")
    if not isinstance(raw_flags, list):
        raise ContractError("invalid_review_flag", f"{path}.flags", "must be an array")
    flags: list[ReviewFlag] = []
    for flag_index, raw_flag in enumerate(raw_flags):
        try:
            flag = ReviewFlag(raw_flag)
        except (TypeError, ValueError) as error:
            raise ContractError(
                "invalid_review_flag", f"{path}.flags[{flag_index}]", str(raw_flag)
            ) from error
        if flag in flags:
            raise ContractError(
                "duplicate_review_flag", f"{path}.flags[{flag_index}]", flag.value
            )
        flags.append(flag)

    raw_date = value.get("reviewDate")
    review_date: datetime | None = None
    if raw_date is not None:
        if not isinstance(raw_date, str):
            raise ContractError("invalid_review_date", f"{path}.reviewDate", "must be ISO text")
        try:
            review_date = datetime.fromisoformat(raw_date.replace("Z", "+00:00"))
        except ValueError as error:
            raise ContractError("invalid_review_date", f"{path}.reviewDate", raw_date) from error
        if review_date.tzinfo is None:
            raise ContractError("invalid_review_date", f"{path}.reviewDate", "timezone is required")
    return ReviewRegisterEntry(
        item_id=_required_string(value, "itemId", path),
        source_file=_required_string(value, "sourceFile", path),
        source_review_required=source_review_required,
        primary_decision=primary_decision,
        flags=tuple(flags),
        safety_decision=_optional_nonblank_string(value, "safetyDecision", path),
        source_decision=_optional_nonblank_string(value, "sourceDecision", path),
        reviewer_role=_optional_nonblank_string(value, "reviewerRole", path),
        review_date=review_date,
        note=_optional_nonblank_string(value, "note", path),
    )


def _reject_unknown_keys(value: Mapping[str, Any], allowed: set[str], path: str) -> None:
    unknown = sorted(set(value) - allowed)
    if unknown:
        raise ContractError("unknown_review_key", path, ", ".join(unknown))


def _required_string(value: Mapping[str, Any], key: str, path: str) -> str:
    result = value.get(key)
    if not isinstance(result, str) or not result.strip():
        raise ContractError("invalid_review_string", f"{path}.{key}", "must be nonblank")
    return result


def _optional_nonblank_string(
    value: Mapping[str, Any], key: str, path: str
) -> str | None:
    result = value.get(key)
    if result is None:
        return None
    if not isinstance(result, str) or not result.strip():
        raise ContractError("invalid_review_string", f"{path}.{key}", "must be null or nonblank")
    return result
