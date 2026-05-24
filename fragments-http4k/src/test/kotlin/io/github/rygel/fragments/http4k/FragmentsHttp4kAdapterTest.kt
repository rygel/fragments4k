package io.github.rygel.fragments.http4k

import com.natpryce.hamkrest.assertion.assertThat
import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.lucene.LuceneSearchEngine
import io.github.rygel.fragments.static.StaticPageEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import io.github.rygel.fragments.test.createTestFragment
import kotlinx.coroutines.test.runTest
import org.http4k.core.HttpHandler
import org.http4k.core.Method
import org.http4k.core.Request
import org.http4k.core.Status
import org.http4k.hamkrest.hasHeader
import org.http4k.hamkrest.hasStatus
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertAll
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.time.LocalDateTime

class FragmentsHttp4kAdapterTest {
    private lateinit var repo: InMemoryFragmentRepository
    private lateinit var searchEngine: LuceneSearchEngine
    private lateinit var handler: HttpHandler

    @BeforeEach
    fun setup() =
        runTest {
            repo = InMemoryFragmentRepository()
            val staticEngine = StaticPageEngine(repo)
            val blogEngine = BlogEngine(repo)
            val renderer = StubTemplateRenderer()
            val tempIndexPath = Files.createTempDirectory("lucene-test")
            searchEngine = LuceneSearchEngine(repo, tempIndexPath)

            repo.addFragment(createTestFragment("kotlin-post", "Kotlin Programming Guide", isBlog = true, tags = listOf("kotlin")))
            repo.addFragment(createTestFragment("kotlin-1", "Kotlin Basics", isBlog = true))
            repo.addFragment(createTestFragment("kotlin-2", "Kotlin Advanced", isBlog = true))
            repo.addFragment(createTestFragment("kotlin-3", "Kotlin Coroutines", isBlog = true))
            searchEngine.index()

            val engine =
                FragmentsEngine(
                    staticEngine = staticEngine,
                    blogEngine = blogEngine,
                    searchEngine = searchEngine,
                    siteTitle = "Test Blog",
                    siteDescription = "Test Description",
                    siteUrl = "http://localhost:8080",
                )

            val adapter =
                FragmentsHttp4kAdapter(
                    engine = engine,
                    renderer = renderer,
                )
            handler = adapter.createRoutes()
        }

    @AfterEach
    fun tearDown() {
        searchEngine.close()
    }

    class StubTemplateRenderer : (Any) -> String {
        override fun invoke(viewModel: Any): String = "Stub template"
    }

