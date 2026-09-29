# 蛋房北小河短音频与滑动体验 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 将北小河佛经解释按章节接入蛋房，并消除嵌套分页卡顿、把呼吸视觉改为正圆、暂时停止视频随机分发。

**Architecture:** v3 媒体合同用可选毫秒 clipping 字段表达共享整段音频上的章节片段，Android Media3 负责区间播放，内容导入脚本从北小河目录生成 196 条章节音频。内容浏览页直接复用无分页的单页渲染器，并将当前页活跃状态传给呼吸动画。

**Tech Stack:** Kotlin, Jetpack Compose, Android Media3, Python 3, pytest, JSON content contracts

**Spec:** `docs/superpowers/specs/2026-09-29-danfang-yijuan-audio-and-swipe-design.md`

## Global Constraints

- 直接复用北小河当前 `interpretationAudio`，不得重新生成或发布音频。
- 每个章节是一条独立 audio item，且只播放自己的时间片。
- 视频能力保留，当前 `formatWeights.video` 必须为 `0`。
- 每日内容池仍为每位用户每天稳定生成 3–7 条。
- 调试浏览与每日牌组都只能有一层纵向分页。
- 呼吸视觉必须是正圆且只做等比缩放。
- 不上传、不部署、不发布服务端内容。

## Review Focus

- clipping 起止缺失、反序或越过资产总时长时必须被 Android 与服务端共同拒绝。
- 多章节共享同一音频时必须共享缓存键，不能按章节重复缓存整条文件。
- 视频权重为零时每日生成器不得选中视频，但视频合同与渲染器仍保持可用。
- 快速滑过呼吸页时非当前页不得继续逐帧更新。
- 小屏与大屏上呼吸图形的布局宽高必须相等。

---

### Task 1: 章节媒体 clipping 合同与播放器

**Files:**
- Modify: `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentModels.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentDecoder.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/core/validation/ContentValidator.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/media/ExoMediaPlaybackController.kt`
- Modify: `content-service/src/calm_content/contract.py`
- Modify: `content-service/src/calm_content/validation.py`
- Test: `android-app/app/src/test/java/com/example/calmmoment/core/ContentContractV3Test.kt`
- Test: `android-app/app/src/test/java/com/example/calmmoment/core/ContentValidatorV3Test.kt`
- Test: `android-app/app/src/test/java/com/example/calmmoment/media/MediaCacheKeyTest.kt`
- Test: `content-service/tests/test_contract_v3.py`

**Interfaces:**
- Produces: `MediaAsset.clipStartMs: Long?`, `MediaAsset.clipEndMs: Long?`; Python equivalents `clip_start_ms` and `clip_end_ms`; Media3 clipping configuration.
- Consumes: existing v3 media URL, full-asset duration, byte size and SHA-256.

- [ ] **Step 1: Write failing Android and Python tests** asserting a valid 22,010–49,269 ms clip decodes, its item duration is 28 seconds, invalid partial/reversed/out-of-range clips fail, and shared URL/SHA keeps one cache key.
- [ ] **Step 2: Run focused tests and verify RED** with missing clipping fields/validation.
- [ ] **Step 3: Implement optional clipping fields, dual-runtime validation, and Media3 clipping configuration.**
- [ ] **Step 4: Run focused Android and Python tests and verify GREEN.**
- [ ] **Step 5: Commit** with `feat: support chapter audio clips`.

### Task 2: 导入北小河章节解释音频并暂停视频抽取

**Files:**
- Create: `content-source/v3/import_yijuan_interpretation.py`
- Create: `content-source/v3/README.md`
- Modify: `contracts/fixtures/pack.v3.json`
- Modify: `contracts/bundled/initial-pack.v3.json`
- Test: `content-service/tests/test_yijuan_audio_import.py`
- Test: `content-service/tests/test_contract_v3.py`
- Test: `android-app/app/src/test/java/com/example/calmmoment/core/ContentContractV3Test.kt`
- Test: `android-app/app/src/androidTest/java/com/example/calmmoment/MultimediaContentIntegrationTest.kt`

**Interfaces:**
- Consumes: Task 1 clipping fields and 北小河 `catalog.json` section/audio metadata.
- Produces: deterministic `audio-yijuan-<sectionID>` items and v3 pack with `video: 0`.

- [ ] **Step 1: Write failing importer/contract tests** asserting 13 sutras, 196 unique chapter items, exact first clip metadata, explanation transcript/source provenance, three active weighted formats, and zero video weight.
- [ ] **Step 2: Run focused tests and verify RED** because the importer and generated content do not exist.
- [ ] **Step 3: Implement deterministic importer** accepting explicit catalog, audio-root, input-pack and output paths; reject missing local assets or SHA mismatch; preserve non-audio items and replace generated audio items.
- [ ] **Step 4: Generate the bundled pack and update the generic fixture** without network upload or publication.
- [ ] **Step 5: Run focused Android/Python tests and verify GREEN.**
- [ ] **Step 6: Commit** with `feat: import Beixiaohe chapter explanations`.

### Task 3: 单层滑动、活跃页动画和正圆呼吸视觉

**Files:**
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentScreen.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/ContentReviewScreen.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/breathing/BreathingMoment.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/VisualAnchor.kt`
- Test: `android-app/app/src/androidTest/java/com/example/calmmoment/DebugContentReviewTest.kt`
- Test: `android-app/app/src/androidTest/java/com/example/calmmoment/feature/breathing/BreathingMomentTest.kt`

**Interfaces:**
- Produces: internal `MomentPage(..., isActive: Boolean)` reusable by both pagers; `BreathingMoment(..., isActive: Boolean = true)`.
- Consumes: existing renderer registry and media active-page lifecycle.

- [ ] **Step 1: Write failing Compose tests** asserting debug review has no nested `daily-deck-pager`, the breathing node has equal width/height, and an inactive breathing page uses a static/non-running state.
- [ ] **Step 2: Run instrumentation compilation/tests and verify RED.**
- [ ] **Step 3: Expose the single-page renderer, render it directly in ContentReviewScreen, pass active state into breathing, and replace the egg path with drawCircle.**
- [ ] **Step 4: Run focused instrumentation tests and verify GREEN.**
- [ ] **Step 5: Commit** with `fix: smooth paging and restore circular breathing cue`.

### Task 4: 全量验证与真机验收

**Files:**
- Modify: `docs/danfang-multimedia-local-acceptance.md`

**Interfaces:**
- Consumes: Tasks 1–3 completed branch.
- Produces: separate service, Android build, device install, swipe, circle and chapter-playback evidence.

- [ ] **Step 1: Run all content-service tests** with expected zero failures.
- [ ] **Step 2: Run Android unit tests, lint, debug build and androidTest compilation** with explicit SDK path and expected exit 0.
- [ ] **Step 3: Install the debug APK on the connected Huawei only if it remains connected, then verify launch and UI hierarchy.**
- [ ] **Step 4: Exercise repeated vertical swipes, inspect the circular cue, and click one 北小河 chapter audio; record device evidence separately from build evidence.**
- [ ] **Step 5: Update acceptance notes and commit** with `docs: record chapter audio device acceptance`.
