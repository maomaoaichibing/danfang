from __future__ import annotations

from datetime import datetime
import math
import re
from typing import Mapping
from urllib.parse import urlparse

from .contract import (
    BreathingItem,
    ContentFormat,
    ContentMethod,
    ContentPack,
    CausalLoopExperience,
    ContractError,
    DailyPoolPolicy,
    Manifest,
    MediaAsset,
    MomentTemplate,
    ReflectionItem,
    RuntimeBreathingItem,
    RuntimeContentItem,
    RuntimeExperienceItem,
    RuntimeGuidedItem,
    RuntimeMediaItem,
    Source,
    TypeWeights,
    UnsupportedItem,
    HapticGroundExperience,
    PhenomenologyProbeExperience,
    ProgressiveTextExperience,
    QuietFieldExperience,
    V3_FORMATS,
    V4_FORMATS,
)


ALLOWED_PALETTES = {
    "warm-paper-sage",
    "warm-paper-ink",
    "warm-paper-stone",
    "warm-paper-mist",
}
ALLOWED_RIGHTS = {"public_domain", "licensed", "original", "owned"}
ALLOWED_STATES = {
    "tension",
    "rumination",
    "loss_of_control",
    "uncertainty",
    "self_criticism",
    "fatigue",
    "loneliness",
}
ALLOWED_VISUAL_ANCHORS = {
    "breath-orb",
    "three-soft-dots",
    "soft-jaw-line",
    "soft-cloud",
    "split-lines",
    "warm-glow",
    "small-clear-space",
    "soft-ripple",
    "quiet-line",
    "video-frame",
    "brand-breath-ring",
}
VERSION_RE = re.compile(r"^[0-9]{4}\.[0-9]{2}\.[0-9]{2}\.[0-9]+$")
SHA256_RE = re.compile(r"^[0-9a-f]{64}$")
ALLOWED_HAPTIC_PATTERNS = {"ground-pulse-01"}
ALLOWED_FALLBACK_VISUALS = {"soft-ground-dot"}
ALLOWED_QUIET_FIELD_PRESETS = {"single-ripple", "slow-light-field"}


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
    if pack.schema_version not in {1, 2, 3, 4}:
        raise ContractError("unsupported_schema", "$pack.schemaVersion", "must be 1, 2, 3, or 4")
    if not VERSION_RE.fullmatch(pack.content_version):
        raise ContractError("invalid_content_version", "$pack.contentVersion", "invalid version")
    if expected_version is not None and pack.content_version != expected_version:
        raise ContractError("content_version_mismatch", "$pack.contentVersion", "does not match manifest")
    if app_version < 1:
        raise ContractError("invalid_app_version", "$appVersion", "must be positive")
    if now.tzinfo is None:
        raise ContractError("invalid_now", "$now", "timezone is required")
    if pack.schema_version == 2 and app_version < 2:
        raise ContractError("incompatible_app_version", "$appVersion", "schema 2 requires app version 2")
    if pack.schema_version == 3 and app_version < 3:
        raise ContractError("incompatible_app_version", "$appVersion", "schema 3 requires app version 3")
    if pack.schema_version == 4 and app_version < 4:
        raise ContractError("incompatible_app_version", "$appVersion", "schema 4 requires app version 4")
    if pack.schema_version == 4:
        _validate_v4_pack(pack, now)
        return
    if pack.schema_version == 3:
        _validate_v3_pack(pack, now)
        return
    if pack.schema_version == 2:
        _validate_v2_pack(pack, now)
        return
    _validate_v1_pack(pack, now)


def _validate_v1_pack(pack: ContentPack, now: datetime) -> None:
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


