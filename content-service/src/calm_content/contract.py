from __future__ import annotations

from dataclasses import dataclass
from datetime import datetime
from enum import Enum
import json
from typing import Any, Mapping, TypeAlias


@dataclass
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


class ContentMethod(str, Enum):
    BREATHING = "breathing"
    SENSORY_GROUNDING = "sensory_grounding"
    BODY_RELEASE = "body_release"
    EMOTION_LABELING = "emotion_labeling"
    COGNITIVE_CALIBRATION = "cognitive_calibration"
    SELF_COMPASSION = "self_compassion"
    MICRO_ACTION_CONNECTION = "micro_action_connection"
    EASTERN_THOUGHT = "eastern_thought"


class MomentTemplate(str, Enum):
    BREATH_ORB = "breath_orb"
    SENSORY_FOCUS = "sensory_focus"
    BODY_RELEASE = "body_release"
    REFLECTION = "reflection"
    WISDOM = "wisdom"
    VIDEO_PLAYER = "video_player"
    AUDIO_PLAYER = "audio_player"
    GUIDED_EXPERIENCE = "guided_experience"


class ContentFormat(str, Enum):
    BREATHING = "breathing"
    TEXT = "text"
    VIDEO = "video"
    AUDIO = "audio"
    EXPERIENCE = "experience"


class ExperienceKind(str, Enum):
    PROGRESSIVE_TEXT = "progressive_text"
    CAUSAL_LOOP = "causal_loop"
    HAPTIC_GROUND = "haptic_ground"
    QUIET_FIELD = "quiet_field"
    PHENOMENOLOGY_PROBE = "phenomenology_probe"


V3_FORMATS = (
    ContentFormat.BREATHING,
    ContentFormat.TEXT,
    ContentFormat.VIDEO,
    ContentFormat.AUDIO,
)
V4_FORMATS = (*V3_FORMATS, ContentFormat.EXPERIENCE)


MethodWeights = Mapping[ContentMethod, float]


@dataclass(frozen=True)
class Source:
    title: str
    original_text: str
    citation: str
    rights: str
    modern_note: str | None = None
    url: str | None = None


@dataclass(frozen=True)
class DailyPoolPolicy:
    min_items: int
    max_items: int
    format_weights: Mapping[ContentFormat, float]
    max_per_format: Mapping[ContentFormat, int]
    avoid_single_format: bool
    policy_version: int


@dataclass(frozen=True)
class MediaAsset:
    media_url: str
    mime_type: str
    duration_seconds: int
    byte_size: int
    sha256: str
    poster_url: str | None
    artwork_url: str | None
    width: int | None
    height: int | None
    subtitle_url: str | None
    transcript: str | None
    clip_start_ms: int | None = None
    clip_end_ms: int | None = None


@dataclass(frozen=True)
class ExperienceBeat:
    at_seconds: int
    text: str


@dataclass(frozen=True)
class CausalNode:
    id: str
    label: str


@dataclass(frozen=True)
class CausalEdge:
    source_id: str
    target_id: str


@dataclass(frozen=True)
class ProgressiveTextExperience:
    kind: ExperienceKind
    duration_seconds: int
    beats: tuple[ExperienceBeat, ...]


@dataclass(frozen=True)
class CausalLoopExperience:
    kind: ExperienceKind
    duration_seconds: int
    nodes: tuple[CausalNode, ...]
    edges: tuple[CausalEdge, ...]
    fade_edge_index: int


@dataclass(frozen=True)
class HapticGroundExperience:
    kind: ExperienceKind
    duration_seconds: int
    pattern_id: str
    fallback_visual_id: str


@dataclass(frozen=True)
class QuietFieldExperience:
    kind: ExperienceKind
    duration_seconds: int
    visual_preset_id: str


@dataclass(frozen=True)
class PhenomenologyProbeExperience:
    kind: ExperienceKind
    duration_seconds: int
    beats: tuple[ExperienceBeat, ...]


ExperiencePayload: TypeAlias = (
    ProgressiveTextExperience
    | CausalLoopExperience
    | HapticGroundExperience
    | QuietFieldExperience
    | PhenomenologyProbeExperience
)


