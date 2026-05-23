package io.github.rygel.fragments

import java.time.LocalDateTime

/**
 * A single question/answer pair for FAQ structured data.
 *
 * Used to generate FAQPage JSON-LD schema from fragment front matter.
 *
 * @property question The FAQ question text.
 * @property answer The FAQ answer text.
 */
data class FaqEntry(
    val question: String,
    val answer: String,
)

/**
 * Records a single status transition for audit trail purposes.
 *
 * Instances are persisted in the fragment's front matter under the
 * `statusChangeHistory` key so the full lifecycle is visible in the source file.
 *
 * @property fromStatus The status before the transition.
 * @property toStatus The status after the transition.
 * @property changedAt Wall-clock time of the transition; defaults to now.
 * @property changedBy Optional identifier of the actor (user ID, "system", etc.).
 * @property reason Optional free-text explanation for the change.
 */
data class StatusChangeHistory(
    val fromStatus: FragmentStatus,
    val toStatus: FragmentStatus,
    val changedAt: LocalDateTime = LocalDateTime.now(),
    val changedBy: String? = null,
    val reason: String? = null,
)

/**
 * Publication lifecycle states for a [Fragment].
 *
 * Only the transitions listed in [validTransitions] are permitted by default;
 * pass `force = true` to [FragmentRepository.updateFragmentStatus] to bypass the
 * guard when an emergency override is required.
 *
 * Typical flow: `DRAFT` → `REVIEW` → `APPROVED` → `PUBLISHED`.
 * Scheduled publication: `APPROVED` → `SCHEDULED` → `PUBLISHED` (automatic).
 * Content retirement: `PUBLISHED` → `ARCHIVED` or `EXPIRED` (automatic).
 */
enum class FragmentStatus {
    /** Being written; not visible to readers. */
    DRAFT,

    /** Submitted for editorial review; not visible to readers. */
    REVIEW,

    /** Approved for publication; not yet live. */
    APPROVED,

    /** Live and visible to readers. */
    PUBLISHED,

    /** Queued for automatic publication at [Fragment.publishDate]. */
    SCHEDULED,

    /** Taken offline; retained for historical reference. */
    ARCHIVED,

    /** Past its [Fragment.expiryDate]; no longer shown. */
    EXPIRED,

    ;

    companion object {
        /**
         * Permitted lifecycle transitions.
         *
         * Intentional non-obvious entries:
         * - `PUBLISHED → DRAFT` — "unpublish" / pull back for editing without archiving.
         * - `ARCHIVED → PUBLISHED` — re-publish previously archived content (e.g. a seasonal post).
         * - `ARCHIVED → REVIEW / APPROVED` — restart the editorial workflow for archived content.
         * - `EXPIRED → PUBLISHED / SCHEDULED` — reinstate expired content (e.g. extend its expiry date).
         * - `SCHEDULED → PUBLISHED` — the scheduled-publication background job uses this transition.
         *
         * Use [FragmentRepository.updateFragmentStatus] with `force = true` to bypass
         * this map for emergency overrides.
         */
        private val validTransitions =
            mapOf(
                DRAFT to setOf(REVIEW, APPROVED, PUBLISHED, SCHEDULED, ARCHIVED),
                REVIEW to setOf(DRAFT, APPROVED, ARCHIVED),
                APPROVED to setOf(DRAFT, PUBLISHED, SCHEDULED, ARCHIVED),
                PUBLISHED to setOf(ARCHIVED, EXPIRED, DRAFT),
                SCHEDULED to setOf(PUBLISHED, DRAFT, ARCHIVED),
                ARCHIVED to setOf(PUBLISHED, DRAFT, EXPIRED, REVIEW, APPROVED),
                EXPIRED to setOf(DRAFT, SCHEDULED, PUBLISHED, ARCHIVED, REVIEW, APPROVED),
            )

        /**
         * Returns `true` if transitioning [from] → [to] is a valid lifecycle move.
         * Use [FragmentRepository.updateFragmentStatus] with `force = true` to
         * bypass this check when needed.
         */
        fun canTransition(
            from: FragmentStatus,
            to: FragmentStatus,
        ): Boolean = validTransitions[from]?.contains(to) ?: false

        /**
         * Returns all statuses that [from] may legally transition to.
         */
        fun getValidTransitions(from: FragmentStatus): Set<FragmentStatus> = validTransitions[from] ?: emptySet()
    }
}

