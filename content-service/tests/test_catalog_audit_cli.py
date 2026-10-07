from __future__ import annotations

import hashlib
import json
from pathlib import Path

import pytest

from calm_content.cli import build_parser, main


REPO_ROOT = Path(__file__).resolve().parents[2]
PACK_V3 = REPO_ROOT / "contracts" / "fixtures" / "pack.v3.json"


def _clean_pack_bytes() -> bytes:
    root = json.loads(PACK_V3.read_text(encoding="utf-8"))
    for item in root["items"]:
        if item["format"] in {"audio", "video"}:
            item["content"]["source"] = None
    return (json.dumps(root, ensure_ascii=False, indent=2) + "\n").encode("utf-8")


def test_catalog_audit_parser_requires_both_output_paths(tmp_path: Path) -> None:
    pack = tmp_path / "pack.json"
    pack.write_bytes(_clean_pack_bytes())

    with pytest.raises(SystemExit) as caught:
        build_parser().parse_args(["catalog-audit", str(pack)])

    assert caught.value.code == 2


def test_catalog_audit_writes_both_outputs_and_defaults_to_blocker_policy(
    tmp_path: Path,
    capsys: pytest.CaptureFixture[str],
) -> None:
    pack = tmp_path / "pack.json"
    pack.write_bytes(_clean_pack_bytes())
    json_output = tmp_path / "nested" / "audit.json"
    markdown_output = tmp_path / "other" / "audit.md"

    result = main(
        [
            "catalog-audit",
            str(pack),
            "--json-output",
            str(json_output),
            "--markdown-output",
            str(markdown_output),
        ]
    )

    assert result == 0
    assert json_output.is_file()
    assert markdown_output.is_file()
    report = json.loads(json_output.read_text(encoding="utf-8"))
    assert report["inputSha256"] == hashlib.sha256(pack.read_bytes()).hexdigest()
    assert "catalog-audit contentVersion=2026.09.29.1" in capsys.readouterr().out


def test_catalog_audit_writes_reports_before_blocker_exit_and_never_can_override(
    tmp_path: Path,
) -> None:
    pack = tmp_path / "pack.json"
    pack.write_bytes(PACK_V3.read_bytes())
    first_json = tmp_path / "first.json"
    first_markdown = tmp_path / "first.md"

    assert main(
        [
            "catalog-audit",
            str(pack),
            "--json-output",
            str(first_json),
            "--markdown-output",
            str(first_markdown),
        ]
    ) == 2
    assert first_json.is_file()
    assert first_markdown.is_file()
    assert json.loads(first_json.read_text(encoding="utf-8"))["findingCounts"][
        "blocker"
    ] > 0

    second_json = tmp_path / "second.json"
    second_markdown = tmp_path / "second.md"
    assert main(
        [
            "catalog-audit",
            str(pack),
            "--json-output",
            str(second_json),
            "--markdown-output",
            str(second_markdown),
            "--fail-on",
            "never",
        ]
    ) == 0
    assert second_json.read_bytes() == first_json.read_bytes()
    assert second_markdown.read_bytes() == first_markdown.read_bytes()


@pytest.mark.parametrize("use_blocking_pack", [False, True])
def test_catalog_audit_never_modifies_input(
    tmp_path: Path,
    use_blocking_pack: bool,
) -> None:
    pack = tmp_path / "pack.json"
    pack.write_bytes(PACK_V3.read_bytes() if use_blocking_pack else _clean_pack_bytes())
    before_bytes = pack.read_bytes()
    before_hash = hashlib.sha256(before_bytes).hexdigest()
    before_mtime = pack.stat().st_mtime_ns

    result = main(
        [
            "catalog-audit",
            str(pack),
            "--json-output",
            str(tmp_path / "audit.json"),
            "--markdown-output",
            str(tmp_path / "audit.md"),
        ]
    )

    assert result == (2 if use_blocking_pack else 0)
    assert pack.read_bytes() == before_bytes
    assert hashlib.sha256(pack.read_bytes()).hexdigest() == before_hash
    assert pack.stat().st_mtime_ns == before_mtime


def test_malformed_pack_returns_two_without_replacing_existing_outputs(
    tmp_path: Path,
    capsys: pytest.CaptureFixture[str],
) -> None:
    pack = tmp_path / "bad.json"
    pack.write_text("{not json", encoding="utf-8")
    json_output = tmp_path / "audit.json"
    markdown_output = tmp_path / "audit.md"
    json_output.write_bytes(b"existing-json\n")
    markdown_output.write_bytes(b"existing-markdown\n")

    result = main(
        [
            "catalog-audit",
            str(pack),
            "--json-output",
            str(json_output),
            "--markdown-output",
            str(markdown_output),
        ]
    )

    captured = capsys.readouterr()
    assert result == 2
    assert "error invalid_json:" in captured.err
    assert json_output.read_bytes() == b"existing-json\n"
    assert markdown_output.read_bytes() == b"existing-markdown\n"


def test_catalog_audit_rejects_the_same_path_for_both_outputs(tmp_path: Path) -> None:
    pack = tmp_path / "pack.json"
    pack.write_bytes(_clean_pack_bytes())
    output = tmp_path / "audit.out"

    result = main(
        [
            "catalog-audit",
            str(pack),
            "--json-output",
            str(output),
            "--markdown-output",
            str(output),
        ]
    )

    assert result == 2
    assert not output.exists()
