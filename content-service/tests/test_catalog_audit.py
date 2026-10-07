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
    media_findings,
    normalize_copy,
    render_audit_json,
    render_audit_markdown,
    source_findings,
    trigram_jaccard,
    visible_text_fields,
)
from calm_content.contract import ContentFormat, RuntimeGuidedItem, Source, decode_pack


REPO_ROOT = Path(__file__).resolve().parents[2]
PACK_V3 = REPO_ROOT / "contracts" / "fixtures" / "pack.v3.json"
PACK_V4 = REPO_ROOT / "contracts" / "fixtures" / "pack.v4.json"


def _codes(report: CatalogAuditReport) -> set[str]:
    return {finding.code for finding in report.findings}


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
    assert "pack_validation_error" not in {
        finding["code"] for finding in rendered["findings"]
    }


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

    contract_findings = tuple(
        finding
        for finding in report.findings
        if finding.code == "pack_validation_error"
    )
    assert contract_findings == (
        AuditFinding(
            code="pack_validation_error",
            severity=AuditSeverity.BLOCKER,
            message="invalid_daily_pool_range: minItems and maxItems must satisfy 3 <= min <= max <= 7",
            field_paths=("$pack.dailyPool",),
            details={"contractCode": "invalid_daily_pool_range"},
        ),
    )


def test_normalize_copy_applies_nfkc_lowercase_and_removes_space_and_punctuation() -> None:
    assert normalize_copy(" ＡＢＣ，Hello！ 世界。 ") == "abchello世界"
    assert normalize_copy("\t同 一\n句？") == "同一句"


def test_trigram_similarity_straddles_the_point_eight_two_threshold() -> None:
    assert trigram_jaccard("abcdefghijkl", "abcdefghijkX") < 0.82
    assert trigram_jaccard("abcdefghijklm", "abcdefghijklX") >= 0.82
    assert trigram_jaccard("十二个字以内", "十二个字以内") == 1.0


def test_visible_copy_fields_cover_guided_media_and_experience_text() -> None:
    v3 = decode_pack(PACK_V3.read_bytes())
    guided = next(item for item in v3.items if isinstance(item, RuntimeGuidedItem))
    audio = next(item for item in v3.items if item.format is ContentFormat.AUDIO)
    experience = decode_pack(PACK_V4.read_bytes()).items[0]

    guided_fields = dict(visible_text_fields(guided))
    audio_fields = dict(visible_text_fields(audio))
    experience_fields = dict(visible_text_fields(experience))

    assert guided_fields["content.mainText"] == guided.main_text
    assert guided_fields["content.instructionText"] == guided.instruction_text
    assert guided_fields["source.modernNote"] == guided.source.modern_note
    assert audio_fields["content.title"] == audio.title
    assert audio_fields["content.lead"] == audio.lead
    assert audio_fields["content.media.transcript"] == audio.media.transcript
    assert experience_fields["experience.beats[0].text"] == "先看见念头出现。"


def test_duplicate_and_near_duplicate_copy_are_reported_in_stable_pairs() -> None:
    pack = decode_pack(PACK_V3.read_bytes())
    guided = next(item for item in pack.items if isinstance(item, RuntimeGuidedItem))
    audio = next(item for item in pack.items if item.format is ContentFormat.AUDIO)
    duplicate_guided = replace(guided, id="text-v3-002")
    near_guided = replace(
        guided,
        id="text-v3-003",
        main_text="abcdefghijklX",
        instruction_text="写下当前唯一可核对的事实。",
    )
    base_guided = replace(guided, main_text="abcdefghijklm")
    duplicate_audio = replace(audio, id="audio-v3-002")
    duplicate_id = replace(guided)
    candidate = replace(
        pack,
        items=(
            base_guided,
            duplicate_guided,
            near_guided,
            audio,
            duplicate_audio,
            duplicate_id,
        ),
    )

    report = audit_pack(candidate, input_sha256="e" * 64)

    assert {
        "duplicate_id",
        "duplicate_title",
        "duplicate_primary_copy",
        "duplicate_action_copy",
        "near_duplicate_copy",
    } <= _codes(report)
    near_pairs = [
        finding.item_ids
        for finding in report.findings
        if finding.code == "near_duplicate_copy"
    ]
    assert near_pairs == sorted(near_pairs)
    assert all(pair == tuple(sorted(pair)) for pair in near_pairs)


