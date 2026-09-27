from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime
import json
from typing import Any, Mapping


@dataclass(frozen=True)
class ContractError(ValueError):
    code: str
    path: str
    message: str

    def __str__(self) -> str:
        return f"{self.code} at {self.path}: {self.message}"


@dataclass(frozen=True)
class Manifest:
    schema_version: int
    content_version: str
    min_app_version: int
    pack_url: str
    sha256: str
    published_at: datetime


@dataclass(frozen=True)
class TypeWeights:
    breathing: float
    reflection: float


@dataclass(frozen=True)
class Source:
    title: str
    original_text: str
    citation: str
    rights: str


@dataclass(frozen=True)
class ContentItem:
    id: str
    type: str
    enabled: bool
    valid_from: datetime
    valid_until: datetime | None
    tags: tuple[str, ...]
    palette_id: str


@dataclass(frozen=True)
class BreathingItem(ContentItem):
    inhale_seconds: int
    exhale_seconds: int
    inhale_text: str
    exhale_text: str
    support_text: str


@dataclass(frozen=True)
class ReflectionItem(ContentItem):
    concept_mark: str | None
    main_text: str
    grounding_text: str
    source: Source | None


@dataclass(frozen=True)
class UnsupportedItem(ContentItem):
    remote_type: str


@dataclass(frozen=True)
class ContentPack:
    schema_version: int
    content_version: str
    type_weights: TypeWeights
    items: tuple[ContentItem, ...]


def decode_manifest(raw: bytes) -> Manifest:
    root = _decode_object(raw, "$manifest")
    return Manifest(
        schema_version=_require_int(root, "schemaVersion", "$manifest"),
        content_version=_require_string(root, "contentVersion", "$manifest"),
        min_app_version=_require_int(root, "minAppVersion", "$manifest"),
        pack_url=_require_string(root, "packUrl", "$manifest"),
        sha256=_require_string(root, "sha256", "$manifest"),
        published_at=_require_datetime(root, "publishedAt", "$manifest"),
    )


def decode_pack(raw: bytes) -> ContentPack:
    root = _decode_object(raw, "$pack")
    policy = _require_object(root, "selectionPolicy", "$pack")
    weights = _require_object(policy, "typeWeights", "$pack.selectionPolicy")
    raw_items = root.get("items")
    if not isinstance(raw_items, list):
        raise ContractError("invalid_type", "$pack.items", "must be an array")

    return ContentPack(
        schema_version=_require_int(root, "schemaVersion", "$pack"),
        content_version=_require_string(root, "contentVersion", "$pack"),
        type_weights=TypeWeights(
            breathing=_require_number(weights, "breathing", "$pack.selectionPolicy.typeWeights"),
            reflection=_require_number(weights, "reflection", "$pack.selectionPolicy.typeWeights"),
        ),
        items=tuple(_decode_item(value, index) for index, value in enumerate(raw_items)),
    )


def _decode_item(value: Any, index: int) -> ContentItem:
    path = f"$pack.items[{index}]"
    if not isinstance(value, Mapping):
        raise ContractError("invalid_type", path, "must be an object")

    item_id = _require_string(value, "id", path)
    remote_type = _require_string(value, "type", path)
    enabled = _require_bool(value, "enabled", path)
    valid_from = _require_datetime(value, "validFrom", path)
    valid_until = _optional_datetime(value, "validUntil", path)
    tags = _require_string_array(value, "tags", path)

    if remote_type not in {"breathing", "reflection"}:
        return UnsupportedItem(
            id=item_id,
            type=remote_type,
            enabled=enabled,
            valid_from=valid_from,
            valid_until=valid_until,
            tags=tags,
            palette_id="",
            remote_type=remote_type,
        )

    presentation = _require_object(value, "presentation", path)
    palette_id = _require_string(presentation, "paletteId", f"{path}.presentation")
    payload = _require_object(value, "payload", path)

    common = {
        "id": item_id,
        "type": remote_type,
        "enabled": enabled,
        "valid_from": valid_from,
        "valid_until": valid_until,
        "tags": tags,
        "palette_id": palette_id,
    }
    if remote_type == "breathing":
        return BreathingItem(
            **common,
            inhale_seconds=_require_int(payload, "inhaleSeconds", f"{path}.payload"),
            exhale_seconds=_require_int(payload, "exhaleSeconds", f"{path}.payload"),
            inhale_text=_require_string(payload, "inhaleText", f"{path}.payload"),
            exhale_text=_require_string(payload, "exhaleText", f"{path}.payload"),
            support_text=_require_string(payload, "supportText", f"{path}.payload"),
        )

    source_value = payload.get("source")
    source = None
    if source_value is not None:
        if not isinstance(source_value, Mapping):
            raise ContractError("invalid_type", f"{path}.payload.source", "must be an object")
        source = Source(
            title=_require_string(source_value, "title", f"{path}.payload.source", allow_empty=True),
            original_text=_require_string(
                source_value,
                "originalText",
                f"{path}.payload.source",
                allow_empty=True,
            ),
            citation=_require_string(
                source_value,
                "citation",
                f"{path}.payload.source",
                allow_empty=True,
            ),
            rights=_require_string(source_value, "rights", f"{path}.payload.source", allow_empty=True),
        )
    concept_mark = payload.get("conceptMark")
    if concept_mark is not None and not isinstance(concept_mark, str):
        raise ContractError("invalid_type", f"{path}.payload.conceptMark", "must be a string")
    return ReflectionItem(
        **common,
        concept_mark=concept_mark,
        main_text=_require_string(payload, "mainText", f"{path}.payload"),
        grounding_text=_require_string(payload, "groundingText", f"{path}.payload"),
        source=source,
    )


