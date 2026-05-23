package io.github.rygel.fragments

import java.time.LocalDateTime
import java.time.ZoneOffset

interface FragmentWriteRepository {
    suspend fun updateFragmentStatus(
        slug: String,
        status: FragmentStatus,
        force: Boolean = false,
        changedBy: String? = null,
        reason: String? = null,
    ): Result<Fragment>

    suspend fun updateMultipleFragmentsStatus(
        slugs: List<String>,
        status: FragmentStatus,
        force: Boolean = false,
        changedBy: String? = null,
        reason: String? = null,
    ): List<Result<Fragment>>

    suspend fun publishMultiple(
        slugs: List<String>,
        changedBy: String? = null,
        reason: String? = null,
    ): List<Result<Fragment>>

    suspend fun unpublishMultiple(
        slugs: List<String>,
        changedBy: String? = null,
        reason: String? = null,
    ): List<Result<Fragment>>

    suspend fun archiveMultiple(
        slugs: List<String>,
        changedBy: String? = null,
        reason: String? = null,
    ): List<Result<Fragment>>

    suspend fun publishScheduledFragments(threshold: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC)): List<Result<Fragment>>

    suspend fun scheduleMultiple(
        slugs: List<String>,
        publishDate: LocalDateTime,
        changedBy: String? = null,
        reason: String? = null,
    ): List<Result<Fragment>>

    suspend fun expireFragments(threshold: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC)): List<Result<Fragment>>
}
