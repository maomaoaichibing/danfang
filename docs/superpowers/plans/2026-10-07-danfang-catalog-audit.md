# Danfang Formal Catalog Audit Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add a deterministic, read-only audit command for the current formal Danfang content pack and generate version-bound JSON and Markdown evidence for its structural, editorial, source, and audio-slice risks.

**Architecture:** Decode the existing pack through the production contract, inspect it with a new pure audit module, and render one immutable report into machine-readable JSON and reviewer-facing Markdown. Findings are typed as `warning` or `blocker`; the command writes both reports before applying its configured exit policy, never rewrites the input pack, never changes publication state, and never calls network or cloud APIs.

**Tech Stack:** Python 3.11+, dataclasses, `unicodedata`, `hashlib`, JSON, pytest, existing `calm_content` contract and CLI.

**Spec:** `docs/superpowers/specs/2026-10-07-danfang-gold-content-cohort-design.md`

## Global Constraints

- Treat `contracts/bundled/initial-pack.v3.json` as read-only input. Capture its SHA-256 before and after every artifact-generation step and require equality.
- Do not edit Android code, bundled assets, release manifests, cloud objects, or production service configuration in this plan.
- Keep code/test/runtime/device/cloud/review/publish proof separate. This plan produces code, tests, and local report artifacts only.
- Audit findings are evidence, not automated editorial decisions. The tool may identify candidates for listening or revision but must not delete, rewrite, publish, or mark any item approved.
- Use stable ordering everywhere: findings by `(severity_rank, code, item_ids, field_paths, message)`, maps by key, items by ID, and media intervals by `(media_url, clip_start_ms, clip_end_ms, item_id)`.
- Near-duplicate normalization is exactly Unicode NFKC, lowercase, then removal of all Unicode whitespace and punctuation. Compare only normalized text of at least 12 characters; emit a warning at character-trigram Jaccard `>= 0.82`.
- Scan user-visible data for at least `北小河`, `YiJuan`, `同版本内容目录`, and `推荐`. A hit in a user-visible field is a blocker even if the current Android renderer happens to hide that field.
- Audio checks use declared metadata only. They cannot prove semantic fit, audible integrity, or correct edit points; every audio finding and the listening queue must state that human listening remains required.
- Missing mandatory source fields, invalid media clips, and internal terms in user-visible fields are blockers. Near duplicates, overlap/gap anomalies, concentration, generic reassurance, diagnostic language, and absolute language are warnings unless a stricter contract already rejects them.
- No HTTP requests are part of this command. URL completeness means syntactically valid HTTPS presence, not live reachability.

## Review Focus

- The CLI must still write both requested report files when findings contain blockers, then return exit code `2` under the default `--fail-on blocker` policy.
- A malformed pack that cannot be decoded must return the repository-standard exit code `2`, print a concise error, and write neither a partial JSON report nor a misleading Markdown report.
- The input hash embedded in both outputs must match the exact bytes audited; tests must prove the command did not change the source file.
- Multiple content items may reference the same source audio. Clip bounds must be checked against the source media duration, not only the item’s declared duration.
- A zero-video catalog is reported as a supply fact, not as an unsupported-client error.

---

## File Structure

### Audit engine

- Create `content-service/src/calm_content/catalog_audit.py`: report dataclasses, pack inspection, copy normalization, duplicate analysis, source checks, media interval checks, and deterministic renderers.
- Create `content-service/tests/test_catalog_audit.py`: focused unit coverage for every finding class and deterministic output.

### CLI and production evidence

- Modify `content-service/src/calm_content/cli.py`: add the `catalog-audit` subcommand and exit-policy handling.
- Create `content-service/tests/test_catalog_audit_cli.py`: process behavior, output paths, exit codes, and input immutability.
- Create `content-service/tests/test_production_catalog_audit.py`: bind the generated report to the current formal pack and prevent report drift.
- Create `content-source/catalog-audits/production-2026.10.03.1/audit.json`: generated machine-readable evidence.
- Create `content-source/catalog-audits/production-2026.10.03.1/audit.md`: generated reviewer-facing evidence.

---

### Task 1: Report model, catalog summary, and deterministic rendering

**Files:**
- Create: `content-service/src/calm_content/catalog_audit.py`
- Create: `content-service/tests/test_catalog_audit.py`

**Interfaces:**

