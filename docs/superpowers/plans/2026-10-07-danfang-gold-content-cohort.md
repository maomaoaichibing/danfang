# Danfang Gold Content Cohort 01 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Produce an isolated, reviewable cohort of exactly 30 high-cognition text items for Danfang, with five items in each approved intellectual domain, verifiable primary-source structure for Buddhist material, honest empty human-review evidence, and deterministic review artifacts.

**Architecture:** Keep human-authored editorial JSON as the source of truth, validate the directory as a named cohort before compilation, and compile it into a local schema-v4 text-only review pack under `build/`. A typed review register stores per-item decisions separately from follow-up flags, while deterministic packet renderers expose every content layer to reviewers. No candidate is copied into Android assets, formal bundled content, release tooling, or cloud production.

**Tech Stack:** Python 3.11+, dataclasses, JSON, Markdown, pytest, existing `EditorialRecord`/v4 contract/compiler; Android repository is inspected only for asset isolation.

**Spec:** `docs/superpowers/specs/2026-10-07-danfang-gold-content-cohort-design.md`

## Global Constraints

- Create exactly 30 text candidates in six files, exactly five per file. This cohort contains no breathing, audio, video, or experience item.
- Every item starts as `editorial_review`, uses author `蛋房内容组`, has `cognitiveLoad` of `low` or `medium`, is random-safe, and has null editorial, safety, source, reviewer, and review-date evidence.
- Existing 12-item `content-v2-pilot` records are seeds for comparison, not pre-approved content. Reuse an idea only after re-editing it against this cohort’s constitution; never copy its missing source URL or its approval state.
- Keep exactly one cognitive turn per item. Product main text should normally be at most 48 Chinese characters; the instruction must be executable in tens of seconds; support text must prevent a specific misuse without becoming a general disclaimer.
- Do not use generic reassurance, personality diagnosis, guaranteed outcomes, spiritual bypassing, or Buddhist terms as authority shortcuts.
- The five Buddhist items must keep product copy, original text, stable citation, HTTPS source URL, rights, and modern explanation separate. Verify quotations against the authoritative CBETA page during implementation; automated structure tests do not constitute human source approval.
- Non-Buddhist items are marked as original synthesis and do not imply a primary source. They still require a concrete method rationale and specific risk notes.
- `review-register.json` is the only human decision workspace. `primaryDecision` is independent from `flags`; automated tooling must not fill either one.
- Candidate compilation must fail before output if total count, per-file quota, IDs, revision, author, method rationale, risk notes, cognitive load, status, source structure, or review-register coverage is invalid.
- Compiled review output is permitted only at `build/content-review/gold-cohort-01.v4.json`. It must not appear under `contracts/bundled`, `android-app/app/src/main/assets`, `android-app/app/src/debug/assets`, release bundles, cloud paths, or production manifests.
- Do not add a new Android build type or standalone review app. Later visual review uses the existing main app plus `localContentBaseUrl`, after the candidate and human review packet are ready.
- Do not install to a device, start a local server, upload, deploy, promote, or publish in this plan.

## Review Focus

- A well-formed sentence that merely comforts is still a content failure. Tests can catch banned patterns and structure, but the review packet must make intellectual value easy for a human to judge.
- An item must remain useful after its topic label is removed: it should introduce a distinction, model, causal relation, or observation operation that can be tested now.
- Source accuracy and interpretive restraint are separate. A correct quotation can still support an overreaching modern claim; the packet must show both layers together.
- Empty human evidence is correct at this stage. Any non-null approval field in source JSON or the initial register is a blocker.
- Review-register validation must detect missing, duplicated, or extra IDs, a mismatch between `sourceReviewRequired` and the actual source field, and nondeterministic generated reviewer views.

---

## Cohort Matrix

The implementation uses these stable IDs and editorial questions. Titles and final Chinese copy are authored during Tasks 2–4, but the mechanism represented by each row must not drift without updating the approved spec and tests.

