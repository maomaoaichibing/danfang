from __future__ import annotations

from collections import Counter, defaultdict
from dataclasses import dataclass, field
from enum import Enum
from itertools import combinations
import json
from types import MappingProxyType
from typing import Mapping, Sequence
import unicodedata
from urllib.parse import urlparse

from .contract import (
    CausalLoopExperience,
    ContentFormat,
    ContentPack,
    ContractError,
    PhenomenologyProbeExperience,
    ProgressiveTextExperience,
    RuntimeBreathingItem,
    RuntimeContentItem,
    RuntimeExperienceItem,
    RuntimeGuidedItem,
    RuntimeMediaItem,
)
from .validation import validate_pack


NEAR_DUPLICATE_THRESHOLD = 0.82
MIN_NEAR_DUPLICATE_LENGTH = 12
MIN_PRIMARY_COPY_CHARS = 6
MAX_PRIMARY_COPY_CHARS = 80
CONCENTRATION_MIN_ITEMS = 10
CONCENTRATION_THRESHOLD = 0.60
MIN_CLIP_MS = 5_000
DURATION_TOLERANCE_MS = 1_500
OVERLAP_WARNING_MS = 250
GAP_WARNING_MS = 2_000
GENERIC_REASSURANCE_PHRASES = ("你已经很好", "一切都会过去", "学会放下")
DIAGNOSTIC_PHRASES = ("你就是", "你有病", "你太敏感", "说明你是")
ABSOLUTE_PHRASES = ("一定", "永远", "绝对", "必须", "从不")
INTERNAL_TERMS = ("北小河", "yijuan", "同版本内容目录", "推荐")


class AuditSeverity(str, Enum):
    WARNING = "warning"
    BLOCKER = "blocker"


@dataclass(frozen=True)
class AuditFinding:
    code: str
    severity: AuditSeverity
    message: str
    item_ids: tuple[str, ...] = ()
    field_paths: tuple[str, ...] = ()
    details: Mapping[str, object] = field(
        default_factory=lambda: MappingProxyType({})
    )


@dataclass(frozen=True)
class ListeningQueueEntry:
    item_id: str
    media_url: str
    clip_start_ms: int | None
    clip_end_ms: int | None
    reason_codes: tuple[str, ...]


@dataclass(frozen=True)
class MediaInterval:
    item_id: str
    media_url: str
    source_duration_ms: int | None
    clip_start_ms: int | None
    clip_end_ms: int | None


@dataclass(frozen=True)
class CatalogAuditReport:
    audit_schema_version: int
    tool_version: str
    input_sha256: str
    schema_version: int
    content_version: str
    pack_id: str
    item_count: int
    enabled_item_count: int
    random_safe_item_count: int
    format_counts: Mapping[str, int]
    daily_pool: Mapping[str, object]
    findings: tuple[AuditFinding, ...]
    listening_queue: tuple[ListeningQueueEntry, ...]


