package io.github.rygel.fragments.micronaut

import io.github.rygel.fragments.FragmentError
import io.github.rygel.fragments.adapter.ErrorResponse
import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.static.StaticPageEngine
import io.github.rygel.fragments.test.InMemoryFragmentRepository
import io.micronaut.http.HttpRequest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class GlobalExceptionHandlerMicronautTest {
    private lateinit var handler: GlobalExceptionHandler
    private lateinit var engine: FragmentsEngine
    private val mockRequest: HttpRequest<Any> = HttpRequest.GET("/test")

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
        handler = GlobalExceptionHandler(engine)
    }

    @Test
    fun testValidationFailedReturns400() {
        val ex = FragmentError.ValidationFailed("bad")
        val response = handler.handle(mockRequest, ex)
        assertEquals(400, response.status.code)
        val body = response.body.get() as ErrorResponse
        assertEquals("Bad Request", body.error)
    }

    @Test
    fun testNotFoundReturns404() {
        val ex = FragmentError.NotFound("gone")
        val response = handler.handle(mockRequest, ex)
        assertEquals(404, response.status.code)
    }

    @Test
    fun testGenericExceptionReturns500() {
        val ex = RuntimeException("boom")
        val response = handler.handle(mockRequest, ex)
        assertEquals(500, response.status.code)
    }

    @Test
    fun testResponseIncludesSecurityHeaders() {
        val ex = FragmentError.NotFound("test")
        val response = handler.handle(mockRequest, ex)
        val headers = response.headers
        assertTrue(headers.contains("Content-Security-Policy"))
        assertTrue(headers.contains("X-Content-Type-Options"))
        assertTrue(headers.contains("X-Frame-Options"))
    }

    @Test
    fun testIllegalArgumentExceptionReturns400() {
        val ex = IllegalArgumentException("bad arg")
        val response = handler.handle(mockRequest, ex)
        assertEquals(400, response.status.code)
        val body = response.body.get() as ErrorResponse
        assertEquals("Bad Request", body.error)
    }
}
