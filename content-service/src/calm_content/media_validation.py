from __future__ import annotations

from dataclasses import dataclass
import hashlib
from typing import Protocol
from urllib.error import HTTPError, URLError
from urllib.request import Request, urlopen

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


class HttpMediaProbe:
    def __init__(self, timeout: float = 10.0) -> None:
        self.timeout = timeout

    def probe(self, asset: MediaAsset) -> MediaProbeResult:
        request = Request(asset.media_url, headers={"User-Agent": "danfang-content-probe/1"})
        try:
            with urlopen(request, timeout=self.timeout) as response:
                hasher = hashlib.sha256()
                total = 0
                while True:
                    chunk = response.read(64 * 1024)
                    if not chunk:
                        break
                    total += len(chunk)
                    hasher.update(chunk)
                return MediaProbeResult(
                    status=response.status,
                    content_type=response.headers.get("Content-Type", ""),
                    content_length=total,
                    accept_ranges=response.headers.get("Accept-Ranges", "").lower() == "bytes",
                    sha256=hasher.hexdigest(),
                )
        except HTTPError as error:
            return MediaProbeResult(error.code, "", 0, False, None)
        except (URLError, OSError):
            return MediaProbeResult(0, "", 0, False, None)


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
