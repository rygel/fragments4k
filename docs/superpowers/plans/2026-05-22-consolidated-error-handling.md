# Consolidated Error Handling Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace ad-hoc exceptions with a sealed `FragmentError` hierarchy, eliminate `ValidationResult<T>`, and make all HTTP adapters catch typed errors.

**Architecture:** Introduce `FragmentError` sealed class (extends `Exception`) in `fragments-core`. Repository write methods use `FragmentError` subtypes in `Result.failure(...)`. `RequestValidation` returns `Result<T>` instead of `ValidationResult<T>`. Engine propagates typed errors. HTTP adapters catch `FragmentError` subtypes.

**Tech Stack:** Kotlin 2.2.0, JUnit 5, ktlint, Maven

---

## Task 1: Create `FragmentError` sealed class

**Files:**
- Create: `fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentError.kt`
- Test: `fragments-core/src/test/kotlin/io/github/rygel/fragments/FragmentErrorTest.kt`

- [ ] **Step 1: Write the failing test**

```kotlin
package io.github.rygel.fragments

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class FragmentErrorTest {

    @Test
    fun notFoundContainsSlug() {
        val error = FragmentError.NotFound("my-slug")
        assertEquals("my-slug", error.slug)
        assertTrue(error.message!!.contains("my-slug"))
    }

    @Test
    fun invalidTransitionContainsDetails() {
        val error = FragmentError.InvalidTransition(
            from = FragmentStatus.DRAFT,
            to = FragmentStatus.ARCHIVED,
            slug = "test",
        )
        assertEquals(FragmentStatus.DRAFT, error.from)
        assertEquals(FragmentStatus.ARCHIVED, error.to)
        assertEquals("test", error.slug)
        assertTrue(error.message!!.contains("DRAFT"))
        assertTrue(error.message!!.contains("ARCHIVED"))
    }

    @Test
    fun ioErrorWrapsCause() {
        val cause = IOException("disk full")
        val error = FragmentError.IoError("writing fragment", cause)
        assertEquals("writing fragment", error.detail)
        assertEquals(cause, error.cause)
    }

    @Test
    fun readOnlyContainsOperation() {
        val error = FragmentError.ReadOnly("updateFragmentStatus")
        assertEquals("updateFragmentStatus", error.operation)
    }

    @Test
    fun validationFailedCarriesMessage() {
        val error = FragmentError.ValidationFailed("Slug must not be blank")
        assertEquals("Slug must not be blank", error.message)
    }

    @Test
    fun allSubtypesAreFragmentErrors() {
        val errors: List<FragmentError> = listOf(
            FragmentError.NotFound("a"),
            FragmentError.InvalidTransition(FragmentStatus.DRAFT, FragmentStatus.PUBLISHED, "b"),
            FragmentError.IoError("x", IOException("err")),
            FragmentError.ReadOnly("op"),
            FragmentError.ValidationFailed("msg"),
        )
        errors.forEach { assertNotNull(it.message) }
    }

    @Test
    fun worksInResultFailure() {
        val result: Result<String> = Result.failure(FragmentError.NotFound("missing"))
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertNotNull(error)
        assertTrue(error is FragmentError.NotFound)
        assertEquals("missing", (error as FragmentError.NotFound).slug)
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn test -pl fragments-core -Dtest=FragmentErrorTest -T 4`
Expected: FAIL — `FragmentError` unresolved

- [ ] **Step 3: Write implementation**

```kotlin
package io.github.rygel.fragments

import java.io.IOException

sealed class FragmentError(message: String) : Exception(message) {
    data class NotFound(val slug: String) : FragmentError("Fragment not found: $slug")

    data class InvalidTransition(
        val from: FragmentStatus,
        val to: FragmentStatus,
        val slug: String,
    ) : FragmentError("Invalid transition from $from to $to for fragment: $slug")

    data class IoError(
        val detail: String,
        override val cause: IOException,
    ) : FragmentError("I/O error: $detail")

    data class ReadOnly(val operation: String) : FragmentError("Read-only repository cannot perform: $operation")

    data class ValidationFailed(override val message: String) : FragmentError(message)
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn test -pl fragments-core -Dtest=FragmentErrorTest -T 4`
Expected: PASS (8 tests)

- [ ] **Step 5: Commit**

```bash
git add fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentError.kt fragments-core/src/test/kotlin/io/github/rygel/fragments/FragmentErrorTest.kt
git commit -m "feat: add FragmentError sealed hierarchy for typed domain errors"
```

