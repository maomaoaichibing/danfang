# Calm Moment Android App Design

Date: 2026-09-27
Status: approved design awaiting implementation planning

## 1. Product intent

The app gives a person one quiet intervention when they feel distracted, tense, or mentally crowded. Every meaningful open shows exactly one item. The item is either a guided breathing experience or a short reflection that helps the user relate differently to a thought or feeling.

The product is a general-purpose calming and cognitive-reset tool. Buddhist ideas such as impermanence, non-self, acceptance, and observation may inform some reflections, but the entry experience is secular, accessible, and free of ritual or identity requirements.

Success for the first version means:

- opening the app immediately reveals one complete experience;
- the user is never asked to choose, browse, register, or configure anything;
- breathing is understandable from the motion alone;
- reflection content is readable without scrolling;
- content can be updated remotely without making the app execute remote code;
- the app remains useful during network failure and first-launch offline use;
- the initial random selector can later be replaced without changing the screen or renderer contracts.

The final store-facing product name is not part of this design. `Calm Moment` is only the document and repository working name.

## 2. Approved first-version scope

### Included

- Native Android app written in Kotlin with Jetpack Compose.
- One full-screen moment with no navigation bar, feed, swipe browsing, or change-item action.
- Two supported item types: `breathing` and `reflection`.
- A bundled launch library of exactly 4 reviewed breathing items and 20 reviewed reflection items.
- A 50/50 random choice between supported types, followed by a random item within the chosen type.
- Immediate-repeat avoidance when the selected type contains more than one eligible item.
- A new selection on cold launch or after the app has remained in the background for at least ten minutes.
- Preservation of the current item across short background interruptions.
- A bundled content pack, an atomically replaceable cached pack, and background update checks.
- A very light `原文` entry when a reflection includes verified original text.
- An in-app original-text sheet that does not navigate away, fetch at tap time, or replace the current item.
- TalkBack semantics, font-scale handling, and reduced-motion behavior.
- A standalone, versioned JSON content service with health and readiness endpoints.

### Excluded

- Accounts, login, cloud profiles, favorites, history, sharing, notifications, payments, subscriptions, themes, a content feed, and a manual close or next button.
- User profiling, behavioral uploads, remote analytics, or an initial recommendation model.
- Live AI generation in the app request path.
- A CMS or web administration panel. The first release uses reviewed JSON files and validation scripts.
- Remote HTML, JavaScript, native code, arbitrary shaders, or other executable payloads.
- Cloud deployment, store submission, and publication. Those are later proof stages, not implied by local implementation.

## 3. Experience behavior

### 3.1 Meaningful open

A meaningful open occurs when either condition is true:

1. the app process begins a cold launch; or
2. the app returns to the foreground after at least ten minutes in the background.

The current item remains unchanged when the foreground interruption is shorter than ten minutes. Android lifecycle callbacks feed a `SessionGate`; composables do not decide whether to replace content.

The app persists the current item ID, its content-pack version, the selection timestamp, and the background timestamp in DataStore. If process recreation happens during a valid session, the same item is restored when it still exists in the active content pack. Otherwise the selector chooses a new valid item.

### 3.2 Launch sequence

1. Read the active cached pack from internal storage.
2. If no cached pack is valid, read the bundled pack from app resources.
3. Restore the current session or choose one item.
4. Render the item immediately.
5. Start a non-blocking manifest check.
6. If a newer compatible pack passes every check, atomically activate it for the next meaningful open. It never replaces the item currently on screen.

No branded loading screen or network spinner sits between launch and the moment. Android may display the platform splash while the process starts; its color matches the warm paper background so the transition does not flash.

### 3.3 Random selection

`RandomSelector` implements a stable `ContentSelector` interface:

```kotlin
interface ContentSelector {
    fun select(
        pack: ContentPack,
        supportedTypes: Set<ContentType>,
        previousItemId: String?
    ): ContentItem
}
```

The first-version algorithm is:

1. filter expired, disabled, malformed, and unsupported items;
2. collect non-empty eligible type buckets;
3. apply the pack's validated type weights, which initially resolve to 50% `breathing` and 50% `reflection` when both buckets are non-empty;
4. choose an item uniformly within the chosen type;
5. exclude the immediately previous item when that bucket has another choice;
6. fall back to any eligible supported item if a configured type bucket is empty.

