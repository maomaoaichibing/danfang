from __future__ import annotations

from dataclasses import replace
from hashlib import sha256
import json
from pathlib import Path

import pytest

from calm_content.compiler import load_editorial_files
from calm_content.contract import ContractError, Source
from calm_content.editorial import (
    EditorialProvenance,
    EditorialStatus,
    ReviewEvidence,
)
from calm_content.gold_cohort import (
    GOLD_COHORT_AUTHOR,
    GOLD_COHORT_GROUPS,
    GOLD_COHORT_TOTAL,
    GoldCohort,
    load_gold_cohort,
    validate_gold_cohort,
)


ROOT = Path(__file__).resolve().parents[2]
FIXTURE = ROOT / "contracts" / "fixtures" / "editorial.v2.json"
REAL_SOURCE = ROOT / "content-source" / "gold-cohort-01"
ATTRIBUTION_PATH = REAL_SOURCE / "source-attribution.json"
MIGRATION_DIFF_PATH = REAL_SOURCE / "source-migration-diff.md"
SOURCE_REVIEW_EVIDENCE_PATH = REAL_SOURCE / "source-review-evidence.md"


def _raw_record(item_id: str) -> dict[str, object]:
    raw = json.loads(FIXTURE.read_text(encoding="utf-8"))["records"][1]
    raw["status"] = "editorial_review"
    raw["author"] = GOLD_COHORT_AUTHOR
    raw["methodRationale"] = "把解释与观察分开，保留可检验的认知操作。"
    raw["riskNotes"] = ["不替代事实核查", "不把练习当作诊断"]
    raw["cognitiveLoad"] = "low"
    raw["provenance"] = "original_synthesis"
    raw["reviewEvidence"] = {
        "editorialDecision": None,
        "safetyDecision": None,
        "reviewerRole": None,
        "reviewDate": None,
        "sourceDecision": None,
    }
    raw["runtime"]["id"] = item_id
    raw["runtime"]["revision"] = 1
    raw["runtime"]["content"] = {
        "mainText": "先区分观察到的事实与随后生成的解释。",
        "instructionText": "写下一项可观察事实，再写下一种解释。",
        "supportText": "区分不等于否认风险，也不替代后续判断。",
    }
    raw["runtime"]["source"] = None
    return raw


def _write_valid_source(source_dir: Path) -> None:
    source_dir.mkdir(parents=True)
    for filename, item_ids in GOLD_COHORT_GROUPS.items():
        records = [_raw_record(item_id) for item_id in item_ids]
        if filename == "01-buddhist-analysis.json":
            for record in records:
                record["provenance"] = "primary_source_interpretation"
                record["runtime"]["source"] = {
                    "title": "相应经名",
                    "originalText": "此为经文原句。",
                    "citation": "大正藏 T00, no. 0, p. 1a1",
                    "rights": "public_domain",
                    "modernNote": "这里只作有限的现代解释。",
                    "url": "https://cbetaonline.dila.edu.tw/zh/T0000_001",
                }
        (source_dir / filename).write_text(
            json.dumps({"records": records}, ensure_ascii=False),
            encoding="utf-8",
        )


def _valid_cohort(tmp_path: Path) -> GoldCohort:
    source_dir = tmp_path / "gold"
    _write_valid_source(source_dir)
    return load_gold_cohort(source_dir)


def _replace_first(cohort: GoldCohort, **changes: object) -> GoldCohort:
    filename = next(iter(GOLD_COHORT_GROUPS))
    records = dict(cohort.records_by_file)
    records[filename] = (replace(records[filename][0], **changes), *records[filename][1:])
    return replace(cohort, records_by_file=records)


def _assert_code(code: str, cohort: GoldCohort) -> None:
    with pytest.raises(ContractError) as caught:
        validate_gold_cohort(cohort)
    assert caught.value.code == code


