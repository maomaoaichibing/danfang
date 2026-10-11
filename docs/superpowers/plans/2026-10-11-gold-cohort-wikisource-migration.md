# Gold Cohort Wikisource Migration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Migrate the five Buddhist gold-cohort sources from CBETA references to fixed Wikisource revisions while preserving the review gate and recording layered attribution and licensing.

**Architecture:** Keep runtime source fields small and compatible, but add a separate machine-readable attribution manifest for underlying-work rights, Wikisource revision identity, history, license, access date, and exact-text hash. Protect the migration with repository tests, then regenerate deterministic review artifacts and add a human-readable field-by-field migration report.

**Tech Stack:** JSON editorial sources, Python/pytest contract tests, deterministic Markdown generators.

**Spec:** `content-source/gold-cohort-01/source-authorization-decision-packet.md`

## Global Constraints

- Only the five `source_check` records in `01-buddhist-analysis.json` may change.
- Every source URL must be an HTTPS Wikisource fixed-revision URL containing the approved `oldid`.
- Runtime `rights` records the reused digital text as `licensed`; the manifest separately records the ancient underlying work as `public_domain` and the page text license as `CC BY-SA 4.0`.
- Remove CBETA version, line-number, and URL dependencies from the five runtime sources and regenerated review artifacts.
- Keep all five `sourceDecision=null`, all existing review flags, and `gateStatus=in_review`.
- Do not compile into a formal pool, copy into Android assets, upload, contact a rights holder, or publish.

## Review Focus

- A mutable Wikisource URL without `oldid` must fail the migration contract test.
- A missing history or license URL must fail the attribution-manifest test.
- Any mismatch between the exact source text and its recorded SHA-256 must fail.
- Any CBETA residue in runtime sources or regenerated review artifacts must fail.
- Any non-null source decision or changed gate status must fail existing register tests.

---

### Task 1: Fixed sources and machine-readable attribution

**Files:**
- Create: `content-source/gold-cohort-01/source-attribution.json`
- Modify: `content-source/gold-cohort-01/01-buddhist-analysis.json`
- Modify: `content-service/tests/test_gold_cohort.py`

**Interfaces:**
- Consumes: fixed revision mapping and licensing boundaries in the spec.
- Produces: five Wikisource-backed runtime sources plus `source-attribution.json` schema version 1.

- [ ] **Step 1: Write failing tests** for exact item-to-oldid mapping, no CBETA runtime residue, layered license metadata, history links, access date, and SHA-256 integrity.
- [ ] **Step 2: Run focused tests** with `python3 -m pytest content-service/tests/test_gold_cohort.py -q`; expected failure is the old CBETA fields and missing manifest.
- [ ] **Step 3: Migrate the five source objects and add the attribution manifest** using the exact values approved in the spec.
- [ ] **Step 4: Run the focused tests again**; expected result is all tests passing.
- [ ] **Step 5: Commit** only the source JSON, attribution manifest, and focused tests.

### Task 2: Difference report and deterministic review artifacts

**Files:**
- Create: `content-source/gold-cohort-01/source-migration-diff.md`
- Modify: `content-source/gold-cohort-01/README.md`
- Modify: `content-source/gold-cohort-01/review-packet.md`
- Modify: `content-source/gold-cohort-01/reader-review.md`
- Modify: `content-service/tests/test_gold_cohort.py`

**Interfaces:**
- Consumes: Task 1 source fields and attribution manifest.
- Produces: human-readable before/after evidence and regenerated review artifacts.

- [ ] **Step 1: Write failing tests** requiring all five IDs in the difference report and requiring regenerated review artifacts to contain fixed Wikisource revisions, `licensed`, and no CBETA dependency.
- [ ] **Step 2: Run the focused tests**; expected failure is stale generated Markdown and the missing difference report.
- [ ] **Step 3: Add the field-by-field difference report, document regeneration commands, and regenerate both review artifacts** from source JSON.
- [ ] **Step 4: Run focused review/gold-cohort tests**; expected result is all passing.
- [ ] **Step 5: Commit** the report, README, generated artifacts, and tests.

### Task 3: Whole-suite verification and branch review

**Files:**
- Verify only; modify only if a test-first fix is required.

**Interfaces:**
- Consumes: Tasks 1 and 2.
- Produces: verification evidence and a final author self-review because subagent delegation is not authorized for this task.

- [ ] **Step 1: Run `python3 -m pytest content-service/tests -q`**; expected result is the full suite passing.
- [ ] **Step 2: Run path-scoped whitespace, JSON, decision-state, and CBETA-residue checks.**
- [ ] **Step 3: Review the complete migration diff against the spec, grade findings, and apply at most one RED→GREEN fix pass for Important or Critical findings.**
- [ ] **Step 4: Report file/test proof separately from runtime, device, cloud, review, and publication proof.**
