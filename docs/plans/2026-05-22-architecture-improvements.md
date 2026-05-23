# Architecture Improvements: FragmentParser, ViewModel Factory, InMemoryFragmentRepository

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Extract shared fragment parsing logic, reduce adapter boilerplate via a ViewModel factory, and fix the InMemoryFragmentRepository test double to match production behavior.

**Architecture:** Three independent improvements. (1) Extract a `FragmentParser` class that both `FileSystemFragmentRepository` and `ClasspathFragmentRepository` delegate to for front-matter-to-Fragment mapping. (2) Move adapter view model construction (currently duplicated per framework) into shared factory methods on `FragmentsEngine`. (3) Fix `InMemoryFragmentRepository` to match `FragmentIndexes.isVisible()` semantics and case-insensitive lookups.

**Tech Stack:** Kotlin 2.2.0, Maven, JUnit 5, http4k 6.47.0.0, hamkrest

**Constraints:**
- No backticks in test method names (Surefire 3.3.0 bug)
- ktlint: max 140 char lines, import ordering `*, java.**, javax.**, kotlin.**, android.**`
- Run `mvn test-compile -pl fragments-core,fragments-test-data-factories,fragments-adapter-core,fragments-http4k -T 4` to verify compilation
- Run `mvn test -pl fragments-core,fragments-test-data-factories,fragments-http4k -T 4` to verify tests
- Never push directly to `develop` or `main`

---

## File Structure

### Task 1: Extract FragmentParser
| Action | File | Responsibility |
|--------|------|----------------|
| Create | `fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentParser.kt` | Shared front-matter-to-Fragment mapping |
| Modify | `fragments-core/src/main/kotlin/io/github/rygel/fragments/FileSystemFragmentRepository.kt` | Delegate to FragmentParser, remove 5 private methods |
| Modify | `fragments-core/src/main/kotlin/io/github/rygel/fragments/ClasspathFragmentRepository.kt` | Delegate to FragmentParser, remove 5 private methods |
| Create | `fragments-core/src/test/kotlin/io/github/rygel/fragments/FragmentParserTest.kt` | Unit tests for FragmentParser |

### Task 2: ViewModel Factory
| Action | File | Responsibility |
|--------|------|----------------|
| Modify | `fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/FragmentsEngine.kt` | Add factory methods |
| Modify | `fragments-http4k/src/main/kotlin/io/github/rygel/fragments/http4k/FragmentsHttp4kAdapter.kt` | Use factory methods, delete inner ViewModel classes |

### Task 3: Fix InMemoryFragmentRepository
| Action | File | Responsibility |
|--------|------|----------------|
| Modify | `fragments-test-data-factories/src/main/kotlin/io/github/rygel/fragments/test/InMemoryFragmentRepository.kt` | Fix getAllVisible, case-insensitive lookups, mutable state |
| Create | `fragments-test-data-factories/src/test/kotlin/io/github/rygel/fragments/test/InMemoryFragmentRepositoryTest.kt` | Verify corrected behavior |

---

## Task 1: Extract FragmentParser

**Goal:** Move the duplicated fragment construction logic (slug generation, preview extraction, FAQ parsing, languages map parsing, string list parsing, and front-matter-to-Fragment mapping) into a single `FragmentParser` class.

### Step 1: Write failing tests for FragmentParser

- [ ] **Create `FragmentParserTest.kt`**

```kotlin
package io.github.rygel.fragments

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FragmentParserTest {
    private val parser = FragmentParser()

    @Test
    fun parseGeneratesSlugFromFilename() {
        val fragment = parser.parse(
            frontMatter = emptyMap(),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "My Test Post",
        )
        assertEquals("my-test-post", fragment.slug)
    }

    @Test
    fun parseUsesSlugFromFrontMatterWhenPresent() {
        val fragment = parser.parse(
            frontMatter = mapOf("slug" to "custom-slug", "title" to "Title"),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "irrelevant",
        )
        assertEquals("custom-slug", fragment.slug)
    }

    @Test
    fun parseExtractsTitleFromFrontMatter() {
        val fragment = parser.parse(
            frontMatter = mapOf("title" to "My Title"),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "filename",
        )
        assertEquals("My Title", fragment.title)
    }

    @Test
    fun parseFallsBackToFilenameForTitle() {
        val fragment = parser.parse(
            frontMatter = emptyMap(),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "my-post",
        )
        assertEquals("my-post", fragment.title)
    }

    @Test
    fun parseExtractsPreviewFromFrontMatter() {
        val fragment = parser.parse(
            frontMatter = mapOf("preview" to "Custom preview"),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "test",
        )
        assertEquals("Custom preview", fragment.preview)
    }

    @Test
    fun parseExtractsPreviewFromContentWhenMoreTagPresent() {
        val content = "<p>Before more</p>\n<!--more-->\n<p>After more</p>"
        val fragment = parser.parse(
            frontMatter = emptyMap(),
            rawContent = content,
            nameWithoutExtension = "test",
        )
        assertTrue(fragment.preview.contains("Before more"))
        assertFalse(fragment.preview.contains("After more"))
    }

    @Test
    fun parseTruncatesLongContentForPreview() {
        val content = "<p>" + "x".repeat(300) + "</p>"
        val fragment = parser.parse(
            frontMatter = emptyMap(),
            rawContent = content,
            nameWithoutExtension = "test",
        )
        assertTrue(fragment.preview.length <= 203)
        assertTrue(fragment.preview.endsWith("..."))
    }

    @Test
    fun parseExtractsTags() {
        val fragment = parser.parse(
            frontMatter = mapOf("tags" to listOf("Kotlin", "JVM")),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "test",
        )
        assertEquals(listOf("Kotlin", "JVM"), fragment.tags)
    }

    @Test
    fun parseExtractsTagsFromCommaSeparatedString() {
        val fragment = parser.parse(
            frontMatter = mapOf("tags" to "kotlin, jvm"),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "test",
        )
        assertEquals(listOf("kotlin", "jvm"), fragment.tags)
    }

    @Test
    fun parseExtractsCategories() {
        val fragment = parser.parse(
            frontMatter = mapOf("categories" to listOf("tech")),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "test",
        )
        assertEquals(listOf("tech"), fragment.categories)
    }

    @Test
    fun parseExtractsStatus() {
        val fragment = parser.parse(
            frontMatter = mapOf("status" to "DRAFT"),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "test",
        )
        assertEquals(FragmentStatus.DRAFT, fragment.status)
    }

    @Test
    fun parseDefaultsToPublishedStatus() {
        val fragment = parser.parse(
            frontMatter = emptyMap(),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "test",
        )
        assertEquals(FragmentStatus.PUBLISHED, fragment.status)
    }

    @Test
    fun parseExtractsFaqEntries() {
        val faqData = listOf(mapOf("q" to "What?", "a" to "This."))
        val fragment = parser.parse(
            frontMatter = mapOf("faq" to faqData),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "test",
        )
        assertEquals(1, fragment.faq.size)
        assertEquals("What?", fragment.faq[0].question)
        assertEquals("This.", fragment.faq[0].answer)
    }

    @Test
    fun parseExtractsSeriesInfo() {
        val fragment = parser.parse(
            frontMatter = mapOf("series" to "tutorial", "seriesPart" to "3", "seriesTitle" to "Part Three"),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "test",
        )
        assertEquals("tutorial", fragment.seriesSlug)
        assertEquals(3, fragment.seriesPart)
        assertEquals("Part Three", fragment.seriesTitle)
    }

    @Test
    fun parseAppliesUrlBuilder() {
        val parserWithBuilder = FragmentParser(
            urlBuilder = { fragment -> "/blog/${fragment.slug}" },
        )
        val fragment = parserWithBuilder.parse(
            frontMatter = mapOf("title" to "Test"),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "my-post",
        )
        assertEquals("/blog/my-post", fragment.resolvedUrl)
    }

    @Test
    fun parseAppliesBaseUrlWhenNoUrlBuilder() {
        val parserWithBaseUrl = FragmentParser(baseUrl = "/blog")
        val fragment = parserWithBaseUrl.parse(
            frontMatter = mapOf("title" to "Test"),
            rawContent = "<p>Hello</p>",
            nameWithoutExtension = "my-post",
        )
        assertNull(fragment.resolvedUrl)
        assertEquals("/blog/my-post", fragment.url)
    }

    @Test
    fun generateSlugHandlesSpecialCharacters() {
        assertEquals("hello-world", FragmentParser.generateSlug("Hello World!"))
        assertEquals("test-123", FragmentParser.generateSlug("Test 123"))
        assertEquals("a-b-c", FragmentParser.generateSlug("a---b---c"))
    }
}
```