def _validate_v2_pack(pack: ContentPack, now: datetime) -> None:
    validate_method_weights(pack.method_weights)
    if not pack.items:
        raise ContractError("empty_pack", "$pack.items", "must contain items")

    seen_ids: set[str] = set()
    eligible_methods: set[ContentMethod] = set()
    for index, item in enumerate(pack.items):
        path = f"$pack.items[{index}]"
        if item.id in seen_ids:
            raise ContractError("duplicate_item_id", f"{path}.id", item.id)
        seen_ids.add(item.id)
        if not item.id.strip():
            raise ContractError("invalid_item_id", f"{path}.id", "must not be empty")
        if isinstance(item, UnsupportedItem):
            raise ContractError("unsupported_template", f"{path}.template", item.remote_type)
        _validate_v2_item(item, path, now)
        if (
            item.enabled
            and item.random_safe
            and not item.valid_from > now
            and (item.valid_until is None or item.valid_until > now)
        ):
            eligible_methods.add(item.method)

    if not eligible_methods:
        raise ContractError("no_random_safe_items", "$pack.items", "no eligible random-safe items")
    for method, weight in pack.method_weights.items():
        if weight > 0 and method not in eligible_methods:
            raise ContractError(
                "missing_weighted_method",
                "$pack.items",
                f"{method.value} has positive weight",
            )


def _validate_v3_pack(pack: ContentPack, now: datetime) -> None:
    if not pack.pack_id or not pack.pack_id.strip():
        raise ContractError("invalid_pack_id", "$pack.packId", "must not be empty")
    if pack.generated_at is None or pack.generated_at.tzinfo is None:
        raise ContractError("invalid_generated_at", "$pack.generatedAt", "timezone is required")
    if pack.daily_pool is None:
        raise ContractError("missing_daily_pool", "$pack.dailyPool", "is required")
    validate_daily_pool_policy(pack.daily_pool, expected_formats=V3_FORMATS)
    if not pack.items:
        raise ContractError("empty_pack", "$pack.items", "must contain items")

    seen_ids: set[str] = set()
    eligible_count = 0
    for index, item in enumerate(pack.items):
        path = f"$pack.items[{index}]"
        if item.id in seen_ids:
            raise ContractError("duplicate_item_id", f"{path}.id", item.id)
        seen_ids.add(item.id)
        if not item.id.strip():
            raise ContractError("invalid_item_id", f"{path}.id", "must not be empty")
        if isinstance(item, UnsupportedItem):
            raise ContractError("unsupported_template", f"{path}.template", item.remote_type)
        if isinstance(item, RuntimeMediaItem):
            _validate_v3_media_item(item, path, now)
        else:
            _validate_v2_item(item, path, now)
        if (
            item.enabled
            and item.random_safe
            and not item.valid_from > now
            and (item.valid_until is None or item.valid_until > now)
        ):
            eligible_count += 1

    if eligible_count == 0:
        raise ContractError("no_random_safe_items", "$pack.items", "no eligible random-safe items")


def _validate_v4_pack(pack: ContentPack, now: datetime) -> None:
    if not pack.pack_id or not pack.pack_id.strip():
        raise ContractError("invalid_pack_id", "$pack.packId", "must not be empty")
    if pack.generated_at is None or pack.generated_at.tzinfo is None:
        raise ContractError("invalid_generated_at", "$pack.generatedAt", "timezone is required")
    if pack.daily_pool is None:
        raise ContractError("missing_daily_pool", "$pack.dailyPool", "is required")
    validate_daily_pool_policy(pack.daily_pool, expected_formats=V4_FORMATS)
    if not pack.items:
        raise ContractError("empty_pack", "$pack.items", "must contain items")

    seen_ids: set[str] = set()
    eligible_count = 0
    for index, item in enumerate(pack.items):
        path = f"$pack.items[{index}]"
        if item.id in seen_ids:
            raise ContractError("duplicate_item_id", f"{path}.id", item.id)
        seen_ids.add(item.id)
        if not item.id.strip():
            raise ContractError("invalid_item_id", f"{path}.id", "must not be empty")
        if isinstance(item, UnsupportedItem):
            raise ContractError("unsupported_template", f"{path}.template", item.remote_type)
        if isinstance(item, RuntimeExperienceItem):
            _validate_v4_experience_item(item, path, now)
        elif isinstance(item, RuntimeMediaItem):
            _validate_v3_media_item(item, path, now)
        else:
            _validate_v2_item(item, path, now)
        if (
            item.enabled
            and item.random_safe
            and not item.valid_from > now
            and (item.valid_until is None or item.valid_until > now)
        ):
            eligible_count += 1

    if eligible_count == 0:
        raise ContractError("no_random_safe_items", "$pack.items", "no eligible random-safe items")


