# High-Priority Improvement Batch

**Date:** 2026-05-23
**Branch:** `refactor/high-priority-batch`

## Scope

Six independent fixes targeting a performance bug, a user-facing error code bug, missing test coverage, code duplication, a Java version mismatch, and an orphaned module.

---

## #1: Fix Feed Cache (Performance Bug)

**Files:** 1 (`FragmentsEngine.kt`)
**Lines:** ~5 changed

### Problem

`FragmentsEngine.generateAllFeeds()` (line 302) caches feed output and checks for freshness with `===` (referential equality). But `collectResolvedFragments()` always produces a new list via `distinctBy`, so the cache never hits. RSS, sitemap, and llms.txt are regenerated on every request.

### Change

Replace the `===` reference check with a content hash comparison:

- Remove `@Volatile private var feedContentSnapshot: List<Fragment>?`
- Add `@Volatile private var feedContentHash: Int = 0`
- After `collectResolvedFragments()`, compute `fragments.hashCode()` and compare to the stored hash
- On cache miss, store the new hash alongside the cached output

`List.hashCode()` is O(n) but the list is typically small (< 1000 fragments). This is far cheaper than regenerating RSS + sitemap + llms.txt on every request.

---

## #2: IllegalArgumentException → 400 (Bug Fix)

**Files:** 2
**Lines:** ~2 changed

### Problem

Four adapters (http4k, Javalin, Quarkus, Micronaut) throw `IllegalArgumentException` for invalid user input (non-numeric year/month, missing search query). `ErrorResponse.fromException()` doesn't handle this type, so it falls through to the catch-all `else -> 500 to internalError()`. Users get a 500 instead of 400.

### Change

Add a branch to `ErrorResponse.fromException()`:

```kotlin
is IllegalArgumentException -> 400 to badRequest(e.message ?: "Invalid request")
```

This is placed before the `is FragmentError` catch-all so it takes precedence. No adapter changes needed — the existing `throw IllegalArgumentException(...)` calls in all 4 adapters now correctly map to 400.

Spring is unaffected — it uses `ResponseStatusException(BAD_REQUEST)` directly.

---

## #3: RequestValidation Tests

**Files:** 1 created (`RequestValidationTest.kt`)
**Lines:** ~200 added

### Problem

`RequestValidation` (92 lines) validates all user-facing input (slugs, tags, years, months, search queries) with zero test coverage. This is the security-critical defense-in-depth layer.

### Test cases

| Method | Valid cases | Invalid/boundary cases |
|--------|------------|----------------------|
| `validateSlug` | Normal slug, max-length (128) | Blank, too long, uppercase, special chars, dots, underscores |
| `validateTag` | Normal tag | Blank, invalid chars |
| `validateCategory` | Normal category | Blank, invalid chars |
| `validateAuthorId` | Normal id | Blank, invalid chars |
| `validatePage` | Normal, 1, 10000 | Clamped: 0→1, -1→1, 10001→10000 |
| `validateMonth` | 1, 6, 12 | 0, 13, -1 |
| `validateYear` | 1970, 2024, 3000 | 1969, 3001 |
| `validateSearchQuery` | Normal, max length (500) | Blank, whitespace-only, too long |
| `validateAutocompleteLimit` | 1, 25, 50 | Clamped: 0→1, 51→50, 100→50 |
| `validateMaxResults` | 1, 50, 100 | Clamped: 0→1, 101→100 |

---

## #4: Extract Shared `defaultUrlBuilder`

**Files:** 4 (1 created, 3 modified)
**Lines:** ~30 removed, ~10 added

### Problem

An identical `urlBuilder` lambda (10 lines) is copy-pasted in Spring, Quarkus, and Micronaut configurations. Any bug fix or URL format change must be applied 3 times.

### Change

Create a top-level function in `fragments-adapter-core`:

```kotlin
fun defaultUrlBuilder(fragment: Fragment): String =
    when (fragment.template) {
        FragmentTemplates.BLOG, FragmentTemplates.BLOG_POST -> {
            val date = fragment.date ?: return "/${fragment.slug}"
            "/blog/${date.year}/${"%02d".format(date.monthValue)}/${fragment.slug}"
        }
        else -> "/page/${fragment.slug}"
    }
```

Replace the inline lambdas in Spring, Quarkus, and Micronaut configurations with:

```kotlin
urlBuilder = ::defaultUrlBuilder
```

Note: The `FileSystemFragmentRepository` constructor takes `urlBuilder: (Fragment) -> String`. The function reference `::defaultUrlBuilder` satisfies this signature.

---

## #5: Bump Java 17 → 21

**Files:** 1 (`pom.xml`)
**Lines:** 3 changed

### Problem

Lucene 10.x requires Java 21 minimum, but the project targets Java 17. CI runs on Java 21 so tests pass, but consumers on Java 17 will get `UnsupportedClassVersionError` at runtime.

### Change

In the parent `pom.xml`:
- `<java.version>17</java.version>` → `<java.version>21</java.version>`
- Enforcer rule `<version>[17,)</version>` → `<version>[21,)</version>`
- Update message: `"Java 17 or higher is required."` → `"Java 21 or higher is required."`

The `jvmTarget` property inherits from `java.version` so it updates automatically. CI already uses Java 21 — no workflow changes needed.

---

## #6: Remove `fragments-image-optimization-core`

**Files:** Delete module directory + 2 POM edits
**Lines:** ~919 deleted, 2 removed

### Problem

The `fragments-image-optimization-core` module (3 source files, 3 test files, ~919 lines) has zero consumers. No module depends on it, no code imports from it. It uses AWT/desktop code that fails in headless environments.

### Change

1. Remove `<module>fragments-image-optimization-core</module>` from parent POM line 90
2. Remove the `<dependency>` entry from `fragments-bom/pom.xml` line 43
3. Delete the `fragments-image-optimization-core/` directory
