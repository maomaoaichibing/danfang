from __future__ import annotations

from copy import deepcopy
from datetime import datetime, timezone
import json
from pathlib import Path

import pytest

from calm_content.contract import (
    BreathingItem,
    ReflectionItem,
    decode_manifest,
    decode_pack,
)
from calm_content.validation import ContractError, validate_manifest, validate_pack


REPO_ROOT = Path(__file__).resolve().parents[2]
FIXTURES = REPO_ROOT / "contracts" / "fixtures"
NOW = datetime(2026, 9, 27, 4, 0, tzinfo=timezone.utc)


def fixture_bytes(relative: str) -> bytes:
    return (FIXTURES / relative).read_bytes()


def fixture_object(relative: str = "pack.v1.json") -> dict:
    return json.loads(fixture_bytes(relative))


def assert_pack_error(payload: dict, expected_code: str) -> None:
    pack = decode_pack(json.dumps(payload, ensure_ascii=False).encode())
    with pytest.raises(ContractError) as caught:
        validate_pack(
            pack,
            expected_version=payload["contentVersion"],
            app_version=1,
            now=NOW,
        )
    assert caught.value.code == expected_code


def test_valid_fixture_decodes() -> None:
    manifest = decode_manifest(fixture_bytes("manifest.v1.json"))
    pack = decode_pack(fixture_bytes("pack.v1.json"))

    validate_manifest(manifest)
    validate_pack(pack, expected_version="2026.09.27.1", app_version=1, now=NOW)

    assert manifest.content_version == "2026.09.27.1"
    assert pack.type_weights.breathing == 0.5
    assert pack.type_weights.reflection == 0.5
    assert isinstance(pack.items[0], BreathingItem)
    assert isinstance(pack.items[1], ReflectionItem)


def test_duplicate_ids_rejected() -> None:
    payload = fixture_object("invalid/duplicate-id.json")

    assert_pack_error(payload, "duplicate_item_id")


def test_incomplete_source_rejected() -> None:
    payload = fixture_object("invalid/incomplete-source.json")

    assert_pack_error(payload, "incomplete_source")


@pytest.mark.parametrize(
    ("inhale", "exhale"),
    [(2, 6), (7, 7), (5, 3), (4, 9)],
)
def test_breathing_ranges_rejected(inhale: int, exhale: int) -> None:
    payload = fixture_object()
    payload["items"][0]["payload"]["inhaleSeconds"] = inhale
    payload["items"][0]["payload"]["exhaleSeconds"] = exhale

    assert_pack_error(payload, "invalid_breathing_duration")


def test_unknown_palette_rejected() -> None:
    payload = fixture_object()
    payload["items"][0]["presentation"]["paletteId"] = "remote-neon-code"

    assert_pack_error(payload, "unknown_palette")


def test_text_limits_rejected() -> None:
    payload = fixture_object()
    payload["items"][1]["payload"]["mainText"] = "念" * 49

    assert_pack_error(payload, "main_text_too_long")


@pytest.mark.parametrize(
    ("valid_from", "valid_until", "expected_code"),
    [
        (
            "2026-10-02T00:00:00+08:00",
            "2026-10-01T00:00:00+08:00",
            "invalid_validity_window",
        ),
        (
            "2026-09-01T00:00:00+08:00",
            "2026-09-20T00:00:00+08:00",
            "item_expired",
        ),
    ],
)
def test_invalid_or_expired_window_rejected(
    valid_from: str,
    valid_until: str,
    expected_code: str,
) -> None:
    payload = fixture_object()
    payload["items"][0]["validFrom"] = valid_from
    payload["items"][0]["validUntil"] = valid_until

    assert_pack_error(payload, expected_code)


def test_unknown_type_rejected_without_decoding_payload() -> None:
    payload = deepcopy(fixture_object())
    payload["items"][0]["type"] = "remote-script"
    payload["items"][0]["payload"] = {"script": "doDangerousThing()"}

    assert_pack_error(payload, "unsupported_item_type")