| File | Stable ID | Mechanism to expose |
| --- | --- | --- |
| `01-buddhist-analysis.json` | `gold-dependent-second-order-001` | An interpretation becomes a condition in the next causal loop |
|  | `gold-nonself-process-001` | Separate a fixed self-claim into changing processes |
|  | `gold-emptiness-naming-001` | Distinguish a useful name from an intrinsic essence |
|  | `gold-impermanence-maintenance-001` | See stability as maintained change rather than freezing |
|  | `gold-second-arrow-001` | Distinguish first-order pain from added resistance/judgment |
| `02-epistemic-calibration.json` | `gold-falsifiable-forecast-001` | Turn catastrophe language into a testable forecast |
|  | `gold-safety-evidence-001` | Separate desire for certainty from evidence of safety |
|  | `gold-base-rate-001` | Reintroduce reference classes when one vivid case dominates |
|  | `gold-uncertainty-budget-001` | Assign uncertainty to the decision parts it actually affects |
|  | `gold-model-update-001` | Name evidence that would change the current model |
| `03-phenomenology-attention.json` | `gold-sensation-interpretation-001` | Separate bodily sensation from its explanation |
|  | `gold-attention-salience-001` | Notice that attention changes prominence, not necessarily frequency |
|  | `gold-experience-layers-001` | Separate event, sensation, interpretation, and impulse |
|  | `gold-before-naming-001` | Observe pre-label experience without denying later meaning |
|  | `gold-observer-language-001` | Shift from identity language to observation language |
| `04-systems-decisions.json` | `gold-feedback-loop-001` | Locate one reinforcing feedback edge |
|  | `gold-control-influence-observe-001` | Sort variables by control, influence, and observation |
|  | `gold-reversible-decision-001` | Match deliberation cost to reversibility |
|  | `gold-zero-risk-001` | Expose the hidden cost of demanding zero risk |
|  | `gold-time-horizon-001` | Separate immediate regulation from long-horizon choice |
| `05-ethics-relationships.json` | `gold-accountability-continuity-001` | Keep responsibility without turning it into permanent identity |
|  | `gold-boundary-protocol-001` | Translate a boundary from emotion into an observable protocol |
|  | `gold-repair-specificity-001` | Distinguish apology from a specific repair action |
|  | `gold-understanding-not-excusing-001` | Separate causal understanding from moral exemption |
|  | `gold-relationship-conditions-001` | Treat relationship quality as conditions and repeated actions |
| `06-time-identity-existence.json` | `gold-identity-as-model-001` | Treat identity as a revisable model, not a verdict |
|  | `gold-failure-event-story-001` | Separate an event from the autobiographical story built around it |
|  | `gold-finitude-priority-001` | Use finitude to clarify priority without urgency theater |
|  | `gold-self-over-time-001` | Distinguish continuity from sameness across time |
|  | `gold-next-honest-action-001` | Choose the next action that preserves contact with reality |

---

## File Structure

### Cohort validator and register

- Create `content-service/src/calm_content/gold_cohort.py`: fixed cohort manifest, source loading, structural/content gates, and isolated compiler entry point.
- Create `content-service/src/calm_content/review_register.py`: typed decisions/flags, register decoding/validation, and reader-review rendering.
- Modify `content-service/src/calm_content/editorial.py`: add optional editorial provenance without breaking older records.
- Modify `content-service/src/calm_content/compiler.py`: factor reusable v4 review encoding without changing existing experience-review defaults.
- Modify `content-service/src/calm_content/cli.py`: add `compile-gold-review` and `reader-review` commands.

### Candidate source and generated artifacts

- Create `content-source/gold-cohort-01/01-buddhist-analysis.json` through `06-time-identity-existence.json`.
- Create `content-source/gold-cohort-01/README.md` and `review-register.json` as human-edited sources.
- Create `content-source/gold-cohort-01/review-packet.md` and `reader-review.md` as deterministic generated artifacts.
- Generate, but do not commit as a source asset: `build/content-review/gold-cohort-01.v4.json`.

### Tests

- Create `content-service/tests/test_gold_cohort.py`: count, quotas, IDs, content constitution, source structure, and evidence state.
- Create `content-service/tests/test_review_register.py`: register parsing, decision/flag independence, coverage, and deterministic reader view.
- Create `content-service/tests/test_gold_cohort_compiler.py`: fail-closed compilation and pack wire contract.
- Create `content-service/tests/test_gold_cohort_isolation.py`: candidate and compiled-pack absence from production/Android assets.

---

### Task 1: Named cohort contract and fail-closed source validation

**Files:**
- Create: `content-service/src/calm_content/gold_cohort.py`
- Create: `content-service/tests/test_gold_cohort.py`
- Modify: `content-service/src/calm_content/editorial.py`
- Modify: `content-service/src/calm_content/compiler.py`

**Interfaces:**

