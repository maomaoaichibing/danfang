# 蛋房多媒体与每日内容池 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 为蛋房增加服务端可更新的视频、音频独立内容，以及每名用户每日稳定生成 3–7 条候选内容的完整 Android 体验。

**Architecture:** 继续使用 manifest + 小型 JSON 内容包，v3 只承载媒体元数据，媒体文件由支持 Range 的独立地址提供。Android 先把 v3 解码为统一运行时模型，再由纯函数生成每日内容池；Media3 负责单实例播放和 512 MiB LRU 缓存，Compose 渲染视频与音频页面。

**Tech Stack:** Python 3.14、pytest、Android/Kotlin、Jetpack Compose、DataStore、kotlinx.serialization、OkHttp、Media3 1.11.1、Coil 3.6.3、JUnit、Compose UI Test、MockWebServer

**Spec:** `docs/superpowers/specs/2026-09-29-danfang-multimedia-daily-pool-design.md`

## Global Constraints

- Android `minSdk=26`、`targetSdk=36`、JDK 17，包名继续为 `com.example.calmmoment`。
- v1、v2 内容包必须继续解码；v3 失败时保留最后一个已验证兼容包和内置保底内容。
- v3 继续使用现有 `contentVersion`、`items` 字段；新增不可变 `packId`、`generatedAt`、`dailyPool`。
- 默认每日池为 3–7 条，格式权重为 breathing 25、text 45、video 15、audio 15，供给允许时至少两种格式。
- 视频和音频只能点击播放；不自动播放、不连续播放、不提供收藏、分享、下一条或“换一个”。
- 任意时刻最多一个媒体实例发声；应用进后台、当前页离开或页面销毁时暂停。
- 媒体 URL 发布后不可原地覆盖；缓存键必须同时绑定 URL 与 SHA-256；完整缓存校验失败只自动重试一次。
- 媒体缓存上限固定为 `512L * 1024L * 1024L` 字节，采用 LRU 淘汰。
- 真机安装、云端部署、版权审批和应用商店发布不属于本计划，执行时不得自行越过这些证据层级。

## Review Focus

- 设备时区、日期或时钟在前后台之间改变：Task 5 必须证明跨日重建、同日不漂移且不会自动发声。
- 同日内容包撤回当前内容：Task 4 和 Task 5 必须证明保留有效项、立即移除禁用项并稳定补足。
- Range 边界、非法范围与目录穿越：Task 2 必须覆盖 `0-0`、开放尾部、后缀范围、`416` 和编码穿越。
- 缓存只完成部分分片或摘要错误：Task 6 必须证明不提前宣称可离线、完整后校验、失败清除并只重试一次。
- 用户快速上下滑动、退后台或旋转屏幕：Task 9 必须证明旧页暂停/释放，任意时刻只有可见页能播放。

---

## File Map

### 服务与协议

- `content-service/src/calm_content/contract.py`：v3 wire model 与运行时模型。
- `content-service/src/calm_content/validation.py`：包策略、媒体字段和版权字段的同步校验。
- `content-service/src/calm_content/media_validation.py`：可注入的媒体探测、Range 能力与摘要校验。
- `content-service/src/calm_content/server.py`：本地媒体静态路由和 Range 响应。
- `content-service/src/calm_content/compiler.py`：把 v3 编辑输入编译成发布包。
- `content-service/src/calm_content/publication.py`：通过全部校验后原子更新 manifest。
- `content-service/tests/test_contract_v3.py`、`test_media_validation.py`、`test_server_media.py`：v3 与媒体服务证明。
- `contracts/fixtures/pack.v3.json`、`contracts/bundled/initial-pack.v3.json`：可复用 v3 测试和客户端保底包。
- `android-app/scripts/prepare-local-content-fixture.py`：生成本地可播放音视频、封面、字幕和 manifest。

### Android 核心

