package io.github.rygel.fragments.quarkus

import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.static.StaticPageEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import io.github.rygel.fragments.test.createTestFragment
import jakarta.ws.rs.core.Cookie
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.MultivaluedHashMap
import jakarta.ws.rs.core.MultivaluedMap
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.util.Date
import java.util.Locale

class FragmentsQuarkusResourceTest {
    private lateinit var repo: InMemoryFragmentRepository
    private lateinit var resource: FragmentsQuarkusResource
    private lateinit var engine: FragmentsEngine

    private val stubHeaders: HttpHeaders =
        object : HttpHeaders {
            override fun getHeaderString(name: String): String? = null

            override fun getRequestHeader(name: String): MutableList<String> = mutableListOf()

            override fun getAcceptableMediaTypes(): MutableList<MediaType> = mutableListOf()

            override fun getAcceptableLanguages(): MutableList<Locale> = mutableListOf()

            override fun getMediaType(): MediaType? = null

            override fun getLanguage(): Locale? = null

            override fun getCookies(): MutableMap<String, Cookie> = mutableMapOf()

            override fun getDate(): Date? = null

            override fun getLength(): Int = 0

            override fun getRequestHeaders(): MultivaluedMap<String, String> = MultivaluedHashMap()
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
        resource = FragmentsQuarkusResource(engine)
    }

    @Nested
    inner class RouteTests {
        @Test
        fun homeReturns200() =
            runTest {
                val response = resource.home(stubHeaders)
                assertEquals(200, response.status)
            }

        @Test
        fun homeWithFragmentsReturns200() =
            runTest {
                repo.addFragment(createTestFragment("home-test", "Home Test"))
                val response = resource.home(stubHeaders)
                assertEquals(200, response.status)
            }

        @Test
        fun existingPageReturns200() =
            runTest {
                repo.addFragment(createTestFragment("test-page", "Test Page", isBlog = false))
                val response = resource.page("test-page", stubHeaders)
                assertEquals(200, response.status)
            }

        @Test
        fun nonExistentPageThrowsNotFound() =
            runTest {
                try {
                    resource.page("non-existent", stubHeaders)
                    throw AssertionError("Expected FragmentError.NotFound")
                } catch (e: io.github.rygel.fragments.FragmentError.NotFound) {
                    assertTrue(e.message!!.contains("non-existent"))
                }
            }

        @Test
        fun blogOverviewReturns200() =
            runTest {
                val response = resource.blogOverview(null, stubHeaders)
                assertEquals(200, response.status)
            }

        @Test
        fun blogOverviewWithPostsReturns200() =
            runTest {
                repo.addFragment(createTestFragment("post-1", "Post 1", isBlog = true))
                repo.addFragment(createTestFragment("post-2", "Post 2", isBlog = true))
                val response = resource.blogOverview(1, stubHeaders)
                assertEquals(200, response.status)
            }

        @Test
        fun blogPostReturns200WhenExists() =
            runTest {
                val date = LocalDateTime.of(2024, 1, 15, 10, 0)
                repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
                val response = resource.blogPost("2024", "01", "test-post", stubHeaders)
                assertEquals(200, response.status)
            }

        @Test
        fun blogPostThrowsNotFoundWhenMissing() =
            runTest {
                try {
                    resource.blogPost("2024", "01", "missing", stubHeaders)
                    throw AssertionError("Expected FragmentError.NotFound")
                } catch (e: io.github.rygel.fragments.FragmentError.NotFound) {
                    assertTrue(e.message!!.contains("missing"))
                }
            }

        @Test
        fun byTagReturns200() =
            runTest {
                repo.addFragment(createTestFragment("tagged-post", "Tagged Post", isBlog = true, tags = listOf("kotlin")))
                val response = resource.byTag("kotlin", null, stubHeaders)
                assertEquals(200, response.status)
            }

        @Test
        fun byCategoryReturns200() =
            runTest {
                repo.addFragment(
                    createTestFragment("cat-post", "Cat Post", isBlog = true, categories = listOf("tech")),
                )
                val response = resource.byCategory("tech", null, stubHeaders)
                assertEquals(200, response.status)
            }

        @Test
        fun byAuthorReturns200() =
            runTest {
                repo.addFragment(createTestFragment("author-post", "Post", isBlog = true))
                val response = resource.byAuthor("john", null, stubHeaders)
                assertEquals(200, response.status)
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
                val response = resource.archiveYear("2024", stubHeaders)
                assertEquals(200, response.status)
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
                val response = resource.archiveYearMonth("2024", "06", stubHeaders)
                assertEquals(200, response.status)
            }

        @Test
        fun archiveYearInvalidYearThrows400() =
            runTest {
                try {
                    resource.archiveYear("not-a-year", stubHeaders)
                    throw AssertionError("Expected IllegalArgumentException")
                } catch (e: IllegalArgumentException) {
                    assertTrue(e.message!!.contains("Invalid year"))
                }
            }

        @Test
        fun searchReturns200() =
            runTest {
                val response = resource.search("test", stubHeaders)
                assertEquals(200, response.status)
            }

        @Test
        fun searchWithoutQueryThrows400() =
            runTest {
                try {
                    resource.search(null, stubHeaders)
                    throw AssertionError("Expected IllegalArgumentException")
                } catch (e: IllegalArgumentException) {
                    assertTrue(e.message!!.contains("q"))
                }
            }

        @Test
        fun relatedPostsReturns200WhenFound() =
            runTest {
                val date = LocalDateTime.of(2024, 1, 15, 10, 0)
                repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
                repo.addFragment(createTestFragment("other-post", "Other Post", isBlog = true, tags = listOf("kotlin")))
                val response = resource.relatedPosts("2024", "01", "test-post")
                assertEquals(200, response.status)
            }

        @Test
        fun relatedPostsReturns204WhenNone() =
            runTest {
                val response = resource.relatedPosts("2024", "01", "missing")
                assertEquals(204, response.status)
            }

        @Test
        fun rssReturns200() =
            runTest {
                val response = resource.rss()
                assertEquals(200, response.status)
                assertTrue(response.entity.toString().contains("<rss"))
            }

        @Test
        fun feedReturns200() =
            runTest {
                val response = resource.feed()
                assertEquals(200, response.status)
            }

        @Test
        fun sitemapReturns200() =
            runTest {
                val response = resource.sitemap()
                assertEquals(200, response.status)
                assertTrue(response.entity.toString().contains("<urlset"))
            }

        @Test
        fun robotsTxtReturns200() =
            runTest {
                val response = resource.robotsTxt()
                assertEquals(200, response.status)
                val body = response.entity.toString()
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
                val response = resource.llmsTxt()
                assertEquals(200, response.status)
                assertTrue(response.entity.toString().contains("# Test Blog"))
            }
    }
}