def test_manifest_has_exact_six_groups_and_stable_flattened_ids() -> None:
    assert tuple(GOLD_COHORT_GROUPS) == (
        "01-buddhist-analysis.json",
        "02-epistemic-calibration.json",
        "03-phenomenology-attention.json",
        "04-systems-decisions.json",
        "05-ethics-relationships.json",
        "06-time-identity-existence.json",
    )
    assert all(len(ids) == 5 for ids in GOLD_COHORT_GROUPS.values())
    assert GOLD_COHORT_TOTAL == 30
    assert len([item_id for ids in GOLD_COHORT_GROUPS.values() for item_id in ids]) == 30


def test_loader_preserves_group_and_manifest_order(tmp_path: Path) -> None:
    cohort = _valid_cohort(tmp_path)
    assert tuple(cohort.records_by_file) == tuple(GOLD_COHORT_GROUPS)
    assert tuple(record.item.id for record in cohort.records) == tuple(
        item_id for ids in GOLD_COHORT_GROUPS.values() for item_id in ids
    )
    validate_gold_cohort(cohort)


@pytest.mark.parametrize(
    ("mutation", "code"),
    (("missing_file", "invalid_gold_group"), ("extra_file", "invalid_gold_group")),
)
def test_loader_rejects_missing_or_extra_json_file(
    tmp_path: Path, mutation: str, code: str
) -> None:
    source_dir = tmp_path / "gold"
    _write_valid_source(source_dir)
    if mutation == "missing_file":
        (source_dir / next(iter(GOLD_COHORT_GROUPS))).unlink()
    else:
        (source_dir / "07-extra.json").write_text('{"records": []}', encoding="utf-8")
    with pytest.raises(ContractError) as caught:
        load_gold_cohort(source_dir)
    assert caught.value.code == code


def test_loader_accepts_source_attribution_metadata(tmp_path: Path) -> None:
    source_dir = tmp_path / "gold"
    _write_valid_source(source_dir)
    (source_dir / "source-attribution.json").write_text(
        '{"schemaVersion": 1, "entries": []}',
        encoding="utf-8",
    )
    load_gold_cohort(source_dir)


def test_existing_editorial_fixture_is_backward_compatible() -> None:
    records = load_editorial_files([FIXTURE])
    assert records
    assert all(record.provenance is None for record in records)


def test_rejects_total_group_missing_unexpected_and_duplicate_ids(tmp_path: Path) -> None:
    cohort = _valid_cohort(tmp_path)
    first_file = next(iter(GOLD_COHORT_GROUPS))
    records = dict(cohort.records_by_file)

    records[first_file] = records[first_file][:-1]
    _assert_code("invalid_gold_total", replace(cohort, records_by_file=records))

    records = dict(cohort.records_by_file)
    records[first_file] = (*records[first_file], records[first_file][-1])
    _assert_code("invalid_gold_group", replace(cohort, records_by_file=records))

    records = dict(cohort.records_by_file)
    missing = records[first_file][0]
    records[first_file] = (replace(missing, item=replace(missing.item, id="gold-extra-001")), *records[first_file][1:])
    _assert_code("missing_gold_id", replace(cohort, records_by_file=records))

    records = dict(cohort.records_by_file)
    duplicate = records[first_file][0]
    records[first_file] = (duplicate, replace(records[first_file][1], item=replace(records[first_file][1].item, id=duplicate.item.id)), *records[first_file][2:])
    _assert_code("duplicate_gold_id", replace(cohort, records_by_file=records))

    records = dict(cohort.records_by_file)
    records[first_file] = (replace(missing, item=replace(missing.item, id="gold-extra-001")), *records[first_file][1:], missing)
    _assert_code("unexpected_gold_id", replace(cohort, records_by_file=records))


@pytest.mark.parametrize(
    ("changes", "code"),
    (
        ({"status": EditorialStatus.DRAFT}, "invalid_gold_status"),
        ({"author": "候选作者"}, "invalid_gold_author"),
        ({"cognitive_load": "high"}, "invalid_gold_cognitive_load"),
        ({"provenance": None}, "invalid_gold_provenance"),
        ({"method_rationale": ""}, "missing_method_rationale"),
        ({"risk_notes": ()}, "missing_risk_notes"),
    ),
)
def test_rejects_invalid_editorial_fields(
    tmp_path: Path, changes: dict[str, object], code: str
) -> None:
    _assert_code(code, _replace_first(_valid_cohort(tmp_path), **changes))


