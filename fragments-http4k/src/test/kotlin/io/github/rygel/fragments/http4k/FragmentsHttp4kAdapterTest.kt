package io.github.rygel.fragments.http4k

import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.lucene.LuceneSearchEngine
import io.github.rygel.fragments.static.StaticPageEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import io.github.rygel.fragments.test.createTestFragment
import kotlinx.coroutines.runBlocking
import org.http4k.core.HttpHandler
import org.http4k.core.Method
import org.http4k.core.Request
import org.http4k.core.Status
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.time.LocalDateTime

@Tag("integration")
class FragmentsHttp4kAdapterTest {
    private lateinit var repo: InMemoryFragmentRepository
    private lateinit var searchEngine: LuceneSearchEngine
    private lateinit var handler: HttpHandler

    @BeforeEach
    fun setup() =
        runBlocking {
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

    @Test
    fun homeEndpointReturns200() {
        val response = handler(Request(Method.GET, "/"))
        assertEquals(Status.OK, response.status)
    }

    @Test
    fun homeEndpointWithFragmentsReturns200() {
        repo.addFragment(createTestFragment("home-test", "Home Test"))
        val response = handler(Request(Method.GET, "/"))
        assertEquals(Status.OK, response.status)
    }

    @Test
    fun nonExistentPageReturns404() {
        val response = handler(Request(Method.GET, "/page/non-existent"))
        assertEquals(Status.NOT_FOUND, response.status)
    }

    @Test
    fun existingPageReturns200() {
        repo.addFragment(createTestFragment("test-page", "Test Page", isBlog = false))
        val response = handler(Request(Method.GET, "/page/test-page"))
        assertEquals(Status.OK, response.status)
    }

    @Test
    fun blogOverviewReturns200() {
        val response = handler(Request(Method.GET, "/blog"))
        assertEquals(Status.OK, response.status)
    }

    @Test
    fun blogOverviewWithPostsReturns200() {
        repo.addFragment(createTestFragment("post-1", "Post 1", isBlog = true))
        repo.addFragment(createTestFragment("post-2", "Post 2", isBlog = true))
        val response = handler(Request(Method.GET, "/blog"))
        assertEquals(Status.OK, response.status)
    }

    @Test
    fun blogPostWithValidPathReturns404WhenMissing() {
        val response = handler(Request(Method.GET, "/blog/2024/01/test-post"))
        assertEquals(Status.NOT_FOUND, response.status)
    }

    @Test
    fun blogPostWithValidPathReturns200WhenExists() {
        val date = LocalDateTime.of(2024, 1, 15, 10, 0)
        repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
        val response = handler(Request(Method.GET, "/blog/2024/01/test-post"))
        assertEquals(Status.OK, response.status)
    }

    @Test
    fun blogPaginationReturns200() {
        val response = handler(Request(Method.GET, "/blog/page/2"))
        assertEquals(Status.OK, response.status)
    }

    @Test
    fun blogTagReturns200() {
        repo.addFragment(createTestFragment("tagged-post", "Tagged Post", isBlog = true, tags = listOf("kotlin")))
        val response = handler(Request(Method.GET, "/blog/tag/kotlin"))
        assertEquals(Status.OK, response.status)
    }

    @Test
    fun blogCategoryReturns200() {
        repo.addFragment(createTestFragment("categorized-post", "Categorized Post", isBlog = true, categories = listOf("tech")))
        val response = handler(Request(Method.GET, "/blog/category/tech"))
        assertEquals(Status.OK, response.status)
    }

    @Test
    fun rssFeedReturns200() {
        val response = handler(Request(Method.GET, "/rss.xml"))
        assertEquals(Status.OK, response.status)
        assertEquals("application/rss+xml; charset=utf-8", response.header("Content-Type"))
    }

    @Test
    fun sitemapReturns200() {
        val response = handler(Request(Method.GET, "/sitemap.xml"))
        assertEquals(Status.OK, response.status)
        assertEquals("application/xml; charset=utf-8", response.header("Content-Type"))
    }

    @Test
    fun robotsTxtReturns200WithCorrectContent() {
        val response = handler(Request(Method.GET, "/robots.txt"))
        assertEquals(Status.OK, response.status)
        assertEquals("text/plain; charset=utf-8", response.header("Content-Type"))
        val body = response.bodyString()
        assertTrue(body.contains("User-agent: *"))
        assertTrue(body.contains("Allow: /"))
        assertTrue(body.contains("Sitemap: http://localhost:8080/sitemap.xml"))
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
        assertEquals(Status.OK, response.status)
        assertEquals("text/plain; charset=utf-8", response.header("Content-Type"))
        val body = response.bodyString()
        assertTrue(body.contains("# Test Blog"))
        assertTrue(body.contains("> Test Description"))
    }

    @Test
    fun autocompleteReturns400WithoutQuery() {
        val response = handler(Request(Method.GET, "/api/autocomplete"))
        assertEquals(Status.BAD_REQUEST, response.status)
    }

    @Test
    fun autocompleteReturns200WithJsonContentType() {
        val response = handler(Request(Method.GET, "/api/autocomplete?q=kot"))
        assertEquals(Status.OK, response.status)
        assertEquals("application/json; charset=utf-8", response.header("Content-Type"))
    }

    @Test
    fun autocompleteReturnsJsonArray() {
        val response = handler(Request(Method.GET, "/api/autocomplete?q=kot"))
        assertEquals(Status.OK, response.status)
        val body = response.bodyString()
        assertTrue(body.startsWith("["), "Response should be a JSON array")
        assertTrue(body.endsWith("]"), "Response should be a JSON array")
        assertTrue(body.contains("\"text\":"), "Each suggestion should have a text field")
        assertTrue(body.contains("\"type\":"), "Each suggestion should have a type field")
    }

    @Test
    fun autocompleteReturnsEmptyArrayForNoMatches() {
        val response = handler(Request(Method.GET, "/api/autocomplete?q=zzzzz"))
        assertEquals(Status.OK, response.status)
        assertEquals("[]", response.bodyString())
    }

    @Test
    fun autocompleteRespectsLimitParameter() {
        val response = handler(Request(Method.GET, "/api/autocomplete?q=kotlin&limit=1"))
        assertEquals(Status.OK, response.status)
        val body = response.bodyString()
        assertTrue(body.startsWith("["))
        assertTrue(body.endsWith("]"))
        val count = body.split("\"text\":").size - 1
        assertTrue(count <= 1, "Should return at most 1 suggestion but got $count")
    }

    @Test
    fun htmxRequestReturnsPartialRender() {
        repo.addFragment(createTestFragment("test-page", "Test Page", isBlog = false))
        val response = handler(Request(Method.GET, "/page/test-page").header("HX-Request", "true"))
        assertEquals(Status.OK, response.status)
    }

    // -- Edge case tests -------------------------------------------------------

    @Test
    fun postToGetOnlyRouteReturns405() {
        val response = handler(Request(Method.POST, "/"))
        assertEquals(Status.METHOD_NOT_ALLOWED, response.status)
    }

    @Test
    fun postToExistingPageReturns405() {
        repo.addFragment(createTestFragment("test-page", "Test Page", isBlog = false))
        val response = handler(Request(Method.POST, "/page/test-page"))
        assertEquals(Status.METHOD_NOT_ALLOWED, response.status)
    }

    @Test
    fun pathTraversalInPageSlugReturns404() {
        val response = handler(Request(Method.GET, "/page/../../etc/passwd"))
        assertEquals(Status.NOT_FOUND, response.status)
    }

    @Test
    fun pathTraversalInBlogSlugReturns404() {
        val response = handler(Request(Method.GET, "/blog/2024/01/../../etc/passwd"))
        assertEquals(Status.NOT_FOUND, response.status)
    }

    @Test
    fun emptyPageSlugReturns404() {
        val response = handler(Request(Method.GET, "/page/"))
        assertEquals(Status.NOT_FOUND, response.status)
    }

    @Test
    fun autocompleteWithExcessiveLimitIsClamped() {
        val response = handler(Request(Method.GET, "/api/autocomplete?q=kot&limit=9999"))
        assertEquals(Status.OK, response.status)
        val body = response.bodyString()
        assertTrue(body.startsWith("["))
        assertTrue(body.endsWith("]"))
    }

    @Test
    fun autocompleteWithEmptyQueryReturns400() {
        val response = handler(Request(Method.GET, "/api/autocomplete?q="))
        assertEquals(Status.BAD_REQUEST, response.status)
    }

    @Test
    fun unknownTopLevelPathReturns404() {
        val response = handler(Request(Method.GET, "/unknown"))
        assertEquals(Status.NOT_FOUND, response.status)
    }

    @Test
    fun veryLongPathReturns404() {
        val longPath = "/" + "a".repeat(1000)
        val response = handler(Request(Method.GET, longPath))
        assertEquals(Status.NOT_FOUND, response.status)
    }

    @Test
    fun specialCharactersInPathReturns404() {
        val response = handler(Request(Method.GET, "/page/<script>alert(1)</script>"))
        assertEquals(Status.NOT_FOUND, response.status)
    }

    // -- Security header tests -------------------------------------------------

    @Test
    fun securityHeadersAreSetOnAllRoutes() {
        val routes = listOf("/", "/blog", "/rss.xml", "/sitemap.xml", "/robots.txt", "/llms.txt")
        for (path in routes) {
            val response = handler(Request(Method.GET, path))
            assertEquals("nosniff", response.header("X-Content-Type-Options"), "Missing X-Content-Type-Options on $path")
            assertEquals("DENY", response.header("X-Frame-Options"), "Missing X-Frame-Options on $path")
            assertEquals("strict-origin-when-cross-origin", response.header("Referrer-Policy"), "Missing Referrer-Policy on $path")
            assertTrue(response.header("Content-Security-Policy")?.startsWith("default-src") == true, "Missing CSP on $path")
        }
    }

    @Test
    fun permissionsPolicyHeaderIsSet() {
        val response = handler(Request(Method.GET, "/"))
        val pp = response.header("Permissions-Policy")
        assertTrue(pp?.contains("camera=()") == true, "Permissions-Policy should restrict camera")
        assertTrue(pp?.contains("microphone=()") == true, "Permissions-Policy should restrict microphone")
        assertTrue(pp?.contains("geolocation=()") == true, "Permissions-Policy should restrict geolocation")
    }
}
