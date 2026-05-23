# Low-Impact Refactoring Batch Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Three independent refactorings — eliminate Javalin manual JSON, add tests for `ScheduledPublicationJob`, migrate SEO JSON-LD generation from string concatenation to `org.json`.

**Architecture:** Each task is self-contained and can be implemented independently. Task 3 depends on the dependency addition in its first step but is otherwise standalone. After all three tasks, `TextEscapeUtils.escapeJson()` has zero callers and is removed.

**Tech Stack:** Kotlin 2.2.0, JUnit 5, MockK, kotlinx-coroutines-test, org.json

---

## File Structure

| Action | File | Responsibility |
|--------|------|---------------|
| Modify | `fragments-javalin/src/main/kotlin/.../FragmentsJavalinAdapter.kt` | Remove `writeJson`, use `ctx.json()` |
| Create | `fragments-core/src/test/kotlin/.../ScheduledPublicationJobTest.kt` | Tests for `DefaultScheduledPublicationJob` |
| Modify | `fragments-seo-core/pom.xml` | Add `org.json:json` dependency |
| Modify | `fragments-seo-core/src/main/kotlin/.../SeoMetadata.kt` | `generateJsonLd()` → `JSONObject` |
| Modify | `fragments-seo-core/src/main/kotlin/.../PersonSchemaGenerator.kt` | `generate()` → `JSONObject` |
| Modify | `fragments-seo-core/src/main/kotlin/.../FaqSchemaGenerator.kt` | `generate()` → `JSONObject` + `JSONArray` |
| Modify | `fragments-seo-core/src/main/kotlin/.../BreadcrumbGenerator.kt` | `generate()` → `JSONObject` + `JSONArray` |
| Modify | `fragments-seo-core/src/test/kotlin/.../SeoMetadataTest.kt` | Adjust JSON formatting assertions |
| Modify | `fragments-seo-core/src/test/kotlin/.../BreadcrumbGeneratorTest.kt` | Adjust JSON formatting assertions |
| Modify | `fragments-seo-core/src/test/kotlin/.../PersonSchemaGeneratorTest.kt` | Adjust JSON formatting assertions |
| Modify | `fragments-seo-core/src/test/kotlin/.../FaqSchemaGeneratorTest.kt` | Adjust JSON formatting assertions |
| Modify | `fragments-core/src/main/kotlin/.../TextEscapeUtils.kt` | Remove `escapeJson()` method |
| Modify | `fragments-core/src/test/kotlin/.../TextEscapeUtilsTest.kt` | Remove `escapeJson()` tests |

---

### Task 1: Javalin Manual JSON → `ctx.json()`

**Files:**
- Modify: `fragments-javalin/src/main/kotlin/io/github/rygel/fragments/javalin/FragmentsJavalinAdapter.kt`

- [ ] **Step 1: Remove `writeJson` and its call sites**

In `FragmentsJavalinAdapter.kt`, delete the `writeJson` extension function (lines 67-72):

```kotlin
// DELETE these 6 lines:
fun Context.writeJson(error: ErrorResponse) {
    contentType("application/json")
    val escapedError = TextEscapeUtils.escapeJson(error.error)
    val escapedMessage = TextEscapeUtils.escapeJson(error.message)
    result("{\"status\":${error.status},\"error\":\"$escapedError\",\"message\":\"$escapedMessage\"}")
}
```

Replace the two call sites. Line 94:

```kotlin
// BEFORE:
ctx.status(404).writeJson(ErrorResponse.notFound("Page not found: $slug"))
// AFTER:
ctx.status(404).json(ErrorResponse.notFound("Page not found: $slug"))
```

Line 126:

```kotlin
// BEFORE:
ctx.status(404).writeJson(ErrorResponse.notFound("Post not found"))
// AFTER:
ctx.status(404).json(ErrorResponse.notFound("Post not found"))
```

Remove the now-unused import:

```kotlin
// DELETE:
import io.github.rygel.fragments.TextEscapeUtils
```

