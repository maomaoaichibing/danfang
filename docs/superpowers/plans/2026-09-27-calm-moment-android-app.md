# Calm Moment Android App Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a native Android MVP that immediately shows one random breathing or reflection moment, preserves ten-minute sessions, updates content safely, and opens verified original text on demand.

**Architecture:** A single-activity Compose app uses a local-first `ContentRepository`, a replaceable `ContentSelector`, a `SessionGate`, and a whitelist `RendererRegistry`. Complete packs live in internal files, small session metadata lives in DataStore, and remote updates activate only after digest and semantic validation.

**Tech Stack:** JDK 17, Gradle 8.13, Android Gradle Plugin 8.12.0, Kotlin 2.3.21, compile/target SDK 36, min SDK 26, Compose BOM 2026.09.00, AndroidX Activity Compose 1.13.0, Lifecycle Runtime Compose 2.11.0, DataStore 1.2.1, coroutines 1.11.0, Kotlin Serialization 1.11.0, OkHttp/MockWebServer 5.5.0, JUnit 4.13.2.

**Spec:** `docs/superpowers/specs/2026-09-27-calm-moment-android-design.md`

**Prerequisite contract:** Complete `docs/superpowers/plans/2026-09-27-calm-moment-content-service.md` through Task 1 before Task 1 here, and through Task 5 before the final integration task.

## Global Constraints

- App namespace and initial debug application ID are `com.example.calmmoment`; store identity is outside this MVP and must be resolved before any store upload.
- The main screen has no navigation bar, feed, next, close, favorite, share, login, or settings action.
- `原文` is the only optional main-screen disclosure and appears only for a complete verified source.
- A meaningful open is a cold launch or foreground return after at least 10 minutes.
- Short background interruptions preserve the exact current item.
- Type selection is 50/50 when both supported buckets are non-empty, then uniform within the selected bucket.
- Avoid only the immediately previous item when another item exists in that bucket.
- Bundled content renders before any network operation.
- A remote pack never replaces the currently displayed item.
- Supported remote item types are exactly `breathing` and `reflection`.
- The app executes no remote HTML, script, bytecode, native library, renderer, shader, or arbitrary URL.
- The breathing default is 4-second expansion and 6-second contraction with no hold.
- Warm paper is the only first-version appearance; a dark theme and theme marketplace are excluded.
- No user behavior, identifier, location, microphone, camera, health data, or entered text is uploaded.
- Allowed first-version palette IDs are exactly `warm-paper-sage`, `warm-paper-ink`, `warm-paper-stone`, and `warm-paper-mist`.
- The repository-owned variable font is Noto Serif SC under the SIL Open Font License; it must be bundled with its license so remote text remains available offline on every supported device.

## Review Focus

- Process restoration that references an item removed by a newer active pack must select safely instead of crashing; Task 5 pins this.
- A valid HTTPS manifest containing a pack URL on an unapproved host must be rejected while the active pack remains unchanged; Task 3 pins this.
- A positively weighted type bucket that becomes empty after filtering must fall back to another supported bucket; Task 4 pins this.
- Large accessibility text may scroll only inside the original-text sheet, never turn the main moment into a feed; Task 6 pins this.
- Reduced-motion mode must remove circle scaling while retaining a readable phase cue; Task 7 pins this.

---

## Planned file structure

