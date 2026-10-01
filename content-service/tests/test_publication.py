from __future__ import annotations

from copy import deepcopy
from datetime import datetime, timezone
import json
import os
from pathlib import Path

import pytest

from calm_content.publication import PublicationError, publish_pack, sha256_bytes
from calm_content.media_validation import MediaProbeResult


REPO_ROOT = Path(__file__).resolve().parents[2]
VALID_PACK = REPO_ROOT / "contracts" / "fixtures" / "pack.v1.json"
VALID_V2_PACK = REPO_ROOT / "contracts" / "bundled" / "initial-pack.v2.json"
VALID_V3_PACK = REPO_ROOT / "contracts" / "fixtures" / "pack.v3.json"
NOW = datetime(2026, 9, 27, 4, 0, tzinfo=timezone.utc)


def write_candidate(directory: Path, payload: dict | None = None) -> Path:
    candidate = directory / "candidate.json"
    if payload is None:
        candidate.write_bytes(VALID_PACK.read_bytes())
    else:
        candidate.write_text(json.dumps(payload, ensure_ascii=False), encoding="utf-8")
    return candidate


def fixture_payload() -> dict:
    return json.loads(VALID_PACK.read_bytes())


def publishable_v3_payload() -> dict:
    payload = json.loads(VALID_V3_PACK.read_bytes())
    template = next(item for item in payload["items"] if item["format"] == "text")
    for sequence in range(2, 6):
        clone = deepcopy(template)
        clone["id"] = f"text-v3-{sequence:03d}"
        payload["items"].append(clone)
    return payload


def test_publish_writes_version_named_pack_then_manifest(tmp_path: Path) -> None:
    candidate = write_candidate(tmp_path)
    releases = tmp_path / "public" / "v1" / "packs"
    public = tmp_path / "public" / "v1"

    manifest = publish_pack(
        candidate,
        releases,
        public,
        base_url="https://content.example.invalid",
        min_app_version=1,
        now=NOW,
    )

    published_pack = releases / "2026.09.27.1.json"
    published_manifest = public / "manifest.json"
    manifest_payload = json.loads(published_manifest.read_bytes())
    assert published_pack.read_bytes() == VALID_PACK.read_bytes()
    assert manifest.content_version == "2026.09.27.1"
    assert manifest.sha256 == sha256_bytes(VALID_PACK.read_bytes())
    assert manifest_payload["packUrl"] == (
        "https://content.example.invalid/v1/packs/2026.09.27.1.json"
    )
    assert manifest_payload["sha256"] == manifest.sha256


def test_publish_v2_uses_minimum_app_version_two(tmp_path: Path) -> None:
    releases = tmp_path / "public" / "v1" / "packs"
    public = tmp_path / "public" / "v1"

    manifest = publish_pack(
        VALID_V2_PACK,
        releases,
        public,
        base_url="https://content.example.invalid",
        min_app_version=2,
        now=datetime(2026, 9, 28, 8, 0, tzinfo=timezone.utc),
    )

    assert manifest.min_app_version == 2
    assert manifest.content_version == "2026.09.28.2"
    assert (releases / "2026.09.28.2.json").read_bytes() == VALID_V2_PACK.read_bytes()
    assert json.loads((public / "manifest.json").read_bytes())["minAppVersion"] == 2


def test_publish_writes_pack_before_manifest(tmp_path: Path) -> None:
    releases = tmp_path / "public" / "v1" / "packs"
    public = tmp_path / "public" / "v1"
    destinations: list[Path] = []

    def record_replace(source: Path, destination: Path) -> None:
        destinations.append(destination)
        os.replace(source, destination)

    publish_pack(
        write_candidate(tmp_path),
        releases,
        public,
        base_url="https://content.example.invalid",
        min_app_version=1,
        now=NOW,
        replace_file=record_replace,
    )

    assert destinations == [
        releases / "2026.09.27.1.json",
        public / "manifest.json",
    ]


def test_invalid_candidate_changes_nothing(tmp_path: Path) -> None:
    releases = tmp_path / "public" / "v1" / "packs"
    public = tmp_path / "public" / "v1"
    public.mkdir(parents=True)
    old_manifest = b'{"contentVersion":"2026.09.26.1"}'
    (public / "manifest.json").write_bytes(old_manifest)
    candidate = tmp_path / "candidate.json"
    candidate.write_bytes(b"not json")

    with pytest.raises(PublicationError) as caught:
        publish_pack(
            candidate,
            releases,
            public,
            base_url="https://content.example.invalid",
            min_app_version=1,
            now=NOW,
        )

    assert caught.value.code == "invalid_candidate"
    assert (public / "manifest.json").read_bytes() == old_manifest
    assert not releases.exists()


def test_existing_version_is_immutable(tmp_path: Path) -> None:
    releases = tmp_path / "public" / "v1" / "packs"
    public = tmp_path / "public" / "v1"
    publish_pack(
        write_candidate(tmp_path),
        releases,
        public,
        base_url="https://content.example.invalid",
        min_app_version=1,
        now=NOW,
    )
    changed_payload = fixture_payload()
    changed_payload["items"][0]["payload"]["supportText"] = "这是一份不同的内容"
    changed_candidate = write_candidate(tmp_path, changed_payload)

    with pytest.raises(PublicationError) as caught:
        publish_pack(
            changed_candidate,
            releases,
            public,
            base_url="https://content.example.invalid",
            min_app_version=1,
            now=NOW,
        )

    assert caught.value.code == "version_immutable"
    assert (releases / "2026.09.27.1.json").read_bytes() == VALID_PACK.read_bytes()


