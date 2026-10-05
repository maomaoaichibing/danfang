from __future__ import annotations

from copy import deepcopy
from datetime import datetime, timedelta, timezone
import json
from pathlib import Path

import pytest

from calm_content import contract
from calm_content.validation import ContractError, validate_pack, validate_publishable_v3


REPO_ROOT = Path(__file__).resolve().parents[2]
FIXTURES = REPO_ROOT / "contracts" / "fixtures"
BUNDLED_PACK = REPO_ROOT / "contracts" / "bundled" / "initial-pack.v3.json"
NOW = datetime(2026, 9, 29, 4, 0, tzinfo=timezone.utc)


def fixture(relative: str) -> bytes:
    return (FIXTURES / relative).read_bytes()


def payload(relative: str = "pack.v3.json") -> dict:
    return json.loads(fixture(relative))


def decode_and_validate(value: dict) -> contract.ContentPack:
    pack = contract.decode_pack(json.dumps(value, ensure_ascii=False).encode())
    validate_pack(pack, pack.content_version, app_version=3, now=NOW)
    return pack


def publishable_payload(eligible_count: int) -> dict:
    value = payload()
    positive_weight_items = [
        item
        for item in value["items"]
        if value["dailyPool"]["formatWeights"][item["format"]] > 0
    ]
    template = next(item for item in positive_weight_items if item["format"] == "text")
    while len(positive_weight_items) < eligible_count:
        clone = deepcopy(template)
        clone["id"] = f"text-v3-{len(positive_weight_items) + 1:03d}"
        value["items"].append(clone)
        positive_weight_items.append(clone)
    return value


def test_v3_decodes_daily_policy_and_video_audio_items() -> None:
    pack = decode_and_validate(payload())

    assert pack.pack_id == "danfang-cn-2026-09-29-01"
    assert pack.generated_at == datetime(
        2026,
        9,
        29,
        9,
        0,
        tzinfo=timezone(timedelta(hours=8)),
    )
    assert pack.daily_pool is not None
    assert pack.daily_pool.min_items == 3
    assert pack.daily_pool.max_items == 7
    assert pack.daily_pool.format_weights == {
        contract.ContentFormat.BREATHING: 25.0,
        contract.ContentFormat.TEXT: 45.0,
        contract.ContentFormat.VIDEO: 0.0,
        contract.ContentFormat.AUDIO: 30.0,
    }
    assert pack.daily_pool.max_per_format == {
        contract.ContentFormat.BREATHING: 1,
    }
    assert pack.daily_pool.policy_version == 2
    assert {item.format for item in pack.items} == {
        contract.ContentFormat.BREATHING,
        contract.ContentFormat.TEXT,
        contract.ContentFormat.VIDEO,
        contract.ContentFormat.AUDIO,
    }
    video = next(item for item in pack.items if item.format is contract.ContentFormat.VIDEO)
    audio = next(item for item in pack.items if item.format is contract.ContentFormat.AUDIO)
    assert isinstance(video, contract.RuntimeMediaItem)
    assert video.media.poster_url == "https://cdn.example.com/poster/impermanence-001-v1.webp"
    assert video.media.width == 1080
    assert video.media.height == 1920
    assert video.source is not None
    assert video.source.url == "https://example.com/source/impermanence"
    assert isinstance(audio, contract.RuntimeMediaItem)
    assert audio.media.mime_type == "audio/mp4"
    assert audio.media.artwork_url == "https://cdn.example.com/artwork/observe-thought-001-v1.webp"


def test_v1_and_v2_still_decode_with_derived_formats() -> None:
    v1 = contract.decode_pack(fixture("pack.v1.json"))
    v2 = contract.decode_pack(fixture("pack.v2.json"))

    assert v1.items[0].id == "breathing-circle-001"
    assert v1.items[0].format is contract.ContentFormat.BREATHING
    assert v1.items[1].format is contract.ContentFormat.TEXT
    wisdom = next(item for item in v2.items if item.method is contract.ContentMethod.EASTERN_THOUGHT)
    assert wisdom.id == "wisdom-unheld-001"
    assert wisdom.format is contract.ContentFormat.TEXT
    assert wisdom.main_text == "不必让心停在一个结论里。"


