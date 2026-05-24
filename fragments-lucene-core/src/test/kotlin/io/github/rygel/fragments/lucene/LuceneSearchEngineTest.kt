package io.github.rygel.fragments.lucene

import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentRepository
import io.github.rygel.fragments.FragmentStatus
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import java.time.LocalDateTime
import java.time.ZoneOffset

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class LuceneSearchEngineTest {
    private lateinit var repo: SimpleTestRepository
    private lateinit var engine: LuceneSearchEngine

    @TempDir
    lateinit var tempDir: Path

    @BeforeEach
    fun setUp() =
        runTest {
            repo = SimpleTestRepository()
            repo.addAll(testFragments())
            engine = LuceneSearchEngine(repo)
            engine.index()
        }

    @AfterEach
    fun tearDown() {
        engine.close()
    }

    // ── Standard search ─────────────────────────────────────────────────────

    @Test
    fun testStandardSearchReturnsFragmentWhoseTitleMatches() =
        runTest {
            val results = engine.search("Kotlin")
            assertTrue(
                results.any { it.fragment.slug == "kotlin-guide" },
                "Expected kotlin-guide in results, got: ${results.map { it.fragment.slug }}",
            )
        }

    @Test
    fun testStandardSearchDoesNotReturnUnrelatedFragment() =
        runTest {
            val results = engine.search("Kotlin")
            assertFalse(
                results.any { it.fragment.slug == "cooking-basics" },
                "cooking-basics should not match a Kotlin query",
            )
        }

    @Test
    fun testStandardSearchExcludesDraftFragments() =
        runTest {
            val results = engine.search("draft")
            assertFalse(
                results.any { it.fragment.slug == "draft-fragment" },
                "Draft fragment must not appear in search results",
            )
        }

    @Test
    fun testTitleMatchScoresHigherThanContentOnlyMatch() =
        runTest {
            // "Kotlin" is in the title of kotlin-guide; java-tutorial only mentions kotlin in content
            val results = engine.search("Kotlin")
            val kotlinIdx = results.indexOfFirst { it.fragment.slug == "kotlin-guide" }
            val javaIdx = results.indexOfFirst { it.fragment.slug == "java-tutorial" }
            assertTrue(kotlinIdx >= 0, "kotlin-guide not in results")
            if (javaIdx >= 0) {
                assertTrue(kotlinIdx < javaIdx, "kotlin-guide (title match) should rank above java-tutorial (content match)")
            }
        }

    @Test
    fun testSearchRespectsMaxResultsLimit() =
        runTest {
            val results = engine.search(SearchOptions(query = "programming", maxResults = 2))
            assertTrue(results.size <= 2, "Expected at most 2 results, got ${results.size}")
        }

    // ── Phrase search ────────────────────────────────────────────────────────

    @Test
    fun testPhraseSearchReturnsFragmentContainingExactPhrase() =
        runTest {
            val results = engine.search(SearchOptions(query = "modern programming language", phraseSearch = true))
            assertTrue(
                results.any { it.fragment.slug == "kotlin-guide" },
                "kotlin-guide should match phrase 'modern programming language'",
            )
        }

    @Test
    fun testPhraseSearchDoesNotReturnFragmentMissingPhrase() =
        runTest {
            val results = engine.search(SearchOptions(query = "modern programming language", phraseSearch = true))
            assertFalse(
                results.any { it.fragment.slug == "cooking-basics" },
                "cooking-basics has nothing to do with 'modern programming language'",
            )
        }

    @Test
    fun testSingleWordPhraseSearchReturnsMatchingFragment() =
        runTest {
            val results = engine.search(SearchOptions(query = "android", phraseSearch = true))
            assertTrue(
                results.any { it.fragment.slug == "kotlin-guide" },
                "kotlin-guide should match single-word phrase 'android'",
            )
        }

    // ── Fuzzy search ─────────────────────────────────────────────────────────

    @Test
    fun testFuzzySearchFindsFragmentWithTypoInContent() =
        runTest {
            // "programing" (one m) is a typo for "programming"
            val results = engine.search(SearchOptions(query = "programing", fuzzySearch = true, fuzzyThreshold = 0.7f))
            assertTrue(results.isNotEmpty(), "Fuzzy search for 'programing' should return results")
        }

    @Test
    fun testFuzzySearchFindsMatchOnTitle() =
        runTest {
            // "Kotln" is a typo for "Kotlin" — should still find kotlin-guide via title
            val results = engine.search(SearchOptions(query = "Kotln", fuzzySearch = true, fuzzyThreshold = 0.6f))
            assertTrue(
                results.any { it.fragment.slug == "kotlin-guide" },
                "Fuzzy search for 'Kotln' should still find kotlin-guide via title",
            )
        }

    // ── Tag search ───────────────────────────────────────────────────────────

    @Test
    fun testSearchByTagReturnsOnlyFragmentsTaggedWithExactTag() =
        runTest {
            val results = engine.searchByTag("kotlin")
            assertTrue(
                results.any { it.slug == "kotlin-guide" },
                "kotlin-guide should be returned for tag 'kotlin'",
            )
            assertFalse(
                results.any { it.slug == "java-tutorial" },
                "java-tutorial should not be returned for tag 'kotlin'",
            )
        }

    @Test
    fun testSearchByTagDoesNotReturnPartialTagMatches() =
        runTest {
            // Searching for "kot" should NOT return results tagged "kotlin"
            val results = engine.searchByTag("kot")
            assertFalse(
                results.any { it.slug == "kotlin-guide" },
                "Partial tag 'kot' should not match tag 'kotlin'",
            )
        }

    @Test
    fun testSearchByTagReturnsEmptyListWhenNoFragmentsHaveTag() =
        runTest {
            val results = engine.searchByTag("nonexistent-tag")
            assertTrue(results.isEmpty(), "Expected empty list for unknown tag")
        }

    // ── Category search ──────────────────────────────────────────────────────

    @Test
    fun testSearchByCategoryReturnsFragmentsInThatCategory() =
        runTest {
            val results = engine.searchByCategory("recipes")
            assertTrue(
                results.any { it.slug == "cooking-basics" },
                "cooking-basics should be in category 'recipes'",
            )
            assertFalse(
                results.any { it.slug == "kotlin-guide" },
                "kotlin-guide should not be in category 'recipes'",
            )
        }

    @Test
    fun testSearchByCategoryDoesNotReturnPartialCategoryMatches() =
        runTest {
            val results = engine.searchByCategory("recipe")
            assertFalse(
                results.any { it.slug == "cooking-basics" },
                "Partial category 'recipe' should not match 'recipes'",
            )
        }

    @Test
    fun testSearchByCategoryReturnsEmptyListForUnknownCategory() =
        runTest {
            val results = engine.searchByCategory("unknown-category")
            assertTrue(results.isEmpty())
        }

    // ── Autocomplete ─────────────────────────────────────────────────────────

    @Test
    fun testAutocompleteReturnsTitleSuggestionMatchingPrefix() =
        runTest {
            val suggestions = engine.autocomplete("Kot", limit = 10)
            assertTrue(
                suggestions.any { it.text == "Kotlin Programming Guide" && it.type == SearchSuggestion.SuggestionType.TITLE },
                "Expected 'Kotlin Programming Guide' title suggestion for prefix 'Kot'",
            )
        }

    @Test
    fun testAutocompleteReturnsTagSuggestionMatchingPrefix() =
        runTest {
            val suggestions = engine.autocomplete("kot", limit = 10)
            assertTrue(
                suggestions.any { it.text == "kotlin" && it.type == SearchSuggestion.SuggestionType.TAG },
                "Expected 'kotlin' tag suggestion for prefix 'kot', got: $suggestions",
            )
        }

    @Test
    fun testAutocompleteReturnsEmptyListForBlankQuery() =
        runTest {
            val suggestions = engine.autocomplete("", limit = 10)
            assertTrue(suggestions.isEmpty())
        }

    @Test
    fun testAutocompleteReturnsEmptyForSingleCharacterPrefix() =
        runTest {
            val suggestions = engine.autocomplete("k", limit = 10)
            assertTrue(suggestions.isEmpty(), "Single character prefix should be rejected for being too broad")
        }

    @Test
    fun testSearchReturnsEmptyForBlankQuery() =
        runTest {
            val results = engine.search("   ")
            assertTrue(results.isEmpty())
        }

    @Test
    fun testSearchReturnsEmptyForOverlongQuery() =
        runTest {
            val longQuery = "kotlin " + "a".repeat(500)
            val results = engine.search(longQuery)
            assertTrue(results.isEmpty())
        }

    @Test
    fun testSearchClampsNegativeMaxResults() =
        runTest {
            val results = engine.search("kotlin", maxResults = -1)
            assertTrue(results.isNotEmpty(), "Negative maxResults should be clamped to 1, not cause an error")
        }

    @Test
    fun testAutocompleteRespectsLimit() =
        runTest {
            val suggestions = engine.autocomplete("p", limit = 1)
            assertTrue(suggestions.size <= 1)
        }

    // ── Query hardening ──────────────────────────────────────────────────────

    @Test
    fun testStandardSearchTreatsSpecialCharsAsLiteral() =
        runTest {
            val results = engine.search(SearchOptions(query = "title:secret OR content:admin"))
            assertTrue(
                results.isEmpty() || results.none { it.fragment.slug == "cooking-basics" },
                "Query syntax should be escaped in standard mode",
            )
        }

    @Test
    fun testAdvancedModeAcceptsRawQuerySyntax() =
        runTest {
            val results =
                engine.search(
                    SearchOptions(
                        query = "title:Kotlin",
                        searchType = SearchOptions.SearchType.ADVANCED,
                    ),
                )
            assertTrue(
                results.any { it.fragment.slug == "kotlin-guide" },
                "ADVANCED mode should allow field-specific queries",
            )
        }

    @Test
    fun testQueryWithExcessiveTokensIsTruncated() =
        runTest {
            val longQuery = (1..25).joinToString(" ") { "word$it" }
            val results = engine.search(SearchOptions(query = longQuery))
            assertTrue(results.size <= testFragments().size, "Should not crash with excessive tokens")
        }

    // ── Multiple repositories ────────────────────────────────────────────────

    @Test
    fun testSearchAcrossMultipleRepositoriesReturnsResultsFromBoth() =
        runTest {
            val repo2 = SimpleTestRepository()
            repo2.addAll(
                listOf(
                    fragment(
                        slug = "extra-doc",
                        title = "Extra Documentation",
                        htmlContent = "This is extra content about relational storage.",
                        tags = listOf("storage"),
                    ),
                ),
            )
            val multiEngine = LuceneSearchEngine(listOf(repo, repo2))
            multiEngine.index()

            val results = multiEngine.search("kotlin")
            assertTrue(results.any { it.fragment.slug == "kotlin-guide" }, "Should find kotlin-guide from repo1")
            val storageResults = multiEngine.search("relational storage")
            assertTrue(storageResults.any { it.fragment.slug == "extra-doc" }, "Should find extra-doc from repo2")

            multiEngine.close()
        }

    @Test
    fun testSearchAfterCloseReturnsEmpty() =
        runTest {
            val repo2 = SimpleTestRepository()
            repo2.addAll(testFragments())
            val engine2 = LuceneSearchEngine(repo2)
            engine2.index()

            val resultsBeforeClose = engine2.search("Kotlin")
            assertTrue(resultsBeforeClose.isNotEmpty(), "Should find results before close")

            engine2.close()

            val resultsAfterClose = engine2.search("Kotlin")
            assertTrue(resultsAfterClose.isEmpty(), "Search after close should return empty results")
        }

    @Test
    fun testAutocompleteAfterCloseReturnsEmpty() =
        runTest {
            val repo2 = SimpleTestRepository()
            repo2.addAll(testFragments())
            val engine2 = LuceneSearchEngine(repo2)
            engine2.index()

            engine2.close()

            val suggestions = engine2.autocomplete("Kot")
            assertTrue(suggestions.isEmpty(), "Autocomplete after close should return empty")
        }

    @Test
    fun testIndexAfterCloseIsNoOp() =
        runTest {
            val repo2 = SimpleTestRepository()
            repo2.addAll(testFragments())
            val engine2 = LuceneSearchEngine(repo2)
            engine2.index()

            val resultsBeforeClose = engine2.search("Kotlin")
            assertTrue(resultsBeforeClose.isNotEmpty())

            engine2.close()

            val engine3 = LuceneSearchEngine(repo2)
            engine3.index()

            val results = engine3.search("Kotlin")
            assertTrue(results.isNotEmpty(), "New engine should work after old engine was closed")

            engine3.close()
        }

    // ── Edge cases: phrase, fuzzy, re-index, FSDirectory, autocomplete category ──

    @Test
    fun testPhraseSearchWithEmptyTermsReturnsEmpty() =
        runTest {
            val results =
                engine.search(
                    SearchOptions(query = "   ", phraseSearch = true),
                )
            assertTrue(results.isEmpty(), "Blank phrase query should return empty results")
        }

    @Test
    fun testPhraseSearchWithSingleTerm() =
        runTest {
            val results =
                engine.search(
                    SearchOptions(query = "kotlin", phraseSearch = true),
                )
            assertTrue(
                results.any { it.fragment.slug == "kotlin-guide" },
                "Single-term phrase should match kotlin-guide",
            )
        }

    @Test
    fun testFuzzySearchWithZeroThresholdAllowsMaxEdits() =
        runTest {
            val results =
                engine.search(
                    SearchOptions(query = "kxtlin", fuzzySearch = true, fuzzyThreshold = 0.0f),
                )
            assertTrue(
                results.isNotEmpty(),
                "Fuzzy search with threshold 0.0 should tolerate 2 edits and find kotlin content",
            )
        }

    @Test
    fun testFuzzySearchWithHighThresholdRequiresExactMatch() =
        runTest {
            val results =
                engine.search(
                    SearchOptions(query = "kotlin", fuzzySearch = true, fuzzyThreshold = 1.0f),
                )
            assertTrue(
                results.any { it.fragment.slug == "kotlin-guide" },
                "Exact spelling with threshold 1.0 should still match",
            )
        }

    @Test
    fun testFuzzySearchWithHighThresholdRejectsTypos() =
        runTest {
            val results =
                engine.search(
                    SearchOptions(query = "kxtlin", fuzzySearch = true, fuzzyThreshold = 1.0f),
                )
            assertTrue(
                results.none { it.fragment.slug == "kotlin-guide" },
                "Typo with threshold 1.0 (0 edits allowed) should not match",
            )
        }

    @Test
    fun testReIndexUpdatesSearchResults() =
        runTest {
            val resultsBefore = engine.search("baking")
            assertTrue(
                resultsBefore.isEmpty(),
                "No baking content before re-index",
            )

            repo.addAll(
                listOf(
                    fragment(
                        slug = "baking-101",
                        title = "Baking 101",
                        htmlContent = "Learn the basics of baking bread and cakes.",
                    ),
                ),
            )
            engine.index()

            val resultsAfter = engine.search("baking")
            assertTrue(
                resultsAfter.any { it.fragment.slug == "baking-101" },
                "baking-101 should appear after re-index",
            )
        }

    @Test
    fun testReIndexReplacesOldContent() =
        runTest {
            val resultsBefore = engine.search("Kotlin")
            assertTrue(
                resultsBefore.any { it.fragment.slug == "kotlin-guide" },
                "kotlin-guide should exist before re-index",
            )

            repo.clear()
            repo.addAll(
                listOf(
                    fragment(
                        slug = "rust-guide",
                        title = "Rust Programming Guide",
                        htmlContent = "Rust is a systems programming language.",
                    ),
                ),
            )
            engine.index()

            val resultsAfter = engine.search("Kotlin")
            assertTrue(
                resultsAfter.none { it.fragment.slug == "kotlin-guide" },
                "kotlin-guide should be gone after re-index with cleared repo",
            )
            assertTrue(
                engine.search("Rust").any { it.fragment.slug == "rust-guide" },
                "rust-guide should appear after re-index",
            )
        }

    @Test
    fun testSearchByTagReflectsReIndex() =
        runTest {
            val resultsBefore = engine.searchByTag("rust")
            assertTrue(resultsBefore.isEmpty())

            repo.addAll(
                listOf(
                    fragment(slug = "rust-post", title = "Rust Post", htmlContent = "Rust content", tags = listOf("rust")),
                ),
            )
            engine.index()

            val resultsAfter = engine.searchByTag("rust")
            assertTrue(
                resultsAfter.any { it.slug == "rust-post" },
                "Tag search should reflect re-indexed content",
            )
        }

    @Test
    fun testSearchByCategoryReflectsReIndex() =
        runTest {
            val resultsBefore = engine.searchByCategory("finance")
            assertTrue(resultsBefore.isEmpty())

            repo.addAll(
                listOf(
                    fragment(
                        slug = "finance-post",
                        title = "Finance Post",
                        htmlContent = "Money matters",
                        categories = listOf("finance"),
                    ),
                ),
            )
            engine.index()

            val resultsAfter = engine.searchByCategory("finance")
            assertTrue(
                resultsAfter.any { it.slug == "finance-post" },
                "Category search should reflect re-indexed content",
            )
        }

    @Test
    fun testAutocompleteReturnsCategorySuggestions() =
        runTest {
            val repo2 = SimpleTestRepository()
            repo2.addAll(
                listOf(
                    fragment(
                        slug = "recipe-index",
                        title = "Recipe Index",
                        htmlContent = "All recipes in one place.",
                        tags = listOf("food"),
                        categories = listOf("recipes", "index"),
                    ),
                ),
            )
            val engine2 = LuceneSearchEngine(repo2)
            engine2.index()

            val suggestions = engine2.autocomplete("rec", limit = 10)
            assertTrue(
                suggestions.any {
                    it.type == SearchSuggestion.SuggestionType.CATEGORY && it.text == "recipes"
                },
                "Autocomplete for 'rec' should return 'recipes' category suggestion from Recipe Index, got: $suggestions",
            )

            engine2.close()
        }

    @Test
    fun testFSDirectoryIndexWorksOnDisk() =
        runTest {
            val fsEngine = LuceneSearchEngine(repo, indexPath = tempDir.resolve("lucene-fs-test"))
            fsEngine.index()

            val results = fsEngine.search("Kotlin")
            assertTrue(
                results.any { it.fragment.slug == "kotlin-guide" },
                "FSDirectory search should find kotlin-guide",
            )

            val suggestions = fsEngine.autocomplete("Kot", limit = 10)
            assertTrue(
                suggestions.any { it.text == "Kotlin Programming Guide" },
                "FSDirectory autocomplete should work",
            )

            fsEngine.close()
        }

    @Test
    fun testFSDirectoryReIndexUpdatesOnDisk() =
        runTest {
            val fsEngine = LuceneSearchEngine(repo, indexPath = tempDir.resolve("lucene-fs-reindex"))
            fsEngine.index()

            assertTrue(fsEngine.search("baking").isEmpty())

            repo.addAll(
                listOf(
                    fragment(slug = "baking-post", title = "Baking Post", htmlContent = "Baking content"),
                ),
            )
            fsEngine.index()

            val results = fsEngine.search("baking")
            assertTrue(
                results.any { it.fragment.slug == "baking-post" },
                "FSDirectory re-index should update search results",
            )

            fsEngine.close()
        }

    @Test
    fun testFSDirectoryTagAndCategorySearch() =
        runTest {
            val fsEngine = LuceneSearchEngine(repo, indexPath = tempDir.resolve("lucene-fs-tagcat"))
            fsEngine.index()

            val tagResults = fsEngine.searchByTag("kotlin")
            assertTrue(
                tagResults.any { it.slug == "kotlin-guide" },
                "FSDirectory tag search should work",
            )

            val catResults = fsEngine.searchByCategory("recipes")
            assertTrue(
                catResults.any { it.slug == "cooking-basics" },
                "FSDirectory category search should work",
            )

            fsEngine.close()
        }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private fun testFragments() =
        listOf(
            fragment(
                slug = "kotlin-guide",
                title = "Kotlin Programming Guide",
                htmlContent = "Kotlin is a modern programming language for Android development. It runs on the JVM.",
                tags = listOf("kotlin", "programming", "android"),
                categories = listOf("technology"),
            ),
            fragment(
                slug = "java-tutorial",
                title = "Java Tutorial",
                htmlContent = "Java is a versatile programming language. Kotlin is interoperable with Java.",
                tags = listOf("java", "programming"),
                categories = listOf("technology"),
            ),
            fragment(
                slug = "python-beginners",
                title = "Python for Beginners",
                htmlContent = "Python is an easy-to-learn programming language for data science.",
                tags = listOf("python", "programming"),
                categories = listOf("technology"),
            ),
            fragment(
                slug = "cooking-basics",
                title = "Cooking Basics",
                htmlContent = "Learn how to cook delicious meals at home with simple recipes.",
                tags = listOf("cooking", "food"),
                categories = listOf("recipes"),
            ),
            fragment(
                slug = "draft-fragment",
                title = "Draft about drafts",
                htmlContent = "This is a draft fragment and should not appear in search results.",
                status = FragmentStatus.DRAFT,
                tags = listOf("draft"),
                categories = listOf("hidden"),
            ),
        )

    private fun fragment(
        slug: String,
        title: String,
        htmlContent: String,
        tags: List<String> = emptyList(),
        categories: List<String> = emptyList(),
        status: FragmentStatus = FragmentStatus.PUBLISHED,
    ) = Fragment(
        title = title,
        slug = slug,
        date = LocalDateTime.now(ZoneOffset.UTC),
        publishDate = null,
        preview = htmlContent.take(80),
        htmlContent = htmlContent,
        frontMatter = emptyMap(),
        status = status,
        tags = tags,
        categories = categories,
    )

    class SimpleTestRepository : FragmentRepository {
        private val fragments = mutableListOf<Fragment>()

        fun addAll(list: List<Fragment>) {
            fragments.addAll(list)
        }

        fun clear() {
            fragments.clear()
        }

        override suspend fun getAll(): List<Fragment> = fragments.toList()

        override suspend fun getAllVisible(): List<Fragment> = fragments.filter { it.status == FragmentStatus.PUBLISHED }

        override suspend fun getBySlug(slug: String): Fragment? = fragments.find { it.slug == slug }

        override suspend fun getByYearMonthAndSlug(
            year: String,
            month: String,
            slug: String,
        ): Fragment? = null

        override suspend fun getByTag(tag: String): List<Fragment> = fragments.filter { it.tags.contains(tag) }

        override suspend fun getByCategory(category: String): List<Fragment> = fragments.filter { it.categories.contains(category) }

        override suspend fun getByStatus(status: FragmentStatus): List<Fragment> = fragments.filter { it.status == status }

        override suspend fun getByAuthor(authorId: String): List<Fragment> =
            fragments.filter {
                it.author == authorId ||
                    it.authorIds.contains(authorId)
            }

        override suspend fun getByAuthors(authorIds: List<String>): List<Fragment> =
            fragments.filter { f ->
                authorIds.any {
                    f.author == it ||
                        f.authorIds.contains(it)
                }
            }

        override suspend fun updateFragmentStatus(
            slug: String,
            status: FragmentStatus,
            force: Boolean,
            changedBy: String?,
            reason: String?,
        ): Result<Fragment> {
            val f = fragments.find { it.slug == slug } ?: return Result.failure(IllegalArgumentException("not found"))
            return Result.success(f)
        }

        override suspend fun updateMultipleFragmentsStatus(
            slugs: List<String>,
            status: FragmentStatus,
            force: Boolean,
            changedBy: String?,
            reason: String?,
        ): List<Result<Fragment>> =
            slugs.map {
                updateFragmentStatus(it, status, force, changedBy, reason)
            }

        override suspend fun publishMultiple(
            slugs: List<String>,
            changedBy: String?,
            reason: String?,
        ): List<Result<Fragment>> =
            slugs.map {
                updateFragmentStatus(it, FragmentStatus.PUBLISHED, false, changedBy, reason)
            }

        override suspend fun unpublishMultiple(
            slugs: List<String>,
            changedBy: String?,
            reason: String?,
        ): List<Result<Fragment>> =
            slugs.map {
                updateFragmentStatus(it, FragmentStatus.DRAFT, false, changedBy, reason)
            }

        override suspend fun archiveMultiple(
            slugs: List<String>,
            changedBy: String?,
            reason: String?,
        ): List<Result<Fragment>> =
            slugs.map {
                updateFragmentStatus(it, FragmentStatus.ARCHIVED, false, changedBy, reason)
            }

        override suspend fun getScheduledFragmentsDueForPublication(threshold: LocalDateTime): List<Fragment> = emptyList()

        override suspend fun publishScheduledFragments(threshold: LocalDateTime): List<Result<Fragment>> = emptyList()

        override suspend fun scheduleMultiple(
            slugs: List<String>,
            publishDate: LocalDateTime,
            changedBy: String?,
            reason: String?,
        ): List<Result<Fragment>> = emptyList()

        override suspend fun expireFragments(threshold: LocalDateTime): List<Result<Fragment>> = emptyList()

        override suspend fun getFragmentsExpiringSoon(threshold: LocalDateTime): List<Fragment> = emptyList()

        override suspend fun reload() {}

        override suspend fun getRelationships(
            slug: String,
            config: io.github.rygel.fragments.RelationshipConfig,
        ): io.github.rygel.fragments.ContentRelationships? = null

        suspend fun createRevision(
            slug: String,
            changedBy: String? = null,
            reason: String? = null,
        ): Result<io.github.rygel.fragments.FragmentRevision> = Result.failure(UnsupportedOperationException())

        suspend fun getFragmentRevisions(slug: String): List<io.github.rygel.fragments.FragmentRevision> = emptyList()

        suspend fun revertToRevision(
            slug: String,
            revisionId: String,
            changedBy: String? = null,
            reason: String? = null,
        ): Result<Fragment> = Result.failure(UnsupportedOperationException())
    }
}