---

## Task 2: Update `FileSystemFragmentRepository` to use `FragmentError`

**Files:**
- Modify: `fragments-core/src/main/kotlin/io/github/rygel/fragments/FileSystemFragmentRepository.kt`

- [ ] **Step 1: Replace all `Result.failure(IllegalArgumentException("Fragment not found: $slug"))`**

There are 4 occurrences at lines 172, 414, 608, 633. Replace each with:

```kotlin
Result.failure(FragmentError.NotFound(slug))
```

Line 651 uses `"Fragment file not found: $slug"` — also replace with `FragmentError.NotFound(slug)`.

- [ ] **Step 2: Replace `Result.failure(IllegalStateException(...))` for invalid transitions**

Line 182-189 (in `updateFragmentStatus`). Replace:

```kotlin
return@withContext Result.failure(
    IllegalStateException(
        "Cannot transition '$slug' from ${currentFragment.status} to $status. " +
            "Valid transitions from ${currentFragment.status}: [$valid]. " +
            "Pass force=true to bypass this check.",
    ),
)
```

With:

```kotlin
return@withContext Result.failure(
    FragmentError.InvalidTransition(
        from = currentFragment.status,
        to = status,
        slug = slug,
    ),
)
```

Lines 639-641 (`revertToRevision` — wraps `revertedFragment.exceptionOrNull()`). Replace:

```kotlin
Result.failure(revertedFragment.exceptionOrNull() ?: IllegalStateException("Revert failed for '$slug' to revision $revisionId"))
```

With:

```kotlin
val cause = revertedFragment.exceptionOrNull()
Result.failure(cause ?: FragmentError.IoError("Revert failed for '$slug' to revision $revisionId", IOException("Unknown error")))
```

Line 647 (`revertToRevision` — revert produced null). Replace:

```kotlin
return@withContext Result.failure(IllegalStateException("Revert produced null result for '$slug' revision $revisionId"))
```

With:

```kotlin
return@withContext Result.failure(FragmentError.IoError("Revert produced null result for '$slug' revision $revisionId", IOException("Revert returned null")))
```

- [ ] **Step 3: Replace `Result.failure(IOException("Failed to..."))` for I/O errors**

Lines 219, 453, 615, 674. Each wraps a caught `IOException e`. Replace the pattern:

```kotlin
Result.failure(IOException("Failed to ...: ${e.message}", e))
```

With:

```kotlin
Result.failure(FragmentError.IoError("Failed to ...: ${e.message}", e))
```

Specifically:

Line 219:
```kotlin
Result.failure(FragmentError.IoError("Failed to update status of fragment '$slug' to $status: ${e.message}", e))
```

Line 453:
```kotlin
Result.failure(FragmentError.IoError("Failed to schedule fragment '$slug' for $publishDate: ${e.message}", e))
```

Line 615:
```kotlin
Result.failure(FragmentError.IoError("Failed to create revision for fragment '$slug': ${e.message}", e))
```

Line 674:
```kotlin
Result.failure(FragmentError.IoError("Failed to write reverted fragment '$slug' (revision $revisionId): ${e.message}", e))
```

- [ ] **Step 4: Add import**

Add `import io.github.rygel.fragments.FragmentError` to the imports. Since `FragmentError` is in the same package (`io.github.rygel.fragments`), no import is needed. Verify this.

- [ ] **Step 5: Run tests**

Run: `mvn test -pl fragments-core -T 4`
Expected: All existing tests pass (no test assertions changed, only error payload types)

- [ ] **Step 6: Commit**

```bash
git add fragments-core/src/main/kotlin/io/github/rygel/fragments/FileSystemFragmentRepository.kt
git commit -m "refactor: FileSystemFragmentRepository uses FragmentError typed failures"
```

---

## Task 3: Update `ClasspathFragmentRepository` to use `FragmentError`

**Files:**
- Modify: `fragments-core/src/main/kotlin/io/github/rygel/fragments/ClasspathFragmentRepository.kt`

- [ ] **Step 1: Replace all `Result.failure(UnsupportedOperationException("ClasspathFragmentRepository is read-only"))`**

4 occurrences at lines 181, 214, 224, 233. Replace each with:

```kotlin
Result.failure(FragmentError.ReadOnly("ClasspathFragmentRepository is read-only"))
```

For line 214 (`scheduleMultiple`), the original wraps each item:

```kotlin
Result.failure<Fragment>(UnsupportedOperationException("ClasspathFragmentRepository is read-only"))
```

