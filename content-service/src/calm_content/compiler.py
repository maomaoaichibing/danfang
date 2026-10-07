from __future__ import annotations

from datetime import datetime, timezone
import json
from pathlib import Path
from typing import Any, Mapping, Sequence

from .contract import (
    CausalLoopExperience,
    ContentFormat,
    ContentMethod,
    ContractError,
    HapticGroundExperience,
    PhenomenologyProbeExperience,
    ProgressiveTextExperience,
    QuietFieldExperience,
    RuntimeBreathingItem,
    RuntimeContentItem,
    RuntimeExperienceItem,
    RuntimeGuidedItem,
    decode_pack,
)
from .editorial import (
    EditorialProvenance,
    EditorialRecord,
    EditorialStatus,
    ReviewEvidence,
    validate_editorial,
)
from .language_lint import lint_record
from .validation import validate_method_weights, validate_pack


DEFAULT_METHOD_WEIGHTS: dict[ContentMethod, float] = {
    ContentMethod.BREATHING: 10 / 60,
    ContentMethod.SENSORY_GROUNDING: 0,
    ContentMethod.BODY_RELEASE: 0,
    ContentMethod.EMOTION_LABELING: 0,
    ContentMethod.COGNITIVE_CALIBRATION: 12 / 60,
    ContentMethod.SELF_COMPASSION: 0,
    ContentMethod.MICRO_ACTION_CONNECTION: 0,
    ContentMethod.EASTERN_THOUGHT: 38 / 60,
}


def load_editorial_files(paths: Sequence[Path]) -> list[EditorialRecord]:
    records: list[EditorialRecord] = []
    for path in paths:
        try:
            root = json.loads(path.read_text(encoding="utf-8"))
        except (OSError, UnicodeDecodeError, json.JSONDecodeError) as error:
            raise ContractError("invalid_editorial_json", str(path), str(error)) from error
        raw_records: Any
        if isinstance(root, dict) and "records" in root:
            raw_records = root["records"]
        elif isinstance(root, list):
            raw_records = root
        else:
            raw_records = [root]
        if not isinstance(raw_records, list):
            raise ContractError("invalid_editorial_records", str(path), "records must be an array")
        for index, raw_record in enumerate(raw_records):
            records.append(_decode_editorial_record(raw_record, f"{path}[{index}]"))
    return records


def compile_ready(
    records: Sequence[EditorialRecord],
    content_version: str,
    method_weights: Mapping[ContentMethod, float],
) -> bytes:
    if not records:
        raise ContractError("empty_editorial_input", "$editorial", "at least one record is required")
    validate_method_weights(method_weights)
    for index, record in enumerate(records):
        if record.status is not EditorialStatus.READY:
            raise ContractError(
                "non_ready_record",
                f"$editorial[{index}].status",
                f"{record.item.id} is {record.status.value}",
            )
        editorial_error = validate_editorial(record)
        if editorial_error is not None:
            raise editorial_error
        findings = lint_record(record)
        if findings:
            finding = findings[0]
            raise ContractError(finding.code, finding.path, finding.message)

    root = {
        "schemaVersion": 2,
        "contentVersion": content_version,
        "selectionPolicy": {
            "methodWeights": {
                method.value: method_weights[method]
                for method in ContentMethod
            }
        },
        "items": [
            _encode_runtime_item(record.item)
            for record in sorted(records, key=lambda value: (value.item.method.value, value.item.id))
        ],
    }
    result = (json.dumps(root, ensure_ascii=False, sort_keys=True, indent=2) + "\n").encode("utf-8")
    compiled = decode_pack(result)
    validate_pack(
        compiled,
        expected_version=content_version,
        app_version=2,
        now=datetime.now(timezone.utc),
    )
    return result


