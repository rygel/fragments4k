package io.github.rygel.fragments.test

import io.github.rygel.fragments.FragmentError
import io.github.rygel.fragments.FragmentStatus
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class InMemoryFragmentRepositoryTest {
    private lateinit var repo: InMemoryFragmentRepository

    @BeforeEach
    fun setUp() {
        repo = InMemoryFragmentRepository()
    }

    @Test
    fun getAllVisibleExcludesDrafts() {
        runBlocking {
            repo.addFragment(
                createTestFragment("draft-1", "Draft").copy(status = FragmentStatus.DRAFT),
            )
            repo.addFragment(createTestFragment("published-1", "Published"))
            val visible = repo.getAllVisible()
            assertEquals(1, visible.size)
            assertEquals("published-1", visible[0].slug)
        }
    }

    @Test
    fun getAllVisibleExcludesArchived() {
        runBlocking {
            repo.addFragment(
                createTestFragment("archived-1", "Archived").copy(status = FragmentStatus.ARCHIVED),
            )
            repo.addFragment(createTestFragment("published-1", "Published"))
            val visible = repo.getAllVisible()
            assertEquals(1, visible.size)
            assertEquals("published-1", visible[0].slug)
        }
    }

    @Test
    fun getAllVisibleExcludesExpired() {
        runBlocking {
            repo.addFragment(
                createTestFragment("expired-1", "Expired").copy(
                    expiryDate = LocalDateTime.now().minusDays(1),
                ),
            )
            val visible = repo.getAllVisible()
            assertTrue(visible.isEmpty())
        }
    }

    @Test
    fun getAllVisibleIncludesNonExpiredPublished() {
        runBlocking {
            repo.addFragment(
                createTestFragment("pub-1", "Pub").copy(
                    expiryDate = LocalDateTime.now().plusDays(30),
                ),
            )
            val visible = repo.getAllVisible()
            assertEquals(1, visible.size)
            assertEquals("pub-1", visible[0].slug)
        }
    }

    @Test
    fun getAllVisibleExcludesInvisibleFragments() {
        runBlocking {
            repo.addFragment(createTestFragment("hidden-1", "Hidden").copy(visible = false))
            repo.addFragment(createTestFragment("visible-1", "Visible").copy(visible = true))
            val visible = repo.getAllVisible()
            assertEquals(1, visible.size)
            assertEquals("visible-1", visible[0].slug)
        }
    }

    @Test
    fun getAllVisibleSortsByDateDescending() {
        runBlocking {
            val oldDate = LocalDateTime.of(2024, 1, 1, 0, 0)
            val newDate = LocalDateTime.of(2025, 6, 15, 0, 0)
            repo.addFragment(createTestFragment("old-1", "Old", isBlog = true, date = oldDate))
            repo.addFragment(createTestFragment("new-1", "New", isBlog = true, date = newDate))
            val visible = repo.getAllVisible()
            assertEquals(2, visible.size)
            assertEquals("new-1", visible[0].slug)
            assertEquals("old-1", visible[1].slug)
        }
    }

    @Test
    fun getByTagIsCaseInsensitive() {
        runBlocking {
            repo.addFragment(createTestFragment("tag-1", "Tagged", tags = listOf("Kotlin")))
            val found = repo.getByTag("kotlin")
            assertEquals(1, found.size)
            assertEquals("tag-1", found[0].slug)
        }
    }

    @Test
    fun getByCategoryIsCaseInsensitive() {
        runBlocking {
            repo.addFragment(createTestFragment("cat-1", "Categorized", categories = listOf("Tech")))
            val found = repo.getByCategory("tech")
            assertEquals(1, found.size)
            assertEquals("cat-1", found[0].slug)
        }
    }

    @Test
    fun updateFragmentStatusMutatesTheFragment() {
        runBlocking {
            repo.addFragment(
                createTestFragment("draft-1", "Draft").copy(
                    status = FragmentStatus.DRAFT,
                ),
            )
            val result = repo.updateFragmentStatus("draft-1", FragmentStatus.PUBLISHED)
            assertTrue(result.isSuccess)
            assertEquals(FragmentStatus.PUBLISHED, result.getOrThrow().status)
            val fromRepo = repo.getBySlug("draft-1")
            assertNotNull(fromRepo)
            assertEquals(FragmentStatus.PUBLISHED, fromRepo!!.status)
        }
    }

    @Test
    fun updateFragmentStatusRejectsInvalidTransition() {
        runBlocking {
            repo.addFragment(
                createTestFragment("draft-1", "Draft").copy(
                    status = FragmentStatus.DRAFT,
                ),
            )
            val result = repo.updateFragmentStatus("draft-1", FragmentStatus.EXPIRED)
            assertTrue(result.isFailure)
            val error = result.exceptionOrNull()
            assertTrue(error is FragmentError.InvalidTransition)
            assertEquals(FragmentStatus.DRAFT, (error as FragmentError.InvalidTransition).from)
            assertEquals(FragmentStatus.EXPIRED, error.to)
            val fromRepo = repo.getBySlug("draft-1")
            assertNotNull(fromRepo)
            assertEquals(FragmentStatus.DRAFT, fromRepo!!.status)
        }
    }

    @Test
    fun getByAuthorMatchesAuthorIds() {
        runBlocking {
            repo.addFragment(
                createTestFragment("a-1", "Authored").copy(
                    authorIds = listOf("author-1"),
                ),
            )
            val found = repo.getByAuthor("author-1")
            assertEquals(1, found.size)
        }
    }

    @Test
    fun getByAuthorMatchesLegacyAuthorField() {
        runBlocking {
            repo.addFragment(
                createTestFragment("a-2", "Legacy Authored").copy(
                    author = "john",
                ),
            )
            val found = repo.getByAuthor("john")
            assertEquals(1, found.size)
        }
    }

    @Test
    fun getBySlugReturnsNullForUnknown() {
        runBlocking {
            assertNull(repo.getBySlug("does-not-exist"))
        }
    }

    @Test
    fun getByStatusReturnsMatchingFragments() {
        runBlocking {
            repo.addFragment(createTestFragment("draft-1", "Draft").copy(status = FragmentStatus.DRAFT))
            repo.addFragment(createTestFragment("pub-1", "Published"))
            val drafts = repo.getByStatus(FragmentStatus.DRAFT)
            assertEquals(1, drafts.size)
            assertEquals("draft-1", drafts[0].slug)
        }
    }
}