The selector owns selection only. It does not fetch data or render UI. A later recommendation selector can implement the same interface.

## 4. Visual and interaction design

### 4.1 Shared language

Both renderers use the approved `空页` direction:

- a warm off-white paper field rather than pure white;
- restrained Song-style Chinese typography with generous line spacing;
- large unused space and almost no chrome;
- one low-contrast accent selected from app-owned palette IDs;
- no card container, navigation, pagination, badges, progress counters, or decorative illustration;
- no motion in a reflection item.

The first release deliberately uses the approved warm-paper appearance rather than adding a theme system. System brightness remains under user control. A later dark appearance is a separate visual-design decision.

### 4.2 Breathing renderer

The breathing screen contains one circle, one current-phase instruction, and at most one short reassurance line.

The default cycle is:

- inhale: circle expands for 4 seconds;
- exhale: circle contracts for 6 seconds;
- repeat continuously while the app remains visible.

The first release does not prescribe breath holding. Content parameters may vary inhale and exhale duration only inside validated safe ranges:

- inhale: 3 to 6 seconds;
- exhale: 4 to 8 seconds;
- exhale must not be shorter than inhale.

The animation pauses when the app is not visible. With Android reduced-motion enabled, the circle remains static and the phase is conveyed through slowly changing text without pulsing or scale animation. TalkBack announces the practice once, not on every animation frame.

### 4.3 Reflection renderer

The reflection screen contains:

- an optional very light conceptual mark;
- one main line of no more than 48 Chinese characters;
- one grounding line of no more than 28 Chinese characters;
- an optional low-emphasis `原文` text target when verified source material exists.

The target is visually quiet but retains an accessible touch area of at least 48 dp. It is omitted completely when `source.originalText` is absent.

Tapping `原文` opens a Compose modal bottom sheet over the same item. The sheet shows the original text, work title or source name, citation or edition information, and no invented attribution. It is closed by tapping the scrim, swiping it down, or using Android Back. Closing returns to the unchanged reflection. All source text arrives inside the signed-off content pack, so the interaction works offline and never depends on a web request.

## 5. Android architecture

The app uses a small unidirectional architecture. It does not adopt a large navigation or dependency-injection framework for a single-screen first release.

```text
MainActivity
  -> MomentViewModel
       -> SessionGate
       -> ContentRepository
            -> BundledContentSource
            -> CachedContentSource
            -> RemoteContentUpdater
       -> ContentSelector
            -> RandomSelector (v1)
       -> RendererRegistry
            -> BreathingRenderer
            -> ReflectionRenderer
```

Recommended package boundaries:

```text
app/
core/model/              ContentPack, ContentItem, source and presentation models
core/validation/         schema, ranges, compatibility and semantic validation
data/content/            bundled, cached and remote content sources
data/session/            DataStore-backed session metadata
domain/selection/        ContentSelector and RandomSelector
feature/moment/          MomentViewModel, MomentUiState and single screen
feature/breathing/       breathing renderer and animation clock
feature/reflection/      reflection renderer and original-text sheet
ui/theme/                approved palette, typography and spacing tokens
```

Technical choices:

- Kotlin coroutines and `StateFlow` for state.
- Kotlin Serialization for JSON decoding.
- OkHttp for the two read-only content endpoints.
- DataStore only for small session metadata.
- App-internal files for complete content packs.
- Manual constructor wiring for the first release; no Hilt requirement.
- No Room database and no WorkManager job in the first release. Update checks occur after launch and never block rendering.

`MomentUiState` is explicit:

```kotlin
sealed interface MomentUiState {
    data object Starting : MomentUiState
    data class Showing(val item: ContentItem) : MomentUiState
    data class FatalFallback(val bundledItem: ContentItem) : MomentUiState
}
```

`Starting` should normally exist for less than a frame because bundled or cached data is local. `FatalFallback` is an observable diagnostic state, but it still renders a safe bundled item rather than an error page.

## 6. Content contract

### 6.1 Manifest

The manifest is small and fetched with cache bypassing:

```json
{
  "schemaVersion": 1,
  "contentVersion": "2026.09.27.1",
  "minAppVersion": 1,
  "packUrl": "https://example.invalid/v1/packs/2026.09.27.1.json",
  "sha256": "lowercase-hex-digest",
  "publishedAt": "2026-09-27T12:00:00+08:00"
}
```