def test_rejects_revision_random_safety_and_non_text_format(tmp_path: Path) -> None:
    cohort = _valid_cohort(tmp_path)
    first = cohort.records[0]
    _assert_code(
        "invalid_gold_revision",
        _replace_first(cohort, item=replace(first.item, revision=0)),
    )
    _assert_code(
        "invalid_gold_random_safety",
        _replace_first(cohort, item=replace(first.item, random_safe=False)),
    )
    breathing = replace(load_editorial_files([FIXTURE])[0].item, id=first.item.id)
    _assert_code("invalid_gold_format", _replace_first(cohort, item=breathing))


def test_accepts_positive_revision_for_revised_gold_copy(tmp_path: Path) -> None:
    cohort = _valid_cohort(tmp_path)
    first = cohort.records[0]
    validate_gold_cohort(
        _replace_first(cohort, item=replace(first.item, revision=2))
    )


def test_rejects_bad_copy_instruction_and_support(tmp_path: Path) -> None:
    cohort = _valid_cohort(tmp_path)
    first = cohort.records[0]
    _assert_code(
        "invalid_gold_main_copy",
        _replace_first(cohort, item=replace(first.item, main_text="这是一段超过四十八个字符的主文案" * 5)),
    )
    _assert_code(
        "invalid_gold_main_copy",
        _replace_first(cohort, item=replace(first.item, main_text="一切都会过去")),
    )
    _assert_code(
        "invalid_gold_instruction",
        _replace_first(cohort, item=replace(first.item, instruction_text="")),
    )
    _assert_code(
        "invalid_gold_support_copy",
        _replace_first(cohort, item=replace(first.item, support_text=None)),
    )


def test_rejects_invalid_source_and_provenance_pairing(tmp_path: Path) -> None:
    cohort = _valid_cohort(tmp_path)
    first = cohort.records[0]
    source = first.item.source
    assert source is not None
    _assert_code(
        "gold_source_url_not_https",
        _replace_first(cohort, item=replace(first.item, source=replace(source, url="http://example.test"))),
    )
    _assert_code(
        "invalid_gold_source",
        _replace_first(cohort, item=replace(first.item, source=replace(source, citation=""))),
    )
    _assert_code(
        "invalid_gold_provenance",
        _replace_first(cohort, provenance=EditorialProvenance.ORIGINAL_SYNTHESIS),
    )


def test_rejects_any_human_review_evidence(tmp_path: Path) -> None:
    cohort = _valid_cohort(tmp_path)
    evidence = replace(cohort.records[0].review_evidence, editorial_decision="approved")
    _assert_code("gold_human_evidence_present", _replace_first(cohort, review_evidence=evidence))


def test_gold_ids_do_not_overlap_existing_source_or_formal_pack() -> None:
    gold_ids = {item_id for ids in GOLD_COHORT_GROUPS.values() for item_id in ids}
    existing_ids: set[str] = set()
    paths = [ROOT / "contracts" / "bundled" / "initial-pack.v3.json"]
    paths.extend((ROOT / "content-source" / "content-v2-pilot").glob("*.json"))
    paths.extend((ROOT / "content-source" / "high-cognition-experience-pilot").glob("*.json"))
    for path in paths:
        if not path.is_file():
            continue
        payload = json.loads(path.read_text(encoding="utf-8"))
        for record in payload.get("records", []):
            existing_ids.add(record["runtime"]["id"])
        for item in payload.get("items", []):
            if isinstance(item, dict) and isinstance(item.get("id"), str):
                existing_ids.add(item["id"])
    assert gold_ids.isdisjoint(existing_ids)