def validate_publishable_v3(pack: ContentPack, now: datetime) -> None:
    """Enforce production supply without making small v3 fixtures invalid."""
    policy = pack.daily_pool
    eligible_count = 0
    if policy is not None:
        eligible_count = sum(
            1
            for item in pack.items
            if not isinstance(item, UnsupportedItem)
            and item.enabled
            and item.random_safe
            and item.valid_from <= now
            and (item.valid_until is None or item.valid_until > now)
            and policy.format_weights.get(item.format, 0.0) > 0
        )
    if eligible_count < 7:
        raise ContractError(
            "insufficient_publishable_items",
            "$pack.items",
            "production publication requires at least 7 eligible items",
        )


def validate_publishable_v4(pack: ContentPack, now: datetime) -> None:
    """Enforce production supply and experience exposure for schema v4."""
    if pack.schema_version != 4 or pack.daily_pool is None:
        raise ContractError("unsupported_schema", "$pack.schemaVersion", "must be 4")
    policy = pack.daily_pool
    eligible_count = sum(
        1
        for item in pack.items
        if not isinstance(item, UnsupportedItem)
        and item.enabled
        and item.random_safe
        and item.valid_from <= now
        and (item.valid_until is None or item.valid_until > now)
        and policy.format_weights.get(item.format, 0.0) > 0
    )
    if eligible_count < 7:
        raise ContractError(
            "insufficient_publishable_items",
            "$pack.items",
            "production publication requires at least 7 eligible positive-weight items",
        )
    positive_total = sum(weight for weight in policy.format_weights.values() if weight > 0)
    experience_weight = policy.format_weights.get(ContentFormat.EXPERIENCE, 0.0)
    if positive_total <= 0 or experience_weight / positive_total > 0.15 + 1e-12:
        raise ContractError(
            "experience_weight_too_high",
            "$pack.dailyPool.formatWeights.experience",
            "must be at most 15% of positive format weight",
        )
    if policy.max_per_format.get(ContentFormat.EXPERIENCE) != 1:
        raise ContractError(
            "invalid_experience_cap",
            "$pack.dailyPool.maxPerFormat.experience",
            "must equal 1",
        )


def validate_daily_pool_policy(
    policy: DailyPoolPolicy,
    *,
    expected_formats: tuple[ContentFormat, ...] = V3_FORMATS,
) -> None:
    if not 3 <= policy.min_items <= policy.max_items <= 7:
        raise ContractError(
            "invalid_daily_pool_range",
            "$pack.dailyPool",
            "minItems and maxItems must satisfy 3 <= min <= max <= 7",
        )
    if policy.policy_version < 1:
        raise ContractError(
            "invalid_policy_version",
            "$pack.dailyPool.policyVersion",
            "must be positive",
        )
    if set(policy.format_weights) != set(expected_formats):
        raise ContractError(
            "invalid_format_weights",
            "$pack.dailyPool.formatWeights",
            "must contain exactly the formats supported by this schema",
        )
    values = tuple(policy.format_weights.values())
    if any(not math.isfinite(value) or value < 0 for value in values):
        raise ContractError(
            "invalid_format_weights",
            "$pack.dailyPool.formatWeights",
            "weights must be finite and non-negative",
        )
    if not any(value > 0 for value in values):
        raise ContractError(
            "invalid_format_weights",
            "$pack.dailyPool.formatWeights",
            "at least one weight must be positive",
        )
    if any(cap < 1 or cap > policy.max_items for cap in policy.max_per_format.values()):
        raise ContractError(
            "invalid_format_cap",
            "$pack.dailyPool.maxPerFormat",
            "caps must satisfy 1 <= cap <= maxItems",
        )


