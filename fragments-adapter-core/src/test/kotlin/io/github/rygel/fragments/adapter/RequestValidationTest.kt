package io.github.rygel.fragments.adapter

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RequestValidationTest {
    @Test
    fun testValidSlugIsAccepted() {
        val result = RequestValidation.validateSlug("my-blog-post")
        assertTrue(result.isSuccess)
        assertEquals("my-blog-post", result.getOrThrow())
    }

    @Test
    fun testInvalidSlugIsRejected() {
        val result = RequestValidation.validateSlug("../etc/passwd")
        assertTrue(result.isFailure)
    }

    @Test
    fun testSlugWithSpacesIsRejected() {
        val result = RequestValidation.validateSlug("has spaces")
        assertTrue(result.isFailure)
    }

    @Test
    fun testEmptySlugIsRejected() {
        val result = RequestValidation.validateSlug("")
        assertTrue(result.isFailure)
    }

    @Test
    fun testSlugMaxLength() {
        val longSlug = "a".repeat(200)
        val result = RequestValidation.validateSlug(longSlug)
        assertTrue(result.isFailure)
    }

    @Test
    fun testPageNumberIsClampedToMinimum() {
        val result = RequestValidation.validatePage(-1)
        assertTrue(result.isSuccess)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testPageNumberIsClampedToMaximum() {
        val result = RequestValidation.validatePage(10001)
        assertTrue(result.isSuccess)
        assertEquals(10000, result.getOrThrow())
    }

    @Test
    fun testValidPageNumber() {
        val result = RequestValidation.validatePage(5)
        assertTrue(result.isSuccess)
        assertEquals(5, result.getOrThrow())
    }

    @Test
    fun testAutocompleteLimitIsClamped() {
        val tooLow = RequestValidation.validateAutocompleteLimit(-1)
        assertTrue(tooLow.isSuccess)
        assertEquals(1, tooLow.getOrThrow())

        val tooHigh = RequestValidation.validateAutocompleteLimit(999)
        assertTrue(tooHigh.isSuccess)
        assertEquals(50, tooHigh.getOrThrow())
    }

    @Test
    fun testValidAutocompleteLimit() {
        val result = RequestValidation.validateAutocompleteLimit(10)
        assertTrue(result.isSuccess)
        assertEquals(10, result.getOrThrow())
    }

    @Test
    fun testSearchQueryIsTrimmedAndLengthLimited() {
        val result = RequestValidation.validateSearchQuery("  hello world  ")
        assertTrue(result.isSuccess)
        assertEquals("hello world", result.getOrThrow())
    }

    @Test
    fun testBlankSearchQueryIsRejected() {
        val result = RequestValidation.validateSearchQuery("   ")
        assertTrue(result.isFailure)
    }

    @Test
    fun testOverlongSearchQueryIsRejected() {
        val longQuery = "a".repeat(501)
        val result = RequestValidation.validateSearchQuery(longQuery)
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidTagIsAccepted() {
        val result = RequestValidation.validateTag("kotlin")
        assertTrue(result.isSuccess)
        assertEquals("kotlin", result.getOrThrow())
    }

    @Test
    fun testInvalidTagIsRejected() {
        val result = RequestValidation.validateTag("<script>")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidCategoryIsAccepted() {
        val result = RequestValidation.validateCategory("technology")
        assertTrue(result.isSuccess)
        assertEquals("technology", result.getOrThrow())
    }

    @Test
    fun testMonthOutsideRangeIsRejected() {
        val tooLow = RequestValidation.validateMonth(0)
        assertTrue(tooLow.isFailure)

        val tooHigh = RequestValidation.validateMonth(13)
        assertTrue(tooHigh.isFailure)
    }

    @Test
    fun testValidMonthIsAccepted() {
        val result = RequestValidation.validateMonth(6)
        assertTrue(result.isSuccess)
        assertEquals(6, result.getOrThrow())
    }

    @Test
    fun testYearOutsideRangeIsRejected() {
        val tooLow = RequestValidation.validateYear(1800)
        assertTrue(tooLow.isFailure)

        val tooHigh = RequestValidation.validateYear(4000)
        assertTrue(tooHigh.isFailure)
    }

    @Test
    fun testValidYearIsAccepted() {
        val result = RequestValidation.validateYear(2024)
        assertTrue(result.isSuccess)
        assertEquals(2024, result.getOrThrow())
    }

    @Test
    fun testValidAuthorIdIsAccepted() {
        val result = RequestValidation.validateAuthorId("john-doe")
        assertTrue(result.isSuccess)
        assertEquals("john-doe", result.getOrThrow())
    }

    @Test
    fun testMaxResultsIsClamped() {
        val tooLow = RequestValidation.validateMaxResults(-1)
        assertTrue(tooLow.isSuccess)
        assertEquals(1, tooLow.getOrThrow())

        val tooHigh = RequestValidation.validateMaxResults(500)
        assertTrue(tooHigh.isSuccess)
        assertEquals(100, tooHigh.getOrThrow())
    }
}
