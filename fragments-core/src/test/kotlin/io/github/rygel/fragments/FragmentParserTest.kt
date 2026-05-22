package io.github.rygel.fragments

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class FragmentParserTest {
    private val parser = FragmentParser()

    // ── generateSlug ──────────────────────────────────────────────────────────

    @Test
    fun testGenerateSlugLowercasesInput() {
        assertEquals("hello-world", FragmentParser.generateSlug("Hello World"))
    }

    @Test
    fun testGenerateSlugRemovesNonAlphanumeric() {
        assertEquals("hello-world", FragmentParser.generateSlug("Hello, World!"))
    }

    @Test
    fun testGenerateSlugReplacesWhitespaceWithDashes() {
        assertEquals("hello-beautiful-world", FragmentParser.generateSlug("Hello   Beautiful   World"))
    }

    @Test
    fun testGenerateSlugCollapsesConsecutiveDashes() {
        assertEquals("hello-world", FragmentParser.generateSlug("Hello--World"))
    }

    @Test
    fun testGenerateSlugTrimsLeadingAndTrailingDashes() {
        assertEquals("hello", FragmentParser.generateSlug("-hello-"))
    }

    @Test
    fun testGenerateSlugHandlesAlreadyCleanInput() {
        assertEquals("my-blog-post", FragmentParser.generateSlug("My Blog Post"))
    }

    // ── extractPreview ────────────────────────────────────────────────────────

    @Test
    fun testExtractPreviewFromMoreTag() {
        val content = "Preview text here.\n\n<!--more-->\n\nFull content after break."
        assertEquals("Preview text here.\n\n", FragmentParser.extractPreview(content))
    }

    @Test
    fun testExtractPreviewFromMoreTagCaseInsensitive() {
        val content = "Preview.\n<!-- MORE -->\nRest."
        assertEquals("Preview.\n", FragmentParser.extractPreview(content))
    }

    @Test
    fun testExtractPreviewTruncatesLongContent() {
        val content = "a".repeat(250)
        val preview = FragmentParser.extractPreview(content)
        assertEquals(203, preview.length)
        assertTrue(preview.endsWith("..."))
    }

    @Test
    fun testExtractPreviewReturnsShortContentAsIs() {
        val content = "Short content"
        assertEquals("Short content", FragmentParser.extractPreview(content))
    }

    // ── parseStringList ───────────────────────────────────────────────────────

    @Test
    fun testParseStringListFromList() {
        val result = FragmentParser.parseStringList(listOf("kotlin", "java", "rust"))
        assertEquals(listOf("kotlin", "java", "rust"), result)
    }

    @Test
    fun testParseStringListFromCommaSeparated() {
        val result = FragmentParser.parseStringList("kotlin, java, rust")
        assertEquals(listOf("kotlin", "java", "rust"), result)
    }

    @Test
    fun testParseStringListFromNull() {
        val result = FragmentParser.parseStringList(null)
        assertTrue(result.isEmpty())
    }

    @Test
    fun testParseStringListFromOtherType() {
        val result = FragmentParser.parseStringList(42)
        assertTrue(result.isEmpty())
    }

    @Test
    fun testParseStringListFiltersNullEntries() {
        val result = FragmentParser.parseStringList(listOf("kotlin", null, "java"))
        assertEquals(listOf("kotlin", "java"), result)
    }

    // ── parseFaqEntries ───────────────────────────────────────────────────────

    @Test
    fun testParseFaqEntriesFromListOfMaps() {
        val frontMatter =
            mapOf<String, Any>(
                "faq" to
                    listOf(
                        mapOf("q" to "What is Kotlin?", "a" to "A JVM language"),
                        mapOf("q" to "Is it fast?", "a" to "Yes"),
                    ),
            )
        val result = FragmentParser.parseFaqEntries(frontMatter)
        assertEquals(2, result.size)
        assertEquals("What is Kotlin?", result[0].question)
        assertEquals("A JVM language", result[0].answer)
        assertEquals("Is it fast?", result[1].question)
    }

    @Test
    fun testParseFaqEntriesSkipsIncompleteEntries() {
        val frontMatter =
            mapOf<String, Any>(
                "faq" to
                    listOf(
                        mapOf("q" to "Only question"),
                        mapOf("q" to "Valid Q", "a" to "Valid A"),
                    ),
            )
        val result = FragmentParser.parseFaqEntries(frontMatter)
        assertEquals(1, result.size)
        assertEquals("Valid Q", result[0].question)
    }

    @Test
    fun testParseFaqEntriesReturnsEmptyWhenMissing() {
        val result = FragmentParser.parseFaqEntries(emptyMap())
        assertTrue(result.isEmpty())
    }

    @Test
    fun testParseFaqEntriesReturnsEmptyForNonListValue() {
        val frontMatter = mapOf<String, Any>("faq" to "not a list")
        val result = FragmentParser.parseFaqEntries(frontMatter)
        assertTrue(result.isEmpty())
    }

    // ── parseLanguagesMap ─────────────────────────────────────────────────────

    @Test
    fun testParseLanguagesMapFromMap() {
        val frontMatter =
            mapOf<String, Any>(
                "languages" to mapOf("en" to "english-slug", "de" to "german-slug"),
            )
        val result = FragmentParser.parseLanguagesMap(frontMatter)
        assertEquals(mapOf("en" to "english-slug", "de" to "german-slug"), result)
    }

    @Test
    fun testParseLanguagesMapReturnsEmptyWhenMissing() {
        val result = FragmentParser.parseLanguagesMap(emptyMap())
        assertTrue(result.isEmpty())
    }

    @Test
    fun testParseLanguagesMapReturnsEmptyForNonMapValue() {
        val frontMatter = mapOf<String, Any>("languages" to "not a map")
        val result = FragmentParser.parseLanguagesMap(frontMatter)
        assertTrue(result.isEmpty())
    }

    // ── parseStatusChangeHistory ──────────────────────────────────────────────

    @Test
    fun testParseStatusChangeHistoryFromListOfMaps() {
        val frontMatter =
            mapOf<String, Any>(
                "statusChangeHistory" to
                    listOf(
                        mapOf(
                            "fromStatus" to "DRAFT",
                            "toStatus" to "PUBLISHED",
                            "changedAt" to "2024-01-15T10:00",
                            "changedBy" to "admin",
                            "reason" to "Ready",
                        ),
                    ),
            )
        val result = FragmentParser.parseStatusChangeHistory(frontMatter)
        assertEquals(1, result.size)
        assertEquals(FragmentStatus.DRAFT, result[0].fromStatus)
        assertEquals(FragmentStatus.PUBLISHED, result[0].toStatus)
        assertEquals("admin", result[0].changedBy)
        assertEquals("Ready", result[0].reason)
    }

    @Test
    fun testParseStatusChangeHistorySkipsInvalidEntries() {
        val frontMatter =
            mapOf<String, Any>(
                "statusChangeHistory" to
                    listOf(
                        mapOf("fromStatus" to "INVALID_STATUS", "toStatus" to "PUBLISHED"),
                        mapOf("fromStatus" to "DRAFT", "toStatus" to "PUBLISHED"),
                    ),
            )
        val result = FragmentParser.parseStatusChangeHistory(frontMatter)
        assertEquals(1, result.size)
        assertEquals(FragmentStatus.DRAFT, result[0].fromStatus)
    }

    @Test
    fun testParseStatusChangeHistoryReturnsEmptyWhenMissing() {
        val result = FragmentParser.parseStatusChangeHistory(emptyMap())
        assertTrue(result.isEmpty())
    }

    // ── parse — title ─────────────────────────────────────────────────────────

    @Test
    fun testParseUsesTitleFromFrontMatter() {
        val frontMatter = mapOf<String, Any>("title" to "My Post")
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "my-post")
        assertEquals("My Post", fragment.title)
    }

    @Test
    fun testParseFallsBackToFilenameForTitle() {
        val fragment = parser.parse(emptyMap(), "content", "<p>content</p>", "My Post")
        assertEquals("My Post", fragment.title)
    }

    // ── parse — slug ──────────────────────────────────────────────────────────

    @Test
    fun testParseUsesSlugFromFrontMatter() {
        val frontMatter = mapOf<String, Any>("slug" to "custom-slug")
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "filename")
        assertEquals("custom-slug", fragment.slug)
    }

    @Test
    fun testParseGeneratesSlugFromFilename() {
        val fragment = parser.parse(emptyMap(), "content", "<p>content</p>", "My Blog Post")
        assertEquals("my-blog-post", fragment.slug)
    }

    // ── parse — preview ───────────────────────────────────────────────────────

    @Test
    fun testParseUsesPreviewFromFrontMatter() {
        val frontMatter = mapOf<String, Any>("preview" to "Custom preview")
        val fragment = parser.parse(frontMatter, "long raw content", "<p>html</p>", "test")
        assertEquals("Custom preview", fragment.preview)
    }

    @Test
    fun testParseExtractsPreviewFromRawContent() {
        val rawContent = "Preview text.\n\n<!--more-->\n\nFull content."
        val fragment = parser.parse(emptyMap(), rawContent, "<p>html</p>", "test")
        assertTrue(fragment.preview.contains("Preview text."))
    }

    // ── parse — tags and categories ───────────────────────────────────────────

    @Test
    fun testParseTagsFromList() {
        val frontMatter = mapOf<String, Any>("tags" to listOf("kotlin", "jvm"))
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "test")
        assertEquals(listOf("kotlin", "jvm"), fragment.tags)
    }

    @Test
    fun testParseTagsFromCommaSeparated() {
        val frontMatter = mapOf<String, Any>("tags" to "kotlin, jvm")
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "test")
        assertEquals(listOf("kotlin", "jvm"), fragment.tags)
    }

    @Test
    fun testParseCategoriesFromList() {
        val frontMatter = mapOf<String, Any>("categories" to listOf("tech", "news"))
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "test")
        assertEquals(listOf("tech", "news"), fragment.categories)
    }

    @Test
    fun testParseCategoriesFromCommaSeparated() {
        val frontMatter = mapOf<String, Any>("categories" to "tech, news")
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "test")
        assertEquals(listOf("tech", "news"), fragment.categories)
    }

    // ── parse — status ────────────────────────────────────────────────────────

    @Test
    fun testParseStatusDefaultsToPublished() {
        val fragment = parser.parse(emptyMap(), "content", "<p>content</p>", "test")
        assertEquals(FragmentStatus.PUBLISHED, fragment.status)
    }

    @Test
    fun testParseStatusFromFrontMatter() {
        val frontMatter = mapOf<String, Any>("status" to "DRAFT")
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "test")
        assertEquals(FragmentStatus.DRAFT, fragment.status)
    }

    @Test
    fun testParseStatusFallsBackForInvalidValue() {
        val frontMatter = mapOf<String, Any>("status" to "INVALID")
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "test")
        assertEquals(FragmentStatus.PUBLISHED, fragment.status)
    }

    // ── parse — FAQ entries ───────────────────────────────────────────────────

    @Test
    fun testParseFaqFromFrontMatter() {
        val frontMatter =
            mapOf<String, Any>(
                "faq" to listOf(mapOf("q" to "Question?", "a" to "Answer.")),
            )
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "test")
        assertEquals(1, fragment.faq.size)
        assertEquals("Question?", fragment.faq[0].question)
        assertEquals("Answer.", fragment.faq[0].answer)
    }

    // ── parse — series info ───────────────────────────────────────────────────

    @Test
    fun testParseSeriesInfo() {
        val frontMatter =
            mapOf<String, Any>(
                "series" to "kotlin-guide",
                "seriesPart" to "3",
                "seriesTitle" to "Coroutines",
            )
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "test")
        assertEquals("kotlin-guide", fragment.seriesSlug)
        assertEquals(3, fragment.seriesPart)
        assertEquals("Coroutines", fragment.seriesTitle)
    }

    @Test
    fun testParseSeriesInfoNullWhenMissing() {
        val fragment = parser.parse(emptyMap(), "content", "<p>content</p>", "test")
        assertNull(fragment.seriesSlug)
        assertNull(fragment.seriesPart)
        assertNull(fragment.seriesTitle)
    }

    // ── parse — urlBuilder and baseUrl ────────────────────────────────────────

    @Test
    fun testParseAppliesBaseUrl() {
        val parserWithBase = FragmentParser(baseUrl = "/blog")
        val fragment = parserWithBase.parse(emptyMap(), "content", "<p>content</p>", "test")
        assertEquals("/blog", fragment.baseUrl)
        assertEquals("/blog/test", fragment.url)
    }

    @Test
    fun testParseAppliesUrlBuilder() {
        val parserWithBuilder =
            FragmentParser(urlBuilder = { frag -> "/custom/${frag.slug}" })
        val frontMatter = mapOf<String, Any>("slug" to "my-post")
        val fragment = parserWithBuilder.parse(frontMatter, "content", "<p>content</p>", "test")
        assertEquals("/custom/my-post", fragment.resolvedUrl)
        assertEquals("/custom/my-post", fragment.url)
    }

    @Test
    fun testParseDefaultUrlWithNoBaseUrl() {
        val frontMatter = mapOf<String, Any>("slug" to "my-post")
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "test")
        assertNull(fragment.resolvedUrl)
        assertEquals("/my-post", fragment.url)
    }

    // ── parse — languages map ─────────────────────────────────────────────────

    @Test
    fun testParseLanguagesFromFrontMatter() {
        val frontMatter =
            mapOf<String, Any>(
                "languages" to mapOf("en" to "hello-world", "de" to "hallo-welt"),
            )
        val fragment = parser.parse(frontMatter, "content", "<p>content</p>", "test")
        assertEquals(mapOf("en" to "hello-world", "de" to "hallo-welt"), fragment.languages)
    }

    // ── parse — full integration ──────────────────────────────────────────────

    @Test
    fun testParseAllFields() {
        val frontMatter =
            mapOf<String, Any>(
                "title" to "Full Post",
                "slug" to "full-post",
                "date" to "2024-06-15",
                "status" to "PUBLISHED",
                "visible" to "true",
                "template" to "blog",
                "categories" to listOf("tech"),
                "tags" to "kotlin, jvm",
                "order" to "5",
                "language" to "en",
                "image" to "/img/cover.jpg",
                "author" to "Alex",
                "authorIds" to listOf("alex"),
                "series" to "guide",
                "seriesPart" to "1",
                "seriesTitle" to "Intro",
                "faq" to listOf(mapOf("q" to "Q?", "a" to "A.")),
                "languages" to mapOf("de" to "vollstaendiger-beitrag"),
            )
        val fragment = parser.parse(frontMatter, "preview text", "<p>html</p>", "filename")

        assertEquals("Full Post", fragment.title)
        assertEquals("full-post", fragment.slug)
        assertNotNull(fragment.date)
        assertEquals(2024, fragment.date!!.year)
        assertEquals(FragmentStatus.PUBLISHED, fragment.status)
        assertTrue(fragment.visible)
        assertEquals("blog", fragment.template)
        assertEquals(listOf("tech"), fragment.categories)
        assertEquals(listOf("kotlin", "jvm"), fragment.tags)
        assertEquals(5, fragment.order)
        assertEquals("en", fragment.language)
        assertEquals("/img/cover.jpg", fragment.image)
        assertEquals("Alex", fragment.author)
        assertEquals(listOf("alex"), fragment.authorIds)
        assertEquals("guide", fragment.seriesSlug)
        assertEquals(1, fragment.seriesPart)
        assertEquals("Intro", fragment.seriesTitle)
        assertEquals(1, fragment.faq.size)
        assertEquals(mapOf("de" to "vollstaendiger-beitrag"), fragment.languages)
        assertEquals("<p>html</p>", fragment.htmlContent)
        assertEquals("preview text", fragment.preview)
    }
}
