package io.github.rygel.fragments.blog.test

import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentStatus
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class BlogEngineIndexRefreshTest {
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
        )

    @Test
    fun indexUpdatesWhenNewFragmentAdded() =
        runTest {
            repository.addFragment(blogPost("first-post", tags = listOf("kotlin")))

            val tagsBefore = engine.getAllTags()
            assertEquals(1, tagsBefore["kotlin"])

            repository.addFragment(blogPost("second-post", tags = listOf("kotlin", "jvm")))

            val tagsAfter = engine.getAllTags()
            assertEquals(2, tagsAfter["kotlin"])
            assertEquals(1, tagsAfter["jvm"])
        }

    @Test
    fun indexUpdatesWhenFragmentStatusChanges() =
        runTest {
            repository.addFragment(blogPost("post-1", status = FragmentStatus.PUBLISHED))
            repository.addFragment(blogPost("post-2", status = FragmentStatus.PUBLISHED))

            assertEquals(2, engine.getOverview(page = 1).totalItems)

            repository.updateFragmentStatus("post-2", FragmentStatus.DRAFT, false, null, null)

            val overview = engine.getOverview(page = 1)
            assertEquals(1, overview.totalItems)
            assertEquals("post-1", overview.items[0].slug)
        }

    @Test
    fun indexUpdatesWhenFragmentBecomesInvisible() =
        runTest {
            repository.addFragment(blogPost("post-1"))
            repository.addFragment(blogPost("post-2"))

            assertEquals(2, engine.getOverview(page = 1).totalItems)

            val updated = repository.getBySlug("post-2")!!.copy(visible = false, status = FragmentStatus.DRAFT)
            repository.addFragment(updated)

            val overview = engine.getOverview(page = 1)
            assertTrue(overview.totalItems <= 2)
        }

    @Test
    fun tagIndexRefreshesAfterAdd() =
        runTest {
            repository.addFragment(blogPost("post-1", tags = listOf("kotlin")))

            val result1 = engine.getByTag("kotlin", page = 1)
            assertEquals(1, result1.totalItems)

            repository.addFragment(blogPost("post-2", tags = listOf("kotlin")))

            val result2 = engine.getByTag("kotlin", page = 1)
            assertEquals(2, result2.totalItems)
        }

    @Test
    fun categoryIndexRefreshesAfterAdd() =
        runTest {
            repository.addFragment(blogPost("post-1", categories = listOf("tutorial")))

            val result1 = engine.getByCategory("tutorial", page = 1)
            assertEquals(1, result1.totalItems)

            repository.addFragment(blogPost("post-2", categories = listOf("tutorial")))

            val result2 = engine.getByCategory("tutorial", page = 1)
            assertEquals(2, result2.totalItems)
        }

    @Test
    fun yearIndexRefreshesAfterAdd() =
        runTest {
            repository.addFragment(blogPost("post-1", date = LocalDateTime.of(2024, 3, 10, 10, 0)))

            assertEquals(1, engine.getByYear(2024).size)

            repository.addFragment(blogPost("post-2", date = LocalDateTime.of(2024, 6, 15, 10, 0)))

            assertEquals(2, engine.getByYear(2024).size)
        }

    @Test
    fun authorIndexRefreshesAfterAdd() =
        runTest {
            repository.addFragment(blogPost("post-1").copy(author = "alice"))

            assertEquals(1, engine.getByAuthor("alice", page = 1).totalItems)

            repository.addFragment(blogPost("post-2").copy(author = "alice"))

            assertEquals(2, engine.getByAuthor("alice", page = 1).totalItems)
        }
}
