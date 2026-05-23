package io.github.rygel.fragments.spring

import io.github.rygel.fragments.adapter.ErrorResponse
import org.slf4j.LoggerFactory
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.ExceptionHandler

@ControllerAdvice
class GlobalExceptionHandler {
    private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    @ExceptionHandler(Exception::class)
    fun handleException(e: Exception): ResponseEntity<ErrorResponse> {
        val (status, body) = ErrorResponse.fromException(e)
        when {
            status < 500 -> logger.warn("Client error: {}", e.message)
            else -> logger.error("Server error", e)
        }
        return ResponseEntity.status(status).body(body)
    }
}
