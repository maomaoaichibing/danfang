# Danfang Content System V2 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build the version-2 Danfang content pipeline, method-level selector, five Android presentation templates, low-emphasis help/source affordances, and a reviewable 60-item editorial library without claiming unperformed human safety review, device acceptance, cloud deployment, or publication.

**Architecture:** Keep the existing local-first `active -> previous -> bundled` update path and introduce a schema-v2 runtime model that separates `method` from `template`. Authoring records live outside the runtime pack, pass automated and human review gates, and compile into an immutable runtime pack; Android adapts schema-v1 fallback content into the same internal model and selects method first, then item.

**Tech Stack:** Python 3.11+ standard library and pytest 9; Kotlin 2.3.21; Jetpack Compose BOM 2025.06.01; Android minSdk 26 / targetSdk 36 / compileSdk 36; Java 17; Kotlin Serialization; OkHttp; DataStore.

**Spec:** `docs/superpowers/specs/2026-09-28-danfang-content-system-design.md`

## Global Constraints

- Every meaningful open shows exactly one item; cold launch or a return after at least ten minutes selects again, while a shorter interruption preserves the current item.
- Do not add next, change-item, swipe browsing, favorite, history, completion, streak, score, account, free-text input, diagnosis, AI chat, analytics upload, or cloud profile features.
- Only items with `randomSafe=true`, `enabled=true`, a current validity window, and a supported template may enter the random pool.
- Selection is method-first, then uniform within the chosen method; exclude the previous item whenever more than one eligible item exists globally.
- Preserve background activation semantics: a downloaded pack never changes the item already visible in the current session.
- Preserve `active -> previous -> bundled` fallback and schema-v1 bundled compatibility, including Android 12 parsing of UTC `+00:00` timestamps.
- Schema v2 has exactly eight methods and five templates defined by the spec; unknown templates stay inert.
- Main text hard limit is 48 Chinese characters; each item presents one action; breathing has no hold phase, forced deep breath, or rapid cycle.
- The optional source affordance and the persistent `需要更多帮助` affordance never trigger reselection.
- The help copy ships offline and includes non-medical scope, `12356`, and imminent-danger routing.
- Keep JDK 17 and the existing Android dependency versions; do not introduce navigation, Room, Hilt, WorkManager, or a CMS.
- The first content library contains exactly 60 items with method counts `10/10/8/8/8/6/6/4`.
- Drafting and automated checks do not prove human safety or source review. Do not compile an item into the production candidate until its explicit review status is `ready` with reviewer evidence.
- This plan stops at local files, tests, build, local service, and Android emulator evidence. Do not use the physical phone, deploy to cloud, submit to a store, or publish remotely.

## Review Focus

- A malformed v2 pack must be rejected before activation; an unknown template stays inert and cannot satisfy eligibility, while the current local pack and current on-screen item remain unchanged; pin this in Tasks 1, 4, and 10.
- A schema-v1 pack containing Android-12-compatible `+00:00` timestamps must still decode, validate, and render after the internal v2 migration; pin this in Tasks 3 and 4.
- A non-ready editorial record, a `randomSafe=false` record, or a source with missing citation/rights must never enter the compiled 60-item runtime pack; pin this in Tasks 2 and 9.
- Large text, a 320x480 viewport, TalkBack order, reduced motion, and a short landscape viewport must retain the one-item experience across all five templates; pin this in Tasks 6, 7, and 8.
- Opening/dismissing `原文` or `需要更多帮助`, and receiving a valid background update while either sheet is open, must preserve the same current item ID; pin this in Tasks 6, 8, and 10.

---

## File Structure

### Canonical and editorial content

- `contracts/fixtures/pack.v2.json`: small canonical runtime fixture covering all methods and templates.
- `contracts/fixtures/invalid/*.v2.json`: focused malformed fixtures for method weights, review-independent runtime fields, source data, templates, and safety flags.
- `contracts/bundled/initial-pack.v2.json`: generated runtime pack; create only after the Task 9 human review gate is satisfied.
- `content-source/v2/01-breathing.json` through `08-eastern-thought.json`: editable records grouped by method.
- `content-source/v2/review-register.json`: reviewer role, item revision, decision, date, and source/safety notes; no secrets or personal health information.
- `content-source/v2/README.md`: authoring rules, review state machine, and compile command.
- `content-source/v2/review-packet.md`: human-readable list of all 60 items for editorial, safety, and source review.