@dataclass(frozen=True)
class RuntimeContentItem:
    id: str
    revision: int
    template: MomentTemplate | str
    method: ContentMethod
    states: tuple[str, ...]
    intensity: str
    duration_seconds: int
    random_safe: bool
    enabled: bool
    valid_from: datetime
    valid_until: datetime | None
    palette_id: str
    visual_anchor_id: str

    @property
    def type(self) -> str:
        if isinstance(self, RuntimeBreathingItem):
            return "breathing"
        if isinstance(self, UnsupportedItem):
            return self.remote_type
        return "reflection"

    @property
    def format(self) -> ContentFormat:
        if isinstance(self, RuntimeBreathingItem):
            return ContentFormat.BREATHING
        if isinstance(self, RuntimeMediaItem):
            return self.media_format
        if isinstance(self, RuntimeExperienceItem):
            return ContentFormat.EXPERIENCE
        return ContentFormat.TEXT

    @property
    def tags(self) -> tuple[str, ...]:
        return self.states


@dataclass(frozen=True)
class RuntimeBreathingItem(RuntimeContentItem):
    main_text: str
    instruction_text: str
    support_text: str | None
    inhale_seconds: int
    exhale_seconds: int
    inhale_text: str
    exhale_text: str
    cycles: int
    hold_seconds: int = 0


@dataclass(frozen=True)
class RuntimeGuidedItem(RuntimeContentItem):
    main_text: str
    instruction_text: str
    support_text: str | None
    source: Source | None
    concept_mark: str | None

    @property
    def grounding_text(self) -> str:
        return self.instruction_text


@dataclass(frozen=True)
class RuntimeMediaItem(RuntimeContentItem):
    media_format: ContentFormat
    title: str
    lead: str | None
    media: MediaAsset
    source: Source | None
    rights: str
    modern_note: str | None


@dataclass(frozen=True)
class RuntimeExperienceItem(RuntimeContentItem):
    experience: ExperiencePayload


@dataclass(frozen=True)
class UnsupportedItem(RuntimeContentItem):
    remote_type: str


ContentItem = RuntimeContentItem
BreathingItem = RuntimeBreathingItem
ReflectionItem = RuntimeGuidedItem


@dataclass(frozen=True)
class ContentPack:
    schema_version: int
    content_version: str
    method_weights: MethodWeights
    items: tuple[RuntimeContentItem, ...]
    legacy_type_weights: TypeWeights | None = None
    pack_id: str | None = None
    generated_at: datetime | None = None
    daily_pool: DailyPoolPolicy | None = None

    @property
    def type_weights(self) -> TypeWeights:
        if self.legacy_type_weights is not None:
            return self.legacy_type_weights
        breathing = self.method_weights.get(ContentMethod.BREATHING, 0.0)
        return TypeWeights(breathing=breathing, reflection=1.0 - breathing)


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
    schema_version = _require_int(root, "schemaVersion", "$pack")
    if schema_version == 1:
        return _decode_v1_pack(root)
    if schema_version == 2:
        return _decode_v2_pack(root)
    if schema_version == 3:
        return _decode_v3_pack(root)
    if schema_version == 4:
        return _decode_v4_pack(root)
    raise ContractError("unsupported_schema", "$pack.schemaVersion", "must be 1, 2, 3, or 4")


def _decode_v1_pack(root: Mapping[str, Any]) -> ContentPack:
    policy = _require_object(root, "selectionPolicy", "$pack")
    weights = _require_object(policy, "typeWeights", "$pack.selectionPolicy")
    raw_items = root.get("items")
    if not isinstance(raw_items, list):
        raise ContractError("invalid_type", "$pack.items", "must be an array")
    legacy_weights = TypeWeights(
        breathing=_require_number(weights, "breathing", "$pack.selectionPolicy.typeWeights"),
        reflection=_require_number(weights, "reflection", "$pack.selectionPolicy.typeWeights"),
    )
    return ContentPack(
        schema_version=1,
        content_version=_require_string(root, "contentVersion", "$pack"),
        method_weights={
            ContentMethod.BREATHING: legacy_weights.breathing,
            ContentMethod.COGNITIVE_CALIBRATION: legacy_weights.reflection,
        },
        items=tuple(_decode_v1_item(value, index) for index, value in enumerate(raw_items)),
        legacy_type_weights=legacy_weights,
    )