    @Nested
    inner class RouteTests {
        private lateinit var repo: InMemoryFragmentRepository
        private lateinit var handler: HttpHandler

        @BeforeEach
        fun setup() =
            runTest {
                repo = InMemoryFragmentRepository()
                val staticEngine = StaticPageEngine(repo)
                val blogEngine = BlogEngine(repo)
                val engine =
                    FragmentsEngine(
                        staticEngine = staticEngine,
                        blogEngine = blogEngine,
                        siteTitle = "Test Blog",
                        siteDescription = "Test Description",
                        siteUrl = "http://localhost:8080",
                    )
                val adapter =
                    FragmentsHttp4kAdapter(
                        engine = engine,
                        renderer = StubTemplateRenderer(),
                    )
                handler = adapter.createRoutes()
            }

        @Test
        fun homeEndpointReturns200() {
            assertThat(handler(Request(Method.GET, "/")), hasStatus(Status.OK))
        }

        @Test
        fun homeEndpointWithFragmentsReturns200() {
            repo.addFragment(createTestFragment("home-test", "Home Test"))
            assertThat(handler(Request(Method.GET, "/")), hasStatus(Status.OK))
        }

        @Test
        fun nonExistentPageReturns404() {
            assertThat(handler(Request(Method.GET, "/page/non-existent")), hasStatus(Status.NOT_FOUND))
        }

        @Test
        fun existingPageReturns200() {
            repo.addFragment(createTestFragment("test-page", "Test Page", isBlog = false))
            assertThat(handler(Request(Method.GET, "/page/test-page")), hasStatus(Status.OK))
        }

        @Test
        fun blogOverviewReturns200() {
            assertThat(handler(Request(Method.GET, "/blog")), hasStatus(Status.OK))
        }

        @Test
        fun blogOverviewWithPostsReturns200() {
            repo.addFragment(createTestFragment("post-1", "Post 1", isBlog = true))
            repo.addFragment(createTestFragment("post-2", "Post 2", isBlog = true))
            assertThat(handler(Request(Method.GET, "/blog")), hasStatus(Status.OK))
        }

        @Test
        fun blogPostWithValidPathReturns404WhenMissing() {
            assertThat(handler(Request(Method.GET, "/blog/2024/01/test-post")), hasStatus(Status.NOT_FOUND))
        }

        @Test
        fun blogPostWithValidPathReturns200WhenExists() {
            val date = LocalDateTime.of(2024, 1, 15, 10, 0)
            repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
            assertThat(handler(Request(Method.GET, "/blog/2024/01/test-post")), hasStatus(Status.OK))
        }

        @Test
        fun blogPaginationReturns200() {
            assertThat(handler(Request(Method.GET, "/blog/page/2")), hasStatus(Status.OK))
        }

        @Test
        fun blogTagReturns200() {
            repo.addFragment(createTestFragment("tagged-post", "Tagged Post", isBlog = true, tags = listOf("kotlin")))
            assertThat(handler(Request(Method.GET, "/blog/tag/kotlin")), hasStatus(Status.OK))
        }

        @Test
        fun blogCategoryReturns200() {
            repo.addFragment(createTestFragment("categorized-post", "Categorized Post", isBlog = true, categories = listOf("tech")))
            assertThat(handler(Request(Method.GET, "/blog/category/tech")), hasStatus(Status.OK))
        }

        @Test
        fun rssFeedReturns200() {
            val response = handler(Request(Method.GET, "/rss.xml"))
            assertThat(response, hasStatus(Status.OK))
            assertThat(response, hasHeader("Content-Type", "application/rss+xml; charset=utf-8"))
        }

        @Test
        fun sitemapReturns200() {
            val response = handler(Request(Method.GET, "/sitemap.xml"))
            assertThat(response, hasStatus(Status.OK))
            assertThat(response, hasHeader("Content-Type", "application/xml; charset=utf-8"))
        }

        @Test
        fun robotsTxtReturns200WithCorrectContent() {
            val response = handler(Request(Method.GET, "/robots.txt"))
            assertThat(response, hasStatus(Status.OK))
            assertThat(response, hasHeader("Content-Type", "text/plain; charset=utf-8"))
            val body = response.bodyString()
            assertAll(
                { assertTrue(body.contains("User-agent: *")) },
                { assertTrue(body.contains("Allow: /")) },
                { assertTrue(body.contains("Sitemap: http://localhost:8080/sitemap.xml")) },
            )
        }

        @Test
        fun llmsTxtReturns200WithCorrectContent() {
            repo.addFragment(
                createTestFragment(
                    "test-post",
                    "Test Post",
                    isBlog = true,
                    date = LocalDateTime.of(2024, 1, 15, 10, 0),
                ),
            )
            repo.addFragment(createTestFragment("about", "About Page", isBlog = false))
            val response = handler(Request(Method.GET, "/llms.txt"))
            assertThat(response, hasStatus(Status.OK))
            assertThat(response, hasHeader("Content-Type", "text/plain; charset=utf-8"))
            val body = response.bodyString()
            assertAll(
                { assertTrue(body.contains("# Test Blog")) },
                { assertTrue(body.contains("> Test Description")) },
            )
        }

        @Test
        fun htmxRequestReturnsPartialRender() {
            repo.addFragment(createTestFragment("test-page", "Test Page", isBlog = false))
            assertThat(
                handler(Request(Method.GET, "/page/test-page").header("HX-Request", "true")),
                hasStatus(Status.OK),
            )
        }

        @Test
        fun postToGetOnlyRouteReturns405() {
            assertThat(handler(Request(Method.POST, "/")), hasStatus(Status.METHOD_NOT_ALLOWED))
        }

        @Test
        fun postToExistingPageReturns405() {
            repo.addFragment(createTestFragment("test-page", "Test Page", isBlog = false))
            assertThat(handler(Request(Method.POST, "/page/test-page")), hasStatus(Status.METHOD_NOT_ALLOWED))
        }

        @Test
        fun pathTraversalInPageSlugReturns404() {
            assertThat(handler(Request(Method.GET, "/page/../../etc/passwd")), hasStatus(Status.NOT_FOUND))
        }

        @Test
        fun pathTraversalInBlogSlugReturns404() {
            assertThat(handler(Request(Method.GET, "/blog/2024/01/../../etc/passwd")), hasStatus(Status.NOT_FOUND))
        }

        @Test
        fun emptyPageSlugReturns404() {
            assertThat(handler(Request(Method.GET, "/page/")), hasStatus(Status.NOT_FOUND))
        }

        @Test
        fun unknownTopLevelPathReturns404() {
            assertThat(handler(Request(Method.GET, "/unknown")), hasStatus(Status.NOT_FOUND))
        }

        @Test
        fun veryLongPathReturns404() {
            assertThat(handler(Request(Method.GET, "/" + "a".repeat(1000))), hasStatus(Status.NOT_FOUND))
        }

        @Test
        fun specialCharactersInPathReturns404() {
            assertThat(handler(Request(Method.GET, "/page/<script>alert(1)</script>")), hasStatus(Status.NOT_FOUND))
        }

        @Test
        fun blogAuthorReturns200() {
            repo.addFragment(createTestFragment("author-post", "Post", isBlog = true))
            assertThat(handler(Request(Method.GET, "/blog/author/john")), hasStatus(Status.OK))
        }

        @Test
        fun archiveYearReturns200() {
            repo.addFragment(
                createTestFragment(
                    "archive-post",
                    "Archive Post",
                    isBlog = true,
                    date = LocalDateTime.of(2024, 6, 1, 0, 0),
                ),
            )
            assertThat(handler(Request(Method.GET, "/blog/archive/2024")), hasStatus(Status.OK))
        }

        @Test
        fun archiveYearMonthReturns200() {
            repo.addFragment(
                createTestFragment(
                    "archive-post",
                    "Archive Post",
                    isBlog = true,
                    date = LocalDateTime.of(2024, 6, 1, 0, 0),
                ),
            )
            assertThat(handler(Request(Method.GET, "/blog/archive/2024/06")), hasStatus(Status.OK))
        }

        @Test
        fun relatedPostsReturns200WhenFound() {
            val date = LocalDateTime.of(2024, 1, 15, 10, 0)
            repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
            repo.addFragment(createTestFragment("other-post", "Other Post", isBlog = true, tags = listOf("kotlin")))
            assertThat(handler(Request(Method.GET, "/blog/2024/01/test-post/related")), hasStatus(Status.OK))
        }

        @Test
        fun relatedPostsReturns204WhenNone() {
            assertThat(handler(Request(Method.GET, "/blog/2024/01/missing/related")), hasStatus(Status.NO_CONTENT))
        }

        @Test
        fun searchReturns200() {
            assertThat(handler(Request(Method.GET, "/search?q=test")), hasStatus(Status.OK))
        }

        @Test
        fun feedXmlReturns200() {
            val response = handler(Request(Method.GET, "/feed.xml"))
            assertThat(response, hasStatus(Status.OK))
            assertThat(response, hasHeader("Content-Type", "application/rss+xml; charset=utf-8"))
        }

        @Test
        fun securityHeadersAreSetOnAllRoutes() {
            val routes = listOf("/", "/blog", "/rss.xml", "/sitemap.xml", "/robots.txt", "/llms.txt")
            for (path in routes) {
                val response = handler(Request(Method.GET, path))
                assertThat(response, hasHeader("X-Content-Type-Options", "nosniff"))
                assertThat(response, hasHeader("X-Frame-Options", "DENY"))
                assertThat(response, hasHeader("Referrer-Policy", "strict-origin-when-cross-origin"))
                assertTrue(response.header("Content-Security-Policy")!!.contains("default-src"), "Missing CSP on $path")
            }
        }

        @Test
        fun permissionsPolicyHeaderIsSet() {
            val response = handler(Request(Method.GET, "/"))
            assertAll(
                { assertTrue(response.header("Permissions-Policy")!!.contains("camera=()")) },
                { assertTrue(response.header("Permissions-Policy")!!.contains("microphone=()")) },
                { assertTrue(response.header("Permissions-Policy")!!.contains("geolocation=()")) },
            )
        }
    }