```python
GOLD_COHORT_GROUPS: Mapping[str, tuple[str, ...]]
GOLD_COHORT_TOTAL = 30
GOLD_COHORT_AUTHOR = "蛋房内容组"

class EditorialProvenance(str, Enum):
    ORIGINAL_SYNTHESIS = "original_synthesis"
    PRIMARY_SOURCE_INTERPRETATION = "primary_source_interpretation"

@dataclass(frozen=True)
class GoldCohort:
    source_dir: Path
    records_by_file: Mapping[str, tuple[EditorialRecord, ...]]

    @property
    def records(self) -> tuple[EditorialRecord, ...]: ...

def load_gold_cohort(source_dir: Path) -> GoldCohort: ...
def validate_gold_cohort(cohort: GoldCohort) -> None: ...
```

**Required error codes:**

- `invalid_gold_total`, `invalid_gold_group`, `missing_gold_id`, `unexpected_gold_id`, `duplicate_gold_id`
- `invalid_gold_status`, `invalid_gold_revision`, `invalid_gold_author`, `invalid_gold_cognitive_load`, `invalid_gold_provenance`
- `missing_method_rationale`, `missing_risk_notes`, `invalid_gold_format`, `invalid_gold_random_safety`
- `invalid_gold_main_copy`, `invalid_gold_instruction`, `invalid_gold_support_copy`
- `invalid_gold_source`, `gold_source_url_not_https`, `gold_human_evidence_present`

- [ ] **Step 1: Write failing manifest tests** for the exact six filenames, the exact 30 IDs from the matrix, five records per group, stable flattened ID order, rejection of missing/extra files, and no ID overlap with the formal pack, `content-v2-pilot`, or `high-cognition-experience-pilot`.
- [ ] **Step 2: Write failing validator tests** using temporary editorial fixtures for every required error code, including source URL absence, non-null evidence, absent/invalid `provenance`, text longer than the defined main-copy bound, and non-text runtime content. Add a backward-compatibility assertion that existing editorial fixtures decode with `provenance=None`.
- [ ] **Step 3: Run `cd content-service && python3 -m pytest -q tests/test_gold_cohort.py`**; expect import/missing-symbol failures.
- [ ] **Step 4: Add `EditorialRecord.provenance: EditorialProvenance | None = None` and decode optional `provenance` in `compiler.py`, then implement `GoldCohort`, loader, and fail-closed validation** using existing `load_editorial_files`, `validate_editorial`, contract decoding, and language linting. Do not duplicate the production decoder; gold validation requires `primary_source_interpretation` when a source is present and `original_synthesis` otherwise.
- [ ] **Step 5: Keep content-quality checks explainable** through named constants for copy length and banned generic/diagnostic/absolute phrases. Structural validation may block known anti-patterns but may not claim intellectual quality is approved.
- [ ] **Step 6: Re-run the focused test**; expect all temporary-fixture cases to pass while the real-source test remains absent until Task 2.
- [ ] **Step 7: Commit only Task 1 paths** with `git commit -m "feat: define gold cohort contract"`.

### Task 2: Author Buddhist analysis and epistemic calibration groups

**Files:**
- Create: `content-source/gold-cohort-01/01-buddhist-analysis.json`
- Create: `content-source/gold-cohort-01/02-epistemic-calibration.json`
- Modify: `content-service/tests/test_gold_cohort.py`

- [ ] **Step 1: Add failing real-source tests** requiring both files, their ten exact IDs, five items per file, all initial evidence null, and exactly five sourced items in the Buddhist file.
- [ ] **Step 2: Add source-layer tests** requiring nonidentical product/original/modern text, stable CBETA citation, `https://cbetaonline.dila.edu.tw/` URL, public-domain rights, and source review still null.
- [ ] **Step 3: Run `cd content-service && python3 -m pytest -q tests/test_gold_cohort.py -k 'buddhist or epistemic or first_two'`**; expect missing-source failures.
- [ ] **Step 4: Verify the five primary passages against CBETA before writing them**. Record only a quotation, work title, Taisho/volume/line locator, and page URL actually inspected. If a planned mechanism lacks a defensible primary passage, revise the product mechanism or replace the passage; do not fabricate a locator.
- [ ] **Step 5: Author the five Buddhist items** from the matrix. Each item must make one analytical distinction, include a sub-minute observation/action, and explicitly prevent the relevant bypass: facts, responsibility, boundaries, medical judgment, and real risk remain intact.
- [ ] **Step 6: Author the five epistemic items** as original synthesis. Every instruction must name an observable operation such as writing a forecast, reference class, update condition, or uncertainty-bearing variable; avoid generic “think rationally” copy.
- [ ] **Step 7: Run the full cohort test file**. Expect the first ten records to pass; tests for remaining four files may still be skipped only through explicit per-task fixtures, never by weakening the final 30-item contract.
- [ ] **Step 8: Commit only the two source files and their focused test additions** with `git commit -m "content: add Buddhist and epistemic gold candidates"`.

