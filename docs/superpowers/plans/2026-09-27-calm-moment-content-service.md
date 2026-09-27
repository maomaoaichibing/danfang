# Calm Moment Content Service Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Build a standalone, file-backed service that validates, publishes, and serves versioned Calm Moment manifests and immutable content packs.

**Architecture:** A dependency-light Python package owns contract validation, atomic publication, read-only HTTP endpoints, and a public self-check. Reviewed JSON remains the canonical content input; the server never generates content or mutates the Android client.

**Tech Stack:** Python 3.14, standard-library `http.server`, dataclasses, `hashlib`, `json`, `pathlib`, `pytest` 9.

**Spec:** `docs/superpowers/specs/2026-09-27-calm-moment-android-design.md`

## Global Constraints

- The service lives under `content-service/` and uses the `/v1` namespace, never the existing `/healthy-order` namespace.
- Runtime dependencies are Python standard library only; `pytest>=9,<10` is development-only.
- Manifest schema version is exactly `1`; initial Android app version is exactly `1`.
- Initial type weights are exactly `breathing=0.5` and `reflection=0.5`.
- A production candidate must contain exactly 4 enabled breathing items and 20 enabled reflection items.
- Reflection `mainText` is at most 48 Chinese characters and `groundingText` is at most 28 Chinese characters.
- Breathing inhale is 3–6 seconds, exhale is 4–8 seconds, and exhale is never shorter than inhale.
- A reflection source is either absent or complete with `title`, `originalText`, `citation`, and `rights`.
- Allowed rights values are `public_domain`, `licensed`, and `original`.
- Publication writes the immutable pack first and atomically replaces the manifest last.
- The service never accepts remote scripts, HTML, native code, arbitrary renderers, or unknown palette IDs.
- Allowed first-version palette IDs are exactly `warm-paper-sage`, `warm-paper-ink`, `warm-paper-stone`, and `warm-paper-mist`.

## Review Focus

- A syntactically valid pack with duplicate IDs must be rejected before publication; Task 1 pins this.
- A complete-looking reflection source with an empty citation or invalid rights value must be rejected; Task 1 pins this.
- A crash between pack write and manifest swap must leave the previous manifest readable; Task 2 pins this.
- A caller requesting a traversal-like pack version must receive 404 without reading outside the releases directory; Task 3 pins this.
- A manifest that points to a corrupt pack must make `/readyz` return 503 while `/healthz` remains 200; Task 5 pins this.

---

## Planned file structure

```text
contracts/
  bundled/initial-pack.v1.json       reviewed 4 + 20 client fallback pack
  fixtures/manifest.v1.json          valid cross-client manifest fixture
  fixtures/pack.v1.json              small valid contract fixture
  fixtures/invalid/                  named invalid contract cases
content-service/
  pyproject.toml                     package and pytest configuration
  README.md                          local run, publish, and self-check commands
  src/calm_content/__init__.py
  src/calm_content/contract.py       immutable contract dataclasses and decoding
  src/calm_content/validation.py     all semantic and compatibility validation
  src/calm_content/publication.py    digest and atomic release transaction
  src/calm_content/server.py         read-only HTTP handler and server factory
  src/calm_content/self_check.py     live endpoint and cross-payload checks
  src/calm_content/cli.py            validate, publish, serve, and self-check CLI
  tests/test_validation.py
  tests/test_publication.py
  tests/test_server.py
  tests/test_initial_pack.py
  tests/test_self_check.py
```

### Task 1: Contract decoding and semantic validation

**Files:**
- Create: `content-service/pyproject.toml`
- Create: `content-service/src/calm_content/__init__.py`
- Create: `content-service/src/calm_content/contract.py`
- Create: `content-service/src/calm_content/validation.py`
- Create: `content-service/tests/test_validation.py`
- Create: `contracts/fixtures/manifest.v1.json`
- Create: `contracts/fixtures/pack.v1.json`
- Create: `contracts/fixtures/invalid/duplicate-id.json`
- Create: `contracts/fixtures/invalid/incomplete-source.json`

**Interfaces:**
- Produces: `ContractError(code: str, path: str, message: str)`.
- Produces: `decode_manifest(raw: bytes) -> Manifest`.
- Produces: `decode_pack(raw: bytes) -> ContentPack`.
- Produces: `validate_manifest(manifest: Manifest) -> None`.
- Produces: `validate_pack(pack: ContentPack, expected_version: str | None, app_version: int, now: datetime) -> None`.
- Produces immutable `Manifest`, `ContentPack`, `BreathingItem`, `ReflectionItem`, `Source`, and `TypeWeights` dataclasses.

- [ ] **Step 1: Scaffold the package and write failing contract tests**