The production URL is environment configuration, not hard-coded into content data. `packUrl` must use HTTPS and an allowed production host.

### 6.2 Pack envelope

```json
{
  "schemaVersion": 1,
  "contentVersion": "2026.09.27.1",
  "selectionPolicy": {
    "typeWeights": {
      "breathing": 0.5,
      "reflection": 0.5
    }
  },
  "items": []
}
```

The app rejects a pack when its schema is unsupported, version does not match the manifest, item IDs are duplicated, no supported valid item remains, type weights are invalid, or the byte digest differs from the manifest.

### 6.3 Breathing item

```json
{
  "id": "breathing-circle-001",
  "type": "breathing",
  "enabled": true,
  "validFrom": "2026-09-27T00:00:00+08:00",
  "validUntil": null,
  "tags": ["settle", "general"],
  "payload": {
    "inhaleSeconds": 4,
    "exhaleSeconds": 6,
    "inhaleText": "慢慢吸气",
    "exhaleText": "慢慢呼气",
    "supportText": "不用追赶它"
  },
  "presentation": {
    "paletteId": "warm-paper-sage"
  }
}
```

### 6.4 Reflection item and source

```json
{
  "id": "reflection-nonself-001",
  "type": "reflection",
  "enabled": true,
  "validFrom": "2026-09-27T00:00:00+08:00",
  "validUntil": null,
  "tags": ["non-self", "overthinking"],
  "payload": {
    "conceptMark": "无",
    "mainText": "我不是一块石头，更像不断经过的天气。",
    "groundingText": "此刻的烦乱是真的，但它并不等于全部的你。",
    "source": {
      "title": "示例经典篇名",
      "originalText": "经过审核的原文内容",
      "citation": "版本、篇章或页码信息",
      "rights": "public_domain"
    }
  },
  "presentation": {
    "paletteId": "warm-paper-ink"
  }
}
```

`source` is optional. If present, `originalText`, `title`, `citation`, and `rights` are required. Allowed rights values are `public_domain`, `licensed`, and `original`. A release validator rejects unverified placeholders and source records without an explicit rights status.

The app ignores unknown object fields for forward compatibility. It does not render an unknown `type`, unknown `paletteId`, or values outside local bounds; it chooses another valid supported item instead.

## 7. Content service

The new product gets a standalone content-service directory and deployment identity. It may reuse the validation, versioning, fallback, readiness, and immutable-pack patterns learned from the 赵州桥 project, but it does not share that product's `/healthy-order` namespace or mutate its existing repository.

First-version endpoints:

- `GET /healthz`: process liveness.
- `GET /readyz`: current manifest and pack validation status.
- `GET /v1/manifest.json`: current version pointer, sent with `Cache-Control: no-store`.
- `GET /v1/packs/{contentVersion}.json`: immutable pack, sent with long-lived immutable caching.

Publication is file-based:

1. an editor changes a candidate pack;
2. the validator checks schema, IDs, type support, text length, breathing ranges, source completeness, rights metadata, palette IDs, and at least one valid item in each intended type;
3. tests and human content review pass;
4. the versioned pack is written first;
5. its digest is calculated;
6. the manifest pointer is atomically replaced last.

If the current pack is missing or invalid, `/readyz` returns a non-ready status. The server does not silently publish a broken candidate.

## 8. Update integrity and fallback

The Android updater follows a transactional sequence:

1. fetch and validate the manifest;
2. compare `contentVersion` with the active pack;
3. reject an incompatible `minAppVersion` without disturbing current content;
4. download to a temporary internal file with strict time and size limits;
5. verify HTTPS host policy and SHA-256;
6. decode and run full local validation;
7. rename the candidate atomically to the active-pack path;
8. retain the bundled pack permanently and retain one previous valid cached pack for recovery.

Failure behavior:

- manifest timeout or server error: keep the active pack;
- pack timeout, digest mismatch, invalid JSON, invalid fields, or no supported items: discard the temporary file;
- active cached pack unreadable: try the previous cached pack;
- no valid cache: use the bundled pack;
- one malformed item inside an otherwise valid pack: reject the entire pack before activation rather than producing device-dependent content sets;
- unknown remote type: the pack may remain valid only if at least one supported item exists in every positively weighted supported type; unknown items are never executed.