```text
android-app/
  settings.gradle.kts
  build.gradle.kts
  gradle.properties
  gradle/libs.versions.toml
  gradle/wrapper/...
  app/build.gradle.kts
  app/src/main/AndroidManifest.xml
  app/src/main/java/com/example/calmmoment/MainActivity.kt
  app/src/main/java/com/example/calmmoment/AppGraph.kt
  app/src/main/java/com/example/calmmoment/core/model/ContentModels.kt
  app/src/main/java/com/example/calmmoment/core/model/ContentDecoder.kt
  app/src/main/java/com/example/calmmoment/core/validation/ContentValidator.kt
  app/src/main/java/com/example/calmmoment/data/content/BundledContentSource.kt
  app/src/main/java/com/example/calmmoment/data/content/CachedPackStore.kt
  app/src/main/java/com/example/calmmoment/data/content/ContentRepository.kt
  app/src/main/java/com/example/calmmoment/data/content/ManifestClient.kt
  app/src/main/java/com/example/calmmoment/data/content/ContentUpdater.kt
  app/src/main/java/com/example/calmmoment/data/session/SessionStore.kt
  app/src/main/java/com/example/calmmoment/data/session/DataStoreSessionStore.kt
  app/src/main/java/com/example/calmmoment/domain/selection/ContentSelector.kt
  app/src/main/java/com/example/calmmoment/domain/selection/RandomSelector.kt
  app/src/main/java/com/example/calmmoment/domain/session/SessionGate.kt
  app/src/main/java/com/example/calmmoment/feature/moment/MomentCoordinator.kt
  app/src/main/java/com/example/calmmoment/feature/moment/MomentViewModel.kt
  app/src/main/java/com/example/calmmoment/feature/moment/MomentScreen.kt
  app/src/main/java/com/example/calmmoment/feature/moment/RendererRegistry.kt
  app/src/main/java/com/example/calmmoment/feature/reflection/ReflectionMoment.kt
  app/src/main/java/com/example/calmmoment/feature/reflection/OriginalTextSheet.kt
  app/src/main/java/com/example/calmmoment/feature/breathing/BreathingMoment.kt
  app/src/main/java/com/example/calmmoment/feature/breathing/BreathingPhase.kt
  app/src/main/java/com/example/calmmoment/ui/theme/CalmMomentTheme.kt
  app/src/main/java/com/example/calmmoment/ui/theme/PaletteRegistry.kt
  app/src/main/res/values/strings.xml
  app/src/main/res/values/themes.xml
  app/src/main/res/font/noto_serif_sc_variable.ttf
  third_party/NotoSerifSC-OFL.txt
  app/src/test/...                       JVM unit tests mirroring owned classes
  app/src/androidTest/...                Compose and Android integration tests
  docs/device-acceptance.md
```

The app module adds `../contracts/bundled` as a main assets source directory so the reviewed initial pack has one canonical copy.

### Task 1: Android project, models, decoder, and validator

**Files:**
- Create: Android Gradle files, wrapper, manifest, and empty application resources listed above.
- Create: `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentModels.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/core/model/ContentDecoder.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/core/validation/ContentValidator.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/core/ContentContractTest.kt`

**Interfaces:**
- Consumes: `contracts/fixtures/pack.v1.json` and `contracts/bundled/initial-pack.v1.json` from the service plan.
- Produces: sealed `ContentItem` with `BreathingItem`, `ReflectionItem`, and non-renderable `UnsupportedItem`.
- Produces: `ContentDecoder.decodePack(bytes: ByteArray) -> ContentPack` and `decodeManifest(bytes: ByteArray) -> Manifest`.
- Produces: `ContentValidator.validatePack(pack: ContentPack, expectedVersion: String?, appVersion: Int, now: Instant): ValidationResult`.

- [ ] **Step 1: Create Gradle scaffolding and failing JVM contract tests**

Pin the versions in `libs.versions.toml`, use `compileSdk=36`, `targetSdk=36`, `minSdk=26`, Java/Kotlin target 17, and configure `../contracts/bundled` as a main assets source. Tests assert valid decoding, exactly 4 + 20 bundled items, source completeness, text limits, breathing bounds, duplicate rejection, unknown-field tolerance, preservation of an unknown item as `UnsupportedItem`, acceptance when valid supported items remain, and rejection when no supported eligible item remains.

- [ ] **Step 2: Run tests and verify RED**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*ContentContractTest'`

Expected: Kotlin compilation fails because model, decoder, and validator types do not exist.

- [ ] **Step 3: Implement sealed models and raw-object dispatch**

Parse the envelope and each item as `JsonObject`, dispatch known type strings, and retain an unknown object only as inert `UnsupportedItem(id, remoteType)`. Never decode its payload into executable or reflective types and never enable polymorphic class loading from remote names.

