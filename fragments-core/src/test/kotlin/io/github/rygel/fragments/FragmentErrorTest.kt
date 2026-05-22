package io.github.rygel.fragments

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class FragmentErrorTest {
    @Test
    fun notFoundContainsSlug() {
        val error = FragmentError.NotFound("my-slug")
        assertEquals("my-slug", error.slug)
        assertTrue(error.message!!.contains("my-slug"))
    }

    @Test
    fun invalidTransitionContainsDetails() {
        val error =
            FragmentError.InvalidTransition(
                from = FragmentStatus.DRAFT,
                to = FragmentStatus.ARCHIVED,
                slug = "test",
            )
        assertEquals(FragmentStatus.DRAFT, error.from)
        assertEquals(FragmentStatus.ARCHIVED, error.to)
        assertEquals("test", error.slug)
        assertTrue(error.message!!.contains("DRAFT"))
        assertTrue(error.message!!.contains("ARCHIVED"))
    }

    @Test
    fun ioErrorWrapsCause() {
        val cause = IOException("disk full")
        val error = FragmentError.IoError("writing fragment", cause)
        assertEquals("writing fragment", error.detail)
        assertEquals(cause, error.cause)
    }

    @Test
    fun readOnlyContainsOperation() {
        val error = FragmentError.ReadOnly("updateFragmentStatus")
        assertEquals("updateFragmentStatus", error.operation)
    }

    @Test
    fun validationFailedCarriesMessage() {
        val error = FragmentError.ValidationFailed("Slug must not be blank")
        assertEquals("Slug must not be blank", error.message)
    }

    @Test
    fun allSubtypesAreFragmentErrors() {
        val errors =
            listOf(
                FragmentError.NotFound("a"),
                FragmentError.InvalidTransition(FragmentStatus.DRAFT, FragmentStatus.PUBLISHED, "b"),
                FragmentError.IoError("x", IOException("err")),
                FragmentError.ReadOnly("op"),
                FragmentError.ValidationFailed("msg"),
            )
        errors.forEach { assertNotNull(it.message) }
    }

    @Test
    fun worksInResultFailure() {
        val result: Result<String> = Result.failure(FragmentError.NotFound("missing"))
        assertTrue(result.isFailure)
        val error = result.exceptionOrNull()
        assertNotNull(error)
        assertTrue(error is FragmentError.NotFound)
        assertEquals("missing", (error as FragmentError.NotFound).slug)
    }
}
