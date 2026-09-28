from __future__ import annotations

from datetime import datetime, timezone

import pytest

from calm_content.contract import ContentMethod, MomentTemplate, RuntimeBreathingItem, RuntimeGuidedItem, Source
from calm_content.editorial import (
    EditorialRecord,
    EditorialStatus,
    ReviewEvidence,
    validate_editorial,
)
from calm_content.language_lint import lint_record


NOW = datetime(2026, 9, 28, tzinfo=timezone.utc)


def guided_item(*, main_text: str = "先只看见：这是一个念头。", instruction_text: str = "把双脚放稳，慢慢看一眼周围。", source: Source | None = None) -> RuntimeGuidedItem:
    return RuntimeGuidedItem(
        id="reflect-001",
        revision=1,
        template=MomentTemplate.REFLECTION,
        method=ContentMethod.COGNITIVE_CALIBRATION,
        states=("rumination",),
        intensity="gentle",
        duration_seconds=30,
        random_safe=True,
        enabled=True,
        valid_from=NOW,
        valid_until=None,
        palette_id="warm-paper-ink",
        visual_anchor_id="split-lines",
        main_text=main_text,
        instruction_text=instruction_text,
        support_text="此刻不用解决全部。",
        source=source,
        concept_mark=None,
    )


def breathing_item(*, support_text: str | None = "如果不舒服，就停下，回到自然呼吸。") -> RuntimeBreathingItem:
    return RuntimeBreathingItem(
        id="breath-001",
        revision=1,
        template=MomentTemplate.BREATH_ORB,
        method=ContentMethod.BREATHING,
        states=("tension",),
        intensity="gentle",
        duration_seconds=48,
        random_safe=True,
        enabled=True,
        valid_from=NOW,
        valid_until=None,
        palette_id="warm-paper-sage",
        visual_anchor_id="breath-orb",
        main_text="跟着圆慢一点呼吸。",
        instruction_text="吸气四秒，呼气六秒。",
        support_text=support_text,
        inhale_seconds=4,
        exhale_seconds=6,
        inhale_text="吸气",
        exhale_text="呼气",
        cycles=4,
    )


def evidence(*, source_decision: str | None = None) -> ReviewEvidence:
    return ReviewEvidence(
        editorial_decision="approved",
        safety_decision="approved",
        reviewer_role="content_editor+safety_reviewer",
        review_date=NOW,
        source_decision=source_decision,
    )


def record(item: RuntimeGuidedItem | RuntimeBreathingItem | None = None, *, status: EditorialStatus = EditorialStatus.READY, review_evidence: ReviewEvidence | None = None) -> EditorialRecord:
    return EditorialRecord(
        item=item or guided_item(),
        status=status,
        author="蛋房内容组",
        method_rationale="用单一、低负担动作帮助注意力回到当下。",
        risk_notes=("不替代医疗或心理治疗",),
        review_evidence=review_evidence or evidence(),
    )


def test_ready_requires_editorial_safety_and_source_decisions() -> None:
    missing = record(review_evidence=ReviewEvidence(None, None, None, None, None))
    assert validate_editorial(missing).code == "missing_review_evidence"

    source = Source(
        title="金刚般若波罗蜜经",
        original_text="应无所住，而生其心。",
        citation="人工核对版本",
        rights="public_domain",
        modern_note="不必被眼前的一个念头困住。",
    )
    missing_source_decision = record(guided_item(source=source), review_evidence=evidence())
    assert validate_editorial(missing_source_decision).code == "missing_source_decision"


@pytest.mark.parametrize(
    ("changed_item", "expected_code"),
    [
        (guided_item(main_text="太" * 49), "main_text_too_long"),
        (guided_item(instruction_text=""), "empty_action"),
        (guided_item(instruction_text="1. 看窗外 2. 喝水"), "multiple_actions"),
        (guided_item(main_text="这会治愈你的焦虑"), "prohibited_promise"),
        (guided_item(instruction_text="你必须立刻放松"), "coercive_language"),
        (breathing_item(support_text="跟随圆圈完成四轮。"), "missing_breathing_boundary"),
    ],
)
def test_language_lint_reports_exact_blocking_finding(changed_item, expected_code: str) -> None:
    findings = lint_record(record(changed_item))
    assert [finding.code for finding in findings] == [expected_code]


def test_source_paraphrase_cannot_be_presented_as_original() -> None:
    source = Source(
        title="金刚般若波罗蜜经",
        original_text="应无所住，而生其心。",
        citation="人工核对版本",
        rights="public_domain",
        modern_note="不是要求什么都不在乎。",
    )
    item = guided_item(main_text=source.modern_note, source=source)
    findings = lint_record(record(item, review_evidence=evidence(source_decision="verified")))
    assert [finding.code for finding in findings] == ["paraphrase_presented_as_original"]
