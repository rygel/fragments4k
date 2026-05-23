# High-Priority Improvement Batch Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix 6 high-priority issues — feed cache bug, IllegalArgumentException→500 bug, missing RequestValidation tests, urlBuilder duplication, Java version bump, orphaned module removal.

**Architecture:** Each task is independent and can be implemented in any order. Tasks 1-3 are bug fixes, Task 4 is deduplication, Task 5 is a version bump, Task 6 is module deletion.

**Tech Stack:** Kotlin 2.2.0, JUnit 5, Maven

---

## File Structure

| Action | File | Responsibility |
|--------|------|---------------|
| Modify | `fragments-adapter-core/src/main/kotlin/.../FragmentsEngine.kt` | Fix feed cache hash comparison |
| Modify | `fragments-adapter-core/src/main/kotlin/.../ErrorResponse.kt` | Add IllegalArgumentException branch |
| Create | `fragments-adapter-core/src/test/kotlin/.../RequestValidationTest.kt` | Tests for all 10 validation methods |
| Create | `fragments-adapter-core/src/main/kotlin/.../DefaultUrlBuilder.kt` | Shared urlBuilder function |
| Modify | `fragments-spring-boot/src/main/kotlin/.../FragmentsSpringConfiguration.kt` | Use shared urlBuilder |
| Modify | `fragments-quarkus/src/main/kotlin/.../FragmentsQuarkusConfiguration.kt` | Use shared urlBuilder |
| Modify | `fragments-micronaut/src/main/kotlin/.../FragmentsMicronautConfiguration.kt` | Use shared urlBuilder |
| Modify | `pom.xml` | Bump Java 17→21, remove image-optimization module |
| Modify | `fragments-bom/pom.xml` | Remove image-optimization dependency |
| Delete | `fragments-image-optimization-core/` | Entire directory |

---

### Task 1: Fix Feed Cache

**Files:**
- Modify: `fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/FragmentsEngine.kt` (lines 100-105, 302-328)

- [ ] **Step 1: Replace reference-equality cache with hash comparison**

In `FragmentsEngine.kt`, replace the cache fields (lines 100-102):

```kotlin
// BEFORE:
@Volatile private var cachedFeedOutput: FeedOutput? = null

@Volatile private var feedContentSnapshot: List<Fragment>? = null

// AFTER:
@Volatile private var cachedFeedOutput: FeedOutput? = null

@Volatile private var feedContentHash: Int = 0
```

Replace the cache check in `generateAllFeeds()` (line 305):

```kotlin
// BEFORE:
if (cached != null && feedContentSnapshot === fragments) return cached

// AFTER:
val currentHash = fragments.hashCode()
if (cached != null && feedContentHash == currentHash) return cached
```

Replace the cache update (line 326):

```kotlin
// BEFORE:
cachedFeedOutput = output
feedContentSnapshot = fragments

// AFTER:
cachedFeedOutput = output
feedContentHash = currentHash
```

- [ ] **Step 2: Verify compilation and existing tests**

Run: `mvn test -pl fragments-adapter-core -am -T 4`
Expected: BUILD SUCCESS (existing tests should still pass)

- [ ] **Step 3: Commit**

```bash
git add fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/FragmentsEngine.kt
git commit -m "fix: replace feed cache reference equality with hash comparison"
```

---

### Task 2: IllegalArgumentException → 400

**Files:**
- Modify: `fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/ErrorResponse.kt` (line 17-34)

- [ ] **Step 1: Add IllegalArgumentException branch to fromException()**

In `ErrorResponse.kt`, add a new branch in `fromException()` BEFORE the `is FragmentError` catch-all:

```kotlin
fun fromException(e: Exception): Pair<Int, ErrorResponse> =
    when (e) {
        is FragmentError.ValidationFailed -> {
            400 to badRequest(e.message ?: "Invalid request")
        }

        is FragmentError.NotFound -> {
            404 to notFound(e.message ?: "Resource not found")
        }

        is IllegalArgumentException -> {
            400 to badRequest(e.message ?: "Invalid request")
        }

        is FragmentError -> {
            500 to internalError()
        }

        else -> {
            500 to internalError()
        }
    }
```

- [ ] **Step 2: Verify tests pass**

Run: `mvn test -pl fragments-adapter-core,fragments-http4k,fragments-javalin -am -T 4`
Expected: BUILD SUCCESS

- [ ] **Step 3: Commit**

```bash
git add fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/ErrorResponse.kt
git commit -m "fix: map IllegalArgumentException to 400 instead of 500"
```

---

### Task 3: RequestValidation Tests

**Files:**
- Create: `fragments-adapter-core/src/test/kotlin/io/github/rygel/fragments/adapter/RequestValidationTest.kt`

