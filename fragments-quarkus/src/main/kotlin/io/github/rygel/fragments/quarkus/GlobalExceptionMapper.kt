package io.github.rygel.fragments.quarkus

import io.github.rygel.fragments.adapter.ErrorResponse
import io.github.rygel.fragments.adapter.FragmentsEngine
import jakarta.inject.Inject
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response
import jakarta.ws.rs.ext.ExceptionMapper
import jakarta.ws.rs.ext.Provider
import org.slf4j.LoggerFactory

@Provider
class GlobalExceptionMapper
    @Inject
    constructor(
        private val engine: FragmentsEngine,
    ) : ExceptionMapper<Exception> {
        private val logger = LoggerFactory.getLogger(GlobalExceptionMapper::class.java)

        override fun toResponse(exception: Exception): Response {
            val (status, body) = ErrorResponse.fromException(exception)
            when {
                status < 500 -> logger.warn("Client error: {}", exception.message)
                else -> logger.error("Server error", exception)
            }
            val responseBuilder =
                Response
                    .status(status)
                    .entity(body)
                    .type(MediaType.APPLICATION_JSON_TYPE)
            engine.securityHeaders().forEach { (name, value) ->
                responseBuilder.header(name, value)
            }
            return responseBuilder.build()
        }
    }