- `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentModels.kt`：v3、格式和媒体运行时模型。
- `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentDecoder.kt`：v1/v2/v3 解码与兼容映射。
- `android-app/app/src/main/java/com/example/calmmoment/core/validation/ContentValidator.kt`：激活前客户端校验。
- `android-app/app/src/main/java/com/example/calmmoment/domain/daily/DailyPoolGenerator.kt`：稳定加权无放回抽样与同日协调。
- `android-app/app/src/main/java/com/example/calmmoment/domain/daily/DailyPoolModels.kt`：纯领域状态。
- `android-app/app/src/main/java/com/example/calmmoment/data/daily/DailyPoolStore.kt`：持久化接口。
- `android-app/app/src/main/java/com/example/calmmoment/data/daily/DataStoreDailyPoolStore.kt`：匿名安装标识、当日池和游标。
- `android-app/app/src/main/java/com/example/calmmoment/media/MediaCache.kt`：Media3 缓存与摘要完整性。
- `android-app/app/src/main/java/com/example/calmmoment/media/MediaPlaybackController.kt`：单实例播放会话与 UI 状态。
- `android-app/app/src/main/java/com/example/calmmoment/media/ExoMediaPlaybackController.kt`：Media3 实现。

### Android UI

- `android-app/app/src/main/java/com/example/calmmoment/feature/media/VideoMoment.kt`：视频封面、画面、字幕和控件。
- `android-app/app/src/main/java/com/example/calmmoment/feature/media/AudioMoment.kt`：音频呼吸环、进度和文字稿。
- `android-app/app/src/main/java/com/example/calmmoment/feature/media/MediaTextSheet.kt`：文字稿与轻量来源入口。
- `android-app/app/src/main/java/com/example/calmmoment/feature/moment/RendererRegistry.kt`：新增视频、音频渲染类型。
- `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentCoordinator.kt`：打开时加载并协调当日池。
- `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentViewModel.kt`：列表、索引和生命周期状态。
- `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentScreen.kt`：纵向分页与单播放器所有权。
- `android-app/app/src/main/java/com/example/calmmoment/AppGraph.kt`：每日池存储、Media3 缓存和播放器依赖。

---

### Task 1: 服务端 v3 合同与同步校验

**Files:**
- Modify: `content-service/src/calm_content/contract.py`
- Modify: `content-service/src/calm_content/validation.py`
- Modify: `content-service/src/calm_content/compiler.py`
- Create: `content-service/tests/test_contract_v3.py`
- Modify: `content-service/tests/test_validation.py`
- Create: `contracts/fixtures/pack.v3.json`
- Create: `contracts/fixtures/invalid/v3-invalid-media.json`
- Create: `contracts/fixtures/invalid/v3-invalid-daily-pool.json`

**Interfaces:**
- Produces: `ContentFormat` enum with `BREATHING`, `TEXT`, `VIDEO`, `AUDIO`.
- Produces: `DailyPoolPolicy(min_items: int, max_items: int, format_weights: Mapping[ContentFormat, float], avoid_single_format: bool, policy_version: int)`.
- Produces: `MediaAsset(media_url: str, mime_type: str, duration_seconds: int, byte_size: int, sha256: str, poster_url: str | None, artwork_url: str | None, width: int | None, height: int | None, subtitle_url: str | None, transcript: str | None)`.
- Produces: `RuntimeMediaItem(RuntimeContentItem)` with `format`, `title`, `lead`, `media`, `source`, `rights`, `modern_note`.
- Changes: `Source` gains optional `url`; v1/v2 sources decode with `url=None`.
- Preserves: `decode_pack(raw: bytes) -> ContentPack` and `validate_pack(pack, expected_version, app_version, now) -> None` public entry points.

- [ ] **Step 1: Write failing v3 contract tests**

Add tests named:

Add `test_v3_decodes_daily_policy_and_video_audio_items`, `test_v1_and_v2_still_decode_with_derived_formats`, `test_v3_rejects_unknown_format_or_template_pair`, `test_v3_rejects_invalid_media_metadata_and_rights`, `test_v3_rejects_daily_pool_outside_three_to_seven`, and `test_v3_accepts_positive_non_normalized_format_weights`.

The assertions must prove: the fixture yields `{BREATHING, TEXT, VIDEO, AUDIO}`; `min_items == 3`; `max_items == 7`; weights equal `25/45/15/15`; video requires poster, dimensions and `video/mp4`; audio accepts `audio/mp4` and `audio/mpeg`; all media require HTTPS, positive duration/size, 64-lowercase-hex SHA and non-empty rights; v1/v2 items derive their formats without changing IDs or runtime text.