### Content service

- `content-service/src/calm_content/contract.py`: decode schema v1/v2 runtime packs into explicit data classes.
- `content-service/src/calm_content/validation.py`: runtime semantic validation for methods, templates, weights, copy, timing, source, and eligibility.
- `content-service/src/calm_content/editorial.py`: decode and validate authoring records plus review decisions.
- `content-service/src/calm_content/language_lint.py`: deterministic wording, length, single-action, and breathing-boundary checks.
- `content-service/src/calm_content/compiler.py`: compile only ready records into stable v2 runtime JSON.
- `content-service/src/calm_content/cli.py`: `validate`, `compile`, `review-packet`, `publish`, and `serve` entry points.
- `content-service/src/calm_content/publication.py`: publish v1/v2 immutable packs with a compatible manifest.
- `content-service/tests/test_contract_v2.py`, `test_editorial.py`, `test_compiler.py`, `test_initial_pack_v2.py`: focused v2 tests.

### Android model, selection, and presentation

- `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentModels.kt`: internal method/template model shared by v1 adapter and v2.
- `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentDecoder.kt`: schema dispatch and v1-to-v2 adaptation.
- `android-app/app/src/main/java/com/example/calmmoment/core/validation/ContentValidator.kt`: Android parity validation.
- `android-app/app/src/main/java/com/example/calmmoment/domain/selection/RandomSelector.kt`: method-first selection.
- `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentFrame.kt`: shared layout, help action, and sheet state.
- `android-app/app/src/main/java/com/example/calmmoment/feature/moment/VisualAnchor.kt`: app-owned anchor IDs and static/reduced-motion rendering contract.
- `android-app/app/src/main/java/com/example/calmmoment/feature/help/HelpSheet.kt`: offline support guidance.
- `android-app/app/src/main/java/com/example/calmmoment/feature/grounding/SensoryFocusMoment.kt`: sensory and micro-action template.
- `android-app/app/src/main/java/com/example/calmmoment/feature/body/BodyReleaseMoment.kt`: body-release template.
- `android-app/app/src/main/java/com/example/calmmoment/feature/wisdom/WisdomMoment.kt`: wisdom template with optional source.
- Existing `BreathingMoment.kt`, `ReflectionMoment.kt`, `OriginalTextSheet.kt`, `MomentScreen.kt`, and `RendererRegistry.kt`: adapt to the unified model and shell.

---

### Task 1: Define and validate the schema-v2 runtime contract in Python

**Files:**
- Modify: `content-service/src/calm_content/contract.py`
- Modify: `content-service/src/calm_content/validation.py`
- Create: `content-service/tests/test_contract_v2.py`
- Create: `contracts/fixtures/pack.v2.json`
- Create: `contracts/fixtures/invalid/unknown-template.v2.json`
- Create: `contracts/fixtures/invalid/invalid-method-weights.v2.json`
- Create: `contracts/fixtures/invalid/random-unsafe-only.v2.json`

**Interfaces:**
- Produces: `ContentMethod`, `MomentTemplate`, `MethodWeights`, `RuntimeContentItem`, `RuntimeBreathingItem`, `RuntimeGuidedItem`, and `ContentPack` in `contract.py`.
- Produces: `decode_pack(raw: bytes) -> ContentPack` accepting schema 1 and 2.
- Produces: `validate_pack(pack: ContentPack, expected_version: str | None, app_version: int, now: datetime) -> None` with v1/v2 parity.
- Consumes: existing `ContractError`, `decode_manifest`, timestamp normalization, palette/rights rules.

- [ ] **Step 1: Write failing schema-v2 decode tests**

```python
def test_v2_decodes_all_eight_methods_and_five_templates():
    pack = decode_pack(fixture("pack.v2.json"))
    assert set(pack.method_weights) == EXPECTED_METHODS
    assert {item.template for item in pack.items} == EXPECTED_TEMPLATES
    assert all(item.random_safe for item in pack.items)

def test_v1_still_decodes_into_internal_runtime_model():
    pack = decode_pack(fixture("pack.v1.json"))
    assert pack.schema_version == 1
    assert {item.template for item in pack.items} <= {BREATH_ORB, REFLECTION}
```

- [ ] **Step 2: Run the focused tests and verify they fail**

