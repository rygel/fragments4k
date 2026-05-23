package io.github.rygel.fragments.javalin

import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.lucene.LuceneSearchEngine
import io.github.rygel.fragments.static.StaticPageEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import io.github.rygel.fragments.test.createTestFragment
import io.javalin.Javalin
import io.javalin.testtools.JavalinTest
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import java.nio.file.Files
import java.time.LocalDateTime

class FragmentsJavalinAdapterTest {
    @Nested
    inner class RouteTests {
        private lateinit var repo: InMemoryFragmentRepository
        private lateinit var app: Javalin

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
                app =
                    Javalin.create { config ->
                        config.routes.fragmentsRoutes(
                            engine = engine,
                            renderer = MockTemplateRenderer(),
                            javalinConfig = config,
                        )
                    }
            }

        @Test
        fun homeEndpointReturns200() {
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/").code)
            }
        }

        @Test
        fun homeEndpointWithFragmentsReturns200() {
            repo.addFragment(createTestFragment("home-test", "Home Test"))
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/").code)
            }
        }

        @Test
        fun nonExistentPageReturns404() {
            JavalinTest.test(app) { _, client ->
                assertEquals(404, client.get("/page/non-existent").code)
            }
        }

        @Test
        fun existingPageReturns200() {
            repo.addFragment(createTestFragment("test-page", "Test Page", isBlog = false))
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/page/test-page").code)
            }
        }

        @Test
        fun blogOverviewReturns200() {
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/blog").code)
            }
        }

        @Test
        fun blogOverviewWithPostsReturns200() {
            repo.addFragment(createTestFragment("post-1", "Post 1", isBlog = true))
            repo.addFragment(createTestFragment("post-2", "Post 2", isBlog = true))
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/blog").code)
            }
        }

        @Test
        fun blogPostWithValidPathReturns404WhenMissing() {
            JavalinTest.test(app) { _, client ->
                assertEquals(404, client.get("/blog/2024/01/test-post").code)
            }
        }

        @Test
        fun blogPostWithValidPathReturns200WhenExists() {
            val date = LocalDateTime.of(2024, 1, 15, 10, 0)
            repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/blog/2024/01/test-post").code)
            }
        }

        @Test
        fun blogPaginationReturns200() {
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/blog/page/2").code)
            }
        }

        @Test
        fun blogTagReturns200() {
            repo.addFragment(createTestFragment("tagged-post", "Tagged Post", isBlog = true, tags = listOf("kotlin")))
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/blog/tag/kotlin").code)
            }
        }

        @Test
        fun blogCategoryReturns200() {
            repo.addFragment(
                createTestFragment("categorized-post", "Categorized Post", isBlog = true, categories = listOf("tech")),
            )
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/blog/category/tech").code)
            }
        }

        @Test
        fun blogAuthorReturns200() {
            repo.addFragment(createTestFragment("author-post", "Author Post", isBlog = true))
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/blog/author/john").code)
            }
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
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/blog/archive/2024").code)
            }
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
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/blog/archive/2024/06").code)
            }
        }

        @Test
        fun relatedPostsReturns200WhenFound() {
            val date = LocalDateTime.of(2024, 1, 15, 10, 0)
            repo.addFragment(createTestFragment("test-post", "Test Post", isBlog = true, date = date))
            repo.addFragment(createTestFragment("other-post", "Other Post", isBlog = true, tags = listOf("kotlin")))
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/blog/2024/01/test-post/related").code)
            }
        }

        @Test
        fun relatedPostsReturns204WhenNone() {
            JavalinTest.test(app) { _, client ->
                assertEquals(204, client.get("/blog/2024/01/missing/related").code)
            }
        }

        @Test
        fun searchReturns200() {
            JavalinTest.test(app) { _, client ->
                assertEquals(200, client.get("/search?q=test").code)
            }
        }

        @Test
        fun rssFeedReturns200() {
            JavalinTest.test(app) { _, client ->
                val response = client.get("/rss.xml")
                assertEquals(200, response.code)
                assertEquals("application/rss+xml", response.headers().get("Content-Type")?.first())
            }
        }

        @Test
        fun feedXmlReturns200() {
            JavalinTest.test(app) { _, client ->
                val response = client.get("/feed.xml")
                assertEquals(200, response.code)
                assertEquals("application/rss+xml", response.headers().get("Content-Type")?.first())
            }
        }

        @Test
        fun sitemapReturns200() {
            JavalinTest.test(app) { _, client ->
                val response = client.get("/sitemap.xml")
                assertEquals(200, response.code)
                assertEquals("application/xml", response.headers().get("Content-Type")?.first())
            }
        }

        @Test
        fun robotsTxtReturns200WithCorrectContent() {
            JavalinTest.test(app) { _, client ->
                val response = client.get("/robots.txt")
                assertEquals(200, response.code)
                assertEquals("text/plain", response.headers().get("Content-Type")?.first())
                val body = response.body()!!.string()
                assertTrue(body.contains("User-agent: *"))
                assertTrue(body.contains("Sitemap: http://localhost:8080/sitemap.xml"))
            }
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
            JavalinTest.test(app) { _, client ->
                val response = client.get("/llms.txt")
                assertEquals(200, response.code)
                val body = response.body()!!.string()
                assertTrue(body.contains("# Test Blog"))
                assertTrue(body.contains("> Test Description"))
            }
        }
    }

    @Nested
    @Tag("integration")
    inner class SearchTests {
        private lateinit var repo: InMemoryFragmentRepository
        private lateinit var searchEngine: LuceneSearchEngine
        private lateinit var app: Javalin

        @BeforeEach
        fun setup() =
            runTest {
                repo = InMemoryFragmentRepository()
                val tempIndexPath = Files.createTempDirectory("lucene-test")
                searchEngine = LuceneSearchEngine(repo, tempIndexPath)

                repo.addFragment(
                    createTestFragment("kotlin-post", "Kotlin Programming Guide", isBlog = true, tags = listOf("kotlin")),
                )
                repo.addFragment(createTestFragment("kotlin-1", "Kotlin Basics", isBlog = true))
                repo.addFragment(createTestFragment("kotlin-2", "Kotlin Advanced", isBlog = true))
                repo.addFragment(createTestFragment("kotlin-3", "Kotlin Coroutines", isBlog = true))
                searchEngine.index()

                val engine =
                    FragmentsEngine(
                        staticEngine = StaticPageEngine(repo),
                        blogEngine = BlogEngine(repo),
                        searchEngine = searchEngine,
                        siteTitle = "Test Blog",
                        siteDescription = "Test Description",
                        siteUrl = "http://localhost:8080",
                    )
                app =
                    Javalin.create { config ->
                        config.routes.fragmentsRoutes(
                            engine = engine,
                            renderer = MockTemplateRenderer(),
                            javalinConfig = config,
                        )
                    }
            }

        @AfterEach
        fun tearDown() {
            searchEngine.close()
        }

        @Test
        fun autocompleteReturns200WithResults() {
            JavalinTest.test(app) { _, client ->
                val response = client.get("/api/autocomplete?q=kot")
                assertEquals(200, response.code)
                val body = response.body()!!.string()
                assertTrue(body.contains("["))
                assertTrue(body.contains("]"))
            }
        }

        @Test
        fun autocompleteReturnsEmptyForNoMatch() {
            JavalinTest.test(app) { _, client ->
                val response = client.get("/api/autocomplete?q=zzzzz")
                assertEquals(200, response.code)
                assertTrue(response.body()!!.string().contains("[]"))
            }
        }
    }
}

class MockTemplateRenderer : TemplateRenderer {
    override fun render(
        template: String,
        viewModel: Any,
    ): String = "<html><body>Mock rendered content for $template</body></html>"
}
