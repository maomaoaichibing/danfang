from __future__ import annotations

from datetime import datetime, timezone
import json
from pathlib import Path

import pytest

from calm_content.publication import publish_pack, sha256_bytes
from calm_content.cli import main
from calm_content.release_bundle import (
    ReleaseBundleError,
    build_release_bundle,
    guarded_switch,
)
from calm_content.self_check import CheckReport


REPO_ROOT = Path(__file__).resolve().parents[2]
VALID_PACK = REPO_ROOT / "contracts" / "fixtures" / "pack.v1.json"
NOW = datetime(2026, 10, 1, 4, 0, tzinfo=timezone.utc)


def published_tree(tmp_path: Path) -> Path:
    public_root = tmp_path / "published"
    publish_pack(
        VALID_PACK,
        public_root / "v1" / "packs",
        public_root / "v1",
        base_url="https://content.example.cn",
        min_app_version=1,
        now=NOW,
    )
    return public_root


def test_bundle_contains_manifest_pack_and_secret_free_metadata(tmp_path: Path) -> None:
    public_root = published_tree(tmp_path)
    release_root = tmp_path / "releases"

    bundle = build_release_bundle(public_root, release_root, "20261001T040000Z", NOW)

    manifest_raw = (public_root / "v1" / "manifest.json").read_bytes()
    pack_raw = VALID_PACK.read_bytes()
    assert bundle.manifest_path.is_file()
    assert bundle.pack_path.is_file()
    assert bundle.manifest_path.read_bytes() == manifest_raw
    assert bundle.pack_path.read_bytes() == pack_raw
    assert bundle.metadata["manifestSha256"] == sha256_bytes(manifest_raw)
    assert bundle.metadata["packSha256"] == sha256_bytes(pack_raw)
    assert bundle.metadata["itemCount"] == 2
    assert bundle.metadata["mediaHosts"] == []
    serialized = json.dumps(bundle.metadata).lower()
    assert "secret" not in serialized
    assert str(tmp_path).lower() not in serialized


def test_existing_release_id_with_different_bytes_is_refused(tmp_path: Path) -> None:
    public_root = published_tree(tmp_path)
    release_root = tmp_path / "releases"
    bundle = build_release_bundle(public_root, release_root, "release-1", NOW)
    bundle.pack_path.write_bytes(b"tampered")

    with pytest.raises(ReleaseBundleError) as caught:
        build_release_bundle(public_root, release_root, "release-1", NOW)

    assert caught.value.code == "release_immutable_conflict"


def test_public_check_failure_restores_previous_current_symlink(tmp_path: Path) -> None:
    previous = tmp_path / "releases" / "previous"
    candidate = tmp_path / "releases" / "candidate"
    previous.mkdir(parents=True)
    candidate.mkdir()
    current = tmp_path / "current"
    current.symlink_to(previous)

    result = guarded_switch(
        candidate,
        current,
        public_checker=lambda: CheckReport(False, None, None, ("manifest_unreachable",)),
    )

    assert result.switched is False
    assert current.resolve() == previous.resolve()
    assert result.problems == ("manifest_unreachable",)


def test_successful_public_check_keeps_candidate_current(tmp_path: Path) -> None:
    previous = tmp_path / "releases" / "previous"
    candidate = tmp_path / "releases" / "candidate"
    previous.mkdir(parents=True)
    candidate.mkdir()
    current = tmp_path / "current"
    current.symlink_to(previous)

    result = guarded_switch(
        candidate,
        current,
        public_checker=lambda: CheckReport(True, "2026.09.27.1", 2, ()),
    )

    assert result.switched is True
    assert current.resolve() == candidate.resolve()
    assert result.previous == previous.resolve()


def test_prepare_release_cli_writes_named_bundle(
    tmp_path: Path,
    capsys: pytest.CaptureFixture[str],
) -> None:
    public_root = published_tree(tmp_path)
    release_root = tmp_path / "releases"

    code = main(
        [
            "prepare-release",
            "--public-root",
            str(public_root),
            "--release-root",
            str(release_root),
            "--release-id",
            "release-cli-1",
        ]
    )

    assert code == 0
    assert (release_root / "release-cli-1" / "release.json").is_file()
    assert "prepared releaseId=release-cli-1" in capsys.readouterr().out
