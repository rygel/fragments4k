package io.github.rygel.fragments

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

class FragmentViewModelExtendedTest {
    private fun createFragment(
        slug: String = "test",
        htmlContent: String = "Content",
        date: LocalDateTime? = LocalDateTime.of(2026, 3, 15, 14, 30),
        publishDate: LocalDateTime? = null,
        expiryDate: LocalDateTime? = null,
        tags: List<String> = emptyList(),
        categories: List<String> = emptyList(),
        template: String = "blog_post",
        baseUrl: String = "",
        resolvedUrl: String? = null,
        author: String? = null,
    ) = Fragment(
        title = "Test $slug",
        slug = slug,
        baseUrl = baseUrl,
        date = date,
        publishDate = publishDate,
        expiryDate = expiryDate,
        preview = "Preview",
        htmlContent = htmlContent,
        frontMatter = emptyMap(),
        resolvedUrl = resolvedUrl,
        tags = tags,
        categories = categories,
        template = template,
        author = author,
    )

    @Test
    fun readingTimeForShortContentUnderOneMinute() {
        val fragment = createFragment(htmlContent = "Hello world and some more words to read")
        val vm = FragmentViewModel(fragment = fragment)

        assertEquals(0, vm.readingTime.minutes)
        assertTrue(vm.readingTime.seconds > 0)
        assertTrue(vm.formattedReadingTime.endsWith("s read"))
    }

    @Test
    fun readingTimeForLongerContentOverOneMinute() {
        val words = (1..500).joinToString(" ") { "word" }
        val fragment = createFragment(htmlContent = words)
        val vm = FragmentViewModel(fragment = fragment)

        assertTrue(vm.readingTime.minutes >= 2)
        assertTrue(vm.formattedReadingTime.contains("m"))
    }

    @Test
    fun readingTimeForExactMinuteBoundary() {
        val words = (1..225).joinToString(" ") { "word" }
        val fragment = createFragment(htmlContent = words)
        val vm = FragmentViewModel(fragment = fragment)

        assertEquals(1, vm.readingTime.minutes)
        assertEquals(0, vm.readingTime.seconds)
        assertEquals("1m read", vm.formattedReadingTime)
    }

    @Test
    fun readingTimeForEmptyContent() {
        val fragment = createFragment(htmlContent = "")
        val vm = FragmentViewModel(fragment = fragment)

        assertEquals(0, vm.readingTime.minutes)
        assertEquals(0, vm.readingTime.seconds)
    }

    @Test
    fun dateInZoneConvertsUtcToTargetZone() {
        val utcDate = LocalDateTime.of(2026, 3, 15, 14, 30)
        val fragment = createFragment(date = utcDate)
        val vm = FragmentViewModel(fragment = fragment)

        val berlin = vm.dateInZone(ZoneId.of("Europe/Berlin"))
        assertNotNull(berlin)
        assertEquals(15, berlin!!.hour)
        assertEquals(30, berlin.minute)
    }

    @Test
    fun dateInZoneReturnsNullWhenNoDate() {
        val fragment = createFragment(date = null)
        val vm = FragmentViewModel(fragment = fragment)

        assertNull(vm.dateInZone(ZoneId.of("Europe/Berlin")))
    }

    @Test
    fun publishDateInZoneConvertsUtcToTargetZone() {
        val pubDate = LocalDateTime.of(2026, 3, 15, 10, 0)
        val fragment = createFragment(publishDate = pubDate)
        val vm = FragmentViewModel(fragment = fragment)

        val tokyo = vm.publishDateInZone(ZoneId.of("Asia/Tokyo"))
        assertNotNull(tokyo)
        assertEquals(19, tokyo!!.hour)
    }

    @Test
    fun publishDateInZoneReturnsNullWhenNoPublishDate() {
        val fragment = createFragment(publishDate = null)
        val vm = FragmentViewModel(fragment = fragment)

        assertNull(vm.publishDateInZone(ZoneId.of("Asia/Tokyo")))
    }

