package io.github.rygel.fragments

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

class FileSystemFragmentRepository(
    private val basePath: String,
    val baseUrl: String = "",
    val urlBuilder: ((Fragment) -> String)? = null,
    private val extension: String = ".md",
    private val revisionRepository: FragmentRevisionRepository = FileSystemFragmentRevisionRepository(basePath),
    private val parser: MarkdownParser = MarkdownParser(),
    private val fragmentParser: FragmentParser = FragmentParser(baseUrl, urlBuilder),
) : AbstractFragmentRepository(), FragmentRepository {
    private val logger = LoggerFactory.getLogger(FileSystemFragmentRepository::class.java)
    private val frontMatterWriter = FrontMatterWriter(parser)

    private val canonicalBasePath: String by lazy {
        File(basePath).canonicalPath
    }

    @Volatile
    private var cachedRelationships: MutableMap<String, ContentRelationships> = ConcurrentHashMap()

    override fun loadRawFragments(): List<Fragment> {
        val directory = File(basePath)
        if (!directory.exists() || !directory.isDirectory) {
            logger.warn("Fragment directory does not exist: $basePath")
            return emptyList()
        }

        val files = safeWalk().toList()

        return files
            .mapNotNull { file ->
                try {
                    parseFragmentFile(file)
                } catch (e: IOException) {
                    logger.error("Error parsing fragment file: ${file.absolutePath}", e)
                    null
                }
            }.sortedBy { it.order }
    }

    override fun afterReload() {
        cachedRelationships.clear()
    }

    override suspend fun getRelationships(
        slug: String,
        config: io.github.rygel.fragments.RelationshipConfig,
    ): ContentRelationships? {
        return withContext(Dispatchers.IO) {
            cachedRelationships[slug] ?: run {
                val result = super.getRelationships(slug, config)
                if (result != null) {
                    cachedRelationships[slug] = result
                }
                result
            }
        }
    }

    override suspend fun updateFragmentStatus(
        slug: String,
        status: FragmentStatus,
        force: Boolean,
        changedBy: String?,
        reason: String?,
    ): Result<Fragment> =
        withContext(Dispatchers.IO) {
            val currentFragment = findFragmentOrError(slug) ?: return@withContext Result.failure(FragmentError.NotFound(slug))

            if (!force && !FragmentStatus.canTransition(currentFragment.status, status)) {
                logger.warn("Invalid status transition for '{}': {} -> {}", slug, currentFragment.status, status)
                return@withContext Result.failure(
                    FragmentError.InvalidTransition(
                        from = currentFragment.status,
                        to = status,
                        slug = slug,
                    ),
                )
            }

            val updatedHistory =
                currentFragment.statusChangeHistory +
                    StatusChangeHistory(fromStatus = currentFragment.status, toStatus = status, changedBy = changedBy, reason = reason)

            mutateFragmentFile(slug, "update status to $status") { file, _ ->
                frontMatterWriter.updateFile(
                    file,
                    buildMap {
                        put("status", status.name)
                        put("statusChangeHistory", serializeStatusHistory(updatedHistory))
                    },
                )
            }
        }

    private fun serializeStatusHistory(history: List<StatusChangeHistory>): List<Map<String, Any?>> =
        history.map { entry ->
            mapOf(
                "fromStatus" to entry.fromStatus.name,
                "toStatus" to entry.toStatus.name,
                "changedAt" to entry.changedAt.toString(),
                "changedBy" to entry.changedBy,
                "reason" to entry.reason,
            )
        }

    private fun getFragmentFile(slug: String): File? =
        safeWalk()
            .find { it.nameWithoutExtension == slug }

    private fun cacheUpdatedFragment(fragment: Fragment) {
        val index = cachedFragments.indexOfFirst { it.slug == fragment.slug }
        if (index >= 0) {
            val updated = cachedFragments.toMutableList().apply { this[index] = fragment }
            cachedFragments = updated
            indexes = FragmentIndexes.build(updated)
        }
    }

    private fun findFragmentOrError(slug: String): Fragment? {
        val file = getFragmentFile(slug)
        if (file == null || !file.exists()) {
            logger.warn("Fragment file not found for slug: $slug")
            return null
        }
        return parseFragmentFile(file)
    }

    private fun mutateFragmentFile(
        slug: String,
        operation: String,
        write: (file: File, currentFragment: Fragment) -> Unit,
    ): Result<Fragment> {
        val file = getFragmentFile(slug)
        if (file == null || !file.exists()) {
            logger.warn("Fragment file not found for slug: $slug")
            return Result.failure(FragmentError.NotFound(slug))
        }

        return try {
            val currentFragment = parseFragmentFile(file)

            write(file, currentFragment)

            val updatedFragment = parseFragmentFile(file)
            cacheUpdatedFragment(updatedFragment)

            logger.info("$operation: $slug")
            Result.success(updatedFragment)
        } catch (e: IOException) {
            logger.error("Failed to $operation for fragment: $slug", e)
            Result.failure(FragmentError.IoError("Failed to $operation for fragment '$slug': ${e.message}", e))
        }
    }

    private fun isWithinBasePath(file: File): Boolean {
        val canonical = file.canonicalPath
        return canonical == canonicalBasePath || canonical.startsWith(canonicalBasePath + File.separatorChar)
    }

    private fun safeWalk(): Sequence<File> =
        File(canonicalBasePath)
            .walkTopDown()
            .filter { it.isFile }
            .filter { it.extension == extension.removePrefix(".") }
            .filter { isWithinBasePath(it) }

    private fun parseFragmentFile(file: File): Fragment {
        if (file.length() > MAX_FILE_SIZE) {
            throw IOException("Fragment file exceeds ${MAX_FILE_SIZE / (1024 * 1024)}MB limit: ${file.absolutePath}")
        }
        val content = file.readText()
        val parsed = parser.parse(content)

        val fragment = fragmentParser.parse(parsed.frontMatter, parsed.content, parsed.htmlContent, file.nameWithoutExtension)

        if (!SLUG_PATTERN.matches(fragment.slug)) {
            logger.warn("Invalid slug '{}' in file '{}' — slugs must match pattern [a-z0-9]+(-[a-z0-9]+)*", fragment.slug, file.name)
        }

        return fragment
    }

    companion object {
        private const val MAX_FILE_SIZE = 10L * 1024 * 1024
        private const val SYSTEM_ACTOR = "system"
        private const val REASON_SCHEDULED_PUBLICATION = "Scheduled publication"
        private const val REASON_CONTENT_EXPIRED = "Content expired"
        private val SLUG_PATTERN = Regex("^[a-z0-9]+(-[a-z0-9]+)*$")
    }

    override suspend fun updateMultipleFragmentsStatus(
        slugs: List<String>,
        status: FragmentStatus,
        force: Boolean,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> =
        withContext(Dispatchers.IO) {
            slugs.map { slug ->
                updateFragmentStatus(slug, status, force, changedBy, reason)
            }
        }

    override suspend fun publishMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> =
        withContext(Dispatchers.IO) {
            slugs.map { slug ->
                updateFragmentStatus(slug, FragmentStatus.PUBLISHED, force = false, changedBy = changedBy, reason = reason)
            }
        }

    override suspend fun unpublishMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> =
        withContext(Dispatchers.IO) {
            slugs.map { slug ->
                updateFragmentStatus(slug, FragmentStatus.DRAFT, force = false, changedBy = changedBy, reason = reason)
            }
        }

    override suspend fun archiveMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> =
        withContext(Dispatchers.IO) {
            slugs.map { slug ->
                updateFragmentStatus(slug, FragmentStatus.ARCHIVED, force = false, changedBy = changedBy, reason = reason)
            }
        }

    override suspend fun publishScheduledFragments(threshold: LocalDateTime): List<Result<Fragment>> =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            val dueFragments =
                (indexes.byStatus[FragmentStatus.SCHEDULED] ?: emptyList()).filter { fragment ->
                    fragment.publishDate != null && !fragment.publishDate.isAfter(threshold)
                }

            dueFragments.map { fragment ->
                updateFragmentStatus(
                    slug = fragment.slug,
                    status = FragmentStatus.PUBLISHED,
                    force = true,
                    changedBy = SYSTEM_ACTOR,
                    reason = REASON_SCHEDULED_PUBLICATION,
                )
            }
        }

    override suspend fun scheduleMultiple(
        slugs: List<String>,
        publishDate: LocalDateTime,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> =
        withContext(Dispatchers.IO) {
            slugs.map { slug ->
                val currentFragment = findFragmentOrError(slug)
                if (currentFragment == null) {
                    Result.failure<Fragment>(FragmentError.NotFound(slug))
                } else {
                    val updatedHistory =
                        currentFragment.statusChangeHistory +
                            StatusChangeHistory(
                                fromStatus = currentFragment.status,
                                toStatus = FragmentStatus.SCHEDULED,
                                changedBy = changedBy,
                                reason = reason,
                            )

                    mutateFragmentFile(slug, "schedule for $publishDate") { file, _ ->
                        frontMatterWriter.updateFile(
                            file,
                            buildMap {
                                put("status", FragmentStatus.SCHEDULED.name)
                                put("publishDate", publishDate.toString())
                                put("statusChangeHistory", serializeStatusHistory(updatedHistory))
                            },
                        )
                    }
                }
            }
        }

    override suspend fun expireFragments(threshold: LocalDateTime): List<Result<Fragment>> =
        withContext(Dispatchers.IO) {
            ensureLoaded()
            val expiredFragments =
                (indexes.byStatus[FragmentStatus.PUBLISHED] ?: emptyList()).filter { fragment ->
                    fragment.expiryDate != null && fragment.expiryDate.isBefore(threshold)
                }

            expiredFragments.map { fragment ->
                updateFragmentStatus(
                    slug = fragment.slug,
                    status = FragmentStatus.EXPIRED,
                    force = true,
                    changedBy = SYSTEM_ACTOR,
                    reason = REASON_CONTENT_EXPIRED,
                )
            }
        }

    suspend fun createRevision(
        slug: String,
        changedBy: String? = null,
        reason: String? = null,
    ): Result<FragmentRevision> =
        withContext(Dispatchers.IO) {
            val fragment = getBySlug(slug)
            if (fragment == null) {
                return@withContext Result.failure(FragmentError.NotFound(slug))
            }
            try {
                val revision = revisionRepository.saveRevision(fragment, changedBy, reason)
                Result.success(revision)
            } catch (e: IOException) {
                logger.error("Failed to create revision for fragment: $slug", e)
                Result.failure(FragmentError.IoError("Failed to create revision for fragment '$slug': ${e.message}", e))
            }
        }

    suspend fun getFragmentRevisions(slug: String): List<FragmentRevision> =
        withContext(Dispatchers.IO) {
            revisionRepository.getRevisions(slug)
        }

    suspend fun revertToRevision(
        slug: String,
        revisionId: String,
        changedBy: String? = null,
        reason: String? = null,
    ): Result<Fragment> =
        withContext(Dispatchers.IO) {
            val fragment = getBySlug(slug)
            if (fragment == null) {
                return@withContext Result.failure(FragmentError.NotFound(slug))
            }

            val revertedFragment = revisionRepository.revertToRevision(slug, revisionId, changedBy, reason)
            if (revertedFragment.isFailure) {
                return@withContext Result.failure(
                    FragmentError.IoError(
                        "Revert failed for '$slug' revision $revisionId",
                        revertedFragment.exceptionOrNull()?.let { if (it is IOException) it else IOException(it) }
                            ?: IOException("Unknown error"),
                    ),
                )
            }

            val result =
                revertedFragment.getOrNull()
                    ?: return@withContext Result.failure(
                        FragmentError.IoError(
                            "Revert produced null result for '$slug' revision $revisionId",
                            IOException("Revert returned null"),
                        ),
                    )

            mutateFragmentFile(slug, "revert to revision $revisionId") { file, _ ->
                val content = file.readText()
                val parsed = parser.parse(content)
                val updatedFrontMatter = parsed.frontMatter.toMutableMap()
                updatedFrontMatter["title"] = result.title

                val newContent =
                    buildString {
                        append("---\n")
                        append(frontMatterWriter.serialize(updatedFrontMatter))
                        append("---\n")
                        append(result.htmlContent)
                    }

                file.writeText(newContent)
            }
        }
}
