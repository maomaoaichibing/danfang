from __future__ import annotations

from dataclasses import replace
import json
from pathlib import Path

import pytest

from calm_content.cli import main
from calm_content.compiler import compile_ready, load_editorial_files, render_review_packet
from calm_content.contract import ContentMethod, ContractError, decode_pack
from calm_content.editorial import EditorialStatus


FIXTURE = Path(__file__).parents[2] / "contracts" / "fixtures" / "editorial.v2.json"
WEIGHTS = {
    ContentMethod.BREATHING: 0.5,
    ContentMethod.SENSORY_GROUNDING: 0.0,
    ContentMethod.BODY_RELEASE: 0.0,
    ContentMethod.EMOTION_LABELING: 0.0,
    ContentMethod.COGNITIVE_CALIBRATION: 0.5,
    ContentMethod.SELF_COMPASSION: 0.0,
    ContentMethod.MICRO_ACTION_CONNECTION: 0.0,
    ContentMethod.EASTERN_THOUGHT: 0.0,
}


def test_only_ready_records_are_compilable() -> None:
    records = load_editorial_files([FIXTURE])
    mixed = [records[0], replace(records[1], status=EditorialStatus.DRAFT)]
    with pytest.raises(ContractError, match="non_ready_record"):
        compile_ready(mixed, "2026.09.28.2", WEIGHTS)


def test_identical_input_compiles_to_identical_sorted_runtime_bytes() -> None:
    records = list(reversed(load_editorial_files([FIXTURE])))

    assert [record.cognitive_load for record in records] == [None, None]

    first = compile_ready(records, "2026.09.28.2", WEIGHTS)
    second = compile_ready(records, "2026.09.28.2", WEIGHTS)

    assert first == second
    assert first.endswith(b"\n")
    decoded = decode_pack(first)
    assert [item.id for item in decoded.items] == ["breath-001", "reflect-001"]
    root = json.loads(first)
    assert "reviewEvidence" not in first.decode()
    assert "methodRationale" not in first.decode()
    assert "riskNotes" not in first.decode()
    assert root["schemaVersion"] == 2


def test_review_packet_reports_status_and_findings_without_rewriting() -> None:
    records = load_editorial_files([FIXTURE])
    packet = render_review_packet(records).decode("utf-8")

    assert packet.startswith("# 蛋房内容审核包\n")
    assert "## breath-001 · ready" in packet
    assert "- 自动检查：通过" in packet
    assert "- 人工审核：content_editor+safety_reviewer · 编辑 approved · 安全 approved" in packet
    assert records[0].item.main_text in packet


def test_cli_compile_and_review_packet_write_outputs(tmp_path: Path) -> None:
    source_dir = tmp_path / "source"
    source_dir.mkdir()
    (source_dir / "editorial.json").write_bytes(FIXTURE.read_bytes())
    compiled = tmp_path / "out" / "pack.json"
    review = tmp_path / "out" / "review.md"

    assert main(
        [
            "compile",
            str(source_dir),
            "--output",
            str(compiled),
            "--content-version",
            "2026.09.28.2",
        ]
    ) == 0
    assert main(["review-packet", str(source_dir), "--output", str(review)]) == 0

    assert decode_pack(compiled.read_bytes()).content_version == "2026.09.28.2"
    assert "## reflect-001 · ready" in review.read_text(encoding="utf-8")


def test_cli_ignores_known_editorial_metadata(tmp_path: Path) -> None:
    source_dir = tmp_path / "source"
    source_dir.mkdir()
    (source_dir / "01-editorial.json").write_bytes(FIXTURE.read_bytes())
    (source_dir / "review-register.json").write_text(
        '{"schemaVersion": 1, "items": []}\n',
        encoding="utf-8",
    )
    (source_dir / "source-attribution.json").write_text(
        '{"schemaVersion": 1, "entries": []}\n',
        encoding="utf-8",
    )
    review = tmp_path / "review.md"

    assert main(["review-packet", str(source_dir), "--output", str(review)]) == 0
    assert review.read_text(encoding="utf-8").count("\n## ") == 2


def test_cli_validate_uses_schema_compatible_app_version(tmp_path: Path) -> None:
    pack_path = tmp_path / "pack.v2.json"
    records = load_editorial_files([FIXTURE])
    pack_path.write_bytes(compile_ready(records, "2026.09.28.3", WEIGHTS))

    assert main(["validate", str(pack_path)]) == 0
