# Medium-Priority Batch Design

Date: 2026-05-23

## Scope

Three independent fixes targeting adapter consistency and CI robustness.

## 1. Javalin Archive Type: `"month"` → `"year-month"`

**File:** `fragments-javalin/.../FragmentsJavalinAdapter.kt:202`

**Problem:** Javalin passes `"month"` as the archive `type` for year+month pages. All other adapters (Spring, Quarkus, Micronaut, http4k) pass `"year-month"`.

**Fix:** One-line change — `"month"` → `"year-month"`.

**Risk:** None. The `type` field on `ArchiveViewModel` is not referenced in any template across all 6 demo apps.

## 2. Spring 404: Missing Template → ResponseStatusException

**File:** `fragments-spring-boot/.../FragmentsSpringController.kt:55,92`

**Problem:** The `page()` and `blogPost()` handlers return `"error/404"` as a view name when a fragment is not found. No `error/404.html` template exists, so Spring renders its default Whitelabel error page — inconsistent with other adapters that throw `FragmentError.NotFound` which gets caught by the adapter's error handler.

**Fix:** Replace `"error/404"` with `throw ResponseStatusException(HttpStatus.NOT_FOUND, "...")` at both call sites. Spring handles `ResponseStatusException` natively — the `GlobalExceptionHandler` is not involved.

**Risk:** Low. The existing `GlobalExceptionHandler` catches `Exception` subclasses but `ResponseStatusException` is handled by Spring's own `ResponseStatusExceptionHandler` before reaching custom handlers.

## 3. CI Version Extraction: grep → mvn help:evaluate

**Files:** `.github/workflows/release.yml:27-28`, `.github/workflows/publish-central.yml:31-32`

**Problem:** Both workflows extract the version via `grep -m1 '<version>' pom.xml | sed ...`. This grabs the first `<version>` tag in the file, which only works because the parent POM's own version happens to be first. If POM structure changes (e.g., adding a `<parent>` block, reordering elements), this silently breaks.

**Fix:** Replace with:
```bash
VERSION=$(mvn help:evaluate -Dexpression=project.version -q -DforceStdout)
```
This uses Maven's own model resolution — always correct regardless of POM layout.

**Risk:** Negligible. `mvn help:evaluate` is a standard Maven plugin. Adds ~3 seconds to the step but eliminates fragility.

## Out of Scope

- `publish.yml` `push to main` trigger — confirmed intentional (main only receives release merges from develop)
- Removing `ArchiveViewModel.type` field — deferred; larger change with no user impact
- `TextEscapeUtils.escapeHtml` `/` escaping — low priority
