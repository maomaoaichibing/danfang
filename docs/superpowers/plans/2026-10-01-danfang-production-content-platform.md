# Danfang Production Content Platform Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ship a production-capable Danfang Android client and Tencent Cloud content pipeline that deliver a per-install daily pool of 3–7 weighted breathing, text, audio, and video items without a computer or USB connection.

**Architecture:** Keep selection private and deterministic on Android. Publish immutable content packs through an HTTPS Nginx content host, store immutable media in Tencent COS, and use validation plus atomic release switching so a failed update never replaces the last valid experience.

**Tech Stack:** Kotlin, Jetpack Compose, DataStore, OkHttp, Media3; Python 3.11+, pytest, Tencent COS Python SDK; Nginx, SSH/SCP, Tencent Cloud CVM/COS.

**Spec:** `docs/superpowers/specs/2026-10-01-danfang-production-content-platform-design.md`

## Global Constraints

- Preserve all existing uncommitted visual/font work; never reset, clean, overwrite, or include it in a feature commit without an exact path review.
- Android remains native with `minSdk 26`, `targetSdk 36`, Java 17, Media3, OkHttp, DataStore, and LXGW WenKai.
- Release generates one stable per-install pool per local date; Debug remote-review mode regenerates only on a true process cold start.
- A production v3 pack must have at least 7 currently eligible items whose format weight is positive.
- Release accepts only HTTPS content and media URLs on explicit host allowlists; cleartext stays limited to the debug local fixture.
- Media starts only after a tap, and at most one media item may play at a time.
- Published pack versions and COS object keys are immutable; publication changes the manifest pointer only after every check passes.
- The client never uploads `installId`, daily selections, playback history, or dwell time.
- Do not add a CMS, account system, database, analytics SDK, push notifications, ads, live transcoding, or recommendation service.
- Cloud writes, DNS or certificate changes, production switching, device installation, signing, upload, review, and publication each require action-time confirmation against exact targets.

## Review Focus

- A Debug Activity recreation, rotation, or background/foreground transition must not look like a process cold start; Task 2 adds a coordinator test for first-open-only regeneration.
- A pack with many enabled items but fewer than 7 eligible positive-weight items must be rejected before manifest mutation; Task 1 pins this publication gate.
- Re-uploading the same COS object must be idempotent, while the same key with different bytes must fail without overwrite; Task 4 tests both paths.
- A candidate that passes local validation but fails public manifest, digest, or media Range readback must not become current; Task 5 tests the release switch guard.
- A valid HTTPS URL on an unapproved content or media host must be rejected, not silently accepted; Task 3 covers both allowlists.

---

### Task 1: Enforce the production v3 publication gate

**Files:**
- Modify: `content-service/src/calm_content/validation.py:173-242`
- Modify: `content-service/src/calm_content/publication.py:24-82`
- Modify: `content-service/tests/test_contract_v3.py`
- Modify: `content-service/tests/test_publication.py`

**Interfaces:**
- Consumes: existing `ContentPack`, `DailyPoolPolicy`, `validate_pack(...)`, and `publish_pack(...)`.
- Produces: `validate_publishable_v3(pack: ContentPack, now: datetime) -> None`, called by `publish_pack` only for schema v3.

- [ ] **Step 1: Write failing tests for the seven-item production threshold**

```python
def test_publishable_v3_requires_seven_eligible_positive_weight_items():
    with pytest.raises(ContractError) as caught:
        validate_publishable_v3(pack_with_six_eligible_items(), NOW)
    assert caught.value.code == "insufficient_publishable_items"

def test_disabled_expired_and_zero_weight_items_do_not_satisfy_threshold():
    with pytest.raises(ContractError) as caught:
        validate_publishable_v3(pack_with_only_six_effectively_eligible_items(), NOW)
    assert caught.value.code == "insufficient_publishable_items"
```

- [ ] **Step 2: Run the focused tests and verify they fail**

Run from repository root: `PYTHONPATH=content-service/src python3 -m pytest content-service/tests/test_contract_v3.py content-service/tests/test_publication.py -q`

