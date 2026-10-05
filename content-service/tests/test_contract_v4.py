from __future__ import annotations

from copy import deepcopy
from datetime import datetime, timezone
import json
from pathlib import Path

import pytest

from calm_content import contract
from calm_content import validation
from calm_content.validation import ContractError, validate_pack


REPO_ROOT = Path(__file__).resolve().parents[2]
FIXTURES = REPO_ROOT / "contracts" / "fixtures"
NOW = datetime(2026, 10, 5, 4, 0, tzinfo=timezone.utc)


def fixture(relative: str) -> bytes:
    return (FIXTURES / relative).read_bytes()


def payload() -> dict:
    return json.loads(fixture("pack.v4.json"))


def decode_and_validate(value: dict | None = None) -> contract.ContentPack:
    raw = fixture("pack.v4.json") if value is None else json.dumps(value, ensure_ascii=False).encode()
    pack = contract.decode_pack(raw)
    validate_pack(pack, pack.content_version, app_version=4, now=NOW)
    return pack


def test_v4_decodes_exact_weights_and_all_five_experience_kinds() -> None:
    pack = decode_and_validate()

    assert pack.daily_pool is not None
    assert pack.daily_pool.format_weights == {
        contract.ContentFormat.BREATHING: 10.0,
        contract.ContentFormat.TEXT: 60.0,
        contract.ContentFormat.VIDEO: 5.0,
        contract.ContentFormat.AUDIO: 10.0,
        contract.ContentFormat.EXPERIENCE: 15.0,
    }
    experiences = [item for item in pack.items if isinstance(item, contract.RuntimeExperienceItem)]
    assert [item.experience.kind for item in experiences] == [
        contract.ExperienceKind.PROGRESSIVE_TEXT,
        contract.ExperienceKind.CAUSAL_LOOP,
        contract.ExperienceKind.HAPTIC_GROUND,
        contract.ExperienceKind.QUIET_FIELD,
        contract.ExperienceKind.PHENOMENOLOGY_PROBE,
    ]
    assert isinstance(experiences[0].experience, contract.ProgressiveTextExperience)
    assert isinstance(experiences[1].experience, contract.CausalLoopExperience)
    assert isinstance(experiences[2].experience, contract.HapticGroundExperience)
    assert isinstance(experiences[3].experience, contract.QuietFieldExperience)
    assert isinstance(experiences[4].experience, contract.PhenomenologyProbeExperience)


def test_v4_rejects_extra_format_weight_keys_like_android() -> None:
    raw = payload()
    raw["dailyPool"]["formatWeights"]["remote_experiment"] = 1

    with pytest.raises(ContractError) as caught:
        contract.decode_pack(json.dumps(raw, ensure_ascii=False).encode())

    assert caught.value.code == "invalid_format_weights"


@pytest.mark.parametrize(
    ("relative", "expected_code"),
    [
        ("invalid/v4-unknown-kind.json", "unsupported_experience_kind"),
        ("invalid/v4-remote-waveform.json", "forbidden_experience_field"),
    ],
)
def test_v4_decoder_rejects_unknown_kinds_and_remote_control_fields(
    relative: str,
    expected_code: str,
) -> None:
    with pytest.raises(ContractError) as caught:
        contract.decode_pack(fixture(relative))

    assert caught.value.code == expected_code


def test_v4_rejects_unordered_experience_beats() -> None:
    pack = contract.decode_pack(fixture("invalid/v4-invalid-beats.json"))

    with pytest.raises(ContractError) as caught:
        validate_pack(pack, pack.content_version, app_version=4, now=NOW)

    assert caught.value.code == "invalid_experience_timeline"


@pytest.mark.parametrize(
    "mutate",
    [
        lambda experience: experience.update(beats=[{"atSeconds": 0, "text": "孤立的一拍"}]),
        lambda experience: experience.update(
            beats=[
                {"atSeconds": 0, "text": "一"},
                {"atSeconds": 10, "text": "二"},
                {"atSeconds": 20, "text": "三"},
                {"atSeconds": 30, "text": "四"},
            ]
        ),
    ],
)
def test_v4_requires_two_or_three_ordered_beats(mutate) -> None:
    value = payload()
    mutate(value["items"][0]["experience"])

    with pytest.raises(ContractError) as caught:
        decode_and_validate(value)

    assert caught.value.code == "invalid_experience_timeline"


@pytest.mark.parametrize("node_count", [2, 6])
def test_v4_requires_three_to_five_causal_nodes(node_count: int) -> None:
    value = payload()
    item = value["items"][1]
    item["experience"]["nodes"] = item["experience"]["nodes"][:node_count]
    if node_count == 6:
        item["experience"]["nodes"].extend(
            [{"id": "extra-a", "label": "甲"}, {"id": "extra-b", "label": "乙"}]
        )

    with pytest.raises(ContractError) as caught:
        decode_and_validate(value)

    assert caught.value.code == "invalid_experience_timeline"


@pytest.mark.parametrize(
    ("item_index", "field", "value"),
    [
        (2, "patternId", "downloaded-waveform"),
        (2, "fallbackVisualId", "remote-canvas"),
        (3, "visualPresetId", "remote-shader"),
    ],
)
def test_v4_rejects_non_whitelisted_runtime_ids(item_index: int, field: str, value: str) -> None:
    raw = payload()
    raw["items"][item_index]["experience"][field] = value

    with pytest.raises(ContractError) as caught:
        decode_and_validate(raw)

    assert caught.value.code == "unsupported_experience_asset"


def test_v4_accepts_both_documented_quiet_field_presets() -> None:
    raw = payload()
    raw["items"][3]["experience"]["visualPresetId"] = "slow-light-field"

    pack = decode_and_validate(raw)

    item = pack.items[3]
    assert isinstance(item, contract.RuntimeExperienceItem)
    assert isinstance(item.experience, contract.QuietFieldExperience)
    assert item.experience.visual_preset_id == "slow-light-field"


def test_v4_requires_item_and_payload_duration_to_match() -> None:
    value = payload()
    value["items"][0]["experience"]["durationSeconds"] = 41

    with pytest.raises(ContractError) as caught:
        decode_and_validate(value)

    assert caught.value.code == "invalid_experience_duration"


def test_v4_publishable_gate_requires_supply_weight_ceiling_and_single_cap() -> None:
    value = payload()
    text_template = json.loads(fixture("pack.v3.json"))["items"][1]
    for index in range(7):
        clone = deepcopy(text_template)
        clone["id"] = f"publishable-text-{index + 1:02d}"
        value["items"].append(clone)
    pack = decode_and_validate(value)

    validation.validate_publishable_v4(pack, NOW)

    for mutate, code in (
        (lambda raw: raw["items"].__setitem__(slice(5, None), raw["items"][5:6]), "insufficient_publishable_items"),
        (lambda raw: raw["dailyPool"]["formatWeights"].update(experience=16), "experience_weight_too_high"),
        (lambda raw: raw["dailyPool"]["maxPerFormat"].update(experience=2), "invalid_experience_cap"),
    ):
        broken = deepcopy(value)
        mutate(broken)
        broken_pack = decode_and_validate(broken)
        with pytest.raises(ContractError) as caught:
            validation.validate_publishable_v4(broken_pack, NOW)
        assert caught.value.code == code