- [ ] **Step 2: Run the focused tests and verify RED**

Run: `cd content-service && python3.14 -m pytest tests/test_contract_v3.py tests/test_validation.py -q`

Expected: FAIL because schema 3 and the new model classes are unsupported.

- [ ] **Step 3: Add v3 dataclasses, enums and decoder branches**

Implement the interfaces above. Keep v1/v2 parsing paths unchanged and derive `ContentFormat.BREATHING` for `breath_orb`, otherwise `ContentFormat.TEXT`. For v3, require `contentVersion`, `packId`, `generatedAt`, `dailyPool`, and `items`.

- [ ] **Step 4: Add exact validation and compiler output**

Accept positive format weights without requiring a sum of 1; normalization belongs to the selector. Require all four keys exactly, at least one positive weight, and `policy_version >= 1`. Reject disabled/unsafe items only from eligibility, not from the entire pack; reject structurally invalid items from the entire pack.

- [ ] **Step 5: Run service contract tests and verify GREEN**

Run: `cd content-service && python3.14 -m pytest tests/test_contract_v2.py tests/test_contract_v3.py tests/test_validation.py tests/test_compiler.py -q`

Expected: all selected tests PASS.

- [ ] **Step 6: Commit**

```bash
git add content-service/src/calm_content/contract.py content-service/src/calm_content/validation.py content-service/src/calm_content/compiler.py content-service/tests/test_contract_v3.py content-service/tests/test_validation.py contracts/fixtures
git commit -m "feat(content): add multimedia schema v3"
```

### Task 2: 媒体发布探测、本地 Range 服务与可播放 fixture

**Files:**
- Create: `content-service/src/calm_content/media_validation.py`
- Modify: `content-service/src/calm_content/publication.py`
- Modify: `content-service/src/calm_content/server.py`
- Create: `content-service/tests/test_media_validation.py`
- Create: `content-service/tests/test_server_media.py`
- Modify: `content-service/tests/test_publication.py`
- Modify: `android-app/scripts/prepare-local-content-fixture.py`
- Create generated output directory at runtime: `build/local-content-fixture/media/`

**Interfaces:**
- Consumes: `MediaAsset` and `RuntimeMediaItem` from Task 1.
- Produces: `MediaProbeResult(status: int, content_type: str, content_length: int, accept_ranges: bool, sha256: str | None)`.
- Produces: `MediaProbe` protocol with `probe(asset: MediaAsset) -> MediaProbeResult`.
- Produces: `validate_media_assets(pack: ContentPack, probe: MediaProbe) -> None`.
- Produces: `parse_single_range(value: str, size: int) -> tuple[int, int] | None`; invalid/unsatisfiable input raises `RangeNotSatisfiable`.

- [ ] **Step 1: Write failing media validation and Range tests**

Cover successful full response, `bytes=0-0`, `bytes=10-`, `bytes=-10`, end clamping, multiple ranges rejected, start beyond EOF returning `416`, wrong MIME/size/SHA rejected, missing Range support rejected, `/media/../` and encoded traversal returning `404`.

- [ ] **Step 2: Run the focused tests and verify RED**

Run: `cd content-service && python3.14 -m pytest tests/test_media_validation.py tests/test_server_media.py tests/test_publication.py -q`

Expected: FAIL because media probing and `/media/` routing do not exist.

- [ ] **Step 3: Implement media probe validation and publication gate**

Keep network access behind `MediaProbe`; tests use a fake. `publication.py` must call `validate_media_assets` before writing pack bytes or switching `manifest.json`, so a media failure leaves the previous manifest untouched.

- [ ] **Step 4: Implement safe static media and Range responses**

Serve only normalized files beneath `<public_dir>/media`. Full GET returns `200`; valid single range returns `206`, `Accept-Ranges: bytes`, exact `Content-Range` and exact `Content-Length`; unsatisfiable range returns `416` with `Content-Range: bytes */<size>`; HEAD returns identical headers without a body.

- [ ] **Step 5: Extend the local fixture builder**

Generate a 3–5 second MP4, a 3–5 second M4A, a WebP poster and a UTF-8 VTT subtitle beneath `build/local-content-fixture/media/`, then write their real byte sizes and SHA-256 values into the local v3 pack. Invoke local `ffmpeg`; fail with a clear prerequisite message if it is unavailable. Generated media stays outside Git.