Run: `cd content-service && python3 -m pytest tests/test_contract_v2.py -q`
Expected: FAIL because schema-v2 model and fixture support do not exist.

- [ ] **Step 3: Add the exact schema-v2 wire enums and decoder**

Use the eight method names and five template names verbatim from the spec. `RuntimeGuidedItem` has `main_text`, `instruction_text`, optional `support_text`, optional `Source`, and `visual_anchor_id`; `RuntimeBreathingItem` adds `inhale_seconds`, `exhale_seconds`, `inhale_text`, `exhale_text`, and `cycles`. Adapt v1 breathing/reflection records to the unified internal fields without changing their visible copy.

- [ ] **Step 4: Write failing semantic-validation tests**

Assert these codes and paths: `unsupported_template`, `invalid_method_weights`, `no_random_safe_items`, `main_text_too_long`, `incomplete_source`, `invalid_breathing_duration`, `invalid_cycles`, and `duplicate_item_id`. Include a pack containing one unsupported item plus supported eligible items and require the service validator to reject the publication candidate.

- [ ] **Step 5: Implement v2 validation with exact allowlists and bounds**

Method weights are finite, non-negative, and sum to `1.0`; a positive method weight requires at least one eligible item. `durationSeconds` is `10..300`, breathing inhale is `3..6`, exhale is `4..8` and not shorter than inhale, cycles are `1..12`, and runtime source fields are all-or-none.

- [ ] **Step 6: Run contract and legacy tests**

Run: `cd content-service && python3 -m pytest tests/test_contract_v2.py tests/test_validation.py tests/test_initial_pack.py -q`
Expected: PASS, including legacy v1 tests.

- [ ] **Step 7: Commit**

```bash
git add content-service/src/calm_content/contract.py content-service/src/calm_content/validation.py content-service/tests/test_contract_v2.py contracts/fixtures
git commit -m "feat(content): define runtime contract v2"
```

### Task 2: Add editorial records, deterministic lint, and the ready-only compiler

**Files:**
- Create: `content-service/src/calm_content/editorial.py`
- Create: `content-service/src/calm_content/language_lint.py`
- Create: `content-service/src/calm_content/compiler.py`
- Modify: `content-service/src/calm_content/cli.py`
- Create: `content-service/tests/test_editorial.py`
- Create: `content-service/tests/test_compiler.py`
- Create: `contracts/fixtures/editorial.v2.json`

**Interfaces:**
- Consumes: Task 1 runtime types and `validate_pack`.
- Produces: `EditorialStatus` values `draft`, `editorial_review`, `safety_review`, `ready`, `published`, `withdrawn`.
- Produces: `load_editorial_files(paths: Sequence[Path]) -> list[EditorialRecord]`.
- Produces: `lint_record(record: EditorialRecord) -> tuple[LintFinding, ...]`.
- Produces: `compile_ready(records: Sequence[EditorialRecord], content_version: str, method_weights: Mapping[ContentMethod, float]) -> bytes`.
- Produces CLI: `calm_content.cli compile SOURCE_DIR --output PATH --content-version VERSION` and `review-packet SOURCE_DIR --output PATH`.

- [ ] **Step 1: Write failing editorial state and review-evidence tests**

```python
def test_only_ready_records_are_compilable():
    records = [record("ready"), record("draft"), record("withdrawn")]
    with pytest.raises(ContractError, match="non_ready_record"):
        compile_ready(records, VERSION, WEIGHTS)

def test_ready_requires_editorial_safety_and_source_decisions():
    record = ready_record(review_evidence={})
    assert validate_editorial(record).code == "missing_review_evidence"
```

- [ ] **Step 2: Run and verify failure**

Run: `cd content-service && python3 -m pytest tests/test_editorial.py tests/test_compiler.py -q`
Expected: FAIL because the authoring pipeline does not exist.

- [ ] **Step 3: Implement authoring models and review register validation**

Keep review metadata out of runtime JSON. Require item ID, revision, status, method rationale, risk notes, editorial decision, safety decision, reviewer role, review date, and source decision when `source` exists. Never store credentials, user data, or health histories.

- [ ] **Step 4: Add deterministic language lint tests and implementation**

