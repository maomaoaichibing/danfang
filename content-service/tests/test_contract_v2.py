from __future__ import annotations

from datetime import datetime, timezone
import json
from pathlib import Path

import pytest

from calm_content import contract
from calm_content.validation import ContractError, validate_pack


REPO_ROOT = Path(__file__).resolve().parents[2]
FIXTURES = REPO_ROOT / "contracts" / "fixtures"
NOW = datetime(2026, 9, 28, 4, 0, tzinfo=timezone.utc)


def fixture(relative: str) -> bytes:
    return (FIXTURES / relative).read_bytes()


def test_v2_decodes_all_eight_methods_and_five_templates() -> None:
    pack = contract.decode_pack(fixture("pack.v2.json"))

    assert set(pack.method_weights) == set(contract.ContentMethod)
    assert {item.template for item in pack.items} == {
        contract.MomentTemplate.BREATH_ORB,
        contract.MomentTemplate.SENSORY_FOCUS,
        contract.MomentTemplate.BODY_RELEASE,
        contract.MomentTemplate.REFLECTION,
        contract.MomentTemplate.WISDOM,
    }
    assert all(item.random_safe for item in pack.items)
    assert any(isinstance(item, contract.RuntimeBreathingItem) for item in pack.items)
    assert any(isinstance(item, contract.RuntimeGuidedItem) for item in pack.items)


def test_v2_retains_runtime_fields_and_source_separation() -> None:
    pack = contract.decode_pack(fixture("pack.v2.json"))
    breathing = next(item for item in pack.items if isinstance(item, contract.RuntimeBreathingItem))
    wisdom = next(
        item for item in pack.items if item.method is contract.ContentMethod.EASTERN_THOUGHT
    )

    assert wisdom.revision == 1
    assert wisdom.states == ("rumination", "uncertainty")
    assert wisdom.duration_seconds == 25
    assert wisdom.visual_anchor_id == "soft-ripple"
    assert isinstance(wisdom, contract.RuntimeGuidedItem)
    assert wisdom.source is not None
    assert wisdom.source.original_text == "应无所住，而生其心。"
    assert wisdom.source.modern_note == "不必被眼前的一个念头困住。"
    assert breathing.hold_seconds == 2


def test_v1_still_decodes_into_internal_runtime_model() -> None:
    pack = contract.decode_pack(fixture("pack.v1.json"))

    assert pack.schema_version == 1
    assert {item.template for item in pack.items} <= {
        contract.MomentTemplate.BREATH_ORB,
        contract.MomentTemplate.REFLECTION,
    }
    assert all(item.random_safe for item in pack.items)


def assert_fixture_error(relative: str, expected_code: str) -> None:
    pack = contract.decode_pack(fixture(relative))
    with pytest.raises(ContractError) as caught:
        validate_pack(pack, pack.content_version, app_version=2, now=NOW)
    assert caught.value.code == expected_code


def test_unknown_template_is_rejected_for_publication() -> None:
    assert_fixture_error("invalid/unknown-template.v2.json", "unsupported_template")


def test_invalid_method_weights_are_rejected() -> None:
    assert_fixture_error("invalid/invalid-method-weights.v2.json", "invalid_method_weights")


def test_pack_with_only_random_unsafe_items_is_rejected() -> None:
    assert_fixture_error("invalid/random-unsafe-only.v2.json", "no_random_safe_items")


@pytest.mark.parametrize(
    ("mutate", "expected_code"),
    [
        (lambda item: item["content"].update(mainText="长" * 49), "main_text_too_long"),
        (lambda item: item["source"].update(citation=""), "incomplete_source"),
        (lambda item: item["content"].update(inhaleSeconds=2), "invalid_breathing_duration"),
        (lambda item: item["content"].update(holdSeconds=3), "invalid_breathing_hold"),
        (lambda item: item["content"].update(cycles=13), "invalid_cycles"),
    ],
)
def test_v2_semantic_errors_are_stable(mutate, expected_code: str) -> None:
    payload = json.loads(fixture("pack.v2.json"))
    item = payload["items"][-1] if expected_code == "incomplete_source" else payload["items"][0]
    mutate(item)
    pack = contract.decode_pack(json.dumps(payload, ensure_ascii=False).encode())

    with pytest.raises(ContractError) as caught:
        validate_pack(pack, pack.content_version, app_version=2, now=NOW)

    assert caught.value.code == expected_code


def test_duplicate_item_id_is_rejected() -> None:
    payload = json.loads(fixture("pack.v2.json"))
    payload["items"][1]["id"] = payload["items"][0]["id"]
    pack = contract.decode_pack(json.dumps(payload, ensure_ascii=False).encode())

    with pytest.raises(ContractError) as caught:
        validate_pack(pack, pack.content_version, app_version=2, now=NOW)

    assert caught.value.code == "duplicate_item_id"