### Task 3: Author phenomenology and systems/decision groups

**Files:**
- Create: `content-source/gold-cohort-01/03-phenomenology-attention.json`
- Create: `content-source/gold-cohort-01/04-systems-decisions.json`
- Modify: `content-service/tests/test_gold_cohort.py`

- [ ] **Step 1: Add failing tests** for the ten exact IDs, five-per-file quota, original-synthesis marking, no source object, and diversity across states/methods/palette/visual anchors.
- [ ] **Step 2: Add targeted anti-collapse assertions**: phenomenology instructions must distinguish at least two experience layers; systems instructions must name a variable, edge, bucket, reversibility, risk cost, or time horizon rather than only asking the user to calm down.
- [ ] **Step 3: Run `cd content-service && python3 -m pytest -q tests/test_gold_cohort.py -k 'phenomenology or systems or middle_two'`**; expect missing-file failures.
- [ ] **Step 4: Author the five phenomenology items**. Keep observation pre-conceptual only for the duration of the exercise; support copy must restore the legitimacy of later meaning, diagnosis, and action where relevant.
- [ ] **Step 5: Author the five systems/decision items**. Use concrete sorting or modeling actions that can be done without a worksheet; do not imply that systems thinking removes values, uncertainty, or irreversible harm.
- [ ] **Step 6: Run the full cohort test file** and inspect the ten new items line by line for accidental repeated sentence frames.
- [ ] **Step 7: Commit only Task 3 paths** with `git commit -m "content: add phenomenology and systems gold candidates"`.

### Task 4: Author ethics/relationships and time/identity/existence groups

**Files:**
- Create: `content-source/gold-cohort-01/05-ethics-relationships.json`
- Create: `content-source/gold-cohort-01/06-time-identity-existence.json`
- Modify: `content-service/tests/test_gold_cohort.py`

- [ ] **Step 1: Add failing tests** for the final ten exact IDs, five-per-file quota, original-synthesis marking, and the full-cohort total of 30 with six groups of five.
- [ ] **Step 2: Add focused safety assertions** that copy does not equate understanding with excusing, responsibility with permanent identity, finitude with urgency, boundaries with punishment, or identity flexibility with absence of continuity.
- [ ] **Step 3: Run `cd content-service && python3 -m pytest -q tests/test_gold_cohort.py`**; expect missing-file/full-quota failures.
- [ ] **Step 4: Author the five ethics/relationship items** with observable actions: specify a repair, operationalize a boundary, or separate causal explanation from permission. Preserve the other person’s agency and safety.
- [ ] **Step 5: Author the five time/identity/existence items** with precise distinctions between event/story, model/verdict, continuity/sameness, finitude/urgency, and honesty/impulsivity.
- [ ] **Step 6: Run the full cohort test**; expect exactly 30 valid records and zero source, evidence, lint, or quota failures.
- [ ] **Step 7: Perform a blind de-label review**: temporarily list only each item’s main/instruction/support copy, verify that each still yields a distinct cognitive operation, and record any rewrite in the source before committing.
- [ ] **Step 8: Commit only Task 4 paths** with `git commit -m "content: complete gold cohort candidates"`.

### Task 5: Typed review register and deterministic reviewer views

**Files:**
- Create: `content-service/src/calm_content/review_register.py`
- Create: `content-service/tests/test_review_register.py`
- Create: `content-source/gold-cohort-01/review-register.json`
- Create: `content-source/gold-cohort-01/README.md`
- Create: `content-source/gold-cohort-01/review-packet.md`
- Create: `content-source/gold-cohort-01/reader-review.md`
- Modify: `content-service/src/calm_content/cli.py`

**Interfaces:**