def compile_review_v4(
    records: Sequence[EditorialRecord],
    content_version: str,
    pack_id: str,
    generated_at: datetime,
) -> bytes:
    if not records:
        raise ContractError("empty_editorial_input", "$editorial", "at least one record is required")
    if generated_at.tzinfo is None:
        raise ContractError("invalid_generated_at", "$pack.generatedAt", "timezone is required")
    allowed_statuses = {
        EditorialStatus.EDITORIAL_REVIEW,
        EditorialStatus.SAFETY_REVIEW,
        EditorialStatus.SOURCE_REVIEW,
        EditorialStatus.READY,
    }
    for index, record in enumerate(records):
        if record.status not in allowed_statuses:
            raise ContractError(
                "invalid_review_status",
                f"$editorial[{index}].status",
                f"{record.item.id} is {record.status.value}",
            )
        if record.cognitive_load not in {"low", "medium"}:
            raise ContractError(
                "invalid_cognitive_load",
                f"$editorial[{index}].cognitiveLoad",
                "must be low or medium",
            )
        editorial_error = validate_editorial(record)
        if editorial_error is not None:
            raise editorial_error
        if not isinstance(record.item, RuntimeExperienceItem):
            findings = lint_record(record)
            if findings:
                finding = findings[0]
                raise ContractError(finding.code, finding.path, finding.message)

    return _compile_review_v4_payload(
        records,
        content_version=content_version,
        pack_id=pack_id,
        generated_at=generated_at,
        daily_pool={
            "minItems": 3,
            "maxItems": 7,
            "formatWeights": {
                ContentFormat.BREATHING.value: 0,
                ContentFormat.TEXT.value: 50,
                ContentFormat.VIDEO.value: 0,
                ContentFormat.AUDIO.value: 0,
                ContentFormat.EXPERIENCE.value: 50,
            },
            "maxPerFormat": {
                ContentFormat.BREATHING.value: 1,
                ContentFormat.EXPERIENCE.value: 1,
            },
            "avoidSingleFormat": True,
            "policyVersion": 3,
        },
    )


def _compile_review_v4_payload(
    records: Sequence[EditorialRecord],
    *,
    content_version: str,
    pack_id: str,
    generated_at: datetime,
    daily_pool: Mapping[str, Any],
    validate_runtime: bool = True,
) -> bytes:
    root = {
        "schemaVersion": 4,
        "contentVersion": content_version,
        "packId": pack_id,
        "generatedAt": _format_datetime(generated_at),
        "dailyPool": dict(daily_pool),
        "items": [
            _encode_runtime_item(record.item, include_format=True)
            for record in sorted(records, key=lambda value: value.item.id)
        ],
    }
    result = (json.dumps(root, ensure_ascii=False, sort_keys=True, indent=2) + "\n").encode("utf-8")
    compiled = decode_pack(result)
    if validate_runtime:
        validate_pack(
            compiled,
            expected_version=content_version,
            app_version=4,
            now=generated_at,
        )
    return result


def render_review_packet(records: Sequence[EditorialRecord]) -> bytes:
    lines = [
        "# 蛋房内容审核包",
        "",
        f"- 条目数：{len(records)}",
        "- 边界：自动检查与人工编辑、安全、来源审核状态分别记录，不互相替代。",
        "- 审核登记：具名角色、决定、日期与说明以 review-register.json 为准。",
        "",
    ]
    for record in sorted(records, key=lambda value: value.item.id):
        item = record.item
        template = item.template.value if hasattr(item.template, "value") else str(item.template)
        findings = () if isinstance(item, RuntimeExperienceItem) else lint_record(record)
        editorial_error = validate_editorial(record)
        checks = [finding.code for finding in findings]
        if editorial_error is not None:
            checks.append(editorial_error.code)
        evidence = record.review_evidence
        human_review = "待具名审核人确认"
        if (
            record.status is EditorialStatus.READY
            and evidence.reviewer_role
            and evidence.editorial_decision
            and evidence.safety_decision
            and evidence.review_date is not None
        ):
            human_review = (
                f"{evidence.reviewer_role} · 编辑 {evidence.editorial_decision}"
                f" · 安全 {evidence.safety_decision} · {evidence.review_date.isoformat()}"
            )
        lines.extend(
            [
                f"## {item.id} · {record.status.value}",
                "",
                f"- 版本：{item.revision}",
                f"- 方法：{item.method.value}",
                f"- 模板：{template}",
                f"- 状态标签：{', '.join(item.states)}",
                f"- 主句：{getattr(item, 'main_text', '')}",
                f"- 动作：{getattr(item, 'instruction_text', '')}",
                f"- 轻提示：{getattr(item, 'support_text', None) or '无'}",
                f"- 方法依据：{record.method_rationale}",
                f"- 风险提示：{'；'.join(record.risk_notes)}",
                f"- 认知负荷：{record.cognitive_load or '未标注'}",
                f"- 自动检查：{'通过' if not checks else '阻断：' + ', '.join(checks)}",
                f"- 人工审核：{human_review}",
            ]
        )
        if isinstance(item, RuntimeGuidedItem) and item.source is not None:
            lines.extend(
                [
                    f"- 原文标题：{item.source.title}",
                    f"- 原文：{item.source.original_text}",
                    f"- 出处：{item.source.citation}",
                    f"- 权利状态：{item.source.rights}",
                    f"- 现代解释：{item.source.modern_note or '无'}",
                    (
                        f"- 来源审核：{evidence.source_decision}"
                        if evidence.source_decision
                        else "- 来源审核：候选文本已机器辅助核对，待指定来源审核人确认"
                    ),
                ]
            )
        if isinstance(item, RuntimeExperienceItem):
            lines.append(f"- 体验类型：{item.experience.kind.value}")
            lines.append(f"- 体验内容：{_experience_review_summary(item)}")
        lines.append("")
    return ("\n".join(lines).rstrip() + "\n").encode("utf-8")