Test exact findings for over-length text, empty action, multiple numbered actions, prohibited promises (`治愈`, `保证`, `消除焦虑`), coercive language (`必须`, `你应该`), breathing text without a comfort/stop boundary, and source paraphrase presented as original. Findings block `ready`; the tool reports them but does not rewrite copy.

- [ ] **Step 5: Implement stable compilation and review-packet generation**

Sort runtime records by `(method wire name, id)`, serialize UTF-8 with stable keys and trailing newline, validate the compiled bytes by decoding them again, and fail if any supplied record is not `ready` rather than silently omitting it.

- [ ] **Step 6: Add CLI tests and run the focused suite**

Run: `cd content-service && python3 -m pytest tests/test_editorial.py tests/test_compiler.py -q`
Expected: PASS; two compiles of identical input produce identical bytes.

- [ ] **Step 7: Commit**

```bash
git add content-service/src/calm_content content-service/tests/test_editorial.py content-service/tests/test_compiler.py contracts/fixtures/editorial.v2.json
git commit -m "feat(content): add reviewed editorial compiler"
```

### Task 3: Migrate Android to the unified v2 model with v1 fallback

**Files:**
- Modify: `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentModels.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentDecoder.kt`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/core/ContentContractTest.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/core/ContentContractV2Test.kt`

**Interfaces:**
- Consumes: Task 1 `contracts/fixtures/pack.v2.json` and canonical wire names.
- Produces: Kotlin `ContentMethod`, `MomentTemplate`, `MethodWeights`, unified `ContentItem`, `BreathingItem`, `GuidedItem`, `Source.modernNote`, and `UnsupportedItem`.
- Produces: `ContentDecoder.decodePack(bytes: ByteArray): ContentPack` with schema dispatch.
- Produces: exact Kotlin enum wire mappings used by `MomentCoordinator.SUPPORTED_TEMPLATES` in Task 5.

- [ ] **Step 1: Write failing Android v2 decoder tests**

Assert all eight methods and five templates decode, `states`, `revision`, `durationSeconds`, `randomSafe`, `visualAnchorId`, and `modernNote` retain their wire values, and unknown templates become `UnsupportedItem` without interpreting their payload.

- [ ] **Step 2: Add the Android-12 legacy regression test**

```kotlin
@Test fun `v1 plus zero zero timestamp still decodes after v2 migration`() {
    val pack = ContentDecoder.decodePack(v1BytesWithPlusZeroOffset)
    assertEquals(1, pack.schemaVersion)
    assertTrue(pack.items.isNotEmpty())
}
```

- [ ] **Step 3: Run tests and verify failure**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*ContentContract*'`
Expected: FAIL because v2 fields and fixtures are unsupported.

- [ ] **Step 4: Implement the unified model and schema-dispatch decoder**

Use `decodeV1Pack` as an explicit adapter and `decodeV2Pack` as the canonical path. Preserve `+00:00 -> Z` normalization. Map v1 breathing to `BREATHING/BREATH_ORB` and v1 reflection to `COGNITIVE_CALIBRATION/REFLECTION`, with `randomSafe=true`, without altering source or displayed strings.

- [ ] **Step 5: Run Android contract tests**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*ContentContract*'`
Expected: PASS for v1 and v2.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/core/model android-app/app/src/test/java/com/example/calmmoment/core
git commit -m "feat(android): decode content contract v2"
```

### Task 4: Enforce Android v2 validation and safe update fallback

**Files:**
- Modify: `android-app/app/src/main/java/com/example/calmmoment/core/validation/ContentValidator.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/data/content/ContentRepository.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/data/content/ContentUpdater.kt`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/data/content/ContentRepositoryTest.kt`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/data/content/ContentUpdaterTest.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/core/ContentValidatorV2Test.kt`

**Interfaces:**
- Consumes: Task 3 unified model.
- Produces: `ContentValidator.validatePack(...)` error parity with Python for v2.
- Preserves: `UpdateResult.Activated`, `Rejected`, `Incompatible`, and repository origin order.

- [ ] **Step 1: Write failing validator parity tests**

For every Task 1 invalid v2 fixture, decode then assert the same primary error code in Kotlin as Python. Add explicit assertions that `randomSafe=false` only is `no_random_safe_items`, positive empty method weights fail, and an unsupported template never counts as eligible.

- [ ] **Step 2: Write failing update and fallback regressions**

Assert a digest-valid but semantically invalid v2 candidate returns `Rejected(code)`, leaves active bytes unchanged, keeps previous bytes, and cannot change `MomentCoordinator.currentItem`. Assert a valid v1 active pack still loads on app version 2.

- [ ] **Step 3: Run the focused tests and verify failure**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*ContentValidatorV2Test' --tests '*ContentRepositoryTest' --tests '*ContentUpdaterTest'`
Expected: FAIL on missing v2 validation.

