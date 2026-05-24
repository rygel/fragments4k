package io.github.rygel.fragments.lucene

import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentStatus
import io.github.rygel.fragments.cache.FragmentCache
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.LocalDateTime

class CachedLuceneSearchEngineInvalidationTest {
    private lateinit var delegate: LuceneSearchEngine
    private lateinit var fragmentCache: FragmentCache
    private lateinit var cachedEngine: CachedLuceneSearchEngine

    @BeforeEach
    fun setUp() {
        delegate = mockk()
        fragmentCache =
            FragmentCache(
                fragmentTtl = Duration.ofMinutes(5),
                listTtl = Duration.ofMinutes(2),
                relationshipTtl = Duration.ofMinutes(10),
                maxSize = 100L,
            )
        cachedEngine = CachedLuceneSearchEngine(delegate, fragmentCache)
    }

    private fun testFragment(
        slug: String,
        title: String = "Test Title",
        tags: List<String> = emptyList(),
        categories: List<String> = emptyList(),
    ): Fragment =
        Fragment(
            title = title,
            slug = slug,
            date = LocalDateTime.now(),
            status = FragmentStatus.PUBLISHED,
            publishDate = null,
            expiryDate = null,
            preview = "Preview text",
            htmlContent = "<p>Content</p>",
            frontMatter = emptyMap(),
            visible = true,
            template = "default",
            categories = categories,
            tags = tags,
        )

    @Test
    fun invalidateFragmentSearchResultsRemovesMatchingSearchCacheEntries() =
        runTest {
            val fragment1 = testFragment("slug1", "Title 1")
            val fragment2 = testFragment("slug2", "Title 2")
            val results =
                listOf(
                    SearchResult(fragment1, 0.9f),
                    SearchResult(fragment2, 0.8f),
                )

            coEvery { delegate.search("test", 10) } returns results

            cachedEngine.search("test", 10)
            cachedEngine.invalidateFragmentSearchResults("slug1")

            coEvery { delegate.search("test", 10) } returns listOf(SearchResult(fragment2, 0.8f))

            val result = cachedEngine.search("test", 10)
            assertEquals(1, result.size)
            assertEquals("slug2", result[0].fragment.slug)

            coVerify(atLeast = 2) { delegate.search("test", 10) }
        }

    @Test
    fun invalidateFragmentSearchResultsRemovesMatchingTagCacheEntries() =
        runTest {
            val fragment1 = testFragment("slug1", tags = listOf("kotlin"))
            val fragment2 = testFragment("slug2", tags = listOf("kotlin"))

            coEvery { delegate.searchByTag("kotlin") } returns listOf(fragment1, fragment2)

            cachedEngine.searchByTag("kotlin")
            cachedEngine.invalidateFragmentSearchResults("slug1")

            coEvery { delegate.searchByTag("kotlin") } returns listOf(fragment2)

            val result = cachedEngine.searchByTag("kotlin")
            assertEquals(1, result.size)

            coVerify(atLeast = 2) { delegate.searchByTag("kotlin") }
        }

    @Test
    fun invalidateFragmentSearchResultsRemovesMatchingCategoryCacheEntries() =
        runTest {
            val fragment1 = testFragment("slug1", categories = listOf("tech"))
            val fragment2 = testFragment("slug2", categories = listOf("tech"))

            coEvery { delegate.searchByCategory("tech") } returns listOf(fragment1, fragment2)

            cachedEngine.searchByCategory("tech")
            cachedEngine.invalidateFragmentSearchResults("slug1")

            coEvery { delegate.searchByCategory("tech") } returns listOf(fragment2)

            val result = cachedEngine.searchByCategory("tech")
            assertEquals(1, result.size)

            coVerify(atLeast = 2) { delegate.searchByCategory("tech") }
        }

    @Test
    fun invalidateFragmentSearchResultsDoesNotAffectNonMatchingEntries() =
        runTest {
            val fragment1 = testFragment("slug1")
            val fragment2 = testFragment("slug2")
            val results = listOf(SearchResult(fragment1, 0.9f))

            coEvery { delegate.search("test", 10) } returns results

            cachedEngine.search("test", 10)
            cachedEngine.invalidateFragmentSearchResults("nonexistent-slug")

            val result = cachedEngine.search("test", 10)
            assertEquals(1, result.size)
            assertEquals("slug1", result[0].fragment.slug)

            coVerify(exactly = 1) { delegate.search("test", 10) }
        }