def _decode_v1_item(value: Any, index: int) -> RuntimeContentItem:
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
            revision=1,
            template=remote_type,
            method=ContentMethod.COGNITIVE_CALIBRATION,
            states=tags,
            intensity="gentle",
            duration_seconds=20,
            random_safe=False,
            enabled=enabled,
            valid_from=valid_from,
            valid_until=valid_until,
            palette_id="",
            visual_anchor_id="",
            remote_type=remote_type,
        )

    presentation = _require_object(value, "presentation", path)
    palette_id = _require_string(presentation, "paletteId", f"{path}.presentation")
    payload = _require_object(value, "payload", path)

    common = {
        "id": item_id,
        "revision": 1,
        "template": (
            MomentTemplate.BREATH_ORB if remote_type == "breathing" else MomentTemplate.REFLECTION
        ),
        "method": (
            ContentMethod.BREATHING
            if remote_type == "breathing"
            else ContentMethod.COGNITIVE_CALIBRATION
        ),
        "states": tags,
        "intensity": "gentle",
        "duration_seconds": 20,
        "random_safe": True,
        "enabled": enabled,
        "valid_from": valid_from,
        "valid_until": valid_until,
        "palette_id": palette_id,
        "visual_anchor_id": "breath-orb" if remote_type == "breathing" else "quiet-line",
    }
    if remote_type == "breathing":
        inhale_seconds = _require_int(payload, "inhaleSeconds", f"{path}.payload")
        exhale_seconds = _require_int(payload, "exhaleSeconds", f"{path}.payload")
        support_text = _require_string(payload, "supportText", f"{path}.payload")
        return RuntimeBreathingItem(
            **common,
            main_text=support_text,
            instruction_text=support_text,
            support_text=support_text,
            inhale_seconds=inhale_seconds,
            hold_seconds=0,
            exhale_seconds=exhale_seconds,
            inhale_text=_require_string(payload, "inhaleText", f"{path}.payload"),
            exhale_text=_require_string(payload, "exhaleText", f"{path}.payload"),
            cycles=4,
        )

    source = _decode_source(payload.get("source"), f"{path}.payload.source")
    concept_mark = payload.get("conceptMark")
    if concept_mark is not None and not isinstance(concept_mark, str):
        raise ContractError("invalid_type", f"{path}.payload.conceptMark", "must be a string")
    return RuntimeGuidedItem(
        **common,
        main_text=_require_string(payload, "mainText", f"{path}.payload"),
        instruction_text=_require_string(payload, "groundingText", f"{path}.payload"),
        support_text=None,
        source=source,
        concept_mark=concept_mark,
    )


def _decode_v2_pack(root: Mapping[str, Any]) -> ContentPack:
    policy = _require_object(root, "selectionPolicy", "$pack")
    raw_weights = _require_object(policy, "methodWeights", "$pack.selectionPolicy")
    raw_items = root.get("items")
    if not isinstance(raw_items, list):
        raise ContractError("invalid_type", "$pack.items", "must be an array")
    return ContentPack(
        schema_version=2,
        content_version=_require_string(root, "contentVersion", "$pack"),
        method_weights={
            method: _require_number(
                raw_weights,
                method.value,
                "$pack.selectionPolicy.methodWeights",
            )
            for method in ContentMethod
        },
        items=tuple(_decode_v2_item(value, index) for index, value in enumerate(raw_items)),
    )


