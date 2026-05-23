package io.github.rygel.fragments

import org.json.JSONArray
import org.json.JSONObject

/**
 * Generates Schema.org Person JSON-LD structured data for author pages.
 *
 * The output is suitable for embedding in a `<script type="application/ld+json">` block
 * and helps search engines understand author identity, linking articles back to their
 * creator profiles.
 */
object PersonSchemaGenerator {
    /**
     * Generates a full Person JSON-LD block.
     *
     * @param name Display name of the person.
     * @param siteUrl Base URL of the site (e.g. `"https://example.com"`).
     * @param authorSlug URL-safe slug; used to build the `@id` and default `url`.
     * @param bio Short biography used as `description`.
     * @param image Absolute or site-relative URL to an avatar/profile image.
     * @param url Explicit canonical URL for the person; defaults to `siteUrl/blog/author/authorSlug`.
     * @param socialLinks Full URLs to external profiles (GitHub, Twitter, LinkedIn, etc.).
     */
    fun generate(
        name: String,
        siteUrl: String,
        authorSlug: String? = null,
        bio: String? = null,
        image: String? = null,
        url: String? = null,
        socialLinks: List<String> = emptyList(),
    ): String {
        val personUrl = url ?: authorSlug?.let { "$siteUrl/blog/author/$it" }
        val personId = authorSlug?.let { "$siteUrl/blog/author/$it#person" }

        val json = JSONObject()
        json.put("@context", "https://schema.org")
        json.put("@type", "Person")
        personId?.let { json.put("@id", it) }
        json.put("name", name)
        bio?.let { json.put("description", it) }
        image?.let {
            val resolvedImage = if (it.startsWith("http://") || it.startsWith("https://")) it else "$siteUrl$it"
            json.put("image", resolvedImage)
        }
        personUrl?.let { json.put("url", it) }
        if (socialLinks.isNotEmpty()) {
            json.put("sameAs", JSONArray(socialLinks))
        }

        return json.toString(4)
    }
}