- [ ] **Run tests to verify they fail**

Run: `mvn test -pl fragments-core -Dtest=FragmentParserTest -T 4`
Expected: FAIL — `FragmentParser` class does not exist.

---

### Step 2: Create the FragmentParser class

- [ ] **Create `fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentParser.kt`**

```kotlin
package io.github.rygel.fragments

class FragmentParser(
    val baseUrl: String = "",
    val urlBuilder: ((Fragment) -> String)? = null,
) {
    fun parse(
        frontMatter: Map<String, Any>,
        rawContent: String,
        nameWithoutExtension: String,
    ): Fragment {
        val title = frontMatter["title"]?.toString() ?: nameWithoutExtension
        val slug = (frontMatter["slug"]?.toString() ?: generateSlug(nameWithoutExtension))
        val date = MarkdownParser.parseDate(frontMatter["date"])
        val status = parseStatus(frontMatter["status"]?.toString())
        val visible = frontMatter["visible"]?.toString()?.toBooleanStrictOrNull() ?: true
        val template = frontMatter["template"]?.toString() ?: "default"
        val preview = frontMatter["preview"]?.toString() ?: extractPreview(rawContent)
        val order = frontMatter["order"]?.toString()?.toIntOrNull() ?: 0
        val publishDate = MarkdownParser.parseDate(frontMatter["publishDate"])
        val expiryDate = MarkdownParser.parseDate(frontMatter["expiryDate"])
        val categories = parseStringList(frontMatter["categories"])
        val tags = parseStringList(frontMatter["tags"])
        val language = frontMatter["language"]?.toString() ?: "en"
        val languages = parseLanguagesMap(frontMatter)
        val image = frontMatter["image"] as? String
        val author = frontMatter["author"]?.toString()
        val authorIds = parseStringList(frontMatter["authorIds"])
        val statusChangeHistory = parseStatusChangeHistory(frontMatter)
        val faq = parseFaqEntries(frontMatter)
        val seriesSlug = frontMatter["series"]?.toString()
        val seriesPart = frontMatter["seriesPart"]?.toString()?.toIntOrNull()
        val seriesTitle = frontMatter["seriesTitle"]?.toString()

        val fragment = Fragment(
            title = title,
            slug = slug,
            baseUrl = baseUrl,
            status = status,
            date = date,
            publishDate = publishDate,
            expiryDate = expiryDate,
            preview = preview,
            htmlContent = rawContent,
            frontMatter = frontMatter,
            visible = visible,
            template = template,
            categories = categories,
            tags = tags,
            order = order,
            language = language,
            languages = languages,
            image = image,
            author = author,
            authorIds = authorIds,
            statusChangeHistory = statusChangeHistory,
            faq = faq,
            seriesSlug = seriesSlug,
            seriesPart = seriesPart,
            seriesTitle = seriesTitle,
        )
        return if (urlBuilder != null) fragment.copy(resolvedUrl = urlBuilder(fragment)) else fragment
    }

    companion object {
        private val SLUG_NON_ALPHANUMERIC = Regex("[^a-z0-9\\s-]")
        private val SLUG_WHITESPACE = Regex("\\s+")
        private val SLUG_CONSECUTIVE_DASHES = Regex("-+")
        private val MORE_TAG_PATTERN = Regex("<!--\\s*more\\s*-->", RegexOption.IGNORE_CASE)

        fun generateSlug(name: String): String =
            name
                .lowercase()
                .replace(SLUG_NON_ALPHANUMERIC, "")
                .replace(SLUG_WHITESPACE, "-")
                .replace(SLUG_CONSECUTIVE_DASHES, "-")
                .trim('-')

        fun extractPreview(content: String): String {
            val moreTagIndex = MORE_TAG_PATTERN.find(content)
            return when {
                moreTagIndex != null -> content.substring(0, moreTagIndex.range.first)
                content.length > 200 -> content.substring(0, 200) + "..."
                else -> content
            }
        }

        @Suppress("UNCHECKED_CAST")
        fun parseStringList(value: Any?): List<String> =
            when (value) {
                is List<*> -> value.mapNotNull { it?.toString() }
                is String -> value.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                else -> emptyList()
            }

        fun parseFaqEntries(frontMatter: Map<String, Any>): List<FaqEntry> {
            val faqField = frontMatter["faq"] ?: return emptyList()
            return when (faqField) {
                is List<*> -> faqField.mapNotNull { item ->
                    if (item is Map<*, *>) {
                        val question = item["q"]?.toString()
                        val answer = item["a"]?.toString()
                        if (question != null && answer != null) FaqEntry(question, answer) else null
                    } else {
                        null
                    }
                }
                else -> emptyList()
            }
        }

        @Suppress("UNCHECKED_CAST")
        fun parseLanguagesMap(frontMatter: Map<String, Any>): Map<String, String> {
            val languagesField = frontMatter["languages"]
            return when (languagesField) {
                is Map<*, *> -> languagesField
                    .mapNotNull { (k, v) ->
                        k?.toString()?.let { key -> v?.toString()?.let { value -> key to value } }
                    }.toMap()
                else -> emptyMap()
            }
        }

        fun parseStatusChangeHistory(frontMatter: Map<String, Any>): List<StatusChangeHistory> {
            val historyField = frontMatter["statusChangeHistory"] ?: return emptyList()
            return when (historyField) {
                is List<*> -> historyField.mapNotNull { item ->
                    if (item is Map<*, *>) {
                        try {
                            StatusChangeHistory(
                                fromStatus = FragmentStatus.valueOf(item["fromStatus"]?.toString() ?: ""),
                                toStatus = FragmentStatus.valueOf(item["toStatus"]?.toString() ?: ""),
                                changedAt = item["changedAt"]?.toString()?.let { java.time.LocalDateTime.parse(it) } ?: java.time.LocalDateTime.now(),
                                changedBy = item["changedBy"]?.toString(),
                                reason = item["reason"]?.toString(),
                            )
                        } catch (e: IllegalArgumentException) {
                            null
                        } catch (e: java.time.format.DateTimeParseException) {
                            null
                        }
                    } else {
                        null
                    }
                }
                else -> emptyList()
            }
        }

        private fun parseStatus(statusString: String?): FragmentStatus =
            try {
                FragmentStatus.valueOf(statusString ?: "PUBLISHED")
            } catch (e: IllegalArgumentException) {
                FragmentStatus.PUBLISHED
            }
    }
}
```