def test_first_two_gold_groups_are_authored_with_exact_ids(tmp_path: Path) -> None:
    paths = [
        REAL_SOURCE / "01-buddhist-analysis.json",
        REAL_SOURCE / "02-epistemic-calibration.json",
    ]
    assert all(path.is_file() for path in paths)
    records = load_editorial_files(paths)
    assert tuple(record.item.id for record in records) == (
        *GOLD_COHORT_GROUPS[paths[0].name],
        *GOLD_COHORT_GROUPS[paths[1].name],
    )
    assert len(records) == 10
    assert all(record.status is EditorialStatus.EDITORIAL_REVIEW for record in records)
    assert all(
        all(value is None for value in (
            record.review_evidence.editorial_decision,
            record.review_evidence.safety_decision,
            record.review_evidence.reviewer_role,
            record.review_evidence.review_date,
            record.review_evidence.source_decision,
        ))
        for record in records
    )
    cohort = _valid_cohort(tmp_path)
    records_by_file = dict(cohort.records_by_file)
    records_by_file[paths[0].name] = tuple(records[:5])
    records_by_file[paths[1].name] = tuple(records[5:])
    validate_gold_cohort(replace(cohort, records_by_file=records_by_file))


def test_buddhist_sources_keep_all_layers_distinct_and_unapproved() -> None:
    records = load_editorial_files([REAL_SOURCE / "01-buddhist-analysis.json"])
    assert len(records) == 5
    for record in records:
        source = record.item.source
        assert source is not None
        assert record.provenance is EditorialProvenance.PRIMARY_SOURCE_INTERPRETATION
        assert source.original_text != record.item.main_text
        assert source.modern_note not in {source.original_text, record.item.main_text}
        assert source.citation.startswith("中文維基文庫")
        assert source.url.startswith("https://zh.wikisource.org/w/index.php?")
        assert "oldid=" in source.url
        assert source.rights == "licensed"
        assert source.modern_note.startswith("现代应用：")
        assert record.review_evidence.source_decision is None


def test_buddhist_sources_use_verified_titles_and_line_ranges() -> None:
    records = load_editorial_files([REAL_SOURCE / "01-buddhist-analysis.json"])
    sources = {record.item.id: record.item.source for record in records}
    assert {
        item_id: (source.title, source.citation)
        for item_id, source in sources.items()
        if source is not None
    } == {
        "gold-dependent-second-order-001": (
            "《緣起經》",
            "中文維基文庫《緣起經》，oldid=2541193",
        ),
        "gold-nonself-process-001": (
            "《雜阿含經》第三〇四經（卷十三）",
            "中文維基文庫《雜阿含經（五十卷）》卷第十三，第三〇四經，oldid=1517347",
        ),
        "gold-emptiness-naming-001": (
            "《中論》卷四〈觀四諦品第二十四〉",
            "中文維基文庫《中論》卷四〈觀四諦品第二十四〉，oldid=1486397",
        ),
        "gold-impermanence-maintenance-001": (
            "《雜阿含經》第二七六經（卷十一）",
            "中文維基文庫《雜阿含經》卷第十一，第二七六經，oldid=38984",
        ),
        "gold-second-arrow-001": (
            "《雜阿含經》第四七〇經（卷十七）",
            "中文維基文庫《雜阿含經》卷第十七，第四七〇經，oldid=38972",
        ),
    }


def test_buddhist_source_attribution_manifest_is_complete_and_integral() -> None:
    payload = json.loads(ATTRIBUTION_PATH.read_text(encoding="utf-8"))
    assert payload["schemaVersion"] == 1
    assert payload["collectionId"] == "danfang-gold-cohort-01"
    assert payload["accessedOn"] == "2026-10-11"
    assert payload["termsUrl"] == "https://foundation.wikimedia.org/wiki/Terms_of_Use"

    records = {
        record.item.id: record.item.source
        for record in load_editorial_files([REAL_SOURCE / "01-buddhist-analysis.json"])
    }
    entries = {entry["itemId"]: entry for entry in payload["entries"]}
    assert tuple(entries) == tuple(GOLD_COHORT_GROUPS["01-buddhist-analysis.json"])
    assert set(entries) == set(records)

    expected_revisions = {
        "gold-dependent-second-order-001": 2541193,
        "gold-nonself-process-001": 1517347,
        "gold-emptiness-naming-001": 1486397,
        "gold-impermanence-maintenance-001": 38984,
        "gold-second-arrow-001": 38972,
    }
    for item_id, revision_id in expected_revisions.items():
        source = records[item_id]
        entry = entries[item_id]
        assert source is not None
        assert entry["revisionId"] == revision_id
        assert entry["fixedRevisionUrl"] == source.url
        assert entry["fixedRevisionUrl"].endswith(f"oldid={revision_id}")
        assert entry["historyUrl"].endswith("&action=history")
        assert entry["underlyingWorkRights"] == "public_domain"
        assert entry["digitalTextLicense"] == "CC-BY-SA-4.0"
        assert entry["digitalTextLicenseUrl"] == "https://creativecommons.org/licenses/by-sa/4.0/"
        assert entry["attribution"] == "中文維基文庫貢獻者"
        assert entry["sourceTextSha256"] == sha256(
            source.original_text.encode("utf-8")
        ).hexdigest()