- [ ] **Step 4: Implement validator parity and compatibility checks**

Keep validation pure. Reject the whole candidate if any supported item is malformed; unknown templates remain inert only on the client and do not satisfy eligibility. Do not alter atomic promotion or fallback order.

- [ ] **Step 5: Run the focused tests**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*ContentValidatorV2Test' --tests '*ContentRepositoryTest' --tests '*ContentUpdaterTest'`
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/core/validation android-app/app/src/main/java/com/example/calmmoment/data/content android-app/app/src/test/java/com/example/calmmoment
git commit -m "feat(android): validate and recover v2 content"
```

### Task 5: Replace type-first random selection with method-first selection

**Files:**
- Modify: `android-app/app/src/main/java/com/example/calmmoment/domain/selection/ContentSelector.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/domain/selection/RandomSelector.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentCoordinator.kt`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/domain/RandomSelectorTest.kt`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/feature/moment/MomentCoordinatorTest.kt`

**Interfaces:**
- Consumes: `ContentPack.methodWeights`, `ContentItem.method`, `template`, `randomSafe` from Task 3.
- Produces: `ContentSelector.select(pack: ContentPack, supportedTemplates: Set<MomentTemplate>, previousItemId: String?): ContentItem`.
- Preserves: injected `RandomSource`, session persistence, and ten-minute `SessionGate` behavior.

- [ ] **Step 1: Rewrite selector tests to express method-first behavior**

Cover weight boundaries, uniform index within a method, global previous-item exclusion, single global item repeat, empty-bucket renormalization, `randomSafe=false`, disabled, future, expired, and unsupported-template filtering.

- [ ] **Step 2: Run and verify failure**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*RandomSelectorTest' --tests '*MomentCoordinatorTest'`
Expected: FAIL because selector still uses breathing/reflection type weights.

- [ ] **Step 3: Implement method-first selection**

Build the globally eligible list, exclude `previousItemId` before grouping when its size is greater than one, keep only non-empty weighted method buckets, normalize their remaining weights, select a method using one `nextDouble()`, then choose uniformly with one `nextInt(bound)`.

- [ ] **Step 4: Add deterministic statistical-boundary tests, not probabilistic tests**

Use `QueueRandomSource` inputs at exact cumulative boundaries and assert IDs. Do not add flaky frequency tests.

- [ ] **Step 5: Run selector and coordinator suites**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*RandomSelectorTest' --tests '*MomentCoordinatorTest' --tests '*SessionGateTest'`
Expected: PASS; session behavior is unchanged.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/domain/selection android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentCoordinator.kt android-app/app/src/test/java/com/example/calmmoment
git commit -m "feat(android): select content by method"
```

### Task 6: Add the shared moment frame and offline help sheet

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentFrame.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/help/HelpSheet.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentScreen.kt`
- Modify: `android-app/app/src/main/res/values/strings.xml`
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/feature/help/HelpSheetTest.kt`
- Modify: `android-app/app/src/androidTest/java/com/example/calmmoment/MomentAppTest.kt`

**Interfaces:**
- Produces: `@Composable MomentFrame(itemId: String, paletteId: String, content: @Composable () -> Unit)`.
- Produces: `@Composable HelpSheet(onDismiss: () -> Unit)` using only bundled strings.
- Consumes: child renderers from Tasks 7 and 8 through `MomentScreen`.

- [ ] **Step 1: Write failing help affordance tests**

Assert `需要更多帮助` exists once with a minimum 48dp touch target, opens a sheet containing the non-medical statement, `12356`, persistent-impact guidance, and imminent-danger routing, and dismisses via close action and system Back without changing `itemId`.

- [ ] **Step 2: Add large-text and small-viewport tests**

At font scale `1.3` and 320x480, assert the primary content and help action remain reachable. The main moment must not become a feed; only the help sheet may scroll if needed.

- [ ] **Step 3: Run and verify failure**

Run: `cd android-app && ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.feature.help.HelpSheetTest,com.example.calmmoment.MomentAppTest`
Expected: FAIL because the help shell does not exist.

- [ ] **Step 4: Implement the shared frame and help sheet**

Keep the action visually quiet but accessible. Store sheet visibility with `remember(itemId)` so opening or closing it cannot trigger selection. Do not add phone-call permission or an automatic dial action.

- [ ] **Step 5: Run the focused instrumented tests**

Run the Step 3 command.
Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/feature/moment android-app/app/src/main/java/com/example/calmmoment/feature/help android-app/app/src/main/res/values/strings.xml android-app/app/src/androidTest
git commit -m "feat(android): add offline support affordance"
```

