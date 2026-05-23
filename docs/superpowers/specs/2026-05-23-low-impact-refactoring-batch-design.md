# Low-Impact Refactoring Batch

**Date:** 2026-05-23
**Branch:** `refactor/low-impact-batch`

## Scope

Three independent refactorings targeting dead code elimination, missing test coverage, and fragile hand-rolled JSON construction.

---

## #1: Javalin Manual JSON → `ctx.json()`

**Files touched:** 1
**Lines changed:** ~6 removed, 0 added (net negative)

### Problem

`FragmentsJavalinAdapter.kt` defines a `writeJson` extension (lines 67-72) that manually constructs a JSON string via `TextEscapeUtils.escapeJson()` and string concatenation. The exception handler on line 59 already uses Javalin's built-in `ctx.json(errorResponse)` for the same `ErrorResponse` type.

### Change

Delete the `writeJson` extension function. Replace its two call sites (lines 94, 126) with `ctx.status(404).json(errorResponse)` using the same pattern as the exception handler.

Remove the `TextEscapeUtils` import from `FragmentsJavalinAdapter.kt`.

### Impact

- Removes the last `escapeJson()` caller outside SEO module
- Consistent error serialization across all Javalin routes
- No behaviour change — `ctx.json()` uses Jackson under the hood (already on classpath via Javalin)

---

## #2: Tests for `DefaultScheduledPublicationJob`

**Files added:** 1 (`ScheduledPublicationJobTest.kt`)
**Lines added:** ~180

### Problem

`DefaultScheduledPublicationJob` (90 lines) has non-trivial logic — listener callbacks, error accumulation, timing, result aggregation — but zero test coverage.

### Test cases

| Test | What it verifies |
|------|-----------------|
| `testEmptyScheduledListReturnsEmptyResult` | No due fragments → returns result with `published=0`, `failed=0`, `skipped=0` |
| `testSuccessfulPublications` | All results succeed → `published=N`, `failed=0`, `success=true` |
| `testPartialFailures` | Some results fail → correct counts, error messages collected |
| `testListenerOnBeforePublicationsCalled` | `onBeforePublications` receives the due fragments list |
| `testListenerOnAfterPublicationsCalled` | `onAfterPublications` receives the final result |
| `testListenerOnPublicationErrorCalled` | Failed fragments trigger `onPublicationError` with correct fragment + error |
| `testExecutionTimeMeasured` | `executionTime > 0` in result |
| `testScheduledPublicationResultProperties` | `total` computed property, `success` flag |

### Approach

- Use `fragments-core` test module's `InMemoryFragmentRepository` (already has `getScheduledFragmentsDueForPublication` and `publishScheduledFragments` implementations)
- Create a mock `ScheduledPublicationListener` that records callbacks
- Use `runTest` for coroutine virtual time (no file I/O involved)

---

## #3: SEO Module JSON → `org.json`

**Files touched:** 4 (+ 1 pom.xml)
**Lines changed:** ~200 removed, ~120 added (net -80)

### Problem

Four files in `fragments-seo-core` build JSON-LD structured data entirely via `StringBuilder`/`buildString` with `TextEscapeUtils.escapeJson()`. This is fragile, hard to read, and duplicates escaping logic that `JSONObject`/`JSONArray` handle natively.

### Change

Add `org.json:json` dependency to `fragments-seo-core/pom.xml` (already in parent `<dependencyManagement>` as `${org-json.version}` = `20250517`).

Rewrite the JSON-LD generation in each file using `JSONObject` and `JSONArray`:

| File | Current approach | New approach |
|------|-----------------|--------------|
| `SeoMetadata.generateJsonLd()` | `StringBuilder` with 6 `escapeJson` calls | `JSONObject` with `.put()` |
| `PersonSchemaGenerator.generate()` | `buildString` with 6 `escapeJson` calls | `JSONObject` with `.put()` |
| `FaqSchemaGenerator.generate()` | `buildString` with 2 `escapeJson` calls | `JSONObject` + `JSONArray` |
| `BreadcrumbGenerator.generate()` | `buildString` with 2 `escapeJson` calls | `JSONObject` + `JSONArray` |

Return `jsonObject.toString(indent)` to produce formatted output matching the existing pretty-printed style.

### Test impact

Existing tests use `contains()` assertions on JSON strings. Since `org.json` produces standard JSON with proper escaping, the test assertions for field presence will continue to pass. Some formatting assertions (exact whitespace) may need minor adjustment.

### Follow-up

After this change, `TextEscapeUtils.escapeJson()` has **zero remaining callers**. Remove the `escapeJson()` method from `TextEscapeUtils`. The `escapeHtml()` and `titleCase()` methods remain — they are still used by SEO meta tags and `SeoExtensions.kt` respectively.

---

## Not in scope

- **Related posts consolidation** — two algorithms serve different purposes (runtime scoring vs. pre-computed relationships); not worth merging
- **`TextEscapeUtils.escapeHtml()` migration** — used by 20+ HTML meta tag calls; no `org.json` benefit since these are HTML attributes, not JSON
- **`TextEscapeUtils` full removal** — `escapeHtml()` and `titleCase()` remain heavily used
