package io.github.rygel.fragments.quarkus

import io.github.rygel.fragments.adapter.ErrorResponse
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import jakarta.ws.rs.ext.ExceptionMapper
import jakarta.ws.rs.ext.Provider
import org.slf4j.LoggerFactory

@Provider
class GlobalExceptionMapper : ExceptionMapper<Exception> {
    private val logger = LoggerFactory.getLogger(GlobalExceptionMapper::class.java)

    override fun toResponse(exception: Exception): Response {
        val (status, body) = ErrorResponse.fromException(exception)
        when {
            status < 500 -> logger.warn("Client error: {}", exception.message)
            else -> logger.error("Server error", exception)
        }
        return Response
            .status(status)
            .entity(body)
            .type(MediaType.APPLICATION_JSON_TYPE)
            .build()
    }
}
