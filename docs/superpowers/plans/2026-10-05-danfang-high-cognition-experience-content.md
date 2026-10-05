# Danfang High-Cognition Experiences Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build an isolated 20-item high-cognition review pack with schema-v4 typed experiences, Android renderers, editorial evidence, and a separately installable review APK without changing the formal v3 pool.

**Architecture:** Extend the Python and Kotlin contracts in lockstep with a fifth `experience` format whose payload is a closed union of five client-owned experience kinds. Keep formal content on v3; compile the new editorial sources into a dedicated v4 review asset that only the `experienceReview` build type can load. Render timelines locally with fixed, cancellable behavior and static accessibility fallbacks; no remote script, custom vibration waveform, or external media asset enters this slice.

**Tech Stack:** Python 3 dataclasses/pytest/JSON compiler; Kotlin 2/Java 17; Android Compose, coroutines, DataStore, Android haptic feedback; Gradle Android variants.

**Spec:** `docs/superpowers/specs/2026-10-05-danfang-high-cognition-experience-content-design.md`

## Global Constraints

- Preserve the current formal `contracts/bundled/initial-pack.v3.json` byte-for-byte at SHA-256 `6750ddfb2df0d68c718b2a17d47ab796bce49b3b4c2135229fddb869671d5cfe`; do not publish, upload to COS, or update a production manifest.
- Bump the client version to `versionCode = 4`, `versionName = "0.4.0"`; schema-v4 content requires app version 4 while v1–v3 remain readable.
- The review pack contains exactly 20 new IDs: 10 `text`, 10 `experience`; it shares no ID with the formal pack or the existing 12-item content-v2 pilot.
- Supported v4 formats are exactly `breathing`, `text`, `video`, `audio`, and `experience`.
- Supported experience kinds are exactly `progressive_text`, `causal_loop`, `haptic_ground`, `quiet_field`, and `phenomenology_probe`.
- Experience duration is 20–120 seconds; text/probe beats are 2–3; causal-loop nodes are 3–5; `experience` is capped at one item per formal daily pool if later promoted.
- `haptic_ground` starts only after a tap; all other experience kinds start when their page becomes active. Entering the background or leaving the page cancels all timelines and haptics.
- No remote scripts, WebViews, arbitrary animation paths, arbitrary vibration arrays, autoplay audio, external media, sensor collection, or dynamic code.
- Preserve no-save, no-history, no-close, no-swap interaction; preserve the light original-source sheet for sourced text.
- Source records remain `editorial_review`; automated checks never mark editorial, safety, source, device, cloud, or publication acceptance.

## Review Focus

- Adding `ContentFormat.EXPERIENCE` must not make v3 decoding require an `experience` weight; Task 2 pins version-specific format sets with v1–v3 regression tests.
- Unknown or overpowered payload keys (`script`, `url`, `waveform`, extra beat fields) must reject the whole v4 pack; Tasks 1 and 2 add strict allowed-key tests.
- An inactive pager page or backgrounded activity must not keep revealing text or emitting haptics; Task 3 tests cancellation with a virtual clock and active-state changes.
- Reduce-motion and disabled/unsupported haptics must leave a complete static experience, not a blank or error state; Task 3 tests each fallback.
- Candidate assets must never merge into `formalDelivery` or `release`, and the v4 pack must never reach release tooling; Tasks 6 and 7 inspect merged assets and final APK entries.

---

## File Structure

### Contract and compiler

- Modify `content-service/src/calm_content/contract.py`: v4 enums, typed payloads, strict decoder.
- Modify `content-service/src/calm_content/validation.py`: v4 structure, safety ranges, publishable caps.
- Modify `content-service/src/calm_content/editorial.py`: `cognitive_load` and source-review applicability.
- Modify `content-service/src/calm_content/compiler.py`: deterministic v4 review-pack compiler and experience encoder.
- Modify `content-service/src/calm_content/cli.py`: `compile-review-v4` command.
- Create `contracts/fixtures/pack.v4.json` and `contracts/fixtures/invalid/v4-*.json`: canonical and hostile fixtures.
- Create `content-service/tests/test_contract_v4.py`: decoder/validator regression and Review Focus cases.

### Android contract and selection

- Create `android-app/app/src/main/java/com/example/calmmoment/core/model/ExperienceModels.kt`: sealed experience payloads and `ExperienceItem`.
- Create `android-app/app/src/main/java/com/example/calmmoment/core/model/ExperienceDecoder.kt`: strict kind-specific decoding.
- Create `android-app/app/src/main/java/com/example/calmmoment/core/validation/ExperienceValidator.kt`: hard bounds and allowed IDs.
- Modify `ContentModels.kt`, `ContentDecoder.kt`, `ContentValidator.kt`, and `DailyPoolGenerator.kt`: schema-v4 integration without v3 drift.
- Create `ContentContractV4Test.kt` and `ContentValidatorV4Test.kt`; modify `DailyPoolGeneratorTest.kt`.