def audit_pack(pack: ContentPack, *, input_sha256: str) -> CatalogAuditReport:
    format_counts = Counter(item.format.value for item in pack.items)
    supported_formats = (
        tuple(ContentFormat)
        if pack.schema_version == 4
        else (
            ContentFormat.BREATHING,
            ContentFormat.TEXT,
            ContentFormat.VIDEO,
            ContentFormat.AUDIO,
        )
    )
    findings: list[AuditFinding] = []
    if pack.generated_at is None:
        findings.append(
            AuditFinding(
                code="pack_validation_error",
                severity=AuditSeverity.BLOCKER,
                message="invalid_generated_at: generatedAt is required for deterministic audit",
                field_paths=("$pack.generatedAt",),
                details={"contractCode": "invalid_generated_at"},
            )
        )
    else:
        try:
            validate_pack(
                pack,
                expected_version=pack.content_version,
                app_version=pack.schema_version,
                now=pack.generated_at,
            )
        except ContractError as error:
            findings.append(
                AuditFinding(
                    code="pack_validation_error",
                    severity=AuditSeverity.BLOCKER,
                    message=f"{error.code}: {error.message}",
                    field_paths=(error.path,),
                    details={"contractCode": error.code},
                )
            )

    findings.extend(_copy_findings(pack.items))
    for item in pack.items:
        findings.extend(source_findings(item))
    findings.extend(_concentration_findings(pack.items))
    media_audit_findings, listening_queue = media_findings(pack.items)
    findings.extend(media_audit_findings)

    return CatalogAuditReport(
        audit_schema_version=1,
        tool_version="catalog-audit/1",
        input_sha256=input_sha256,
        schema_version=pack.schema_version,
        content_version=pack.content_version,
        pack_id=pack.pack_id or "",
        item_count=len(pack.items),
        enabled_item_count=sum(item.enabled for item in pack.items),
        random_safe_item_count=sum(item.random_safe for item in pack.items),
        format_counts=MappingProxyType(
            {
                content_format.value: format_counts.get(content_format.value, 0)
                for content_format in supported_formats
            }
        ),
        daily_pool=MappingProxyType(_encode_daily_pool(pack)),
        findings=_sort_findings(findings),
        listening_queue=listening_queue,
    )


def normalize_copy(value: str) -> str:
    normalized = unicodedata.normalize("NFKC", value).lower()
    return "".join(
        character
        for character in normalized
        if not character.isspace()
        and not unicodedata.category(character).startswith("P")
    )


def trigram_jaccard(left: str, right: str) -> float:
    left_normalized = normalize_copy(left)
    right_normalized = normalize_copy(right)
    left_trigrams = {
        left_normalized[index : index + 3]
        for index in range(max(0, len(left_normalized) - 2))
    }
    right_trigrams = {
        right_normalized[index : index + 3]
        for index in range(max(0, len(right_normalized) - 2))
    }
    if not left_trigrams and not right_trigrams:
        return 1.0 if left_normalized == right_normalized else 0.0
    union = left_trigrams | right_trigrams
    return len(left_trigrams & right_trigrams) / len(union) if union else 0.0


def visible_text_fields(item: RuntimeContentItem) -> tuple[tuple[str, str], ...]:
    fields: list[tuple[str, str | None]] = []
    if isinstance(item, (RuntimeBreathingItem, RuntimeGuidedItem)):
        fields.extend(
            [
                ("content.mainText", item.main_text),
                ("content.instructionText", item.instruction_text),
                ("content.supportText", item.support_text),
            ]
        )
        if isinstance(item, RuntimeBreathingItem):
            fields.extend(
                [
                    ("content.inhaleText", item.inhale_text),
                    ("content.exhaleText", item.exhale_text),
                ]
            )
        elif item.source is not None:
            fields.extend(
                [
                    ("source.title", item.source.title),
                    ("source.originalText", item.source.original_text),
                    ("source.modernNote", item.source.modern_note),
                ]
            )
    elif isinstance(item, RuntimeMediaItem):
        fields.extend(
            [
                ("content.title", item.title),
                ("content.lead", item.lead),
                ("content.media.transcript", item.media.transcript),
                ("content.modernNote", item.modern_note),
            ]
        )
        if item.source is not None:
            fields.extend(
                [
                    ("content.source.title", item.source.title),
                    ("content.source.originalText", item.source.original_text),
                    ("content.source.modernNote", item.source.modern_note),
                ]
            )
    elif isinstance(item, RuntimeExperienceItem):
        experience = item.experience
        if isinstance(
            experience,
            (ProgressiveTextExperience, PhenomenologyProbeExperience),
        ):
            fields.extend(
                (
                    f"experience.beats[{index}].text",
                    beat.text,
                )
                for index, beat in enumerate(experience.beats)
            )
        elif isinstance(experience, CausalLoopExperience):
            fields.extend(
                (
                    f"experience.nodes[{index}].label",
                    node.label,
                )
                for index, node in enumerate(experience.nodes)
            )
    return tuple((path, value) for path, value in fields if value is not None)


