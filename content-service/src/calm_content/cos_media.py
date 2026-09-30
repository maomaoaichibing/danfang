from __future__ import annotations

from dataclasses import dataclass
import hashlib
from pathlib import Path
import re
from typing import Protocol
from urllib.parse import urlparse

from .contract import MediaAsset
from .media_validation import MediaProbe


IMMUTABLE_CACHE_CONTROL = "public, max-age=31536000, immutable"
EXTENSION_BY_MIME = {
    "video/mp4": ".mp4",
    "audio/mp4": ".m4a",
    "audio/mpeg": ".mp3",
    "image/webp": ".webp",
    "text/vtt": ".vtt",
}
KIND_PATTERN = re.compile(r"^[a-z][a-z0-9_-]*$")


@dataclass(frozen=True)
class MediaUploadSpec:
    path: Path
    kind: str
    object_prefix: str
    public_base_url: str
    mime_type: str


@dataclass(frozen=True)
class MediaUploadResult:
    object_key: str
    public_url: str
    mime_type: str
    byte_size: int
    sha256: str
    uploaded: bool


@dataclass(frozen=True)
class CosObjectInfo:
    sha256: str | None
    content_type: str
    content_length: int


class MediaUploadError(RuntimeError):
    def __init__(self, code: str, message: str) -> None:
        self.code = code
        self.message = message
        super().__init__(f"{code}: {message}")


class CosClient(Protocol):
    def head_object(self, object_key: str) -> CosObjectInfo | None: ...

    def put_object_if_absent(
        self,
        *,
        object_key: str,
        path: Path,
        content_type: str,
        cache_control: str,
        sha256: str,
    ) -> bool: ...


def upload_immutable_media(
    spec: MediaUploadSpec,
    client: CosClient,
    probe: MediaProbe,
) -> MediaUploadResult:
    normalized = _normalize_spec(spec)
    try:
        digest, byte_size = _hash_file(normalized.path)
    except OSError as error:
        raise MediaUploadError("local_file_unreadable", "unable to read local media") from error
    extension = EXTENSION_BY_MIME.get(normalized.mime_type)
    if extension is None:
        raise MediaUploadError("unsupported_mime_type", "media MIME type is not supported")
    object_key = f"{normalized.object_prefix}/{normalized.kind}/{digest}{extension}"

    existing = _safe_head(client, object_key)
    uploaded = False
    if existing is not None:
        _require_matching_existing(existing, digest, normalized.mime_type, byte_size)
    else:
        try:
            uploaded = client.put_object_if_absent(
                object_key=object_key,
                path=normalized.path,
                content_type=normalized.mime_type,
                cache_control=IMMUTABLE_CACHE_CONTROL,
                sha256=digest,
            )
        except Exception as error:
            raise MediaUploadError("cos_upload_failed", "COS upload failed") from error
        if not uploaded:
            raced = _safe_head(client, object_key)
            if raced is None:
                raise MediaUploadError(
                    "immutable_object_conflict",
                    "object appeared concurrently without readable metadata",
                )
            _require_matching_existing(raced, digest, normalized.mime_type, byte_size)

    public_url = f"{normalized.public_base_url}/{object_key}"
    asset = MediaAsset(
        media_url=public_url,
        mime_type=normalized.mime_type,
        duration_seconds=1,
        byte_size=byte_size,
        sha256=digest,
        poster_url=None,
        artwork_url=None,
        width=None,
        height=None,
        subtitle_url=None,
        transcript=None,
    )
    try:
        readback = probe.probe(asset)
    except Exception as error:
        raise MediaUploadError("public_probe_failed", "public media readback failed") from error
    if readback.status not in {200, 206}:
        raise MediaUploadError("public_media_unavailable", "public media is unavailable")
    if readback.content_type.split(";", 1)[0].strip().lower() != normalized.mime_type:
        raise MediaUploadError("public_mime_mismatch", "public MIME type does not match")
    if readback.content_length != byte_size:
        raise MediaUploadError("public_size_mismatch", "public byte size does not match")
    if readback.sha256 != digest:
        raise MediaUploadError("public_sha256_mismatch", "public digest does not match")
    if normalized.kind == "video" and not readback.accept_ranges:
        raise MediaUploadError("public_range_unsupported", "video requires byte ranges")

    return MediaUploadResult(
        object_key=object_key,
        public_url=public_url,
        mime_type=normalized.mime_type,
        byte_size=byte_size,
        sha256=digest,
        uploaded=uploaded,
    )


