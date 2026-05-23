package io.github.rygel.fragments

import io.github.rygel.fragments.test.InMemoryFragmentRepository
import io.mockk.coVerify
import io.mockk.spyk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneOffset

class ScheduledPublicationJobTest {
    private val now = LocalDateTime.now(ZoneOffset.UTC)

    private fun scheduledFragment(
        slug: String,
        publishDate: LocalDateTime,
    ) = Fragment(
        title = "Test $slug",
        slug = slug,
        date = now,
        status = FragmentStatus.SCHEDULED,
        publishDate = publishDate,
        expiryDate = null,
        preview = "preview",
        htmlContent = "<p>content</p>",
        frontMatter = emptyMap(),
        visible = true,
        template = "default",
        categories = emptyList(),
        tags = emptyList(),
        order = 1,
        language = "en",
        languages = emptyMap(),
        author = "Author",
        authorIds = emptyList(),
        seriesSlug = null,
        seriesPart = null,
        seriesTitle = null,
        statusChangeHistory = emptyList(),
    )

    @Test
    fun testEmptyScheduledListReturnsEmptyResult() =
        runTest {
            val repository = InMemoryFragmentRepository()
            val job = DefaultScheduledPublicationJob(repository)

            val result = job.execute(now)

            assertEquals(0, result.published)
            assertEquals(0, result.failed)
            assertEquals(0, result.skipped)
            assertEquals(0, result.total)
            assertTrue(result.success)
        }

    @Test
    fun testSuccessfulPublications() =
        runTest {
            val repository = InMemoryFragmentRepository()
            repository.addFragment(scheduledFragment("post-1", now.minusHours(1)))
            repository.addFragment(scheduledFragment("post-2", now.minusMinutes(30)))
            repository.addFragment(scheduledFragment("post-3", now))
            val job = DefaultScheduledPublicationJob(repository)

            val result = job.execute(now)

            assertEquals(3, result.published)
            assertEquals(0, result.failed)
            assertTrue(result.success)
            assertEquals(3, result.total)
        }

    @Test
    fun testOnlyDueFragmentsArePublished() =
        runTest {
            val repository = InMemoryFragmentRepository()
            repository.addFragment(scheduledFragment("due-now", now))
            repository.addFragment(scheduledFragment("due-past", now.minusHours(1)))
            repository.addFragment(scheduledFragment("not-yet-due", now.plusHours(1)))
            val job = DefaultScheduledPublicationJob(repository)

            val result = job.execute(now)

            assertEquals(2, result.published)
            assertEquals(2, result.total)
        }

    @Test
    fun testListenerOnBeforePublicationsCalled() =
        runTest {
            val repository = InMemoryFragmentRepository()
            val fragment = scheduledFragment("post-1", now.minusHours(1))
            repository.addFragment(fragment)
            val listener =
                spyk(
                    object : ScheduledPublicationListener {
                        override suspend fun onBeforePublications(fragments: List<Fragment>) {}

                        override suspend fun onAfterPublications(result: ScheduledPublicationResult) {}

                        override suspend fun onPublicationError(
                            fragment: Fragment,
                            error: Throwable,
                        ) {}
                    },
                )
            val job = DefaultScheduledPublicationJob(repository, listOf(listener))

            job.execute(now)

            coVerify { listener.onBeforePublications(any()) }
        }

    @Test
    fun testListenerOnAfterPublicationsCalled() =
        runTest {
            val repository = InMemoryFragmentRepository()
            repository.addFragment(scheduledFragment("post-1", now.minusHours(1)))
            val listener =
                spyk(
                    object : ScheduledPublicationListener {
                        override suspend fun onBeforePublications(fragments: List<Fragment>) {}

                        override suspend fun onAfterPublications(result: ScheduledPublicationResult) {}

                        override suspend fun onPublicationError(
                            fragment: Fragment,
                            error: Throwable,
                        ) {}
                    },
                )
            val job = DefaultScheduledPublicationJob(repository, listOf(listener))

            job.execute(now)

            coVerify { listener.onAfterPublications(any()) }
        }

    @Test
    fun testExecutionTimeMeasured() =
        runTest {
            val repository = InMemoryFragmentRepository()
            repository.addFragment(scheduledFragment("post-1", now.minusHours(1)))
            val job = DefaultScheduledPublicationJob(repository)

            val result = job.execute(now)

            assertTrue(result.executionTime >= 0)
        }

    @Test
    fun testScheduledPublicationResultTotalProperty() {
        val result =
            ScheduledPublicationResult(
                published = 3,
                failed = 1,
                skipped = 2,
            )
        assertEquals(6, result.total)
    }

    @Test
    fun testScheduledPublicationResultSuccessProperty() {
        val success = ScheduledPublicationResult(published = 3, failed = 0)
        val partial = ScheduledPublicationResult(published = 2, failed = 1)
        assertTrue(success.success)
        assertFalse(partial.success)
    }

    @Test
    fun testMultipleListenersAllCalled() =
        runTest {
            val repository = InMemoryFragmentRepository()
            repository.addFragment(scheduledFragment("post-1", now.minusHours(1)))
            val listener1 =
                spyk(
                    object : ScheduledPublicationListener {
                        override suspend fun onBeforePublications(fragments: List<Fragment>) {}

                        override suspend fun onAfterPublications(result: ScheduledPublicationResult) {}

                        override suspend fun onPublicationError(
                            fragment: Fragment,
                            error: Throwable,
                        ) {}
                    },
                )
            val listener2 =
                spyk(
                    object : ScheduledPublicationListener {
                        override suspend fun onBeforePublications(fragments: List<Fragment>) {}

                        override suspend fun onAfterPublications(result: ScheduledPublicationResult) {}

                        override suspend fun onPublicationError(
                            fragment: Fragment,
                            error: Throwable,
                        ) {}
                    },
                )
            val job = DefaultScheduledPublicationJob(repository, listOf(listener1, listener2))

            job.execute(now)

            coVerify { listener1.onBeforePublications(any()) }
            coVerify { listener2.onBeforePublications(any()) }
            coVerify { listener1.onAfterPublications(any()) }
            coVerify { listener2.onAfterPublications(any()) }
        }
}