    @Test
    fun expiryDateInZoneConvertsUtcToTargetZone() {
        val expDate = LocalDateTime.of(2026, 12, 31, 23, 59)
        val fragment = createFragment(expiryDate = expDate)
        val vm = FragmentViewModel(fragment = fragment)

        val ny = vm.expiryDateInZone(ZoneId.of("America/New_York"))
        assertNotNull(ny)
        assertEquals(18, ny!!.hour)
    }

    @Test
    fun expiryDateInZoneReturnsNullWhenNoExpiryDate() {
        val fragment = createFragment(expiryDate = null)
        val vm = FragmentViewModel(fragment = fragment)

        assertNull(vm.expiryDateInZone(ZoneId.of("America/New_York")))
    }

    @Test
    fun findRelatedPostsWithMixedCaseTagsMatchesCaseInsensitively() {
        val main = createFragment(slug = "main", tags = listOf("Kotlin"), template = "blog_post")
        val related = createFragment(slug = "related", tags = listOf("kotlin"), template = "blog_post")
        val unrelated = createFragment(slug = "unrelated", tags = listOf("java"), template = "blog_post")

        val vm =
            FragmentViewModel(
                fragment = main,
                allFragments = listOf(main, related, unrelated),
            )

        assertEquals(2, vm.relatedPosts.size)
        val slugs = vm.relatedPosts.map { it.slug }
        assertTrue(slugs.contains("related"))
        assertTrue(slugs.contains("unrelated"))
    }

    @Test
    fun findRelatedPostsWithMixedCaseCategories() {
        val main = createFragment(slug = "main", categories = listOf("Tutorial"), tags = emptyList(), template = "blog_post")
        val related = createFragment(slug = "related", categories = listOf("tutorial"), tags = emptyList(), template = "blog_post")
        val unrelated = createFragment(slug = "unrelated", categories = listOf("advanced"), tags = emptyList(), template = "blog_post")

        val vm =
            FragmentViewModel(
                fragment = main,
                allFragments = listOf(main, related, unrelated),
            )

        assertEquals(2, vm.relatedPosts.size)
        assertEquals("related", vm.relatedPosts[0].slug)
    }

    @Test
    fun findRelatedPostsScoresTagsHigherThanCategories() {
        val main = createFragment(slug = "main", tags = listOf("kotlin"), categories = listOf("tutorial"), template = "blog_post")
        val tagMatch = createFragment(slug = "tag-match", tags = listOf("kotlin"), template = "blog_post")
        val catMatch = createFragment(slug = "cat-match", categories = listOf("tutorial"), template = "blog_post")

        val vm =
            FragmentViewModel(
                fragment = main,
                allFragments = listOf(main, tagMatch, catMatch),
            )

        assertEquals(2, vm.relatedPosts.size)
        assertEquals("tag-match", vm.relatedPosts[0].slug)
        assertEquals("cat-match", vm.relatedPosts[1].slug)
    }

    @Test
    fun findRelatedPostsExcludesNonBlogTemplates() {
        val main = createFragment(slug = "main", tags = listOf("kotlin"), template = "blog_post")
        val staticMatch = createFragment(slug = "static-page", tags = listOf("kotlin"), template = "static")
        val blogMatch = createFragment(slug = "blog-match", tags = listOf("kotlin"), template = "blog_post")

        val vm =
            FragmentViewModel(
                fragment = main,
                allFragments = listOf(main, staticMatch, blogMatch),
            )

        assertEquals(1, vm.relatedPosts.size)
        assertEquals("blog-match", vm.relatedPosts[0].slug)
    }

