package io.github.rygel.fragments

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.time.LocalDateTime

/**
 * Classpath-backed read-only implementation of [FragmentRepository].
 *
 * Reads Markdown files bundled inside the application JAR (or exploded classpath).
 * On first access, all `.md` files listed in the [index file][INDEX_FILE_NAME] under
 * [basePath] are parsed and cached in memory.
 *
 * ### Index file
 *
 * The repository discovers content via a plain-text index file at
 * `<basePath>/index.list`, one relative filename per line (e.g. `hello-world.md`).
 * Generate this file at build time — for Maven, add an `exec-maven-plugin` goal or
 * an Ant task that writes the list of `.md` files under `src/main/resources/<basePath>`.
 *
 * ### Usage
 *
 * ```kotlin
 * val blogRepository = ClasspathFragmentRepository(
 *     basePath = "content/blog",
 *     baseUrl = "/blog",
 *     urlBuilder = { fragment ->
 *         when (fragment.template) {
 *             "blog", "blog_post" -> {
 *                 val date = fragment.date ?: return@ClasspathFragmentRepository "/${fragment.slug}"
 *                 "/blog/${date.year}/%02d/${fragment.slug}".format(date.monthValue)
 *             }
 *             else -> "/page/${fragment.slug}"
 *         }
 *     },
 * )
 * ```
 *
 * ### Write operations
 *
 * All status-mutating operations throw [UnsupportedOperationException] — classpath
 * resources are read-only at runtime.
 *
 * @param basePath Classpath-relative path to the directory containing `.md` files
 *   (e.g. `"content/blog"`). Must not start with `/`.
 * @param baseUrl URL prefix for all fragments (e.g. `/blog`).
 * @param urlBuilder Optional factory that computes the canonical URL for each fragment,
 *   stored in [Fragment.resolvedUrl]. Takes precedence over [baseUrl].
 *   The resolved URL is used by [io.github.rygel.fragments.sitemap.SitemapGenerator],
 *   [io.github.rygel.fragments.LlmsTxtGenerator], and
 *   [io.github.rygel.fragments.rss.RssGenerator] when building absolute URLs. If your
 *   HTTP routes differ from the default `baseUrl/slug` pattern, provide a `urlBuilder`
 *   so that generated sitemaps, RSS feeds, and llms.txt contain correct URLs.
 * @param classLoader ClassLoader used to load resources; defaults to the thread context
 *   class loader.
 * @param parser [MarkdownParser] instance used to parse `.md` files.
 */
