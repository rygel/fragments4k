package io.github.rygel.fragments

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.slf4j.LoggerFactory
import org.yaml.snakeyaml.LoaderOptions
import org.yaml.snakeyaml.Yaml
import org.yaml.snakeyaml.constructor.SafeConstructor
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

class FileSystemFragmentRevisionRepository(
    private val basePath: String,
) : FragmentRevisionRepository {
    private val logger = LoggerFactory.getLogger(FileSystemFragmentRevisionRepository::class.java)
    private val yaml = Yaml(SafeConstructor(LoaderOptions()))
    private val revisionsDir = File(basePath, ".revisions")
    private val fragmentsIndexFile = File(revisionsDir, "index.json")
    private val formatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME

    private fun ensureRevisionsDir() {
        if (!revisionsDir.exists() && !revisionsDir.mkdirs()) {
            throw IllegalStateException("Failed to create revisions directory: ${revisionsDir.absolutePath}")
        }
    }

    override suspend fun saveRevision(
        fragment: Fragment,
        changedBy: String?,
        reason: String?,
    ): FragmentRevision =
        withContext(Dispatchers.IO) {
            val slug = fragment.slug
            PathSafety.validateSlug(slug)
            val version = getNextVersion(slug)

            val revision =
                FragmentRevision(
                    id = generateRevisionId(slug, version),
                    fragmentSlug = slug,
                    version = version,
                    title = fragment.title,
                    content = fragment.htmlContent,
                    preview = fragment.preview,
                    frontMatter = fragment.frontMatter,
                    changedBy = changedBy,
                    changedAt = LocalDateTime.now(),
                    changeReason = reason,
                    previousRevisionId = getPreviousRevisionId(slug, version),
                    diff = null,
                )

            ensureRevisionsDir()
            val revisionFile = PathSafety.resolveAndCheck(revisionsDir, "${revision.id}.json")
            revisionFile.writeText(serializeRevision(revision))

            updateIndex(slug, revision.id)

            logger.info("Saved revision ${revision.id} for fragment $slug")
            return@withContext revision
        }

    override suspend fun getRevisions(slug: String): List<FragmentRevision> =
        withContext(Dispatchers.IO) {
            PathSafety.validateSlug(slug)
            val index = loadIndex()
            val revisionIds = index[slug] ?: return@withContext emptyList()

            revisionIds
                .mapNotNull { id ->
                    try {
                        loadRevision(id)
                    } catch (e: IOException) {
                        logger.warn("Failed to load revision: $id", e)
                        null
                    } catch (e: DateTimeParseException) {
                        logger.warn("Failed to load revision: $id", e)
                        null
                    }
                }.sortedByDescending { it.version }
        }

    override suspend fun getRevision(id: String): FragmentRevision? =
        withContext(Dispatchers.IO) {
            try {
                loadRevision(id)
            } catch (e: IOException) {
                logger.warn("Failed to load revision: $id", e)
                null
            } catch (e: DateTimeParseException) {
                logger.warn("Failed to load revision: $id", e)
                null
            }
        }

    override suspend fun getLatestRevision(slug: String): FragmentRevision? =
        withContext(Dispatchers.IO) {
            val revisions = getRevisions(slug)
            revisions.firstOrNull()
        }

    override suspend fun getRevisionAtVersion(
        slug: String,
        version: Int,
    ): FragmentRevision? =
        withContext(Dispatchers.IO) {
            val revisions = getRevisions(slug)
            revisions.firstOrNull { it.version == version }
        }

    override suspend fun compareRevisions(
        fromId: String,
        toId: String,
    ): String? =
        withContext(Dispatchers.IO) {
            val from = loadRevision(fromId)
            val to = loadRevision(toId)

            if (from == null || to == null) {
                return@withContext null
            }

            generateDiff(from, to)
        }

    override suspend fun revertToRevision(
        slug: String,
        revisionId: String,
        changedBy: String?,
        reason: String?,
    ): Result<Fragment> =
        withContext(Dispatchers.IO) {
            PathSafety.validateSlug(slug)
            val revision = loadRevision(revisionId)
            if (revision == null || revision.fragmentSlug != slug) {
                return@withContext Result.failure(IllegalArgumentException("Revision not found: $revisionId"))
            }

            val revertedFragment =
                Fragment(
                    title = revision.title,
                    slug = slug,
                    status = FragmentStatus.PUBLISHED,
                    date = revision.changedAt,
                    publishDate = null,
                    preview = revision.preview,
                    htmlContent = revision.content,
                    frontMatter = revision.frontMatter,
                    statusChangeHistory = emptyList(),
                )

            return@withContext Result.success(revertedFragment)
        }

    override suspend fun deleteRevisions(slug: String): Int =
        withContext(Dispatchers.IO) {
            PathSafety.validateSlug(slug)
            val index = loadIndex()
            val ids = index[slug] ?: return@withContext 0

            ids.forEach { id ->
                PathSafety.resolveAndCheck(revisionsDir, "$id.json").delete()
            }

            index.remove(slug)
            saveIndex(index)

            return@withContext ids.size
        }

    override suspend fun deleteRevisionsBefore(
        slug: String,
        before: LocalDateTime,
    ): Int =
        withContext(Dispatchers.IO) {
            PathSafety.validateSlug(slug)
            val index = loadIndex()
            val ids = index[slug] ?: return@withContext 0

            val toRemove =
                ids.filter { id ->
                    try {
                        val revision = loadRevision(id)
                        revision?.changedAt?.isBefore(before) == true
                    } catch (e: IOException) {
                        false
                    } catch (e: DateTimeParseException) {
                        false
                    }
                }

            toRemove.forEach { id ->
                PathSafety.resolveAndCheck(revisionsDir, "$id.json").delete()
            }

            index[slug] = (ids - toRemove.toSet()).toMutableList()
            saveIndex(index)

            return@withContext toRemove.size
        }

    override suspend fun getRevisionCount(slug: String): Int =
        withContext(Dispatchers.IO) {
            PathSafety.validateSlug(slug)
            val index = loadIndex()
            index[slug]?.size ?: 0
        }

    override suspend fun getAllRevisionSlugs(): List<String> =
        withContext(Dispatchers.IO) {
            val index = loadIndex()
            index.keys.toList()
        }

    private fun generateRevisionId(
        slug: String,
        version: Int,
    ): String = "$slug-v$version-${System.currentTimeMillis()}"

    private fun getNextVersion(slug: String): Int {
        val index = loadIndex()
        val ids = index[slug] ?: return 1
        if (ids.isEmpty()) return 1
        return ids
            .mapNotNull { id ->
                runCatching { loadRevision(id)?.version }.getOrNull()
            }.maxOrNull()
            ?.let { it + 1 } ?: (ids.size + 1)
    }

    private fun getPreviousRevisionId(
        slug: String,
        version: Int,
    ): String? {
        if (version <= 1) return null
        val index = loadIndex()
        val ids = index[slug] ?: return null
        return ids.getOrNull(version - 2)
    }

    private fun serializeRevision(revision: FragmentRevision): String {
        val json =
            JSONObject().apply {
                put("id", revision.id)
                put("fragmentSlug", revision.fragmentSlug)
                put("version", revision.version)
                put("title", revision.title)
                put("content", revision.content)
                put("preview", revision.preview)
                put(
                    "frontMatterYaml",
                    if (revision.frontMatter.isNotEmpty()) yaml.dump(revision.frontMatter) else null,
                )
                put("changedBy", revision.changedBy)
                put("changedAt", revision.changedAt.format(formatter))
                put("changeReason", revision.changeReason)
                put("previousRevisionId", revision.previousRevisionId)
            }
        return json.toString(2)
    }

    private fun loadRevision(id: String): FragmentRevision? {
        val file = PathSafety.resolveAndCheck(revisionsDir, "$id.json")
        if (!file.exists()) return null

        val json = JSONObject(file.readText())

        val frontMatter =
            json.optString("frontMatterYaml", null)?.let { yamlStr ->
                runCatching { yaml.load<Map<String, Any>>(yamlStr) ?: emptyMap() }
                    .onFailure { logger.warn("Failed to parse frontMatter YAML for revision: $id", it) }
                    .getOrDefault(emptyMap())
            } ?: emptyMap()

        return FragmentRevision(
            id = json.getString("id"),
            fragmentSlug = json.getString("fragmentSlug"),
            version = json.getInt("version"),
            title = json.getString("title"),
            content = json.getString("content"),
            preview = json.getString("preview"),
            frontMatter = frontMatter,
            changedBy = json.optString("changedBy", null),
            changedAt = LocalDateTime.parse(json.getString("changedAt"), formatter),
            changeReason = json.optString("changeReason", null),
            previousRevisionId = json.optString("previousRevisionId", null),
            diff = null,
        )
    }

    private fun updateIndex(
        slug: String,
        revisionId: String,
    ) {
        val index = loadIndex()
        val ids = index.getOrPut(slug) { mutableListOf() } as MutableList<String>
        ids.add(revisionId)
        saveIndex(index)
    }

    private fun loadIndex(): MutableMap<String, MutableList<String>> {
        if (!fragmentsIndexFile.exists()) {
            return mutableMapOf()
        }

        return try {
            val json = JSONObject(fragmentsIndexFile.readText())
            val result = mutableMapOf<String, MutableList<String>>()
            for (key in json.keys()) {
                val values = json.getJSONArray(key)
                val typedList =
                    values
                        .toList()
                        .filterIsInstance<String>()
                        .toMutableList()
                result[key] = typedList
            }
            result
        } catch (e: IOException) {
            logger.warn("Failed to load index, starting fresh", e)
            mutableMapOf()
        }
    }

    private fun saveIndex(index: MutableMap<String, MutableList<String>>) {
        ensureRevisionsDir()
        val json = JSONObject()
        index.forEach { (key, value) -> json.put(key, value) }
        fragmentsIndexFile.writeText(json.toString(2))
    }

    private fun generateDiff(
        from: FragmentRevision,
        to: FragmentRevision,
    ): String =
        buildString {
            if (from.title != to.title) {
                appendLine("Title changed from \"${from.title}\" to \"${to.title}\"")
            }
            if (from.content != to.content) {
                val contentDiff = simpleDiff(from.content, to.content)
                appendLine("Content changed:")
                append(contentDiff)
            }
        }

    private fun simpleDiff(
        original: String,
        modified: String,
    ): String {
        val originalLines = original.lines()
        val modifiedLines = modified.lines()
        val maxLines = maxOf(originalLines.size, modifiedLines.size)

        return buildString {
            for (i in 0 until maxLines) {
                val originalLine = originalLines.getOrNull(i)
                val modifiedLine = modifiedLines.getOrNull(i)

                when {
                    originalLine == null && modifiedLine != null -> {
                        appendLine("+ $modifiedLine")
                    }

                    originalLine != null && modifiedLine == null -> {
                        appendLine("- $originalLine")
                    }

                    originalLine != modifiedLine -> {
                        appendLine("- $originalLine")
                        appendLine("+ $modifiedLine")
                    }
                }
            }
        }
    }
}