    @Test
    fun findRelatedPostsLimitsToFiveResults() {
        val main = createFragment(slug = "main", tags = listOf("kotlin"), template = "blog_post")
        val others =
            (1..8).map {
                createFragment(slug = "post-$it", tags = listOf("kotlin"), template = "blog_post")
            }

        val vm =
            FragmentViewModel(
                fragment = main,
                allFragments = listOf(main) + others,
            )

        assertEquals(5, vm.relatedPosts.size)
    }

    @Test
    fun findRelatedPostsExcludesSelf() {
        val main = createFragment(slug = "main", tags = listOf("kotlin"), template = "blog_post")
        val other = createFragment(slug = "other", tags = listOf("kotlin"), template = "blog_post")

        val vm =
            FragmentViewModel(
                fragment = main,
                allFragments = listOf(main, other),
            )

        assertTrue(vm.relatedPosts.none { it.slug == "main" })
    }

    @Test
    fun monthFormattedReturnsTwoDigitString() {
        val fragment = createFragment(date = LocalDateTime.of(2026, 7, 4, 12, 0))
        val vm = FragmentViewModel(fragment = fragment)

        assertEquals("07", vm.monthFormatted)
    }

    @Test
    fun monthFormattedReturnsEmptyWhenNoDate() {
        val fragment = createFragment(date = null)
        val vm = FragmentViewModel(fragment = fragment)

        assertEquals("", vm.monthFormatted)
    }

    @Test
    fun fromHtmxRequestDetectsHtmxHeader() {
        val fragment = createFragment()
        val vm = FragmentViewModel(fragment = fragment)

        val htmxVm = vm.fromHtmxRequest(mapOf("HX-Request" to "true"))
        assertTrue(htmxVm.isPartialRender)

        val normalVm = vm.fromHtmxRequest(mapOf("HX-Request" to "false"))
        assertFalse(normalVm.isPartialRender)
    }

    @Test
    fun fromHtmxRequestIsCaseInsensitive() {
        val fragment = createFragment()
        val vm = FragmentViewModel(fragment = fragment)

        val htmxVm = vm.fromHtmxRequest(mapOf("HX-Request" to "True"))
        assertTrue(htmxVm.isPartialRender)
    }

    @Test
    fun hasPreviousPostAndNextPostDelegateToRelationships() {
        val fragment = createFragment()
        val prev = createFragment(slug = "prev")
        val next = createFragment(slug = "next")
        val relationships = ContentRelationships(previous = prev, next = next)

        val vm = FragmentViewModel(fragment = fragment, relationships = relationships)
        assertTrue(vm.hasPreviousPost)
        assertTrue(vm.hasNextPost)
        assertEquals("prev", vm.previousPost!!.slug)
        assertEquals("next", vm.nextPost!!.slug)
    }

    @Test
    fun hasRelationshipsReturnsFalseWhenNoRelationships() {
        val fragment = createFragment()
        val vm = FragmentViewModel(fragment = fragment)
        assertFalse(vm.hasRelationships)
    }

    @Test
    fun relationshipRelatedPostsReturnsAllRelated() {
        val fragment = createFragment()
        val related1 = createFragment(slug = "r1")
        val related2 = createFragment(slug = "r2")
        val relationships = ContentRelationships(relatedByTag = listOf(related1, related2))

        val vm = FragmentViewModel(fragment = fragment, relationships = relationships)
        assertEquals(2, vm.relationshipRelatedPosts.size)
    }

    @Test
    fun translationsReturnsEmptyMapWhenNoRelationships() {
        val fragment = createFragment()
        val vm = FragmentViewModel(fragment = fragment)
        assertTrue(vm.translations.isEmpty())
    }

    @Test
    fun pageTitleFallsBackToFragmentTitle() {
        val fragment = createFragment(slug = "test")
        val vmNoOverride = FragmentViewModel(fragment = fragment)
        assertEquals("Test test", vmNoOverride.title)

        val vmWithOverride = FragmentViewModel(fragment = fragment, pageTitle = "Custom Title")
        assertEquals("Custom Title", vmWithOverride.title)
    }
}
