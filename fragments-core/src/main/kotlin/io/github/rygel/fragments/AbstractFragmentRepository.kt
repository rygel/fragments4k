package io.github.rygel.fragments

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime

abstract class AbstractFragmentRepository : FragmentReadRepository {

    @Volatile
    protected var cachedFragments: List<Fragment> = emptyList()

    @Volatile
    protected var indexes: FragmentIndexes = FragmentIndexes.EMPTY

    @Volatile
    private var cacheInitialized: Boolean = false

    protected abstract fun loadRawFragments(): List<Fragment>

    protected open fun afterReload() {}

    protected fun ensureLoaded(): List<Fragment> {
        if (!cacheInitialized) {
            val fragments = loadRawFragments()
            cachedFragments = fragments
            indexes = FragmentIndexes.build(fragments)
            cacheInitialized = true
        }
        return cachedFragments
    }

    override suspend fun getAll(): List<Fragment> =
        withContext(Dispatchers.IO) { ensureLoaded() }

    override suspend fun getAllVisible(): List<Fragment> =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            indexes.allVisibleSorted
        }

    override suspend fun getBySlug(slug: String): Fragment? =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            indexes.bySlug[slug] ?: indexes.bySlug["/$slug"]
        }

    override suspend fun getByYearMonthAndSlug(
        year: String,
        month: String,
        slug: String,
    ): Fragment? =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            val yearInt = year.toIntOrNull() ?: return@withContext null
            val monthInt = month.toIntOrNull() ?: return@withContext null
            indexes.byYearMonth[Pair(yearInt, monthInt)]?.find { it.slug == slug }
        }

    override suspend fun getByTag(tag: String): List<Fragment> =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            indexes.byTag[tag.lowercase()] ?: emptyList()
        }

    override suspend fun getByCategory(category: String): List<Fragment> =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            indexes.byCategory[category.lowercase()] ?: emptyList()
        }

    override suspend fun getByStatus(status: FragmentStatus): List<Fragment> =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            indexes.byStatus[status] ?: emptyList()
        }

    override suspend fun getByAuthor(authorId: String): List<Fragment> =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            indexes.byAuthor[authorId] ?: emptyList()
        }

    override suspend fun getByAuthors(authorIds: List<String>): List<Fragment> =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            authorIds.flatMap { indexes.byAuthor[it] ?: emptyList() }.distinctBy { it.slug }
        }

    override suspend fun getScheduledFragmentsDueForPublication(threshold: LocalDateTime): List<Fragment> =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            (indexes.byStatus[FragmentStatus.SCHEDULED] ?: emptyList()).filter { fragment ->
                fragment.publishDate != null && !fragment.publishDate.isAfter(threshold)
            }
        }

    override suspend fun getFragmentsExpiringSoon(threshold: LocalDateTime): List<Fragment> =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            (indexes.byStatus[FragmentStatus.PUBLISHED] ?: emptyList()).filter { fragment ->
                fragment.expiryDate != null && !fragment.expiryDate.isAfter(threshold)
            }
        }

    override suspend fun getRelationships(
        slug: String,
        config: RelationshipConfig,
    ): ContentRelationships? =
        withContext(Dispatchers.IO) {
            val currentFragment = getBySlug(slug) ?: return@withContext null
            val allFragments =
                getAllVisible()
                    .filter { it.slug != currentFragment.slug }

            ContentRelationshipGenerator.generateRelationships(
                currentFragment = currentFragment,
                allFragments = allFragments,
                config = config,
            )
        }

    override suspend fun reload() {
        withContext(Dispatchers.IO) {
            val fragments = loadRawFragments()
            cachedFragments = fragments
            indexes = FragmentIndexes.build(fragments)
            cacheInitialized = true
            afterReload()
        }
    }
}