- [ ] **Step 2: Verify compilation and tests**

Run: `mvn test -pl fragments-javalin -am -T 4`
Expected: BUILD SUCCESS

- [ ] **Step 3: Commit**

```bash
git add fragments-javalin/src/main/kotlin/io/github/rygel/fragments/javalin/FragmentsJavalinAdapter.kt
git commit -m "refactor: replace Javalin manual JSON with ctx.json()"
```

---

### Task 2: Tests for `DefaultScheduledPublicationJob`

**Files:**
- Create: `fragments-core/src/test/kotlin/io/github/rygel/fragments/ScheduledPublicationJobTest.kt`

- [ ] **Step 1: Write the test file**

```kotlin
package io.github.rygel.fragments

import io.github.rygel.fragments.test.InMemoryFragmentRepository
import io.mockk.coVerify
import io.mockk.spyk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class ScheduledPublicationJobTest {

    private val now = LocalDateTime.now(ZoneOffset.UTC)

    private fun scheduledFragment(
        slug: String,
        publishDate: LocalDateTime,
    ) = Fragment(
        title = "Test $slug",
        slug = slug,
        date = now,
        status = FragmentStatus.SCHEDULED,
        publishDate = publishDate,
        expiryDate = null,
        preview = "preview",
        htmlContent = "<p>content</p>",
        frontMatter = emptyMap(),
        visible = true,
        template = "default",
        categories = emptyList(),
        tags = emptyList(),
        order = 1,
        language = "en",
        languages = emptyMap(),
        author = "Author",
        authorIds = emptyList(),
        seriesSlug = null,
        seriesPart = null,
        seriesTitle = null,
        statusChangeHistory = emptyList(),
    )

    @Test
    fun testEmptyScheduledListReturnsEmptyResult() = runTest {
        val repository = InMemoryFragmentRepository()
        val job = DefaultScheduledPublicationJob(repository)

        val result = job.execute(now)

        assertEquals(0, result.published)
        assertEquals(0, result.failed)
        assertEquals(0, result.skipped)
        assertEquals(0, result.total)
        assertTrue(result.success)
    }

    @Test
    fun testSuccessfulPublications() = runTest {
        val repository = InMemoryFragmentRepository()
        repository.addFragment(scheduledFragment("post-1", now.minusHours(1)))
        repository.addFragment(scheduledFragment("post-2", now.minusMinutes(30)))
        repository.addFragment(scheduledFragment("post-3", now))
        val job = DefaultScheduledPublicationJob(repository)

        val result = job.execute(now)

        assertEquals(3, result.published)
        assertEquals(0, result.failed)
        assertTrue(result.success)
        assertEquals(3, result.total)
    }

    @Test
    fun testOnlyDueFragmentsArePublished() = runTest {
        val repository = InMemoryFragmentRepository()
        repository.addFragment(scheduledFragment("due-now", now))
        repository.addFragment(scheduledFragment("due-past", now.minusHours(1)))
        repository.addFragment(scheduledFragment("not-yet-due", now.plusHours(1)))
        val job = DefaultScheduledPublicationJob(repository)

        val result = job.execute(now)

        assertEquals(2, result.published)
        assertEquals(2, result.total)
    }

    @Test
    fun testListenerOnBeforePublicationsCalled() = runTest {
        val repository = InMemoryFragmentRepository()
        val fragment = scheduledFragment("post-1", now.minusHours(1))
        repository.addFragment(fragment)
        val listener = spyk(object : ScheduledPublicationListener {
            override suspend fun onBeforePublications(fragments: List<Fragment>) {}
            override suspend fun onAfterPublications(result: ScheduledPublicationResult) {}
            override suspend fun onPublicationError(fragment: Fragment, error: Throwable) {}
        })
        val job = DefaultScheduledPublicationJob(repository, listOf(listener))

        job.execute(now)

        coVerify { listener.onBeforePublications(any()) }
    }

    @Test
    fun testListenerOnAfterPublicationsCalled() = runTest {
        val repository = InMemoryFragmentRepository()
        repository.addFragment(scheduledFragment("post-1", now.minusHours(1)))
        val listener = spyk(object : ScheduledPublicationListener {
            override suspend fun onBeforePublications(fragments: List<Fragment>) {}
            override suspend fun onAfterPublications(result: ScheduledPublicationResult) {}
            override suspend fun onPublicationError(fragment: Fragment, error: Throwable) {}
        })
        val job = DefaultScheduledPublicationJob(repository, listOf(listener))

        job.execute(now)

        coVerify { listener.onAfterPublications(any()) }
    }

    @Test
    fun testExecutionTimeMeasured() = runTest {
        val repository = InMemoryFragmentRepository()
        repository.addFragment(scheduledFragment("post-1", now.minusHours(1)))
        val job = DefaultScheduledPublicationJob(repository)

        val result = job.execute(now)

        assertTrue(result.executionTime >= 0)
    }

    @Test
    fun testScheduledPublicationResultTotalProperty() {
        val result = ScheduledPublicationResult(
            published = 3,
            failed = 1,
            skipped = 2,
        )
        assertEquals(6, result.total)
    }

    @Test
    fun testScheduledPublicationResultSuccessProperty() {
        val success = ScheduledPublicationResult(published = 3, failed = 0)
        val partial = ScheduledPublicationResult(published = 2, failed = 1)
        assertTrue(success.success)
        assertFalse(partial.success)
    }

    @Test
    fun testMultipleListenersAllCalled() = runTest {
        val repository = InMemoryFragmentRepository()
        repository.addFragment(scheduledFragment("post-1", now.minusHours(1)))
        val listener1 = spyk(object : ScheduledPublicationListener {
            override suspend fun onBeforePublications(fragments: List<Fragment>) {}
            override suspend fun onAfterPublications(result: ScheduledPublicationResult) {}
            override suspend fun onPublicationError(fragment: Fragment, error: Throwable) {}
        })
        val listener2 = spyk(object : ScheduledPublicationListener {
            override suspend fun onBeforePublications(fragments: List<Fragment>) {}
            override suspend fun onAfterPublications(result: ScheduledPublicationResult) {}
            override suspend fun onPublicationError(fragment: Fragment, error: Throwable) {}
        })
        val job = DefaultScheduledPublicationJob(repository, listOf(listener1, listener2))

        job.execute(now)

        coVerify { listener1.onBeforePublications(any()) }
        coVerify { listener2.onBeforePublications(any()) }
        coVerify { listener1.onAfterPublications(any()) }
        coVerify { listener2.onAfterPublications(any()) }
    }
}
```

