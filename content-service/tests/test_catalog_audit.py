from __future__ import annotations

from dataclasses import replace
import json
from pathlib import Path

from calm_content.catalog_audit import (
    AuditFinding,
    AuditSeverity,
    CatalogAuditReport,
    ListeningQueueEntry,
    audit_pack,
    render_audit_json,
    render_audit_markdown,
)
from calm_content.contract import ContentFormat, decode_pack


REPO_ROOT = Path(__file__).resolve().parents[2]
PACK_V3 = REPO_ROOT / "contracts" / "fixtures" / "pack.v3.json"


def test_summary_reports_catalog_identity_inventory_and_daily_policy() -> None:
    pack = decode_pack(PACK_V3.read_bytes())

    report = audit_pack(pack, input_sha256="a" * 64)
    rendered = json.loads(render_audit_json(report))

    assert set(rendered) == {
        "auditSchemaVersion",
        "toolVersion",
        "inputSha256",
        "schemaVersion",
        "contentVersion",
        "packId",
        "itemCount",
        "enabledItemCount",
        "randomSafeItemCount",
        "formatCounts",
        "dailyPool",
        "findingCounts",
        "findings",
        "listeningQueue",
    }
    assert rendered["auditSchemaVersion"] == 1
    assert rendered["toolVersion"] == "catalog-audit/1"
    assert rendered["inputSha256"] == "a" * 64
    assert rendered["schemaVersion"] == 3
    assert rendered["contentVersion"] == "2026.09.29.1"
    assert rendered["packId"] == "danfang-cn-2026-09-29-01"
    assert rendered["itemCount"] == 4
    assert rendered["enabledItemCount"] == 4
    assert rendered["randomSafeItemCount"] == 4
    assert rendered["formatCounts"] == {
        "audio": 1,
        "breathing": 1,
        "text": 1,
        "video": 1,
    }
    assert rendered["dailyPool"] == {
        "avoidSingleFormat": True,
        "formatWeights": {
            "audio": 30,
            "breathing": 25,
            "text": 45,
            "video": 0,
        },
        "maxItems": 7,
        "maxPerFormat": {"breathing": 1},
        "minItems": 3,
        "policyVersion": 2,
    }
    assert rendered["findingCounts"] == {"blocker": 0, "warning": 0}


def test_render_is_deterministic_sorted_utf8_and_newline_terminated() -> None:
    report = CatalogAuditReport(
        audit_schema_version=1,
        tool_version="catalog-audit/1",
        input_sha256="b" * 64,
        schema_version=3,
        content_version="2026.10.03.1",
        pack_id="formal",
        item_count=2,
        enabled_item_count=2,
        random_safe_item_count=2,
        format_counts={"video": 0, "text": 2},
        daily_pool={"maxItems": 7, "minItems": 3},
        findings=(
            AuditFinding(
                code="z-warning",
                severity=AuditSeverity.WARNING,
                message="最后",
                item_ids=("b",),
            ),
            AuditFinding(
                code="a-blocker",
                severity=AuditSeverity.BLOCKER,
                message="先处理",
                item_ids=("a",),
            ),
        ),
        listening_queue=(
            ListeningQueueEntry("b", "https://example.com/b.m4a", 20, 40, ("z",)),
            ListeningQueueEntry("a", "https://example.com/a.m4a", 0, 20, ("a",)),
        ),
    )

    first_json = render_audit_json(report)
    second_json = render_audit_json(report)
    first_markdown = render_audit_markdown(report)

    assert first_json == second_json
    assert first_json.endswith(b"\n")
    assert first_markdown.endswith(b"\n")
    assert "先处理" in first_json.decode("utf-8")
    decoded = json.loads(first_json)
    assert [finding["code"] for finding in decoded["findings"]] == [
        "a-blocker",
        "z-warning",
    ]
    assert [entry["itemId"] for entry in decoded["listeningQueue"]] == ["a", "b"]
    markdown = first_markdown.decode("utf-8")
    assert "- 阻断项：1" in markdown
    assert "- 警告项：1" in markdown
    assert "- 待听条目：2" in markdown


def test_summary_marks_zero_video_as_supply_fact_not_client_failure() -> None:
    pack = decode_pack(PACK_V3.read_bytes())
    without_video = replace(
        pack,
        items=tuple(item for item in pack.items if item.format is not ContentFormat.VIDEO),
    )

    markdown = render_audit_markdown(
        audit_pack(without_video, input_sha256="c" * 64)
    ).decode("utf-8")

    assert "视频供给：0" in markdown
    assert "不表示客户端不支持视频" in markdown
    assert "unsupported" not in markdown.lower()


def test_pack_validation_error_is_reported_as_blocker() -> None:
    pack = decode_pack(PACK_V3.read_bytes())
    assert pack.daily_pool is not None
    invalid = replace(pack, daily_pool=replace(pack.daily_pool, min_items=8))

    report = audit_pack(invalid, input_sha256="d" * 64)

    assert report.findings == (
        AuditFinding(
            code="pack_validation_error",
            severity=AuditSeverity.BLOCKER,
            message="invalid_daily_pool_range: minItems and maxItems must satisfy 3 <= min <= max <= 7",
            field_paths=("$pack.dailyPool",),
            details={"contractCode": "invalid_daily_pool_range"},
        ),
    )
