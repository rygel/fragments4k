package io.github.rygel.fragments.adapter

import io.github.rygel.fragments.FragmentError
import io.github.rygel.fragments.PathSafety

object RequestValidation {
    private val SLUG_PATTERN = PathSafety.SLUG_PATTERN
    private const val SLUG_MAX_LENGTH = PathSafety.SLUG_MAX_LENGTH
    private const val QUERY_MAX_LENGTH = 500
    private const val PAGE_MIN = 1
    private const val PAGE_MAX = 10000
    private const val AUTOCOMPLETE_MIN = 1
    private const val AUTOCOMPLETE_MAX = 50
    private const val MAX_RESULTS_MIN = 1
    private const val MAX_RESULTS_MAX = 100
    private const val YEAR_MIN = 1970
    private const val YEAR_MAX = 3000

    fun validateSlug(slug: String): Result<String> {
        if (slug.isBlank()) {
            return Result.failure(FragmentError.ValidationFailed("Slug must not be blank"))
        }
        if (slug.length > SLUG_MAX_LENGTH) {
            return Result.failure(FragmentError.ValidationFailed("Slug exceeds maximum length of $SLUG_MAX_LENGTH"))
        }
        if (!SLUG_PATTERN.matches(slug)) {
            return Result.failure(FragmentError.ValidationFailed("Slug contains invalid characters"))
        }
        return Result.success(slug)
    }

    fun validateTag(tag: String): Result<String> = validateSlugLike(tag, "Tag")

    fun validateCategory(category: String): Result<String> = validateSlugLike(category, "Category")

    fun validateAuthorId(authorId: String): Result<String> = validateSlugLike(authorId, "Author ID")

    fun validatePage(page: Int): Result<Int> {
        val clamped = page.coerceIn(PAGE_MIN, PAGE_MAX)
        return Result.success(clamped)
    }

    fun validateMonth(month: Int): Result<Int> {
        if (month < 1 || month > 12) {
            return Result.failure(FragmentError.ValidationFailed("Month must be between 1 and 12"))
        }
        return Result.success(month)
    }

    fun validateYear(year: Int): Result<Int> {
        if (year < YEAR_MIN || year > YEAR_MAX) {
            return Result.failure(FragmentError.ValidationFailed("Year must be between $YEAR_MIN and $YEAR_MAX"))
        }
        return Result.success(year)
    }

    fun validateSearchQuery(query: String): Result<String> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            return Result.failure(FragmentError.ValidationFailed("Search query must not be blank"))
        }
        if (trimmed.length > QUERY_MAX_LENGTH) {
            return Result.failure(FragmentError.ValidationFailed("Search query exceeds maximum length of $QUERY_MAX_LENGTH"))
        }
        return Result.success(trimmed)
    }

    fun validateAutocompleteLimit(limit: Int): Result<Int> {
        val clamped = limit.coerceIn(AUTOCOMPLETE_MIN, AUTOCOMPLETE_MAX)
        return Result.success(clamped)
    }

    fun validateMaxResults(maxResults: Int): Result<Int> {
        val clamped = maxResults.coerceIn(MAX_RESULTS_MIN, MAX_RESULTS_MAX)
        return Result.success(clamped)
    }

    private fun validateSlugLike(
        value: String,
        fieldName: String,
    ): Result<String> {
        if (value.isBlank()) {
            return Result.failure(FragmentError.ValidationFailed("$fieldName must not be blank"))
        }
        if (value.length > SLUG_MAX_LENGTH) {
            return Result.failure(FragmentError.ValidationFailed("$fieldName exceeds maximum length of $SLUG_MAX_LENGTH"))
        }
        if (!SLUG_PATTERN.matches(value)) {
            return Result.failure(FragmentError.ValidationFailed("$fieldName contains invalid characters"))
        }
        return Result.success(value)
    }
}