def test_wikisource_migration_report_and_review_artifacts_match_sources() -> None:
    migration_text = MIGRATION_DIFF_PATH.read_text(encoding="utf-8")
    review_text = (REAL_SOURCE / "review-packet.md").read_text(encoding="utf-8")
    reader_text = (REAL_SOURCE / "reader-review.md").read_text(encoding="utf-8")
    records = load_editorial_files([REAL_SOURCE / "01-buddhist-analysis.json"])

    assert "CBETA" not in review_text
    assert "CBETA" not in reader_text
    for record in records:
        source = record.item.source
        assert source is not None
        assert f"## `{record.item.id}`" in migration_text
        assert source.original_text in migration_text
        assert source.citation in review_text
        assert source.citation in reader_text
        assert source.url in reader_text
    assert review_text.count("- 权利状态：licensed") == 5
    assert reader_text.count("- 权利状态：licensed") == 5


def test_source_review_evidence_uses_current_fixed_wikisource_revisions() -> None:
    evidence_text = SOURCE_REVIEW_EVIDENCE_PATH.read_text(encoding="utf-8")
    attribution = json.loads(ATTRIBUTION_PATH.read_text(encoding="utf-8"))

    assert "当前复核底本：Wikisource 固定版本" in evidence_text
    assert "CBETA XML P5 官方仓库 `master`" not in evidence_text
    assert "sourceDecision=null" in evidence_text
    assert "不构成人工来源审核批准" in evidence_text
    for entry in attribution["entries"]:
        assert f"## `{entry['itemId']}`" in evidence_text
        assert entry["fixedRevisionUrl"] in evidence_text
        assert entry["historyUrl"] in evidence_text
        assert entry["digitalTextLicenseUrl"] in evidence_text


def test_epistemic_items_are_original_observable_operations() -> None:
    records = load_editorial_files([REAL_SOURCE / "02-epistemic-calibration.json"])
    assert len(records) == 5
    operation_terms = ("写下", "列出", "标出", "圈出", "找到")
    for record in records:
        assert record.provenance is EditorialProvenance.ORIGINAL_SYNTHESIS
        assert record.item.source is None
        assert any(term in record.item.instruction_text for term in operation_terms)


def test_middle_two_gold_groups_have_exact_ids_and_diverse_presentation(tmp_path: Path) -> None:
    paths = [
        REAL_SOURCE / "03-phenomenology-attention.json",
        REAL_SOURCE / "04-systems-decisions.json",
    ]
    assert all(path.is_file() for path in paths)
    records = load_editorial_files(paths)
    assert tuple(record.item.id for record in records) == (
        *GOLD_COHORT_GROUPS[paths[0].name],
        *GOLD_COHORT_GROUPS[paths[1].name],
    )
    assert len(records) == 10
    assert all(record.provenance is EditorialProvenance.ORIGINAL_SYNTHESIS for record in records)
    assert all(record.item.source is None for record in records)
    assert len({record.item.method for record in records}) >= 2
    assert len({record.item.palette_id for record in records}) >= 4
    assert len({record.item.visual_anchor_id for record in records}) >= 4
    assert len({state for record in records for state in record.item.states}) >= 4

    cohort = _valid_cohort(tmp_path)
    records_by_file = dict(cohort.records_by_file)
    records_by_file[paths[0].name] = tuple(records[:5])
    records_by_file[paths[1].name] = tuple(records[5:])
    validate_gold_cohort(replace(cohort, records_by_file=records_by_file))