def test_copy_language_action_risk_and_internal_terms_are_audited() -> None:
    pack = decode_pack(PACK_V3.read_bytes())
    guided = next(item for item in pack.items if isinstance(item, RuntimeGuidedItem))
    risky = replace(
        guided,
        main_text="你就是太敏感，一切都会过去，这一定没问题。",
        instruction_text="",
        support_text=None,
        source=replace(guided.source, modern_note="北小河推荐：同版本内容目录"),
    )

    report = audit_pack(replace(pack, items=(risky,)), input_sha256="f" * 64)

    assert {
        "generic_reassurance",
        "diagnostic_language",
        "absolute_language",
        "missing_action",
        "missing_risk_boundary",
        "internal_term_visible",
    } <= _codes(report)
    internal = [
        finding
        for finding in report.findings
        if finding.code == "internal_term_visible"
    ]
    assert internal
    assert all(finding.severity is AuditSeverity.BLOCKER for finding in internal)


def test_source_findings_require_complete_https_layers() -> None:
    pack = decode_pack(PACK_V3.read_bytes())
    guided = next(item for item in pack.items if isinstance(item, RuntimeGuidedItem))
    incomplete = replace(
        guided,
        main_text="同一句产品文案",
        source=Source(
            title="",
            original_text="同一句产品文案",
            citation="",
            rights="",
            modern_note="解释",
            url="http://example.com/source",
        ),
    )

    findings = source_findings(incomplete)

    assert {finding.code for finding in findings} == {
        "source_missing_title",
        "source_missing_citation",
        "source_missing_https_url",
        "source_missing_rights",
        "source_layering_ambiguous",
    }
    assert all(finding.severity is AuditSeverity.BLOCKER for finding in findings[:-1])


def test_missing_original_text_is_a_source_blocker() -> None:
    pack = decode_pack(PACK_V3.read_bytes())
    guided = next(item for item in pack.items if isinstance(item, RuntimeGuidedItem))
    incomplete = replace(
        guided,
        source=replace(guided.source, original_text=""),
    )

    findings = source_findings(incomplete)

    assert any(
        finding.code == "source_missing_original_text"
        and finding.severity is AuditSeverity.BLOCKER
        for finding in findings
    )


def test_format_theme_state_and_method_concentration_are_reported() -> None:
    pack = decode_pack(PACK_V3.read_bytes())
    guided = next(item for item in pack.items if isinstance(item, RuntimeGuidedItem))
    items = tuple(
        replace(
            guided,
            id=f"concentrated-{index:02d}",
            main_text=f"第{index}条观察只描述当前事实与推断的差别。",
            instruction_text=f"写下第{index}条可以单独核对的事实。",
        )
        for index in range(10)
    )

    report = audit_pack(replace(pack, items=items), input_sha256="1" * 64)

    assert {
        "format_concentration",
        "theme_concentration",
        "state_concentration",
        "method_concentration",
    } <= _codes(report)