def _decode_v2_item(value: Any, index: int) -> RuntimeContentItem:
    path = f"$pack.items[{index}]"
    if not isinstance(value, Mapping):
        raise ContractError("invalid_type", path, "must be an object")
    method_text = _require_string(value, "method", path)
    try:
        method = ContentMethod(method_text)
    except ValueError as error:
        raise ContractError("unsupported_method", f"{path}.method", method_text) from error
    template_text = _require_string(value, "template", path)
    try:
        template: MomentTemplate | str = MomentTemplate(template_text)
    except ValueError:
        template = template_text
    presentation = _require_object(value, "presentation", path)
    common = {
        "id": _require_string(value, "id", path),
        "revision": _require_int(value, "revision", path),
        "template": template,
        "method": method,
        "states": _require_string_array(value, "states", path),
        "intensity": _require_string(value, "intensity", path),
        "duration_seconds": _require_int(value, "durationSeconds", path),
        "random_safe": _require_bool(value, "randomSafe", path),
        "enabled": _require_bool(value, "enabled", path),
        "valid_from": _require_datetime(value, "validFrom", path),
        "valid_until": _optional_datetime(value, "validUntil", path),
        "palette_id": _require_string(presentation, "paletteId", f"{path}.presentation"),
        "visual_anchor_id": _require_string(
            presentation,
            "visualAnchorId",
            f"{path}.presentation",
        ),
    }
    if not isinstance(template, MomentTemplate):
        return UnsupportedItem(**common, remote_type=template)
    content = _require_object(value, "content", path)
    source = _decode_source(value.get("source"), f"{path}.source")
    text_fields = {
        "main_text": _require_string(content, "mainText", f"{path}.content"),
        "instruction_text": _require_string(content, "instructionText", f"{path}.content"),
        "support_text": _optional_string(content, "supportText", f"{path}.content"),
    }
    if template is MomentTemplate.BREATH_ORB:
        return RuntimeBreathingItem(
            **common,
            **text_fields,
            inhale_seconds=_require_int(content, "inhaleSeconds", f"{path}.content"),
            hold_seconds=_optional_int(content, "holdSeconds", f"{path}.content") or 0,
            exhale_seconds=_require_int(content, "exhaleSeconds", f"{path}.content"),
            inhale_text=_require_string(content, "inhaleText", f"{path}.content"),
            exhale_text=_require_string(content, "exhaleText", f"{path}.content"),
            cycles=_require_int(content, "cycles", f"{path}.content"),
        )
    return RuntimeGuidedItem(
        **common,
        **text_fields,
        source=source,
        concept_mark=None,
    )


def _decode_v3_pack(root: Mapping[str, Any]) -> ContentPack:
    return _decode_daily_pool_pack(root, schema_version=3, formats=V3_FORMATS, item_decoder=_decode_v3_item)


def _decode_v4_pack(root: Mapping[str, Any]) -> ContentPack:
    return _decode_daily_pool_pack(root, schema_version=4, formats=V4_FORMATS, item_decoder=_decode_v4_item)


def _decode_daily_pool_pack(
    root: Mapping[str, Any],
    *,
    schema_version: int,
    formats: tuple[ContentFormat, ...],
    item_decoder,
) -> ContentPack:
    raw_policy = _require_object(root, "dailyPool", "$pack")
    raw_weights = _require_object(raw_policy, "formatWeights", "$pack.dailyPool")
    expected_weight_keys = {content_format.value for content_format in formats}
    if set(raw_weights) != expected_weight_keys:
        raise ContractError(
            "invalid_format_weights",
            "$pack.dailyPool.formatWeights",
            "must contain exactly the formats supported by this schema",
        )
    raw_caps_value = raw_policy.get("maxPerFormat", {})
    if not isinstance(raw_caps_value, Mapping):
        raise ContractError(
            "invalid_format_cap",
            "$pack.dailyPool.maxPerFormat",
            "must be an object",
        )
    max_per_format: dict[ContentFormat, int] = {}
    for raw_format, raw_cap in raw_caps_value.items():
        try:
            content_format = ContentFormat(raw_format)
        except (TypeError, ValueError) as error:
            raise ContractError(
                "invalid_format_cap",
                "$pack.dailyPool.maxPerFormat",
                f"unsupported format: {raw_format}",
            ) from error
        if content_format not in formats:
            raise ContractError(
                "invalid_format_cap",
                f"$pack.dailyPool.maxPerFormat.{raw_format}",
                "unsupported format",
            )
        if isinstance(raw_cap, bool) or not isinstance(raw_cap, int):
            raise ContractError(
                "invalid_format_cap",
                f"$pack.dailyPool.maxPerFormat.{raw_format}",
                "must be an integer",
            )
        max_per_format[content_format] = raw_cap
    raw_items = root.get("items")
    if not isinstance(raw_items, list):
        raise ContractError("invalid_type", "$pack.items", "must be an array")
    return ContentPack(
        schema_version=schema_version,
        content_version=_require_string(root, "contentVersion", "$pack"),
        method_weights={},
        items=tuple(item_decoder(value, index) for index, value in enumerate(raw_items)),
        pack_id=_require_string(root, "packId", "$pack"),
        generated_at=_require_datetime(root, "generatedAt", "$pack"),
        daily_pool=DailyPoolPolicy(
            min_items=_require_int(raw_policy, "minItems", "$pack.dailyPool"),
            max_items=_require_int(raw_policy, "maxItems", "$pack.dailyPool"),
            format_weights={
                content_format: _require_number(
                    raw_weights,
                    content_format.value,
                    "$pack.dailyPool.formatWeights",
                )
                for content_format in formats
            },
            max_per_format=max_per_format,
            avoid_single_format=_require_bool(
                raw_policy,
                "avoidSingleFormat",
                "$pack.dailyPool",
            ),
            policy_version=_require_int(raw_policy, "policyVersion", "$pack.dailyPool"),
        ),
    )


