from __future__ import annotations

from collections import Counter
from dataclasses import dataclass, field
from enum import Enum
import json
from types import MappingProxyType
from typing import Mapping

from .contract import ContentFormat, ContentPack, ContractError
from .validation import validate_pack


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
        listening_queue=(),
    )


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