def test_media_metadata_and_invalid_clip_bounds_are_blockers() -> None:
    pack = decode_pack(PACK_V3.read_bytes())
    audio = next(item for item in pack.items if item.format is ContentFormat.AUDIO)
    cases = (
        replace(audio, id="bad-url", media=replace(audio.media, media_url="http://media.test/a")),
        replace(audio, id="bad-mime", media=replace(audio.media, mime_type="")),
        replace(audio, id="bad-duration", media=replace(audio.media, duration_seconds=0)),
        replace(audio, id="bad-size", media=replace(audio.media, byte_size=0)),
        replace(audio, id="bad-sha", media=replace(audio.media, sha256="")),
        replace(
            audio,
            id="missing-bounds",
            media=replace(audio.media, clip_start_ms=None, clip_end_ms=None),
        ),
        replace(
            audio,
            id="negative-bound",
            media=replace(audio.media, clip_start_ms=-1, clip_end_ms=10_000),
        ),
        replace(
            audio,
            id="reversed-bound",
            media=replace(audio.media, clip_start_ms=10_000, clip_end_ms=5_000),
        ),
        replace(
            audio,
            id="past-source",
            media=replace(audio.media, clip_start_ms=330_000, clip_end_ms=337_000),
            duration_seconds=7,
        ),
        replace(
            audio,
            id="duration-mismatch",
            media=replace(audio.media, clip_start_ms=0, clip_end_ms=10_000),
            duration_seconds=28,
        ),
    )

    findings, queue = media_findings(cases)

    assert {
        "media_missing_url",
        "media_missing_mime_type",
        "media_missing_duration",
        "media_missing_byte_size",
        "media_missing_sha256",
        "clip_missing_bounds",
        "clip_negative_bound",
        "clip_reversed",
        "clip_exceeds_source",
        "clip_duration_mismatch",
    } <= {finding.code for finding in findings}
    invalid_codes = {
        "media_missing_url",
        "media_missing_mime_type",
        "media_missing_duration",
        "media_missing_byte_size",
        "media_missing_sha256",
        "clip_missing_bounds",
        "clip_negative_bound",
        "clip_reversed",
        "clip_exceeds_source",
        "clip_duration_mismatch",
    }
    assert all(
        finding.severity is AuditSeverity.BLOCKER
        for finding in findings
        if finding.code in invalid_codes
    )
    assert {entry.item_id for entry in queue} == {item.id for item in cases}


def test_same_source_clip_intervals_report_duplicate_overlap_gap_and_short_clip() -> None:
    pack = decode_pack(PACK_V3.read_bytes())
    audio = next(item for item in pack.items if item.format is ContentFormat.AUDIO)

    def clipped(item_id: str, start: int, end: int, seconds: int):
        return replace(
            audio,
            id=item_id,
            duration_seconds=seconds,
            media=replace(audio.media, clip_start_ms=start, clip_end_ms=end),
        )

    items = (
        clipped("clip-a", 0, 10_000, 10),
        clipped("clip-b", 0, 10_000, 10),
        clipped("clip-c", 9_500, 20_000, 10),
        clipped("clip-d", 20_000, 30_000, 10),
        clipped("clip-e", 33_001, 37_000, 4),
    )

    findings, queue = media_findings(items)

    assert {
        "clip_duplicate_interval",
        "clip_overlap",
        "clip_gap",
        "clip_too_short",
    } <= {finding.code for finding in findings}
    assert all(
        finding.severity is AuditSeverity.WARNING
        for finding in findings
        if finding.code
        in {"clip_duplicate_interval", "clip_overlap", "clip_gap", "clip_too_short"}
    )
    assert [entry.item_id for entry in queue] == [
        "clip-a",
        "clip-b",
        "clip-c",
        "clip-d",
        "clip-e",
    ]
    assert all("human_listen_required" in entry.reason_codes for entry in queue)
    assert "clip_duplicate_interval" in queue[0].reason_codes
    assert "clip_overlap" in queue[2].reason_codes
    assert "clip_gap" in queue[4].reason_codes
    assert "clip_too_short" in queue[4].reason_codes


def test_adjacent_audio_clips_do_not_create_gap_or_overlap_warnings() -> None:
    pack = decode_pack(PACK_V3.read_bytes())
    audio = next(item for item in pack.items if item.format is ContentFormat.AUDIO)
    first = replace(
        audio,
        id="adjacent-a",
        duration_seconds=10,
        media=replace(audio.media, clip_start_ms=0, clip_end_ms=10_000),
    )
    second = replace(
        audio,
        id="adjacent-b",
        duration_seconds=10,
        media=replace(audio.media, clip_start_ms=10_000, clip_end_ms=20_000),
    )

    findings, _ = media_findings((first, second))

    assert not {"clip_gap", "clip_overlap"} & {finding.code for finding in findings}