- [ ] **Step 2: Run tests to verify they pass**

Run: `mvn test -pl fragments-core -T 4`
Expected: All `ScheduledPublicationJobTest` tests PASS, plus existing tests still pass.

- [ ] **Step 3: Commit**

```bash
git add fragments-core/src/test/kotlin/io/github/rygel/fragments/ScheduledPublicationJobTest.kt
git commit -m "test: add tests for DefaultScheduledPublicationJob"
```

---

### Task 3: SEO Module JSON → `org.json`

**Files:**
- Modify: `fragments-seo-core/pom.xml`
- Modify: `fragments-seo-core/src/main/kotlin/io/github/rygel/fragments/BreadcrumbGenerator.kt`
- Modify: `fragments-seo-core/src/main/kotlin/io/github/rygel/fragments/FaqSchemaGenerator.kt`
- Modify: `fragments-seo-core/src/main/kotlin/io/github/rygel/fragments/PersonSchemaGenerator.kt`
- Modify: `fragments-seo-core/src/main/kotlin/io/github/rygel/fragments/SeoMetadata.kt`
- Modify: `fragments-seo-core/src/test/kotlin/io/github/rygel/fragments/test/BreadcrumbGeneratorTest.kt`
- Modify: `fragments-seo-core/src/test/kotlin/io/github/rygel/fragments/test/FaqSchemaGeneratorTest.kt`
- Modify: `fragments-seo-core/src/test/kotlin/io/github/rygel/fragments/test/PersonSchemaGeneratorTest.kt`
- Modify: `fragments-seo-core/src/test/kotlin/io/github/rygel/fragments/test/SeoMetadataTest.kt`