def _decode_v3_item(value: Any, index: int) -> RuntimeContentItem:
    path = f"$pack.items[{index}]"
    if not isinstance(value, Mapping):
        raise ContractError("invalid_type", path, "must be an object")
    format_text = _require_string(value, "format", path)
    try:
        content_format = ContentFormat(format_text)
    except ValueError as error:
        raise ContractError("unsupported_format", f"{path}.format", format_text) from error
    if content_format is ContentFormat.EXPERIENCE:
        raise ContractError("unsupported_format", f"{path}.format", format_text)

    if content_format in {ContentFormat.BREATHING, ContentFormat.TEXT}:
        item = _decode_v2_item(value, index)
        if item.format is not content_format:
            raise ContractError(
                "template_format_mismatch",
                f"{path}.format",
                f"{format_text} does not match {item.template}",
            )
        return item

    method_text = _require_string(value, "method", path)
    try:
        method = ContentMethod(method_text)
    except ValueError as error:
        raise ContractError("unsupported_method", f"{path}.method", method_text) from error
    template_text = _require_string(value, "template", path)
    expected_template = (
        MomentTemplate.VIDEO_PLAYER
        if content_format is ContentFormat.VIDEO
        else MomentTemplate.AUDIO_PLAYER
    )
    if template_text != expected_template.value:
        raise ContractError(
            "template_format_mismatch",
            f"{path}.template",
            f"{template_text} does not match {format_text}",
        )
    presentation = _require_object(value, "presentation", path)
    content = _require_object(value, "content", path)
    media = _require_object(content, "media", f"{path}.content")
    rights = _require_string(content, "rights", f"{path}.content", allow_empty=True)
    source = _decode_media_source(content.get("source"), f"{path}.content.source", rights)
    return RuntimeMediaItem(
        id=_require_string(value, "id", path),
        revision=_require_int(value, "revision", path),
        template=expected_template,
        method=method,
        states=_require_string_array(value, "states", path),
        intensity=_require_string(value, "intensity", path),
        duration_seconds=_require_int(value, "durationSeconds", path),
        random_safe=_require_bool(value, "randomSafe", path),
        enabled=_require_bool(value, "enabled", path),
        valid_from=_require_datetime(value, "validFrom", path),
        valid_until=_optional_datetime(value, "validUntil", path),
        palette_id=_require_string(presentation, "paletteId", f"{path}.presentation"),
        visual_anchor_id=_require_string(
            presentation,
            "visualAnchorId",
            f"{path}.presentation",
        ),
        media_format=content_format,
        title=_require_string(content, "title", f"{path}.content"),
        lead=_optional_string(content, "lead", f"{path}.content"),
        media=MediaAsset(
            media_url=_require_string(media, "mediaUrl", f"{path}.content.media"),
            mime_type=_require_string(media, "mimeType", f"{path}.content.media"),
            duration_seconds=_require_int(media, "durationSeconds", f"{path}.content.media"),
            byte_size=_require_int(media, "byteSize", f"{path}.content.media"),
            sha256=_require_string(media, "sha256", f"{path}.content.media", allow_empty=True),
            poster_url=_optional_string(media, "posterUrl", f"{path}.content.media"),
            artwork_url=_optional_string(media, "artworkUrl", f"{path}.content.media"),
            width=_optional_int(media, "width", f"{path}.content.media"),
            height=_optional_int(media, "height", f"{path}.content.media"),
            subtitle_url=_optional_string(media, "subtitleUrl", f"{path}.content.media"),
            transcript=_optional_string(media, "transcript", f"{path}.content.media"),
            clip_start_ms=_optional_int(media, "clipStartMs", f"{path}.content.media"),
            clip_end_ms=_optional_int(media, "clipEndMs", f"{path}.content.media"),
        ),
        source=source,
        rights=rights,
        modern_note=_optional_string(content, "modernNote", f"{path}.content"),
    )