Replace with:

```kotlin
Result.failure<Fragment>(FragmentError.ReadOnly("ClasspathFragmentRepository is read-only"))
```

- [ ] **Step 2: Run tests**

Run: `mvn test -pl fragments-core -T 4`
Expected: PASS

- [ ] **Step 3: Commit**

```bash
git add fragments-core/src/main/kotlin/io/github/rygel/fragments/ClasspathFragmentRepository.kt
git commit -m "refactor: ClasspathFragmentRepository uses FragmentError.ReadOnly"
```

---

## Task 4: Update `InMemoryFragmentRepository` to use `FragmentError`

**Files:**
- Modify: `fragments-test-data-factories/src/main/kotlin/io/github/rygel/fragments/test/InMemoryFragmentRepository.kt`
- Modify: `fragments-test-data-factories/src/test/kotlin/io/github/rygel/fragments/test/InMemoryFragmentRepositoryTest.kt`

- [ ] **Step 1: Replace `Result.failure` calls in InMemoryFragmentRepository**

Line 93 (`updateFragmentStatus` — not found):
```kotlin
return Result.failure(FragmentError.NotFound(slug))
```

Lines 96-100 (`updateFragmentStatus` — invalid transition):
```kotlin
return Result.failure(
    FragmentError.InvalidTransition(
        from = current.status,
        to = status,
        slug = slug,
    ),
)
```

Line 155 (`scheduleMultiple` — not found):
```kotlin
Result.failure(FragmentError.NotFound(slug))
```

Line 194 (`createRevision` — read-only):
```kotlin
Result.failure(FragmentError.ReadOnly("InMemoryFragmentRepository does not support revisions"))
```

Line 203 (`revertToRevision` — read-only):
```kotlin
Result.failure(FragmentError.ReadOnly("InMemoryFragmentRepository does not support revisions"))
```

Add import: `import io.github.rygel.fragments.FragmentError`

- [ ] **Step 2: Update tests to assert on FragmentError subtypes**

In `InMemoryFragmentRepositoryTest`, update `updateFragmentStatusRejectsInvalidTransition`:

```kotlin
val error = result.exceptionOrNull()
assertTrue(error is FragmentError.InvalidTransition)
assertEquals(FragmentStatus.DRAFT, (error as FragmentError.InvalidTransition).from)
assertEquals(FragmentStatus.EXPIRED, error.to)
```

Add import: `import io.github.rygel.fragments.FragmentError`

- [ ] **Step 3: Run tests**

Run: `mvn test -pl fragments-test-data-factories -T 4`
Expected: PASS

- [ ] **Step 4: Commit**

```bash
git add fragments-test-data-factories/src/main/kotlin/io/github/rygel/fragments/test/InMemoryFragmentRepository.kt fragments-test-data-factories/src/test/kotlin/io/github/rygel/fragments/test/InMemoryFragmentRepositoryTest.kt
git commit -m "refactor: InMemoryFragmentRepository uses FragmentError typed failures"
```

---

## Task 5: Replace `ValidationResult<T>` with `Result<T>` in `RequestValidation`