/**
 * Core domain model representing a single piece of content.
 *
 * A fragment is loaded from a Markdown file with a YAML front matter block.
 * The [htmlContent] property holds the rendered HTML; [frontMatter] retains the raw
 * key/value map for any custom metadata your templates may need.
 *
 * Example front matter:
 * ```yaml
 * ---
 * title: "Hello World"
 * slug: hello-world
 * status: PUBLISHED
 * date: 2024-01-15
 * tags: [kotlin, jvm]
 * ---
 * ```
 *
 * @property title Human-readable title; falls back to the file name if absent.
 * @property slug URL-safe identifier used for routing (e.g. `/hello-world`).
 * @property status Current publication lifecycle state; defaults to [FragmentStatus.PUBLISHED].
 * @property date Authoring date, used for sorting and archive URLs.
 * @property publishDate When a [FragmentStatus.SCHEDULED] fragment goes live.
 * @property expiryDate Optional date after which the fragment is no longer shown.
 * @property preview Rendered HTML excerpt shown in listing pages. Auto-extracted
 *   from content up to the `<!--more-->` tag when not specified in front matter.
 * @property htmlContent Full rendered HTML body.
 * @property frontMatter Raw YAML front matter map; available to templates for
 *   custom metadata.
 * @property visible When `false` the fragment is excluded from [FragmentRepository.getAllVisible]
 *   even if [FragmentStatus.PUBLISHED].
 * @property template Template identifier passed to the rendering engine; defaults to `"default"`.
 * @property categories Lowercase category slugs.
 * @property tags Lowercase tag slugs.
 * @property order Sort key for manually ordered listings (lower = first).
 * @property language BCP-47 language tag (e.g. `"en"`, `"de"`); defaults to `"en"`.
 * @property languages Map of language tag → slug for alternate-language versions of
 *   this content (used by the relationship engine to surface translations).
 * @property image Raw image path from front matter (e.g. `"/static/images/cover.jpg"`).
 *   Used as a fallback for SEO open-graph / twitter card images when no explicit URL is provided.
 * @property author Legacy single-author field (plain name or ID string).
 * @property authorIds Preferred multi-author list; takes precedence over [author].
 * @property statusChangeHistory Ordered audit trail of [StatusChangeHistory] entries.
 * @property url Canonical URL for this fragment as assigned by the repository
 *   (e.g. `/projects/ai-usage-tracker`, `/blog/2026/03/hello-world`).
 *   Defaults to `baseUrl/slug`, or `/slug` when [baseUrl] is empty. This value is used
 *   by the sitemap, RSS, and llms.txt generators — configure the repository's `urlBuilder`
 *   to ensure it matches your actual HTTP routes.
 * @property faq List of [FaqEntry] question/answer pairs parsed from front matter.
 *   Used to generate FAQPage JSON-LD schema for search engine rich results.
 * @property seriesSlug Slug of the [ContentSeries] this fragment belongs to, if any.
 * @property seriesPart Position within the series (1-based).
 * @property seriesTitle Optional display title for this part (overrides "Part N").
 */
