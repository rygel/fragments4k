package io.github.rygel.fragments.micronaut

import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.static.StaticPageEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import io.github.rygel.fragments.test.createTestFragment
import io.micronaut.core.convert.ArgumentConversionContext
import io.micronaut.http.HttpHeaders
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.util.Optional

class FragmentsMicronautControllerTest {
    private lateinit var repo: InMemoryFragmentRepository
    private lateinit var controller: FragmentsMicronautController
    private lateinit var engine: FragmentsEngine

    private val stubHeaders: HttpHeaders =
        object : HttpHeaders {
            override fun get(name: CharSequence): String? = null

            override fun getAll(name: CharSequence): MutableList<String> = mutableListOf()

            override fun contains(name: CharSequence): Boolean = false

            override fun names(): MutableSet<String> = mutableSetOf()

            override fun values(): MutableCollection<MutableList<String>> = mutableListOf()

            override fun <T : Any> get(
                name: CharSequence,
                conversionContext: ArgumentConversionContext<T>,
            ): Optional<T> = Optional.empty()

            override fun iterator(): MutableIterator<MutableMap.MutableEntry<String, MutableList<String>>> =
                mutableMapOf<String, MutableList<String>>().iterator()
        }

    @BeforeEach
    fun setUp() {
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
        controller = FragmentsMicronautController(engine)
    }

    @Nested
    inner class RouteTests {
        @Test
        fun homeReturns200() =
            runTest {
                val response = controller.home(stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun homeWithFragmentsReturns200() =
            runTest {
                repo.addFragment(createTestFragment("home-test", "Home Test"))
                val response = controller.home(stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun existingPageReturns200() =
            runTest {
                repo.addFragment(createTestFragment("test-page", "Test Page", isBlog = false))
                val response = controller.page("test-page", stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun nonExistentPageThrowsNotFound() =
            runTest {
                try {
                    controller.page("non-existent", stubHeaders)
                    throw AssertionError("Expected FragmentError.NotFound")
                } catch (e: io.github.rygel.fragments.FragmentError.NotFound) {
                    assertTrue(e.message!!.contains("non-existent"))
                }
            }

        @Test
        fun blogOverviewReturns200() =
            runTest {
                val response = controller.blogOverview(1, stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun blogOverviewWithPostsReturns200() =
            runTest {
                repo.addFragment(createTestFragment("post-1", "Post 1", isBlog = true))
                repo.addFragment(createTestFragment("post-2", "Post 2", isBlog = true))
                val response = controller.blogOverview(1, stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun blogPostReturns200WhenExists() =
            runTest {
                val date = LocalDateTime.of(2024, 1, 15, 10, 0)
                repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
                val response = controller.blogPost("2024", "01", "test-post", stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun blogPostThrowsNotFoundWhenMissing() =
            runTest {
                try {
                    controller.blogPost("2024", "01", "missing", stubHeaders)
                    throw AssertionError("Expected FragmentError.NotFound")
                } catch (e: io.github.rygel.fragments.FragmentError.NotFound) {
                    assertTrue(e.message!!.contains("missing"))
                }
            }

        @Test
        fun byTagReturns200() =
            runTest {
                repo.addFragment(createTestFragment("tagged-post", "Tagged Post", isBlog = true, tags = listOf("kotlin")))
                val response = controller.byTag("kotlin", 1, stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun byCategoryReturns200() =
            runTest {
                repo.addFragment(
                    createTestFragment("cat-post", "Cat Post", isBlog = true, categories = listOf("tech")),
                )
                val response = controller.byCategory("tech", 1, stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun byAuthorReturns200() =
            runTest {
                repo.addFragment(createTestFragment("author-post", "Post", isBlog = true))
                val response = controller.byAuthor("john", 1, stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun archiveYearReturns200() =
            runTest {
                repo.addFragment(
                    createTestFragment(
                        "archive-post",
                        "Archive Post",
                        isBlog = true,
                        date = LocalDateTime.of(2024, 6, 1, 0, 0),
                    ),
                )
                val response = controller.archiveYear("2024", stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun archiveYearMonthReturns200() =
            runTest {
                repo.addFragment(
                    createTestFragment(
                        "archive-post",
                        "Archive Post",
                        isBlog = true,
                        date = LocalDateTime.of(2024, 6, 1, 0, 0),
                    ),
                )
                val response = controller.archiveYearMonth("2024", "06", stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun archiveYearInvalidYearThrows400() =
            runTest {
                try {
                    controller.archiveYear("not-a-year", stubHeaders)
                    throw AssertionError("Expected IllegalArgumentException")
                } catch (e: IllegalArgumentException) {
                    assertTrue(e.message!!.contains("Invalid year"))
                }
            }

        @Test
        fun searchReturns200() =
            runTest {
                val response = controller.search("test", stubHeaders)
                assertEquals(200, response.status.code)
            }

        @Test
        fun relatedPostsReturns200WhenFound() =
            runTest {
                val date = LocalDateTime.of(2024, 1, 15, 10, 0)
                repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
                repo.addFragment(createTestFragment("other-post", "Other Post", isBlog = true, tags = listOf("kotlin")))
                val response = controller.relatedPosts("2024", "01", "test-post")
                assertEquals(200, response.status.code)
            }

        @Test
        fun relatedPostsReturns204WhenNone() =
            runTest {
                val response = controller.relatedPosts("2024", "01", "missing")
                assertEquals(204, response.status.code)
            }

        @Test
        fun rssReturns200() =
            runTest {
                val response = controller.rss()
                assertEquals(200, response.status.code)
                assertTrue(response.body.get().contains("<rss"))
            }

        @Test
        fun feedReturns200() =
            runTest {
                val response = controller.feed()
                assertEquals(200, response.status.code)
            }

        @Test
        fun sitemapReturns200() =
            runTest {
                val response = controller.sitemap()
                assertEquals(200, response.status.code)
                assertTrue(response.body.get().contains("<urlset"))
            }

        @Test
        fun robotsTxtReturns200() =
            runTest {
                val response = controller.robotsTxt()
                assertEquals(200, response.status.code)
                val body = response.body.get()
                assertTrue(body.contains("User-agent: *"))
                assertTrue(body.contains("Sitemap: http://localhost:8080/sitemap.xml"))
            }

        @Test
        fun llmsTxtReturns200() =
            runTest {
                repo.addFragment(
                    createTestFragment(
                        "test-post",
                        "Test Post",
                        isBlog = true,
                        date = LocalDateTime.of(2024, 1, 15, 10, 0),
                    ),
                )
                val response = controller.llmsTxt()
                assertEquals(200, response.status.code)
                assertTrue(response.body.get().contains("# Test Blog"))
            }
    }
}