def _decode_object(raw: bytes, path: str) -> Mapping[str, Any]:
    try:
        value = json.loads(raw)
    except (UnicodeDecodeError, json.JSONDecodeError) as error:
        raise ContractError("invalid_json", path, str(error)) from error
    if not isinstance(value, Mapping):
        raise ContractError("invalid_type", path, "must be an object")
    return value


def _require_object(value: Mapping[str, Any], key: str, path: str) -> Mapping[str, Any]:
    result = value.get(key)
    if not isinstance(result, Mapping):
        raise ContractError("invalid_type", f"{path}.{key}", "must be an object")
    return result


def _require_string(
    value: Mapping[str, Any],
    key: str,
    path: str,
    *,
    allow_empty: bool = False,
) -> str:
    result = value.get(key)
    if not isinstance(result, str) or (not allow_empty and not result.strip()):
        raise ContractError("invalid_type", f"{path}.{key}", "must be a non-empty string")
    return result


def _require_int(value: Mapping[str, Any], key: str, path: str) -> int:
    result = value.get(key)
    if isinstance(result, bool) or not isinstance(result, int):
        raise ContractError("invalid_type", f"{path}.{key}", "must be an integer")
    return result


def _require_number(value: Mapping[str, Any], key: str, path: str) -> float:
    result = value.get(key)
    if isinstance(result, bool) or not isinstance(result, (int, float)):
        raise ContractError("invalid_type", f"{path}.{key}", "must be a number")
    return float(result)


def _require_bool(value: Mapping[str, Any], key: str, path: str) -> bool:
    result = value.get(key)
    if not isinstance(result, bool):
        raise ContractError("invalid_type", f"{path}.{key}", "must be a boolean")
    return result


def _require_string_array(value: Mapping[str, Any], key: str, path: str) -> tuple[str, ...]:
    result = value.get(key)
    if not isinstance(result, list) or any(not isinstance(item, str) for item in result):
        raise ContractError("invalid_type", f"{path}.{key}", "must be an array of strings")
    return tuple(result)


def _require_datetime(value: Mapping[str, Any], key: str, path: str) -> datetime:
    text = _require_string(value, key, path)
    return _parse_datetime(text, f"{path}.{key}")


def _optional_datetime(value: Mapping[str, Any], key: str, path: str) -> datetime | None:
    text = value.get(key)
    if text is None:
        return None
    if not isinstance(text, str):
        raise ContractError("invalid_type", f"{path}.{key}", "must be a timestamp or null")
    return _parse_datetime(text, f"{path}.{key}")


def _parse_datetime(text: str, path: str) -> datetime:
    try:
        parsed = datetime.fromisoformat(text.replace("Z", "+00:00"))
    except ValueError as error:
        raise ContractError("invalid_timestamp", path, "must be ISO-8601") from error
    if parsed.tzinfo is None:
        raise ContractError("invalid_timestamp", path, "timezone is required")
    return parsed