```python
class AuditSeverity(str, Enum):
    WARNING = "warning"
    BLOCKER = "blocker"

@dataclass(frozen=True)
class AuditFinding:
    code: str
    severity: AuditSeverity
    message: str
    item_ids: tuple[str, ...] = ()
    field_paths: tuple[str, ...] = ()
    details: Mapping[str, object] = field(default_factory=dict)

@dataclass(frozen=True)
class ListeningQueueEntry:
    item_id: str
    media_url: str
    clip_start_ms: int | None
    clip_end_ms: int | None
    reason_codes: tuple[str, ...]

@dataclass(frozen=True)
class CatalogAuditReport:
    audit_schema_version: int
    tool_version: str
    input_sha256: str
    schema_version: int
    content_version: str
    pack_id: str
    item_count: int
    enabled_item_count: int
    random_safe_item_count: int
    format_counts: Mapping[str, int]
    daily_pool: Mapping[str, object]
    findings: tuple[AuditFinding, ...]
    listening_queue: tuple[ListeningQueueEntry, ...]

def audit_pack(pack: ContentPack, *, input_sha256: str) -> CatalogAuditReport: ...
def render_audit_json(report: CatalogAuditReport) -> bytes: ...
def render_audit_markdown(report: CatalogAuditReport) -> bytes: ...
```

- [ ] **Step 1: Write failing report-model tests** for exact top-level keys, format counts, enabled and random-safe counts, daily-pool echo, zero-video supply note, stable finding sort, UTF-8 JSON with trailing newline, and a Markdown summary with blocker/warning/listening counts. Add `test_pack_validation_error_is_reported_as_blocker` using `pack.generated_at` as deterministic validation time.
- [ ] **Step 2: Run `cd content-service && python3 -m pytest -q tests/test_catalog_audit.py -k 'summary or render or deterministic'`**; expect import/missing-symbol failures.
- [ ] **Step 3: Implement immutable report types and summary-only `audit_pack`**. Set `audit_schema_version=1` and `tool_version="catalog-audit/1"`; never use the current clock. Run existing `validate_pack` against `pack.generated_at` (or emit `pack_validation_error` if absent) and convert its first contract error into a blocker rather than mutating or publishing the pack.
- [ ] **Step 4: Implement canonical JSON and Markdown renderers**. JSON uses `sort_keys=True`, `ensure_ascii=False`, two-space indentation, and one final newline. Markdown is derived only from the report object and contains the input hash, catalog identity, format table, findings, and listening queue.
- [ ] **Step 5: Run the focused tests from Step 2 twice**; expect both runs to pass and identical rendered bytes.
- [ ] **Step 6: Commit only Task 1 paths** with `git commit -m "feat: add deterministic catalog audit report"`.

### Task 2: Copy, source, distribution, and internal-information analysis

**Files:**
- Modify: `content-service/src/calm_content/catalog_audit.py`
- Modify: `content-service/tests/test_catalog_audit.py`

**Interfaces:**

```python
def normalize_copy(value: str) -> str: ...
def trigram_jaccard(left: str, right: str) -> float: ...
def visible_text_fields(item: RuntimeContentItem) -> tuple[tuple[str, str], ...]: ...
def source_findings(item: RuntimeContentItem) -> tuple[AuditFinding, ...]: ...
```

**Required finding codes:**

- `pack_validation_error`
- `duplicate_id`, `duplicate_title`, `duplicate_primary_copy`, `duplicate_action_copy`
- `near_duplicate_copy`
- `generic_reassurance`, `diagnostic_language`, `absolute_language`
- `copy_too_short`, `copy_too_long`, `missing_action`, `missing_risk_boundary`
- `format_concentration`, `theme_concentration`, `state_concentration`, `method_concentration`
- `internal_term_visible`
- `source_missing_title`, `source_missing_original_text`, `source_missing_citation`, `source_missing_https_url`, `source_missing_rights`, `source_layering_ambiguous`

- [ ] **Step 1: Add failing normalization and similarity tests** covering NFKC full-width characters, mixed case, Chinese/ASCII punctuation, whitespace removal, text shorter than 12, identical trigram sets, a `0.82` boundary, and deterministic pair ordering.
- [ ] **Step 2: Add failing finding tests** from minimal in-memory v3 packs: exact duplicate title/body/action, one near duplicate, each language lexicon, missing action/risk boundary, over-concentrated format/theme/state/method, visible `北小河`, and every incomplete-source field.
- [ ] **Step 3: Run `cd content-service && python3 -m pytest -q tests/test_catalog_audit.py -k 'copy or duplicate or source or internal or concentration'`**; expect missing analyzer failures.
- [ ] **Step 4: Implement visible-field extraction without `asdict` guessing**. Enumerate the actual wire-visible strings for breathing, text, audio, video, and experience items; include `lead`, title, body/prompt/steps/action, captions, transcript summaries, and source modern note where present.
- [ ] **Step 5: Implement exact and near-duplicate analysis**. Group exact duplicates after normalization, compare each eligible normalized field only once per unordered pair, and include similarity rounded to four decimals in `details`.
- [ ] **Step 6: Implement editorial signal checks and documented lexicons** as module constants. Keep matches explainable by returning the matched phrase and field path; do not use opaque scoring or auto-rewriting.
- [ ] **Step 7: Implement source completeness/layering checks**. A present `Source` requires nonblank title/original text/citation/rights and a URL whose parsed scheme is `https` and hostname is nonempty; flag identical normalized product copy and original text as ambiguous layering.
- [ ] **Step 8: Re-run all `tests/test_catalog_audit.py` tests**; expect zero failures and no change to existing contract validation behavior.
- [ ] **Step 9: Commit only Task 2 paths** with `git commit -m "feat: audit catalog copy and sources"`.