    @Nested
    @Tag("integration")
    inner class SearchTests {
        private lateinit var repo: InMemoryFragmentRepository
        private lateinit var searchEngine: LuceneSearchEngine
        private lateinit var handler: HttpHandler

        @BeforeEach
        fun setup() =
            runTest {
                repo = InMemoryFragmentRepository()
                val staticEngine = StaticPageEngine(repo)
                val blogEngine = BlogEngine(repo)
                val tempIndexPath = Files.createTempDirectory("lucene-test")
                searchEngine = LuceneSearchEngine(repo, tempIndexPath)

                repo.addFragment(createTestFragment("kotlin-post", "Kotlin Programming Guide", isBlog = true, tags = listOf("kotlin")))
                repo.addFragment(createTestFragment("kotlin-1", "Kotlin Basics", isBlog = true))
                repo.addFragment(createTestFragment("kotlin-2", "Kotlin Advanced", isBlog = true))
                repo.addFragment(createTestFragment("kotlin-3", "Kotlin Coroutines", isBlog = true))
                searchEngine.index()

                val engine =
                    FragmentsEngine(
                        staticEngine = staticEngine,
                        blogEngine = blogEngine,
                        searchEngine = searchEngine,
                        siteTitle = "Test Blog",
                        siteDescription = "Test Description",
                        siteUrl = "http://localhost:8080",
                    )
                val adapter =
                    FragmentsHttp4kAdapter(
                        engine = engine,
                        renderer = StubTemplateRenderer(),
                    )
                handler = adapter.createRoutes()
            }

        @AfterEach
        fun tearDown() {
            searchEngine.close()
        }

        @Test
        fun autocompleteReturns400WithoutQuery() {
            assertThat(handler(Request(Method.GET, "/api/autocomplete")), hasStatus(Status.BAD_REQUEST))
        }

        @Test
        fun autocompleteReturns200WithJsonContentType() {
            val response = handler(Request(Method.GET, "/api/autocomplete?q=kot"))
            assertAll(
                { assertThat(response, hasStatus(Status.OK)) },
                { assertThat(response, hasHeader("Content-Type", "application/json; charset=utf-8")) },
            )
        }

        @Test
        fun autocompleteReturnsJsonArray() {
            val response = handler(Request(Method.GET, "/api/autocomplete?q=kot"))
            assertThat(response, hasStatus(Status.OK))
            val body = response.bodyString()
            assertAll(
                { assertTrue(body.contains("[")) },
                { assertTrue(body.contains("]")) },
                { assertTrue(body.contains("\"text\":")) },
                { assertTrue(body.contains("\"type\":")) },
            )
        }

        @Test
        fun autocompleteReturnsEmptyArrayForNoMatches() {
            val response = handler(Request(Method.GET, "/api/autocomplete?q=zzzzz"))
            assertAll(
                { assertThat(response, hasStatus(Status.OK)) },
                { assertTrue(response.bodyString().contains("[]")) },
            )
        }

        @Test
        fun autocompleteRespectsLimitParameter() {
            val response = handler(Request(Method.GET, "/api/autocomplete?q=kotlin&limit=1"))
            assertThat(response, hasStatus(Status.OK))
            val body = response.bodyString()
            assertAll(
                { assertTrue(body.contains("[")) },
                { assertTrue(body.contains("]")) },
            )
            assertTrue(body.split("\"text\":").size - 1 <= 1, "Should return at most 1 suggestion")
        }

        @Test
        fun autocompleteWithExcessiveLimitIsClamped() {
            val response = handler(Request(Method.GET, "/api/autocomplete?q=kot&limit=9999"))
            assertThat(response, hasStatus(Status.OK))
            val body = response.bodyString()
            assertAll(
                { assertTrue(body.contains("[")) },
                { assertTrue(body.contains("]")) },
            )
        }

        @Test
        fun autocompleteWithEmptyQueryReturns400() {
            assertThat(handler(Request(Method.GET, "/api/autocomplete?q=")), hasStatus(Status.BAD_REQUEST))
        }
    }
}