- [ ] **Step 1: Add `org.json:json` dependency to `fragments-seo-core/pom.xml`**

Add after the `fragments-core` dependency (line 25):

```xml
<dependency>
    <groupId>org.json</groupId>
    <artifactId>json</artifactId>
</dependency>
```

- [ ] **Step 2: Rewrite `BreadcrumbGenerator.generate()` using `JSONObject`**

Replace the entire `generate()` method body in `BreadcrumbGenerator.kt`:

```kotlin
package io.github.rygel.fragments

import org.json.JSONArray
import org.json.JSONObject

data class Breadcrumb(
    val name: String,
    val url: String,
)

object BreadcrumbGenerator {
    fun generate(
        siteUrl: String,
        crumbs: List<Breadcrumb>,
    ): String {
        val items = JSONArray()
        crumbs.forEachIndexed { index, crumb ->
            items.put(
                JSONObject()
                    .put("@type", "ListItem")
                    .put("position", index + 1)
                    .put("name", crumb.name)
                    .put("item", crumb.url),
            )
        }

        return JSONObject()
            .put("@context", "https://schema.org")
            .put("@type", "BreadcrumbList")
            .put("itemListElement", items)
            .toString()
    }
}
```

Note: `toString()` without indent produces compact JSON (no spaces). Tests that check for exact spacing like `"\"@context\":\"https://schema.org\""` will need adjustment — see Step 9.

- [ ] **Step 3: Rewrite `FaqSchemaGenerator.generate()` using `JSONObject`**

Replace the entire file content of `FaqSchemaGenerator.kt`:

```kotlin
package io.github.rygel.fragments

import org.json.JSONArray
import org.json.JSONObject

data class FaqItem(
    val question: String,
    val answer: String,
)

object FaqSchemaGenerator {
    fun generate(faqItems: List<FaqItem>): String {
        if (faqItems.isEmpty()) return ""

        val mainEntity = JSONArray()
        faqItems.forEach { entry ->
            mainEntity.put(
                JSONObject()
                    .put("@type", "Question")
                    .put("name", entry.question)
                    .put(
                        "acceptedAnswer",
                        JSONObject()
                            .put("@type", "Answer")
                            .put("text", entry.answer),
                    ),
            )
        }

        return JSONObject()
            .put("@context", "https://schema.org")
            .put("@type", "FAQPage")
            .put("mainEntity", mainEntity)
            .toString(2)
    }
}
```

- [ ] **Step 4: Rewrite `PersonSchemaGenerator.generate()` using `JSONObject`**

Replace the `generate()` method in `PersonSchemaGenerator.kt`:

```kotlin
package io.github.rygel.fragments

import org.json.JSONObject

object PersonSchemaGenerator {
    fun generate(
        name: String,
        siteUrl: String,
        authorSlug: String? = null,
        bio: String? = null,
        image: String? = null,
        url: String? = null,
        socialLinks: List<String> = emptyList(),
    ): String {
        val personUrl = url ?: authorSlug?.let { "$siteUrl/blog/author/$it" }
        val personId = authorSlug?.let { "$siteUrl/blog/author/$it#person" }

        val json = JSONObject()
        json.put("@context", "https://schema.org")
        json.put("@type", "Person")
        personId?.let { json.put("@id", it) }
        json.put("name", name)
        bio?.let { json.put("description", it) }
        image?.let {
            val resolvedImage = if (it.startsWith("http://") || it.startsWith("https://")) it else "$siteUrl$it"
            json.put("image", resolvedImage)
        }
        personUrl?.let { json.put("url", it) }
        if (socialLinks.isNotEmpty()) {
            json.put("sameAs", org.json.JSONArray(socialLinks))
        }

        return json.toString(4)
    }
}
```