- [ ] **Step 4: Implement exact semantic validation**

Match the Python contract error cases and bounds. Return structured errors with `code` and `path` so cross-client fixtures can assert the same reason class.

- [ ] **Step 5: Run tests and the debug build**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest :app:assembleDebug`

Expected: contract tests pass and a debug APK assembles.

- [ ] **Step 6: Commit**

```bash
git add android-app
git commit -m "feat(android): establish content contract"
```

### Task 2: Local-first content repository

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/data/content/BundledContentSource.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/data/content/CachedPackStore.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/data/content/ContentRepository.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/data/content/ContentRepositoryTest.kt`

**Interfaces:**
- Consumes: Task 1 decoder and validator.
- Produces: `BundledContentSource.load() -> ContentPack`.
- Produces: `CachedPackStore.loadActive(): ByteArray?`, `loadPrevious(): ByteArray?`, and `promote(candidate: Path): Unit`.
- Produces: `ContentRepository.loadBestAvailable(now: Instant): LoadedPack` with origin `ACTIVE`, `PREVIOUS`, or `BUNDLED`.

- [ ] **Step 1: Write failing fallback-order tests**

Cover active success, corrupt active to previous, corrupt active and previous to bundled, all local data corrupt raising a diagnostic fatal condition, and promotion preserving one previous valid pack.

- [ ] **Step 2: Run tests and verify RED**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*ContentRepositoryTest'`

Expected: import or unresolved-reference failure.

- [ ] **Step 3: Implement sources and atomic file promotion**

Keep complete pack bytes in app-internal storage. Write candidates to the same filesystem, `fsync`, rename active to previous, then rename candidate to active.

- [ ] **Step 4: Run tests and verify GREEN**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*ContentRepositoryTest'`

Expected: all fallback and promotion tests pass.

- [ ] **Step 5: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/data/content android-app/app/src/test/java/com/example/calmmoment/data/content
git commit -m "feat(android): load content locally first"
```

### Task 3: Safe remote content updater

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/data/content/ManifestClient.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/data/content/ContentUpdater.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/data/content/ContentUpdaterTest.kt`

**Interfaces:**
- Consumes: Task 1 validation and Task 2 `CachedPackStore`.
- Produces: `ManifestClient.fetch(): ManifestResponse`.
- Produces: `ContentUpdater.refresh(activeVersion: String, now: Instant): UpdateResult`.
- `UpdateResult` is `NoChange`, `Activated(version)`, `Incompatible(minAppVersion)`, or `Rejected(code)`.

- [ ] **Step 1: Write failing MockWebServer tests**

Cover no-change, valid activation, timeout, HTTP error, size limit, digest mismatch, version mismatch, incompatible app version, invalid pack, unknown type with valid supported content, and the review-focus case of an HTTPS URL on an unapproved host.

- [ ] **Step 2: Run tests and verify RED**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*ContentUpdaterTest'`

Expected: unresolved updater classes.

- [ ] **Step 3: Implement manifest and pack fetching**

Use explicit connect/read/call timeouts, a 512 KiB response limit, HTTPS-only production URLs, and an injected allowed-host set. Tests may inject the MockWebServer host and cleartext policy.

- [ ] **Step 4: Implement digest, validation, and activation sequence**

Do not call `promote` until byte digest, version, compatibility, and full pack validation pass. Updating returns a result; it never changes the current UI item.

- [ ] **Step 5: Run tests and verify GREEN**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*ContentUpdaterTest'`

Expected: all network and integrity cases pass.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/data/content android-app/app/src/test/java/com/example/calmmoment/data/content
git commit -m "feat(android): update content safely"
```

### Task 4: Random selector and ten-minute session gate

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/domain/selection/ContentSelector.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/domain/selection/RandomSelector.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/domain/session/SessionGate.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/data/session/SessionStore.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/data/session/DataStoreSessionStore.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/domain/RandomSelectorTest.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/domain/SessionGateTest.kt`