def _validate_v4_experience_item(
    item: RuntimeExperienceItem,
    path: str,
    now: datetime,
) -> None:
    if item.revision < 1:
        raise ContractError("invalid_revision", f"{path}.revision", "must be positive")
    if not 1 <= len(item.states) <= 3 or any(state not in ALLOWED_STATES for state in item.states):
        raise ContractError("invalid_states", f"{path}.states", "must contain one to three states")
    if item.intensity != "gentle":
        raise ContractError("invalid_intensity", f"{path}.intensity", "must be gentle")
    if not 20 <= item.duration_seconds <= 120:
        raise ContractError(
            "invalid_experience_duration",
            f"{path}.durationSeconds",
            "must be 20..120",
        )
    _validate_validity(item.valid_from, item.valid_until, now, path)
    validate_palette_id(item.palette_id, f"{path}.presentation.paletteId")
    if item.visual_anchor_id not in ALLOWED_VISUAL_ANCHORS:
        raise ContractError(
            "unknown_visual_anchor",
            f"{path}.presentation.visualAnchorId",
            item.visual_anchor_id,
        )
    experience = item.experience
    if experience.duration_seconds != item.duration_seconds:
        raise ContractError(
            "invalid_experience_duration",
            f"{path}.experience.durationSeconds",
            "must match item durationSeconds",
        )
    if isinstance(experience, (ProgressiveTextExperience, PhenomenologyProbeExperience)):
        _validate_experience_beats(experience.beats, experience.duration_seconds, path)
    elif isinstance(experience, CausalLoopExperience):
        _validate_causal_loop(experience, path)
    elif isinstance(experience, HapticGroundExperience):
        if (
            experience.pattern_id not in ALLOWED_HAPTIC_PATTERNS
            or experience.fallback_visual_id not in ALLOWED_FALLBACK_VISUALS
        ):
            raise ContractError(
                "unsupported_experience_asset",
                f"{path}.experience",
                "haptic pattern and fallback visual must be built in",
            )
    elif isinstance(experience, QuietFieldExperience):
        if experience.visual_preset_id not in ALLOWED_QUIET_FIELD_PRESETS:
            raise ContractError(
                "unsupported_experience_asset",
                f"{path}.experience.visualPresetId",
                experience.visual_preset_id,
            )


def _validate_experience_beats(beats, duration_seconds: int, path: str) -> None:
    times = [beat.at_seconds for beat in beats]
    if (
        not 2 <= len(beats) <= 3
        or times != sorted(times)
        or len(set(times)) != len(times)
        or any(second < 0 or second >= duration_seconds for second in times)
        or any(not beat.text.strip() for beat in beats)
    ):
        raise ContractError(
            "invalid_experience_timeline",
            f"{path}.experience.beats",
            "requires two or three ordered beats inside the duration",
        )


def _validate_causal_loop(experience: CausalLoopExperience, path: str) -> None:
    node_ids = [node.id for node in experience.nodes]
    valid_nodes = (
        3 <= len(experience.nodes) <= 5
        and len(set(node_ids)) == len(node_ids)
        and all(node.id.strip() and node.label.strip() for node in experience.nodes)
    )
    valid_edges = (
        bool(experience.edges)
        and all(edge.source_id in node_ids and edge.target_id in node_ids for edge in experience.edges)
        and 0 <= experience.fade_edge_index < len(experience.edges)
    )
    if not valid_nodes or not valid_edges:
        raise ContractError(
            "invalid_experience_timeline",
            f"{path}.experience",
            "causal loops require three to five nodes and valid local edges",
        )


