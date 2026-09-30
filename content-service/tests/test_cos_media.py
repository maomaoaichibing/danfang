from __future__ import annotations

import argparse
from dataclasses import replace
import hashlib
from pathlib import Path

import pytest

from calm_content.cos_media import (
    CosObjectInfo,
    MediaUploadError,
    MediaUploadSpec,
    upload_immutable_media,
)
from calm_content.media_validation import MediaProbeResult
from calm_content.cli import build_parser, main


class FakeCosClient:
    def __init__(self, existing: CosObjectInfo | None = None, *, put_result: bool = True) -> None:
        self.existing = existing
        self.put_result = put_result
        self.puts: list[dict[str, object]] = []

    def head_object(self, object_key: str) -> CosObjectInfo | None:
        return self.existing

    def put_object_if_absent(self, **values) -> bool:
        self.puts.append(values)
        return self.put_result


class FixedProbe:
    def __init__(self, result: MediaProbeResult) -> None:
        self.result = result
        self.urls: list[str] = []

    def probe(self, asset) -> MediaProbeResult:
        self.urls.append(asset.media_url)
        return self.result


def make_spec(tmp_path: Path, raw: bytes = b"reviewed video") -> tuple[MediaUploadSpec, str]:
    media = tmp_path / "Review Clip.MOV"
    media.write_bytes(raw)
    digest = hashlib.sha256(raw).hexdigest()
    return (
        MediaUploadSpec(
            path=media,
            kind="video",
            object_prefix="danfang/production",
            public_base_url="https://media.example.cn",
            mime_type="video/mp4",
        ),
        digest,
    )


def matching_probe(raw: bytes, digest: str, *, ranges: bool = True) -> FixedProbe:
    return FixedProbe(MediaProbeResult(200, "video/mp4", len(raw), ranges, digest))


def test_upload_uses_digest_key_immutable_headers_and_verified_public_url(tmp_path: Path) -> None:
    raw = b"reviewed video"
    spec, digest = make_spec(tmp_path, raw)
    client = FakeCosClient()
    probe = matching_probe(raw, digest)

    result = upload_immutable_media(spec, client, probe)

    assert result.uploaded is True
    assert result.object_key == f"danfang/production/video/{digest}.mp4"
    assert result.public_url == f"https://media.example.cn/{result.object_key}"
    assert result.sha256 == digest
    assert result.byte_size == len(raw)
    assert client.puts == [
        {
            "object_key": result.object_key,
            "path": spec.path,
            "content_type": "video/mp4",
            "cache_control": "public, max-age=31536000, immutable",
            "sha256": digest,
        }
    ]
    assert probe.urls == [result.public_url]


def test_same_digest_existing_object_is_idempotent(tmp_path: Path) -> None:
    raw = b"reviewed video"
    spec, digest = make_spec(tmp_path, raw)
    existing = CosObjectInfo(digest, "video/mp4", len(raw))
    client = FakeCosClient(existing)

    result = upload_immutable_media(spec, client, matching_probe(raw, digest))

    assert result.uploaded is False
    assert client.puts == []


def test_existing_object_with_different_digest_is_never_overwritten(tmp_path: Path) -> None:
    spec, digest = make_spec(tmp_path)
    client = FakeCosClient(CosObjectInfo("0" * 64, "video/mp4", spec.path.stat().st_size))

    with pytest.raises(MediaUploadError) as caught:
        upload_immutable_media(spec, client, matching_probe(spec.path.read_bytes(), digest))

    assert caught.value.code == "immutable_object_conflict"
    assert client.puts == []


@pytest.mark.parametrize(
    ("result", "expected_code"),
    [
        (MediaProbeResult(200, "audio/mpeg", 14, True, "placeholder"), "public_mime_mismatch"),
        (MediaProbeResult(200, "video/mp4", 13, True, "placeholder"), "public_size_mismatch"),
        (MediaProbeResult(200, "video/mp4", 14, False, "placeholder"), "public_range_unsupported"),
    ],
)
def test_public_readback_must_match_metadata_and_video_range(
    tmp_path: Path,
    result: MediaProbeResult,
    expected_code: str,
) -> None:
    spec, digest = make_spec(tmp_path)
    checked = replace(result, sha256=digest)

    with pytest.raises(MediaUploadError) as caught:
        upload_immutable_media(spec, FakeCosClient(), FixedProbe(checked))

    assert caught.value.code == expected_code


def test_client_failures_never_echo_secret_values(tmp_path: Path) -> None:
    spec, digest = make_spec(tmp_path)

    class LeakyClient(FakeCosClient):
        def head_object(self, object_key: str) -> CosObjectInfo | None:
            raise RuntimeError("SECRET-ID SECRET-KEY")

    with pytest.raises(MediaUploadError) as caught:
        upload_immutable_media(spec, LeakyClient(), matching_probe(spec.path.read_bytes(), digest))

    assert caught.value.code == "cos_head_failed"
    assert "SECRET" not in str(caught.value)


def test_upload_cli_has_no_secret_or_bucket_arguments() -> None:
    parser = build_parser()
    subparsers = next(
        action for action in parser._actions if isinstance(action, argparse._SubParsersAction)
    )
    upload_parser = subparsers.choices["upload-media"]
    options = {option for action in upload_parser._actions for option in action.option_strings}

    assert "--secret-id" not in options
    assert "--secret-key" not in options
    assert "--bucket" not in options
    assert "--region" not in options


def test_upload_cli_lists_missing_environment_names_only(
    tmp_path: Path,
    monkeypatch: pytest.MonkeyPatch,
    capsys: pytest.CaptureFixture[str],
) -> None:
    spec, _ = make_spec(tmp_path)
    names = (
        "TENCENT_SECRET_ID",
        "TENCENT_SECRET_KEY",
        "TENCENT_COS_BUCKET",
        "TENCENT_COS_REGION",
    )
    for name in names:
        monkeypatch.delenv(name, raising=False)

    code = main(
        [
            "upload-media",
            str(spec.path),
            "--kind",
            "video",
            "--prefix",
            "danfang/production",
            "--public-base-url",
            "https://media.example.cn",
            "--mime-type",
            "video/mp4",
        ]
    )

    assert code == 2
    error = capsys.readouterr().err
    assert all(name in error for name in names)
