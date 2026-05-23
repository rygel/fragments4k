package io.github.rygel.fragments

import java.time.LocalDateTime
import java.time.ZoneOffset

interface FragmentReadRepository {
    suspend fun getAll(): List<Fragment>

    suspend fun getAllVisible(): List<Fragment>

    suspend fun getBySlug(slug: String): Fragment?

    suspend fun getByYearMonthAndSlug(
        year: String,
        month: String,
        slug: String,
    ): Fragment?

    suspend fun getByTag(tag: String): List<Fragment>

    suspend fun getByCategory(category: String): List<Fragment>

    suspend fun getByStatus(status: FragmentStatus): List<Fragment>

    suspend fun getByAuthor(authorId: String): List<Fragment>

    suspend fun getByAuthors(authorIds: List<String>): List<Fragment>

    suspend fun getRelationships(
        slug: String,
        config: RelationshipConfig = RelationshipConfig(),
    ): ContentRelationships?

    suspend fun getFragmentsExpiringSoon(threshold: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC).plusDays(7)): List<Fragment>

    suspend fun getScheduledFragmentsDueForPublication(threshold: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC)): List<Fragment>

    suspend fun reload()
}