- [ ] **Step 1: Create the test file**

```kotlin
package io.github.rygel.fragments.adapter

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RequestValidationTest {

    // -- validateSlug ---------------------------------------------------------

    @Test
    fun testValidateSlugAcceptsValidSlug() {
        val result = RequestValidation.validateSlug("hello-world")
        assertEquals("hello-world", result.getOrThrow())
    }

    @Test
    fun testValidateSlugAcceptsSimpleSlug() {
        val result = RequestValidation.validateSlug("test")
        assertTrue(result.isSuccess)
    }

    @Test
    fun testValidateSlugAcceptsNumericSlug() {
        val result = RequestValidation.validateSlug("123")
        assertTrue(result.isSuccess)
    }

    @Test
    fun testValidateSlugRejectsBlank() {
        val result = RequestValidation.validateSlug("")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsWhitespace() {
        val result = RequestValidation.validateSlug("   ")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsTooLong() {
        val result = RequestValidation.validateSlug("a".repeat(129))
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugAcceptsMaxLength() {
        val result = RequestValidation.validateSlug("a".repeat(128))
        assertTrue(result.isSuccess)
    }

    @Test
    fun testValidateSlugRejectsUppercase() {
        val result = RequestValidation.validateSlug("Hello-World")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsSpecialChars() {
        val result = RequestValidation.validateSlug("hello_world")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsDots() {
        val result = RequestValidation.validateSlug("hello.world")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsTrailingHyphen() {
        val result = RequestValidation.validateSlug("hello-")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsLeadingHyphen() {
        val result = RequestValidation.validateSlug("-hello")
        assertTrue(result.isFailure)
    }

    // -- validateTag ----------------------------------------------------------

    @Test
    fun testValidateTagAcceptsValidTag() {
        val result = RequestValidation.validateTag("kotlin")
        assertEquals("kotlin", result.getOrThrow())
    }

    @Test
    fun testValidateTagRejectsBlank() {
        val result = RequestValidation.validateTag("")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateTagRejectsInvalidChars() {
        val result = RequestValidation.validateTag("Kotlin")
        assertTrue(result.isFailure)
    }

    // -- validateCategory -----------------------------------------------------

    @Test
    fun testValidateCategoryAcceptsValid() {
        val result = RequestValidation.validateCategory("technology")
        assertEquals("technology", result.getOrThrow())
    }

    @Test
    fun testValidateCategoryRejectsBlank() {
        val result = RequestValidation.validateCategory("")
        assertTrue(result.isFailure)
    }

    // -- validateAuthorId -----------------------------------------------------

    @Test
    fun testValidateAuthorIdAcceptsValid() {
        val result = RequestValidation.validateAuthorId("john-doe")
        assertEquals("john-doe", result.getOrThrow())
    }

    @Test
    fun testValidateAuthorIdRejectsBlank() {
        val result = RequestValidation.validateAuthorId("")
        assertTrue(result.isFailure)
    }

    // -- validatePage ---------------------------------------------------------

    @Test
    fun testValidatePageAcceptsValid() {
        val result = RequestValidation.validatePage(5)
        assertEquals(5, result.getOrThrow())
    }

    @Test
    fun testValidatePageClampsBelowMinimum() {
        val result = RequestValidation.validatePage(0)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidatePageClampsNegative() {
        val result = RequestValidation.validatePage(-1)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidatePageClampsAboveMaximum() {
        val result = RequestValidation.validatePage(10001)
        assertEquals(10000, result.getOrThrow())
    }

    @Test
    fun testValidatePageAcceptsMinimum() {
        val result = RequestValidation.validatePage(1)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidatePageAcceptsMaximum() {
        val result = RequestValidation.validatePage(10000)
        assertEquals(10000, result.getOrThrow())
    }

    // -- validateMonth --------------------------------------------------------

    @Test
    fun testValidateMonthAcceptsValid() {
        val result = RequestValidation.validateMonth(6)
        assertEquals(6, result.getOrThrow())
    }

    @Test
    fun testValidateMonthAcceptsJanuary() {
        val result = RequestValidation.validateMonth(1)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidateMonthAcceptsDecember() {
        val result = RequestValidation.validateMonth(12)
        assertEquals(12, result.getOrThrow())
    }

    @Test
    fun testValidateMonthRejectsZero() {
        val result = RequestValidation.validateMonth(0)
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateMonthRejectsThirteen() {
        val result = RequestValidation.validateMonth(13)
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateMonthRejectsNegative() {
        val result = RequestValidation.validateMonth(-1)
        assertTrue(result.isFailure)
    }

    // -- validateYear ---------------------------------------------------------

    @Test
    fun testValidateYearAcceptsValid() {
        val result = RequestValidation.validateYear(2024)
        assertEquals(2024, result.getOrThrow())
    }

    @Test
    fun testValidateYearAcceptsMinimum() {
        val result = RequestValidation.validateYear(1970)
        assertEquals(1970, result.getOrThrow())
    }

    @Test
    fun testValidateYearAcceptsMaximum() {
        val result = RequestValidation.validateYear(3000)
        assertEquals(3000, result.getOrThrow())
    }

    @Test
    fun testValidateYearRejectsBelowMinimum() {
        val result = RequestValidation.validateYear(1969)
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateYearRejectsAboveMaximum() {
        val result = RequestValidation.validateYear(3001)
        assertTrue(result.isFailure)
    }

    // -- validateSearchQuery --------------------------------------------------

    @Test
    fun testValidateSearchQueryAcceptsValid() {
        val result = RequestValidation.validateSearchQuery("kotlin coroutines")
        assertEquals("kotlin coroutines", result.getOrThrow())
    }

    @Test
    fun testValidateSearchQueryTrimsWhitespace() {
        val result = RequestValidation.validateSearchQuery("  kotlin  ")
        assertEquals("kotlin", result.getOrThrow())
    }

    @Test
    fun testValidateSearchQueryRejectsBlank() {
        val result = RequestValidation.validateSearchQuery("")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSearchQueryRejectsWhitespaceOnly() {
        val result = RequestValidation.validateSearchQuery("   ")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSearchQueryRejectsTooLong() {
        val result = RequestValidation.validateSearchQuery("a".repeat(501))
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSearchQueryAcceptsMaxLength() {
        val result = RequestValidation.validateSearchQuery("a".repeat(500))
        assertTrue(result.isSuccess)
    }

    // -- validateAutocompleteLimit -------------------------------------------

    @Test
    fun testValidateAutocompleteLimitAcceptsValid() {
        val result = RequestValidation.validateAutocompleteLimit(10)
        assertEquals(10, result.getOrThrow())
    }

    @Test
    fun testValidateAutocompleteLimitClampsBelowMinimum() {
        val result = RequestValidation.validateAutocompleteLimit(0)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidateAutocompleteLimitClampsAboveMaximum() {
        val result = RequestValidation.validateAutocompleteLimit(100)
        assertEquals(50, result.getOrThrow())
    }

    @Test
    fun testValidateAutocompleteLimitAcceptsMinimum() {
        val result = RequestValidation.validateAutocompleteLimit(1)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidateAutocompleteLimitAcceptsMaximum() {
        val result = RequestValidation.validateAutocompleteLimit(50)
        assertEquals(50, result.getOrThrow())
    }

    // -- validateMaxResults ---------------------------------------------------

    @Test
    fun testValidateMaxResultsAcceptsValid() {
        val result = RequestValidation.validateMaxResults(25)
        assertEquals(25, result.getOrThrow())
    }

    @Test
    fun testValidateMaxResultsClampsBelowMinimum() {
        val result = RequestValidation.validateMaxResults(0)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidateMaxResultsClampsAboveMaximum() {
        val result = RequestValidation.validateMaxResults(200)
        assertEquals(100, result.getOrThrow())
    }

    @Test
    fun testValidateMaxResultsAcceptsMinimum() {
        val result = RequestValidation.validateMaxResults(1)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidateMaxResultsAcceptsMaximum() {
        val result = RequestValidation.validateMaxResults(100)
        assertEquals(100, result.getOrThrow())
    }
}
```