Configure `[tool.pytest.ini_options] pythonpath = ["src"]` in `pyproject.toml`. Add tests named `test_valid_fixture_decodes`, `test_duplicate_ids_rejected`, `test_incomplete_source_rejected`, `test_breathing_ranges_rejected`, `test_unknown_palette_rejected`, `test_text_limits_rejected`, and `test_invalid_or_expired_window_rejected`. Assert stable `ContractError.code` values rather than full prose messages.

- [ ] **Step 2: Run the focused tests and verify RED**

Run: `python3 -m pytest content-service/tests/test_validation.py -q`

Expected: collection or import failure because `calm_content.contract` and `calm_content.validation` do not exist.

- [ ] **Step 3: Implement contract dataclasses and strict decoders**

Decode the common envelope first, dispatch only `breathing` and `reflection`, preserve unknown object fields by ignoring them, and reject unknown item types during semantic validation rather than executing them.

- [ ] **Step 4: Implement validation with exact spec bounds**

Keep independent helpers `validate_type_weights`, `validate_breathing_item`, `validate_reflection_item`, `validate_source`, and `validate_palette_id`; `validate_pack` composes them and rejects the whole pack on any item error.

- [ ] **Step 5: Run tests and verify GREEN**

Run: `python3 -m pytest content-service/tests/test_validation.py -q`

Expected: all contract tests pass.

- [ ] **Step 6: Commit**

```bash
git add content-service contracts/fixtures
git commit -m "feat(service): validate content contracts"
```

### Task 2: Atomic version publication

**Files:**
- Create: `content-service/src/calm_content/publication.py`
- Create: `content-service/tests/test_publication.py`

**Interfaces:**
- Consumes: `decode_pack`, `validate_pack`, and `Manifest` from Task 1.
- Produces: `sha256_bytes(raw: bytes) -> str`.
- Produces: `publish_pack(candidate: Path, releases_dir: Path, public_dir: Path, base_url: str, min_app_version: int, now: datetime) -> Manifest`.
- Produces: `PublicationError(code: str, message: str)`.

- [ ] **Step 1: Write failing publication tests**

Add `test_publish_writes_version_named_pack_then_manifest`, `test_invalid_candidate_changes_nothing`, `test_existing_version_is_immutable`, and `test_failure_before_manifest_swap_preserves_previous_manifest`. Inject the final `replace_file(source, destination)` callable so the failure test can raise before the manifest swap.

- [ ] **Step 2: Run the focused tests and verify RED**

Run: `python3 -m pytest content-service/tests/test_publication.py -q`

Expected: import failure for `calm_content.publication`.

- [ ] **Step 3: Implement digest and publication transaction**

Validate candidate bytes, reject a pre-existing version with different bytes, write temporary files in the destination filesystem, `fsync` them, rename the versioned pack, and atomically rename the manifest last.

- [ ] **Step 4: Run tests and verify GREEN**

Run: `python3 -m pytest content-service/tests/test_publication.py -q`

Expected: all publication tests pass and the injected failure leaves the old manifest unchanged.

- [ ] **Step 5: Commit**

```bash
git add content-service/src/calm_content/publication.py content-service/tests/test_publication.py
git commit -m "feat(service): publish content atomically"
```

### Task 3: Read-only HTTP service

**Files:**
- Create: `content-service/src/calm_content/server.py`
- Create: `content-service/tests/test_server.py`

**Interfaces:**
- Consumes: Task 1 validators and the public directory produced by Task 2.
- Produces: `ServerConfig(public_dir: Path, host: str, port: int)`.
- Produces: `create_server(config: ServerConfig) -> ThreadingHTTPServer`.
- HTTP: `GET /healthz`, `/readyz`, `/v1/manifest.json`, and `/v1/packs/{contentVersion}.json`.

- [ ] **Step 1: Write failing endpoint tests**

Start the server on port `0` in a test thread. Assert status, JSON content type, exact cache headers, manifest body equality, immutable pack body equality, 404 for unknown versions, 404 for `../` and URL-encoded traversal, and `HEAD` parity for public JSON endpoints.

- [ ] **Step 2: Run the focused tests and verify RED**

Run: `python3 -m pytest content-service/tests/test_server.py -q`

Expected: import failure for `calm_content.server`.

- [ ] **Step 3: Implement the route table and safe pack lookup**

Allow pack filenames only when the decoded path segment matches `^[0-9]{4}\.[0-9]{2}\.[0-9]{2}\.[0-9]+$`; join no caller-controlled path fragments before this check.

- [ ] **Step 4: Implement liveness and readiness semantics**

`/healthz` reports process liveness. `/readyz` reloads the manifest and referenced pack, verifies version, digest, and validation, and returns 200 only when the published pair is usable.

- [ ] **Step 5: Run tests and verify GREEN**