**Files:**
- Modify: `fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/RequestValidation.kt`
- Delete: `fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/ValidationResult.kt` (if it's a separate file — currently inline in RequestValidation.kt)

- [ ] **Step 1: Replace `ValidationResult` class and all method return types**

The `ValidationResult<T>` data class is defined at the top of `RequestValidation.kt`. Delete it entirely. Update all methods:

```kotlin
object RequestValidation {
    private val SLUG_PATTERN = Regex("^[a-z0-9]+(-[a-z0-9]+)*$")
    private const val SLUG_MAX_LENGTH = 128
    private const val QUERY_MAX_LENGTH = 500
    private const val PAGE_MIN = 1
    private const val PAGE_MAX = 10000
    private const val AUTOCOMPLETE_MIN = 1
    private const val AUTOCOMPLETE_MAX = 50
    private const val MAX_RESULTS_MIN = 1
    private const val MAX_RESULTS_MAX = 100
    private const val YEAR_MIN = 1970
    private const val YEAR_MAX = 3000

    fun validateSlug(slug: String): Result<String> {
        if (slug.isBlank()) {
            return Result.failure(FragmentError.ValidationFailed("Slug must not be blank"))
        }
        if (slug.length > SLUG_MAX_LENGTH) {
            return Result.failure(FragmentError.ValidationFailed("Slug exceeds maximum length of $SLUG_MAX_LENGTH"))
        }
        if (!SLUG_PATTERN.matches(slug)) {
            return Result.failure(FragmentError.ValidationFailed("Slug contains invalid characters"))
        }
        return Result.success(slug)
    }

    fun validateTag(tag: String): Result<String> = validateSlugLike(tag, "Tag")

    fun validateCategory(category: String): Result<String> = validateSlugLike(category, "Category")

    fun validateAuthorId(authorId: String): Result<String> = validateSlugLike(authorId, "Author ID")

    fun validatePage(page: Int): Result<Int> {
        val clamped = page.coerceIn(PAGE_MIN, PAGE_MAX)
        return Result.success(clamped)
    }

    fun validateMonth(month: Int): Result<Int> {
        if (month < 1 || month > 12) {
            return Result.failure(FragmentError.ValidationFailed("Month must be between 1 and 12"))
        }
        return Result.success(month)
    }

    fun validateYear(year: Int): Result<Int> {
        if (year < YEAR_MIN || year > YEAR_MAX) {
            return Result.failure(FragmentError.ValidationFailed("Year must be between $YEAR_MIN and $YEAR_MAX"))
        }
        return Result.success(year)
    }

    fun validateSearchQuery(query: String): Result<String> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            return Result.failure(FragmentError.ValidationFailed("Search query must not be blank"))
        }
        if (trimmed.length > QUERY_MAX_LENGTH) {
            return Result.failure(FragmentError.ValidationFailed("Search query exceeds maximum length of $QUERY_MAX_LENGTH"))
        }
        return Result.success(trimmed)
    }

    fun validateAutocompleteLimit(limit: Int): Result<Int> {
        val clamped = limit.coerceIn(AUTOCOMPLETE_MIN, AUTOCOMPLETE_MAX)
        return Result.success(clamped)
    }

    fun validateMaxResults(maxResults: Int): Result<Int> {
        val clamped = maxResults.coerceIn(MAX_RESULTS_MIN, MAX_RESULTS_MAX)
        return Result.success(clamped)
    }

    private fun validateSlugLike(
        value: String,
        fieldName: String,
    ): Result<String> {
        if (value.isBlank()) {
            return Result.failure(FragmentError.ValidationFailed("$fieldName must not be blank"))
        }
        if (value.length > SLUG_MAX_LENGTH) {
            return Result.failure(FragmentError.ValidationFailed("$fieldName exceeds maximum length of $SLUG_MAX_LENGTH"))
        }
        if (!SLUG_PATTERN.matches(value)) {
            return Result.failure(FragmentError.ValidationFailed("$fieldName contains invalid characters"))
        }
        return Result.success(value)
    }
}
```

Add import: `import io.github.rygel.fragments.FragmentError`

- [ ] **Step 2: Check if `ValidationResult` is imported elsewhere**

Run: `grep -r "ValidationResult" fragments-adapter-core/ fragments-http4k/ fragments-spring-boot/ fragments-quarkus/ fragments-micronaut/ fragments-javalin/`

If no other files reference it, proceed. If they do, update those too.

- [ ] **Step 3: Run compile check**

Run: `mvn compile -pl fragments-adapter-core -am -T 4`
Expected: FAIL in FragmentsEngine (still uses old `validation.isValid` pattern — fixed in Task 6)

- [ ] **Step 4: Commit**

```bash
git add fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/RequestValidation.kt
git commit -m "refactor: RequestValidation returns Result<T> with FragmentError.ValidationFailed"
```

---

## Task 6: Update `FragmentsEngine` to consume `Result<T>` from validation

**Files:**
- Modify: `fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/FragmentsEngine.kt`

- [ ] **Step 1: Replace all validation check patterns**

Every occurrence of:

```kotlin
val validation = RequestValidation.validateXxx(value)
if (!validation.isValid) throw IllegalArgumentException(validation.errorMessage)
// use validation.value
```

Becomes:

```kotlin
val validatedXxx = RequestValidation.validateXxx(value).getOrThrow()
// use validatedXxx
```

Specific replacements (line numbers from current file):

**`getPage` (line 118-122):**
```kotlin
suspend fun getPage(slug: String): Fragment? {
    val validatedSlug = RequestValidation.validateSlug(slug).getOrThrow()
    return staticEngine.getPage(validatedSlug)
}
```

**`getBlogOverview` (line 126-129):**
```kotlin
suspend fun getBlogOverview(
    page: Int = 1,
    includeDrafts: Boolean = false,
): Page<Fragment> = blogEngine.getOverview(includeDrafts, RequestValidation.validatePage(page).getOrThrow())
```

**`getBlogPost` (line 131-139):**
```kotlin
suspend fun getBlogPost(
    year: String,
    month: String,
    slug: String,
): Fragment? {
    val validatedSlug = RequestValidation.validateSlug(slug).getOrThrow()
    return blogEngine.getPost(year, month, validatedSlug)
}
```

**`getBlogPostWithRelationships` (line 141-149):**
```kotlin
suspend fun getBlogPostWithRelationships(
    year: String,
    month: String,
    slug: String,
): Pair<Fragment?, ContentRelationships?> {
    val validatedSlug = RequestValidation.validateSlug(slug).getOrThrow()
    return blogEngine.getPostWithRelationships(year, month, validatedSlug)
}
```

**`getByTag` (line 176-183):**
```kotlin
suspend fun getByTag(
    tag: String,
    page: Int = 1,
): Page<Fragment> {
    val validatedTag = RequestValidation.validateTag(tag).getOrThrow()
    return blogEngine.getByTag(validatedTag, RequestValidation.validatePage(page).getOrThrow())
}
```

**`getByCategory` (line 185-192):**
```kotlin
suspend fun getByCategory(
    category: String,
    page: Int = 1,
): Page<Fragment> {
    val validatedCategory = RequestValidation.validateCategory(category).getOrThrow()
    return blogEngine.getByCategory(validatedCategory, RequestValidation.validatePage(page).getOrThrow())
}
```

**`getByAuthor` (line 194-201):**
```kotlin
suspend fun getByAuthor(
    authorId: String,
    page: Int = 1,
): Page<Fragment> {
    val validatedAuthor = RequestValidation.validateAuthorId(authorId).getOrThrow()
    return blogEngine.getByAuthor(validatedAuthor, RequestValidation.validatePage(page).getOrThrow())
}
```

**`getAuthor` (line 203-209) — special case, returns null on validation failure:**
```kotlin
suspend fun getAuthor(slugOrId: String): AuthorViewModel? {
    val validation = RequestValidation.validateAuthorId(slugOrId)
    if (validation.isFailure) return null
    val validatedValue = validation.getOrThrow()
    val author = authorRepository?.getBySlugOrId(validatedValue) ?: return null
    val postCount = blogEngine.getByAuthor(validatedValue, 1).totalItems
    return AuthorViewModel(author, postCount = postCount)
}
```

**`getByYear` (line 211-215):**
```kotlin
suspend fun getByYear(year: Int): List<Fragment> {
    val validatedYear = RequestValidation.validateYear(year).getOrThrow()
    return blogEngine.getByYear(validatedYear)
}
```

**`getByYearMonth` (line 217-226):**
```kotlin
suspend fun getByYearMonth(
    year: Int,
    month: Int,
): List<Fragment> {
    val validatedYear = RequestValidation.validateYear(year).getOrThrow()
    val validatedMonth = RequestValidation.validateMonth(month).getOrThrow()
    return blogEngine.getByYearMonth(validatedYear, validatedMonth)
}
```

**`search` (line 234-241):**
```kotlin
suspend fun search(
    query: String,
    maxResults: Int = 50,
): List<SearchResult> {
    val validatedQuery = RequestValidation.validateSearchQuery(query).getOrThrow()
    return searchEngine?.search(validatedQuery, RequestValidation.validateMaxResults(maxResults).getOrThrow()) ?: emptyList()
}
```

**`autocomplete` (line 243-250):**
```kotlin
suspend fun autocomplete(
    query: String,
    limit: Int = 10,
): List<SearchSuggestion> {
    val validatedQuery = RequestValidation.validateSearchQuery(query).getOrThrow()
    return searchEngine?.autocomplete(validatedQuery, RequestValidation.validateAutocompleteLimit(limit).getOrThrow()) ?: emptyList()
}
```

- [ ] **Step 2: Remove unused imports**

Remove `import io.github.rygel.fragments.adapter.ValidationResult` (if present). The `.getOrThrow()` call on a `Result<T>` will throw the `FragmentError.ValidationFailed` — which is a `FragmentError` (extends `Exception`) — so it propagates naturally.

- [ ] **Step 3: Run tests**

Run: `mvn test -pl fragments-adapter-core -am -T 4`
Expected: PASS

- [ ] **Step 4: Commit**

```bash
git add fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/FragmentsEngine.kt
git commit -m "refactor: FragmentsEngine uses Result.getOrThrow() for validation"
```

---

## Task 7: Update http4k adapter to catch `FragmentError` subtypes

**Files:**
- Modify: `fragments-http4k/src/main/kotlin/io/github/rygel/fragments/http4k/FragmentsHttp4kAdapter.kt`

- [ ] **Step 1: Replace `NoSuchElementException` throws with `FragmentError.NotFound`**

Line 106 (`handlePage`):
```kotlin
throw FragmentError.NotFound(slug)
```
instead of `throw NoSuchElementException("Page not found: $slug")`

Line 131 (`handleBlogPost`):
```kotlin
throw FragmentError.NotFound(slug)
```
instead of `throw NoSuchElementException("Post not found")`

- [ ] **Step 2: Update errorFilter to catch `FragmentError` subtypes**

Replace the `errorFilter` (lines 32-54):

```kotlin
@Suppress("TooGenericExceptionCaught")
private val errorFilter =
    Filter { next ->
        { request ->
            try {
                next(request)
            } catch (e: FragmentError.ValidationFailed) {
                logger.warn("Bad request: {}", e.message)
                Response(Status.BAD_REQUEST)
                    .header("Content-Type", "application/json")
                    .body(json.asFormatString(ErrorResponse.badRequest(e.message ?: "Invalid request")))
            } catch (e: FragmentError.NotFound) {
                logger.warn("Not found: {}", e.message)
                Response(Status.NOT_FOUND)
                    .header("Content-Type", "application/json")
                    .body(json.asFormatString(ErrorResponse.notFound(e.message ?: "Resource not found")))
            } catch (e: FragmentError) {
                logger.error("Fragment error: {}", e.message, e)
                Response(Status.INTERNAL_SERVER_ERROR)
                    .header("Content-Type", "application/json")
                    .body(json.asFormatString(ErrorResponse.internalError()))
            } catch (e: Exception) {
                logger.error("Unhandled exception", e)
                Response(Status.INTERNAL_SERVER_ERROR)
                    .header("Content-Type", "application/json")
                    .body(json.asFormatString(ErrorResponse.internalError()))
            }
        }
    }
```

Add import: `import io.github.rygel.fragments.FragmentError`

Remove import for `NoSuchElementException` if no longer used elsewhere in the file.

- [ ] **Step 3: Run tests**

Run: `mvn test -pl fragments-http4k -am -T 4`
Expected: PASS

- [ ] **Step 4: Commit**

```bash
git add fragments-http4k/src/main/kotlin/io/github/rygel/fragments/http4k/FragmentsHttp4kAdapter.kt
git commit -m "refactor: http4k adapter catches FragmentError subtypes"
```

---

## Task 8: Update Spring Boot adapter

**Files:**
- Modify: `fragments-spring-boot/src/main/kotlin/io/github/rygel/fragments/spring/GlobalExceptionHandler.kt`
- Modify: `fragments-spring-boot/src/main/kotlin/io/github/rygel/fragments/spring/FragmentsSpringController.kt` (if it throws `NoSuchElementException`)

- [ ] **Step 1: Update GlobalExceptionHandler**

Replace `@ExceptionHandler(IllegalArgumentException::class)` and `@ExceptionHandler(NoSuchElementException::class)`:

```kotlin
@ControllerAdvice
class GlobalExceptionHandler {
    private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    @ExceptionHandler(FragmentError.ValidationFailed::class)
    fun handleBadRequest(e: FragmentError.ValidationFailed): ResponseEntity<ErrorResponse> {
        logger.warn("Bad request: {}", e.message)
        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse(400, "Bad Request", e.message ?: "Invalid request"))
    }

    @ExceptionHandler(FragmentError.NotFound::class)
    fun handleNotFound(e: FragmentError.NotFound): ResponseEntity<ErrorResponse> {
        logger.warn("Not found: {}", e.message)
        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .body(ErrorResponse(404, "Not Found", e.message ?: "Resource not found"))
    }

    @ExceptionHandler(FragmentError::class)
    fun handleFragmentError(e: FragmentError): ResponseEntity<ErrorResponse> {
        logger.error("Fragment error: {}", e.message, e)
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ErrorResponse(500, "Internal Server Error", "An unexpected error occurred"))
    }

    @ExceptionHandler(Exception::class)
    fun handleGeneral(e: Exception): ResponseEntity<ErrorResponse> {
        logger.error("Unhandled exception", e)
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ErrorResponse(500, "Internal Server Error", "An unexpected error occurred"))
    }
}
```

Add import: `import io.github.rygel.fragments.FragmentError`

- [ ] **Step 2: Check FragmentsSpringController for NoSuchElementException throws**

Search for `NoSuchElementException` in the Spring controller. If found, replace with `FragmentError.NotFound`.

- [ ] **Step 3: Run compile check**

Run: `mvn compile -pl fragments-spring-boot -am -T 4`
Expected: PASS

- [ ] **Step 4: Commit**

```bash
git add fragments-spring-boot/
git commit -m "refactor: Spring adapter catches FragmentError subtypes"
```

---

## Task 9: Update Quarkus adapter

**Files:**
- Modify: `fragments-quarkus/src/main/kotlin/io/github/rygel/fragments/quarkus/GlobalExceptionMapper.kt`
- Modify: `fragments-quarkus/src/main/kotlin/io/github/rygel/fragments/quarkus/FragmentsQuarkusResource.kt` (if it throws `NoSuchElementException`)

- [ ] **Step 1: Update GlobalExceptionMapper**

```kotlin
@Provider
class GlobalExceptionMapper : ExceptionMapper<Exception> {
    private val logger = LoggerFactory.getLogger(GlobalExceptionMapper::class.java)

    override fun toResponse(exception: Exception): Response =
        when (exception) {
            is FragmentError.ValidationFailed -> {
                logger.warn("Bad request: {}", exception.message)
                Response
                    .status(Response.Status.BAD_REQUEST)
                    .entity(ErrorResponse(400, "Bad Request", exception.message ?: "Invalid request"))
                    .type(MediaType.APPLICATION_JSON_TYPE)
                    .build()
            }
            is FragmentError.NotFound -> {
                logger.warn("Not found: {}", exception.message)
                Response
                    .status(Response.Status.NOT_FOUND)
                    .entity(ErrorResponse(404, "Not Found", exception.message ?: "Resource not found"))
                    .type(MediaType.APPLICATION_JSON_TYPE)
                    .build()
            }
            is FragmentError -> {
                logger.error("Fragment error: {}", exception.message, exception)
                Response
                    .status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(ErrorResponse(500, "Internal Server Error", "An unexpected error occurred"))
                    .type(MediaType.APPLICATION_JSON_TYPE)
                    .build()
            }
            else -> {
                logger.error("Unhandled exception", exception)
                Response
                    .status(Response.Status.INTERNAL_SERVER_ERROR)
                    .entity(ErrorResponse(500, "Internal Server Error", "An unexpected error occurred"))
                    .type(MediaType.APPLICATION_JSON_TYPE)
                    .build()
            }
        }
}
```

Add import: `import io.github.rygel.fragments.FragmentError`

- [ ] **Step 2: Check FragmentsQuarkusResource for NoSuchElementException throws**

Search for `NoSuchElementException` in the Quarkus resource. If found, replace with `FragmentError.NotFound`.

- [ ] **Step 3: Run compile check**

Run: `mvn compile -pl fragments-quarkus -am -T 4`
Expected: PASS

- [ ] **Step 4: Commit**

```bash
git add fragments-quarkus/
git commit -m "refactor: Quarkus adapter catches FragmentError subtypes"
```

---

## Task 10: Update Micronaut adapter

**Files:**
- Modify: `fragments-micronaut/src/main/kotlin/io/github/rygel/fragments/micronaut/GlobalExceptionHandler.kt`
- Modify: `fragments-micronaut/src/main/kotlin/io/github/rygel/fragments/micronaut/FragmentsMicronautController.kt` (if it throws `NoSuchElementException`)

- [ ] **Step 1: Update GlobalExceptionHandler**

```kotlin
@Singleton
class GlobalExceptionHandler : ExceptionHandler<Exception, HttpResponse<ErrorResponse>> {
    private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    override fun handle(
        request: HttpRequest<*>,
        exception: Exception,
    ): HttpResponse<ErrorResponse> =
        when (exception) {
            is FragmentError.ValidationFailed -> {
                logger.warn("Bad request: {}", exception.message)
                HttpResponse
                    .status<ErrorResponse>(HttpStatus.BAD_REQUEST)
                    .body(ErrorResponse(400, "Bad Request", exception.message ?: "Invalid request"))
            }
            is FragmentError.NotFound -> {
                logger.warn("Not found: {}", exception.message)
                HttpResponse
                    .status<ErrorResponse>(HttpStatus.NOT_FOUND)
                    .body(ErrorResponse(404, "Not Found", exception.message ?: "Resource not found"))
            }
            is FragmentError -> {
                logger.error("Fragment error: {}", exception.message, exception)
                HttpResponse
                    .status<ErrorResponse>(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ErrorResponse(500, "Internal Server Error", "An unexpected error occurred"))
            }
            else -> {
                logger.error("Unhandled exception", exception)
                HttpResponse
                    .status<ErrorResponse>(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(ErrorResponse(500, "Internal Server Error", "An unexpected error occurred"))
            }
        }
}
```

Add import: `import io.github.rygel.fragments.FragmentError`

- [ ] **Step 2: Check FragmentsMicronautController for NoSuchElementException throws**

Search for `NoSuchElementException` in the Micronaut controller. If found, replace with `FragmentError.NotFound`.

- [ ] **Step 3: Run compile check**

Run: `mvn compile -pl fragments-micronaut -am -T 4`
Expected: PASS

- [ ] **Step 4: Commit**

```bash
git add fragments-micronaut/
git commit -m "refactor: Micronaut adapter catches FragmentError subtypes"
```

---

## Task 11: Update Javalin adapter

**Files:**
- Modify: `fragments-javalin/src/main/kotlin/io/github/rygel/fragments/javalin/FragmentsJavalinAdapter.kt`

- [ ] **Step 1: Update exception handlers**

The Javalin adapter at lines 57-63 currently handles `IllegalArgumentException` and `NoSuchElementException`. Replace:

```kotlin
exception(FragmentError.ValidationFailed::class.java) { e, ctx ->
    ctx.status(400).json(ErrorResponse.badRequest(e.message ?: "Invalid request"))
}

exception(FragmentError.NotFound::class.java) { e, ctx ->
    ctx.status(404).json(ErrorResponse.notFound(e.message ?: "Resource not found"))
}

exception(FragmentError::class.java) { e, ctx ->
    logger.error("Fragment error: {}", e.message, e)
    ctx.status(500).json(ErrorResponse.internalError())
}
```

Add import: `import io.github.rygel.fragments.FragmentError`

Check the file for any `NoSuchElementException` throws and replace with `FragmentError.NotFound`.

- [ ] **Step 2: Run compile check**

Run: `mvn compile -pl fragments-javalin -am -T 4`
Expected: PASS

- [ ] **Step 3: Commit**

```bash
git add fragments-javalin/
git commit -m "refactor: Javalin adapter catches FragmentError subtypes"
```

---

## Task 12: Update FragmentRepository interface KDoc

**Files:**
- Modify: `fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentRepository.kt`

- [ ] **Step 1: Update KDoc on `updateFragmentStatus`**

The existing doc says:
> On success the updated [Fragment] is returned; on failure (fragment not found, invalid transition, I/O error) a [Result.failure] is returned — never throws.

Update to:
> On success the updated [Fragment] is returned; on failure a [Result.failure] containing a [FragmentError] subtype is returned — never throws. Specific failures: [FragmentError.NotFound], [FragmentError.InvalidTransition], [FragmentError.IoError], [FragmentError.ReadOnly].

- [ ] **Step 2: Run compile check**

Run: `mvn compile -pl fragments-core -T 4`
Expected: PASS

- [ ] **Step 3: Commit**

```bash
git add fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentRepository.kt
git commit -m "docs: update FragmentRepository KDoc to reference FragmentError"
```

---

## Task 13: Full verify and clean up

**Files:**
- Verify all modules

- [ ] **Step 1: Run full verify**

Run: `mvn verify -pl fragments-core,fragments-test-data-factories,fragments-adapter-core,fragments-http4k,fragments-spring-boot,fragments-quarkus,fragments-micronaut,fragments-javalin -am -T 4`
Expected: BUILD SUCCESS

- [ ] **Step 2: Check for remaining references to old patterns**

Run: `grep -r "ValidationResult" --include="*.kt" .`
Expected: No results

Run: `grep -r "Result.failure(IllegalArgumentException" --include="*.kt" .`
Expected: No results in repository/engine code (may still exist in unrelated utilities)

Run: `grep -r "NoSuchElementException" --include="*.kt" .`
Expected: No results in adapter error handlers

- [ ] **Step 3: Final commit if any cleanup needed**

```bash
git add -A
git commit -m "chore: clean up remaining old error pattern references"
```