- [ ] **Step 2: Run tests**

Run: `mvn test -pl fragments-adapter-core -am -T 4 -Dtest=RequestValidationTest`
Expected: All tests pass

- [ ] **Step 3: Commit**

```bash
git add fragments-adapter-core/src/test/kotlin/io/github/rygel/fragments/adapter/RequestValidationTest.kt
git commit -m "test: add comprehensive tests for RequestValidation"
```

---

### Task 4: Extract Shared urlBuilder

**Files:**
- Create: `fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/DefaultUrlBuilder.kt`
- Modify: `fragments-spring-boot/src/main/kotlin/io/github/rygel/fragments/spring/FragmentsSpringConfiguration.kt`
- Modify: `fragments-quarkus/src/main/kotlin/.../FragmentsQuarkusConfiguration.kt`
- Modify: `fragments-micronaut/src/main/kotlin/.../FragmentsMicronautConfiguration.kt`

- [ ] **Step 1: Create the shared function**

Create `fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/DefaultUrlBuilder.kt`:

```kotlin
package io.github.rygel.fragments.adapter

import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentTemplates

fun defaultUrlBuilder(fragment: Fragment): String =
    when (fragment.template) {
        FragmentTemplates.BLOG, FragmentTemplates.BLOG_POST -> {
            val date = fragment.date ?: return "/${fragment.slug}"
            "/blog/${date.year}/${"%02d".format(date.monthValue)}/${fragment.slug}"
        }

        else -> {
            "/page/${fragment.slug}"
        }
    }
```