    @Test
    fun invalidateTagSearchResultsRemovesSpecificTagCache() =
        runTest {
            val fragment = testFragment("slug1", tags = listOf("kotlin"))

            coEvery { delegate.searchByTag("kotlin") } returns listOf(fragment)
            coEvery { delegate.searchByTag("java") } returns emptyList()

            cachedEngine.searchByTag("kotlin")
            cachedEngine.searchByTag("java")

            cachedEngine.invalidateTagSearchResults("kotlin")

            coEvery { delegate.searchByTag("kotlin") } returns listOf(fragment)

            cachedEngine.searchByTag("kotlin")
            cachedEngine.searchByTag("java")

            coVerify(atLeast = 2) { delegate.searchByTag("kotlin") }
            coVerify(exactly = 1) { delegate.searchByTag("java") }
        }

    @Test
    fun invalidateCategorySearchResultsRemovesSpecificCategoryCache() =
        runTest {
            val fragment = testFragment("slug1", categories = listOf("tech"))

            coEvery { delegate.searchByCategory("tech") } returns listOf(fragment)
            coEvery { delegate.searchByCategory("science") } returns emptyList()

            cachedEngine.searchByCategory("tech")
            cachedEngine.searchByCategory("science")

            cachedEngine.invalidateCategorySearchResults("tech")

            coEvery { delegate.searchByCategory("tech") } returns listOf(fragment)

            cachedEngine.searchByCategory("tech")
            cachedEngine.searchByCategory("science")

            coVerify(atLeast = 2) { delegate.searchByCategory("tech") }
            coVerify(exactly = 1) { delegate.searchByCategory("science") }
        }

    @Test
    fun invalidateSearchCacheClearsAllCaches() =
        runTest {
            val fragment = testFragment("slug1", tags = listOf("kotlin"), categories = listOf("tech"))
            val searchResults = listOf(SearchResult(fragment, 0.9f))

            coEvery { delegate.search("test", 10) } returns searchResults
            coEvery { delegate.searchByTag("kotlin") } returns listOf(fragment)
            coEvery { delegate.searchByCategory("tech") } returns listOf(fragment)
            coEvery { delegate.autocomplete("te", 10) } returns
                listOf(
                    SearchSuggestion("test", 5, SearchSuggestion.SuggestionType.TITLE),
                )

            cachedEngine.search("test", 10)
            cachedEngine.searchByTag("kotlin")
            cachedEngine.searchByCategory("tech")
            cachedEngine.autocomplete("te", 10)

            cachedEngine.invalidateSearchCache()

            coEvery { delegate.search("test", 10) } returns searchResults
            coEvery { delegate.searchByTag("kotlin") } returns listOf(fragment)
            coEvery { delegate.searchByCategory("tech") } returns listOf(fragment)
            coEvery { delegate.autocomplete("te", 10) } returns
                listOf(
                    SearchSuggestion("test", 5, SearchSuggestion.SuggestionType.TITLE),
                )

            cachedEngine.search("test", 10)
            cachedEngine.searchByTag("kotlin")
            cachedEngine.searchByCategory("tech")
            cachedEngine.autocomplete("te", 10)

            coVerify(atLeast = 2) { delegate.search("test", 10) }
            coVerify(atLeast = 2) { delegate.searchByTag("kotlin") }
            coVerify(atLeast = 2) { delegate.searchByCategory("tech") }
            coVerify(atLeast = 2) { delegate.autocomplete("te", 10) }
        }

    @Test
    fun invalidateSearchCacheWithSuggestionCacheAlsoCleared() =
        runTest {
            val suggestions =
                listOf(
                    SearchSuggestion("Kotlin", 5, SearchSuggestion.SuggestionType.TAG),
                )

            coEvery { delegate.autocomplete("kot", 10) } returns suggestions

            cachedEngine.autocomplete("kot", 10)
            cachedEngine.invalidateSearchCache()

            coEvery { delegate.autocomplete("kot", 10) } returns suggestions

            cachedEngine.autocomplete("kot", 10)

            coVerify(atLeast = 2) { delegate.autocomplete("kot", 10) }
        }
}