def source_findings(item: RuntimeContentItem) -> tuple[AuditFinding, ...]:
    source = item.source if isinstance(item, (RuntimeGuidedItem, RuntimeMediaItem)) else None
    if source is None:
        return ()
    prefix = f"$items[{item.id}].source"
    findings: list[AuditFinding] = []
    required = (
        ("source_missing_title", "title", source.title),
        ("source_missing_original_text", "originalText", source.original_text),
        ("source_missing_citation", "citation", source.citation),
        ("source_missing_rights", "rights", source.rights),
    )
    for code, field_name, value in required:
        if not value.strip():
            findings.append(
                AuditFinding(
                    code=code,
                    severity=AuditSeverity.BLOCKER,
                    message=f"source {field_name} is required",
                    item_ids=(item.id,),
                    field_paths=(f"{prefix}.{field_name}",),
                )
            )
    parsed_url = urlparse(source.url or "")
    if parsed_url.scheme != "https" or not parsed_url.hostname:
        findings.append(
            AuditFinding(
                code="source_missing_https_url",
                severity=AuditSeverity.BLOCKER,
                message="source URL must be an absolute HTTPS URL",
                item_ids=(item.id,),
                field_paths=(f"{prefix}.url",),
            )
        )
    product_copy = _primary_copy(item)
    if (
        product_copy
        and source.original_text
        and normalize_copy(product_copy) == normalize_copy(source.original_text)
    ):
        findings.append(
            AuditFinding(
                code="source_layering_ambiguous",
                severity=AuditSeverity.WARNING,
                message="product copy and original source text are identical",
                item_ids=(item.id,),
                field_paths=("content.primary", f"{prefix}.originalText"),
            )
        )
    return _sort_findings(findings)