### Android presentation

- Create `feature/experience/ExperienceMoment.kt`: kind dispatcher and lifecycle boundary.
- Create `ProgressiveTextExperience.kt`, `CausalLoopExperience.kt`, `HapticGroundExperience.kt`, `QuietFieldExperience.kt`, and `PhenomenologyProbeExperience.kt`: one renderer per kind.
- Create `ExperienceTimeline.kt`: pure, testable beat schedule used by renderers.
- Modify `RendererRegistry.kt` and `MomentScreen.kt`: route active `ExperienceItem` pages.
- Create matching Compose/android tests under `app/src/androidTest/java/com/example/calmmoment/feature/experience/`.

### Content and review delivery

- Create `content-source/high-cognition-experience-pilot/` with five editorial JSON files, README, review register, generated review packet, and editorial assessment.
- Create `android-app/app/src/experienceReview/assets/high-cognition-experience.v4.json`.
- Modify `LaunchModePolicy.kt`, `MainActivity.kt`, `app/build.gradle.kts`, and README for a generic default review asset and `experienceReview` build.
- Create `HighCognitionExperienceAssetTest.kt` and extend release-asset isolation tests.

---

### Task 1: Python schema-v4 contract and strict validation

**Files:**
- Create: `contracts/fixtures/pack.v4.json`
- Create: `contracts/fixtures/invalid/v4-unknown-kind.json`
- Create: `contracts/fixtures/invalid/v4-remote-waveform.json`
- Create: `contracts/fixtures/invalid/v4-invalid-beats.json`
- Create: `content-service/tests/test_contract_v4.py`
- Modify: `content-service/src/calm_content/contract.py`
- Modify: `content-service/src/calm_content/validation.py`

**Interfaces:**
- Produces: `ContentFormat.EXPERIENCE`, `MomentTemplate.GUIDED_EXPERIENCE`, `ExperienceKind`, `RuntimeExperienceItem`, and kind-specific immutable payload dataclasses.
- Produces: `decode_pack(raw: bytes) -> ContentPack`, `validate_pack(...)`, and `validate_publishable_v4(pack, now)` support schema 4 while preserving schemas 1–3.

- [ ] **Step 1: Write failing v4 contract tests** asserting five exact format weights, all five decoded kinds, duration equality, exact allowed payload keys, 2–3 ordered beats, 3–5 causal nodes, whitelisted `patternId`/`fallbackVisualId`/`visualPresetId`, and failure codes `unsupported_experience_kind`, `forbidden_experience_field`, `invalid_experience_timeline`, and `invalid_experience_duration`.
- [ ] **Step 2: Run `PYTHONPATH=content-service/src pytest -q content-service/tests/test_contract_v4.py content-service/tests/test_contract_v3.py`**; expect v4 tests to fail with unsupported schema while all existing v3 assertions remain green.
- [ ] **Step 3: Add the v4 enum/dataclass interfaces and strict kind-specific decoder**. `RuntimeExperienceItem.format` returns `EXPERIENCE`; reject unknown keys rather than ignoring them inside `experience` payloads.
- [ ] **Step 4: Add v4 structural validation** with 20–120 second bounds, exact pack weight keys, allowed IDs, and item/payload duration equality. Add `validate_publishable_v4(pack, now)` to require at least seven eligible positive-weight items, `experience` weight at most 15% of the positive-weight total, and `maxPerFormat.experience == 1`; do not alter v3 key expectations.
- [ ] **Step 5: Run `PYTHONPATH=content-service/src pytest -q content-service/tests/test_contract_v4.py content-service/tests/test_contract_v3.py content-service/tests/test_validation.py`**; expect all selected tests to pass.
- [ ] **Step 6: Commit only Task 1 paths** with `git commit -m "feat: add schema v4 experience contract"`.

### Task 2: Kotlin v4 decoding, validation, and daily selection

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/core/model/ExperienceModels.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/core/model/ExperienceDecoder.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/core/validation/ExperienceValidator.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/core/ContentContractV4Test.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/core/ContentValidatorV4Test.kt`
- Modify: `ContentModels.kt`, `ContentDecoder.kt`, `ContentValidator.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/domain/daily/DailyPoolGenerator.kt`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/domain/daily/DailyPoolGeneratorTest.kt`