```python
class PrimaryDecision(str, Enum):
    KEEP = "keep"
    REVISE = "revise"
    REMOVE = "remove"

class ReviewFlag(str, Enum):
    SOURCE_CHECK = "source_check"
    SAFETY_CHECK = "safety_check"
    AUDIO_LATER = "audio_later"

@dataclass(frozen=True)
class ReviewRegisterEntry:
    item_id: str
    source_file: str
    source_review_required: bool
    primary_decision: PrimaryDecision | None
    flags: tuple[ReviewFlag, ...]
    safety_decision: str | None
    source_decision: str | None
    reviewer_role: str | None
    review_date: datetime | None
    note: str | None

@dataclass(frozen=True)
class ReviewRegister:
    schema_version: int
    library_revision: str
    gate_status: str
    entries: tuple[ReviewRegisterEntry, ...]

def load_review_register(path: Path) -> ReviewRegister: ...
def validate_review_register(register: ReviewRegister, cohort: GoldCohort) -> None: ...
def render_reader_review(cohort: GoldCohort, register: ReviewRegister) -> bytes: ...
```

**CLI contract:**

```text
python3 -m calm_content.cli reader-review SOURCE_DIR \
  --register SOURCE_DIR/review-register.json \
  --output SOURCE_DIR/reader-review.md
```

- [ ] **Step 1: Write failing register tests** for exact 30-ID coverage, no duplicates/extras, source-file match, source-review requirement match, valid primary decisions, independent multi-select flags, timezone-aware dates, and initial all-null decisions/evidence with empty flags.
- [ ] **Step 2: Write failing rendering tests** requiring six group sections, stable item order, main/instruction/support copy, method rationale, risk notes, source layers, and visibly separate fields for primary decision, flags, safety, source, reviewer, date, and note.
- [ ] **Step 3: Run `cd content-service && python3 -m pytest -q tests/test_review_register.py`**; expect missing-module failures.
- [ ] **Step 4: Implement strict typed decoding and validation**. Reject unknown keys and unknown decision/flag values; do not coerce blank strings into approvals.
- [ ] **Step 5: Implement the `reader-review` CLI and deterministic renderer**. Keep existing `review-packet` behavior backward compatible; use it to regenerate `review-packet.md` from cohort records.
- [ ] **Step 6: Create the initial register and README**. All `primaryDecision`, safety/source decisions, reviewer/date/note fields are null and all flags are empty. README documents regeneration commands and the proof boundary.
- [ ] **Step 7: Generate both Markdown artifacts twice and compare bytes**. Do not hand-edit either generated file.
- [ ] **Step 8: Run register tests plus existing compiler tests**; expect zero failures.
- [ ] **Step 9: Commit only Task 5 paths** with `git commit -m "feat: add gold cohort review workflow"`.

### Task 6: Isolated text-only v4 compilation and leakage guards

**Files:**
- Modify: `content-service/src/calm_content/compiler.py`
- Modify: `content-service/src/calm_content/gold_cohort.py`
- Modify: `content-service/src/calm_content/cli.py`
- Create: `content-service/tests/test_gold_cohort_compiler.py`
- Create: `content-service/tests/test_gold_cohort_isolation.py`
- Generate only: `build/content-review/gold-cohort-01.v4.json`

**Interfaces:**

```python
def compile_gold_review_v4(
    cohort: GoldCohort,
    register: ReviewRegister,
    *,
    content_version: str,
    pack_id: str,
    generated_at: datetime,
) -> bytes: ...
```

```text
python3 -m calm_content.cli compile-gold-review SOURCE_DIR \
  --register SOURCE_DIR/review-register.json \
  --output build/content-review/gold-cohort-01.v4.json \
  --content-version 2026.10.07.gold01 \
  --pack-id danfang-gold-cohort-01 \
  --generated-at 2026-10-07T12:00:00+08:00
```

- [ ] **Step 1: Write failing compiler tests** for exact 30 IDs, schema version 4, text weight 100 with all other format weights 0, min/max daily pool 3/7, `avoidSingleFormat=false`, deterministic bytes, and no editorial/register metadata in runtime output.
- [ ] **Step 2: Write failing fail-closed tests** for each cohort/register blocker: count, quota, missing ID, non-null false approval, invalid status/evidence/source, and output path outside `build/content-review`.
- [ ] **Step 3: Write failing isolation tests** that search `contracts/bundled`, Android `main`/`debug` assets, release-bundle inputs, and production manifest references for the cohort pack name and all 30 IDs. Existing unrelated review assets are not deleted by this task.
- [ ] **Step 4: Run `cd content-service && python3 -m pytest -q tests/test_gold_cohort_compiler.py tests/test_gold_cohort_isolation.py`**; expect missing compiler/command failures.
- [ ] **Step 5: Refactor existing v4 pack assembly into a private configurable helper** while preserving byte-for-byte output for the existing `compile_review_v4` tests. Add `compile_gold_review_v4` only after cohort and register validation succeeds.
- [ ] **Step 6: Add `compile-gold-review` with an output-path guard** based on the resolved repository `build/content-review` directory. Create parent directories, write atomically, and never call release, upload, or asset-copy functions.
- [ ] **Step 7: Generate `build/content-review/gold-cohort-01.v4.json` and decode it through the existing contract**. Confirm 30 text items and no other formats.
- [ ] **Step 8: Run the focused compiler/isolation tests plus `tests/test_review_compiler_v4.py` and `tests/test_release_bundle.py`**; expect zero failures and no drift in the existing experience-review compiler.
- [ ] **Step 9: Commit only source/test/CLI/compiler changes; do not commit the generated `build/` artifact unless repository policy explicitly tracks build outputs** with `git commit -m "feat: compile isolated gold content review pack"`.