### Task 7: Implement breath, sensory-focus, and body-release templates

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/VisualAnchor.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/breathing/BreathingMoment.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/grounding/SensoryFocusMoment.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/body/BodyReleaseMoment.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/RendererRegistry.kt`
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/feature/grounding/SensoryFocusMomentTest.kt`
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/feature/body/BodyReleaseMomentTest.kt`
- Modify: `android-app/app/src/androidTest/java/com/example/calmmoment/feature/breathing/BreathingMomentTest.kt`

**Interfaces:**
- Consumes: `BreathingItem`, `GuidedItem`, `MomentTemplate`, and `MomentFrame`.
- Produces: `RendererKind.BREATH_ORB`, `SENSORY_FOCUS`, and `BODY_RELEASE` dispatch.
- Produces: `VisualAnchor(anchorId: String, reduceMotion: Boolean, modifier: Modifier)` with a closed app-owned anchor registry.

- [ ] **Step 1: Write failing registry and rendering tests**

Assert each template dispatches exactly one renderer, renders one main line and one instruction, and never exposes next/favorite/share/settings. Unknown `visualAnchorId` must fall back to a quiet static mark rather than crash.

- [ ] **Step 2: Pin breath safety and reduced-motion behavior**

Keep the existing lifecycle-pause test. Add assertions that `cycles` does not create a completion score, reduced motion removes scale animation while phase text still changes, and the comfort/stop support line stays visible.

- [ ] **Step 3: Pin compact-layout behavior**

For all three templates, assert primary text and anchor remain displayed at 640x320 landscape and font scale `1.3`.

- [ ] **Step 4: Run and verify failure**

Run: `cd android-app && ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.package=com.example.calmmoment.feature`
Expected: FAIL because the two guided templates and v2 registry do not exist.

- [ ] **Step 5: Implement the three templates and closed visual-anchor registry**

Breath uses the rounded egg-like orb. Sensory focus may use up to three soft dots or a localized brightness shift. Body release uses abstract lines only; no anatomical diagnosis, pain map, body score, or progress state.

- [ ] **Step 6: Run focused instrumented tests**

Run the Step 4 command.
Expected: PASS for breathing, grounding, and body packages.

- [ ] **Step 7: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/feature android-app/app/src/androidTest/java/com/example/calmmoment/feature
git commit -m "feat(android): add guided visual templates"
```

### Task 8: Implement reflection and wisdom templates with verified source presentation

**Files:**
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/reflection/ReflectionMoment.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/reflection/OriginalTextSheet.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/wisdom/WisdomMoment.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/RendererRegistry.kt`
- Modify: `android-app/app/src/androidTest/java/com/example/calmmoment/feature/reflection/ReflectionMomentTest.kt`
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/feature/wisdom/WisdomMomentTest.kt`

**Interfaces:**
- Consumes: `GuidedItem`, `Source.modernNote`, `MomentFrame`, and Task 7 renderer registry.
- Produces: `RendererKind.REFLECTION` and `WISDOM`.
- Preserves: 48dp source target, scrollable source sheet, system-Back dismissal, and unchanged item ID.

- [ ] **Step 1: Write failing unified guided-item tests**

Assert reflection renders main/instruction text without a source action. Wisdom renders `查看原文` only when a complete source exists; opening the sheet shows title, exact original, citation, and modern note as visually separate blocks.

- [ ] **Step 2: Add source-safety and state-preservation tests**

Assert missing source omits the action, system Back dismisses only the sheet, TalkBack order is main -> instruction -> source -> help, and open/dismiss cycles keep the same item ID.

- [ ] **Step 3: Add maximum-copy layout tests**

