package io.github.rygel.fragments

import org.json.JSONArray
import org.json.JSONObject

/**
 * A question/answer pair for FAQ structured data generation.
 */
data class FaqItem(
    val question: String,
    val answer: String,
)

/**
 * Generates [FAQPage](https://schema.org/FAQPage) JSON-LD structured data
 * from [FaqItem] lists.
 *
 * The output is a self-contained JSON-LD object suitable for embedding in a
 * `<script type="application/ld+json">` block. Search engines use this markup
 * to display rich FAQ snippets in search results.
 *
 * Usage:
 * ```kotlin
 * val jsonLd = FaqSchemaGenerator.generate(listOf(FaqItem("Q?", "A.")))
 * ```
 */
object FaqSchemaGenerator {
    /**
     * Generates FAQPage JSON-LD from a list of [FaqItem] objects.
     *
     * @param faqItems The FAQ question/answer pairs.
     * @return A JSON-LD string, or an empty string if [faqItems] is empty.
     */
    fun generate(faqItems: List<FaqItem>): String {
        if (faqItems.isEmpty()) return ""

        val mainEntity = JSONArray()
        faqItems.forEach { entry ->
            mainEntity.put(
                JSONObject()
                    .put("@type", "Question")
                    .put("name", entry.question)
                    .put(
                        "acceptedAnswer",
                        JSONObject()
                            .put("@type", "Answer")
                            .put("text", entry.answer),
                    ),
            )
        }

        return JSONObject()
            .put("@context", "https://schema.org")
            .put("@type", "FAQPage")
            .put("mainEntity", mainEntity)
            .toString(2)
    }
}
