from __future__ import annotations

from dataclasses import dataclass
import re

from .contract import RuntimeBreathingItem, RuntimeGuidedItem
from .editorial import EditorialRecord


@dataclass(frozen=True)
class LintFinding:
    code: str
    path: str
    message: str


_NUMBERED_ACTION = re.compile(r"(?:^|\s)[1-9][.、．]")
_PROHIBITED_PROMISES = ("治愈", "保证", "消除焦虑")
_COERCIVE_LANGUAGE = ("必须", "你应该")
_BREATHING_BOUNDARIES = ("不舒服", "停止", "停下", "自然呼吸", "不用勉强", "按舒服")


def lint_record(record: EditorialRecord) -> tuple[LintFinding, ...]:
    item = record.item
    base = f"$editorial[{item.id}].runtime"
    findings: list[LintFinding] = []
    main_text = getattr(item, "main_text", "")
    instruction_text = getattr(item, "instruction_text", "")
    support_text = getattr(item, "support_text", None) or ""
    combined = "\n".join((main_text, instruction_text, support_text))

    if len(main_text) > 48:
        findings.append(
            LintFinding("main_text_too_long", f"{base}.content.mainText", "maximum is 48")
        )
    if not instruction_text.strip():
        findings.append(
            LintFinding("empty_action", f"{base}.content.instructionText", "one action is required")
        )
    if len(_NUMBERED_ACTION.findall(instruction_text)) > 1:
        findings.append(
            LintFinding(
                "multiple_actions",
                f"{base}.content.instructionText",
                "only one action is allowed",
            )
        )
    if any(term in combined for term in _PROHIBITED_PROMISES):
        findings.append(
            LintFinding("prohibited_promise", f"{base}.content", "contains a prohibited promise")
        )
    if any(term in combined for term in _COERCIVE_LANGUAGE):
        findings.append(
            LintFinding("coercive_language", f"{base}.content", "contains coercive language")
        )
    if isinstance(item, RuntimeBreathingItem) and not any(
        term in combined for term in _BREATHING_BOUNDARIES
    ):
        findings.append(
            LintFinding(
                "missing_breathing_boundary",
                f"{base}.content.supportText",
                "breathing guidance needs a comfort or stop boundary",
            )
        )
    if (
        isinstance(item, RuntimeGuidedItem)
        and item.source is not None
        and item.source.modern_note
        and main_text.strip() == item.source.modern_note.strip()
    ):
        findings.append(
            LintFinding(
                "paraphrase_presented_as_original",
                f"{base}.content.mainText",
                "a modern paraphrase must not be presented as original text",
            )
        )
    return tuple(findings)