def test_v3_rejects_unknown_format_or_template_pair() -> None:
    value = payload()
    value["items"][2]["format"] = "audio"

    with pytest.raises(ContractError) as caught:
        decode_and_validate(value)

    assert caught.value.code == "template_format_mismatch"


@pytest.mark.parametrize(
    ("mutate", "expected_code"),
    [
        (lambda item: item["content"]["media"].update(mediaUrl="http://cdn/x.mp4"), "invalid_media_url"),
        (lambda item: item["content"]["media"].update(durationSeconds=0), "invalid_media_duration"),
        (lambda item: item["content"]["media"].update(byteSize=0), "invalid_media_size"),
        (lambda item: item["content"]["media"].update(sha256="ABC"), "invalid_media_sha256"),
        (lambda item: item["content"]["media"].pop("posterUrl"), "missing_video_poster"),
        (lambda item: item["content"]["media"].pop("width"), "missing_video_dimensions"),
        (lambda item: item["content"].update(rights=""), "invalid_media_rights"),
    ],
)
def test_v3_rejects_invalid_media_metadata_and_rights(mutate, expected_code: str) -> None:
    value = payload()
    mutate(value["items"][2])

    with pytest.raises(ContractError) as caught:
        decode_and_validate(value)

    assert caught.value.code == expected_code


def test_v3_audio_accepts_m4a_and_mp3_without_artwork() -> None:
    value = payload()
    media = value["items"][3]["content"]["media"]
    media["mimeType"] = "audio/mpeg"
    media["mediaUrl"] = "https://cdn.example.com/audio/observe-thought-001-v1.mp3"
    media.pop("artworkUrl")

    pack = decode_and_validate(value)

    audio = next(item for item in pack.items if item.format is contract.ContentFormat.AUDIO)
    assert audio.media.mime_type == "audio/mpeg"
    assert audio.media.artwork_url is None


def clipped_audio_payload() -> dict:
    value = payload()
    item = value["items"][3]
    item["durationSeconds"] = 28
    item["content"]["media"].update(
        durationSeconds=336,
        clipStartMs=22_010,
        clipEndMs=49_269,
    )
    return value


def test_v3_audio_clip_decodes_as_a_short_item_over_a_full_asset() -> None:
    pack = decode_and_validate(clipped_audio_payload())
    audio = next(item for item in pack.items if item.format is contract.ContentFormat.AUDIO)

    assert audio.duration_seconds == 28
    assert audio.media.duration_seconds == 336
    assert audio.media.clip_start_ms == 22_010
    assert audio.media.clip_end_ms == 49_269


@pytest.mark.parametrize(
    "mutate",
    [
        lambda media: media.pop("clipEndMs"),
        lambda media: media.update(clipEndMs=21_000),
        lambda media: media.update(clipEndMs=337_000),
    ],
)
def test_v3_rejects_incomplete_reversed_or_out_of_asset_clip(mutate) -> None:
    value = clipped_audio_payload()
    mutate(value["items"][3]["content"]["media"])

    with pytest.raises(ContractError) as caught:
        decode_and_validate(value)

    assert caught.value.code == "invalid_media_clip"


def test_v3_rejects_daily_pool_outside_three_to_seven() -> None:
    pack = contract.decode_pack(fixture("invalid/v3-invalid-daily-pool.json"))

    with pytest.raises(ContractError) as caught:
        validate_pack(pack, pack.content_version, app_version=3, now=NOW)

    assert caught.value.code == "invalid_daily_pool_range"


def test_v3_accepts_positive_non_normalized_format_weights() -> None:
    value = payload()
    value["dailyPool"]["formatWeights"] = {
        "breathing": 2,
        "text": 3,
        "video": 5,
        "audio": 7,
    }

    pack = decode_and_validate(value)

    assert sum(pack.daily_pool.format_weights.values()) == 17


