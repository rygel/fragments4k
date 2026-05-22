package io.github.rygel.fragments.test

import io.github.rygel.fragments.ContentRelationships
import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentRepository
import io.github.rygel.fragments.FragmentRevision
import io.github.rygel.fragments.FragmentStatus
import io.github.rygel.fragments.RelationshipConfig
import java.time.LocalDateTime

class InMemoryFragmentRepository : FragmentRepository {
    private val fragments = mutableListOf<Fragment>()

    fun addFragment(fragment: Fragment) {
        fragments.add(fragment)
    }

    override suspend fun getAll(): List<Fragment> = fragments

    override suspend fun getAllVisible(): List<Fragment> = fragments.filter { it.visible }

    override suspend fun getBySlug(slug: String): Fragment? = fragments.find { it.slug == slug }

    override suspend fun getByYearMonthAndSlug(
        year: String,
        month: String,
        slug: String,
    ): Fragment? =
        fragments.find {
            it.slug == slug &&
                it.date?.year == year.toIntOrNull() &&
                it.date?.monthValue == month.toIntOrNull()
        }

    override suspend fun getByTag(tag: String): List<Fragment> = fragments.filter { it.tags.contains(tag) }

    override suspend fun getByCategory(category: String): List<Fragment> = fragments.filter { it.categories.contains(category) }

    override suspend fun reload() {}

    override suspend fun getByStatus(status: FragmentStatus): List<Fragment> =
        fragments.filter { it.status == status }

    override suspend fun getByAuthor(authorId: String): List<Fragment> =
        fragments.filter { it.author == authorId || it.authorIds.contains(authorId) }

    override suspend fun getByAuthors(authorIds: List<String>): List<Fragment> =
        fragments.filter { fragment -> authorIds.any { fragment.author == it || fragment.authorIds.contains(it) } }

    override suspend fun updateFragmentStatus(
        slug: String,
        status: FragmentStatus,
        force: Boolean,
        changedBy: String?,
        reason: String?,
    ): Result<Fragment> {
        val f = fragments.find { it.slug == slug }
        return if (f != null) Result.success(f) else Result.failure(IllegalArgumentException("Fragment not found"))
    }

    override suspend fun updateMultipleFragmentsStatus(
        slugs: List<String>,
        status: FragmentStatus,
        force: Boolean,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> =
        slugs.map { updateFragmentStatus(it, status, force, changedBy, reason) }

    override suspend fun publishMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> =
        slugs.map { updateFragmentStatus(it, FragmentStatus.PUBLISHED, false, changedBy, reason) }

    override suspend fun unpublishMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> =
        slugs.map { updateFragmentStatus(it, FragmentStatus.DRAFT, false, changedBy, reason) }

    override suspend fun archiveMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> =
        slugs.map { updateFragmentStatus(it, FragmentStatus.ARCHIVED, false, changedBy, reason) }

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

    override suspend fun getRelationships(
        slug: String,
        config: RelationshipConfig,
    ): ContentRelationships? = null

    override suspend fun createRevision(
        slug: String,
        changedBy: String?,
        reason: String?,
    ): Result<FragmentRevision> = Result.failure(UnsupportedOperationException())

    override suspend fun getFragmentRevisions(slug: String): List<FragmentRevision> = emptyList()

    override suspend fun revertToRevision(
        slug: String,
        revisionId: String,
        changedBy: String?,
        reason: String?,
    ): Result<Fragment> = Result.failure(UnsupportedOperationException())
}

fun createTestFragment(
    slug: String,
    title: String,
    isBlog: Boolean = false,
    date: LocalDateTime? = null,
    tags: List<String> = emptyList(),
    categories: List<String> = emptyList(),
): Fragment =
    Fragment(
        slug = slug,
        title = title,
        htmlContent = "# Test Content\n\nThis is test content.",
        date = date ?: if (isBlog) LocalDateTime.now() else null,
        publishDate = date ?: if (isBlog) LocalDateTime.now() else null,
        preview = "This is test content.",
        template = if (isBlog) "blog_post" else "page",
        visible = true,
        tags = tags,
        categories = categories,
        frontMatter =
            mutableMapOf(
                "title" to title,
                "slug" to slug,
            ),
    )
