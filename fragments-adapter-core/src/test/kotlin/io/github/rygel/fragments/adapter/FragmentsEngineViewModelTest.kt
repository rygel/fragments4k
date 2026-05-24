package io.github.rygel.fragments.adapter

import io.github.rygel.fragments.Author
import io.github.rygel.fragments.AuthorViewModel
import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentStatus
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.blog.Page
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

class FragmentsEngineViewModelTest {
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
        tags: List<String> = emptyList(),
        categories: List<String> = emptyList(),
        author: String? = null,
    ): Fragment =
        Fragment(
            slug = slug,
            title = "Post $slug",
            htmlContent = "Content of $slug",
            preview = "Preview of $slug",
            date = LocalDateTime.of(2024, 6, 15, 10, 0),
            publishDate = null,
            frontMatter = emptyMap(),
            visible = true,
            template = "blog_post",
            tags = tags,
            categories = categories,
            author = author,
        )

    private fun aPage(
        items: List<Fragment>,
        currentPage: Int = 1,
        totalPages: Int = 1,
    ) = Page(
        items = items,
        currentPage = currentPage,
        pageSize = 10,
        totalItems = items.size,
        totalPages = totalPages,
        hasNext = currentPage < totalPages,
        hasPrevious = currentPage > 1,
    )

    @Test
    fun createTagViewModelSetsTagAndPagination() =
        runTest {
            blogRepo.addFragment(blogPost("post-1", tags = listOf("kotlin")))
            blogRepo.addFragment(blogPost("post-2", tags = listOf("kotlin")))

            val page = engine.getByTag("kotlin", page = 1)
            val vm = engine.createTagViewModel("kotlin", page, false)

            assertEquals("kotlin", vm.tag)
            assertEquals(2, vm.fragments.size)
            assertEquals(1, vm.currentPage)
            assertFalse(vm.isPartialRender)
            assertTrue(vm.navigationMenu.isNotEmpty())
            assertNotNull(vm.pagination)
            assertNotNull(vm.pagination)
        }

    @Test
    fun createTagViewModelWithHtmx() =
        runTest {
            blogRepo.addFragment(blogPost("post-1", tags = listOf("kotlin")))
            val page = engine.getByTag("kotlin", page = 1)

            val vm = engine.createTagViewModel("kotlin", page, true)
            assertTrue(vm.isPartialRender)
        }

    @Test
    fun createCategoryViewModelSetsCategoryAndPagination() =
        runTest {
            blogRepo.addFragment(blogPost("post-1", categories = listOf("tutorial")))
            blogRepo.addFragment(blogPost("post-2", categories = listOf("tutorial")))

            val page = engine.getByCategory("tutorial", page = 1)
            val vm = engine.createCategoryViewModel("tutorial", page, false)

            assertEquals("tutorial", vm.category)
            assertEquals(2, vm.fragments.size)
            assertTrue(vm.navigationMenu.isNotEmpty())
            assertNotNull(vm.pagination)
        }

    @Test
    fun createCategoryViewModelWithHtmx() =
        runTest {
            blogRepo.addFragment(blogPost("post-1", categories = listOf("tutorial")))
            val page = engine.getByCategory("tutorial", page = 1)

            val vm = engine.createCategoryViewModel("tutorial", page, true)
            assertTrue(vm.isPartialRender)
        }

    @Test
    fun createAuthorPageViewModelSetsAuthorInfo() =
        runTest {
            blogRepo.addFragment(blogPost("post-1", author = "alice"))
            blogRepo.addFragment(blogPost("post-2", author = "alice"))

            val page = engine.getByAuthor("alice", page = 1)
            val author =
                AuthorViewModel(
                    author = Author(id = "alice", name = "Alice Smith", slug = "alice"),
                    postCount = 2,
                )
            val vm = engine.createAuthorPageViewModel("alice", page, author, false)

            assertEquals("alice", vm.authorSlug)
            assertEquals("Alice Smith", vm.authorName)
            assertNotNull(vm.author)
            assertEquals(2, vm.fragments.size)
            assertNotNull(vm.pagination)
        }

    @Test
    fun createAuthorPageViewModelWithoutAuthor() =
        runTest {
            blogRepo.addFragment(blogPost("post-1", author = "alice"))

            val page = engine.getByAuthor("alice", page = 1)
            val vm = engine.createAuthorPageViewModel("alice", page, null, false)

            assertEquals("alice", vm.authorSlug)
            assertNull(vm.authorName)
            assertNull(vm.author)
            assertEquals(1, vm.fragments.size)
        }

    @Test
    fun createArchiveViewModelSetsYearArchive() =
        runTest {
            blogRepo.addFragment(blogPost("post-1"))

            val fragments = engine.getByYear(2024)
            val vm =
                engine.createArchiveViewModel(
                    type = "year",
                    year = "2024",
                    month = null,
                    fragments = fragments,
                    isHtmx = false,
                    yearInt = 2024,
                    monthInt = null,
                )

            assertEquals("year", vm.type)
            assertEquals("2024", vm.year)
            assertNull(vm.month)
            assertEquals("Test Blog", vm.siteTitle)
            assertTrue(vm.fragments.isNotEmpty())
            assertNotNull(vm.archiveYearLinks)
            assertNull(vm.archiveMonthLinks)
            assertNotNull(vm.archiveBreadcrumbs)
        }

    @Test
    fun createArchiveViewModelSetsMonthArchive() =
        runTest {
            blogRepo.addFragment(blogPost("post-1"))

            val fragments = engine.getByYearMonth(2024, 6)
            val vm =
                engine.createArchiveViewModel(
                    type = "month",
                    year = "2024",
                    month = "06",
                    fragments = fragments,
                    isHtmx = false,
                    yearInt = 2024,
                    monthInt = 6,
                )

            assertEquals("month", vm.type)
            assertEquals("2024", vm.year)
            assertEquals("06", vm.month)
            assertNotNull(vm.archiveMonthLinks)
            assertNotNull(vm.archiveBreadcrumbs)
        }

    @Test
    fun createArchiveViewModelWithHtmx() =
        runTest {
            blogRepo.addFragment(blogPost("post-1"))

            val fragments = engine.getByYear(2024)
            val vm =
                engine.createArchiveViewModel(
                    type = "year",
                    year = "2024",
                    month = null,
                    fragments = fragments,
                    isHtmx = true,
                    yearInt = 2024,
                    monthInt = null,
                )

            assertTrue(vm.fragments.first().isPartialRender)
        }
}