- [ ] **Step 2: Update Spring configuration**

In `FragmentsSpringConfiguration.kt`, replace the inline lambda (lines 28-39) with:

```kotlin
urlBuilder = ::defaultUrlBuilder,
```

Add the import:

```kotlin
import io.github.rygel.fragments.adapter.defaultUrlBuilder
```

Remove the now-unused imports if any (e.g., `FragmentTemplates` if only used in the urlBuilder).

- [ ] **Step 3: Update Quarkus configuration**

Same pattern. In `FragmentsQuarkusConfiguration.kt`, replace the inline lambda with `urlBuilder = ::defaultUrlBuilder,` and add the import. Remove unused `FragmentTemplates` import if applicable.

- [ ] **Step 4: Update Micronaut configuration**

Same pattern. In `FragmentsMicronautConfiguration.kt`, replace the inline lambda with `urlBuilder = ::defaultUrlBuilder,` and add the import. Remove unused `FragmentTemplates` import if applicable.

- [ ] **Step 5: Verify compilation and tests**

Run: `mvn test-compile -pl fragments-spring-boot,fragments-quarkus,fragments-micronaut -am -T 4`
Expected: BUILD SUCCESS

- [ ] **Step 6: Commit**

```bash
git add fragments-adapter-core/ fragments-spring-boot/ fragments-quarkus/ fragments-micronaut/
git commit -m "refactor: extract shared defaultUrlBuilder from adapter configurations"
```

---

### Task 5: Bump Java 17 → 21

**Files:**
- Modify: `pom.xml` (lines 39, 433-434)

- [ ] **Step 1: Update Java version**

In the parent `pom.xml`:

Line 39: `<java.version>17</java.version>` → `<java.version>21</java.version>`

Lines 433-434:

```xml
<!-- BEFORE: -->
<version>[17,)</version>
<message>Java 17 or higher is required.</message>

<!-- AFTER: -->
<version>[21,)</version>
<message>Java 21 or higher is required.</message>
```

- [ ] **Step 2: Verify build**

Run: `mvn verify -Pintegration -T 4`
Expected: BUILD SUCCESS (CI already uses Java 21)

- [ ] **Step 3: Commit**

```bash
git add pom.xml
git commit -m "build: bump Java target from 17 to 21 (required by Lucene 10.x)"
```

---

### Task 6: Remove fragments-image-optimization-core

**Files:**
- Modify: `pom.xml` (line 90)
- Modify: `fragments-bom/pom.xml` (line 43)
- Delete: `fragments-image-optimization-core/`

- [ ] **Step 1: Remove module from parent POM**

In `pom.xml`, delete line 90:

```xml
        <module>fragments-image-optimization-core</module>
```

- [ ] **Step 2: Remove from BOM**

In `fragments-bom/pom.xml`, delete the dependency entry for `fragments-image-optimization-core` (around line 43):

```xml
                <dependency>
                    <groupId>io.github.rygel</groupId>
                    <artifactId>fragments-image-optimization-core</artifactId>
                    <version>${project.version}</version>
                </dependency>
```

- [ ] **Step 3: Delete the module directory**

```bash
rm -rf fragments-image-optimization-core
```

- [ ] **Step 4: Verify build**

Run: `mvn verify -Pintegration -T 4`
Expected: BUILD SUCCESS (module had no consumers)

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "chore: remove unused fragments-image-optimization-core module"
```

---

### Task 7: Final Verification and PR

- [ ] **Step 1: Run full build**

Run: `mvn verify -Pintegration -T 4`
Expected: BUILD SUCCESS

- [ ] **Step 2: Create feature branch and PR**

```bash
git checkout -b refactor/high-priority-batch
git push origin refactor/high-priority-batch
```

Open PR targeting `develop`.

## Self-Review

1. **Spec coverage:** Task 1 = #1 (feed cache), Task 2 = #2 (IAE→400), Task 3 = #3 (RequestValidation tests), Task 4 = #4 (urlBuilder), Task 5 = #5 (Java 21), Task 6 = #6 (remove image module). All 6 spec items covered.

2. **Placeholder scan:** No TBD/TODO/placeholders. All steps contain actual code.

3. **Type consistency:** `defaultUrlBuilder` takes `Fragment` and returns `String`, matching the `urlBuilder: (Fragment) -> String` parameter in `FileSystemFragmentRepository`. Function reference `::defaultUrlBuilder` satisfies this lambda type.