- [ ] **Step 5: Rewrite `SeoMetadata.generateJsonLd()` using `JSONObject`**

In `SeoMetadata.kt`, replace the `generateJsonLd()` method (lines 85-132). Add `import org.json.JSONArray` and `import org.json.JSONObject` to the imports.

```kotlin
fun generateJsonLd(): String {
    val json = JSONObject()
    json.put("@context", "https://schema.org")
    json.put("@type", if (ogType == "article") "BlogPosting" else "WebPage")
    json.put("headline", title)
    json.put("description", description)
    json.put("url", canonicalUrl)

    author?.let {
        val authorObj = JSONObject()
        authorObj.put("@type", "Person")
        authorObj.put("name", it)
        authorUrl?.let { url -> authorObj.put("url", url) }
        if (authorSocialLinks.isNotEmpty()) {
            authorObj.put("sameAs", JSONArray(authorSocialLinks))
        }
        json.put("author", authorObj)
    }

    publishedDate?.let { json.put("datePublished", it) }
    modifiedDate?.let { json.put("dateModified", it) }
    ogImage?.let { json.put("image", it) }

    if (keywords.isNotEmpty()) {
        json.put("keywords", keywords.joinToString(", "))
    }

    return json.toString(4)
}
```

Remove the `TextEscapeUtils` imports that are no longer needed (the `escapeJson` calls). Keep `TextEscapeUtils.escapeHtml` imports — those are still used by the meta tag methods.

- [ ] **Step 6: Compile and run SEO tests**

Run: `mvn test -pl fragments-seo-core -am -T 4`
Expected: Some tests may fail due to JSON formatting differences. Fix in Step 7.

- [ ] **Step 7: Fix SEO test assertions for new JSON formatting**

`org.json` produces standard JSON. The key differences from hand-rolled output:

1. `JSONObject.toString()` (no indent) → compact JSON with standard spacing: `{"key":"value","key2":"value2"}`
2. `JSONObject.toString(n)` → pretty-printed with `n` spaces indent

Update test assertions to match the new formatting. The tests use `contains()` which is flexible, but some exact string matches will break:

**`BreadcrumbGeneratorTest.kt`:** The compact format produces `{"@context":"https://schema.org",...}` (comma-space between pairs, no spaces around colons in keys). Update assertions:

```kotlin
assertTrue(jsonLd.contains("\"@context\":\"https://schema.org\""))
assertTrue(jsonLd.contains("\"@type\":\"BreadcrumbList\""))
assertTrue(jsonLd.contains("\"position\":1"))
assertTrue(jsonLd.contains("\"name\":\"Home\""))
assertTrue(jsonLd.contains("\"item\":\"https://example.com/\""))
```

These should still work since `contains()` doesn't care about surrounding whitespace.

**`BreadcrumbGeneratorTest.testJsonEscapingOfSpecialCharactersInTitles`:** `org.json` handles escaping natively. The test currently checks for `\"` in the output. `JSONObject.toString()` produces `\"` for quotes in values, so this test should pass unchanged. Verify and adjust if needed.

**`FaqSchemaGeneratorTest.kt`:** Uses `toString(2)` which produces indented JSON. Update assertions — the structure is the same but spacing differs. Replace `contains` checks that depend on exact double-quote spacing with more tolerant checks:

```kotlin
assertTrue(jsonLd.contains("\"@context\": \"https://schema.org\""))
assertTrue(jsonLd.contains("\"@type\": \"FAQPage\""))
assertTrue(jsonLd.contains("\"mainEntity\": ["))
```

`toString(2)` adds a space after the colon, so `contains` patterns need the space.