**Interfaces:**
- Consumes: Task 1 wire names and exact JSON fields.
- Produces: `sealed interface ExperiencePayload`, `data class ExperienceItem(..., val experience: ExperiencePayload) : ContentItem`, `ExperienceDecoder.decode(item: JsonObject, path: String): ExperienceItem`, and `ExperienceValidator.validate(item, path, add)`.

- [ ] **Step 1: Write failing Kotlin contract tests** that decode the shared v4 fixture, assert the five sealed payload types, reject hostile fixtures with the same Python error codes, and re-run v1–v3 fixtures unchanged.
- [ ] **Step 2: Write failing daily-pool tests** asserting an experience-positive v4 pool selects at most one experience, zero weight excludes it, and v3 still accepts only its four historical weight keys after the enum grows.
- [ ] **Step 3: Run `ANDROID_HOME=$HOME/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests '*ContentContractV4Test' --tests '*ContentValidatorV4Test' --tests '*DailyPoolGeneratorTest'`**; expect missing v4 model/unsupported schema failures.
- [ ] **Step 4: Implement the sealed models and strict decoder/validator**. Use explicit `V3_FORMATS` and `V4_FORMATS`; never use `ContentFormat.entries` to decide v3-required keys.
- [ ] **Step 5: Extend `DailyPoolGenerator` clone/eligibility/cap paths for `ExperienceItem`** and change schema error text from “schema v3” to “schema v3 or v4” without changing seed semantics.
- [ ] **Step 6: Run the focused Gradle command from Step 3**; expect all focused tests to pass, then run `:app:testDebugUnitTest` and expect zero failures.
- [ ] **Step 7: Commit only Task 2 paths** with `git commit -m "feat: decode and select v4 experiences"`.