**Interfaces:**
- Produces: the spec's `ContentSelector.select(pack, supportedTypes, previousItemId): ContentItem`.
- Produces: injectable `RandomSource.nextDouble()` and `nextInt(bound)`.
- Produces: `SessionSnapshot(itemId, packVersion, selectedAt, backgroundedAt)`.
- Produces: `SessionGate.decide(snapshot, activePack, now): SessionDecision`, where decision is `Restore(itemId)` or `SelectNew(previousItemId)`.

- [ ] **Step 1: Write failing selector tests**

Use deterministic random values to assert type-first 50/50 behavior, uniform bucket indexing, immediate-repeat avoidance, one-item bucket behavior, unsupported/disabled filtering, and empty positively weighted bucket fallback.

- [ ] **Step 2: Write failing session tests**

Assert cold launch selects, 9:59 restores, 10:00 selects, negative or implausibly future timestamps select safely, process restoration restores, and missing item or mismatched pack version selects safely.

- [ ] **Step 3: Run tests and verify RED**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*RandomSelectorTest' --tests '*SessionGateTest'`

Expected: unresolved selector and session types.

- [ ] **Step 4: Implement selector, gate, and DataStore adapter**

Keep all time comparison in `SessionGate`; store epoch milliseconds and validate before converting. DataStore is an adapter behind `SessionStore`, not a dependency of the selector.

- [ ] **Step 5: Run tests and verify GREEN**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*RandomSelectorTest' --tests '*SessionGateTest'`

Expected: all selection and timing boundaries pass.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/domain android-app/app/src/main/java/com/example/calmmoment/data/session android-app/app/src/test/java/com/example/calmmoment/domain
git commit -m "feat(android): select one moment per session"
```

### Task 5: Moment coordinator and ViewModel

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentCoordinator.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentViewModel.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/feature/moment/MomentCoordinatorTest.kt`

**Interfaces:**
- Consumes: Tasks 2–4.
- Produces: `MomentCoordinator.open(now: Instant): ContentItem`.
- Produces: `MomentCoordinator.onBackgrounded(at: Instant): Unit`.
- Produces: `MomentViewModel.uiState: StateFlow<MomentUiState>` and `refreshInBackground()`.

- [ ] **Step 1: Write failing orchestration tests**

Cover immediate bundled display, valid session restore, new selection after ten minutes, missing restored item after pack change, persistence after selection, updater success not replacing current item, updater failure leaving UI unchanged, and repository fatal fallback still yielding a bundled item.

- [ ] **Step 2: Run tests and verify RED**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*MomentCoordinatorTest'`

Expected: unresolved coordinator and state types.

- [ ] **Step 3: Implement the coordinator and ViewModel**

Perform local load and selection synchronously within the ViewModel coroutine before launching the update child coroutine. Networking is never on the UI rendering path.

- [ ] **Step 4: Run tests and verify GREEN**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*MomentCoordinatorTest'`

Expected: all orchestration cases pass.