def media_findings(
    items: Sequence[RuntimeContentItem],
) -> tuple[tuple[AuditFinding, ...], tuple[ListeningQueueEntry, ...]]:
    findings: list[AuditFinding] = []
    intervals_by_url: dict[str, list[MediaInterval]] = defaultdict(list)
    reasons_by_id: dict[str, set[str]] = defaultdict(set)
    media_by_id: dict[str, RuntimeMediaItem] = {}

    for item in items:
        if not isinstance(item, RuntimeMediaItem):
            continue
        media_by_id[item.id] = item
        if item.media_format is ContentFormat.AUDIO:
            reasons_by_id[item.id].add("human_listen_required")
        prefix = f"$items[{item.id}].content.media"
        parsed_url = urlparse(item.media.media_url)
        checks = (
            (
                "media_missing_url",
                parsed_url.scheme != "https" or not parsed_url.hostname,
                "media URL must be an absolute HTTPS URL",
                f"{prefix}.mediaUrl",
            ),
            (
                "media_missing_mime_type",
                not item.media.mime_type.strip(),
                "media MIME type is required",
                f"{prefix}.mimeType",
            ),
            (
                "media_missing_duration",
                item.media.duration_seconds <= 0,
                "source media duration must be positive",
                f"{prefix}.durationSeconds",
            ),
            (
                "media_missing_byte_size",
                item.media.byte_size <= 0,
                "media byte size must be positive",
                f"{prefix}.byteSize",
            ),
            (
                "media_missing_sha256",
                not item.media.sha256.strip(),
                "media SHA-256 is required",
                f"{prefix}.sha256",
            ),
        )
        for code, failed, message, field_path in checks:
            if failed:
                findings.append(
                    _media_finding(
                        item,
                        code,
                        AuditSeverity.BLOCKER,
                        message,
                        field_path,
                    )
                )
                reasons_by_id[item.id].add(code)

        if item.media_format is not ContentFormat.AUDIO:
            continue
        start = item.media.clip_start_ms
        end = item.media.clip_end_ms
        if start is None or end is None:
            findings.append(
                _media_finding(
                    item,
                    "clip_missing_bounds",
                    AuditSeverity.BLOCKER,
                    "audio clips require start and end bounds",
                    prefix,
                )
            )
            reasons_by_id[item.id].add("clip_missing_bounds")
            continue
        invalid_bounds = False
        if start < 0 or end < 0:
            findings.append(
                _media_finding(
                    item,
                    "clip_negative_bound",
                    AuditSeverity.BLOCKER,
                    "clip bounds must be non-negative",
                    prefix,
                )
            )
            reasons_by_id[item.id].add("clip_negative_bound")
            invalid_bounds = True
        if end <= start:
            findings.append(
                _media_finding(
                    item,
                    "clip_reversed",
                    AuditSeverity.BLOCKER,
                    "clip end must be greater than clip start",
                    prefix,
                )
            )
            reasons_by_id[item.id].add("clip_reversed")
            invalid_bounds = True
        source_duration_ms = (
            item.media.duration_seconds * 1_000
            if item.media.duration_seconds > 0
            else None
        )
        if source_duration_ms is not None and end > source_duration_ms:
            findings.append(
                _media_finding(
                    item,
                    "clip_exceeds_source",
                    AuditSeverity.BLOCKER,
                    "clip end exceeds declared source duration",
                    f"{prefix}.clipEndMs",
                )
            )
            reasons_by_id[item.id].add("clip_exceeds_source")
            invalid_bounds = True
        if invalid_bounds:
            continue

        clip_duration_ms = end - start
        if abs(clip_duration_ms - item.duration_seconds * 1_000) > DURATION_TOLERANCE_MS:
            findings.append(
                _media_finding(
                    item,
                    "clip_duration_mismatch",
                    AuditSeverity.BLOCKER,
                    "clip interval does not match item duration",
                    prefix,
                    details={
                        "clipDurationMs": clip_duration_ms,
                        "itemDurationMs": item.duration_seconds * 1_000,
                        "toleranceMs": DURATION_TOLERANCE_MS,
                    },
                )
            )
            reasons_by_id[item.id].add("clip_duration_mismatch")
        if clip_duration_ms < MIN_CLIP_MS:
            findings.append(
                _media_finding(
                    item,
                    "clip_too_short",
                    AuditSeverity.WARNING,
                    f"clip is shorter than {MIN_CLIP_MS} ms",
                    prefix,
                    details={"clipDurationMs": clip_duration_ms},
                )
            )
            reasons_by_id[item.id].add("clip_too_short")
        intervals_by_url[item.media.media_url].append(
            MediaInterval(
                item_id=item.id,
                media_url=item.media.media_url,
                source_duration_ms=source_duration_ms,
                clip_start_ms=start,
                clip_end_ms=end,
            )
        )

    for media_url, intervals in sorted(intervals_by_url.items()):
        ordered = sorted(
            intervals,
            key=lambda interval: (
                interval.clip_start_ms,
                interval.clip_end_ms,
                interval.item_id,
            ),
        )
        duplicate_groups: dict[tuple[int, int], list[MediaInterval]] = defaultdict(list)
        for interval in ordered:
            duplicate_groups[(interval.clip_start_ms, interval.clip_end_ms)].append(interval)
        for (start, end), duplicates in sorted(duplicate_groups.items()):
            if len(duplicates) < 2:
                continue
            item_ids = tuple(sorted(interval.item_id for interval in duplicates))
            findings.append(
                AuditFinding(
                    code="clip_duplicate_interval",
                    severity=AuditSeverity.WARNING,
                    message="multiple items use the same source interval",
                    item_ids=item_ids,
                    field_paths=("content.media.clipStartMs", "content.media.clipEndMs"),
                    details={"mediaUrl": media_url, "startMs": start, "endMs": end},
                )
            )
            for item_id in item_ids:
                reasons_by_id[item_id].add("clip_duplicate_interval")

        for left, right in zip(ordered, ordered[1:]):
            if (
                left.clip_start_ms == right.clip_start_ms
                and left.clip_end_ms == right.clip_end_ms
            ):
                continue
            overlap_ms = left.clip_end_ms - right.clip_start_ms
            if overlap_ms > OVERLAP_WARNING_MS:
                item_ids = tuple(sorted((left.item_id, right.item_id)))
                findings.append(
                    AuditFinding(
                        code="clip_overlap",
                        severity=AuditSeverity.WARNING,
                        message=f"adjacent source clips overlap by {overlap_ms} ms",
                        item_ids=item_ids,
                        field_paths=(
                            "content.media.clipStartMs",
                            "content.media.clipEndMs",
                        ),
                        details={"mediaUrl": media_url, "overlapMs": overlap_ms},
                    )
                )
                for item_id in item_ids:
                    reasons_by_id[item_id].add("clip_overlap")
            gap_ms = right.clip_start_ms - left.clip_end_ms
            if gap_ms > GAP_WARNING_MS:
                item_ids = tuple(sorted((left.item_id, right.item_id)))
                findings.append(
                    AuditFinding(
                        code="clip_gap",
                        severity=AuditSeverity.WARNING,
                        message=f"adjacent source clips leave a {gap_ms} ms gap",
                        item_ids=item_ids,
                        field_paths=(
                            "content.media.clipStartMs",
                            "content.media.clipEndMs",
                        ),
                        details={"mediaUrl": media_url, "gapMs": gap_ms},
                    )
                )
                for item_id in item_ids:
                    reasons_by_id[item_id].add("clip_gap")

    queue = tuple(
        ListeningQueueEntry(
            item_id=item_id,
            media_url=item.media.media_url,
            clip_start_ms=item.media.clip_start_ms,
            clip_end_ms=item.media.clip_end_ms,
            reason_codes=tuple(sorted(reason_codes)),
        )
        for item_id, reason_codes in sorted(reasons_by_id.items())
        if reason_codes
        for item in (media_by_id[item_id],)
    )
    return _sort_findings(findings), _sort_listening_queue(queue)