### Task 3: Audio metadata, interval analysis, and listening queue

**Files:**
- Modify: `content-service/src/calm_content/catalog_audit.py`
- Modify: `content-service/tests/test_catalog_audit.py`

**Interfaces:**

```python
@dataclass(frozen=True)
class MediaInterval:
    item_id: str
    media_url: str
    source_duration_ms: int | None
    clip_start_ms: int | None
    clip_end_ms: int | None

def media_findings(items: Sequence[RuntimeContentItem]) -> tuple[
    tuple[AuditFinding, ...],
    tuple[ListeningQueueEntry, ...],
]: ...
```

Use `MIN_CLIP_MS = 5_000`, `DURATION_TOLERANCE_MS = 1_500`, `OVERLAP_WARNING_MS = 250`, and `GAP_WARNING_MS = 2_000`. Missing metadata or invalid bounds are blockers; duplicate intervals, overlap above 250 ms, gaps above 2 seconds, and clips below 5 seconds are warnings.

**Required finding codes:**

- `media_missing_url`, `media_missing_mime_type`, `media_missing_duration`, `media_missing_byte_size`, `media_missing_sha256`
- `clip_missing_bounds`, `clip_negative_bound`, `clip_reversed`, `clip_exceeds_source`, `clip_duration_mismatch`
- `clip_duplicate_interval`, `clip_overlap`, `clip_gap`, `clip_too_short`

- [ ] **Step 1: Add failing metadata tests** for each missing field, non-HTTPS media URL, absent clip bounds, negative/reversed bounds, `clipEndMs` beyond source duration, and mismatch between item duration and the selected interval.
- [ ] **Step 2: Add failing same-source interval tests** for exact duplicate ranges, partial overlap, a configurable suspicious gap, adjacent clips, and a clip shorter than the documented minimum. Assert that all anomalous items enter the listening queue exactly once with combined reason codes.
- [ ] **Step 3: Run `cd content-service && python3 -m pytest -q tests/test_catalog_audit.py -k 'media or clip or listening'`**; expect missing media analyzer failures.
- [ ] **Step 4: Implement field checks using the existing `MediaAsset` contract**. Convert declared seconds to integer milliseconds once, compare interval length with item duration using an explicit tolerance constant, and never fetch the URL.
- [ ] **Step 5: Implement per-source interval analysis**. Sort intervals stably; identical ranges emit `clip_duplicate_interval`, positive intersection emits `clip_overlap`, and positive separation emits `clip_gap` only when above the documented threshold. Invalid intervals do not participate in adjacency math after their blocker is recorded.
- [ ] **Step 6: Build the deterministic listening queue** from every audio item plus any item with a media warning/blocker; state in Markdown that only human listening can verify semantic alignment and edit quality.
- [ ] **Step 7: Run the full audit unit file**; expect zero failures.
- [ ] **Step 8: Commit only Task 3 paths** with `git commit -m "feat: audit audio clip integrity"`.

### Task 4: CLI contract and immutable output behavior

**Files:**
- Modify: `content-service/src/calm_content/cli.py`
- Create: `content-service/tests/test_catalog_audit_cli.py`

**CLI contract:**

```text
python3 -m calm_content.cli catalog-audit PACK \
  --json-output PATH \
  --markdown-output PATH \
  [--fail-on blocker|never]
```

- Exit `0`: valid pack and no configured failing severity.
- Exit `2`: both reports written, then `--fail-on blocker` observed at least one blocker.
- Exit `2`: decode or I/O failure; no partial final output files. Invalid argparse usage keeps argparse's standard exit `2`.