## 9. Privacy, safety, and editorial constraints

- No account identifier, advertising ID, device fingerprint, location, microphone, camera, health data, or user-entered text is collected.
- The first release uploads no exposure, dwell-time, session, or preference events.
- Local session metadata exists only to preserve the ten-minute rule and avoid an immediate repeat.
- Reflections must not diagnose, promise treatment, shame the user, or imply that serious distress can always be solved through breathing or reframing.
- Breathing content must not instruct hyperventilation, prolonged holds, or extreme cycle counts.
- Content inspired by Buddhist sources must distinguish original text, translation, editorial paraphrase, and modern reflection in storage and review.
- Original text must carry provenance and rights status before publication.
- Generated drafts, if used during editorial work, are not publishable until a human verifies language, attribution, rights, and suitability.

## 10. Accessibility and layout constraints

- The full primary experience fits without user scrolling at supported system font scales by enforcing content-length limits and adaptive spacing.
- If an accessibility font scale still makes the original-text sheet taller than the device, only that sheet may scroll; the main moment remains a single composition.
- All meaningful text has TalkBack labels in reading order.
- The `原文` target meets a minimum 48 dp touch target while remaining visually subtle.
- Motion never carries the only meaning. Breathing phase text accompanies the circle.
- Reduced motion removes circle scaling.
- Color contrast is checked against every app-owned palette, and meaning never depends on color.
- The app does not force screen brightness or keep the screen awake indefinitely.

## 11. Verification strategy

Proof is reported rung by rung.

### Code and unit tests

- SessionGate boundary cases at 9:59, 10:00, process recreation, and invalid timestamps.
- Type-first 50/50 selection using injected deterministic randomness.
- Immediate-repeat avoidance and one-item bucket behavior.
- Empty, disabled, unsupported, expired, duplicated, and malformed content.
- Manifest compatibility, digest mismatch, host policy, version mismatch, and atomic activation.
- Cached, previous-cache, and bundled fallback ordering.
- Reflection source completeness and breathing parameter bounds.

### Static and build checks

- Kotlin compilation, lint, unit tests, and debug APK assembly.
- Server validator tests and endpoint contract tests.

### Compose UI tests

- Breathing and reflection rendering.
- `原文` absent when no source exists.
- Original-text sheet open, dismiss, Back behavior, and unchanged current item.
- Font-scale, TalkBack semantics, reduced-motion, and small-screen layout.

### Runtime and device checks

- Local service manifest and pack fetch.
- Emulator cold start, short resume, ten-minute-threshold simulation, offline start, and corrupted candidate rejection.
- Physical Android device cold start, animation pacing, background return behavior, original-text interaction, airplane-mode fallback, and perceived launch flash.

Passing local tests or an emulator build does not prove physical-device acceptance, cloud deployment, Play Console review, or publication.

## 12. Reuse boundary from 赵州桥

The existing project provides useful patterns, not a drop-in Android implementation:

- `ContentViewModel.swift`: remote-first fetch with bundled fallback, to be redesigned so local content renders before remote refresh.
- `Card.swift`: version-tolerant optional fields and scene parameters, to inform the new sealed content model.
- `ExperienceTheme.swift` and `ThemeStore.swift`: controlled palette and theme concepts, narrowed here to app-owned palette IDs rather than a theme marketplace.
- `CardView.swift` and its breath view: evidence that textual and breathing content can coexist, but not reusable Kotlin UI code.
- `daily_content_server.py`: health, readiness, versioned content, validation, and fallback patterns, reused conceptually in a separate service namespace.
- `scene-grammar-v1.md`: the rule that servers may update controlled data but not executable renderers.

The new implementation must not edit or depend on the currently active 赵州桥 worktree. Any copied content contract or validation rule must be rewritten for this smaller product and covered by its own tests.

## 13. Implementation boundary

This design is sized as one implementation project with two deliverables in one repository:

1. `android-app`: the native single-screen client, bundled content, validation, tests, and debug build.
2. `content-service`: the standalone manifest/pack server, validation and publication tooling, fixtures, and contract tests.

The first implementation milestone ends at a locally verified Android MVP plus a locally verified content-service contract. Cloud deployment, physical-device acceptance, store assets, store review, and publication require explicit later stages and their own evidence.