def render_audit_json(report: CatalogAuditReport) -> bytes:
    root = {
        "auditSchemaVersion": report.audit_schema_version,
        "toolVersion": report.tool_version,
        "inputSha256": report.input_sha256,
        "schemaVersion": report.schema_version,
        "contentVersion": report.content_version,
        "packId": report.pack_id,
        "itemCount": report.item_count,
        "enabledItemCount": report.enabled_item_count,
        "randomSafeItemCount": report.random_safe_item_count,
        "formatCounts": dict(report.format_counts),
        "dailyPool": _plain_value(report.daily_pool),
        "findingCounts": {
            "blocker": sum(
                finding.severity is AuditSeverity.BLOCKER
                for finding in report.findings
            ),
            "warning": sum(
                finding.severity is AuditSeverity.WARNING
                for finding in report.findings
            ),
        },
        "findings": [
            {
                "code": finding.code,
                "severity": finding.severity.value,
                "message": finding.message,
                "itemIds": list(finding.item_ids),
                "fieldPaths": list(finding.field_paths),
                "details": _plain_value(finding.details),
            }
            for finding in _sort_findings(report.findings)
        ],
        "listeningQueue": [
            {
                "itemId": entry.item_id,
                "mediaUrl": entry.media_url,
                "clipStartMs": entry.clip_start_ms,
                "clipEndMs": entry.clip_end_ms,
                "reasonCodes": list(entry.reason_codes),
            }
            for entry in _sort_listening_queue(report.listening_queue)
        ],
    }
    return (json.dumps(root, ensure_ascii=False, sort_keys=True, indent=2) + "\n").encode(
        "utf-8"
    )