Run: `python3 -m pytest content-service/tests/test_server.py -q`

Expected: all endpoint, header, `HEAD`, and traversal tests pass.

- [ ] **Step 6: Commit**

```bash
git add content-service/src/calm_content/server.py content-service/tests/test_server.py
git commit -m "feat(service): serve versioned content"
```

### Task 4: Reviewed initial content pack and CLI

**Files:**
- Create: `contracts/bundled/initial-pack.v1.json`
- Create: `content-service/src/calm_content/cli.py`
- Create: `content-service/tests/test_initial_pack.py`

**Interfaces:**
- Consumes: Tasks 1–3.
- Produces CLI commands: `validate PACK`, `publish PACK`, and `serve`.
- Produces the canonical bundled pack consumed later by the Android assets source set.

- [ ] **Step 1: Write failing initial-pack tests**

Assert schema version `1`, exactly 4 enabled breathing items, exactly 20 enabled reflection items, 0.5/0.5 weights, unique IDs, at least one reflection with a complete original-text source, every item passing Task 1 validation, and no placeholder tokens such as `TBD`, `TODO`, `示例`, or `待补`.

- [ ] **Step 2: Run the focused tests and verify RED**

Run: `python3 -m pytest content-service/tests/test_initial_pack.py -q`

Expected: failure because `contracts/bundled/initial-pack.v1.json` does not exist.

- [ ] **Step 3: Author the 24 reviewed items**

Keep the secular entry tone. Separate original text, citation, modern reflection, and grounding instruction. Do not copy unverified source wording from the old project merely to fill the count.

- [ ] **Step 4: Implement the CLI entry point**

Expose `python3 -m calm_content.cli`; return exit code `0` on success and `2` for contract or publication errors, with stable error codes on stderr.

- [ ] **Step 5: Run validation and tests**

Run: `PYTHONPATH=content-service/src python3 -m calm_content.cli validate contracts/bundled/initial-pack.v1.json`

Expected: `valid contentVersion=<version> breathing=4 reflection=20`.

Run: `python3 -m pytest content-service/tests/test_initial_pack.py -q`

Expected: all initial-pack tests pass.

- [ ] **Step 6: Commit**

```bash
git add contracts/bundled content-service/src/calm_content/cli.py content-service/tests/test_initial_pack.py
git commit -m "feat(content): add reviewed launch library"
```

### Task 5: Live self-check and service documentation

**Files:**
- Create: `content-service/src/calm_content/self_check.py`
- Create: `content-service/tests/test_self_check.py`
- Create: `content-service/README.md`

**Interfaces:**
- Consumes: all earlier tasks.
- Produces: `CheckReport(ok: bool, manifest_version: str | None, item_count: int | None, problems: tuple[str, ...])`.
- Produces: `check_service(base_url: str, timeout_seconds: float = 5.0) -> CheckReport`.
- Adds CLI command: `self-check BASE_URL`.

- [ ] **Step 1: Write failing self-check tests**

Cover a valid published pair, unreachable service, readyz 503, mismatched manifest/pack version, mismatched digest, wrong item count, and the required review-focus case where `/healthz` stays 200 while `/readyz` is 503 for a corrupt referenced pack.

- [ ] **Step 2: Run the focused tests and verify RED**

Run: `python3 -m pytest content-service/tests/test_self_check.py -q`

Expected: import failure for `calm_content.self_check`.

- [ ] **Step 3: Implement the self-check**

Use `urllib.request` with explicit timeouts. Check health, readiness, manifest, pack, digest, version equality, full validation, and the exact 24-item launch count.

- [ ] **Step 4: Document local publication and serving**

Document commands from the repository root, the public directory layout, cache semantics, how to interpret `/healthz` versus `/readyz`, and the rule that cloud deployment is not proved by local tests.

- [ ] **Step 5: Run the complete service suite**

Run: `python3 -m pytest content-service/tests -q`

Expected: all service tests pass.

- [ ] **Step 6: Run one local runtime smoke**

Publish to a temporary public directory, start `serve` on `127.0.0.1:8088`, and run `self-check http://127.0.0.1:8088`.

Expected: `ok contentVersion=<version> itemCount=24`.

- [ ] **Step 7: Commit**

```bash
git add content-service
git commit -m "test(service): add live content self-check"
```

## Plan completion evidence

This plan is complete only when:

- `python3 -m pytest content-service/tests -q` passes;
- the canonical launch pack validates with exactly 4 breathing and 20 reflection items;
- local `/healthz`, `/readyz`, manifest, and pack requests pass the self-check;
- the working tree contains no uncommitted plan-owned changes.

These results prove the local service and contract only. They do not prove cloud deployment, public reachability, Android integration, editorial acceptance by a domain expert, store review, or publication.