- [ ] **Step 6: Run service tests and an HTTP smoke; verify GREEN**

Run:

```bash
cd content-service
python3.14 -m pytest tests/test_media_validation.py tests/test_server_media.py tests/test_publication.py tests/test_local_fixture_script.py -q
```

Expected: PASS, including exact `206` and `416` assertions.

- [ ] **Step 7: Commit**

```bash
git add content-service/src/calm_content/media_validation.py content-service/src/calm_content/publication.py content-service/src/calm_content/server.py content-service/tests android-app/scripts/prepare-local-content-fixture.py
git commit -m "feat(content): serve validated range media"
```

### Task 3: Android v3 模型、解码和激活前校验

**Files:**
- Modify: `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentModels.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentDecoder.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/core/validation/ContentValidator.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/data/content/ContentUpdater.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/core/ContentContractV3Test.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/core/ContentValidatorV3Test.kt`
- Modify: `android-app/app/src/androidTest/java/com/example/calmmoment/core/ContentDecoderDeviceCompatibilityTest.kt`

**Interfaces:**
- Produces: Kotlin `ContentFormat`, `DailyPoolPolicy`, `MediaAsset`, `MediaItem` matching Task 1 wire names.
- Changes: `ContentItem` gains `val format: ContentFormat`; v1/v2 implementations return derived values.
- Changes: `ContentPack` gains nullable/backward-defaulted `packId`, `generatedAt`, and `dailyPool` while preserving existing constructor call sites with defaults.
- Changes: `Source` gains `url: String? = null` without breaking v1/v2 constructor call sites.
- Preserves: `ContentDecoder.decodePack(bytes: ByteArray): ContentPack` and `ContentValidator.validatePack(...)` entry points.

- [ ] **Step 1: Write failing Android decoder and validator tests**

Test v3 fixture parity with Python, v1/v2 derived format behavior, invalid MIME/SHA/HTTPS/rights, missing video dimensions/poster, audio without artwork, and updater fallback when a v3 pack is incompatible.

- [ ] **Step 2: Run focused unit tests and verify RED**

Run: `cd android-app && ./gradlew testDebugUnitTest --tests '*ContentContractV3Test' --tests '*ContentValidatorV3Test'`

Expected: FAIL because v3 types are absent.

- [ ] **Step 3: Implement Kotlin models and decoder**

Use sealed/runtime item types already established by the project; add a `MediaItem` rather than overloading `GuidedItem`. Preserve unknown-item decoding so old clients can reject safely without crashing.

- [ ] **Step 4: Implement validation and update fallback**

Mirror service validation exactly. A rejected v3 remote pack must not replace cached compatible content. Do not perform network media probes on app startup.

- [ ] **Step 5: Run compatibility tests and verify GREEN**

Run: `cd android-app && ./gradlew testDebugUnitTest --tests '*ContentContract*' --tests '*ContentValidator*' --tests '*ContentUpdaterTest'`

Expected: all v1/v2/v3 and updater tests PASS.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/core android-app/app/src/main/java/com/example/calmmoment/data/content/ContentUpdater.kt android-app/app/src/test android-app/app/src/androidTest
git commit -m "feat(android): decode multimedia content v3"
```

### Task 4: 稳定的每用户每日 3–7 条抽取算法

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/domain/daily/DailyPoolModels.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/domain/daily/DailyPoolGenerator.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/domain/daily/DailyPoolGeneratorTest.kt`

**Interfaces:**
- Consumes: `ContentPack`, `ContentFormat`, `DailyPoolPolicy`, `ContentItem` from Task 3.
- Produces: `DailyPoolSnapshot(localDate: LocalDate, packId: String, policyVersion: Int, targetSize: Int, itemIds: List<String>, displayOrder: List<String>, cursor: Int, round: Int)`.
- Produces: `DailyPoolGenerator.generate(pack: ContentPack, installId: String, localDate: LocalDate): DailyPoolSnapshot`.
- Produces: `DailyPoolGenerator.reconcile(existing: DailyPoolSnapshot, pack: ContentPack, installId: String): DailyPoolSnapshot`.
- Produces: `DailyPoolGenerator.advance(pool: DailyPoolSnapshot): DailyPoolSnapshot`.