def test_phenomenology_instructions_keep_multiple_experience_layers() -> None:
    records = load_editorial_files([REAL_SOURCE / "03-phenomenology-attention.json"])
    layer_terms = ("感觉", "解释", "事件", "冲动", "标签", "位置", "强度", "念头", "我")
    for record in records:
        assert sum(term in record.item.instruction_text for term in layer_terms) >= 2
        assert any(term in record.item.support_text for term in ("判断", "意义", "行动", "诊断", "事实"))


def test_systems_instructions_name_a_modeling_operation() -> None:
    records = load_editorial_files([REAL_SOURCE / "04-systems-decisions.json"])
    model_terms = ("变量", "连线", "三栏", "可控", "影响", "观察", "可逆", "损失", "时段", "时间", "撤回", "代价")
    for record in records:
        assert any(term in record.item.instruction_text for term in model_terms)
        assert "冷静" not in record.item.instruction_text


def test_final_two_groups_complete_the_real_thirty_item_cohort() -> None:
    paths = [
        REAL_SOURCE / "05-ethics-relationships.json",
        REAL_SOURCE / "06-time-identity-existence.json",
    ]
    assert all(path.is_file() for path in paths)
    records = load_editorial_files(paths)
    assert tuple(record.item.id for record in records) == (
        *GOLD_COHORT_GROUPS[paths[0].name],
        *GOLD_COHORT_GROUPS[paths[1].name],
    )
    assert len(records) == 10
    assert all(record.provenance is EditorialProvenance.ORIGINAL_SYNTHESIS for record in records)
    assert all(record.item.source is None for record in records)

    cohort = load_gold_cohort(REAL_SOURCE)
    assert len(cohort.records) == 30
    assert all(len(cohort.records_by_file[name]) == 5 for name in GOLD_COHORT_GROUPS)


def test_ai_second_review_rewrites_are_applied_to_the_exact_fifteen_candidates() -> None:
    records = {record.item.id: record for record in load_gold_cohort(REAL_SOURCE).records}
    expected_copy = {
        "gold-dependent-second-order-001": (
            "解释不只回顾因果，它也会成为下一轮因果的条件。",
            "依次说出事件、解释、反应；停在仍可改变的一环。",
        ),
        "gold-nonself-process-001": (
            "一个自我判词，常把数个变化中的过程压成一物。",
            "若愿意，把“我就是这样”拆成此刻的身体、感受、记忆和冲动；只看哪一项正在变化。",
        ),
        "gold-safety-evidence-001": (
            "想获得确定感，与判断当前是否安全，是两个不同任务。",
            "先问：你或他人是否可能受伤、当下是否难以维持安全；若否，再列出风险证据、安全证据和未知项。",
        ),
        "gold-base-rate-001": (
            "一个鲜明案例能改变注意力，却未必改变事情在总体中的比例。",
            "找到一个有数据的参考类；若找不到，就把基准率标为未知，不用印象补齐。",
        ),
        "gold-uncertainty-budget-001": (
            "不确定性不是整块黑箱；它分布在概率、时点、损失与可逆性上。",
            "只圈出那个未知且足以改变选择的变量。",
        ),
        "gold-attention-salience-001": (
            "注意力会放大显著性；显著性增加，不等于频率增加。",
            "下一次它出现时，分别记“事件发生”与“念头回放”，不要共用一次计数。",
        ),
        "gold-experience-layers-001": (
            "一段经验常由事件、感觉、解释与行动冲动连续组装。",
            "把刚才十秒钟倒放一次：事件在哪里结束，解释从哪里开始，冲动在哪一刻出现。",
        ),
        "gold-before-naming-001": (
            "标签会组织经验；在命名之前，经验先以质感和变化出现。",
            "若愿意，观察十秒：感觉的位置、边界和变化；不适上升就立即停止。",
        ),
        "gold-control-influence-observe-001": (
            "把结果本身写成待办，会制造一个无法完成的任务。",
            "把结果改写成一个可直接操作的变量、一个只能提高概率的动作、一个触发复查的信号。",
        ),
        "gold-reversible-decision-001": (
            "审慎的成本，应与不可逆性和撤回成本匹配。",
            "先问：最小可试的一步是什么，撤回它要付什么代价？",
        ),
        "gold-understanding-not-excusing-001": (
            "因果解释回答它如何发生；责任判断回答之后允许什么。",
            "分别写下一个形成原因，以及一个仍然成立的责任或限制。",
        ),
        "gold-relationship-conditions-001": (
            "关系质量不是人格相加，而是互动被反复执行后的结果。",
            "列出一个滋养关系的重复动作，和一个持续削弱它的条件。",
        ),
        "gold-failure-event-story-001": (
            "失败是一个事件；“它证明了我的一生”是事件之后写成的故事。",
            "把可核实事实和身份推论分成两行；只检查第二行新增了什么。",
        ),
        "gold-self-over-time-001": (
            "跨时间保持连续，不要求每个时刻都完全相同。",
            "找出一个已改变的特征，再找一条仍在延续的关系、承诺或责任。",
        ),
    }
    assert len(expected_copy) == 14
    for item_id, (main_text, instruction_text) in expected_copy.items():
        assert records[item_id].item.main_text == main_text
        assert records[item_id].item.instruction_text == instruction_text

    emptiness = records["gold-emptiness-naming-001"].item.source
    assert emptiness is not None
    assert emptiness.original_text == "眾因緣生法，我說即是無，亦為是假名，亦是中道義。"
    assert emptiness.citation == "中文維基文庫《中論》卷四〈觀四諦品第二十四〉，oldid=1486397"