def render_audit_markdown(report: CatalogAuditReport) -> bytes:
    blocker_count = sum(
        finding.severity is AuditSeverity.BLOCKER for finding in report.findings
    )
    warning_count = sum(
        finding.severity is AuditSeverity.WARNING for finding in report.findings
    )
    lines = [
        "# 蛋房正式内容池审计",
        "",
        f"- contentVersion：`{report.content_version}`",
        f"- packId：`{report.pack_id}`",
        f"- schemaVersion：{report.schema_version}",
        f"- 输入 SHA-256：`{report.input_sha256}`",
        f"- 总条目：{report.item_count}",
        f"- 启用条目：{report.enabled_item_count}",
        f"- 随机安全条目：{report.random_safe_item_count}",
        f"- 阻断项：{blocker_count}",
        f"- 警告项：{warning_count}",
        f"- 待听条目：{len(report.listening_queue)}",
        "",
        "## 格式供给",
        "",
        "| 格式 | 数量 |",
        "| --- | ---: |",
    ]
    for content_format, count in sorted(report.format_counts.items()):
        lines.append(f"| {content_format} | {count} |")
    if report.format_counts.get(ContentFormat.VIDEO.value, 0) == 0:
        lines.extend(
            [
                "",
                "视频供给：0；这是当前内容供给事实，不表示客户端不支持视频。",
            ]
        )

    lines.extend(["", "## 发现", ""])
    findings = _sort_findings(report.findings)
    if not findings:
        lines.append("无自动发现。")
    else:
        for finding in findings:
            item_suffix = (
                f"（条目：{', '.join(finding.item_ids)}）"
                if finding.item_ids
                else ""
            )
            lines.append(
                f"- [{finding.severity.value}] `{finding.code}`："
                f"{finding.message}{item_suffix}"
            )

    lines.extend(["", "## 待听列表", ""])
    queue = _sort_listening_queue(report.listening_queue)
    if not queue:
        lines.append("无。")
    else:
        lines.append("自动检查不能替代人工听审；语义匹配和剪辑质量仍需逐条确认。")
        lines.append("")
        for entry in queue:
            lines.append(
                f"- `{entry.item_id}` · {entry.clip_start_ms}–{entry.clip_end_ms} ms"
                f" · {', '.join(entry.reason_codes)}"
            )
    return ("\n".join(lines).rstrip() + "\n").encode("utf-8")


def _encode_daily_pool(pack: ContentPack) -> dict[str, object]:
    policy = pack.daily_pool
    if policy is None:
        return {}
    return {
        "minItems": policy.min_items,
        "maxItems": policy.max_items,
        "formatWeights": {
            content_format.value: weight
            for content_format, weight in policy.format_weights.items()
        },
        "maxPerFormat": {
            content_format.value: cap
            for content_format, cap in policy.max_per_format.items()
        },
        "avoidSingleFormat": policy.avoid_single_format,
        "policyVersion": policy.policy_version,
    }