**`PersonSchemaGeneratorTest.kt`:** Uses `toString(4)`. Same pattern — `contains` assertions need a space after the colon: `"@context": "https://schema.org"` instead of `"@context":"https://schema.org"`.

**`SeoMetadataTest.kt`:** `generateJsonLd()` uses `toString(4)`. Update `testGenerateJsonLd()` assertions to include the space after colon:

```kotlin
assertTrue(jsonLd.contains("\"@context\": \"https://schema.org\""))
assertTrue(jsonLd.contains("\"@type\": \"BlogPosting\""))
assertTrue(jsonLd.contains("\"headline\": \"Test JSON-LD\""))
// etc.
```

For `testJsonEscaping()` — `org.json` handles escaping correctly. Quotes become `\"` in the output, backslashes become `\\`. The assertions should work. Verify and adjust if needed.

Run `mvn test -pl fragments-seo-core -am -T 4` after each test file fix to confirm.

- [ ] **Step 8: Run full SEO test suite**

Run: `mvn test -pl fragments-seo-core -am -T 4`
Expected: All tests PASS.

- [ ] **Step 9: Commit**

```bash
git add fragments-seo-core/
git commit -m "refactor: migrate SEO JSON-LD generation from string concatenation to org.json"
```

---

### Task 4: Remove dead `TextEscapeUtils.escapeJson()`

**Files:**
- Modify: `fragments-core/src/main/kotlin/io/github/rygel/fragments/TextEscapeUtils.kt`
- Modify: `fragments-core/src/test/kotlin/io/github/rygel/fragments/test/TextEscapeUtilsTest.kt`

This task must be done **after** Tasks 1 and 3 are complete, since those remove all callers of `escapeJson()`.

- [ ] **Step 1: Remove `escapeJson()` method**

In `TextEscapeUtils.kt`, delete the `escapeJson` method (lines 4-11):

```kotlin
// DELETE:
fun escapeJson(text: String): String =
    text
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\b", "\\b")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")
```

- [ ] **Step 2: Remove `escapeJson()` tests**

In `TextEscapeUtilsTest.kt`, delete these test methods:
- `testEscapeJsonBackslash`
- `testEscapeJsonDoubleQuote`
- `testEscapeJsonBackspace`
- `testEscapeJsonNewline`
- `testEscapeJsonCarriageReturn`
- `testEscapeJsonTab`
- `testEscapeJsonPlainString`
- `testEscapeJsonCombined`
- `testEscapeJsonEmptyString`

- [ ] **Step 3: Verify compilation and tests**

Run: `mvn test -pl fragments-core -T 4`
Expected: BUILD SUCCESS, all remaining `TextEscapeUtils` tests pass (`escapeHtml` and `titleCase`).

- [ ] **Step 4: Commit**

```bash
git add fragments-core/src/main/kotlin/io/github/rygel/fragments/TextEscapeUtils.kt fragments-core/src/test/kotlin/io/github/rygel/fragments/test/TextEscapeUtilsTest.kt
git commit -m "refactor: remove dead TextEscapeUtils.escapeJson()"
```

---

### Task 5: Full verification and PR

- [ ] **Step 1: Run full build with integration tests**

Run: `mvn verify -Pintegration -T 4`
Expected: BUILD SUCCESS

- [ ] **Step 2: Create feature branch and PR**

```bash
git checkout -b refactor/low-impact-batch
git push origin refactor/low-impact-batch
```

Open a PR targeting `develop` with summary of all changes.

## Self-Review

1. **Spec coverage:** Task 1 = spec #1 (Javalin), Task 2 = spec #2 (ScheduledPublicationJob tests), Tasks 3-4 = spec #3 (SEO JSON → org.json + dead code removal). All spec items covered.

2. **Placeholder scan:** No TBD/TODO/placeholders. All steps contain actual code.

3. **Type consistency:** `JSONObject.put()` accepts String/Int/List parameters consistently. `JSONArray(socialLinks)` accepts `Collection<String>`. All method signatures match existing callers.
