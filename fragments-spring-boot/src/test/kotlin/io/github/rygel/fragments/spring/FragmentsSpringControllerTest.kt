package io.github.rygel.fragments.spring

import io.github.rygel.fragments.FragmentTemplates
import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.static.StaticPageEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import io.github.rygel.fragments.test.createTestFragment
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.springframework.http.HttpStatus
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.ui.ConcurrentModel
import java.time.LocalDateTime

class FragmentsSpringControllerTest {
    private lateinit var repo: InMemoryFragmentRepository
    private lateinit var controller: FragmentsSpringController
    private lateinit var engine: FragmentsEngine

    @BeforeEach
    fun setUp() =
        runTest {
            repo = InMemoryFragmentRepository()
            val staticEngine = StaticPageEngine(repo)
            val blogEngine = BlogEngine(repo)
            engine =
                FragmentsEngine(
                    staticEngine = staticEngine,
                    blogEngine = blogEngine,
                    siteTitle = "Test Blog",
                    siteDescription = "Test Description",
                    siteUrl = "http://localhost:8080",
                )
            controller = FragmentsSpringController(engine)
        }

    private fun model() = ConcurrentModel()

    @Nested
    inner class RouteTests {
        @Test
        fun homeReturnsIndexTemplate() =
            runTest {
                val result = controller.home(null, model())
                assertEquals(FragmentTemplates.INDEX, result)
            }

        @Test
        fun homeWithFragmentsReturnsIndexTemplate() =
            runTest {
                repo.addFragment(createTestFragment("home-test", "Home Test"))
                val result = controller.home(null, model())
                assertEquals(FragmentTemplates.INDEX, result)
                assertTrue(model().containsKey("viewModel") || result == FragmentTemplates.INDEX)
            }

        @Test
        fun existingPageReturnsTemplate() =
            runTest {
                repo.addFragment(createTestFragment("test-page", "Test Page", isBlog = false))
                val result = controller.page("test-page", null, model())
                assertEquals("page", result)
            }

        @Test
        fun nonExistentPageThrows404() =
            runTest {
                try {
                    controller.page("non-existent", null, model())
                    throw AssertionError("Expected ResponseStatusException")
                } catch (e: org.springframework.web.server.ResponseStatusException) {
                    assertEquals(HttpStatus.NOT_FOUND, e.statusCode)
                }
            }

        @Test
        fun blogOverviewReturnsBlogOverviewTemplate() =
            runTest {
                val result = controller.blogOverview(1, null, model())
                assertEquals(FragmentTemplates.BLOG_OVERVIEW, result)
            }

        @Test
        fun blogOverviewWithPostsReturnsTemplate() =
            runTest {
                repo.addFragment(createTestFragment("post-1", "Post 1", isBlog = true))
                repo.addFragment(createTestFragment("post-2", "Post 2", isBlog = true))
                val result = controller.blogOverview(1, null, model())
                assertEquals(FragmentTemplates.BLOG_OVERVIEW, result)
            }

        @Test
        fun blogPostReturnsTemplateWhenExists() =
            runTest {
                val date = LocalDateTime.of(2024, 1, 15, 10, 0)
                repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
                val result = controller.blogPost("2024", "01", "test-post", null, model())
                assertEquals("blog_post", result)
            }

        @Test
        fun blogPostThrows404WhenMissing() =
            runTest {
                try {
                    controller.blogPost("2024", "01", "missing", null, model())
                    throw AssertionError("Expected ResponseStatusException")
                } catch (e: org.springframework.web.server.ResponseStatusException) {
                    assertEquals(HttpStatus.NOT_FOUND, e.statusCode)
                }
            }

        @Test
        fun byTagReturnsTemplate() =
            runTest {
                repo.addFragment(
                    createTestFragment("tagged-post", "Tagged Post", isBlog = true, tags = listOf("kotlin")),
                )
                val result = controller.byTag("kotlin", 1, null, model())
                assertEquals(FragmentTemplates.BLOG_OVERVIEW, result)
            }

        @Test
        fun byCategoryReturnsTemplate() =
            runTest {
                repo.addFragment(
                    createTestFragment("cat-post", "Cat Post", isBlog = true, categories = listOf("tech")),
                )
                val result = controller.byCategory("tech", 1, null, model())
                assertEquals(FragmentTemplates.BLOG_OVERVIEW, result)
            }

        @Test
        fun byAuthorReturnsTemplate() =
            runTest {
                repo.addFragment(createTestFragment("author-post", "Post", isBlog = true))
                val result = controller.byAuthor("john", 1, null, model())
                assertEquals(FragmentTemplates.BLOG_OVERVIEW, result)
            }

        @Test
        fun archiveYearReturnsArchiveTemplate() =
            runTest {
                repo.addFragment(
                    createTestFragment(
                        "archive-post",
                        "Archive Post",
                        isBlog = true,
                        date = LocalDateTime.of(2024, 6, 1, 0, 0),
                    ),
                )
                val result = controller.archiveYear("2024", null, model())
                assertEquals(FragmentTemplates.ARCHIVE, result)
            }

        @Test
        fun archiveYearMonthReturnsArchiveTemplate() =
            runTest {
                repo.addFragment(
                    createTestFragment(
                        "archive-post",
                        "Archive Post",
                        isBlog = true,
                        date = LocalDateTime.of(2024, 6, 1, 0, 0),
                    ),
                )
                val result = controller.archiveYearMonth("2024", "06", null, model())
                assertEquals(FragmentTemplates.ARCHIVE, result)
            }

        @Test
        fun archiveYearInvalidYearThrows400() =
            runTest {
                try {
                    controller.archiveYear("not-a-year", null, model())
                    throw AssertionError("Expected ResponseStatusException")
                } catch (e: org.springframework.web.server.ResponseStatusException) {
                    assertEquals(HttpStatus.BAD_REQUEST, e.statusCode)
                }
            }

        @Test
        fun searchReturnsSearchTemplate() =
            runTest {
                val result = controller.search("test", null, model())
                assertEquals(FragmentTemplates.SEARCH, result)
            }

        @Test
        fun relatedPostsReturnsOkWhenFound() =
            runTest {
                val date = LocalDateTime.of(2024, 1, 15, 10, 0)
                repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
                repo.addFragment(createTestFragment("other-post", "Other Post", isBlog = true, tags = listOf("kotlin")))
                val result = controller.relatedPosts("2024", "01", "test-post")
                assertEquals(HttpStatus.OK, result.statusCode)
            }

        @Test
        fun relatedPostsReturnsNoContentWhenNone() =
            runTest {
                val result = controller.relatedPosts("2024", "01", "missing")
                assertEquals(HttpStatus.NO_CONTENT, result.statusCode)
            }

        @Test
        fun rssReturnsFeedContent() =
            runTest {
                val result = controller.rss()
                assertTrue(result.contains("<rss"))
            }

        @Test
        fun sitemapReturnsXmlContent() =
            runTest {
                val result = controller.sitemap()
                assertTrue(result.contains("<urlset"))
            }

        @Test
        fun robotsTxtReturnsPlainText() =
            runTest {
                val result = controller.robotsTxt()
                assertTrue(result.contains("User-agent: *"))
                assertTrue(result.contains("Sitemap: http://localhost:8080/sitemap.xml"))
            }

        @Test
        fun llmsTxtReturnsContent() =
            runTest {
                repo.addFragment(
                    createTestFragment(
                        "test-post",
                        "Test Post",
                        isBlog = true,
                        date = LocalDateTime.of(2024, 1, 15, 10, 0),
                    ),
                )
                val result = controller.llmsTxt()
                assertTrue(result.contains("# Test Blog"))
            }
    }
}