- [ ] **Step 1: Write deterministic failing tests**

Add named tests for same input stability, different install/date divergence, inclusive size 3–7, eligible shortage without duplication, zero-weight exclusion, positive-weight normalization, two-format diversity, unavoidable single-format fallback, no-replacement order, reshuffle only after exhaustion, round-boundary no immediate repeat, and same-day reconcile preserving valid relative order while removing disabled/current items and filling deterministically.

- [ ] **Step 2: Run the focused test and verify RED**

Run: `cd android-app && ./gradlew testDebugUnitTest --tests '*DailyPoolGeneratorTest'`

Expected: FAIL because the daily package does not exist.

- [ ] **Step 3: Implement stable seed and weighted sampling**

Seed exactly from UTF-8 `installId|YYYY-MM-DD|packId|policyVersion`, SHA-256 it, and drive a deterministic PRNG. Use weighted sampling without replacement; diversity correction replaces the last sampled item with a deterministically selected eligible item of another positive-weight format.

- [ ] **Step 4: Implement reconcile and deck progression**

Reconcile must never force ordinary new content into an otherwise valid same-day pool. `advance` changes only order/cursor/round; if size > 1, a new round's first ID must differ from the previous round's last ID.

- [ ] **Step 5: Run focused and randomized invariant tests; verify GREEN**

Run: `cd android-app && ./gradlew testDebugUnitTest --tests '*DailyPoolGeneratorTest'`

Expected: PASS across a loop of at least 500 deterministic install/date seeds with no duplicates and all size/diversity invariants satisfied.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/domain/daily android-app/app/src/test/java/com/example/calmmoment/domain/daily
git commit -m "feat(android): generate stable daily content pools"
```

### Task 5: 匿名安装标识、每日池持久化与 Coordinator 接入

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/data/daily/DailyPoolStore.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/data/daily/DataStoreDailyPoolStore.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/data/daily/DataStoreDailyPoolStoreTest.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentCoordinator.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentViewModel.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/AppGraph.kt`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/feature/moment/MomentCoordinatorTest.kt`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/feature/moment/MomentViewModelTest.kt`

**Interfaces:**
- Consumes: `DailyPoolGenerator` and `DailyPoolSnapshot` from Task 4.
- Produces: `DailyPoolStore.installId(): String`, `load(): DailyPoolSnapshot?`, `save(snapshot: DailyPoolSnapshot)`.
- Produces: `DailyDeck(items: List<ContentItem>, currentIndex: Int, snapshot: DailyPoolSnapshot)`.
- Changes: `MomentCoordinator.open(now: Instant, zoneId: ZoneId): DailyDeck`.
- Produces: `MomentCoordinator.onPageChanged(index: Int)` and `MomentUiState.Ready(deck: DailyDeck)`.

- [ ] **Step 1: Write failing persistence and coordinator tests**

Assert install ID is generated once as a random UUID and never contains hardware IDs; serialized state round-trips; corrupt state returns null; same local day restores and reconciles; local date change rebuilds; timezone change uses the newly supplied `ZoneId`; valid current position survives refresh; removed item selects the nearest surviving index; background/foreground alone does not regenerate or advance.

- [ ] **Step 2: Run focused tests and verify RED**

Run: `cd android-app && ./gradlew testDebugUnitTest --tests '*DailyPoolStoreTest' --tests '*MomentCoordinatorTest' --tests '*MomentViewModelTest'`

Expected: FAIL because the daily store and deck state are absent.

- [ ] **Step 3: Implement DataStore persistence and migration**

Use new `daily_*` keys. Leave existing `SessionStore` keys readable for one upgrade; if no daily state exists, ignore the old single-item cursor after deriving no more than a preferred initial item. Migration must be idempotent and must not delete cached packs.

- [ ] **Step 4: Integrate daily open, refresh and page changes**

Resolve `LocalDate.now(zoneId)` at each `open` and foreground resume. Background content refresh calls `reconcile`; emergency-disabled items disappear immediately, ordinary new items wait until the next day unless needed to fill a gap.

- [ ] **Step 5: Run focused tests and verify GREEN**

