from __future__ import annotations

from dataclasses import dataclass
from typing import Protocol

from .contract import ContentPack, ContractError, MediaAsset, RuntimeMediaItem


@dataclass(frozen=True)
class MediaProbeResult:
    status: int
    content_type: str
    content_length: int
    accept_ranges: bool
    sha256: str | None


class MediaProbe(Protocol):
    def probe(self, asset: MediaAsset) -> MediaProbeResult: ...


def validate_media_assets(pack: ContentPack, probe: MediaProbe) -> None:
    for index, item in enumerate(pack.items):
        if not isinstance(item, RuntimeMediaItem):
            continue
        result = probe.probe(item.media)
        path = f"$pack.items[{index}].content.media"
        if result.status not in {200, 206}:
            raise ContractError("media_probe_unavailable", f"{path}.mediaUrl", str(result.status))
        if result.content_type.split(";", 1)[0].strip().lower() != item.media.mime_type:
            raise ContractError(
                "media_probe_mime_mismatch",
                f"{path}.mimeType",
                result.content_type,
            )
        if result.content_length != item.media.byte_size:
            raise ContractError(
                "media_probe_size_mismatch",
                f"{path}.byteSize",
                str(result.content_length),
            )
        if not result.accept_ranges:
            raise ContractError(
                "media_probe_range_unsupported",
                f"{path}.mediaUrl",
                "Accept-Ranges: bytes is required",
            )
        if result.sha256 != item.media.sha256:
            raise ContractError(
                "media_probe_sha256_mismatch",
                f"{path}.sha256",
                result.sha256 or "missing",
            )