Expected: FAIL because `validate_publishable_v3` does not exist and publication still accepts undersized v3 packs.

- [ ] **Step 3: Implement the production-only gate**

Add `validate_publishable_v3(pack: ContentPack, now: datetime) -> None`. Count items only when they are supported, enabled, `random_safe`, currently valid, and their format has a positive configured weight. Raise `ContractError("insufficient_publishable_items", "$pack.items", "production publication requires at least 7 eligible items")` below seven. Keep ordinary schema validation and local fixtures able to represent smaller packs.

- [ ] **Step 4: Update v3 publication fixtures to contain seven valid entries and assert manifest preservation on failure**

The failing-publication test must pre-create a previous manifest, call `publish_pack`, and assert that the manifest bytes and release directory remain unchanged after the new gate rejects the candidate.

- [ ] **Step 5: Run the focused suite and commit**

Run: `PYTHONPATH=content-service/src python3 -m pytest content-service/tests/test_contract_v3.py content-service/tests/test_publication.py -q`

Expected: all selected tests PASS.

Commit exact paths with message: `feat(content): enforce production daily pool supply`

### Task 2: Add true process-cold-start Debug regeneration

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/domain/daily/DailyPoolOpenPolicy.kt`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/domain/daily/DailyPoolGenerator.kt:15-40`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentCoordinator.kt:26-72`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/AppGraph.kt:46-91`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/domain/daily/DailyPoolGeneratorTest.kt`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/feature/moment/MomentCoordinatorTest.kt`

**Interfaces:**
- Consumes: `DailyPoolStore`, `DailyPoolGenerator.generate`, process-scoped `AppGraph` singleton.
- Produces: `data class DailyPoolOpenPolicy(val regenerateOnFirstOpen: Boolean, val seedSalt: String?)`; `DailyPoolOpenPolicy.Release`; `DailyPoolOpenPolicy.debug(processNonce: String)`; `DailyPoolGenerator.generate(..., seedSalt: String? = null)`.

- [ ] **Step 1: Write failing seed and lifecycle tests**

```kotlin
@Test fun `release seed is stable while debug process nonce changes selection`() {
    assertEquals(releaseA, releaseB)
    assertNotEquals(debugProcessA.itemIds, debugProcessB.itemIds)
}

@Test fun `debug policy regenerates only first open in one coordinator process`() = runTest {
    val first = coordinator.open(now, zone)
    val resumed = coordinator.open(now.plusSeconds(60), zone)
    assertEquals(first.snapshot, resumed.snapshot)
    assertEquals(1, store.forcedGenerationCount)
}
```

- [ ] **Step 2: Run tests and verify the missing policy/seed failures**

Run from `android-app`: `ANDROID_HOME=/Users/zhangxiaohei/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests '*DailyPoolGeneratorTest' --tests '*MomentCoordinatorTest'`

Expected: FAIL because the policy and seed salt are absent.

- [ ] **Step 3: Implement the seed salt and first-open policy**

Pass the nullable seed salt into the existing SHA-256 seed parts. In `MomentCoordinator`, ignore the stored same-day snapshot only on the first v3 `open` when `regenerateOnFirstOpen=true`; mark that first open consumed before any later Activity/background call. Do not clear DataStore, `installId`, pack cache, or media cache.

- [ ] **Step 4: Wire one UUID nonce per Debug remote-content process**

`AppGraph.create` supplies `DailyPoolOpenPolicy.debug(UUID.randomUUID().toString())` only when `BuildConfig.DEBUG` and a remote/local content config is active. Release supplies `DailyPoolOpenPolicy.Release`. The default static Debug content-review screen remains unchanged.

- [ ] **Step 5: Run daily-pool and coordinator tests and commit**

Run: `ANDROID_HOME=/Users/zhangxiaohei/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests '*DailyPoolGeneratorTest' --tests '*MomentCoordinatorTest' --tests '*MomentViewModelTest'`

Expected: BUILD SUCCESSFUL.

Commit exact paths with message: `feat(android): refresh debug pool on process cold start`

