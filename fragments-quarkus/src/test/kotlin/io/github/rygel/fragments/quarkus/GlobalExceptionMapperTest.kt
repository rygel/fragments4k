package io.github.rygel.fragments.quarkus

import io.github.rygel.fragments.FragmentError
import io.github.rygel.fragments.adapter.ErrorResponse
import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.static.StaticPageEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import jakarta.ws.rs.core.MediaType
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class GlobalExceptionMapperTest {
    private lateinit var mapper: GlobalExceptionMapper
    private lateinit var engine: FragmentsEngine

    @BeforeEach
    fun setUp() {
        val repo = InMemoryFragmentRepository()
        val staticEngine = StaticPageEngine(repo)
        val blogEngine = BlogEngine(repo)
        engine =
            FragmentsEngine(
                staticEngine = staticEngine,
                blogEngine = blogEngine,
                siteUrl = "https://example.com",
            )
        mapper = GlobalExceptionMapper(engine)
    }

    @Test
    fun testValidationFailedReturns400() {
        val ex = FragmentError.ValidationFailed("bad input")
        val response = mapper.toResponse(ex)
        assertEquals(400, response.status)
        assertEquals(MediaType.APPLICATION_JSON_TYPE, response.mediaType)
    }

    @Test
    fun testNotFoundReturns404() {
        val ex = FragmentError.NotFound("gone")
        val response = mapper.toResponse(ex)
        assertEquals(404, response.status)
    }

    @Test
    fun testGenericExceptionReturns500() {
        val ex = RuntimeException("boom")
        val response = mapper.toResponse(ex)
        assertEquals(500, response.status)
    }

    @Test
    fun testResponseIncludesSecurityHeaders() {
        val ex = FragmentError.NotFound("test")
        val response = mapper.toResponse(ex)
        val headerNames =
            response.headers.keys
                .map { it.lowercase() }
                .toSet()
        assertTrue(headerNames.contains("content-security-policy"))
        assertTrue(headerNames.contains("x-content-type-options"))
        assertTrue(headerNames.contains("x-frame-options"))
    }

    @Test
    fun testResponseIncludesHstsForHttpsSite() {
        val ex = FragmentError.NotFound("test")
        val response = mapper.toResponse(ex)
        val headerNames =
            response.headers.keys
                .map { it.lowercase() }
                .toSet()
        assertTrue(headerNames.contains("strict-transport-security"))
    }

    @Test
    fun testResponseEntityIsErrorResponse() {
        val ex = FragmentError.ValidationFailed("bad")
        val response = mapper.toResponse(ex)
        val entity = response.entity
        assertTrue(entity is ErrorResponse)
        assertEquals("Bad Request", (entity as ErrorResponse).error)
    }
}
