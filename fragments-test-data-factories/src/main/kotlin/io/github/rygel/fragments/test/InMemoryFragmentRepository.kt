package io.github.rygel.fragments.test

import io.github.rygel.fragments.ContentRelationshipGenerator
import io.github.rygel.fragments.ContentRelationships
import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentError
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

    override suspend fun getAllVisible(): List<Fragment> {
        val now = LocalDateTime.now()
        return fragments
            .filter { isVisible(it, now) }
            .sortedByDescending { it.date }
    }

    private fun isVisible(
        fragment: Fragment,
        now: LocalDateTime,
    ): Boolean {
        if (!fragment.visible) return false
        val expiry = fragment.expiryDate
        val pubDate = fragment.publishDate
        return when (fragment.status) {
            FragmentStatus.PUBLISHED -> {
                expiry == null || !expiry.isBefore(now)
            }

            FragmentStatus.SCHEDULED -> {
                pubDate != null &&
                    !pubDate.isAfter(now) &&
                    (expiry == null || !expiry.isBefore(now))
            }

            FragmentStatus.DRAFT,
            FragmentStatus.REVIEW,
            FragmentStatus.APPROVED,
            FragmentStatus.ARCHIVED,
            FragmentStatus.EXPIRED,
            -> {
                false
            }
        }
    }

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

    override suspend fun getByTag(tag: String): List<Fragment> = fragments.filter { f -> f.tags.any { it.equals(tag, ignoreCase = true) } }

    override suspend fun getByCategory(category: String): List<Fragment> =
        fragments.filter { f -> f.categories.any { it.equals(category, ignoreCase = true) } }

    override suspend fun reload() {}

    override suspend fun getByStatus(status: FragmentStatus): List<Fragment> = fragments.filter { it.status == status }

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
        val index = fragments.indexOfFirst { it.slug == slug }
        if (index == -1) return Result.failure(FragmentError.NotFound(slug))
        val current = fragments[index]
        if (!force && !FragmentStatus.canTransition(current.status, status)) {
            return Result.failure(
                FragmentError.InvalidTransition(from = current.status, to = status, slug = slug),
            )
        }
        val updated = current.copy(status = status)
        fragments[index] = updated
        return Result.success(updated)
    }

    override suspend fun updateMultipleFragmentsStatus(
        slugs: List<String>,
        status: FragmentStatus,
        force: Boolean,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> = slugs.map { updateFragmentStatus(it, status, force, changedBy, reason) }

    override suspend fun publishMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> = slugs.map { updateFragmentStatus(it, FragmentStatus.PUBLISHED, false, changedBy, reason) }

    override suspend fun unpublishMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> = slugs.map { updateFragmentStatus(it, FragmentStatus.DRAFT, false, changedBy, reason) }

    override suspend fun archiveMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> = slugs.map { updateFragmentStatus(it, FragmentStatus.ARCHIVED, false, changedBy, reason) }

    override suspend fun getScheduledFragmentsDueForPublication(threshold: LocalDateTime): List<Fragment> =
        fragments.filter {
            val pubDate = it.publishDate
            it.status == FragmentStatus.SCHEDULED &&
                pubDate != null &&
                !pubDate.isAfter(threshold)
        }

    override suspend fun publishScheduledFragments(threshold: LocalDateTime): List<Result<Fragment>> {
        val due = getScheduledFragmentsDueForPublication(threshold)
        return due.map { updateFragmentStatus(it.slug, FragmentStatus.PUBLISHED, false, null, "Scheduled publication") }
    }

    override suspend fun scheduleMultiple(
        slugs: List<String>,
        publishDate: LocalDateTime,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> =
        slugs.map { slug ->
            val index = fragments.indexOfFirst { it.slug == slug }
            if (index == -1) {
                Result.failure(FragmentError.NotFound(slug))
            } else {
                val updated = fragments[index].copy(status = FragmentStatus.SCHEDULED, publishDate = publishDate)
                fragments[index] = updated
                Result.success(updated)
            }
        }

    override suspend fun expireFragments(threshold: LocalDateTime): List<Result<Fragment>> {
        val toExpire =
            fragments.filter {
                val expiry = it.expiryDate
                it.status == FragmentStatus.PUBLISHED &&
                    expiry != null &&
                    expiry.isBefore(threshold)
            }
        return toExpire.map { updateFragmentStatus(it.slug, FragmentStatus.EXPIRED, false, null, "Expired by threshold") }
    }

    override suspend fun getFragmentsExpiringSoon(threshold: LocalDateTime): List<Fragment> =
        fragments.filter {
            val expiry = it.expiryDate
            it.status == FragmentStatus.PUBLISHED &&
                expiry != null &&
                !expiry.isAfter(threshold)
        }

    override suspend fun getRelationships(
        slug: String,
        config: RelationshipConfig,
    ): ContentRelationships? {
        val fragment = getBySlug(slug) ?: return null
        return ContentRelationshipGenerator.generateRelationships(fragment, fragments, config)
    }

    suspend fun createRevision(
        slug: String,
        changedBy: String? = null,
        reason: String? = null,
    ): Result<FragmentRevision> = Result.failure(FragmentError.ReadOnly("InMemoryFragmentRepository does not support revisions"))

    suspend fun getFragmentRevisions(slug: String): List<FragmentRevision> = emptyList()

    suspend fun revertToRevision(
        slug: String,
        revisionId: String,
        changedBy: String? = null,
        reason: String? = null,
    ): Result<Fragment> = Result.failure(FragmentError.ReadOnly("InMemoryFragmentRepository does not support revisions"))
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
