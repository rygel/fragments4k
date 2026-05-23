package io.github.rygel.fragments

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ClasspathFragmentRepositoryTest {
    private lateinit var repository: ClasspathFragmentRepository

    @BeforeEach
    fun setUp() {
        repository =
            ClasspathFragmentRepository(
                basePath = "test-classpath-fragments",
                baseUrl = "/blog",
            )
    }

    // ── Loading ───────────────────────────────────────────────────────────────

    @Test
    fun testLoadsAllFragmentsListedInIndex() =
        runTest {
            val all = repository.getAll()
            assertEquals(8, all.size)
        }

    @Test
    fun testReturnsEmptyListWhenIndexFileIsMissing() =
        runTest {
            val repo = ClasspathFragmentRepository(basePath = "nonexistent-directory")
            val all = repo.getAll()
            assertTrue(all.isEmpty())
        }

    @Test
    fun testSkipsCommentedAndBlankLinesInIndex() =
        runTest {
            // The index for this test has 8 real entries; comments/blanks would cause extras
            val all = repository.getAll()
            assertEquals(8, all.size)
        }

    // ── getAllVisible ─────────────────────────────────────────────────────────

    @Test
    fun testGetAllVisibleReturnsOnlyPublishedNonExpiredFragments() =
        runTest {
            val visible = repository.getAllVisible()
            val slugs = visible.map { it.slug }
            assertTrue(slugs.contains("published-post"), "published-post should be visible")
            assertTrue(slugs.contains("another-post"), "another-post should be visible")
            assertTrue(slugs.contains("tagged-post"), "tagged-post should be visible")
        }

    @Test
    fun testGetAllVisibleExcludesDraftFragments() =
        runTest {
            val visible = repository.getAllVisible()
            assertTrue(visible.none { it.slug == "draft-post" }, "draft-post must not be visible")
        }

    @Test
    fun testGetAllVisibleExcludesFragmentsWithPastExpiryDate() =
        runTest {
            val visible = repository.getAllVisible()
            assertTrue(visible.none { it.slug == "expired-post" }, "expired-post must not be visible")
        }

    @Test
    fun testGetAllVisibleExcludesScheduledFragmentsWithFuturePublishDate() =
        runTest {
            val visible = repository.getAllVisible()
            assertTrue(visible.none { it.slug == "scheduled-post" }, "scheduled-post must not be visible")
        }

    @Test
    fun testGetAllVisibleReturnsFragmentsSortedByDateDescending() =
        runTest {
            val visible = repository.getAllVisible().filter { it.date != null }
            val dates = visible.map { it.date!! }
            assertEquals(dates.sortedDescending(), dates, "fragments must be sorted newest-first")
        }

    // ── getBySlug ─────────────────────────────────────────────────────────────

    @Test
    fun testGetBySlugReturnsCorrectFragment() =
        runTest {
            val fragment = repository.getBySlug("published-post")
            assertNotNull(fragment)
            assertEquals("Published Post", fragment!!.title)
        }

    @Test
    fun testGetBySlugReturnsNullForUnknownSlug() =
        runTest {
            val fragment = repository.getBySlug("does-not-exist")
            assertNull(fragment)
        }

    // ── getByTag ──────────────────────────────────────────────────────────────

    @Test
    fun testGetByTagReturnsFragmentsWithMatchingTag() =
        runTest {
            val results = repository.getByTag("kotlin")
            val slugs = results.map { it.slug }
            assertTrue(slugs.contains("published-post"))
            assertTrue(slugs.contains("another-post"))
            assertTrue(slugs.none { it == "tagged-post" }, "tagged-post has no kotlin tag")
        }

    @Test
    fun testGetByTagIsCaseInsensitive() =
        runTest {
            val lower = repository.getByTag("kotlin")
            val upper = repository.getByTag("KOTLIN")
            assertEquals(lower.map { it.slug }.sorted(), upper.map { it.slug }.sorted())
        }

    @Test
    fun testGetByTagReturnsEmptyListForUnknownTag() =
        runTest {
            val results = repository.getByTag("nonexistent-tag")
            assertTrue(results.isEmpty())
        }

    // ── getByCategory ─────────────────────────────────────────────────────────

    @Test
    fun testGetByCategoryReturnsFragmentsInMatchingCategory() =
        runTest {
            val results = repository.getByCategory("kotlin")
            val slugs = results.map { it.slug }
            assertTrue(slugs.contains("published-post"))
            assertTrue(slugs.contains("another-post"))
        }

    @Test
    fun testGetByCategoryIsCaseInsensitive() =
        runTest {
            val lower = repository.getByCategory("education")
            val upper = repository.getByCategory("EDUCATION")
            assertEquals(lower.map { it.slug }.sorted(), upper.map { it.slug }.sorted())
        }

    // ── getByStatus ───────────────────────────────────────────────────────────

    @Test
    fun testGetByStatusReturnsOnlyFragmentsWithMatchingStatus() =
        runTest {
            val drafts = repository.getByStatus(FragmentStatus.DRAFT)
            assertEquals(1, drafts.size)
            assertEquals("draft-post", drafts.first().slug)
        }

    @Test
    fun testGetByStatusReturnsScheduledFragments() =
        runTest {
            val scheduled = repository.getByStatus(FragmentStatus.SCHEDULED)
            assertEquals(1, scheduled.size)
            assertEquals("scheduled-post", scheduled.first().slug)
        }

    // ── getByAuthor ───────────────────────────────────────────────────────────

    @Test
    fun testGetByAuthorReturnsFragmentsMatchingAuthorId() =
        runTest {
            val results = repository.getByAuthor("alex")
            assertTrue(results.any { it.slug == "published-post" })
        }

    @Test
    fun testGetByAuthorReturnsEmptyForUnknownAuthor() =
        runTest {
            val results = repository.getByAuthor("unknown-author")
            assertTrue(results.isEmpty())
        }

    // ── Front matter ──────────────────────────────────────────────────────────

    @Test
    fun testFragmentHasCorrectTitleFromFrontMatter() =
        runTest {
            val fragment = repository.getBySlug("published-post")!!
            assertEquals("Published Post", fragment.title)
        }

    @Test
    fun testFragmentHasCorrectTemplateFromFrontMatter() =
        runTest {
            val fragment = repository.getBySlug("published-post")!!
            assertEquals("blog", fragment.template)
        }

    @Test
    fun testFragmentHasCorrectTagsFromFrontMatter() =
        runTest {
            val fragment = repository.getBySlug("published-post")!!
            assertTrue(fragment.tags.contains("kotlin"))
            assertTrue(fragment.tags.contains("jvm"))
        }

    @Test
    fun testFragmentHasCorrectCategoriesFromFrontMatter() =
        runTest {
            val fragment = repository.getBySlug("published-post")!!
            assertTrue(fragment.categories.contains("tech"))
            assertTrue(fragment.categories.contains("kotlin"))
        }

    @Test
    fun testFragmentHtmlContentRenderedFromMarkdown() =
        runTest {
            val fragment = repository.getBySlug("published-post")!!
            assertTrue(fragment.htmlContent.contains("<h1>"), "content should be rendered HTML")
            assertTrue(fragment.htmlContent.contains("Published Post"))
        }

    @Test
    fun testFragmentPreviewExtractedUpToMoreTag() =
        runTest {
            val fragment = repository.getBySlug("published-post")!!
            assertTrue(fragment.preview.contains("published post"), "preview should contain text before more tag")
            assertTrue(!fragment.preview.contains("Full content"), "preview must not include content after more tag")
        }

    @Test
    fun testGetAllReturnsFragmentsSortedByOrder() =
        runTest {
            val all = repository.getAll()
            val withOrder = all.filter { it.slug in listOf("ordered-first", "ordered-last") }
            assertEquals("ordered-first", withOrder.first().slug)
            assertEquals("ordered-last", withOrder.last().slug)
        }

    // ── URL building ──────────────────────────────────────────────────────────

    @Test
    fun testDefaultUrlUsesBaseUrlAndSlug() =
        runTest {
            val fragment = repository.getBySlug("published-post")!!
            assertEquals("/blog/published-post", fragment.url)
        }

    @Test
    fun testUrlBuilderOverridesDefaultUrl() =
        runTest {
            val repo =
                ClasspathFragmentRepository(
                    basePath = "test-classpath-fragments",
                    urlBuilder = { "/custom/${it.slug}" },
                )
            val fragment = repo.getBySlug("published-post")!!
            assertEquals("/custom/published-post", fragment.url)
            assertEquals("/custom/published-post", fragment.resolvedUrl)
        }

    // ── getByYearMonthAndSlug ─────────────────────────────────────────────────

    @Test
    fun testGetByYearMonthAndSlugReturnsMatchingFragment() =
        runTest {
            val fragment = repository.getByYearMonthAndSlug("2024", "3", "published-post")
            assertNotNull(fragment)
            assertEquals("Published Post", fragment!!.title)
        }

    @Test
    fun testGetByYearMonthAndSlugReturnsNullForWrongMonth() =
        runTest {
            val fragment = repository.getByYearMonthAndSlug("2024", "12", "published-post")
            assertNull(fragment)
        }

    // ── Scheduling ────────────────────────────────────────────────────────────

    @Test
    fun testGetScheduledFragmentsDueReturnsNothingForFarFutureThreshold() =
        runTest {
            val due =
                repository.getScheduledFragmentsDueForPublication(
                    java.time.LocalDateTime.now(),
                )
            assertTrue(due.isEmpty(), "scheduled-post is in 2099 and should not be due now")
        }

    // ── reload ────────────────────────────────────────────────────────────────

    @Test
    fun testReloadReReadsFragmentsFromClasspath() =
        runTest {
            repository.getAll() // prime cache
            repository.reload()
            val all = repository.getAll()
            assertEquals(8, all.size)
        }

    // ── Write operations ──────────────────────────────────────────────────────

    @Test
    fun testUpdateFragmentStatusReturnsFailure() =
        runTest {
            val result = repository.updateFragmentStatus("published-post", FragmentStatus.ARCHIVED)
            assertTrue(result.isFailure)
            assertTrue(result.exceptionOrNull() is UnsupportedOperationException)
        }

    @Test
    fun testCreateRevisionReturnsFailure() =
        runTest {
            val result = repository.createRevision("published-post")
            assertTrue(result.isFailure)
        }

    @Test
    fun testGetFragmentRevisionsReturnsEmptyList() =
        runTest {
            val revisions = repository.getFragmentRevisions("published-post")
            assertTrue(revisions.isEmpty())
        }

    @Test
    fun testRevertToRevisionReturnsFailure() =
        runTest {
            val result = repository.revertToRevision("published-post", "any-revision-id")
            assertTrue(result.isFailure)
        }
}
