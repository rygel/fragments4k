package io.github.rygel.fragments.blog.test

import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentStatus
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class BlogEngineExtendedTest {
    private lateinit var repository: InMemoryFragmentRepository
    private lateinit var engine: BlogEngine

    @BeforeEach
    fun setUp() {
        repository = InMemoryFragmentRepository()
        engine = BlogEngine(repository, pageSize = 10)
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
        template: String = "blog",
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
            template = template,
            status = status,
            tags = tags,
            categories = categories,
            author = author,
            authorIds = authorIds,
        )

    @Test
    fun getByAuthorReturnsPostsMatchingAuthorField() =
        runTest {
            repository.addFragment(blogPost("post-1", author = "alice"))
            repository.addFragment(blogPost("post-2", author = "bob"))
            repository.addFragment(blogPost("post-3", author = "alice"))

            val result = engine.getByAuthor("alice", page = 1)
            assertEquals(2, result.totalItems)
            assertEquals(2, result.items.size)
            assertTrue(result.items.all { it.author == "alice" || it.authorIds.contains("alice") })
        }

    @Test
    fun getByAuthorReturnsPostsMatchingAuthorIds() =
        runTest {
            repository.addFragment(blogPost("post-1", authorIds = listOf("alice-123")))
            repository.addFragment(blogPost("post-2", author = "bob"))

            val result = engine.getByAuthor("alice-123", page = 1)
            assertEquals(1, result.totalItems)
            assertEquals("post-1", result.items[0].slug)
        }

    @Test
    fun getByAuthorReturnsEmptyForUnknownAuthor() =
        runTest {
            repository.addFragment(blogPost("post-1", author = "alice"))

            val result = engine.getByAuthor("unknown", page = 1)
            assertEquals(0, result.totalItems)
            assertTrue(result.items.isEmpty())
        }

    @Test
    fun getByYearReturnsMatchingPosts() =
        runTest {
            repository.addFragment(blogPost("post-2024-a", date = LocalDateTime.of(2024, 3, 10, 10, 0)))
            repository.addFragment(blogPost("post-2024-b", date = LocalDateTime.of(2024, 6, 15, 10, 0)))
            repository.addFragment(blogPost("post-2023", date = LocalDateTime.of(2023, 1, 5, 10, 0)))

            val result = engine.getByYear(2024)
            assertEquals(2, result.size)
            assertTrue(result.all { it.date!!.year == 2024 })
        }

    @Test
    fun getByYearReturnsEmptyForYearWithNoPosts() =
        runTest {
            repository.addFragment(blogPost("post-2024", date = LocalDateTime.of(2024, 3, 10, 10, 0)))

            val result = engine.getByYear(2020)
            assertTrue(result.isEmpty())
        }

    @Test
    fun getByYearMonthReturnsMatchingPosts() =
        runTest {
            repository.addFragment(blogPost("post-mar", date = LocalDateTime.of(2024, 3, 10, 10, 0)))
            repository.addFragment(blogPost("post-mar-2", date = LocalDateTime.of(2024, 3, 20, 10, 0)))
            repository.addFragment(blogPost("post-jun", date = LocalDateTime.of(2024, 6, 15, 10, 0)))

            val result = engine.getByYearMonth(2024, 3)
            assertEquals(2, result.size)
            assertTrue(result.all { it.date!!.year == 2024 && it.date!!.monthValue == 3 })
        }

    @Test
    fun getByYearMonthReturnsEmptyForMismatchedPair() =
        runTest {
            repository.addFragment(blogPost("post-mar", date = LocalDateTime.of(2024, 3, 10, 10, 0)))

            val result = engine.getByYearMonth(2024, 12)
            assertTrue(result.isEmpty())
        }

    @Test
    fun getAllTagsReturnsTagCountsLowercased() =
        runTest {
            repository.addFragment(blogPost("p1", tags = listOf("Kotlin", "JVM")))
            repository.addFragment(blogPost("p2", tags = listOf("kotlin", "Gradle")))

            val tags = engine.getAllTags()
            assertEquals(3, tags.size)
            assertEquals(2, tags["kotlin"])
            assertEquals(1, tags["jvm"])
            assertEquals(1, tags["gradle"])
        }

    @Test
    fun getAllTagsReturnsEmptyForNoPosts() =
        runTest {
            val tags = engine.getAllTags()
            assertTrue(tags.isEmpty())
        }

    @Test
    fun getAllCategoriesReturnsCategoryCountsLowercased() =
        runTest {
            repository.addFragment(blogPost("p1", categories = listOf("Tutorial", "Kotlin")))
            repository.addFragment(blogPost("p2", categories = listOf("tutorial", "Advanced")))

            val categories = engine.getAllCategories()
            assertEquals(3, categories.size)
            assertEquals(2, categories["tutorial"])
            assertEquals(1, categories["kotlin"])
            assertEquals(1, categories["advanced"])
        }

    @Test
    fun getAllCategoriesReturnsEmptyForNoPosts() =
        runTest {
            val categories = engine.getAllCategories()
            assertTrue(categories.isEmpty())
        }

    @Test
    fun getDraftsReturnsOnlyDraftBlogPosts() =
        runTest {
            repository.addFragment(blogPost("published", status = FragmentStatus.PUBLISHED))
            repository.addFragment(blogPost("draft-1", status = FragmentStatus.DRAFT, visible = false))
            repository.addFragment(blogPost("draft-2", status = FragmentStatus.DRAFT, visible = false))
            repository.addFragment(blogPost("draft-static", status = FragmentStatus.DRAFT, visible = false, template = "static"))

            val result = engine.getDrafts(page = 1)
            assertEquals(2, result.totalItems)
            assertTrue(result.items.all { it.status == FragmentStatus.DRAFT })
            assertTrue(result.items.all { it.template in BlogEngine.BLOG_TEMPLATES })
        }

    @Test
    fun getDraftsReturnsEmptyWhenNoDrafts() =
        runTest {
            repository.addFragment(blogPost("published", status = FragmentStatus.PUBLISHED))

            val result = engine.getDrafts(page = 1)
            assertEquals(0, result.totalItems)
            assertTrue(result.items.isEmpty())
        }

    @Test
    fun getPostWithRelationshipsReturnsFragmentAndRelationships() =
        runTest {
            val fragment1 = blogPost("post-1", date = LocalDateTime.of(2024, 3, 10, 10, 0), tags = listOf("kotlin", "jvm"))
            val fragment2 = blogPost("post-2", date = LocalDateTime.of(2024, 3, 15, 10, 0), tags = listOf("kotlin", "gradle"))
            repository.addFragment(fragment1)
            repository.addFragment(fragment2)

            val (fragment, relationships) = engine.getPostWithRelationships("2024", "3", "post-1")
            assertNotNull(fragment)
            assertEquals("post-1", fragment!!.slug)
            assertNotNull(relationships)
        }

    @Test
    fun getPostWithRelationshipsReturnsNullsForMissingPost() =
        runTest {
            val (fragment, relationships) = engine.getPostWithRelationships("2024", "3", "nonexistent")
            assertNull(fragment)
            assertNull(relationships)
        }

    @Test
    fun getOverviewWithIncludeDraftsReturnsAllBlogPosts() =
        runTest {
            repository.addFragment(blogPost("published", status = FragmentStatus.PUBLISHED))
            repository.addFragment(blogPost("draft", status = FragmentStatus.DRAFT, visible = false))

            val result = engine.getOverview(includeDrafts = true, page = 1)
            assertEquals(2, result.totalItems)
        }

    @Test
    fun getByTagIsCaseInsensitive() =
        runTest {
            repository.addFragment(blogPost("post-1", tags = listOf("Kotlin")))
            repository.addFragment(blogPost("post-2", tags = listOf("java")))

            val result = engine.getByTag("KOTLIN", page = 1)
            assertEquals(1, result.totalItems)
            assertEquals("post-1", result.items[0].slug)
        }

    @Test
    fun getByCategoryIsCaseInsensitive() =
        runTest {
            repository.addFragment(blogPost("post-1", categories = listOf("Tutorial")))
            repository.addFragment(blogPost("post-2", categories = listOf("advanced")))

            val result = engine.getByCategory("TUTORIAL", page = 1)
            assertEquals(1, result.totalItems)
            assertEquals("post-1", result.items[0].slug)
        }
}