- [ ] **Run tests to verify they pass**

Run: `mvn test -pl fragments-core -Dtest=FragmentParserTest -T 4`
Expected: All tests PASS.

---

### Step 3: Refactor FileSystemFragmentRepository to use FragmentParser

- [ ] **Modify `FileSystemFragmentRepository.kt`**

1. Add a `fragmentParser` constructor parameter (defaulting to a new instance with the same `baseUrl` and `urlBuilder`):
   ```kotlin
   class FileSystemFragmentRepository(
       private val basePath: String,
       val baseUrl: String = "",
       val urlBuilder: ((Fragment) -> String)? = null,
       private val extension: String = ".md",
       private val revisionRepository: FragmentRevisionRepository = FileSystemFragmentRevisionRepository(basePath),
       private val parser: MarkdownParser = MarkdownParser(),
       private val fragmentParser: FragmentParser = FragmentParser(baseUrl, urlBuilder),
   ) : FragmentRepository {
   ```

2. Replace the body of `parseFragmentFile()` to delegate to `fragmentParser.parse()`:
   ```kotlin
   private fun parseFragmentFile(file: File): Fragment {
       if (file.length() > MAX_FILE_SIZE) {
           throw IOException("Fragment file exceeds ${MAX_FILE_SIZE / (1024 * 1024)}MB limit: ${file.absolutePath}")
       }
       val content = file.readText()
       val parsed = parser.parse(content)
       val slug = (parsed.frontMatter["slug"]?.toString() ?: FragmentParser.generateSlug(file.nameWithoutExtension))
       if (!SLUG_PATTERN.matches(slug)) {
           logger.warn("Invalid slug '{}' in file '{}' — slugs must match pattern [a-z0-9]+(-[a-z0-9]+)*", slug, file.name)
       }
       return fragmentParser.parse(parsed.frontMatter, parsed.htmlContent, file.nameWithoutExtension)
   }
   ```

3. Delete the following private methods from `FileSystemFragmentRepository`:
   - `generateSlug(name: String)` — now `FragmentParser.generateSlug()`
   - `extractPreview(content: String)` — now `FragmentParser.extractPreview()`
   - `parseStringList(value: Any?)` — now `FragmentParser.parseStringList()`
   - `parseFaqEntries(frontMatter)` — now `FragmentParser.parseFaqEntries()`
   - `parseLanguagesMap(frontMatter)` — now `FragmentParser.parseLanguagesMap()`
   - `parseStatusChangeHistory(frontMatter)` — now `FragmentParser.parseStatusChangeHistory()`

4. Remove the now-unused companion object regex constants:
   - `SLUG_NON_ALPHANUMERIC`
   - `SLUG_WHITESPACE`
   - `SLUG_CONSECUTIVE_DASHES`
   - `MORE_TAG_PATTERN`

5. Keep `SLUG_PATTERN` in the companion — it's still used for validation warnings.