def test_revised_safety_candidates_have_explicit_exit_boundaries() -> None:
    records = {record.item.id: record for record in load_gold_cohort(REAL_SOURCE).records}
    expected = {
        "gold-nonself-process-001": (
            3,
            "若感到恍惚、不真实或更难受，立即停止，说出眼前3样东西和自己所在的位置。",
        ),
        "gold-safety-evidence-001": (
            2,
            "若答案为是，停止练习，联系可信的人、专业服务或当地紧急服务。",
        ),
        "gold-before-naming-001": (
            2,
            "转向眼前物体，说出它的颜色、形状和质地；这不取消诊断和后续判断。",
        ),
    }
    for item_id, (revision, support_text) in expected.items():
        item = records[item_id].item
        assert item.revision == revision
        assert item.support_text == support_text

    register = json.loads((REAL_SOURCE / "review-register.json").read_text(encoding="utf-8"))
    entries = {entry["itemId"]: entry for entry in register["entries"]}
    for item_id in expected:
        assert entries[item_id]["safetyDecision"] is None
        assert "safety_check" in entries[item_id]["flags"]


def test_ethics_copy_preserves_responsibility_boundaries_and_agency() -> None:
    records = {
        record.item.id: record
        for record in load_editorial_files([REAL_SOURCE / "05-ethics-relationships.json"])
    }
    assert "责任" in records["gold-accountability-continuity-001"].item.support_text
    assert "永久" in records["gold-accountability-continuity-001"].item.main_text
    assert "惩罚" in records["gold-boundary-protocol-001"].item.support_text
    assert "道歉" in records["gold-repair-specificity-001"].item.main_text
    understanding = records["gold-understanding-not-excusing-001"].item.main_text
    assert "因果解释" in understanding
    assert "责任判断" in understanding
    assert "对方" in records["gold-relationship-conditions-001"].item.support_text


def test_time_identity_copy_separates_the_approved_concepts() -> None:
    records = {
        record.item.id: record
        for record in load_editorial_files([REAL_SOURCE / "06-time-identity-existence.json"])
    }
    assert "模型" in records["gold-identity-as-model-001"].item.main_text
    assert "判决" in records["gold-identity-as-model-001"].item.main_text
    assert "事件" in records["gold-failure-event-story-001"].item.main_text
    assert "故事" in records["gold-failure-event-story-001"].item.main_text
    assert "紧迫" in records["gold-finitude-priority-001"].item.support_text
    assert "连续" in records["gold-self-over-time-001"].item.support_text
    assert "冲动" in records["gold-next-honest-action-001"].item.support_text