def _decode_v4_item(value: Any, index: int) -> RuntimeContentItem:
    path = f"$pack.items[{index}]"
    if not isinstance(value, Mapping):
        raise ContractError("invalid_type", path, "must be an object")
    format_text = _require_string(value, "format", path)
    if format_text != ContentFormat.EXPERIENCE.value:
        return _decode_v3_item(value, index)

    template_text = _require_string(value, "template", path)
    if template_text != MomentTemplate.GUIDED_EXPERIENCE.value:
        raise ContractError(
            "template_format_mismatch",
            f"{path}.template",
            f"{template_text} does not match {format_text}",
        )
    method_text = _require_string(value, "method", path)
    try:
        method = ContentMethod(method_text)
    except ValueError as error:
        raise ContractError("unsupported_method", f"{path}.method", method_text) from error
    presentation = _require_object(value, "presentation", path)
    return RuntimeExperienceItem(
        id=_require_string(value, "id", path),
        revision=_require_int(value, "revision", path),
        template=MomentTemplate.GUIDED_EXPERIENCE,
        method=method,
        states=_require_string_array(value, "states", path),
        intensity=_require_string(value, "intensity", path),
        duration_seconds=_require_int(value, "durationSeconds", path),
        random_safe=_require_bool(value, "randomSafe", path),
        enabled=_require_bool(value, "enabled", path),
        valid_from=_require_datetime(value, "validFrom", path),
        valid_until=_optional_datetime(value, "validUntil", path),
        palette_id=_require_string(presentation, "paletteId", f"{path}.presentation"),
        visual_anchor_id=_require_string(
            presentation,
            "visualAnchorId",
            f"{path}.presentation",
        ),
        experience=_decode_experience(_require_object(value, "experience", path), f"{path}.experience"),
    )


def _decode_experience(value: Mapping[str, Any], path: str) -> ExperiencePayload:
    kind_text = _require_string(value, "kind", path)
    try:
        kind = ExperienceKind(kind_text)
    except ValueError as error:
        raise ContractError("unsupported_experience_kind", f"{path}.kind", kind_text) from error
    duration_seconds = _require_int(value, "durationSeconds", path)

    if kind is ExperienceKind.PROGRESSIVE_TEXT:
        _require_exact_keys(value, {"kind", "durationSeconds", "beats"}, path)
        return ProgressiveTextExperience(kind, duration_seconds, _decode_beats(value.get("beats"), path))
    if kind is ExperienceKind.CAUSAL_LOOP:
        _require_exact_keys(
            value,
            {"kind", "durationSeconds", "nodes", "edges", "fadeEdgeIndex"},
            path,
        )
        return CausalLoopExperience(
            kind,
            duration_seconds,
            _decode_causal_nodes(value.get("nodes"), path),
            _decode_causal_edges(value.get("edges"), path),
            _require_int(value, "fadeEdgeIndex", path),
        )
    if kind is ExperienceKind.HAPTIC_GROUND:
        _require_exact_keys(
            value,
            {"kind", "durationSeconds", "patternId", "fallbackVisualId"},
            path,
        )
        return HapticGroundExperience(
            kind,
            duration_seconds,
            _require_string(value, "patternId", path),
            _require_string(value, "fallbackVisualId", path),
        )
    if kind is ExperienceKind.QUIET_FIELD:
        _require_exact_keys(value, {"kind", "durationSeconds", "visualPresetId"}, path)
        return QuietFieldExperience(
            kind,
            duration_seconds,
            _require_string(value, "visualPresetId", path),
        )
    _require_exact_keys(value, {"kind", "durationSeconds", "beats"}, path)
    return PhenomenologyProbeExperience(kind, duration_seconds, _decode_beats(value.get("beats"), path))


