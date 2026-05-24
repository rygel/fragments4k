package io.github.rygel.fragments.adapter

import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentStatus
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.static.StaticPageEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class FragmentsEngineEngineTest {
    private lateinit var staticRepo: InMemoryFragmentRepository
    private lateinit var blogRepo: InMemoryFragmentRepository
    private lateinit var engine: FragmentsEngine

    @BeforeEach
    fun setUp() {
        staticRepo = InMemoryFragmentRepository()
        blogRepo = InMemoryFragmentRepository()
        engine =
            FragmentsEngine(
                staticEngine = StaticPageEngine(staticRepo),
                blogEngine = BlogEngine(blogRepo, pageSize = 10),
                siteUrl = "https://example.com",
                siteTitle = "Test Blog",
                siteDescription = "A test blog",
            )
    }

    private fun blogPost(
        slug: String,
        date: LocalDateTime = LocalDateTime.of(2024, 6, 15, 10, 0),
        tags: List<String> = emptyList(),
        categories: List<String> = emptyList(),
        author: String? = null,
        authorIds: List<String> = emptyList(),
        status: FragmentStatus = FragmentStatus.PUBLISHED,
        visible: Boolean = true,
    ): Fragment =
        Fragment(
            slug = slug,
            title = "Post $slug",
            htmlContent = "Content of $slug",
            preview = "Preview of $slug",
            date = date,
            publishDate = null,
            frontMatter = emptyMap(),
            visible = visible,
            template = "blog_post",
            status = status,
            tags = tags,
            categories = categories,
            author = author,
            authorIds = authorIds,
            resolvedUrl = "/blog/${date.year}/${String.format("%02d", date.monthValue)}/$slug",
        )

    private fun staticPage(slug: String): Fragment =
        Fragment(
            slug = slug,
            title = "Page $slug",
            htmlContent = "Static content $slug",
            preview = "Preview $slug",
            date = null,
            publishDate = null,
            frontMatter = emptyMap(),
            visible = true,
            template = "static",
        )

    @Test
    fun getByAuthorReturnsPostsForValidAuthor() =
        runTest {
            blogRepo.addFragment(blogPost("post-1", author = "alice"))
            blogRepo.addFragment(blogPost("post-2", author = "bob"))

            val result = engine.getByAuthor("alice", page = 1)
            assertEquals(1, result.totalItems)
            assertEquals("post-1", result.items[0].slug)
        }

    @Test
    fun getByAuthorThrowsForInvalidAuthorId() =
        runTest {
            var caught = false
            try {
                engine.getByAuthor("", page = 1)
            } catch (e: Exception) {
                caught = true
            }
            assertTrue(caught)
        }

    @Test
    fun getByYearReturnsPostsForValidYear() =
        runTest {
            blogRepo.addFragment(blogPost("post-2024-a", date = LocalDateTime.of(2024, 3, 10, 10, 0)))
            blogRepo.addFragment(blogPost("post-2024-b", date = LocalDateTime.of(2024, 6, 15, 10, 0)))
            blogRepo.addFragment(blogPost("post-2023", date = LocalDateTime.of(2023, 1, 5, 10, 0)))

            val result = engine.getByYear(2024)
            assertEquals(2, result.size)
        }

    @Test
    fun getByYearRejectsInvalidYear() =
        runTest {
            var caught = false
            try {
                engine.getByYear(1800)
            } catch (e: Exception) {
                caught = true
            }
            assertTrue(caught)
        }

    @Test
    fun getByYearMonthReturnsPostsForValidPair() =
        runTest {
            blogRepo.addFragment(blogPost("post-mar", date = LocalDateTime.of(2024, 3, 10, 10, 0)))
            blogRepo.addFragment(blogPost("post-jun", date = LocalDateTime.of(2024, 6, 15, 10, 0)))

            val result = engine.getByYearMonth(2024, 3)
            assertEquals(1, result.size)
            assertEquals("post-mar", result[0].slug)
        }

    @Test
    fun getByYearMonthRejectsInvalidMonth() =
        runTest {
            var caught = false
            try {
                engine.getByYearMonth(2024, 13)
            } catch (e: Exception) {
                caught = true
            }
            assertTrue(caught)
        }

    @Test
    fun getAllTagsReturnsTagsFromBlogEngine() =
        runTest {
            blogRepo.addFragment(blogPost("p1", tags = listOf("kotlin", "jvm")))
            blogRepo.addFragment(blogPost("p2", tags = listOf("kotlin")))

            val tags = engine.getAllTags()
            assertEquals(2, tags["kotlin"])
            assertEquals(1, tags["jvm"])
        }

    @Test
    fun getAllCategoriesReturnsCategoriesFromBlogEngine() =
        runTest {
            blogRepo.addFragment(blogPost("p1", categories = listOf("tutorial")))
            blogRepo.addFragment(blogPost("p2", categories = listOf("tutorial", "advanced")))

            val categories = engine.getAllCategories()
            assertEquals(2, categories["tutorial"])
            assertEquals(1, categories["advanced"])
        }

    @Test
    fun getBlogPostWithRelationshipsReturnsFragmentAndRelationships() =
        runTest {
            blogRepo.addFragment(blogPost("my-post", date = LocalDateTime.of(2024, 3, 10, 10, 0), tags = listOf("kotlin")))
            blogRepo.addFragment(blogPost("other-post", date = LocalDateTime.of(2024, 3, 15, 10, 0), tags = listOf("kotlin")))

            val (fragment, relationships) = engine.getBlogPostWithRelationships("2024", "3", "my-post")
            assertNotNull(fragment)
            assertEquals("my-post", fragment!!.slug)
        }

    @Test
    fun getBlogPostWithRelationshipsReturnsNullForMissingPost() =
        runTest {
            val (fragment, relationships) = engine.getBlogPostWithRelationships("2024", "3", "nonexistent")
            assertNull(fragment)
        }

    @Test
    fun getBlogPostWithRelationshipsRejectsInvalidSlug() =
        runTest {
            var caught = false
            try {
                engine.getBlogPostWithRelationships("2024", "3", "")
            } catch (e: Exception) {
                caught = true
            }
            assertTrue(caught)
        }

    @Test
    fun getRelatedPostsFragmentReturnsHtmlForPostWithRelated() =
        runTest {
            blogRepo.addFragment(blogPost("main-post", date = LocalDateTime.of(2024, 3, 10, 10, 0), tags = listOf("kotlin")))
            blogRepo.addFragment(blogPost("related-post", date = LocalDateTime.of(2024, 3, 15, 10, 0), tags = listOf("kotlin")))

            val html = engine.getRelatedPostsFragment("2024", "3", "main-post")
            assertNotNull(html)
            assertTrue(html!!.contains("<h3>Related Posts</h3>"))
            assertTrue(html.contains("<li>"))
            assertTrue(html.contains("related-post"))
        }

    @Test
    fun getRelatedPostsFragmentReturnsNullWhenNoRelated() =
        runTest {
            blogRepo.addFragment(blogPost("solo-post", date = LocalDateTime.of(2024, 3, 10, 10, 0), tags = listOf("unique-tag")))

            val html = engine.getRelatedPostsFragment("2024", "3", "solo-post")
            assertNull(html)
        }

    @Test
    fun getRelatedPostsFragmentReturnsNullForMissingPost() =
        runTest {
            val html = engine.getRelatedPostsFragment("2024", "3", "nonexistent")
            assertNull(html)
        }

    @Test
    fun getRelatedPostsFragmentEscapesHtmlInOutput() =
        runTest {
            blogRepo.addFragment(
                blogPost(
                    "main-post",
                    date = LocalDateTime.of(2024, 3, 10, 10, 0),
                    tags = listOf("kotlin"),
                ),
            )
            blogRepo.addFragment(
                blogPost(
                    "related-post",
                    date = LocalDateTime.of(2024, 3, 15, 10, 0),
                    tags = listOf("kotlin"),
                ).copy(title = "Post with <script>alert('xss')</script>"),
            )

            val html = engine.getRelatedPostsFragment("2024", "3", "main-post")
            assertNotNull(html)
            assertFalse(html!!.contains("<script>"))
            assertTrue(html.contains("&lt;script&gt;"))
        }

    @Test
    fun getAuthorReturnsNullWhenNoAuthorRepository() =
        runTest {
            val result = engine.getAuthor("alice")
            assertNull(result)
        }

    @Test
    fun getAuthorReturnsNullForInvalidSlug() =
        runTest {
            val result = engine.getAuthor("")
            assertNull(result)
        }

    @Test
    fun collectResolvedFragmentsReturnsAllVisibleContent() =
        runTest {
            staticRepo.addFragment(staticPage("about"))
            blogRepo.addFragment(blogPost("hello-world"))

            val fragments = engine.collectResolvedFragments()
            assertEquals(2, fragments.size)
            val slugs = fragments.map { it.slug }.toSet()
            assertTrue(slugs.contains("about"))
            assertTrue(slugs.contains("hello-world"))
        }

    @Test
    fun collectResolvedFragmentsDeduplicatesBySlug() =
        runTest {
            staticRepo.addFragment(staticPage("shared-slug"))
            blogRepo.addFragment(blogPost("shared-slug"))

            val fragments = engine.collectResolvedFragments()
            assertEquals(1, fragments.size)
        }

    @Test
    fun generateAllFeedsReturnsFeedOutput() =
        runTest {
            blogRepo.addFragment(blogPost("hello-world"))

            val output = engine.generateAllFeeds()
            assertNotNull(output)
            assertTrue(output.rssXml.isNotEmpty())
            assertTrue(output.sitemapXml.isNotEmpty())
            assertTrue(output.llmsTxt.isNotEmpty())
        }

    @Test
    fun generateAllFeedsUsesCachingOnSecondCall() =
        runTest {
            blogRepo.addFragment(blogPost("hello-world"))

            val first = engine.generateAllFeeds()
            val second = engine.generateAllFeeds()
            assertEquals(first, second)
        }

    @Test
    fun generateRssFeedReturnsXml() =
        runTest {
            blogRepo.addFragment(blogPost("hello-world"))

            val rss = engine.generateRssFeed()
            assertTrue(rss.contains("<rss"))
            assertTrue(rss.contains("hello-world"))
        }

    @Test
    fun generateSitemapReturnsXml() =
        runTest {
            blogRepo.addFragment(blogPost("hello-world"))

            val sitemap = engine.generateSitemap()
            assertTrue(sitemap.contains("<urlset"))
            assertTrue(sitemap.contains("hello-world"))
        }

    @Test
    fun generateLlmsTxtReturnsText() =
        runTest {
            blogRepo.addFragment(blogPost("hello-world"))

            val llms = engine.generateLlmsTxt()
            assertTrue(llms.contains("Test Blog"))
            assertTrue(llms.contains("hello-world"))
        }

    @Test
    fun getHomeReturnsStaticPages() =
        runTest {
            staticRepo.addFragment(staticPage("about"))
            staticRepo.addFragment(staticPage("contact"))

            val pages = engine.getHome()
            assertEquals(2, pages.size)
        }

    @Test
    fun getPageReturnsStaticPageBySlug() =
        runTest {
            staticRepo.addFragment(staticPage("about"))

            val page = engine.getPage("about")
            assertNotNull(page)
            assertEquals("about", page!!.slug)
        }

    @Test
    fun getPageReturnsNullForMissingPage() =
        runTest {
            val page = engine.getPage("nonexistent")
            assertNull(page)
        }

    @Test
    fun getPageRejectsInvalidSlug() =
        runTest {
            var caught = false
            try {
                engine.getPage("")
            } catch (e: Exception) {
                caught = true
            }
            assertTrue(caught)
        }

    @Test
    fun getBlogPostReturnsPostForValidSlug() =
        runTest {
            blogRepo.addFragment(blogPost("my-post", date = LocalDateTime.of(2024, 3, 10, 10, 0)))

            val post = engine.getBlogPost("2024", "3", "my-post")
            assertNotNull(post)
            assertEquals("my-post", post!!.slug)
        }

    @Test
    fun getBlogPostReturnsNullForMissingPost() =
        runTest {
            val post = engine.getBlogPost("2024", "3", "nonexistent")
            assertNull(post)
        }

    @Test
    fun getBlogOverviewReturnsPaginatedPosts() =
        runTest {
            for (i in 1..5) {
                blogRepo.addFragment(blogPost("post-$i", date = LocalDateTime.of(2024, 6, i, 10, 0)))
            }

            val page = engine.getBlogOverview(page = 1)
            assertEquals(5, page.totalItems)
            assertEquals(5, page.items.size)
        }

    @Test
    fun getByTagReturnsMatchingPosts() =
        runTest {
            blogRepo.addFragment(blogPost("kotlin-post", tags = listOf("kotlin")))
            blogRepo.addFragment(blogPost("java-post", tags = listOf("java")))

            val page = engine.getByTag("kotlin", page = 1)
            assertEquals(1, page.totalItems)
            assertEquals("kotlin-post", page.items[0].slug)
        }

    @Test
    fun getByCategoryReturnsMatchingPosts() =
        runTest {
            blogRepo.addFragment(blogPost("tutorial-post", categories = listOf("tutorial")))
            blogRepo.addFragment(blogPost("advanced-post", categories = listOf("advanced")))

            val page = engine.getByCategory("tutorial", page = 1)
            assertEquals(1, page.totalItems)
            assertEquals("tutorial-post", page.items[0].slug)
        }
}