At 48-character main text, maximum allowed instruction text, 320x480, and font scale `1.3`, assert all primary content and both quiet actions are reachable; only source/help sheets may scroll.

- [ ] **Step 4: Run and verify failure**

Run: `cd android-app && ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.feature.reflection.ReflectionMomentTest,com.example.calmmoment.feature.wisdom.WisdomMomentTest`
Expected: FAIL until the unified reflection/wisdom renderers exist.

- [ ] **Step 5: Implement reflection, wisdom, and source separation**

Do not animate reflection text. `modernNote` is labeled as a modern explanation and must not be concatenated with original text or citation. Keep the warm-paper, high-whitespace direction.

- [ ] **Step 6: Run focused instrumented tests**

Run the Step 4 command.
Expected: PASS.

- [ ] **Step 7: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/feature/reflection android-app/app/src/main/java/com/example/calmmoment/feature/wisdom android-app/app/src/main/java/com/example/calmmoment/feature/moment/RendererRegistry.kt android-app/app/src/androidTest/java/com/example/calmmoment/feature
git commit -m "feat(android): add reflection and wisdom templates"
```

### Task 9: Author, audit, and compile the first 60-item library

**Files:**
- Create: `content-source/v2/README.md`
- Create: `content-source/v2/01-breathing.json`
- Create: `content-source/v2/02-sensory-grounding.json`
- Create: `content-source/v2/03-body-release.json`
- Create: `content-source/v2/04-emotion-labeling.json`
- Create: `content-source/v2/05-cognitive-calibration.json`
- Create: `content-source/v2/06-self-compassion.json`
- Create: `content-source/v2/07-micro-action-connection.json`
- Create: `content-source/v2/08-eastern-thought.json`
- Create: `content-source/v2/review-register.json`
- Create: `content-source/v2/review-packet.md`
- Create after the human gate: `contracts/bundled/initial-pack.v2.json`
- Create: `content-service/tests/test_initial_pack_v2.py`

**Interfaces:**
- Consumes: Task 2 editorial compiler and exact method quotas.
- Produces: exactly 60 editorial records and, only after review, a deterministic runtime pack.
- Produces: review evidence consumable by `validate_editorial`.

- [ ] **Step 1: Write the failing quota and coverage test**

```python
def test_editorial_library_has_exact_approved_quota():
    records = load_editorial_files(SOURCE_FILES)
    assert len(records) == 60
    assert Counter(r.method for r in records) == APPROVED_COUNTS
    assert all(1 <= len(r.states) <= 3 for r in records)