def _decode_editorial_record(value: Any, path: str) -> EditorialRecord:
    if not isinstance(value, dict):
        raise ContractError("invalid_editorial_record", path, "record must be an object")
    runtime = value.get("runtime")
    if not isinstance(runtime, dict):
        raise ContractError("invalid_editorial_record", f"{path}.runtime", "runtime is required")
    if runtime.get("format") == ContentFormat.EXPERIENCE.value:
        wrapper = {
            "schemaVersion": 4,
            "contentVersion": "2000.01.01.1",
            "packId": "editorial-runtime-decode",
            "generatedAt": "2000-01-01T00:00:00Z",
            "dailyPool": {
                "minItems": 3,
                "maxItems": 7,
                "formatWeights": {
                    ContentFormat.BREATHING.value: 0,
                    ContentFormat.TEXT.value: 0,
                    ContentFormat.VIDEO.value: 0,
                    ContentFormat.AUDIO.value: 0,
                    ContentFormat.EXPERIENCE.value: 1,
                },
                "maxPerFormat": {ContentFormat.EXPERIENCE.value: 1},
                "avoidSingleFormat": True,
                "policyVersion": 3,
            },
            "items": [runtime],
        }
    else:
        wrapper = {
            "schemaVersion": 2,
            "contentVersion": "2000.01.01.1",
            "selectionPolicy": {
                "methodWeights": {method.value: 1 / len(ContentMethod) for method in ContentMethod}
            },
            "items": [runtime],
        }
    item = decode_pack(json.dumps(wrapper, ensure_ascii=False).encode("utf-8")).items[0]
    status_text = _required_string(value, "status", path)
    try:
        status = EditorialStatus(status_text)
    except ValueError as error:
        raise ContractError("invalid_editorial_status", f"{path}.status", status_text) from error
    raw_evidence = value.get("reviewEvidence")
    if raw_evidence is None:
        raw_evidence = {}
    if not isinstance(raw_evidence, dict):
        raise ContractError("invalid_review_evidence", f"{path}.reviewEvidence", "must be an object")
    review_date_text = raw_evidence.get("reviewDate")
    review_date: datetime | None = None
    if review_date_text is not None:
        if not isinstance(review_date_text, str):
            raise ContractError(
                "invalid_review_date",
                f"{path}.reviewEvidence.reviewDate",
                "must be an ISO timestamp",
            )
        try:
            review_date = datetime.fromisoformat(review_date_text.replace("Z", "+00:00"))
        except ValueError as error:
            raise ContractError(
                "invalid_review_date",
                f"{path}.reviewEvidence.reviewDate",
                "must be an ISO timestamp",
            ) from error
    risk_notes = value.get("riskNotes")
    if not isinstance(risk_notes, list) or any(not isinstance(note, str) for note in risk_notes):
        raise ContractError("invalid_risk_notes", f"{path}.riskNotes", "must be an array of strings")
    provenance_text = value.get("provenance")
    provenance: EditorialProvenance | None = None
    if provenance_text is not None:
        if not isinstance(provenance_text, str):
            raise ContractError(
                "invalid_gold_provenance",
                f"{path}.provenance",
                "must be a string",
            )
        try:
            provenance = EditorialProvenance(provenance_text)
        except ValueError as error:
            raise ContractError(
                "invalid_gold_provenance",
                f"{path}.provenance",
                provenance_text,
            ) from error
    return EditorialRecord(
        item=item,
        status=status,
        author=_required_string(value, "author", path),
        method_rationale=_required_string(value, "methodRationale", path),
        risk_notes=tuple(risk_notes),
        review_evidence=ReviewEvidence(
            editorial_decision=_optional_string(raw_evidence, "editorialDecision", path),
            safety_decision=_optional_string(raw_evidence, "safetyDecision", path),
            reviewer_role=_optional_string(raw_evidence, "reviewerRole", path),
            review_date=review_date,
            source_decision=_optional_string(raw_evidence, "sourceDecision", path),
        ),
        cognitive_load=_optional_string(value, "cognitiveLoad", path),
        provenance=provenance,
    )