Run: `cd android-app && ./gradlew testDebugUnitTest --tests '*DataStoreDailyPoolStoreTest' --tests '*MomentCoordinatorTest' --tests '*MomentViewModelTest'`

Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/data/daily android-app/app/src/main/java/com/example/calmmoment/feature/moment android-app/app/src/main/java/com/example/calmmoment/AppGraph.kt android-app/app/src/test
git commit -m "feat(android): persist per-install daily decks"
```

### Task 6: Media3 单实例播放、LRU 缓存与完整性状态机

**Files:**
- Modify: `android-app/gradle/libs.versions.toml`
- Modify: `android-app/app/build.gradle.kts`
- Create: `android-app/app/src/main/java/com/example/calmmoment/media/MediaCache.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/media/MediaPlaybackController.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/media/ExoMediaPlaybackController.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/media/MediaCacheKeyTest.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/media/MediaPlaybackControllerTest.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/AppGraph.kt`

**Interfaces:**
- Consumes: `MediaAsset` and `MediaItem` from Task 3.
- Produces: `MediaCacheKey.forAsset(asset: MediaAsset): String` as lowercase SHA-256 of `asset.sha256 + "|" + asset.mediaUrl`.
- Produces: `MediaPlaybackState` with `IDLE`, `READY`, `PLAYING`, `PAUSED`, `ENDED`, `UNAVAILABLE`, `VERIFYING`, `CORRUPT` plus position/duration/error category.
- Produces: `MediaPlaybackController.prepare(item)`, `play()`, `pause()`, `seekTo(ms)`, `retry()`, `detach()`, `release()` and observable `StateFlow<MediaPlaybackState>`.
- Produces: one process-level `SimpleCache` using `LeastRecentlyUsedCacheEvictor(512L * 1024L * 1024L)` and `StandaloneDatabaseProvider`.

- [ ] **Step 1: Add dependency aliases and failing pure-state tests**

Pin Media3 to `1.11.1` and Coil to `3.6.3`. Add Media3 ExoPlayer, datasource OkHttp, database, UI Compose Material3 and Coil Compose/network OkHttp. Test cache key stability/difference, click-to-play, pause/seek/end/replay, detach pause, offline cached/uncached behavior, partial cache not marked complete, full cache SHA success, SHA failure eviction and exactly one automatic retry.

- [ ] **Step 2: Run focused tests and verify RED**

Run: `cd android-app && ./gradlew testDebugUnitTest --tests '*MediaCacheKeyTest' --tests '*MediaPlaybackControllerTest'`

Expected: FAIL because the media package is absent.

- [ ] **Step 3: Implement cache and data-source graph**

Create one `SimpleCache` per process and a `CacheDataSource.Factory` backed by the existing OkHttp client. Never create two `SimpleCache` instances for the same directory. Use cache resource removal, not raw directory deletion.

- [ ] **Step 4: Implement controller state machine and verifier**

Do not call `play()` from `prepare()`. When cached spans cover declared `byteSize`, read the cached resource through the cache data source, hash it, and retain or evict. Persist the “already automatically retried” flag only for the current media preparation; manual retry resets it.

- [ ] **Step 5: Run focused tests and verify GREEN**

Run: `cd android-app && ./gradlew testDebugUnitTest --tests '*MediaCacheKeyTest' --tests '*MediaPlaybackControllerTest'`

Expected: PASS.

- [ ] **Step 6: Commit**

```bash
git add android-app/gradle/libs.versions.toml android-app/app/build.gradle.kts android-app/app/src/main/java/com/example/calmmoment/media android-app/app/src/main/java/com/example/calmmoment/AppGraph.kt android-app/app/src/test/java/com/example/calmmoment/media
git commit -m "feat(android): add cached single-session media playback"
```

### Task 7: 视频内容页面

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/media/VideoMoment.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/media/MediaTextSheet.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/RendererRegistry.kt`
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/feature/media/VideoMomentTest.kt`

**Interfaces:**
- Consumes: `MediaItem`, `MediaPlaybackController`, `MediaPlaybackState`.
- Produces: `VideoMoment(item: MediaItem, controller: MediaPlaybackController, isActive: Boolean, modifier: Modifier = Modifier)`.
- Produces: `MediaTextSheet(title: String, transcript: String?, source: Source?, onDismiss: () -> Unit)`.
- Changes: `RendererKind` gains `VIDEO` and registry maps only `video_player` + `VIDEO` format to it.

- [ ] **Step 1: Write failing Compose UI tests**

Assert poster keeps declared aspect ratio with `ContentScale.Fit`; no player surface or network play before tapping; one play button; tap calls play; pause/resume/seek/replay controls; subtitles toggle only when VTT exists; transcript/source sheet is low-emphasis and clickable; unavailable state keeps content visible with “暂时无法播放” and retry; recommendations/share/next controls are absent.

- [ ] **Step 2: Run the instrumentation test and verify RED**

Run: `cd android-app && ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.feature.media.VideoMomentTest`

Expected: FAIL because `VideoMoment` is absent.

- [ ] **Step 3: Implement the video renderer**

Use Coil only for poster loading and Media3 `PlayerSurface`/Material3 progress controls after the user initiates playback. Keep video inline; fit rather than crop; fade controls after inactivity without hiding accessibility semantics.

- [ ] **Step 4: Run the instrumentation test and verify GREEN**

Run the same `connectedDebugAndroidTest` command.

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/feature/media android-app/app/src/main/java/com/example/calmmoment/feature/moment/RendererRegistry.kt android-app/app/src/androidTest/java/com/example/calmmoment/feature/media/VideoMomentTest.kt
git commit -m "feat(android): render calm inline video moments"
```