### Task 3: Replace the production placeholder with strict build-time configuration

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/config/ProductionContentConfig.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/config/ProductionContentConfigTest.kt`
- Modify: `android-app/app/build.gradle.kts:11-37`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/AppGraph.kt:25-74`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/MainActivity.kt:22-33`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/core/validation/ContentValidator.kt:245-283`
- Modify: `android-app/app/src/main/java/com/example/calmmoment/data/content/ContentRepository.kt:29-73`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/core/ContentValidatorV3Test.kt`
- Modify: `android-app/app/src/test/java/com/example/calmmoment/data/content/ManifestClientTest.kt`

**Interfaces:**
- Consumes: Gradle properties `danfangContentManifestUrl`, `danfangContentHosts`, `danfangMediaHosts`; current `RemoteContentConfig` and content validation.
- Produces: `ProductionContentConfig.parse(manifestUrl: String, contentHosts: Set<String>, mediaHosts: Set<String>) -> RemoteContentConfig`; `ProductionContentConfig.fromBuildConfig() -> RemoteContentConfig`; separate `contentHosts` and `mediaHosts` allowlists; Gradle task `verifyProductionIdentity`.

- [ ] **Step 1: Write failing configuration and host-allowlist tests**

```kotlin
@Test fun `production config rejects cleartext manifest`() = assertFailsWith<IllegalArgumentException> {
    ProductionContentConfig.parse("http://content.example.cn/v1/manifest.json", setOf("content.example.cn"), setOf("media.example.cn"))
}

@Test fun `v3 rejects https media from unapproved host`() {
    assertEquals("unapproved_media_host", invalidResult.errors.first().code)
}
```

- [ ] **Step 2: Run focused tests and verify failure**

Run: `ANDROID_HOME=/Users/zhangxiaohei/Library/Android/sdk ./gradlew :app:testDebugUnitTest --tests '*ProductionContentConfigTest' --tests '*ContentValidatorV3Test' --tests '*ManifestClientTest'`

Expected: FAIL for missing configuration parser and media-host validation.

- [ ] **Step 3: Implement typed production configuration**

Parse one HTTPS manifest URL plus non-empty content/media host sets. Make `MainActivity` use `ProductionContentConfig.fromBuildConfig()` instead of `ProductionPlaceholder` outside explicit debug local-content injection. Pass media hosts into `ContentRepository` validation; keep the existing cleartext exception only for the injected debug host.

- [ ] **Step 4: Add Gradle BuildConfig fields and release identity guard**

Read the three production properties without embedding credentials. `verifyProductionIdentity` fails when `applicationId == "com.example.calmmoment"`, the URL is not HTTPS, or host lists are empty. Make signed/production release tasks depend on this guard, while Debug tests remain buildable with explicit safe invalid defaults.

- [ ] **Step 5: Run focused tests, Debug build, and commit**

Run: `ANDROID_HOME=/Users/zhangxiaohei/Library/Android/sdk ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug`

Expected: BUILD SUCCESSFUL; no Release claim is made until real production values and final `applicationId` are approved.

Commit exact paths with message: `feat(android): require approved production content hosts`

### Task 4: Add immutable Tencent COS media publication

**Files:**
- Create: `content-service/src/calm_content/cos_media.py`
- Create: `content-service/tests/test_cos_media.py`
- Modify: `content-service/src/calm_content/cli.py:20-138`
- Modify: `content-service/pyproject.toml`
- Modify: `content-service/README.md`

**Interfaces:**
- Consumes: local reviewed media file, public media base URL, COS bucket/region, credentials from environment only.
- Produces: `MediaUploadSpec(path: Path, kind: str, object_prefix: str, public_base_url: str, mime_type: str)`, `MediaUploadResult`; `upload_immutable_media(spec: MediaUploadSpec, client: CosClient, probe: MediaProbe) -> MediaUploadResult`; CLI command `upload-media` that prints JSON metadata for a content-pack entry.

- [ ] **Step 1: Write fake-client tests for immutable object behavior**

```python
def test_same_digest_existing_object_is_idempotent():
    result = upload_immutable_media(spec, existing_same_digest_client, probe)
    assert result.uploaded is False