@pytest.mark.parametrize("cap", [0, -1, 8, 1.5, True])
def test_v3_rejects_invalid_per_format_caps(cap) -> None:
    value = payload()
    value["dailyPool"]["maxPerFormat"]["breathing"] = cap

    with pytest.raises(ContractError) as caught:
        decode_and_validate(value)

    assert caught.value.code == "invalid_format_cap"


def test_v3_rejects_v4_only_experience_cap() -> None:
    value = payload()
    value["dailyPool"]["maxPerFormat"]["experience"] = 1

    with pytest.raises(ContractError) as caught:
        contract.decode_pack(json.dumps(value, ensure_ascii=False).encode())

    assert caught.value.code == "invalid_format_cap"


def test_v3_structural_invalid_fixture_is_rejected() -> None:
    pack = contract.decode_pack(fixture("invalid/v3-invalid-media.json"))

    with pytest.raises(ContractError) as caught:
        validate_pack(pack, pack.content_version, app_version=3, now=NOW)

    assert caught.value.code == "invalid_media_url"


def test_bundled_v3_contains_all_beixiaohe_chapter_explanations() -> None:
    pack = contract.decode_pack(BUNDLED_PACK.read_bytes())
    validate_pack(pack, pack.content_version, app_version=3, now=NOW)
    audio = [item for item in pack.items if item.format is contract.ContentFormat.AUDIO]
    first = next(item for item in audio if item.id == "audio-yijuan-heart-01")

    assert len(audio) == 196
    assert len({item.id for item in audio}) == 196
    assert len({item.source.title for item in audio if item.source is not None}) == 13
    assert first.duration_seconds == 28
    assert first.media.clip_start_ms == 22_010
    assert first.media.clip_end_ms == 49_269
    assert first.media.sha256 == "33340b4206ff4afd2eaa86f9cc5552b9e84715fb246b67f6e108524e3c96bf85"
    assert first.media.transcript.startswith("将觉知沉到足够深")
    assert first.source is not None
    assert first.source.url == "https://cbetaonline.dila.edu.tw/zh/T0251"
    assert pack.daily_pool is not None
    assert pack.daily_pool.format_weights[contract.ContentFormat.VIDEO] == 0
    assert {
        content_format
        for content_format, weight in pack.daily_pool.format_weights.items()
        if weight > 0
    } == {
        contract.ContentFormat.BREATHING,
        contract.ContentFormat.TEXT,
        contract.ContentFormat.AUDIO,
    }


def test_v3_disabled_or_random_unsafe_items_remain_structurally_valid() -> None:
    value = deepcopy(payload())
    value["items"][2]["enabled"] = False
    value["items"][3]["randomSafe"] = False

    pack = decode_and_validate(value)

    assert len(pack.items) == 4


def test_publishable_v3_requires_seven_eligible_positive_weight_items() -> None:
    pack = decode_and_validate(publishable_payload(6))

    with pytest.raises(ContractError) as caught:
        validate_publishable_v3(pack, NOW)

    assert caught.value.code == "insufficient_publishable_items"


def test_disabled_expired_and_zero_weight_items_do_not_satisfy_threshold() -> None:
    value = publishable_payload(7)
    value["items"][0]["enabled"] = False
    value["items"][1]["validUntil"] = "2026-09-29T03:59:59+00:00"
    value["items"][3]["randomSafe"] = False
    pack = contract.decode_pack(json.dumps(value, ensure_ascii=False).encode())

    with pytest.raises(ContractError) as caught:
        validate_publishable_v3(pack, NOW)

    assert caught.value.code == "insufficient_publishable_items"


def test_publishable_v3_accepts_seven_eligible_positive_weight_items() -> None:
    pack = decode_and_validate(publishable_payload(7))

    validate_publishable_v3(pack, NOW)
