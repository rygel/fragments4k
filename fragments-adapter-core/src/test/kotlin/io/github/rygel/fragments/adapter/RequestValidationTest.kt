package io.github.rygel.fragments.adapter

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RequestValidationTest {

    @Test
    fun testValidateSlugAcceptsValidSlug() {
        val result = RequestValidation.validateSlug("hello-world")
        assertEquals("hello-world", result.getOrThrow())
    }

    @Test
    fun testValidateSlugAcceptsSimpleSlug() {
        val result = RequestValidation.validateSlug("test")
        assertTrue(result.isSuccess)
    }

    @Test
    fun testValidateSlugAcceptsNumericSlug() {
        val result = RequestValidation.validateSlug("123")
        assertTrue(result.isSuccess)
    }

    @Test
    fun testValidateSlugRejectsBlank() {
        val result = RequestValidation.validateSlug("")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsWhitespace() {
        val result = RequestValidation.validateSlug("   ")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsTooLong() {
        val result = RequestValidation.validateSlug("a".repeat(129))
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugAcceptsMaxLength() {
        val result = RequestValidation.validateSlug("a".repeat(128))
        assertTrue(result.isSuccess)
    }

    @Test
    fun testValidateSlugRejectsUppercase() {
        val result = RequestValidation.validateSlug("Hello-World")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsSpecialChars() {
        val result = RequestValidation.validateSlug("hello_world")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsDots() {
        val result = RequestValidation.validateSlug("hello.world")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsTrailingHyphen() {
        val result = RequestValidation.validateSlug("hello-")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSlugRejectsLeadingHyphen() {
        val result = RequestValidation.validateSlug("-hello")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateTagAcceptsValidTag() {
        val result = RequestValidation.validateTag("kotlin")
        assertEquals("kotlin", result.getOrThrow())
    }

    @Test
    fun testValidateTagRejectsBlank() {
        val result = RequestValidation.validateTag("")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateTagRejectsInvalidChars() {
        val result = RequestValidation.validateTag("Kotlin")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateCategoryAcceptsValid() {
        val result = RequestValidation.validateCategory("technology")
        assertEquals("technology", result.getOrThrow())
    }

    @Test
    fun testValidateCategoryRejectsBlank() {
        val result = RequestValidation.validateCategory("")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateAuthorIdAcceptsValid() {
        val result = RequestValidation.validateAuthorId("john-doe")
        assertEquals("john-doe", result.getOrThrow())
    }

    @Test
    fun testValidateAuthorIdRejectsBlank() {
        val result = RequestValidation.validateAuthorId("")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidatePageAcceptsValid() {
        val result = RequestValidation.validatePage(5)
        assertEquals(5, result.getOrThrow())
    }

    @Test
    fun testValidatePageClampsBelowMinimum() {
        val result = RequestValidation.validatePage(0)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidatePageClampsNegative() {
        val result = RequestValidation.validatePage(-1)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidatePageClampsAboveMaximum() {
        val result = RequestValidation.validatePage(10001)
        assertEquals(10000, result.getOrThrow())
    }

    @Test
    fun testValidatePageAcceptsMinimum() {
        val result = RequestValidation.validatePage(1)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidatePageAcceptsMaximum() {
        val result = RequestValidation.validatePage(10000)
        assertEquals(10000, result.getOrThrow())
    }

    @Test
    fun testValidateMonthAcceptsValid() {
        val result = RequestValidation.validateMonth(6)
        assertEquals(6, result.getOrThrow())
    }

    @Test
    fun testValidateMonthAcceptsJanuary() {
        val result = RequestValidation.validateMonth(1)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidateMonthAcceptsDecember() {
        val result = RequestValidation.validateMonth(12)
        assertEquals(12, result.getOrThrow())
    }

    @Test
    fun testValidateMonthRejectsZero() {
        val result = RequestValidation.validateMonth(0)
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateMonthRejectsThirteen() {
        val result = RequestValidation.validateMonth(13)
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateMonthRejectsNegative() {
        val result = RequestValidation.validateMonth(-1)
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateYearAcceptsValid() {
        val result = RequestValidation.validateYear(2024)
        assertEquals(2024, result.getOrThrow())
    }

    @Test
    fun testValidateYearAcceptsMinimum() {
        val result = RequestValidation.validateYear(1970)
        assertEquals(1970, result.getOrThrow())
    }

    @Test
    fun testValidateYearAcceptsMaximum() {
        val result = RequestValidation.validateYear(3000)
        assertEquals(3000, result.getOrThrow())
    }

    @Test
    fun testValidateYearRejectsBelowMinimum() {
        val result = RequestValidation.validateYear(1969)
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateYearRejectsAboveMaximum() {
        val result = RequestValidation.validateYear(3001)
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSearchQueryAcceptsValid() {
        val result = RequestValidation.validateSearchQuery("kotlin coroutines")
        assertEquals("kotlin coroutines", result.getOrThrow())
    }

    @Test
    fun testValidateSearchQueryTrimsWhitespace() {
        val result = RequestValidation.validateSearchQuery("  kotlin  ")
        assertEquals("kotlin", result.getOrThrow())
    }

    @Test
    fun testValidateSearchQueryRejectsBlank() {
        val result = RequestValidation.validateSearchQuery("")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSearchQueryRejectsWhitespaceOnly() {
        val result = RequestValidation.validateSearchQuery("   ")
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSearchQueryRejectsTooLong() {
        val result = RequestValidation.validateSearchQuery("a".repeat(501))
        assertTrue(result.isFailure)
    }

    @Test
    fun testValidateSearchQueryAcceptsMaxLength() {
        val result = RequestValidation.validateSearchQuery("a".repeat(500))
        assertTrue(result.isSuccess)
    }

    @Test
    fun testValidateAutocompleteLimitAcceptsValid() {
        val result = RequestValidation.validateAutocompleteLimit(10)
        assertEquals(10, result.getOrThrow())
    }

    @Test
    fun testValidateAutocompleteLimitClampsBelowMinimum() {
        val result = RequestValidation.validateAutocompleteLimit(0)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidateAutocompleteLimitClampsAboveMaximum() {
        val result = RequestValidation.validateAutocompleteLimit(100)
        assertEquals(50, result.getOrThrow())
    }

    @Test
    fun testValidateAutocompleteLimitAcceptsMinimum() {
        val result = RequestValidation.validateAutocompleteLimit(1)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidateAutocompleteLimitAcceptsMaximum() {
        val result = RequestValidation.validateAutocompleteLimit(50)
        assertEquals(50, result.getOrThrow())
    }

    @Test
    fun testValidateMaxResultsAcceptsValid() {
        val result = RequestValidation.validateMaxResults(25)
        assertEquals(25, result.getOrThrow())
    }

    @Test
    fun testValidateMaxResultsClampsBelowMinimum() {
        val result = RequestValidation.validateMaxResults(0)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidateMaxResultsClampsAboveMaximum() {
        val result = RequestValidation.validateMaxResults(200)
        assertEquals(100, result.getOrThrow())
    }

    @Test
    fun testValidateMaxResultsAcceptsMinimum() {
        val result = RequestValidation.validateMaxResults(1)
        assertEquals(1, result.getOrThrow())
    }

    @Test
    fun testValidateMaxResultsAcceptsMaximum() {
        val result = RequestValidation.validateMaxResults(100)
        assertEquals(100, result.getOrThrow())
    }
}
