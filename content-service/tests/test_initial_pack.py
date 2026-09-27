from __future__ import annotations

from collections import Counter
from datetime import datetime, timezone
import os
from pathlib import Path
import subprocess
import sys

from calm_content.contract import ReflectionItem, decode_pack
from calm_content.validation import validate_pack


REPO_ROOT = Path(__file__).resolve().parents[2]
INITIAL_PACK = REPO_ROOT / "contracts" / "bundled" / "initial-pack.v1.json"
NOW = datetime(2026, 9, 27, 4, 0, tzinfo=timezone.utc)


def test_initial_pack_has_reviewed_launch_shape() -> None:
    raw = INITIAL_PACK.read_bytes()
    pack = decode_pack(raw)

    validate_pack(pack, expected_version=pack.content_version, app_version=1, now=NOW)

    enabled_counts = Counter(item.type for item in pack.items if item.enabled)
    assert pack.schema_version == 1
    assert pack.type_weights.breathing == 0.5
    assert pack.type_weights.reflection == 0.5
    assert enabled_counts == {"breathing": 4, "reflection": 20}
    assert len({item.id for item in pack.items}) == 24
    assert any(
        isinstance(item, ReflectionItem)
        and item.source is not None
        and all(
            (
                item.source.title.strip(),
                item.source.original_text.strip(),
                item.source.citation.strip(),
                item.source.rights.strip(),
            )
        )
        for item in pack.items
    )
    for forbidden in (b"TBD", b"TODO", "示例".encode(), "待补".encode()):
        assert forbidden not in raw


def test_cli_validate_reports_launch_counts() -> None:
    environment = os.environ.copy()
    environment["PYTHONPATH"] = str(REPO_ROOT / "content-service" / "src")

    result = subprocess.run(
        [
            sys.executable,
            "-m",
            "calm_content.cli",
            "validate",
            str(INITIAL_PACK),
        ],
        cwd=REPO_ROOT,
        env=environment,
        capture_output=True,
        text=True,
        check=False,
    )

    assert result.returncode == 0
    assert result.stdout.strip().startswith("valid contentVersion=")
    assert result.stdout.strip().endswith("breathing=4 reflection=20")
    assert result.stderr == ""
