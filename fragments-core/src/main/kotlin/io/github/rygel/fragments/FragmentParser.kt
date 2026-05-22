package io.github.rygel.fragments

import org.slf4j.LoggerFactory
import java.time.LocalDateTime
import java.time.format.DateTimeParseException

class FragmentParser(
    private val baseUrl: String = "",
    private val urlBuilder: ((Fragment) -> String)? = null,
) {
    fun parse(
        frontMatter: Map<String, Any>,
        rawContent: String,
        htmlContent: String,
        nameWithoutExtension: String,
    ): Fragment {
        val title = frontMatter["title"]?.toString() ?: nameWithoutExtension
        val slug = frontMatter["slug"]?.toString() ?: generateSlug(nameWithoutExtension)
        val date = MarkdownParser.parseDate(frontMatter["date"])
        val status =
            try {
                FragmentStatus.valueOf(frontMatter["status"]?.toString() ?: "PUBLISHED")
            } catch (e: IllegalArgumentException) {
                logger.error(
                    "Failed to parse status '${frontMatter["status"]}' for '$nameWithoutExtension', defaulting to PUBLISHED",
                    e,
                )
                FragmentStatus.PUBLISHED
            }

        val fragment =
            Fragment(
                title = title,
                slug = slug,
                baseUrl = baseUrl,
                status = status,
                date = date,
                publishDate = MarkdownParser.parseDate(frontMatter["publishDate"]),
                expiryDate = MarkdownParser.parseDate(frontMatter["expiryDate"]),
                preview = frontMatter["preview"]?.toString() ?: extractPreview(rawContent),
                htmlContent = htmlContent,
                frontMatter = frontMatter,
                visible = frontMatter["visible"]?.toString()?.toBooleanStrictOrNull() ?: true,
                template = frontMatter["template"]?.toString() ?: "default",
                categories = parseStringList(frontMatter["categories"]),
                tags = parseStringList(frontMatter["tags"]),
                order = frontMatter["order"]?.toString()?.toIntOrNull() ?: 0,
                language = frontMatter["language"]?.toString() ?: "en",
                languages = parseLanguagesMap(frontMatter),
                image = frontMatter["image"] as? String,
                author = frontMatter["author"]?.toString(),
                authorIds = parseStringList(frontMatter["authorIds"]),
                statusChangeHistory = parseStatusChangeHistory(frontMatter),
                faq = parseFaqEntries(frontMatter),
                seriesSlug = frontMatter["series"]?.toString(),
                seriesPart = frontMatter["seriesPart"]?.toString()?.toIntOrNull(),
                seriesTitle = frontMatter["seriesTitle"]?.toString(),
            )

        return if (urlBuilder != null) fragment.copy(resolvedUrl = urlBuilder(fragment)) else fragment
    }

    companion object {
        private val logger = LoggerFactory.getLogger(FragmentParser::class.java)
        private val SLUG_NON_ALPHANUMERIC = Regex("[^a-z0-9\\s-]")
        private val SLUG_WHITESPACE = Regex("\\s+")
        private val SLUG_CONSECUTIVE_DASHES = Regex("-+")
        private val MORE_TAG_PATTERN = Regex("<!--\\s*more\\s*-->", RegexOption.IGNORE_CASE)

        fun generateSlug(name: String): String =
            name
                .lowercase()
                .replace(SLUG_NON_ALPHANUMERIC, "")
                .replace(SLUG_WHITESPACE, "-")
                .replace(SLUG_CONSECUTIVE_DASHES, "-")
                .trim('-')

        fun extractPreview(content: String): String {
            val moreTagIndex = MORE_TAG_PATTERN.find(content)
            return when {
                moreTagIndex != null -> content.substring(0, moreTagIndex.range.first)
                content.length > 200 -> content.substring(0, 200) + "..."
                else -> content
            }
        }

        fun parseStringList(value: Any?): List<String> =
            when (value) {
                is List<*> -> value.mapNotNull { it?.toString() }
                is String -> value.split(",").map { it.trim() }
                else -> emptyList()
            }

        fun parseFaqEntries(frontMatter: Map<String, Any>): List<FaqEntry> {
            val faqField = frontMatter["faq"] ?: return emptyList()
            return when (faqField) {
                is List<*> -> {
                    faqField.mapNotNull { item ->
                        if (item is Map<*, *>) {
                            val question = item["q"]?.toString()
                            val answer = item["a"]?.toString()
                            if (question != null && answer != null) FaqEntry(question, answer) else null
                        } else {
                            null
                        }
                    }
                }

                else -> {
                    emptyList()
                }
            }
        }

        fun parseLanguagesMap(frontMatter: Map<String, Any>): Map<String, String> {
            val languagesField = frontMatter["languages"]
            return when (languagesField) {
                is Map<*, *> -> {
                    languagesField
                        .mapNotNull { (k, v) ->
                            k?.toString()?.let { key -> v?.toString()?.let { value -> key to value } }
                        }.toMap()
                }

                else -> {
                    emptyMap()
                }
            }
        }

        fun parseStatusChangeHistory(frontMatter: Map<String, Any>): List<StatusChangeHistory> {
            val historyField = frontMatter["statusChangeHistory"] ?: return emptyList()
            return when (historyField) {
                is List<*> -> {
                    historyField.mapNotNull { item ->
                        if (item is Map<*, *>) {
                            try {
                                StatusChangeHistory(
                                    fromStatus = FragmentStatus.valueOf(item["fromStatus"]?.toString() ?: ""),
                                    toStatus = FragmentStatus.valueOf(item["toStatus"]?.toString() ?: ""),
                                    changedAt =
                                        item["changedAt"]?.toString()?.let { LocalDateTime.parse(it) }
                                            ?: LocalDateTime.now(),
                                    changedBy = item["changedBy"]?.toString(),
                                    reason = item["reason"]?.toString(),
                                )
                            } catch (e: IllegalArgumentException) {
                                logger.warn("Failed to parse status change history entry: $item", e)
                                null
                            } catch (e: DateTimeParseException) {
                                logger.warn("Failed to parse status change history entry: $item", e)
                                null
                            }
                        } else {
                            null
                        }
                    }
                }

                else -> {
                    emptyList()
                }
            }
        }
    }
}