- [ ] **Step 5: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/feature/moment android-app/app/src/test/java/com/example/calmmoment/feature/moment
git commit -m "feat(android): coordinate moment sessions"
```

### Task 6: Warm-paper theme, reflection view, and original-text sheet

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/ui/theme/PaletteRegistry.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/ui/theme/CalmMomentTheme.kt`
- Create: `android-app/app/src/main/res/font/noto_serif_sc_variable.ttf`
- Create: `android-app/third_party/NotoSerifSC-OFL.txt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/reflection/ReflectionMoment.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/reflection/OriginalTextSheet.kt`
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/feature/reflection/ReflectionMomentTest.kt`

**Interfaces:**
- Consumes: `ReflectionItem` from Task 1.
- Produces: `@Composable ReflectionMoment(item: ReflectionItem, modifier: Modifier = Modifier)`.
- Produces: `@Composable OriginalTextSheet(source: Source, onDismiss: () -> Unit)`.

- [ ] **Step 1: Write failing Compose UI tests**

Assert main and grounding text, no `原文` node without source, one 48 dp accessible `原文` target with source, open/dismiss/Back behavior, unchanged item content, TalkBack order, and large-font behavior where only the sheet receives vertical scrolling.

- [ ] **Step 2: Run instrumentation tests and verify RED**

Run: `cd android-app && ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.feature.reflection.ReflectionMomentTest`

Expected: Android test compilation fails because composables do not exist.

- [ ] **Step 3: Implement theme tokens and reflection composition**

Bundle the official Noto Serif SC variable font and its SIL Open Font License, then use it for Chinese display text with a platform serif fallback. Use fixed warm-paper background, adaptive vertical spacing, and the four app-owned palette IDs. Do not introduce Material cards, top bars, or navigation.

- [ ] **Step 4: Implement the original-text sheet**

Use a modal bottom sheet with scrim, Back dismissal, source title, original text, citation, and scroll only inside the sheet at large font scales.

- [ ] **Step 5: Run instrumentation tests and verify GREEN**

Run the Step 2 command again.

Expected: all reflection and source-disclosure tests pass.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/ui android-app/app/src/main/java/com/example/calmmoment/feature/reflection android-app/app/src/androidTest/java/com/example/calmmoment/feature/reflection
git commit -m "feat(android): render quiet reflections"
```

### Task 7: Guided breathing renderer

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/breathing/BreathingPhase.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/breathing/BreathingMoment.kt`
- Create: `android-app/app/src/test/java/com/example/calmmoment/feature/breathing/BreathingPhaseTest.kt`
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/feature/breathing/BreathingMomentTest.kt`

**Interfaces:**
- Consumes: `BreathingItem` and palette tokens.
- Produces: `BreathingPhaseController.phaseAt(elapsedMillis: Long, inhaleSeconds: Int, exhaleSeconds: Int): BreathingPhase`.
- Produces: `@Composable BreathingMoment(item: BreathingItem, reduceMotion: Boolean, modifier: Modifier = Modifier)`.

- [ ] **Step 1: Write failing phase tests**

Assert phase boundaries for the default 4/6 cycle at 0 ms, 3999 ms, 4000 ms, 9999 ms, and 10000 ms, plus non-default validated durations.

- [ ] **Step 2: Write failing Compose tests**

Assert one circle, visible inhale/exhale text, a single TalkBack practice announcement, pause when lifecycle is not visible, and reduced-motion behavior with no scale animation but changing readable phase text.

- [ ] **Step 3: Run tests and verify RED**

Run: `cd android-app && ./gradlew :app:testDebugUnitTest --tests '*BreathingPhaseTest' :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.feature.breathing.BreathingMomentTest`

Expected: unresolved phase and breathing composables.

- [ ] **Step 4: Implement the pure phase controller and Compose animation**

Use the Compose animation clock only while lifecycle is resumed. Expansion maps to inhale and contraction maps to exhale; do not add a hold state.

- [ ] **Step 5: Run tests and verify GREEN**

Run the Step 3 command again.

Expected: unit and instrumentation tests pass.

- [ ] **Step 6: Commit**

```bash
git add android-app/app/src/main/java/com/example/calmmoment/feature/breathing android-app/app/src/test/java/com/example/calmmoment/feature/breathing android-app/app/src/androidTest/java/com/example/calmmoment/feature/breathing
git commit -m "feat(android): guide breathing visually"
```

### Task 8: Single-screen app wiring and launch continuity

**Files:**
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/MomentScreen.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/feature/moment/RendererRegistry.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/MainActivity.kt`
- Create: `android-app/app/src/main/java/com/example/calmmoment/AppGraph.kt`
- Modify: `android-app/app/src/main/AndroidManifest.xml`
- Create: `android-app/app/src/main/res/values/strings.xml`
- Create: `android-app/app/src/main/res/values/themes.xml`
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/MomentAppTest.kt`

**Interfaces:**
- Consumes: Task 5 UI state and Tasks 6–7 renderers.
- Produces: `@Composable MomentScreen(state: MomentUiState)` with exhaustive renderer dispatch.
- Produces: `RendererRegistry.rendererFor(item: ContentItem): RendererKind` with only `BREATHING` and `REFLECTION`.
- Produces the launchable `MainActivity`.