### Task 8: 音频内容页面

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/media/AudioMoment.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/RendererRegistry.kt`
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/feature/media/AudioMomentTest.kt`

**Interfaces:**
- Consumes: `MediaItem`, `MediaPlaybackController`, `MediaPlaybackState`, `MediaTextSheet`.
- Produces: `AudioMoment(item: MediaItem, controller: MediaPlaybackController, isActive: Boolean, modifier: Modifier = Modifier)`.
- Changes: `RendererKind` gains `AUDIO` and registry maps only `audio_player` + `AUDIO` format to it.

- [ ] **Step 1: Write failing Compose UI tests**

Assert the breathing-ring visual is static before playback and subtly animated/progressed while playing; no autoplay; tap play; pause/seek/remaining time; transcript/source; optional artwork fallback; offline unavailable/retry; no waveform, playlist, next, share or favorite actions.

- [ ] **Step 2: Run the instrumentation test and verify RED**

Run: `cd android-app && ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.feature.media.AudioMomentTest`

Expected: FAIL because `AudioMoment` is absent.

- [ ] **Step 3: Implement the audio renderer**

Reuse the current brand breath-ring geometry and warm palette. Tie only low-amplitude progress/breath motion to playback; respect system animation scale and render a static state when animations are disabled.

- [ ] **Step 4: Run the instrumentation test and verify GREEN**

Run the same `connectedDebugAndroidTest` command.

Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/feature/media/AudioMoment.kt android-app/app/src/main/java/com/example/calmmoment/feature/moment/RendererRegistry.kt android-app/app/src/androidTest/java/com/example/calmmoment/feature/media/AudioMomentTest.kt
git commit -m "feat(android): render calm audio moments"
```

### Task 9: 纵向每日内容分页、播放器所有权与生命周期

**Files:**
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentScreen.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentViewModel.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/MainActivity.kt`
- Modify: `android-app/app/src/androidTest/java/com/example/calmmoment/DebugContentReviewTest.kt`
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/MediaLifecycleTest.kt`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/feature/moment/MomentViewModelTest.kt`

**Interfaces:**
- Consumes: `DailyDeck`, `RendererKind.VIDEO/AUDIO`, and one app-scoped `MediaPlaybackController`.
- Produces: `MomentViewModel.onPageChanged(index: Int)` and `MomentViewModel.onAppBackgrounded()` behavior that persists the cursor and pauses media.
- Enforces: only the settled visible page receives `isActive=true`; all other pages receive `false` and cannot play.

- [ ] **Step 1: Write failing pager and lifecycle tests**

Assert 3–7 pages reflect `displayOrder`; swiping persists the index; settling on another page pauses previous media before preparing new media; rapid swipes cannot leave two active sessions; background/rotation/process recreation never auto-resumes sound; coming back the same day preserves page; crossing local midnight rebuilds; reaching the end triggers only the next deterministic round, without a “换一个” control.