def test_existing_object_with_different_digest_is_never_overwritten():
    with pytest.raises(MediaUploadError) as caught:
        upload_immutable_media(spec, existing_different_digest_client, probe)
    assert caught.value.code == "immutable_object_conflict"
```

Also assert object keys contain the lowercase SHA-256, credentials never appear in results/errors, and post-upload public readback must match MIME, bytes, digest, and video Range support.

- [ ] **Step 2: Run the new test and verify failure**

Run: `PYTHONPATH=content-service/src python3 -m pytest content-service/tests/test_cos_media.py -q`

Expected: FAIL because the COS publisher does not exist.

- [ ] **Step 3: Implement a protocol-backed uploader and lazy Tencent SDK adapter**

Keep the core testable through `CosClient` and `MediaProbe` protocols. Add `cos-python-sdk-v5` as an optional `cos` dependency and import it only in the real adapter. Build object keys as `<prefix>/<kind>/<sha256><normalized-extension>`, set immutable cache headers and the exact content type, then perform public readback before returning metadata.

- [ ] **Step 4: Add the CLI without secret-bearing arguments**

Read `TENCENT_SECRET_ID`, `TENCENT_SECRET_KEY`, `TENCENT_COS_BUCKET`, and `TENCENT_COS_REGION` from the process environment. Accept file, kind, prefix, and public base URL as ordinary arguments. Missing configuration must list variable names only, never values.

- [ ] **Step 5: Run content-service tests and commit**

Run: `PYTHONPATH=content-service/src python3 -m pytest content-service/tests -q`

Expected: all tests PASS.

Commit exact paths with message: `feat(content): publish immutable media to Tencent COS`

### Task 5: Build auditable CVM release bundles and guarded switching

**Files:**
- Create: `content-service/src/calm_content/release_bundle.py`
- Create: `content-service/tests/test_release_bundle.py`
- Create: `ops/content-platform/nginx/danfang-content.conf.template`
- Create: `ops/content-platform/deploy-release.sh`
- Create: `ops/content-platform/rollback-release.sh`
- Create: `ops/content-platform/verify-public.sh`
- Create: `ops/content-platform/logrotate/danfang-content`
- Modify: `content-service/src/calm_content/cli.py`
- Modify: `content-service/README.md`

**Interfaces:**
- Consumes: a validated published `v1` tree, exact release ID, content base URL, candidate server path.
- Produces: `build_release_bundle(public_root: Path, release_root: Path, release_id: str, built_at: datetime) -> ReleaseBundle`; `guarded_switch(candidate: Path, current: Path, public_checker: Callable[[], CheckReport]) -> SwitchResult`; CLI `prepare-release`; scripts requiring explicit `DANFANG_RELEASE_ID`, `DANFANG_SERVER`, `DANFANG_RELEASE_ROOT`, and `DANFANG_PUBLIC_BASE_URL`.

- [ ] **Step 1: Write failing release-bundle and switch-guard tests**

```python
def test_bundle_contains_manifest_pack_and_secret_free_metadata():
    bundle = build_release_bundle(...)
    assert bundle.manifest_path.is_file()
    assert bundle.metadata["sha256"] == expected_sha
    assert "secret" not in json.dumps(bundle.metadata).lower()

def test_public_check_failure_prevents_current_switch():
    result = guarded_switch(candidate, current, public_checker=failing_checker)
    assert result.switched is False
    assert current.resolve() == previous
