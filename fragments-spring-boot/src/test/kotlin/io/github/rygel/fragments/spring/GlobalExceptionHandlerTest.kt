package io.github.rygel.fragments.spring

import io.github.rygel.fragments.FragmentError
import io.github.rygel.fragments.adapter.ErrorResponse
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.core.MethodParameter
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import java.lang.reflect.Method

class GlobalExceptionHandlerTest {
    private val handler = GlobalExceptionHandler()

    @Suppress("unused")
    fun dummyMethod(year: Int) {}

    private fun createTypeMismatchException(
        name: String,
        value: Any?,
    ): MethodArgumentTypeMismatchException {
        val method: Method = GlobalExceptionHandlerTest::class.java.getDeclaredMethod("dummyMethod", Int::class.javaPrimitiveType)
        val param = MethodParameter(method, 0)
        return MethodArgumentTypeMismatchException(value, Int::class.java, name, param, null)
    }

    @Test
    fun testHandleTypeMismatchReturns400() {
        val ex = createTypeMismatchException("year", "bad")
        val response = handler.handleTypeMismatch(ex)
        assertEquals(400, response.statusCode.value())
        val body = response.body!!
        assertEquals("Bad Request", body.error)
        assertTrue(body.message.contains("year"))
        assertTrue(body.message.contains("bad"))
    }

    @Test
    fun testHandleExceptionValidationFailedReturns400() {
        val ex = FragmentError.ValidationFailed("bad slug")
        val response = handler.handleException(ex)
        assertEquals(400, response.statusCode.value())
        assertEquals("Bad Request", response.body!!.error)
    }

    @Test
    fun testHandleExceptionNotFoundReturns404() {
        val ex = FragmentError.NotFound("missing")
        val response = handler.handleException(ex)
        assertEquals(404, response.statusCode.value())
        assertEquals("Not Found", response.body!!.error)
    }

    @Test
    fun testHandleExceptionGenericReturns500() {
        val ex = RuntimeException("boom")
        val response = handler.handleException(ex)
        assertEquals(500, response.statusCode.value())
        assertEquals("Internal Server Error", response.body!!.error)
    }

    @Test
    fun testHandleExceptionIllegalArgumentExceptionReturns400() {
        val ex = IllegalArgumentException("bad arg")
        val response = handler.handleException(ex)
        assertEquals(400, response.statusCode.value())
        assertEquals("Bad Request", response.body!!.error)
    }
}