### Task 7: Full content verification and editorial handoff

**Files:**
- No planned product-file changes. Correct source/generated artifacts only if verification reveals a concrete defect.

- [ ] **Step 1: Run the complete Python suite**: `cd content-service && python3 -m pytest -q`; record the exact pass/fail count.
- [ ] **Step 2: Regenerate `review-packet.md`, `reader-review.md`, and the build review pack twice** and compare each pair byte-for-byte.
- [ ] **Step 3: Run the existing Android v4 contract boundary** with `cd android-app && ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew :app:testDebugUnitTest --tests '*ContentContractV4Test' --tests '*ContentValidatorV4Test'`; expect zero failures. This proves only that the main app still accepts the schema family used by the isolated pack, not that the cohort was rendered on a device.
- [ ] **Step 4: Run the formal catalog audit plan’s command if that plan is already implemented**. Keep its findings separate from this cohort’s validation; absence of the audit implementation does not justify weakening cohort tests.
- [ ] **Step 5: Run `git diff --check`, inspect `git status --short`, and stage only files listed by this plan**. Preserve all pre-existing dirty Android, media, contract, and ops changes.
- [ ] **Step 6: Re-read the approved spec sections 6, 7, 10, 11, 12, and 13**. Map every completion criterion to a concrete test, source file, or generated artifact.
- [ ] **Step 7: Perform a human-facing packet spot check** across all six groups: verify typography-independent readability, one-operation scope, risk boundaries, no repeated generic consolation, and correct source-layer presentation. This is author QA, not the named human editorial/source approval recorded in the register.
- [ ] **Step 8: Report proof rungs separately**: source/code, automated tests, generated review pack, human editorial decision, source review, app runtime, simulator/device, cloud, production activation, and store release.
- [ ] **Step 9: Stop before local-server injection, Android build/install, device review, audio generation, cloud upload, production merge, or publication**. Ask for explicit next-stage approval after the user reviews the two Markdown artifacts.

---

## Final Verification Commands

```bash
cd /Users/zhangxiaohei/Documents/Codex/2026-09-27/new-chat/.worktrees/danfang-content-v2-diagnostic/content-service
python3 -m pytest -q

cd ..
PYTHONPATH=content-service/src python3 -m calm_content.cli review-packet \
  content-source/gold-cohort-01 \
  --output content-source/gold-cohort-01/review-packet.md

PYTHONPATH=content-service/src python3 -m calm_content.cli reader-review \
  content-source/gold-cohort-01 \
  --register content-source/gold-cohort-01/review-register.json \
  --output content-source/gold-cohort-01/reader-review.md

PYTHONPATH=content-service/src python3 -m calm_content.cli compile-gold-review \
  content-source/gold-cohort-01 \
  --register content-source/gold-cohort-01/review-register.json \
  --output build/content-review/gold-cohort-01.v4.json \
  --content-version 2026.10.07.gold01 \
  --pack-id danfang-gold-cohort-01 \
  --generated-at 2026-10-07T12:00:00+08:00

cd android-app
ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew \
  :app:testDebugUnitTest \
  --tests '*ContentContractV4Test' \
  --tests '*ContentValidatorV4Test'

cd ..
git diff --check
git status --short
```

Expected local result: exactly 30 structurally valid and isolated text candidates; six groups of five; initial human evidence remains empty; review Markdown and v4 build output regenerate byte-identically; no candidate appears in formal or Android source assets. This does not prove human content acceptance, source-review approval, app runtime quality, device acceptance, cloud publication, or production release.
