from __future__ import annotations

from datetime import datetime
import math
import re
from urllib.parse import urlparse

from .contract import (
    BreathingItem,
    ContentPack,
    ContractError,
    Manifest,
    ReflectionItem,
    Source,
    TypeWeights,
    UnsupportedItem,
)


ALLOWED_PALETTES = {
    "warm-paper-sage",
    "warm-paper-ink",
    "warm-paper-stone",
    "warm-paper-mist",
}
ALLOWED_RIGHTS = {"public_domain", "licensed", "original"}
VERSION_RE = re.compile(r"^[0-9]{4}\.[0-9]{2}\.[0-9]{2}\.[0-9]+$")
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")


def validate_manifest(manifest: Manifest) -> None:
    if manifest.schema_version != 1:
        raise ContractError("unsupported_schema", "$manifest.schemaVersion", "must be 1")
    if not VERSION_RE.fullmatch(manifest.content_version):
        raise ContractError("invalid_content_version", "$manifest.contentVersion", "invalid version")
    if manifest.min_app_version < 1:
        raise ContractError("invalid_min_app_version", "$manifest.minAppVersion", "must be positive")
    parsed_url = urlparse(manifest.pack_url)
    if parsed_url.scheme != "https" or not parsed_url.hostname:
        raise ContractError("invalid_pack_url", "$manifest.packUrl", "must be an HTTPS URL")
    if not SHA256_RE.fullmatch(manifest.sha256):
        raise ContractError("invalid_sha256", "$manifest.sha256", "must be lowercase SHA-256")


def validate_pack(
    pack: ContentPack,
    expected_version: str | None,
    app_version: int,
    now: datetime,
) -> None:
    if pack.schema_version != 1:
        raise ContractError("unsupported_schema", "$pack.schemaVersion", "must be 1")
    if not VERSION_RE.fullmatch(pack.content_version):
        raise ContractError("invalid_content_version", "$pack.contentVersion", "invalid version")
    if expected_version is not None and pack.content_version != expected_version:
        raise ContractError("content_version_mismatch", "$pack.contentVersion", "does not match manifest")
    if app_version < 1:
        raise ContractError("invalid_app_version", "$appVersion", "must be positive")
    if now.tzinfo is None:
        raise ContractError("invalid_now", "$now", "timezone is required")
    validate_type_weights(pack.type_weights)

    seen_ids: set[str] = set()
    enabled_supported_types: set[str] = set()
    for index, item in enumerate(pack.items):
        path = f"$pack.items[{index}]"
        if item.id in seen_ids:
            raise ContractError("duplicate_item_id", f"{path}.id", item.id)
        seen_ids.add(item.id)
        if not item.id.strip():
            raise ContractError("invalid_item_id", f"{path}.id", "must not be empty")
        if isinstance(item, UnsupportedItem):
            raise ContractError("unsupported_item_type", f"{path}.type", item.remote_type)
        _validate_validity(item.valid_from, item.valid_until, now, path)
        validate_palette_id(item.palette_id, f"{path}.presentation.paletteId")
        if isinstance(item, BreathingItem):
            validate_breathing_item(item, path)
        elif isinstance(item, ReflectionItem):
            validate_reflection_item(item, path)
        if item.enabled:
            enabled_supported_types.add(item.type)

    if not pack.items:
        raise ContractError("empty_pack", "$pack.items", "must contain items")
    if pack.type_weights.breathing > 0 and "breathing" not in enabled_supported_types:
        raise ContractError("missing_weighted_type", "$pack.items", "breathing has positive weight")
    if pack.type_weights.reflection > 0 and "reflection" not in enabled_supported_types:
        raise ContractError("missing_weighted_type", "$pack.items", "reflection has positive weight")


def validate_type_weights(weights: TypeWeights) -> None:
    values = (weights.breathing, weights.reflection)
    if any(not math.isfinite(value) or value < 0 or value > 1 for value in values):
        raise ContractError("invalid_type_weights", "$pack.selectionPolicy.typeWeights", "out of range")
    if not math.isclose(sum(values), 1.0, rel_tol=0, abs_tol=1e-9):
        raise ContractError("invalid_type_weights", "$pack.selectionPolicy.typeWeights", "must sum to 1")


def validate_breathing_item(item: BreathingItem, path: str) -> None:
    if not 3 <= item.inhale_seconds <= 6:
        raise ContractError("invalid_breathing_duration", f"{path}.payload.inhaleSeconds", "out of range")
    if not 4 <= item.exhale_seconds <= 8 or item.exhale_seconds < item.inhale_seconds:
        raise ContractError("invalid_breathing_duration", f"{path}.payload.exhaleSeconds", "out of range")
    for field_name, text in (
        ("inhaleText", item.inhale_text),
        ("exhaleText", item.exhale_text),
        ("supportText", item.support_text),
    ):
        if not text.strip():
            raise ContractError("empty_breathing_text", f"{path}.payload.{field_name}", "must not be empty")


def validate_reflection_item(item: ReflectionItem, path: str) -> None:
    if not item.main_text.strip():
        raise ContractError("empty_main_text", f"{path}.payload.mainText", "must not be empty")
    if len(item.main_text) > 48:
        raise ContractError("main_text_too_long", f"{path}.payload.mainText", "maximum is 48")
    if not item.grounding_text.strip():
        raise ContractError("empty_grounding_text", f"{path}.payload.groundingText", "must not be empty")
    if len(item.grounding_text) > 28:
        raise ContractError("grounding_text_too_long", f"{path}.payload.groundingText", "maximum is 28")
    if item.concept_mark is not None and len(item.concept_mark.strip()) > 2:
        raise ContractError("concept_mark_too_long", f"{path}.payload.conceptMark", "maximum is 2")
    if item.source is not None:
        validate_source(item.source, f"{path}.payload.source")


def validate_source(source: Source, path: str) -> None:
    if not all((source.title.strip(), source.original_text.strip(), source.citation.strip(), source.rights.strip())):
        raise ContractError("incomplete_source", path, "all source fields are required")
    if source.rights not in ALLOWED_RIGHTS:
        raise ContractError("invalid_source_rights", f"{path}.rights", source.rights)


def validate_palette_id(palette_id: str, path: str) -> None:
    if palette_id not in ALLOWED_PALETTES:
        raise ContractError("unknown_palette", path, palette_id)


def _validate_validity(
    valid_from: datetime,
    valid_until: datetime | None,
    now: datetime,
    path: str,
) -> None:
    if valid_until is not None and valid_from >= valid_until:
        raise ContractError("invalid_validity_window", path, "validFrom must precede validUntil")
    if valid_until is not None and valid_until <= now:
        raise ContractError("item_expired", f"{path}.validUntil", "item has expired")