```

Also assert all seven state tags occur, all five templates occur, IDs/revisions are unique, and only approved visual anchors/palettes are used.

- [ ] **Step 2: Draft the eight calibration records first**

Copy the confirmed language direction into one record per method. Run `compile` and expect failure while statuses remain `draft`; run `review-packet` and expect a readable eight-item packet.

- [ ] **Step 3: Draft the remaining 52 records in three bounded batches**

Add 25 core records, 19 cognitive records, and 8 action/thought records. After each batch run:

```bash
PYTHONPATH=content-service/src python3 -m calm_content.cli review-packet content-source/v2 --output content-source/v2/review-packet.md
cd content-service && python3 -m pytest tests/test_editorial.py tests/test_initial_pack_v2.py -q
```

Expected after the final batch: 60 records with exact quotas; compiler still rejects records not marked `ready`.

- [ ] **Step 4: Perform editorial and automated safety review without self-approving the human gate**

For every record, resolve lint findings, one-action violations, context dependence, coercive wording, promises, blame, breathing discomfort boundaries, and random-without-context suitability. Record the work as `editorial_review` or `safety_review`; do not create a fictional human reviewer or mark `ready` merely because tests pass.

- [ ] **Step 5: Verify all four Eastern-thought sources**

Record exact original text, work title, edition/translation used, rights status, modern note, and source-review decision. If precise provenance is unavailable, remove the quote or keep the record out of `ready`.

- [ ] **Step 6: Stop for the named human review gate**

Present `review-packet.md` and `review-register.json` to the product owner and designated safety/source reviewer. Required evidence per item: reviewer role, revision, decision, date, and note. A rejection returns that item to the relevant authoring step.

- [ ] **Step 7: Compile only after all 60 records are legitimately `ready`**

Run:

```bash
PYTHONPATH=content-service/src python3 -m calm_content.cli compile content-source/v2 --output contracts/bundled/initial-pack.v2.json --content-version 2026.09.28.1
PYTHONPATH=content-service/src python3 -m calm_content.cli validate contracts/bundled/initial-pack.v2.json
```

Expected: both commands succeed; the generated pack contains 60 items and no editorial metadata.

- [ ] **Step 8: Run library tests**

Run: `cd content-service && python3 -m pytest tests/test_initial_pack_v2.py tests/test_compiler.py -q`
Expected: PASS with exact quota, deterministic bytes, source completeness, and no unsafe/non-ready item leakage.

- [ ] **Step 9: Commit**

```bash
git add content-source/v2 content-service/tests/test_initial_pack_v2.py contracts/bundled/initial-pack.v2.json
git commit -m "feat(content): add reviewed Danfang library v2"
```

If the human gate is still pending, commit only the source records, review packet, and tests with message `content: prepare Danfang library for review`; do not add `initial-pack.v2.json` or claim Task 9 complete.

### Task 10: Integrate publication, app bundle, emulator, and local-service proof

**Files:**
- Modify: `content-service/src/calm_content/publication.py`
- Modify: `content-service/src/calm_content/server.py`
- Modify: `content-service/tests/test_publication.py`
- Modify: `content-service/tests/test_server.py`
- Modify: `android-app/app/src/androidTest/java/com/example/calmmoment/ContentUpdateIntegrationTest.kt`
- Modify: `android-app/app/src/androidTest/java/com/example/calmmoment/MomentAppTest.kt`
- Modify: `android-app/README.md`
- Modify: `content-service/README.md`
- Create: `docs/danfang-content-v2-local-acceptance.md`

**Interfaces:**
- Consumes: Tasks 1-9 runtime pack, Android decoder/validator/selector/renderers, and existing publication/update APIs.
- Produces: local immutable v2 pack + manifest, emulator integration evidence, and explicit proof boundaries.

- [ ] **Step 1: Write failing publication compatibility tests**

Assert publication validates v2 with `minAppVersion=2`, writes the immutable pack before replacing manifest, rejects a same-version byte change, and leaves the old manifest intact on pack or manifest swap failure. Preserve v1 tests.

- [ ] **Step 2: Write the end-to-end Android integration test**

Start with a schema-v1 bundled pack, display one item, fetch and activate a verified schema-v2 60-item pack, assert the current item ID does not change, return before ten minutes and keep it, return at ten minutes and select a supported v2 item. While source/help sheets are open, a refresh must not replace the item.

- [ ] **Step 3: Run full local service tests**

Run: `cd content-service && python3 -m pytest -q`
Expected: all tests pass.

- [ ] **Step 4: Run Android unit, lint, and build checks**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`
Expected: `BUILD SUCCESSFUL`; debug APK exists. This does not prove emulator or device behavior.

- [ ] **Step 5: Publish and self-check a temporary local v2 tree**

Use `mktemp -d`, publish the reviewed v2 pack to that explicit directory, serve on loopback, and run `calm_content.cli self-check`.
Expected: `/healthz` and `/readyz` succeed and the fetched digest matches the manifest. Do not reuse or delete broad workspace directories.

- [ ] **Step 6: Run emulator instrumented tests only**

Prepare the local fixture, start the local service, and run `:app:connectedDebugAndroidTest` against the available emulator.
Expected: all five templates, help/source interactions, update integration, font scale, TalkBack semantics, reduced motion, offline fallback, and one-item/no-replacement assertions pass. Do not connect to or reserve the physical phone.

- [ ] **Step 7: Record proof rung by rung**

In `docs/danfang-content-v2-local-acceptance.md`, record exact commit, commands, timestamps, test counts, APK path/checksum, local-service result, emulator identity, and unresolved human-review or environment gaps. State explicitly that cloud, store, physical device, and publication are not proved.

- [ ] **Step 8: Commit**

```bash
git add content-service android-app docs/danfang-content-v2-local-acceptance.md
git commit -m "test: verify Danfang content v2 locally"
```

---

## Completion Gate

Implementation is locally complete only when Tasks 1-8 and 10 pass and Task 9 has legitimate review evidence for all 60 items. If the human content gate is pending, report the code, fixtures, draft library, and review packet as separate completed proof rungs; do not call the 60-item runtime pack reviewed, bundled, released, or published.