def _require_exact_keys(value: Mapping[str, Any], allowed: set[str], path: str) -> None:
    extras = set(value) - allowed
    if extras:
        raise ContractError(
            "forbidden_experience_field",
            path,
            f"unsupported fields: {', '.join(sorted(extras))}",
        )


def _decode_beats(value: Any, path: str) -> tuple[ExperienceBeat, ...]:
    if not isinstance(value, list):
        raise ContractError("invalid_type", f"{path}.beats", "must be an array")
    beats: list[ExperienceBeat] = []
    for index, raw in enumerate(value):
        beat_path = f"{path}.beats[{index}]"
        if not isinstance(raw, Mapping):
            raise ContractError("invalid_type", beat_path, "must be an object")
        _require_exact_keys(raw, {"atSeconds", "text"}, beat_path)
        beats.append(
            ExperienceBeat(
                at_seconds=_require_int(raw, "atSeconds", beat_path),
                text=_require_string(raw, "text", beat_path),
            )
        )
    return tuple(beats)


def _decode_causal_nodes(value: Any, path: str) -> tuple[CausalNode, ...]:
    if not isinstance(value, list):
        raise ContractError("invalid_type", f"{path}.nodes", "must be an array")
    nodes: list[CausalNode] = []
    for index, raw in enumerate(value):
        node_path = f"{path}.nodes[{index}]"
        if not isinstance(raw, Mapping):
            raise ContractError("invalid_type", node_path, "must be an object")
        _require_exact_keys(raw, {"id", "label"}, node_path)
        nodes.append(CausalNode(_require_string(raw, "id", node_path), _require_string(raw, "label", node_path)))
    return tuple(nodes)


def _decode_causal_edges(value: Any, path: str) -> tuple[CausalEdge, ...]:
    if not isinstance(value, list):
        raise ContractError("invalid_type", f"{path}.edges", "must be an array")
    edges: list[CausalEdge] = []
    for index, raw in enumerate(value):
        edge_path = f"{path}.edges[{index}]"
        if not isinstance(raw, Mapping):
            raise ContractError("invalid_type", edge_path, "must be an object")
        _require_exact_keys(raw, {"from", "to"}, edge_path)
        edges.append(CausalEdge(_require_string(raw, "from", edge_path), _require_string(raw, "to", edge_path)))
    return tuple(edges)


def _decode_media_source(value: Any, path: str, rights: str) -> Source | None:
    if value is None:
        return None
    if not isinstance(value, Mapping):
        raise ContractError("invalid_type", path, "must be an object")
    return Source(
        title=_require_string(value, "title", path),
        original_text="",
        citation="",
        rights=rights,
        url=_require_string(value, "url", path),
    )


def _decode_source(value: Any, path: str) -> Source | None:
    if value is None:
        return None
    if not isinstance(value, Mapping):
        raise ContractError("invalid_type", path, "must be an object")
    return Source(
        title=_require_string(value, "title", path, allow_empty=True),
        original_text=_require_string(value, "originalText", path, allow_empty=True),
        citation=_require_string(value, "citation", path, allow_empty=True),
        rights=_require_string(value, "rights", path, allow_empty=True),
        modern_note=_optional_string(value, "modernNote", path),
        url=_optional_string(value, "url", path),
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


def _optional_string(value: Mapping[str, Any], key: str, path: str) -> str | None:
    result = value.get(key)
    if result is None:
        return None
    if not isinstance(result, str):
        raise ContractError("invalid_type", f"{path}.{key}", "must be a string or null")
    return result


def _require_int(value: Mapping[str, Any], key: str, path: str) -> int:
    result = value.get(key)
    if isinstance(result, bool) or not isinstance(result, int):
        raise ContractError("invalid_type", f"{path}.{key}", "must be an integer")
    return result


def _optional_int(value: Mapping[str, Any], key: str, path: str) -> int | None:
    result = value.get(key)
    if result is None:
        return None
    if isinstance(result, bool) or not isinstance(result, int):
        raise ContractError("invalid_type", f"{path}.{key}", "must be an integer or null")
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