data class Fragment(
    val title: String,
    val slug: String,
    val baseUrl: String = "",
    val status: FragmentStatus = FragmentStatus.PUBLISHED,
    val date: LocalDateTime?,
    val publishDate: LocalDateTime?,
    val expiryDate: LocalDateTime? = null,
    val preview: String,
    val htmlContent: String,
    val frontMatter: Map<String, Any>,
    val visible: Boolean = true,
    val template: String = "default",
    val categories: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val order: Int = 0,
    val language: String = "en",
    val languages: Map<String, String> = emptyMap(),
    val image: String? = null,
    val author: String? = null,
    val authorIds: List<String> = emptyList(),
    val statusChangeHistory: List<StatusChangeHistory> = emptyList(),
    val faq: List<FaqEntry> = emptyList(),
    val seriesSlug: String? = null,
    val seriesPart: Int? = null,
    val seriesTitle: String? = null,
    val resolvedUrl: String? = null,
) {
    /**
     * Canonical URL for this fragment.
     *
     * Returns [resolvedUrl] when set — populated by the repository's `urlBuilder`,
     * which allows date-based paths like `/blog/2026/03/hello-world`.
     * Falls back to `[baseUrl]/[slug]`, or `/[slug]` when [baseUrl] is empty.
     *
     * This value is concatenated with the site URL by
     * [io.github.rygel.fragments.sitemap.SitemapGenerator],
     * [io.github.rygel.fragments.LlmsTxtGenerator], and
     * [io.github.rygel.fragments.rss.RssGenerator] to produce absolute URLs.
     * Ensure it matches your actual HTTP routes by configuring a `urlBuilder`
     * on the repository when the default `baseUrl/slug` pattern does not apply.
     */
    val url: String
        get() = resolvedUrl ?: if (baseUrl.isNotEmpty()) "$baseUrl/$slug" else "/$slug"

    /** `true` if the content contains a `<!--more-->` read-more split marker. */
    val hasMoreTag: Boolean by lazy {
        htmlContent.contains("<!--more-->", ignoreCase = true) ||
            htmlContent.contains("<!-- more -->", ignoreCase = true)
    }

    /** Plain-text version of [preview] with all HTML tags stripped. */
    val previewTextOnly: String by lazy { preview.replace(HTML_TAG_REGEX, "").trim() }

    /**
     * Plain-text content up to the `<!--more-->` marker (or the full body
     * when no marker is present), with all HTML tags stripped.
     */
    val contentTextOnly: String by lazy {
        if (hasMoreTag) {
            val compactIndex = htmlContent.indexOf("<!--more-->", ignoreCase = true)
            val spacedIndex = htmlContent.indexOf("<!-- more -->", ignoreCase = true)
            val moreIndex =
                when {
                    compactIndex >= 0 && spacedIndex >= 0 -> minOf(compactIndex, spacedIndex)
                    compactIndex >= 0 -> compactIndex
                    spacedIndex >= 0 -> spacedIndex
                    else -> -1
                }
            if (moreIndex >= 0) {
                htmlContent.substring(0, moreIndex)
            } else {
                htmlContent
            }.replace(HTML_TAG_REGEX, "").trim()
        } else {
            htmlContent.replace(HTML_TAG_REGEX, "").trim()
        }
    }

    /**
     * The first entry in [authorIds], or [author] when [authorIds] is empty.
     * Returns `null` if neither field is set.
     */
    val primaryAuthor: String?
        get() = if (authorIds.isNotEmpty()) authorIds[0] else author

    val statusText: String
        get() = status.name.lowercase().replaceFirstChar { it.uppercase() }

    val isPublished: Boolean
        get() = status == FragmentStatus.PUBLISHED

    val isDraft: Boolean
        get() = status == FragmentStatus.DRAFT

    val isReview: Boolean
        get() = status == FragmentStatus.REVIEW

    val isApproved: Boolean
        get() = status == FragmentStatus.APPROVED

    val isScheduled: Boolean
        get() = status == FragmentStatus.SCHEDULED

    val isArchived: Boolean
        get() = status == FragmentStatus.ARCHIVED

    val isExpired: Boolean
        get() = status == FragmentStatus.EXPIRED

    val isInSeries: Boolean
        get() = seriesSlug != null && seriesPart != null

    val seriesPartTitle: String?
        get() = seriesTitle?.takeIf { it.isNotEmpty() } ?: seriesPart?.let { "Part $it" }

    companion object {
        private val HTML_TAG_REGEX = Regex("<[^>]*>")
    }
}

/**
 * Returns the front matter value for [key] as a [String], or `null` if absent or not a string.
 */
fun Fragment.getString(key: String): String? = frontMatter[key]?.toString()

/**
 * Returns the front matter value for [key] as a [Boolean], or `null` if absent.
 * Handles SnakeYAML's native boolean parsing.
 */
fun Fragment.getBoolean(key: String): Boolean? =
    when (val v = frontMatter[key]) {
        is Boolean -> v
        is String -> v.lowercase().toBooleanStrictOrNull()
        else -> null
    }

/**
 * Returns the front matter value for [key] as an [Int], or `null` if absent.
 * Handles SnakeYAML parsing numbers as various [Number] subtypes.
 */
fun Fragment.getInt(key: String): Int? =
    when (val v = frontMatter[key]) {
        is Number -> v.toInt()
        is String -> v.toIntOrNull()
        else -> null
    }

/**
 * Returns the front matter value for [key] as a [Long], or `null` if absent.
 */
fun Fragment.getLong(key: String): Long? =
    when (val v = frontMatter[key]) {
        is Number -> v.toLong()
        is String -> v.toLongOrNull()
        else -> null
    }

/**
 * Returns the front matter value for [key] as a [Double], or `null` if absent.
 */
fun Fragment.getDouble(key: String): Double? =
    when (val v = frontMatter[key]) {
        is Number -> v.toDouble()
        is String -> v.toDoubleOrNull()
        else -> null
    }

/**
 * Returns the front matter value for [key] as a [List] of [String], or an empty list if absent.
 * Handles both YAML list syntax and comma-separated strings.
 */
@Suppress("UNCHECKED_CAST")
fun Fragment.getStringList(key: String): List<String> =
    when (val v = frontMatter[key]) {
        is List<*> -> v.mapNotNull { it?.toString() }
        is String -> v.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        else -> emptyList()
    }
