from __future__ import annotations

from dataclasses import replace
from datetime import datetime, timezone
import json
from pathlib import Path

import pytest

from calm_content.cli import main
from calm_content.contract import ContentFormat, ContractError, decode_pack
from calm_content.editorial import EditorialStatus
from calm_content.gold_cohort import (
    GOLD_COHORT_GROUPS,
    compile_gold_review_v4,
    load_gold_cohort,
)
from calm_content.review_register import (
    PrimaryDecision,
    load_review_register,
)
from calm_content.validation import validate_pack


ROOT = Path(__file__).resolve().parents[2]
SOURCE_DIR = ROOT / "content-source" / "gold-cohort-01"
REGISTER = SOURCE_DIR / "review-register.json"
GENERATED_AT = datetime(2026, 10, 7, 12, 0, tzinfo=timezone.utc)


def _inputs():
    return load_gold_cohort(SOURCE_DIR), load_review_register(REGISTER)


def _compile(cohort=None, register=None) -> bytes:
    default_cohort, default_register = _inputs()
    return compile_gold_review_v4(
        cohort or default_cohort,
        register or default_register,
        content_version="2026.10.07.9001",
        pack_id="danfang-gold-cohort-01",
        generated_at=GENERATED_AT,
    )


def test_gold_review_v4_is_deterministic_text_only_and_runtime_only() -> None:
    first = _compile()
    second = _compile()
    assert first == second
    root = json.loads(first)
    assert root["schemaVersion"] == 4
    assert root["contentVersion"] == "2026.10.07.9001"
    assert root["packId"] == "danfang-gold-cohort-01"
    assert root["dailyPool"] == {
        "minItems": 3,
        "maxItems": 7,
        "formatWeights": {
            "breathing": 0,
            "text": 100,
            "video": 0,
            "audio": 0,
            "experience": 0,
        },
        "maxPerFormat": {},
        "avoidSingleFormat": False,
        "policyVersion": 3,
    }
    expected_ids = {item_id for ids in GOLD_COHORT_GROUPS.values() for item_id in ids}
    assert {item["id"] for item in root["items"]} == expected_ids
    assert len(root["items"]) == 30
    assert {item["format"] for item in root["items"]} == {"text"}
    rendered = first.decode("utf-8")
    for editorial_key in (
        "status",
        "author",
        "methodRationale",
        "riskNotes",
        "reviewEvidence",
        "cognitiveLoad",
        "provenance",
        "primaryDecision",
        "flags",
        "gateStatus",
    ):
        assert editorial_key not in rendered
    pack = decode_pack(first)
    assert pack.schema_version == 4
    assert {item.format for item in pack.items} == {ContentFormat.TEXT}
    validate_pack(pack, pack.content_version, app_version=4, now=GENERATED_AT)


def test_compile_rejects_decision_while_register_claims_review_has_not_started() -> None:
    cohort, register = _inputs()
    empty_entries = tuple(
        replace(
            entry,
            primary_decision=None,
            flags=(),
            safety_decision=None,
            source_decision=None,
            reviewer_role=None,
            review_date=None,
            note=None,
        )
        for entry in register.entries
    )
    awaiting = replace(
        register,
        gate_status="awaiting_human_review",
        entries=empty_entries,
    )
    changed = replace(awaiting.entries[0], primary_decision=PrimaryDecision.KEEP)
    with pytest.raises(ContractError) as caught:
        _compile(cohort, replace(awaiting, entries=(changed, *awaiting.entries[1:])))
    assert caught.value.code == "gold_human_decision_present"


def test_compile_fails_closed_on_total_quota_and_missing_id() -> None:
    cohort, register = _inputs()
    filename = next(iter(GOLD_COHORT_GROUPS))
    records = dict(cohort.records_by_file)
    records[filename] = records[filename][:-1]
    with pytest.raises(ContractError) as caught:
        _compile(replace(cohort, records_by_file=records), register)
    assert caught.value.code == "invalid_gold_total"

    records = dict(cohort.records_by_file)
    records[filename] = (*records[filename], records[filename][-1])
    with pytest.raises(ContractError) as caught:
        _compile(replace(cohort, records_by_file=records), register)
    assert caught.value.code == "invalid_gold_group"

    records = dict(cohort.records_by_file)
    first = records[filename][0]
    records[filename] = (
        replace(first, item=replace(first.item, id="gold-missing-replacement-001")),
        *records[filename][1:],
    )
    with pytest.raises(ContractError) as caught:
        _compile(replace(cohort, records_by_file=records), register)
    assert caught.value.code in {"missing_gold_id", "unexpected_gold_id"}


def test_compile_fails_closed_on_status_evidence_and_source() -> None:
    cohort, register = _inputs()
    filename = next(iter(GOLD_COHORT_GROUPS))
    original_group = cohort.records_by_file[filename]
    first = original_group[0]

    for changed, expected_code in (
        (replace(first, status=EditorialStatus.READY), "invalid_gold_status"),
        (
            replace(
                first,
                review_evidence=replace(first.review_evidence, safety_decision="approved"),
            ),
            "gold_human_evidence_present",
        ),
        (
            replace(first, item=replace(first.item, source=replace(first.item.source, citation=""))),
            "invalid_gold_source",
        ),
    ):
        records = dict(cohort.records_by_file)
        records[filename] = (changed, *original_group[1:])
        with pytest.raises(ContractError) as caught:
            _compile(replace(cohort, records_by_file=records), register)
        assert caught.value.code == expected_code


def test_cli_rejects_output_outside_build_content_review(tmp_path: Path) -> None:
    output = tmp_path / "gold-cohort-01.v4.json"
    assert main([
        "compile-gold-review",
        str(SOURCE_DIR),
        "--register",
        str(REGISTER),
        "--output",
        str(output),
        "--content-version",
        "2026.10.07.9001",
        "--pack-id",
        "danfang-gold-cohort-01",
        "--generated-at",
        "2026-10-07T12:00:00+08:00",
    ]) == 2
    assert not output.exists()


def test_cli_writes_only_inside_guarded_review_directory() -> None:
    output = ROOT / "build" / "content-review" / "pytest-gold-cohort-01.v4.json"
    output.unlink(missing_ok=True)
    try:
        assert main([
            "compile-gold-review",
            str(SOURCE_DIR),
            "--register",
            str(REGISTER),
            "--output",
            str(output),
            "--content-version",
            "2026.10.07.9001",
            "--pack-id",
            "danfang-gold-cohort-01",
            "--generated-at",
            "2026-10-07T12:00:00+08:00",
        ]) == 0
        assert decode_pack(output.read_bytes()).schema_version == 4
    finally:
        output.unlink(missing_ok=True)