class TencentCosClient:
    """Lazy adapter so local validation does not require the Tencent SDK."""

    def __init__(
        self,
        *,
        secret_id: str,
        secret_key: str,
        bucket: str,
        region: str,
    ) -> None:
        try:
            from qcloud_cos import CosConfig, CosS3Client
            from qcloud_cos.cos_exception import CosServiceError
        except ImportError as error:
            raise MediaUploadError("cos_sdk_missing", "install calm-content[cos]") from error
        config = CosConfig(Region=region, SecretId=secret_id, SecretKey=secret_key)
        self._client = CosS3Client(config)
        self._bucket = bucket
        self._service_error_type = CosServiceError

    def head_object(self, object_key: str) -> CosObjectInfo | None:
        try:
            response = self._client.head_object(Bucket=self._bucket, Key=object_key)
        except self._service_error_type as error:
            if error.get_status_code() == 404:
                return None
            raise
        headers = {str(key).lower(): value for key, value in response.items()}
        return CosObjectInfo(
            sha256=headers.get("x-cos-meta-sha256"),
            content_type=str(headers.get("content-type", "")).split(";", 1)[0].strip().lower(),
            content_length=int(headers.get("content-length", 0)),
        )

    def put_object_if_absent(
        self,
        *,
        object_key: str,
        path: Path,
        content_type: str,
        cache_control: str,
        sha256: str,
    ) -> bool:
        try:
            with path.open("rb") as body:
                self._client.put_object(
                    Bucket=self._bucket,
                    Key=object_key,
                    Body=body,
                    ContentType=content_type,
                    CacheControl=cache_control,
                    Metadata={"sha256": sha256},
                    IfNoneMatch="*",
                )
            return True
        except self._service_error_type as error:
            if error.get_status_code() in {409, 412}:
                return False
            raise


def _normalize_spec(spec: MediaUploadSpec) -> MediaUploadSpec:
    kind = spec.kind.strip().lower()
    if not KIND_PATTERN.fullmatch(kind):
        raise MediaUploadError("invalid_media_kind", "kind must be a safe path segment")
    prefix = spec.object_prefix.strip().strip("/")
    if not prefix or ".." in prefix.split("/") or "\\" in prefix:
        raise MediaUploadError("invalid_object_prefix", "object prefix is invalid")
    mime_type = spec.mime_type.split(";", 1)[0].strip().lower()
    base_url = spec.public_base_url.strip().rstrip("/")
    parsed = urlparse(base_url)
    if parsed.scheme != "https" or not parsed.hostname or parsed.query or parsed.fragment:
        raise MediaUploadError("invalid_public_base_url", "public base URL must use HTTPS")
    return MediaUploadSpec(spec.path, kind, prefix, base_url, mime_type)


def _hash_file(path: Path) -> tuple[str, int]:
    hasher = hashlib.sha256()
    byte_size = 0
    with path.open("rb") as stream:
        while chunk := stream.read(1024 * 1024):
            byte_size += len(chunk)
            hasher.update(chunk)
    return hasher.hexdigest(), byte_size


def _safe_head(client: CosClient, object_key: str) -> CosObjectInfo | None:
    try:
        return client.head_object(object_key)
    except Exception as error:
        raise MediaUploadError("cos_head_failed", "COS metadata lookup failed") from error


def _require_matching_existing(
    existing: CosObjectInfo,
    digest: str,
    content_type: str,
    byte_size: int,
) -> None:
    if (
        existing.sha256 != digest
        or existing.content_type.split(";", 1)[0].strip().lower() != content_type
        or existing.content_length != byte_size
    ):
        raise MediaUploadError(
            "immutable_object_conflict",
            "existing immutable object metadata differs",
        )