def test_failure_before_manifest_swap_preserves_previous_manifest(tmp_path: Path) -> None:
    releases = tmp_path / "public" / "v1" / "packs"
    public = tmp_path / "public" / "v1"
    publish_pack(
        write_candidate(tmp_path),
        releases,
        public,
        base_url="https://content.example.invalid",
        min_app_version=1,
        now=NOW,
    )
    previous_manifest = (public / "manifest.json").read_bytes()
    next_payload = fixture_payload()
    next_payload["contentVersion"] = "2026.09.27.2"
    next_candidate = write_candidate(tmp_path, next_payload)

    def fail_manifest_swap(source: Path, destination: Path) -> None:
        if destination.name == "manifest.json":
            raise OSError("simulated manifest swap failure")
        os.replace(source, destination)

    with pytest.raises(PublicationError) as caught:
        publish_pack(
            next_candidate,
            releases,
            public,
            base_url="https://content.example.invalid",
            min_app_version=1,
            now=NOW,
            replace_file=fail_manifest_swap,
        )

    assert caught.value.code == "manifest_swap_failed"
    assert (public / "manifest.json").read_bytes() == previous_manifest
    assert (releases / "2026.09.27.2.json").exists()


def test_pack_swap_failure_preserves_previous_manifest(tmp_path: Path) -> None:
    releases = tmp_path / "public" / "v1" / "packs"
    public = tmp_path / "public" / "v1"
    publish_pack(
        write_candidate(tmp_path),
        releases,
        public,
        base_url="https://content.example.invalid",
        min_app_version=1,
        now=NOW,
    )
    previous_manifest = (public / "manifest.json").read_bytes()
    next_payload = fixture_payload()
    next_payload["contentVersion"] = "2026.09.27.2"
    next_candidate = write_candidate(tmp_path, next_payload)

    def fail_pack_swap(source: Path, destination: Path) -> None:
        if destination.parent == releases:
            raise OSError("simulated pack swap failure")
        os.replace(source, destination)

    with pytest.raises(PublicationError) as caught:
        publish_pack(
            next_candidate,
            releases,
            public,
            base_url="https://content.example.invalid",
            min_app_version=1,
            now=NOW,
            replace_file=fail_pack_swap,
        )

    assert caught.value.code == "pack_swap_failed"
    assert (public / "manifest.json").read_bytes() == previous_manifest
    assert not (releases / "2026.09.27.2.json").exists()


def test_v3_media_probe_failure_preserves_previous_manifest(tmp_path: Path) -> None:
    releases = tmp_path / "public" / "v1" / "packs"
    public = tmp_path / "public" / "v1"
    public.mkdir(parents=True)
    previous = b'{"contentVersion":"2026.09.28.9"}'
    (public / "manifest.json").write_bytes(previous)

    class UnavailableProbe:
        def probe(self, asset):
            return MediaProbeResult(404, asset.mime_type, asset.byte_size, True, asset.sha256)

    candidate = write_candidate(tmp_path, publishable_v3_payload())

    with pytest.raises(PublicationError) as caught:
        publish_pack(
            candidate,
            releases,
            public,
            base_url="https://content.example.invalid",
            min_app_version=3,
            now=datetime(2026, 9, 29, 4, 0, tzinfo=timezone.utc),
            media_probe=UnavailableProbe(),
        )

    assert caught.value.code == "invalid_candidate"
    assert (public / "manifest.json").read_bytes() == previous
    assert not releases.exists()


def test_v3_supply_gate_preserves_previous_manifest_and_releases(tmp_path: Path) -> None:
    releases = tmp_path / "public" / "v1" / "packs"
    public = tmp_path / "public" / "v1"
    releases.mkdir(parents=True)
    public.mkdir(parents=True, exist_ok=True)
    previous_manifest = b'{"contentVersion":"2026.09.28.9"}'
    previous_release = b'{"previous":true}'
    (public / "manifest.json").write_bytes(previous_manifest)
    (releases / "2026.09.28.9.json").write_bytes(previous_release)
    before_release_names = sorted(path.name for path in releases.iterdir())

    with pytest.raises(PublicationError) as caught:
        publish_pack(
            VALID_V3_PACK,
            releases,
            public,
            base_url="https://content.example.invalid",
            min_app_version=3,
            now=datetime(2026, 9, 29, 4, 0, tzinfo=timezone.utc),
        )

    assert caught.value.code == "invalid_candidate"
    assert "insufficient_publishable_items" in caught.value.message
    assert (public / "manifest.json").read_bytes() == previous_manifest
    assert sorted(path.name for path in releases.iterdir()) == before_release_names
    assert (releases / "2026.09.28.9.json").read_bytes() == previous_release


def test_test_only_candidate_can_never_replace_the_manifest(tmp_path: Path) -> None:
    releases = tmp_path / "public" / "v1" / "packs"
    public = tmp_path / "public" / "v1"
    public.mkdir(parents=True)
    previous_manifest = b'{"contentVersion":"2026.09.28.9"}'
    (public / "manifest.json").write_bytes(previous_manifest)
    payload = publishable_v3_payload()
    payload["candidateStatus"] = "test_only"
    candidate = write_candidate(tmp_path, payload)

    with pytest.raises(PublicationError) as caught:
        publish_pack(
            candidate,
            releases,
            public,
            base_url="https://content.example.invalid",
            min_app_version=3,
            now=datetime(2026, 9, 29, 4, 0, tzinfo=timezone.utc),
        )

    assert caught.value.code == "invalid_candidate"
    assert "test_only_candidate" in caught.value.message
    assert (public / "manifest.json").read_bytes() == previous_manifest
    assert not releases.exists()