```

- [ ] **Step 2: Run tests and verify failure**

Run: `PYTHONPATH=content-service/src python3 -m pytest content-service/tests/test_release_bundle.py -q`

Expected: FAIL because release bundle and switch guard are missing.

- [ ] **Step 3: Implement deterministic release metadata and prepare-release CLI**

Metadata contains release ID, content version, manifest SHA-256, pack SHA-256, build timestamp, item count, and media-host summary. Refuse an existing release ID with different bytes. Do not copy credentials or local absolute paths.

- [ ] **Step 4: Add Nginx and deployment scripts**

Nginx serves `/healthz`, `/readyz`, `/v1/manifest.json`, and immutable packs from a `current` symlink. Deployment uploads to `releases/<release-id>`, runs local/server checks, atomically replaces `current`, then runs public checks and automatically restores the prior symlink if any public check fails; it retains `previous` and prints the exact rollback command. Add bounded Nginx log rotation. Scripts refuse empty targets and require the supplied confirmation release ID to match bundle metadata.

- [ ] **Step 5: Test shell syntax, release behavior, and commit**

Run: `bash -n ops/content-platform/deploy-release.sh ops/content-platform/rollback-release.sh ops/content-platform/verify-public.sh`

Run: `PYTHONPATH=content-service/src python3 -m pytest content-service/tests/test_release_bundle.py content-service/tests/test_publication.py content-service/tests/test_self_check.py -q`

Expected: shell syntax valid and all selected tests PASS.

Commit exact paths with message: `feat(ops): add atomic Danfang content releases`

### Task 6: Prove the integrated client/content contract locally

**Files:**
- Modify: `android-app/scripts/prepare-local-content-fixture.py`
- Modify: `android-app/app/src/androidTest/java/com/example/calmmoment/ContentUpdateIntegrationTest.kt`
- Modify: `android-app/app/src/androidTest/java/com/example/calmmoment/DebugNetworkSecurityTest.kt`
- Modify: `docs/danfang-multimedia-local-acceptance.md`
- Modify: `android-app/README.md`

**Interfaces:**
- Consumes: Tasks 1–5 production gate, Debug policy, strict hosts, media publishing metadata, and release layout.
- Produces: repeatable local fixture and emulator acceptance proving the same manifest/pack/media contract used in production.

- [ ] **Step 1: Extend integration tests before changing the fixture**

Add assertions that the first Debug process gets a 3–7 item pool, a second Activity start in the same process preserves it, a separate instrumentation process gets a new nonce, manifest activation preserves valid same-day survivors, and cleartext remains limited to `10.0.2.2` in Debug.

- [ ] **Step 2: Run the connected tests and capture the expected fixture failure**

Run from `android-app`: `ANDROID_SERIAL=emulator-5554 ANDROID_HOME=/Users/zhangxiaohei/Library/Android/sdk ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.ContentUpdateIntegrationTest,com.example.calmmoment.DebugNetworkSecurityTest`

Expected: FAIL until the fixture emits at least seven eligible items and the new process policy is observable.

- [ ] **Step 3: Update the fixture and documentation**

Generate a schema-v3 pack with at least seven eligible items across all four formats, immutable media paths, correct digests, and Range-serving local media. Document process-stop versus Activity recreation commands and the proof boundary.

- [ ] **Step 4: Run full local verification**

Run from repository root: `PYTHONPATH=content-service/src python3 -m pytest content-service/tests -q`

Run from `android-app`: `ANDROID_HOME=/Users/zhangxiaohei/Library/Android/sdk ./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:connectedDebugAndroidTest`

Expected: Python suite PASS; Android unit tests, Lint, Debug APK, and connected tests BUILD SUCCESSFUL.

- [ ] **Step 5: Commit the integration proof**

Commit exact paths with message: `test: verify Danfang production content contract locally`

### Task 7: Audit cloud targets and bind the exact deployment proposal

**Files:**
- Create: `docs/operations/danfang-production-preflight.md`

**Interfaces:**
- Consumes: read-only Tencent/CVM/COS/DNS state plus the release bundle from Task 5.
- Produces: one exact deployment proposal naming server, domain, certificate path/status, COS bucket/prefix, media base URL, release ID, current version, disk/log capacity, switch command, and rollback command.

- [ ] **Step 1: Perform read-only capacity and isolation checks**

Check the candidate CVM CPU/memory/disk, Nginx config, existing BSL/Qiushou processes, ports, release directories, log rotation, DNS, certificate coverage, and COS availability. Do not create resources, upload files, edit DNS, reload Nginx, or switch releases.

- [ ] **Step 2: Decide reuse versus a dedicated CVM using evidence**

Reuse is allowed only when capacity is healthy and Danfang receives an independent server block, directory, logs, and rollback chain. Otherwise propose a dedicated CVM. In both cases require an independent COS bucket or top-level prefix with separate lifecycle/permissions.

- [ ] **Step 3: Write the exact preflight record and request action-time confirmation**

The record contains no secrets. Stop with a concrete proposal; user confirmation must bind to the exact host/domain/COS/release and authorizes only the listed cloud changes.

- [ ] **Step 4: Commit the read-only record**

Commit exact path with message: `docs(ops): record Danfang production preflight`

### Task 8: Deploy the confirmed release and verify public delivery

**Files:**
- Create: `docs/operations/danfang-production-release-<release-id>.md`
- Create: `contracts/releases/danfang-production-<contentVersion>.v3.json`
- Modify only if evidence requires a tested fix: files owned by Tasks 1–6.

**Interfaces:**
- Consumes: the exact confirmed proposal from Task 7 and deployment tooling from Tasks 4–5.
- Produces: deployed HTTPS content service, immutable COS media, retained previous release, and a secret-free release record.

- [ ] **Step 1: Re-read exact confirmation and re-run preflight immediately before writes**

Abort if host, domain, bucket/prefix, current version, certificate, disk state, or candidate hash differs from the confirmed proposal.

- [ ] **Step 2: Upload immutable media and validate public readback**

For each media object verify HTTP 200 full read, correct MIME/length/SHA-256, and HTTP 206 Range behavior for video before publishing the pack. Materialize the reviewed production candidate pack from the returned immutable public URLs; it must contain at least seven eligible items and cover breathing, text, audio, and video.

- [ ] **Step 3: Upload the isolated release directory and run candidate checks**

Verify manifest/pack digest closure from the candidate path without changing `current`. Run Nginx configuration validation before any reload.

- [ ] **Step 4: Atomically switch, reload, and verify**

Switch `current`, reload Nginx, then run `/healthz`, manifest, pack, digest, cache headers, sampled media full/Range requests, and external `self-check`. Confirm BSL and Qiushou health separately and confirm neither process restarted.

- [ ] **Step 5: Record evidence and rollback if any required check fails**

Record commands, timestamps, hashes, status codes, current/previous release IDs, and rollback outcome without credentials. A successful cloud check proves cloud delivery only, not Android device acceptance.

### Task 9: Build the production candidate and complete device acceptance

**Files:**
- Modify: `android-app/docs/device-acceptance.md`
- Create: `docs/operations/danfang-android-production-acceptance-<version>.md`
- Modify: `android-app/app/build.gradle.kts` only after user confirms final `applicationId`, version, and signing arrangement.

**Interfaces:**
- Consumes: verified public endpoints from Task 8 and approved Android identity/signing inputs.
- Produces: Release candidate APK/AAB plus separate device evidence; no store submission.

- [ ] **Step 1: Bind final identity and signing inputs**

Ask for action-time confirmation of final `applicationId`, `versionCode`, `versionName`, signing-key handling, and distribution target. Do not invent, generate, replace, or expose signing secrets.

- [ ] **Step 2: Run production-configured build verification**

Run unit tests, Release Lint, `verifyProductionIdentity`, Release APK/AAB builds, and inspect the artifact for placeholder hosts, cleartext configuration, local fixture URLs, and credentials.

- [ ] **Step 3: Request exact device-install confirmation and install only after approval**

Record artifact SHA-256 and target device before installation. Installation approval does not authorize store upload or publication.

- [ ] **Step 4: Execute the device matrix**

Verify phone-only cold launch, same-day Release stability, next-day/debug process behavior, Wi-Fi/mobile/offline/reconnect, four formats, video Range seeking, cache hit, background pause, one-player rule, and smooth vertical paging.

- [ ] **Step 5: Run final regression and commit acceptance records**

Run the full Python and Android automated suites again. Commit only source/docs, never APK/AAB, keystores, environment files, credentials, or raw device identifiers.

Expected final proof report separates: code, tests, build, local service, cloud/API, device, signing artifact, store upload, review, and publication.