def _encode_runtime_item(
    item: RuntimeContentItem,
    *,
    include_format: bool = False,
) -> dict[str, Any]:
    template = item.template.value if hasattr(item.template, "value") else str(item.template)
    result: dict[str, Any] = {
        "id": item.id,
        "revision": item.revision,
        "template": template,
        "method": item.method.value,
        "states": list(item.states),
        "intensity": item.intensity,
        "durationSeconds": item.duration_seconds,
        "randomSafe": item.random_safe,
        "enabled": item.enabled,
        "validFrom": _format_datetime(item.valid_from),
        "validUntil": None if item.valid_until is None else _format_datetime(item.valid_until),
        "presentation": {
            "paletteId": item.palette_id,
            "visualAnchorId": item.visual_anchor_id,
        },
    }
    if include_format:
        result["format"] = item.format.value
    if isinstance(item, RuntimeBreathingItem):
        result["content"] = {
            "mainText": item.main_text,
            "instructionText": item.instruction_text,
            "supportText": item.support_text,
            "inhaleSeconds": item.inhale_seconds,
            "holdSeconds": item.hold_seconds,
            "exhaleSeconds": item.exhale_seconds,
            "inhaleText": item.inhale_text,
            "exhaleText": item.exhale_text,
            "cycles": item.cycles,
        }
    elif isinstance(item, RuntimeGuidedItem):
        result["content"] = {
            "mainText": item.main_text,
            "instructionText": item.instruction_text,
            "supportText": item.support_text,
        }
        result["source"] = None if item.source is None else {
            "title": item.source.title,
            "originalText": item.source.original_text,
            "citation": item.source.citation,
            "rights": item.source.rights,
            "modernNote": item.source.modern_note,
            "url": item.source.url,
        }
    elif isinstance(item, RuntimeExperienceItem):
        result["experience"] = _encode_experience(item)
    return result


def _encode_experience(item: RuntimeExperienceItem) -> dict[str, Any]:
    experience = item.experience
    result: dict[str, Any] = {
        "kind": experience.kind.value,
        "durationSeconds": experience.duration_seconds,
    }
    if isinstance(experience, (ProgressiveTextExperience, PhenomenologyProbeExperience)):
        result["beats"] = [
            {"atSeconds": beat.at_seconds, "text": beat.text}
            for beat in experience.beats
        ]
    elif isinstance(experience, CausalLoopExperience):
        result.update(
            {
                "nodes": [{"id": node.id, "label": node.label} for node in experience.nodes],
                "edges": [
                    {"from": edge.source_id, "to": edge.target_id}
                    for edge in experience.edges
                ],
                "fadeEdgeIndex": experience.fade_edge_index,
            }
        )
    elif isinstance(experience, HapticGroundExperience):
        result.update(
            {
                "patternId": experience.pattern_id,
                "fallbackVisualId": experience.fallback_visual_id,
            }
        )
    elif isinstance(experience, QuietFieldExperience):
        result["visualPresetId"] = experience.visual_preset_id
    return result


def _experience_review_summary(item: RuntimeExperienceItem) -> str:
    experience = item.experience
    if isinstance(experience, (ProgressiveTextExperience, PhenomenologyProbeExperience)):
        return " / ".join(f"{beat.at_seconds}秒 {beat.text}" for beat in experience.beats)
    if isinstance(experience, CausalLoopExperience):
        labels = " → ".join(node.label for node in experience.nodes)
        return f"节点 {labels}；淡出连线 {experience.fade_edge_index}"
    if isinstance(experience, HapticGroundExperience):
        return (
            f"内置触觉 {experience.pattern_id}；"
            f"静态替代 {experience.fallback_visual_id}；需点击启动"
        )
    if isinstance(experience, QuietFieldExperience):
        return f"内置视觉 {experience.visual_preset_id}；静态降级；后台停止"
    raise AssertionError(f"unsupported experience type: {type(experience).__name__}")


def _format_datetime(value: datetime) -> str:
    return value.isoformat().replace("+00:00", "Z")


def _required_string(value: Mapping[str, Any], key: str, path: str) -> str:
    result = value.get(key)
    if not isinstance(result, str) or not result.strip():
        raise ContractError("invalid_editorial_field", f"{path}.{key}", "must be a non-empty string")
    return result


def _optional_string(value: Mapping[str, Any], key: str, path: str) -> str | None:
    result = value.get(key)
    if result is None:
        return None
    if not isinstance(result, str):
        raise ContractError("invalid_editorial_field", f"{path}.{key}", "must be a string")
    return result
