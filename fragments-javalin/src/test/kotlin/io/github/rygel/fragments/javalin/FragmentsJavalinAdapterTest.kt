package io.github.rygel.fragments.javalin

import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import io.github.rygel.fragments.test.createTestFragment
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.lucene.LuceneSearchEngine
import io.github.rygel.fragments.static.StaticPageEngine
import io.javalin.Javalin
import io.javalin.testtools.JavalinTest
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.time.LocalDateTime

@Tag("integration")
class FragmentsJavalinAdapterTest {
    private lateinit var repo: InMemoryFragmentRepository
    private lateinit var searchEngine: LuceneSearchEngine

    @BeforeEach
    fun setup() =
        runBlocking {
            repo = InMemoryFragmentRepository()
            val tempIndexPath = Files.createTempDirectory("lucene-test")
            searchEngine = LuceneSearchEngine(repo, tempIndexPath)
            searchEngine.index()
        }

    private fun createTestApp(
        staticEngine: StaticPageEngine,
        blogEngine: BlogEngine,
    ): Javalin =
        Javalin.create { config ->
            val engine =
                FragmentsEngine(
                    staticEngine = staticEngine,
                    blogEngine = blogEngine,
                    searchEngine = searchEngine,
                )
            config.routes.fragmentsRoutes(
                engine = engine,
                renderer = MockTemplateRenderer(),
                javalinConfig = config,
            )
        }

    @Test
    fun homeEndpointReturns200() {
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            assertEquals(200, client.get("/").code)
        }
    }

    @Test
    fun homeEndpointWithFragmentsReturns200() {
        repo.addFragment(createTestFragment("home-test", "Home Test"))
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            assertEquals(200, client.get("/").code)
        }
    }

    @Test
    fun nonExistentPageReturns404() {
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            assertEquals(404, client.get("/page/non-existent").code)
        }
    }

    @Test
    fun existingPageReturns200() {
        repo.addFragment(createTestFragment("test-page", "Test Page", isBlog = false))
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            assertEquals(200, client.get("/page/test-page").code)
        }
    }

    @Test
    fun blogOverviewReturns200() {
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            assertEquals(200, client.get("/blog").code)
        }
    }

    @Test
    fun blogOverviewWithPostsReturns200() {
        repo.addFragment(createTestFragment("post-1", "Post 1", isBlog = true))
        repo.addFragment(createTestFragment("post-2", "Post 2", isBlog = true))
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            assertEquals(200, client.get("/blog").code)
        }
    }

    @Test
    fun blogPostWithValidPathReturns404WhenMissing() {
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            assertEquals(404, client.get("/blog/2024/01/test-post").code)
        }
    }

    @Test
    fun blogPostWithValidPathReturns200WhenExists() {
        val date = LocalDateTime.of(2024, 1, 15, 10, 0)
        repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            assertEquals(200, client.get("/blog/2024/01/test-post").code)
        }
    }

    @Test
    fun blogPaginationReturns200() {
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            assertEquals(200, client.get("/blog/page/2").code)
        }
    }

    @Test
    fun blogTagReturns200() {
        repo.addFragment(createTestFragment("tagged-post", "Tagged Post", isBlog = true, tags = listOf("kotlin")))
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            assertEquals(200, client.get("/blog/tag/kotlin").code)
        }
    }

    @Test
    fun blogCategoryReturns200() {
        repo.addFragment(createTestFragment("categorized-post", "Categorized Post", isBlog = true, categories = listOf("tech")))
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            assertEquals(200, client.get("/blog/category/tech").code)
        }
    }

    @Test
    fun rssFeedReturns200() {
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            val response = client.get("/rss.xml")
            assertEquals(200, response.code)
            assertEquals("application/rss+xml", response.headers().get("Content-Type")?.first())
        }
    }

    @Test
    fun sitemapReturns200() {
        val app = createTestApp(StaticPageEngine(repo), BlogEngine(repo))
        JavalinTest.test(app) { _, client ->
            val response = client.get("/sitemap.xml")
            assertEquals(200, response.code)
            assertEquals("application/xml", response.headers().get("Content-Type")?.first())
        }
    }
}

class MockTemplateRenderer : TemplateRenderer {
    override fun render(
        template: String,
        viewModel: Any,
    ): String = "<html><body>Mock rendered content for $template</body></html>"
}
