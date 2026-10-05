from __future__ import annotations

from dataclasses import replace
from datetime import datetime, timezone
import json
from pathlib import Path

import pytest

from calm_content import compiler
from calm_content.cli import main
from calm_content.compiler import load_editorial_files, render_review_packet
from calm_content.contract import ContentFormat, ContractError, decode_pack
from calm_content.editorial import EditorialRecord, EditorialStatus, ReviewEvidence
from calm_content.validation import validate_pack


REPO_ROOT = Path(__file__).resolve().parents[2]
FIXTURES = REPO_ROOT / "contracts" / "fixtures"
EDITORIAL_V2 = FIXTURES / "editorial.v2.json"
GENERATED_AT = datetime(2026, 10, 5, 9, 0, tzinfo=timezone.utc)


def review_record(item, *, status=None, cognitive_load="low") -> EditorialRecord:
    return EditorialRecord(
        item=item,
        status=status or EditorialStatus.EDITORIAL_REVIEW,
        author="蛋房内容组",
        method_rationale="改变与念头的关系，而不是要求立即平静。",
        risk_notes=("随机出现时不取消现实风险与责任",),
        review_evidence=ReviewEvidence(
            "approved",
            "approved",
            "content_editor+safety_reviewer",
            GENERATED_AT,
            None,
        ),
        cognitive_load=cognitive_load,
    )


def sample_records() -> list[EditorialRecord]:
    text = load_editorial_files([EDITORIAL_V2])[1].item
    experience = decode_pack((FIXTURES / "pack.v4.json").read_bytes()).items[0]
    return [review_record(text, cognitive_load="medium"), review_record(experience)]


def test_review_v4_is_deterministic_sorted_runtime_only_and_structurally_valid() -> None:
    records = list(reversed(sample_records()))

    first = compiler.compile_review_v4(
        records,
        "2026.10.05.2",
        "danfang-v4-review",
        GENERATED_AT,
    )
    second = compiler.compile_review_v4(
        records,
        "2026.10.05.2",
        "danfang-v4-review",
        GENERATED_AT,
    )

    assert first == second
    root = json.loads(first)
    assert root["schemaVersion"] == 4
    assert root["dailyPool"] == {
        "minItems": 3,
        "maxItems": 7,
        "formatWeights": {
            "breathing": 0,
            "text": 50,
            "video": 0,
            "audio": 0,
            "experience": 50,
        },
        "maxPerFormat": {"breathing": 1, "experience": 1},
        "avoidSingleFormat": True,
        "policyVersion": 3,
    }
    assert [item["id"] for item in root["items"]] == sorted(item["id"] for item in root["items"])
    rendered = first.decode()
    for editorial_key in ("status", "author", "methodRationale", "riskNotes", "reviewEvidence", "cognitiveLoad"):
        assert editorial_key not in rendered
    pack = decode_pack(first)
    validate_pack(pack, pack.content_version, app_version=4, now=GENERATED_AT)
    assert {item.format for item in pack.items} == {ContentFormat.TEXT, ContentFormat.EXPERIENCE}


@pytest.mark.parametrize(
    "status_text",
    [
        "editorial_review",
        "safety_review",
        "source_review",
        "ready",
    ],
)
def test_review_v4_accepts_only_active_review_statuses(status_text: str) -> None:
    status = EditorialStatus(status_text)
    record = replace(sample_records()[0], status=status)

    payload = compiler.compile_review_v4(
        [record],
        "2026.10.05.2",
        "status-review",
        GENERATED_AT,
    )

    assert decode_pack(payload).items[0].id == record.item.id


@pytest.mark.parametrize("status", [EditorialStatus.DRAFT, EditorialStatus.PUBLISHED])
def test_review_v4_rejects_draft_and_published(status: EditorialStatus) -> None:
    record = replace(sample_records()[0], status=status)

    with pytest.raises(ContractError) as caught:
        compiler.compile_review_v4(
            [record],
            "2026.10.05.2",
            "status-review",
            GENERATED_AT,
        )

    assert caught.value.code == "invalid_review_status"


@pytest.mark.parametrize("cognitive_load", [None, "", "high"])
def test_review_v4_requires_explicit_low_or_medium_cognitive_load(cognitive_load) -> None:
    record = replace(sample_records()[0], cognitive_load=cognitive_load)

    with pytest.raises(ContractError) as caught:
        compiler.compile_review_v4(
            [record],
            "2026.10.05.2",
            "load-review",
            GENERATED_AT,
        )

    assert caught.value.code == "invalid_cognitive_load"


def test_review_packet_describes_experience_kind_and_cognitive_load() -> None:
    packet = render_review_packet(sample_records()).decode()

    assert "- 认知负荷：low" in packet
    assert "- 体验类型：progressive_text" in packet
    assert "- 体验内容：0秒 先看见念头出现。 / 18秒 再看见它自行变化。" in packet


def test_cli_compile_review_v4_writes_candidate_without_publication(tmp_path: Path) -> None:
    source = tmp_path / "source"
    source.mkdir()
    v4_item = json.loads((FIXTURES / "pack.v4.json").read_text())["items"][0]
    (source / "candidate.json").write_text(
        json.dumps(
            {
                "status": "source_review",
                "author": "蛋房内容组",
                "methodRationale": "观察经验如何变化。",
                "riskNotes": ["不取消现实风险与责任"],
                "cognitiveLoad": "low",
                "reviewEvidence": {},
                "runtime": v4_item,
            },
            ensure_ascii=False,
        ),
        encoding="utf-8",
    )
    output = tmp_path / "review" / "pack.v4.json"

    assert main(
        [
            "compile-review-v4",
            str(source),
            "--output",
            str(output),
            "--content-version",
            "2026.10.05.2",
            "--pack-id",
            "cli-review",
            "--generated-at",
            "2026-10-05T09:00:00Z",
        ]
    ) == 0
    assert decode_pack(output.read_bytes()).schema_version == 4
    assert not (tmp_path / "public").exists()
