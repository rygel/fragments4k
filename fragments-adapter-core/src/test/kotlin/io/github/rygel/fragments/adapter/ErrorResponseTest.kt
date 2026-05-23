package io.github.rygel.fragments.adapter

import io.github.rygel.fragments.FragmentError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ErrorResponseTest {
    @Test
    fun testBadRequestFactory() {
        val resp = ErrorResponse.badRequest("missing field")
        assertEquals(400, resp.status)
        assertEquals("Bad Request", resp.error)
        assertEquals("missing field", resp.message)
    }

    @Test
    fun testNotFoundFactory() {
        val resp = ErrorResponse.notFound("no such page")
        assertEquals(404, resp.status)
        assertEquals("Not Found", resp.error)
        assertEquals("no such page", resp.message)
    }

    @Test
    fun testInternalErrorFactory() {
        val resp = ErrorResponse.internalError()
        assertEquals(500, resp.status)
        assertEquals("Internal Server Error", resp.error)
        assertEquals("An unexpected error occurred", resp.message)
    }

    @Test
    fun testFromExceptionValidationFailed() {
        val e = FragmentError.ValidationFailed("bad input")
        val (status, body) = ErrorResponse.fromException(e)
        assertEquals(400, status)
        assertEquals("Bad Request", body.error)
        assertEquals("bad input", body.message)
    }

    @Test
    fun testFromExceptionValidationFailedEmptyMessageUsesFallback() {
        val e = FragmentError.ValidationFailed("custom msg")
        val (_, body) = ErrorResponse.fromException(e)
        assertEquals("custom msg", body.message)
    }

    @Test
    fun testFromExceptionNotFound() {
        val e = FragmentError.NotFound("my-slug")
        val (status, body) = ErrorResponse.fromException(e)
        assertEquals(404, status)
        assertEquals("Not Found", body.error)
    }

    @Test
    fun testFromExceptionIllegalArgumentException() {
        val e = IllegalArgumentException("invalid param")
        val (status, body) = ErrorResponse.fromException(e)
        assertEquals(400, status)
        assertEquals("Bad Request", body.error)
        assertEquals("invalid param", body.message)
    }

    @Test
    fun testFromExceptionIllegalArgumentExceptionNullMessage() {
        val e = IllegalArgumentException(null as String?)
        val (_, body) = ErrorResponse.fromException(e)
        assertEquals("Invalid request", body.message)
    }

    @Test
    fun testFromExceptionGenericFragmentError() {
        val e = FragmentError.ReadOnly("write")
        val (status, body) = ErrorResponse.fromException(e)
        assertEquals(500, status)
        assertEquals("Internal Server Error", body.error)
    }

    @Test
    fun testFromExceptionGenericException() {
        val e = RuntimeException("boom")
        val (status, body) = ErrorResponse.fromException(e)
        assertEquals(500, status)
        assertEquals("Internal Server Error", body.error)
        assertEquals("An unexpected error occurred", body.message)
    }
}
