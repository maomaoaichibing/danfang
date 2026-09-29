from __future__ import annotations

from dataclasses import replace
from pathlib import Path

import pytest

from calm_content.contract import ContractError, RuntimeMediaItem, decode_pack
from calm_content.media_validation import MediaProbeResult, validate_media_assets


REPO_ROOT = Path(__file__).resolve().parents[2]
PACK = decode_pack((REPO_ROOT / "contracts" / "fixtures" / "pack.v3.json").read_bytes())


class FakeProbe:
    def __init__(self, overrides: dict[str, MediaProbeResult] | None = None) -> None:
        self.overrides = overrides or {}

    def probe(self, asset):
        return self.overrides.get(
            asset.media_url,
            MediaProbeResult(
                status=200,
                content_type=asset.mime_type,
                content_length=asset.byte_size,
                accept_ranges=True,
                sha256=asset.sha256,
            ),
        )


def media_item(kind: str) -> RuntimeMediaItem:
    return next(item for item in PACK.items if isinstance(item, RuntimeMediaItem) and item.format.value == kind)


def test_media_probe_accepts_matching_remote_metadata() -> None:
    validate_media_assets(PACK, FakeProbe())


@pytest.mark.parametrize(
    ("result_change", "expected_code"),
    [
        ({"content_type": "application/octet-stream"}, "media_probe_mime_mismatch"),
        ({"content_length": 1}, "media_probe_size_mismatch"),
        ({"accept_ranges": False}, "media_probe_range_unsupported"),
        ({"sha256": "0" * 64}, "media_probe_sha256_mismatch"),
        ({"status": 404}, "media_probe_unavailable"),
    ],
)
def test_media_probe_rejects_mismatch(result_change: dict, expected_code: str) -> None:
    item = media_item("video")
    matching = MediaProbeResult(
        status=200,
        content_type=item.media.mime_type,
        content_length=item.media.byte_size,
        accept_ranges=True,
        sha256=item.media.sha256,
    )
    probe = FakeProbe({item.media.media_url: replace(matching, **result_change)})

    with pytest.raises(ContractError) as caught:
        validate_media_assets(PACK, probe)

    assert caught.value.code == expected_code


def test_disabled_media_is_still_probed_before_publication() -> None:
    item = media_item("video")
    changed = tuple(replace(value, enabled=False) if value is item else value for value in PACK.items)
    pack = replace(PACK, items=changed)
    unavailable = MediaProbeResult(404, "video/mp4", item.media.byte_size, True, item.media.sha256)

    with pytest.raises(ContractError) as caught:
        validate_media_assets(pack, FakeProbe({item.media.media_url: unavailable}))

    assert caught.value.code == "media_probe_unavailable"