def _validate_v3_media_item(item: RuntimeMediaItem, path: str, now: datetime) -> None:
    if item.revision < 1:
        raise ContractError("invalid_revision", f"{path}.revision", "must be positive")
    if not 1 <= len(item.states) <= 3 or any(state not in ALLOWED_STATES for state in item.states):
        raise ContractError("invalid_states", f"{path}.states", "must contain one to three states")
    if item.intensity != "gentle":
        raise ContractError("invalid_intensity", f"{path}.intensity", "must be gentle")
    if item.duration_seconds <= 0:
        raise ContractError("invalid_duration", f"{path}.durationSeconds", "must be positive")
    _validate_validity(item.valid_from, item.valid_until, now, path)
    validate_palette_id(item.palette_id, f"{path}.presentation.paletteId")
    if item.visual_anchor_id not in ALLOWED_VISUAL_ANCHORS:
        raise ContractError(
            "unknown_visual_anchor",
            f"{path}.presentation.visualAnchorId",
            item.visual_anchor_id,
        )
    if not item.title.strip():
        raise ContractError("empty_media_title", f"{path}.content.title", "must not be empty")
    if item.lead is not None and not item.lead.strip():
        raise ContractError("empty_media_lead", f"{path}.content.lead", "must be null or non-empty")
    if item.rights not in ALLOWED_RIGHTS:
        raise ContractError("invalid_media_rights", f"{path}.content.rights", item.rights)
    if item.source is not None:
        if not item.source.title.strip() or item.source.url is None:
            raise ContractError("incomplete_media_source", f"{path}.content.source", "title and url required")
        _validate_https_url(item.source.url, f"{path}.content.source.url", "invalid_source_url")
    _validate_media_asset(item.media, item.media_format, path)
    clip_start = item.media.clip_start_ms
    clip_end = item.media.clip_end_ms
    clip_is_complete = clip_start is not None and clip_end is not None
    clip_is_valid = (
        clip_is_complete
        and clip_start >= 0
        and clip_end > clip_start
        and clip_end <= item.media.duration_seconds * 1_000
    )
    if (clip_start is None) != (clip_end is None) or (clip_is_complete and not clip_is_valid):
        raise ContractError(
            "invalid_media_clip",
            f"{path}.content.media",
            "clip must be complete, ordered, and inside the asset",
        )
    expected_duration = (
        (clip_end - clip_start + 999) // 1_000
        if clip_is_valid
        else item.media.duration_seconds
    )
    if item.duration_seconds != expected_duration:
        raise ContractError(
            "media_duration_mismatch",
            f"{path}.durationSeconds",
            "must match the asset or rounded-up clip duration",
        )


def _validate_media_asset(asset: MediaAsset, content_format: ContentFormat, path: str) -> None:
    media_path = f"{path}.content.media"
    _validate_https_url(asset.media_url, f"{media_path}.mediaUrl", "invalid_media_url")
    if asset.duration_seconds <= 0:
        raise ContractError("invalid_media_duration", f"{media_path}.durationSeconds", "must be positive")
    if asset.byte_size <= 0:
        raise ContractError("invalid_media_size", f"{media_path}.byteSize", "must be positive")
    if not SHA256_RE.fullmatch(asset.sha256):
        raise ContractError("invalid_media_sha256", f"{media_path}.sha256", "must be lowercase SHA-256")
    if asset.subtitle_url is not None:
        _validate_https_url(asset.subtitle_url, f"{media_path}.subtitleUrl", "invalid_subtitle_url")
    if asset.poster_url is not None:
        _validate_https_url(asset.poster_url, f"{media_path}.posterUrl", "invalid_poster_url")
    if asset.artwork_url is not None:
        _validate_https_url(asset.artwork_url, f"{media_path}.artworkUrl", "invalid_artwork_url")

    if content_format is ContentFormat.VIDEO:
        if asset.mime_type != "video/mp4":
            raise ContractError("unsupported_media_mime", f"{media_path}.mimeType", asset.mime_type)
        if asset.poster_url is None:
            raise ContractError("missing_video_poster", f"{media_path}.posterUrl", "is required")
        if asset.width is None or asset.height is None:
            raise ContractError("missing_video_dimensions", media_path, "width and height are required")
        if asset.width <= 0 or asset.height <= 0:
            raise ContractError("invalid_video_dimensions", media_path, "width and height must be positive")
        return

    if content_format is ContentFormat.AUDIO:
        if asset.mime_type not in {"audio/mp4", "audio/mpeg"}:
            raise ContractError("unsupported_media_mime", f"{media_path}.mimeType", asset.mime_type)
        return

    raise ContractError("unsupported_media_format", f"{path}.format", content_format.value)


def _validate_https_url(value: str, path: str, code: str) -> None:
    parsed = urlparse(value)
    if parsed.scheme != "https" or not parsed.hostname:
        raise ContractError(code, path, "must be an HTTPS URL")