class ClasspathFragmentRepository(
    private val basePath: String,
    val baseUrl: String = "",
    val urlBuilder: ((Fragment) -> String)? = null,
    private val classLoader: ClassLoader =
        Thread.currentThread().contextClassLoader
            ?: ClasspathFragmentRepository::class.java.classLoader,
    private val parser: MarkdownParser = MarkdownParser(),
    private val fragmentParser: FragmentParser = FragmentParser(baseUrl, urlBuilder),
) : FragmentRepository {
    private val logger = LoggerFactory.getLogger(ClasspathFragmentRepository::class.java)
    private val normalizedBase = basePath.trimEnd('/')

    @Volatile private var cachedFragments: List<Fragment> = emptyList()

    @Volatile private var indexes: FragmentIndexes = FragmentIndexes.EMPTY

    @Volatile private var loaded = false

    companion object {
        const val INDEX_FILE_NAME = "index.list"
    }

    override suspend fun getAll(): List<Fragment> = withContext(Dispatchers.IO) { loadFragments() }

    override suspend fun getAllVisible(): List<Fragment> =
        withContext(Dispatchers.IO) {
            loadFragments()
            indexes.allVisibleSorted
        }

    override suspend fun getBySlug(slug: String): Fragment? =
        withContext(Dispatchers.IO) {
            loadFragments()
            indexes.bySlug[slug] ?: indexes.bySlug["/$slug"]
        }

    override suspend fun getByYearMonthAndSlug(
        year: String,
        month: String,
        slug: String,
    ): Fragment? =
        withContext(Dispatchers.IO) {
            loadFragments()
            val yearInt = year.toIntOrNull() ?: return@withContext null
            val monthInt = month.toIntOrNull() ?: return@withContext null
            indexes.byYearMonth[Pair(yearInt, monthInt)]?.find { it.slug == slug }
        }

    override suspend fun getByTag(tag: String): List<Fragment> =
        withContext(Dispatchers.IO) {
            loadFragments()
            indexes.byTag[tag.lowercase()] ?: emptyList()
        }

    override suspend fun getByCategory(category: String): List<Fragment> =
        withContext(Dispatchers.IO) {
            loadFragments()
            indexes.byCategory[category.lowercase()] ?: emptyList()
        }

    override suspend fun getByStatus(status: FragmentStatus): List<Fragment> =
        withContext(Dispatchers.IO) {
            loadFragments()
            indexes.byStatus[status] ?: emptyList()
        }

    override suspend fun getByAuthor(authorId: String): List<Fragment> =
        withContext(Dispatchers.IO) {
            loadFragments()
            indexes.byAuthor[authorId] ?: emptyList()
        }

    override suspend fun getByAuthors(authorIds: List<String>): List<Fragment> =
        withContext(Dispatchers.IO) {
            loadFragments()
            authorIds.flatMap { indexes.byAuthor[it] ?: emptyList() }.distinctBy { it.slug }
        }

    override suspend fun reload() {
        withContext(Dispatchers.IO) {
            val fragments = loadFragmentsFromClasspath()
            cachedFragments = fragments
            indexes = FragmentIndexes.build(fragments)
            loaded = true
        }
    }

    override suspend fun getScheduledFragmentsDueForPublication(threshold: LocalDateTime): List<Fragment> =
        withContext(Dispatchers.IO) {
            loadFragments()
            (indexes.byStatus[FragmentStatus.SCHEDULED] ?: emptyList()).filter { fragment ->
                fragment.publishDate != null && !fragment.publishDate.isAfter(threshold)
            }
        }

    override suspend fun getFragmentsExpiringSoon(threshold: LocalDateTime): List<Fragment> =
        withContext(Dispatchers.IO) {
            loadFragments()
            (indexes.byStatus[FragmentStatus.PUBLISHED] ?: emptyList()).filter { fragment ->
                fragment.expiryDate != null && !fragment.expiryDate.isAfter(threshold)
            }
        }

    override suspend fun getRelationships(
        slug: String,
        config: RelationshipConfig,
    ): ContentRelationships? =
        withContext(Dispatchers.IO) {
            val current = getBySlug(slug) ?: return@withContext null
            val others = getAllVisible().filter { it.slug != current.slug }
            ContentRelationshipGenerator.generateRelationships(current, others, config)
        }

    // ── Write operations — not supported on classpath resources ──────────────

    override suspend fun updateFragmentStatus(
        slug: String,
        status: FragmentStatus,
        force: Boolean,
        changedBy: String?,
        reason: String?,
    ): Result<Fragment> = Result.failure(UnsupportedOperationException("ClasspathFragmentRepository is read-only"))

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
    ): List<Result<Fragment>> = updateMultipleFragmentsStatus(slugs, FragmentStatus.PUBLISHED, false, changedBy, reason)

    override suspend fun unpublishMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> = updateMultipleFragmentsStatus(slugs, FragmentStatus.DRAFT, false, changedBy, reason)

    override suspend fun archiveMultiple(
        slugs: List<String>,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> = updateMultipleFragmentsStatus(slugs, FragmentStatus.ARCHIVED, false, changedBy, reason)

    override suspend fun scheduleMultiple(
        slugs: List<String>,
        publishDate: LocalDateTime,
        changedBy: String?,
        reason: String?,
    ): List<Result<Fragment>> = slugs.map { Result.failure(UnsupportedOperationException("ClasspathFragmentRepository is read-only")) }

    override suspend fun publishScheduledFragments(threshold: LocalDateTime): List<Result<Fragment>> = emptyList()

    override suspend fun expireFragments(threshold: LocalDateTime): List<Result<Fragment>> = emptyList()

    override suspend fun createRevision(
        slug: String,
        changedBy: String?,
        reason: String?,
    ): Result<FragmentRevision> = Result.failure(UnsupportedOperationException("ClasspathFragmentRepository is read-only"))

    override suspend fun getFragmentRevisions(slug: String): List<FragmentRevision> = emptyList()

    override suspend fun revertToRevision(
        slug: String,
        revisionId: String,
        changedBy: String?,
        reason: String?,
    ): Result<Fragment> = Result.failure(UnsupportedOperationException("ClasspathFragmentRepository is read-only"))

    // ── Internal ─────────────────────────────────────────────────────────────

    private fun loadFragments(): List<Fragment> {
        if (!loaded) {
            cachedFragments = loadFragmentsFromClasspath()
            indexes = FragmentIndexes.build(cachedFragments)
            loaded = true
        }
        return cachedFragments
    }

    private fun loadFragmentsFromClasspath(): List<Fragment> {
        val indexPath = "$normalizedBase/$INDEX_FILE_NAME"
        val indexStream = classLoader.getResourceAsStream(indexPath)
        if (indexStream == null) {
            logger.warn("Content index not found on classpath: $indexPath — no fragments loaded")
            return emptyList()
        }

        val filenames =
            indexStream
                .bufferedReader()
                .use { it.readLines() }
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }

        return filenames
            .mapNotNull { filename ->
                val resourcePath = "$normalizedBase/$filename"
                val stream = classLoader.getResourceAsStream(resourcePath)
                if (stream == null) {
                    logger.warn("Fragment resource not found on classpath: $resourcePath")
                    return@mapNotNull null
                }
                try {
                    stream.bufferedReader().use { it.readText() }.let { content ->
                        val nameWithoutExtension = filename.substringAfterLast('/').removeSuffix(".md")
                        parseFragment(content, nameWithoutExtension)
                    }
                } catch (e: IllegalArgumentException) {
                    logger.error("Error parsing classpath fragment: $resourcePath", e)
                    null
                } catch (e: IllegalStateException) {
                    logger.error("Error parsing classpath fragment: $resourcePath", e)
                    null
                } catch (e: java.io.IOException) {
                    logger.error("Error parsing classpath fragment: $resourcePath", e)
                    null
                }
            }.sortedBy { it.order }
    }

    private fun parseFragment(
        content: String,
        nameWithoutExtension: String,
    ): Fragment {
        val parsed = parser.parse(content)
        return fragmentParser.parse(parsed.frontMatter, parsed.content, parsed.htmlContent, nameWithoutExtension)
    }
}