def _copy_findings(items: Sequence[RuntimeContentItem]) -> tuple[AuditFinding, ...]:
    findings: list[AuditFinding] = []
    findings.extend(
        _exact_duplicate_findings(
            items,
            code="duplicate_id",
            label="item ID",
            field_path="id",
            value_for=lambda item: item.id,
            severity=AuditSeverity.BLOCKER,
            normalize=False,
        )
    )
    findings.extend(
        _exact_duplicate_findings(
            items,
            code="duplicate_title",
            label="media title",
            field_path="content.title",
            value_for=lambda item: item.title if isinstance(item, RuntimeMediaItem) else None,
        )
    )
    findings.extend(
        _exact_duplicate_findings(
            items,
            code="duplicate_primary_copy",
            label="primary copy",
            field_path="content.primary",
            value_for=_primary_copy,
        )
    )
    findings.extend(
        _exact_duplicate_findings(
            items,
            code="duplicate_action_copy",
            label="action copy",
            field_path="content.action",
            value_for=_action_copy,
        )
    )

    candidates = sorted(
        (
            (item.id, primary, normalize_copy(primary))
            for item in items
            if (primary := _primary_copy(item))
            and len(normalize_copy(primary)) >= MIN_NEAR_DUPLICATE_LENGTH
        ),
        key=lambda value: value[0],
    )
    for left, right in combinations(candidates, 2):
        if left[2] == right[2]:
            continue
        similarity = trigram_jaccard(left[1], right[1])
        if similarity >= NEAR_DUPLICATE_THRESHOLD:
            item_ids = tuple(sorted((left[0], right[0])))
            findings.append(
                AuditFinding(
                    code="near_duplicate_copy",
                    severity=AuditSeverity.WARNING,
                    message="primary copy is near-duplicate after normalization",
                    item_ids=item_ids,
                    field_paths=("content.primary",),
                    details={"similarity": round(similarity, 4)},
                )
            )

    for item in items:
        primary = _primary_copy(item)
        primary_length = len(normalize_copy(primary)) if primary else 0
        if primary and primary_length < MIN_PRIMARY_COPY_CHARS:
            findings.append(
                AuditFinding(
                    code="copy_too_short",
                    severity=AuditSeverity.WARNING,
                    message=f"primary copy is shorter than {MIN_PRIMARY_COPY_CHARS} characters",
                    item_ids=(item.id,),
                    field_paths=("content.primary",),
                    details={"normalizedLength": primary_length},
                )
            )
        if primary_length > MAX_PRIMARY_COPY_CHARS:
            findings.append(
                AuditFinding(
                    code="copy_too_long",
                    severity=AuditSeverity.WARNING,
                    message=f"primary copy is longer than {MAX_PRIMARY_COPY_CHARS} characters",
                    item_ids=(item.id,),
                    field_paths=("content.primary",),
                    details={"normalizedLength": primary_length},
                )
            )
        if isinstance(item, (RuntimeBreathingItem, RuntimeGuidedItem)):
            if not item.instruction_text.strip():
                findings.append(
                    AuditFinding(
                        code="missing_action",
                        severity=AuditSeverity.WARNING,
                        message="guided content requires an executable action",
                        item_ids=(item.id,),
                        field_paths=("content.instructionText",),
                    )
                )
            if not (item.support_text and item.support_text.strip()):
                findings.append(
                    AuditFinding(
                        code="missing_risk_boundary",
                        severity=AuditSeverity.WARNING,
                        message="guided content has no support/risk-boundary copy",
                        item_ids=(item.id,),
                        field_paths=("content.supportText",),
                    )
                )
        elif isinstance(item, RuntimeMediaItem) and not (
            item.modern_note and item.modern_note.strip()
        ):
            findings.append(
                AuditFinding(
                    code="missing_risk_boundary",
                    severity=AuditSeverity.WARNING,
                    message="media content has no modern-note/risk boundary",
                    item_ids=(item.id,),
                    field_paths=("content.modernNote",),
                )
            )

        for field_path, value in visible_text_fields(item):
            lowered = value.lower()
            for code, phrases in (
                ("generic_reassurance", GENERIC_REASSURANCE_PHRASES),
                ("diagnostic_language", DIAGNOSTIC_PHRASES),
                ("absolute_language", ABSOLUTE_PHRASES),
            ):
                for phrase in phrases:
                    if phrase in lowered:
                        findings.append(
                            AuditFinding(
                                code=code,
                                severity=AuditSeverity.WARNING,
                                message=f"matched phrase: {phrase}",
                                item_ids=(item.id,),
                                field_paths=(field_path,),
                                details={"matchedPhrase": phrase},
                            )
                        )
            for term in INTERNAL_TERMS:
                if term.lower() in lowered:
                    findings.append(
                        AuditFinding(
                            code="internal_term_visible",
                            severity=AuditSeverity.BLOCKER,
                            message=f"user-visible copy contains internal term: {term}",
                            item_ids=(item.id,),
                            field_paths=(field_path,),
                            details={"matchedTerm": term},
                        )
                    )
    return _sort_findings(findings)


def _media_finding(
    item: RuntimeMediaItem,
    code: str,
    severity: AuditSeverity,
    message: str,
    field_path: str,
    *,
    details: Mapping[str, object] | None = None,
) -> AuditFinding:
    return AuditFinding(
        code=code,
        severity=severity,
        message=message,
        item_ids=(item.id,),
        field_paths=(field_path,),
        details={} if details is None else details,
    )


