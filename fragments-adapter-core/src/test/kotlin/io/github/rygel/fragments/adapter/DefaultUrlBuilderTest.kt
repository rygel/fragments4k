package io.github.rygel.fragments.adapter

import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentTemplates
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class DefaultUrlBuilderTest {
    private fun fragment(
        template: String,
        slug: String = "test-post",
        date: LocalDateTime? = LocalDateTime.of(2024, 6, 15, 10, 0),
    ) = Fragment(
        slug = slug,
        title = "Test",
        htmlContent = "<p>content</p>",
        preview = "content",
        date = date,
        publishDate = date,
        template = template,
        visible = true,
        tags = emptyList(),
        categories = emptyList(),
        frontMatter = emptyMap(),
    )

    @Test
    fun testBlogTemplateWithDateProducesDateUrl() {
        val f = fragment(template = FragmentTemplates.BLOG)
        assertEquals("/blog/2024/06/test-post", defaultUrlBuilder(f))
    }

    @Test
    fun testBlogPostTemplateWithDateProducesDateUrl() {
        val f = fragment(template = FragmentTemplates.BLOG_POST)
        assertEquals("/blog/2024/06/test-post", defaultUrlBuilder(f))
    }

    @Test
    fun testBlogTemplateWithNullDateFallsBackToSlug() {
        val f = fragment(template = FragmentTemplates.BLOG, date = null)
        assertEquals("/test-post", defaultUrlBuilder(f))
    }

    @Test
    fun testBlogPostTemplateWithNullDateFallsBackToSlug() {
        val f = fragment(template = FragmentTemplates.BLOG_POST, date = null)
        assertEquals("/test-post", defaultUrlBuilder(f))
    }

    @Test
    fun testJanuaryZeroPadded() {
        val f = fragment(template = FragmentTemplates.BLOG, date = LocalDateTime.of(2024, 1, 5, 0, 0))
        assertEquals("/blog/2024/01/test-post", defaultUrlBuilder(f))
    }

    @Test
    fun testDecemberNotPadded() {
        val f = fragment(template = FragmentTemplates.BLOG, date = LocalDateTime.of(2024, 12, 5, 0, 0))
        assertEquals("/blog/2024/12/test-post", defaultUrlBuilder(f))
    }

    @Test
    fun testNonBlogTemplateProducesPageUrl() {
        val f = fragment(template = FragmentTemplates.STATIC)
        assertEquals("/page/test-post", defaultUrlBuilder(f))
    }

    @Test
    fun testDefaultTemplateProducesPageUrl() {
        val f = fragment(template = FragmentTemplates.DEFAULT)
        assertEquals("/page/test-post", defaultUrlBuilder(f))
    }

    @Test
    fun testIndexTemplateProducesPageUrl() {
        val f = fragment(template = FragmentTemplates.INDEX)
        assertEquals("/page/test-post", defaultUrlBuilder(f))
    }
}