### Task 3: Compose experience renderers and lifecycle safety

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/experience/ExperienceTimeline.kt`
- Create: `ExperienceMoment.kt`, `ProgressiveTextExperience.kt`, `CausalLoopExperience.kt`, `HapticGroundExperience.kt`, `QuietFieldExperience.kt`, `PhenomenologyProbeExperience.kt` in the same package.
- Create: `android-app/app/src/test/java/com/example/calmmoment/feature/experience/ExperienceTimelineTest.kt`
- Create: Compose tests under `android-app/app/src/androidTest/java/com/example/calmmoment/feature/experience/`
- Modify: `RendererRegistry.kt`, `MomentScreen.kt`

**Interfaces:**
- Consumes: `ExperienceItem`, `ExperiencePayload`, `reduceMotion`, and `isActive` from Task 2.
- Produces: `@Composable fun ExperienceMoment(item: ExperienceItem, reduceMotion: Boolean, isActive: Boolean)` and pure `ExperienceTimeline.visibleBeatCount(elapsedMillis: Long, revealAll: Boolean): Int`.

- [ ] **Step 1: Write failing pure timeline tests** for exact beat boundaries, cancellation/reset on a new item, and all-static visibility when `reduceMotion=true`.
- [ ] **Step 2: Write failing renderer and Compose tests** for each semantic tag, haptic play/stop controls, no automatic haptic start, inactive-page cancellation, `TestLifecycleOwner` transition to `CREATED`, static causal graph, quiet-field fallback, large text, and TalkBack reading order.
- [ ] **Step 3: Run focused unit and instrumentation compile/tests**; expect missing renderer symbols. Use `:app:testDebugUnitTest --tests '*ExperienceTimelineTest'` and `:app:compileDebugAndroidTestKotlin`; run connected tests only when an emulator/device is available.
- [ ] **Step 4: Implement the pure timeline and five focused renderers**. Derive `experienceActive = isActive && lifecycle.currentState.isAtLeast(STARTED)` from `LocalLifecycleOwner`; use `LaunchedEffect(item.id, experienceActive)` for cancellable timing and `LocalHapticFeedback` with a client-owned fixed pulse schedule. Always render the visual fallback alongside haptics.
- [ ] **Step 5: Register `RendererKind.EXPERIENCE` and route it from `MomentPage`**. An unsupported kind remains the existing quiet fallback; page changes cancel through `isActive=false`, and backgrounding cancels through lifecycle state.
- [ ] **Step 6: Re-run Step 3 commands**; expect unit tests and android-test compilation to pass. If a connected target exists, run only the new experience tests and record device/emulator identity separately.
- [ ] **Step 7: Commit only Task 3 paths** with `git commit -m "feat: render typed calming experiences"`.

### Task 4: Editorial metadata and deterministic v4 review compiler

**Files:**
- Modify: `content-service/src/calm_content/editorial.py`
- Modify: `content-service/src/calm_content/compiler.py`
- Modify: `content-service/src/calm_content/cli.py`
- Modify: `content-service/tests/test_compiler.py`
- Create: `content-service/tests/test_review_compiler_v4.py`

**Interfaces:**
- Consumes: Task 1 runtime types.
- Produces: `EditorialStatus.SOURCE_REVIEW`, `EditorialRecord.cognitive_load: str | None`, `compile_review_v4(records: Sequence[EditorialRecord], content_version: str, pack_id: str, generated_at: datetime) -> bytes`, and CLI `compile-review-v4 SOURCE_DIR --output PATH --content-version VERSION --pack-id ID --generated-at ISO8601`.

- [ ] **Step 1: Write failing compiler tests** asserting deterministic sorted bytes, 50/50 text-experience weights, `maxPerFormat={breathing:1, experience:1}`, exclusion of editorial metadata, rejection of `draft`/`published` records, and acceptance of `editorial_review`, `safety_review`, `source_review`, or `ready` only.
- [ ] **Step 2: Write failing backward-compatibility tests** proving existing v2 editorial fixtures load with `cognitive_load=None` and still compile through `compile_ready`, while `compile_review_v4` rejects any record without explicit `cognitiveLoad in {low, medium}`.
- [ ] **Step 3: Run `PYTHONPATH=content-service/src pytest -q content-service/tests/test_compiler.py content-service/tests/test_review_compiler_v4.py`**; expect missing compiler/field failures.
- [ ] **Step 4: Implement metadata decoding, v4 encoding, review-packet rendering, and CLI command**. Keep `compile_ready` unchanged and never allow `compile-review-v4` to call publication functions.
- [ ] **Step 5: Run Step 3 plus `content-service/tests/test_release_bundle.py`**; expect all tests to pass and no release bundle behavior change.
- [ ] **Step 6: Commit only Task 4 paths** with `git commit -m "feat: compile v4 editorial review packs"`.

### Task 5: Author and audit the 20-item candidate source

**Files:**
- Create directory: `content-source/high-cognition-experience-pilot/`
- Create: `01-buddhist-observation.json` (5), `02-cognitive-unhooking.json` (5), `03-phenomenology.json` (4), `04-systems.json` (3), `05-procedural.json` (3)
- Create: `README.md`, `review-register.json`, `review-packet.md`, `editorial-assessment.md`
- Create: `content-service/tests/test_high_cognition_experience_pilot.py`

**Interfaces:**
- Consumes: Task 4 editorial fields and compiler.
- Produces: exactly the 20 IDs and 10/10 format mapping from the spec; five sourced Buddhist records; every record remains `editorial_review` with null human decisions.

- [ ] **Step 1: Write the failing source audit test** asserting 20 unique IDs, exact category counts, 10 text/10 experience, no overlap with formal or v2-pilot IDs, explicit `cognitiveLoad in {low, medium}`, nonempty rationale/risk notes, five complete Buddhist sources, and no audio/video/external asset URL.
- [ ] **Step 2: Run `PYTHONPATH=content-service/src pytest -q content-service/tests/test_high_cognition_experience_pilot.py`**; expect failure because the source directory is absent.
- [ ] **Step 3: Author the five JSON groups** using the spec topics. Keep each record random-safe and single-action; separate product copy, original text, citation, and modern note. Verify every Buddhist quotation against a primary edition/CBETA line before recording it; do not mark source review approved.
- [ ] **Step 4: Generate `review-packet.md` with the CLI and write `editorial-assessment.md`**. The assessment must record automatic findings separately from human editorial, safety, and source decisions.
- [ ] **Step 5: Run the source audit test and full content-service suite** with `PYTHONPATH=content-service/src pytest -q content-service/tests`; expect zero failures and a 20-item packet.
- [ ] **Step 6: Commit only the new source directory and audit test** with `git commit -m "content: add high-cognition experience candidates"`.

### Task 6: Isolated experience-review APK

**Files:**
- Create: `android-app/app/src/experienceReview/assets/high-cognition-experience.v4.json`
- Create: `android-app/app/src/test/java/com/example/calmmoment/core/HighCognitionExperienceAssetTest.kt`
- Modify: `android-app/app/build.gradle.kts`
- Modify: `LaunchModePolicy.kt`, `MainActivity.kt`, `LaunchModePolicyTest.kt`
- Modify: `android-app/README.md`
- Modify: `content-service/tests/test_release_bundle.py`

**Interfaces:**
- Consumes: Task 4 compiler output and Task 5 sources.
- Produces: build type `experienceReview`, application ID `com.example.calmmoment.experience`, label `蛋房 高认知体验审阅`, and direct icon launch into `high-cognition-experience.v4.json`.

- [ ] **Step 1: Write failing launch/build-asset tests** for generic `DANFANG_DEFAULT_REVIEW_ASSET`, local-config/release isolation, 20 decoded items, source-to-asset no-drift, and candidate absence from `formalDelivery`/`release` merged assets.
- [ ] **Step 2: Run focused JVM/Python tests and `./gradlew :app:assembleExperienceReview`**; expect missing BuildConfig field/task/asset failures.
- [ ] **Step 3: Bump the client to version code 4/name 0.4.0 and replace the pilot-only default boolean with a string BuildConfig field**: empty for debug/release/formalDelivery, `content-v2-pilot.v3.json` for `pilotReview`, and `high-cognition-experience.v4.json` for `experienceReview`. Preserve explicit debug review extras and block defaults when local content config is present.
- [ ] **Step 4: Add the isolated build type/source set and generate the asset deterministically** with Task 4 CLI. Do not place the v4 asset under `main` or `debug`.
- [ ] **Step 5: Run `:app:testExperienceReviewUnitTest :app:lintExperienceReview :app:assembleExperienceReview :app:mergeFormalDeliveryAssets :app:mergeReleaseAssets` plus the focused Python release test**; expect all to pass and both formal merged-asset directories to lack the v4 candidate.
- [ ] **Step 6: Commit only Task 6 paths** with `git commit -m "feat: package isolated experience review app"`.

### Task 7: Full verification and review handoff

**Files:**
- Modify: `content-source/high-cognition-experience-pilot/editorial-assessment.md` only for observed automated results.
- Create: `docs/danfang-high-cognition-experience-acceptance.md`

**Interfaces:**
- Consumes: all prior tasks.
- Produces: reproducible verification commands, APK identity/hash, and an explicit list of unverified human/device/cloud/publish rungs.

- [ ] **Step 1: Run full Python verification**: `PYTHONPATH=content-service/src pytest -q content-service/tests`; record exact pass/fail count.
- [ ] **Step 2: Run all Android JVM/lint/build variants** for debug, pilotReview, experienceReview, formalDelivery, and release unit tests; run `git diff --check`; record exact counts and warnings.
- [ ] **Step 3: Inspect the APK with `aapt2`, `unzip`, and `apksigner`**. Assert package/label/version, exactly one v4 candidate asset, no v2 pilot asset, 20 items, 10/10 formats, and v2 APK signature; record SHA-256 and size.
- [ ] **Step 4: Run connected experience Compose tests only if a target is available**. Record simulator/device model and Android version; otherwise mark this rung not run rather than inferring it from compilation.
- [ ] **Step 5: Write the acceptance document** separating code, tests, static build, simulator/device, human content review, cloud upload, production activation, and store release.
- [ ] **Step 6: Re-read the spec line by line and run the source/asset audits again**. Confirm the formal v3 SHA-256 remains `6750ddfb2df0d68c718b2a17d47ab796bce49b3b4c2135229fddb869671d5cfe`.
- [ ] **Step 7: Commit verification documentation only** with `git commit -m "docs: record experience review verification"`.
- [ ] **Step 8: Stop before device installation, cloud upload, manifest update, or formal promotion**. Present the APK and review packet for explicit user acceptance.

---

## Final Verification Commands

```bash
cd /Users/zhangxiaohei/Documents/Codex/2026-09-27/new-chat/.worktrees/danfang-content-v2-diagnostic
PYTHONPATH=content-service/src pytest -q content-service/tests

cd android-app
ANDROID_HOME="$HOME/Library/Android/sdk" ./gradlew \
  :app:testDebugUnitTest \
  :app:testPilotReviewUnitTest \
  :app:testExperienceReviewUnitTest \
  :app:testFormalDeliveryUnitTest \
  :app:testReleaseUnitTest \
  :app:lintDebug \
  :app:lintPilotReview \
  :app:lintExperienceReview \
  :app:lintFormalDelivery \
  :app:assembleExperienceReview \
  :app:mergeFormalDeliveryAssets \
  :app:mergeReleaseAssets

cd ..
git diff --check
```

Expected local result: every command exits 0; the experience-review APK exists under `android-app/app/build/outputs/apk/experienceReview/`; formal/release assets contain only formal v1–v3 packs; no claim is made about physical-device behavior, human editorial acceptance, cloud publication, or store release.