def _exact_duplicate_findings(
    items: Sequence[RuntimeContentItem],
    *,
    code: str,
    label: str,
    field_path: str,
    value_for,
    severity: AuditSeverity = AuditSeverity.WARNING,
    normalize: bool = True,
) -> tuple[AuditFinding, ...]:
    grouped: dict[str, list[str]] = defaultdict(list)
    for item in items:
        value = value_for(item)
        if value is None:
            continue
        key = normalize_copy(value) if normalize else value
        if key:
            grouped[key].append(item.id)
    return _sort_findings(
        AuditFinding(
            code=code,
            severity=severity,
            message=f"duplicate {label}",
            item_ids=tuple(sorted(item_ids)),
            field_paths=(field_path,),
        )
        for item_ids in grouped.values()
        if len(item_ids) > 1
    )


def _primary_copy(item: RuntimeContentItem) -> str | None:
    if isinstance(item, (RuntimeBreathingItem, RuntimeGuidedItem)):
        return item.main_text
    if isinstance(item, RuntimeMediaItem):
        return item.title
    if isinstance(item, RuntimeExperienceItem):
        fields = visible_text_fields(item)
        return " ".join(value for _, value in fields) or None
    return None


def _action_copy(item: RuntimeContentItem) -> str | None:
    if isinstance(item, (RuntimeBreathingItem, RuntimeGuidedItem)):
        return item.instruction_text
    if isinstance(item, RuntimeMediaItem):
        return item.lead
    if isinstance(item, RuntimeExperienceItem):
        fields = visible_text_fields(item)
        return " ".join(value for _, value in fields[1:]) or None
    return None


def _concentration_findings(
    items: Sequence[RuntimeContentItem],
) -> tuple[AuditFinding, ...]:
    if len(items) < CONCENTRATION_MIN_ITEMS:
        return ()
    dimensions = (
        ("format_concentration", "format", [item.format.value for item in items]),
        (
            "theme_concentration",
            "template",
            [
                item.template.value
                if hasattr(item.template, "value")
                else str(item.template)
                for item in items
            ],
        ),
        ("state_concentration", "state", [state for item in items for state in item.states]),
        ("method_concentration", "method", [item.method.value for item in items]),
    )
    findings: list[AuditFinding] = []
    for code, dimension, values in dimensions:
        counts = Counter(values)
        value, count = sorted(counts.items(), key=lambda pair: (-pair[1], pair[0]))[0]
        denominator = len(items)
        if dimension == "state":
            count = sum(value in item.states for item in items)
        ratio = count / denominator
        if ratio >= CONCENTRATION_THRESHOLD:
            findings.append(
                AuditFinding(
                    code=code,
                    severity=AuditSeverity.WARNING,
                    message=f"{dimension} '{value}' appears in {count}/{denominator} items",
                    details={
                        "dimension": dimension,
                        "value": value,
                        "count": count,
                        "totalItems": denominator,
                        "ratio": round(ratio, 4),
                    },
                )
            )
    return _sort_findings(findings)


def _sort_findings(findings) -> tuple[AuditFinding, ...]:
    severity_rank = {AuditSeverity.BLOCKER: 0, AuditSeverity.WARNING: 1}
    return tuple(
        sorted(
            findings,
            key=lambda finding: (
                severity_rank[finding.severity],
                finding.code,
                finding.item_ids,
                finding.field_paths,
                finding.message,
            ),
        )
    )


def _sort_listening_queue(entries) -> tuple[ListeningQueueEntry, ...]:
    return tuple(
        sorted(
            entries,
            key=lambda entry: (
                entry.item_id,
                entry.media_url,
                -1 if entry.clip_start_ms is None else entry.clip_start_ms,
                -1 if entry.clip_end_ms is None else entry.clip_end_ms,
            ),
        )
    )


def _plain_value(value):
    if isinstance(value, Mapping):
        return {key: _plain_value(item) for key, item in value.items()}
    if isinstance(value, tuple):
        return [_plain_value(item) for item in value]
    return value