- [ ] **Step 1: Write failing parser/CLI tests** for required paths, default `--fail-on blocker`, explicit `never`, parent-directory creation, two outputs, blocker exit `2`, malformed-pack exit `2`, and concise stderr.
- [ ] **Step 2: Add an input-immutability test** that records source bytes, mtime, and SHA-256 before and after both exit-0 and exit-2 runs.
- [ ] **Step 3: Add an atomic-output test** that pre-creates valid reports, triggers a malformed input, and proves neither final report is replaced by a partial file.
- [ ] **Step 4: Run `cd content-service && python3 -m pytest -q tests/test_catalog_audit_cli.py`**; expect unknown-command failures.
- [ ] **Step 5: Wire `catalog-audit` into `build_parser()` and `main()`**. Decode once, hash the same raw bytes, render both outputs to sibling temporary files, replace final paths only after both renders succeed, then apply exit policy.
- [ ] **Step 6: Re-run the CLI test and the existing CLI/compiler/release tests** with `python3 -m pytest -q tests/test_catalog_audit_cli.py tests/test_review_compiler_v4.py tests/test_release_bundle.py`; expect zero failures.
- [ ] **Step 7: Commit only Task 4 paths** with `git commit -m "feat: expose catalog audit cli"`.

### Task 5: Generate and bind the formal 2026.10.03.1 audit evidence

**Files:**
- Create: `content-source/catalog-audits/production-2026.10.03.1/audit.json`
- Create: `content-source/catalog-audits/production-2026.10.03.1/audit.md`
- Create: `content-service/tests/test_production_catalog_audit.py`

**Interfaces:**

- Input: `contracts/bundled/initial-pack.v3.json`
- Output identity: `contentVersion == "2026.10.03.1"`
- Expected current inventory: 256 total items, 10 breathing, 50 text, 196 audio, 0 video; tests must fail visibly if the formal pack changes rather than silently updating the report.

- [ ] **Step 1: Write the failing production-report regression test**. Assert formal pack identity and counts, output input SHA-256 equality, report regeneration byte equality, nonempty listening queue for the 196 audio items, zero-video supply wording, and unchanged input bytes.
- [ ] **Step 2: Run `cd content-service && python3 -m pytest -q tests/test_production_catalog_audit.py`**; expect missing-artifact failure.
- [ ] **Step 3: Capture the formal pack SHA-256 and run the CLI with `--fail-on never`** to generate both version-bound outputs. Do not hand-edit generated files.
- [ ] **Step 4: Inspect the resulting blocker/warning codes and spot-check at least five report links back to exact item IDs and field paths**. Record no editorial decision in the generated report.
- [ ] **Step 5: Recompute the input SHA-256 and require exact equality with Step 3**. If it differs, stop and investigate before staging anything.
- [ ] **Step 6: Run `python3 -m pytest -q tests/test_catalog_audit.py tests/test_catalog_audit_cli.py tests/test_production_catalog_audit.py`**; expect zero failures and byte-identical regeneration.
- [ ] **Step 7: Commit only the two generated artifacts and the production regression test** with `git commit -m "docs: record formal catalog audit"`.

### Task 6: Full verification and handoff

**Files:**
- No planned product-file changes.

- [ ] **Step 1: Run the complete content-service suite**: `cd content-service && python3 -m pytest -q`; record the exact result.
- [ ] **Step 2: Run `git diff --check` and inspect `git status --short`**. Confirm unrelated pre-existing Android/content/media changes remain untouched and unstaged.
- [ ] **Step 3: Run the production audit twice into two temporary directories** with `--fail-on never`, compare both JSON and Markdown with `cmp`, and compare them with the committed artifacts.
- [ ] **Step 4: Run the same audit with default exit policy**. Require both outputs to exist even if the current catalog returns exit `2`; record the exact blocker/warning counts without labeling them reviewed or fixed.
- [ ] **Step 5: Re-read the approved spec sections 8, 11, 12, and 13** and map every promised audit class to a passing test or generated report section.
- [ ] **Step 6: Stop before content edits, audio replacement, Android installation, cloud upload, deployment, or formal publication**. Present the audit findings as the input to the separately approved remediation stage.

---

## Final Verification Commands

```bash
cd /Users/zhangxiaohei/Documents/Codex/2026-09-27/new-chat/.worktrees/danfang-content-v2-diagnostic/content-service
python3 -m pytest -q

cd ..
PYTHONPATH=content-service/src python3 -m calm_content.cli catalog-audit \
  contracts/bundled/initial-pack.v3.json \
  --json-output content-source/catalog-audits/production-2026.10.03.1/audit.json \
  --markdown-output content-source/catalog-audits/production-2026.10.03.1/audit.md \
  --fail-on never

shasum -a 256 contracts/bundled/initial-pack.v3.json
git diff --check
git status --short
```

Expected local result: the Python suite passes; two deterministic audit artifacts are bound to the exact formal-pack hash and inventory; the input pack is unchanged. This does not prove human editorial acceptance, audio listening acceptance, Android behavior, cloud state, production activation, or store release.