def validate_method_weights(weights: Mapping[ContentMethod, float] | object) -> None:
    if not isinstance(weights, Mapping) or set(weights) != set(ContentMethod):
        raise ContractError(
            "invalid_method_weights",
            "$pack.selectionPolicy.methodWeights",
            "must contain exactly the eight supported methods",
        )
    values = tuple(weights.values())
    if any(not math.isfinite(value) or value < 0 or value > 1 for value in values):
        raise ContractError(
            "invalid_method_weights",
            "$pack.selectionPolicy.methodWeights",
            "out of range",
        )
    if not math.isclose(sum(values), 1.0, rel_tol=0, abs_tol=1e-9):
        raise ContractError(
            "invalid_method_weights",
            "$pack.selectionPolicy.methodWeights",
            "must sum to 1",
        )


def _validate_v2_item(item: RuntimeContentItem, path: str, now: datetime) -> None:
    if item.revision < 1:
        raise ContractError("invalid_revision", f"{path}.revision", "must be positive")
    if not 1 <= len(item.states) <= 3 or any(state not in ALLOWED_STATES for state in item.states):
        raise ContractError("invalid_states", f"{path}.states", "must contain one to three states")
    if item.intensity != "gentle":
        raise ContractError("invalid_intensity", f"{path}.intensity", "must be gentle")
    if not 10 <= item.duration_seconds <= 300:
        raise ContractError("invalid_duration", f"{path}.durationSeconds", "must be 10..300")
    _validate_validity(item.valid_from, item.valid_until, now, path)
    validate_palette_id(item.palette_id, f"{path}.presentation.paletteId")
    if item.visual_anchor_id not in ALLOWED_VISUAL_ANCHORS:
        raise ContractError(
            "unknown_visual_anchor",
            f"{path}.presentation.visualAnchorId",
            item.visual_anchor_id,
        )
    _validate_v2_copy(item, path)
    if isinstance(item, RuntimeBreathingItem):
        if item.template is not MomentTemplate.BREATH_ORB:
            raise ContractError("template_payload_mismatch", f"{path}.template", str(item.template))
        validate_v2_breathing_item(item, path)
    elif isinstance(item, RuntimeGuidedItem):
        if item.template is MomentTemplate.BREATH_ORB:
            raise ContractError("template_payload_mismatch", f"{path}.template", str(item.template))
        if item.source is not None:
            validate_source(item.source, f"{path}.source")


def _validate_v2_copy(item: RuntimeBreathingItem | RuntimeGuidedItem, path: str) -> None:
    if not item.main_text.strip():
        raise ContractError("empty_main_text", f"{path}.content.mainText", "must not be empty")
    if len(item.main_text) > 48:
        raise ContractError("main_text_too_long", f"{path}.content.mainText", "maximum is 48")
    if not item.instruction_text.strip():
        raise ContractError(
            "empty_instruction_text",
            f"{path}.content.instructionText",
            "must not be empty",
        )
    if item.support_text is not None and not item.support_text.strip():
        raise ContractError(
            "empty_support_text",
            f"{path}.content.supportText",
            "must be null or non-empty",
        )


def validate_v2_breathing_item(item: RuntimeBreathingItem, path: str) -> None:
    if not 3 <= item.inhale_seconds <= 6:
        raise ContractError(
            "invalid_breathing_duration",
            f"{path}.content.inhaleSeconds",
            "out of range",
        )
    if not 4 <= item.exhale_seconds <= 8 or item.exhale_seconds < item.inhale_seconds:
        raise ContractError(
            "invalid_breathing_duration",
            f"{path}.content.exhaleSeconds",
            "out of range",
        )
    if not 0 <= item.hold_seconds <= 2:
        raise ContractError(
            "invalid_breathing_hold",
            f"{path}.content.holdSeconds",
            "must be 0..2",
        )
    if not 1 <= item.cycles <= 12:
        raise ContractError("invalid_cycles", f"{path}.content.cycles", "must be 1..12")
    if not item.inhale_text.strip() or not item.exhale_text.strip():
        raise ContractError("empty_breathing_text", f"{path}.content", "phase text is required")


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
    if item.hold_seconds != 0:
        raise ContractError("invalid_breathing_hold", f"{path}.payload.holdSeconds", "v1 does not support holds")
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
    if source.url is not None:
        _validate_https_url(source.url, f"{path}.url", "invalid_source_url")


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