- [ ] **Step 2: Run focused tests and verify RED**

Run:

```bash
cd android-app
./gradlew testDebugUnitTest --tests '*MomentViewModelTest'
./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.MediaLifecycleTest
```

Expected: FAIL because the production screen still owns one item rather than a daily deck.

- [ ] **Step 3: Integrate `VerticalPager` and renderer dispatch**

Use stable item IDs as pager keys. The pager callback first pauses/detaches the shared controller, then persists the new index, then prepares media only after the new page is settled. Text and breathing pages never touch the controller.

- [ ] **Step 4: Bind process lifecycle and restoration**

On `ON_STOP`, pause and persist. On `ON_START`, re-run date/zone reconciliation but remain paused. Save only content/deck state; never serialize a playing flag as permission to resume audio.

- [ ] **Step 5: Run focused tests and verify GREEN**

Run the commands from Step 2 plus:

`cd android-app && ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.DebugContentReviewTest`

Expected: PASS and no autoplay in any recreation path.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/feature/moment android-app/app/src/main/java/com/example/calmmoment/MainActivity.kt android-app/app/src/test android-app/app/src/androidTest
git commit -m "feat(android): browse the stable daily multimedia deck"
```

### Task 10: 集成 fixture、回归验证与本地验收说明

**Files:**
- Create: `contracts/bundled/initial-pack.v3.json`
- Modify: `android-app/app/src/androidTest/java/com/example/calmmoment/ContentUpdateIntegrationTest.kt`
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/MultimediaContentIntegrationTest.kt`
- Create: `docs/danfang-multimedia-local-acceptance.md`
- Modify: `content-service/README.md`

**Interfaces:**
- Consumes all prior task interfaces.
- Produces one repeatable local command sequence that starts the v3 service, verifies Range, builds the app and exercises all four formats on an emulator.
- Does not install on the user's physical phone or deploy externally.

- [ ] **Step 1: Write failing end-to-end integration tests**

Assert the app downloads and activates a valid v3 pack, keeps v2 on invalid-v3 update, generates a daily pool containing at least two formats under the fixture policy, opens all four renderer kinds, plays the local video/audio only after taps, replays cached media with the server stopped, and shows retry for uncached offline media without replacing the item.

- [ ] **Step 2: Run the integration tests and verify RED**

Run: `cd android-app && ./gradlew connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.MultimediaContentIntegrationTest`

Expected: FAIL until the v3 bundled/local fixture is wired.

- [ ] **Step 3: Build the final v3 fixture and document exact local commands**

The acceptance doc must distinguish service test, Android unit test, emulator playback, physical-device installation, cloud deployment and release as separate proof rungs. Include media cache reset instructions that use app data/cache APIs, not broad filesystem deletion.

- [ ] **Step 4: Run the complete service verification**

Run:

```bash
cd content-service
python3.14 -m pytest -q
```

Expected: all service tests PASS.

- [ ] **Step 5: Run the complete Android verification and verify GREEN**

Run:

```bash
cd android-app
./gradlew testDebugUnitTest lintDebug assembleDebug
./gradlew connectedDebugAndroidTest
```

Expected: unit tests, lint, build and emulator instrumentation all PASS.

- [ ] **Step 6: Perform manual emulator acceptance**

Verify portrait/landscape/square poster fit; play/pause/seek/replay; subtitles/transcript/source; audio breath-ring; cached offline playback; uncached offline retry; rapid vertical swipes; background/foreground silence; same-day persistence; simulated next-day pool regeneration. Record observed device/API level and screenshots in the acceptance doc.

- [ ] **Step 7: Commit**

```bash
git add contracts/bundled/initial-pack.v3.json android-app/app/src/androidTest content-service/README.md docs/danfang-multimedia-local-acceptance.md
git commit -m "test: verify multimedia daily pool end to end"
```

---

## Final Review Gate

After Task 10, run `superpowers:requesting-code-review` against the full branch. Fix only verified findings, then run `superpowers:verification-before-completion` and report each proof rung separately. Do not install on the Huawei phone until the user gives a new explicit installation instruction after seeing the completed verification report.