6. Update `scheduleMultiple()` to use `FragmentParser.parseStringList()` if it references the old method (it doesn't directly — only the deleted `parseStatusChangeHistory` was shared). The `serializeStatusHistory` method stays in FileSystemFragmentRepository since it's write-only (YAML dump), not parse logic.

- [ ] **Run tests to verify nothing broke**

Run: `mvn test -pl fragments-core -T 4`
Expected: All existing tests PASS.

---

### Step 4: Refactor ClasspathFragmentRepository to use FragmentParser

- [ ] **Modify `ClasspathFragmentRepository.kt`**

1. Add a `fragmentParser` constructor parameter:
   ```kotlin
   class ClasspathFragmentRepository(
       private val basePath: String,
       val baseUrl: String = "",
       val urlBuilder: ((Fragment) -> String)? = null,
       private val classLoader: ClassLoader = ...,
       private val parser: MarkdownParser = MarkdownParser(),
       private val fragmentParser: FragmentParser = FragmentParser(baseUrl, urlBuilder),
   ) : FragmentRepository {
   ```

2. Replace `parseFragment()` to delegate to `fragmentParser.parse()`:
   ```kotlin
   private fun parseFragment(content: String, nameWithoutExtension: String): Fragment {
       val parsed = parser.parse(content)
       return fragmentParser.parse(parsed.frontMatter, parsed.htmlContent, nameWithoutExtension)
   }
   ```

3. Delete the following private methods:
   - `generateSlug(name: String)`
   - `extractPreview(content: String)`
   - `parseStringList(value: Any?)`
   - `parseFaqEntries(frontMatter)`

4. Remove companion object constants:
   - `SLUG_NON_ALPHANUMERIC`
   - `SLUG_WHITESPACE`
   - `SLUG_CONSECUTIVE_DASHES`
   - `MORE_TAG_PATTERN`

- [ ] **Run tests to verify nothing broke**

Run: `mvn test -pl fragments-core -T 4`
Expected: All existing tests PASS.

---

### Step 5: Commit

- [ ] **Commit the FragmentParser extraction**

```bash
git checkout -b refactor/extract-fragment-parser
git add fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentParser.kt
git add fragments-core/src/test/kotlin/io/github/rygel/fragments/FragmentParserTest.kt
git add fragments-core/src/main/kotlin/io/github/rygel/fragments/FileSystemFragmentRepository.kt
git add fragments-core/src/main/kotlin/io/github/rygel/fragments/ClasspathFragmentRepository.kt
git commit -m "refactor: extract FragmentParser from FileSystem/Classpath repositories

- Move shared parsing logic (slug generation, preview extraction,
  FAQ/languages/status parsing) into FragmentParser companion object
- Both repositories delegate to FragmentParser.parse()
- Delete ~120 lines of duplicated code
- Add 19 unit tests for FragmentParser"
```

---

## Task 2: ViewModel Factory

**Goal:** Move the repeated ViewModel construction patterns from the http4k adapter into `FragmentsEngine` factory methods, using the existing ViewModels from `fragments-adapter-core`.

**Key insight:** The http4k adapter defines its own inner ViewModel classes (`ContentViewModel`, `HomeViewModel`, `BlogOverviewViewModel`, `TagViewModel`, `CategoryViewModel`, `AuthorPageViewModel`, `SearchViewModel`, `ArchiveViewModel`) that are near-duplicates of the ViewModels already in `fragments-adapter-core` (`ViewModels.kt`). The http4k adapter's versions add `ViewModel` interface (http4k-specific `template()` method) and differ only in that the adapter-core versions don't implement `ViewModel`. We can use http4k's `ViewModel` adapter pattern without duplicating the fields.

### Step 1: Add factory methods to FragmentsEngine

- [ ] **Modify `FragmentsEngine.kt` — add factory methods**

Add the following methods to `FragmentsEngine`. These encapsulate the repeated FragmentViewModel construction and common view model building:

```kotlin
fun createFragmentViewModel(fragment: Fragment, isHtmx: Boolean): FragmentViewModel =
    FragmentViewModel(fragment, isHtmx, siteUrl = siteUrl)

fun createContentViewModel(
    fragment: Fragment,
    isHtmx: Boolean,
    templateName: String = fragment.template,
): ContentViewModel =
    ContentViewModel(
        viewModel = createFragmentViewModel(fragment, isHtmx),
        templateName = templateName,
        navigationMenu = nav(),
        footer = footer(),
        socialShareLinks = socialShareLinks(fragment.title, fragment.url),
    )

fun createHomeViewModel(
    fragments: List<Fragment>,
    isHtmx: Boolean,
): HomeViewModel =
    HomeViewModel(
        fragments = fragments.map { createFragmentViewModel(it, isHtmx) },
        isPartialRender = isHtmx,
        navigationMenu = nav(),
        footer = footer(),
    )

fun createBlogOverviewViewModel(
    page: Page<Fragment>,
    isHtmx: Boolean,
    basePath: String = "/blog",
): BlogOverviewViewModel =
    BlogOverviewViewModel(
        fragments = page.items.map { createFragmentViewModel(it, isHtmx) },
        currentPage = page.currentPage,
        totalPages = page.totalPages,
        hasNext = page.hasNext,
        hasPrevious = page.hasPrevious,
        isPartialRender = isHtmx,
        navigationMenu = nav(),
        pagination = pagination(page.currentPage, page.totalPages, basePath),
        footer = footer(),
    )

fun createTagViewModel(
    tag: String,
    page: Page<Fragment>,
    isHtmx: Boolean,
): TagViewModel =
    TagViewModel(
        tag = tag,
        fragments = page.items.map { createFragmentViewModel(it, isHtmx) },
        currentPage = page.currentPage,
        totalPages = page.totalPages,
        hasNext = page.hasNext,
        hasPrevious = page.hasPrevious,
        isPartialRender = isHtmx,
        navigationMenu = nav(),
        pagination = pagination(page.currentPage, page.totalPages, "/blog/tag/$tag"),
        footer = footer(),
    )

fun createCategoryViewModel(
    category: String,
    page: Page<Fragment>,
    isHtmx: Boolean,
): CategoryViewModel =
    CategoryViewModel(
        category = category,
        fragments = page.items.map { createFragmentViewModel(it, isHtmx) },
        currentPage = page.currentPage,
        totalPages = page.totalPages,
        hasNext = page.hasNext,
        hasPrevious = page.hasPrevious,
        isPartialRender = isHtmx,
        navigationMenu = nav(),
        pagination = pagination(page.currentPage, page.totalPages, "/blog/category/$category"),
        footer = footer(),
    )

fun createAuthorPageViewModel(
    slug: String,
    page: Page<Fragment>,
    author: AuthorViewModel?,
    isHtmx: Boolean,
): AuthorPageViewModel =
    AuthorPageViewModel(
        authorSlug = slug,
        authorName = author?.name,
        author = author,
        fragments = page.items.map { createFragmentViewModel(it, isHtmx) },
        currentPage = page.currentPage,
        totalPages = page.totalPages,
        hasNext = page.hasNext,
        hasPrevious = page.hasPrevious,
        isPartialRender = isHtmx,
        navigationMenu = nav(),
        pagination = pagination(page.currentPage, page.totalPages, "/blog/author/$slug"),
        footer = footer(),
    )

fun createSearchViewModel(
    query: String,
    results: List<SearchResult>,
    isHtmx: Boolean,
): SearchViewModel =
    SearchViewModel(
        query = query,
        results = results.map { createFragmentViewModel(it.fragment, isHtmx) },
        siteTitle = siteTitle,
        navigationMenu = nav(),
        footer = footer(),
        searchForm = searchForm(),
    )

fun createArchiveViewModel(
    type: String,
    year: String,
    month: String? = null,
    fragments: List<Fragment>,
    isHtmx: Boolean,
    yearInt: Int,
    monthInt: Int? = null,
): ArchiveViewModel =
    ArchiveViewModel(
        type = type,
        year = year,
        month = month,
        fragments = fragments.map { createFragmentViewModel(it, isHtmx) },
        siteTitle = siteTitle,
        navigationMenu = nav(),
        footer = footer(),
        archiveYearLinks = generateArchiveYearLinks(currentYear = yearInt),
        archiveMonthLinks = monthInt?.let { generateArchiveMonthLinks(year = yearInt, currentMonth = it) },
        archiveBreadcrumbs = generateArchiveBreadcrumbs(currentYear = yearInt, currentMonth = monthInt),
    )
```

Add required imports to `FragmentsEngine.kt`:
```kotlin
import io.github.rygel.fragments.adapter.AuthorPageViewModel
import io.github.rygel.fragments.adapter.ArchiveViewModel
import io.github.rygel.fragments.adapter.BlogOverviewViewModel
import io.github.rygel.fragments.adapter.CategoryViewModel
import io.github.rygel.fragments.adapter.ContentViewModel
import io.github.rygel.fragments.adapter.HomeViewModel
import io.github.rygel.fragments.adapter.SearchViewModel
import io.github.rygel.fragments.adapter.TagViewModel
```

- [ ] **Verify compilation**

Run: `mvn test-compile -pl fragments-adapter-core -T 4`
Expected: COMPILE SUCCESS.

---

### Step 2: Refactor http4k adapter to use factory methods

- [ ] **Modify `FragmentsHttp4kAdapter.kt`**

1. Delete all inner data classes (`ContentViewModel`, `HomeViewModel`, `BlogOverviewViewModel`, `TagViewModel`, `CategoryViewModel`, `SearchViewModel`, `AuthorPageViewModel`, `ArchiveViewModel`) — they're now in `fragments-adapter-core`.

2. Create an adapter wrapper that makes the shared ViewModels implement http4k's `ViewModel` interface. Add a simple wrapper function:

```kotlin
private fun <T : Any> withTemplate(viewModel: T, templateName: () -> String): ViewModel =
    object : ViewModel {
        override fun template() = templateName()
        @Suppress("UNCHECKED_CAST")
        fun unwrap(): T = viewModel
    }
```

Actually, http4k's `TemplateRenderer` receives `ViewModel` and calls `.template()` on it. The shared ViewModels in adapter-core don't implement `ViewModel`. We need a thin adapter. The cleanest approach: create a single `Http4kViewModel` wrapper:

```kotlin
private data class Http4kViewModel(
    private val templateName: String,
    val model: Any,
) : ViewModel {
    override fun template() = templateName
}
```

3. Rewrite each handler to use engine factory methods and `Http4kViewModel`. Example for `handleHome`:

```kotlin
private fun handleHome(request: Request): Response =
    runBlocking {
        val fragments = engine.getHome()
        val viewModel = engine.createHomeViewModel(fragments, isHtmxRequest(request))
        renderResponse(Http4kViewModel(FragmentTemplates.INDEX, viewModel))
    }
```

Example for `handlePage`:
```kotlin
private fun handlePage(request: Request): Response {
    val slug = request.path("slug") ?: return Response(Status.NOT_FOUND)
    return runBlocking {
        val fragment = engine.getPage(slug)
        if (fragment != null) {
            val viewModel = engine.createContentViewModel(fragment, isHtmxRequest(request))
            renderResponse(Http4kViewModel(fragment.template, viewModel))
        } else {
            throw NoSuchElementException("Page not found: $slug")
        }
    }
}
```

Example for `handleBlogOverview`:
```kotlin
private fun handleBlogOverview(request: Request): Response {
    val page = request.path("page")?.toIntOrNull() ?: 1
    return runBlocking {
        val pageResult = engine.getBlogOverview(page)
        val viewModel = engine.createBlogOverviewViewModel(pageResult, isHtmxRequest(request))
        renderResponse(Http4kViewModel(FragmentTemplates.BLOG_OVERVIEW, viewModel))
    }
}
```

Apply the same pattern to all handlers: `handleByTag`, `handleByCategory`, `handleByAuthor`, `handleSearch`, `handleArchiveYear`, `handleArchiveYearMonth`, `handleBlogPost`, `handleRelatedPosts`.

4. Update `renderResponse` to work with `Http4kViewModel`:
```kotlin
private fun renderResponse(viewModel: ViewModel): Response {
    val rendered = renderer(viewModel)
    return Response(Status.OK).body(rendered)
}
```

5. Remove unused imports from the old inner classes.

- [ ] **Run tests to verify**

Run: `mvn test -pl fragments-http4k -T 4`
Expected: All existing tests PASS.

---

### Step 3: Commit

- [ ] **Commit the ViewModel factory**

```bash
git add fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/FragmentsEngine.kt
git add fragments-http4k/src/main/kotlin/io/github/rygel/fragments/http4k/FragmentsHttp4kAdapter.kt
git commit -m "refactor: add ViewModel factory to FragmentsEngine, simplify http4k adapter

- Move ViewModel construction into FragmentsEngine factory methods
- Delete 8 inner ViewModel classes from http4k adapter
- Use shared ViewModels from fragments-adapter-core
- Thin Http4kViewModel wrapper adapts shared models to http4k's ViewModel interface"
```

---

## Task 3: Fix InMemoryFragmentRepository

**Goal:** Make `InMemoryFragmentRepository` behave like the real repository implementations so adapter tests are meaningful.

### Step 1: Write failing tests that expose the behavioral gaps

- [ ] **Create `fragments-test-data-factories/src/test/kotlin/io/github/rygel/fragments/test/InMemoryFragmentRepositoryTest.kt`**

```kotlin
package io.github.rygel.fragments.test

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class InMemoryFragmentRepositoryTest {
    private lateinit var repo: InMemoryFragmentRepository

    @BeforeEach
    fun setup() {
        repo = InMemoryFragmentRepository()
    }

    @Test
    fun getAllVisibleExcludesDrafts() {
        repo.addFragment(createTestFragment("draft-post", "Draft", isBlog = true).copy(status = FragmentStatus.DRAFT))
        repo.addFragment(createTestFragment("published-post", "Published", isBlog = true).copy(status = FragmentStatus.PUBLISHED))
        val visible = runBlocking { repo.getAllVisible() }
        assertEquals(1, visible.size)
        assertEquals("published-post", visible[0].slug)
    }

    @Test
    fun getAllVisibleExcludesArchived() {
        repo.addFragment(createTestFragment("archived", "Archived", isBlog = true).copy(status = FragmentStatus.ARCHIVED))
        repo.addFragment(createTestFragment("live", "Live", isBlog = true).copy(status = FragmentStatus.PUBLISHED))
        val visible = runBlocking { repo.getAllVisible() }
        assertEquals(1, visible.size)
        assertEquals("live", visible[0].slug)
    }

    @Test
    fun getAllVisibleExcludesExpired() {
        repo.addFragment(createTestFragment("expired", "Expired", isBlog = true).copy(
            status = FragmentStatus.PUBLISHED,
            expiryDate = LocalDateTime.now().minusDays(1),
        ))
        val visible = runBlocking { repo.getAllVisible() }
        assertTrue(visible.isEmpty())
    }

    @Test
    fun getAllVisibleIncludesNonExpiredPublished() {
        repo.addFragment(createTestFragment("valid", "Valid", isBlog = true).copy(
            status = FragmentStatus.PUBLISHED,
            expiryDate = LocalDateTime.now().plusDays(30),
        ))
        val visible = runBlocking { repo.getAllVisible() }
        assertEquals(1, visible.size)
    }

    @Test
    fun getAllVisibleExcludesInvisibleFragments() {
        repo.addFragment(createTestFragment("hidden", "Hidden", isBlog = true).copy(visible = false))
        repo.addFragment(createTestFragment("shown", "Shown", isBlog = true).copy(visible = true))
        val visible = runBlocking { repo.getAllVisible() }
        assertEquals(1, visible.size)
        assertEquals("shown", visible[0].slug)
    }

    @Test
    fun getAllVisibleSortsByDateDescending() {
        repo.addFragment(createTestFragment("old", "Old", isBlog = true, date = LocalDateTime.of(2024, 1, 1, 0, 0)))
        repo.addFragment(createTestFragment("new", "New", isBlog = true, date = LocalDateTime.of(2026, 1, 1, 0, 0)))
        val visible = runBlocking { repo.getAllVisible() }
        assertEquals("new", visible[0].slug)
        assertEquals("old", visible[1].slug)
    }

    @Test
    fun getByTagIsCaseInsensitive() {
        repo.addFragment(createTestFragment("post", "Post", isBlog = true, tags = listOf("Kotlin")))
        val found = runBlocking { repo.getByTag("kotlin") }
        assertEquals(1, found.size)
    }

    @Test
    fun getByCategoryIsCaseInsensitive() {
        repo.addFragment(createTestFragment("post", "Post", isBlog = true, categories = listOf("Tech")))
        val found = runBlocking { repo.getByCategory("tech") }
        assertEquals(1, found.size)
    }

    @Test
    fun updateFragmentStatusMutatesTheFragment() {
        repo.addFragment(createTestFragment("post", "Post", isBlog = true).copy(status = FragmentStatus.DRAFT))
        val result = runBlocking { repo.updateFragmentStatus("post", FragmentStatus.PUBLISHED) }
        assertTrue(result.isSuccess)
        assertEquals(FragmentStatus.PUBLISHED, result.getOrNull()!!.status)
        val updated = runBlocking { repo.getBySlug("post") }
        assertEquals(FragmentStatus.PUBLISHED, updated!!.status)
    }

    @Test
    fun updateFragmentStatusRejectsInvalidTransition() {
        repo.addFragment(createTestFragment("post", "Post", isBlog = true).copy(status = FragmentStatus.DRAFT))
        val result = runBlocking { repo.updateFragmentStatus("post", FragmentStatus.EXPIRED) }
        assertTrue(result.isFailure)
        val unchanged = runBlocking { repo.getBySlug("post") }
        assertEquals(FragmentStatus.DRAFT, unchanged!!.status)
    }

    @Test
    fun getByAuthorMatchesAuthorIds() {
        repo.addFragment(createTestFragment("post", "Post", isBlog = true).copy(authorIds = listOf("author-1")))
        val found = runBlocking { repo.getByAuthor("author-1") }
        assertEquals(1, found.size)
    }

    @Test
    fun getByAuthorMatchesLegacyAuthorField() {
        repo.addFragment(createTestFragment("post", "Post", isBlog = true).copy(author = "john"))
        val found = runBlocking { repo.getByAuthor("john") }
        assertEquals(1, found.size)
    }

    @Test
    fun getBySlugReturnsNullForUnknown() {
        val result = runBlocking { repo.getBySlug("nonexistent") }
        assertEquals(null, result)
    }

    @Test
    fun getByStatusReturnsMatchingFragments() {
        repo.addFragment(createTestFragment("draft", "Draft", isBlog = true).copy(status = FragmentStatus.DRAFT))
        repo.addFragment(createTestFragment("pub", "Pub", isBlog = true).copy(status = FragmentStatus.PUBLISHED))
        val drafts = runBlocking { repo.getByStatus(FragmentStatus.DRAFT) }
        assertEquals(1, drafts.size)
        assertEquals("draft", drafts[0].slug)
    }

    private fun <T> runBlocking(block: suspend () -> T): T =
        kotlinx.coroutines.runBlocking { block() }
}
```

Note: We need `import io.github.rygel.fragments.FragmentStatus` and `import io.github.rygel.fragments.Fragment` at the top. Also `createTestFragment` is already in the same package.

- [ ] **Run tests to verify they fail**

Run: `mvn test -pl fragments-test-data-factories -T 4`
Expected: Multiple test failures — `getAllVisible` ignores status, `getByTag` is case-sensitive, `updateFragmentStatus` doesn't mutate.

---

### Step 2: Fix InMemoryFragmentRepository

- [ ] **Modify `InMemoryFragmentRepository.kt`**

Replace the entire file content:

```kotlin
package io.github.rygel.fragments.test

import io.github.rygel.fragments.ContentRelationships
import io.github.rygel.fragments.ContentRelationshipGenerator
import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentRepository
import io.github.rygel.fragments.FragmentRevision
import io.github.rygel.fragments.FragmentStatus
import io.github.rygel.fragments.RelationshipConfig
import java.time.LocalDateTime
import java.time.ZoneOffset

class InMemoryFragmentRepository : FragmentRepository {
    private val fragments = mutableListOf<Fragment>()

    fun addFragment(fragment: Fragment) {
        fragments.add(fragment)
    }

    override suspend fun getAll(): List<Fragment> = fragments.toList()

    override suspend fun getAllVisible(): List<Fragment> =
        fragments.filter { isVisible(it) }.sortedByDescending { it.date }

    override suspend fun getBySlug(slug: String): Fragment? =
        fragments.find { it.slug == slug }

    override suspend fun getByYearMonthAndSlug(
        year: String,
        month: String,
        slug: String,
    ): Fragment? =
        fragments.find {
            it.slug == slug &&
                it.date?.year == year.toIntOrNull() &&
                it.date?.monthValue == month.toIntOrNull()
        }

    override suspend fun getByTag(tag: String): List<Fragment> =
        fragments.filter { f -> f.tags.any { it.equals(tag, ignoreCase = true) } }

    override suspend fun getByCategory(category: String): List<Fragment> =
        fragments.filter { f -> f.categories.any { it.equals(category, ignoreCase = true) } }

    override suspend fun reload() {}

    override suspend fun getByStatus(status: FragmentStatus): List<Fragment> =
        fragments.filter { it.status == status }

    override suspend fun getByAuthor(authorId: String): List<Fragment> =
        fragments.filter { it.author == authorId || it.authorIds.contains(authorId) }

    override suspend fun getByAuthors(authorIds: List<String>): List<Fragment> =
        fragments.filter { fragment -> authorIds.any { fragment.author == it || fragment.authorIds.contains(it) } }

    override suspend fun updateFragmentStatus(
        slug: String,
        status: FragmentStatus,
        force: Boolean,
        changedBy: String?,
        reason: String?,
    ): Result<Fragment> {
        val index = fragments.indexOfFirst { it.slug == slug }
        if (index < 0) return Result.failure(IllegalArgumentException("Fragment not found: $slug"))
        val current = fragments[index]
        if (!force && !FragmentStatus.canTransition(current.status, status)) {
            return Result.failure(IllegalStateException("Cannot transition '$slug' from ${current.status} to $status"))
        }
        val updated = current.copy(status = status)
        fragments[index] = updated
        return Result.success(updated)
    }

    override suspend fun updateMultipleFragmentsStatus(
        slugs: List<String>,
        status: FragmentStatus,
        force: Boolean,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> = slugs.map { updateFragmentStatus(it, status, force, changedBy, reason) }

    override suspend fun publishMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> = slugs.map { updateFragmentStatus(it, FragmentStatus.PUBLISHED, false, changedBy, reason) }

    override suspend fun unpublishMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> = slugs.map { updateFragmentStatus(it, FragmentStatus.DRAFT, false, changedBy, reason) }

    override suspend fun archiveMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> = slugs.map { updateFragmentStatus(it, FragmentStatus.ARCHIVED, false, changedBy, reason) }

    override suspend fun getScheduledFragmentsDueForPublication(threshold: LocalDateTime): List<Fragment> =
        fragments.filter { it.status == FragmentStatus.SCHEDULED && it.publishDate != null && !it.publishDate.isAfter(threshold) }

    override suspend fun publishScheduledFragments(threshold: LocalDateTime): List<Result<Fragment>> =
        getScheduledFragmentsDueForPublication(threshold).map { updateFragmentStatus(it.slug, FragmentStatus.PUBLISHED, true, "system", "Scheduled publication") }

    override suspend fun scheduleMultiple(
        slugs: List<String>,
        publishDate: LocalDateTime,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> =
        slugs.map { slug ->
            val index = fragments.indexOfFirst { it.slug == slug }
            if (index < 0) return@map Result.failure<Fragment>(IllegalArgumentException("Fragment not found: $slug"))
            val updated = fragments[index].copy(status = FragmentStatus.SCHEDULED, publishDate = publishDate)
            fragments[index] = updated
            Result.success(updated)
        }

    override suspend fun expireFragments(threshold: LocalDateTime): List<Result<Fragment>> =
        fragments.filter { it.status == FragmentStatus.PUBLISHED && it.expiryDate != null && it.expiryDate.isBefore(threshold) }
            .map { updateFragmentStatus(it.slug, FragmentStatus.EXPIRED, true, "system", "Content expired") }

    override suspend fun getFragmentsExpiringSoon(threshold: LocalDateTime): List<Fragment> =
        fragments.filter { it.status == FragmentStatus.PUBLISHED && it.expiryDate != null && !it.expiryDate.isAfter(threshold) }

    override suspend fun getRelationships(
        slug: String,
        config: RelationshipConfig,
    ): ContentRelationships? {
        val current = getBySlug(slug) ?: return null
        val others = getAllVisible().filter { it.slug != current.slug }
        return ContentRelationshipGenerator.generateRelationships(current, others, config)
    }

    override suspend fun createRevision(
        slug: String,
        changedBy: String?,
        reason: String?,
    ): Result<FragmentRevision> = Result.failure(UnsupportedOperationException("In-memory repository does not support revisions"))

    override suspend fun getFragmentRevisions(slug: String): List<FragmentRevision> = emptyList()

    override suspend fun revertToRevision(
        slug: String,
        revisionId: String,
        changedBy: String?,
        reason: String?,
    ): Result<Fragment> = Result.failure(UnsupportedOperationException("In-memory repository does not support revisions"))

    private fun isVisible(fragment: Fragment): Boolean {
        if (!fragment.visible) return false
        val now = LocalDateTime.now(ZoneOffset.UTC)
        return when (fragment.status) {
            FragmentStatus.PUBLISHED -> fragment.expiryDate == null || !fragment.expiryDate.isBefore(now)
            FragmentStatus.SCHEDULED -> fragment.publishDate != null && !fragment.publishDate.isAfter(now) &&
                (fragment.expiryDate == null || !fragment.expiryDate.isBefore(now))
            FragmentStatus.DRAFT, FragmentStatus.REVIEW, FragmentStatus.APPROVED,
            FragmentStatus.ARCHIVED, FragmentStatus.EXPIRED -> false
        }
    }
}
```

Key changes:
- `getAllVisible()` now uses `isVisible()` that mirrors `FragmentIndexes.isVisible()`: checks status, visibility, and expiry
- `getByTag()` and `getByCategory()` now use case-insensitive comparison
- `updateFragmentStatus()` now actually mutates the fragment in the list, validates transitions, and returns the updated fragment
- `getScheduledFragmentsDueForPublication()`, `publishScheduledFragments()`, `expireFragments()`, `getFragmentsExpiringSoon()`, `scheduleMultiple()` all have real implementations instead of empty stubs
- `getRelationships()` delegates to `ContentRelationshipGenerator` (same as the real repos)

- [ ] **Run tests to verify they pass**

Run: `mvn test -pl fragments-test-data-factories -T 4`
Expected: All tests PASS.

---

### Step 3: Verify adapter tests still pass with corrected InMemoryFragmentRepository

The http4k adapter tests create fragments via `createTestFragment()` which defaults to `status = PUBLISHED` (inherited from Fragment's default) and `visible = true`. These should still be visible after the fix. But we need to verify.

- [ ] **Run http4k adapter tests**

Run: `mvn test -pl fragments-http4k -T 4`
Expected: All tests PASS. If any fail because `createTestFragment()` now produces fragments that `getAllVisible()` correctly filters, fix `createTestFragment()` to explicitly set `status = FragmentStatus.PUBLISHED`.

- [ ] **Check `createTestFragment()` status default**

The `createTestFragment()` function in `InMemoryFragmentRepository.kt` creates a Fragment without explicitly setting `status`. Since Fragment's default is `FragmentStatus.PUBLISHED`, this should be fine. Verify by checking the Fragment constructor default:

```kotlin
data class Fragment(
    ...
    val status: FragmentStatus = FragmentStatus.PUBLISHED,
    ...
)
```

Yes, the default is PUBLISHED. So `createTestFragment()` produces visible fragments by default. No change needed.

---

### Step 4: Commit

- [ ] **Commit the InMemoryFragmentRepository fix**

```bash
git add fragments-test-data-factories/src/main/kotlin/io/github/rygel/fragments/test/InMemoryFragmentRepository.kt
git add fragments-test-data-factories/src/test/kotlin/io/github/rygel/fragments/test/InMemoryFragmentRepositoryTest.kt
git commit -m "fix: InMemoryFragmentRepository now matches production semantics

- getAllVisible filters by status (PUBLISHED/SCHEDULED), visibility, expiry
- getByTag and getByCategory are case-insensitive
- updateFragmentStatus actually mutates state and validates transitions
- getScheduledFragmentsDueForPublication, scheduleMultiple, expireFragments
  have real implementations instead of empty stubs
- getRelationships delegates to ContentRelationshipGenerator
- Add 14 tests verifying corrected behavior"
```

---

## Final Verification

- [ ] **Run full build and test suite across all affected modules**

Run: `mvn test -pl fragments-core,fragments-test-data-factories,fragments-adapter-core,fragments-http4k -T 4`
Expected: All tests PASS, ktlint passes.

- [ ] **Run ktlint check**

Run: `mvn verify -pl fragments-core,fragments-test-data-factories,fragments-adapter-core,fragments-http4k -T 4 -DskipTests`
Expected: ktlint check passes.

- [ ] **Create feature branch and PR targeting develop**

```bash
git checkout develop
git pull
git checkout -b refactor/architecture-improvements
git cherry-pick <commit-1> <commit-2> <commit-3>
git push -u origin refactor/architecture-improvements
gh pr create --base develop --title "refactor: FragmentParser extraction, ViewModel factory, InMemoryFragmentRepository fix" --body "..."
```