- [ ] **Step 1: Write failing app-level Compose tests**

Assert breathing dispatch, reflection dispatch, unsupported-item fallback, no nodes named Next/Favorite/Share/Settings, system Back exits from the main moment, the warm-paper window background matches the first Compose frame, and the installed manifest requests only the `INTERNET` permission.

- [ ] **Step 2: Run the app tests and verify RED**

Run: `cd android-app && ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.MomentAppTest`

Expected: missing activity or screen implementation.

- [ ] **Step 3: Implement renderer registry and activity wiring**

Keep one activity and one screen. Build dependencies in `AppGraph`, route only through `RendererRegistry`, and observe process lifecycle to call `onBackgrounded` and trigger meaningful-open evaluation on return; do not use navigation-compose.

- [ ] **Step 4: Match platform splash and app background**

Set the Android 12+ splash background and pre-Android window background to the same warm-paper color. Do not force brightness or keep-screen-on.

- [ ] **Step 5: Run tests and assemble**

Run: `cd android-app && ./gradlew :app:connectedDebugAndroidTest :app:assembleDebug`

Expected: all app UI tests pass and `app-debug.apk` exists.

- [ ] **Step 6: Commit**

```bash
git add android-app/app
git commit -m "feat(android): wire the single moment app"
```

### Task 9: Cross-service integration and device acceptance package

**Files:**
- Create: `android-app/app/src/androidTest/java/com/example/calmmoment/ContentUpdateIntegrationTest.kt`
- Create: `android-app/docs/device-acceptance.md`
- Modify: `android-app/README.md`

**Interfaces:**
- Consumes: the completed content-service plan and all Android tasks.
- Produces a repeatable local integration run and a physical-device checklist with recorded evidence fields.

- [ ] **Step 1: Write the failing integration test**

Against an injected local base URL, assert manifest fetch, 24-item pack download, digest verification, activation, unchanged current item, and new content eligibility only after the next meaningful open.

- [ ] **Step 2: Run the integration test and verify RED**

Run the local content service, then run: `cd android-app && ./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.example.calmmoment.ContentUpdateIntegrationTest`

Expected: failure until the test network configuration and integration fixture are wired.

- [ ] **Step 3: Add debug-only local service configuration**

Permit injected `http://10.0.2.2:<port>` only in the debug manifest/network-security configuration. Release configuration remains HTTPS-only with an allowed host.

- [ ] **Step 4: Run complete automated verification**

Run: `python3 -m pytest content-service/tests -q`

Run: `cd android-app && ./gradlew clean :app:testDebugUnitTest :app:lintDebug :app:connectedDebugAndroidTest :app:assembleDebug`

Expected: all service, JVM, lint, Compose, integration, and build checks pass.

- [ ] **Step 5: Write and execute the emulator checklist**

Record cold start, 9:59 restore, 10:00 reselection using an injected test clock, offline first launch, corrupt candidate rejection, original-text open/dismiss, reduced motion, TalkBack, large text, and no visible launch flash.

- [ ] **Step 6: Write the physical-device checklist without claiming it passed**

Include device model, Android version, APK SHA-256, install command, cold-start observation, background-return timing, airplane-mode fallback, breathing pacing, source sheet, TalkBack, and result fields. Execute it only when a device is connected and report device proof separately.

- [ ] **Step 7: Commit**

```bash
git add android-app
git commit -m "test(android): verify local content integration"
```

## Plan completion evidence

This plan is complete only when:

- the content-service test suite is green;
- Android unit, lint, instrumentation, integration, and assembly commands are green;
- the emulator checklist has recorded evidence;
- the debug APK path and SHA-256 are recorded;
- the working tree contains no uncommitted plan-owned changes.

Physical-device acceptance is reported only if the physical checklist is actually executed. Cloud service deployment, public endpoint proof, release signing, Play Console upload, store review, and publication remain unverified and require separately authorized stages.
