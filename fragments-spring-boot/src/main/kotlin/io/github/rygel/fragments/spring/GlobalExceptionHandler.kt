package io.github.rygel.fragments.spring

import io.github.rygel.fragments.FragmentError
import io.github.rygel.fragments.adapter.ErrorResponse
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ControllerAdvice
import org.springframework.web.bind.annotation.ExceptionHandler

@ControllerAdvice
class GlobalExceptionHandler {
    private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    @ExceptionHandler(FragmentError.ValidationFailed::class)
    fun handleBadRequest(e: FragmentError.ValidationFailed): ResponseEntity<ErrorResponse> {
        logger.warn("Bad request: {}", e.message)
        return ResponseEntity
            .status(HttpStatus.BAD_REQUEST)
            .body(ErrorResponse(400, "Bad Request", e.message ?: "Invalid request"))
    }

    @ExceptionHandler(FragmentError.NotFound::class)
    fun handleNotFound(e: FragmentError.NotFound): ResponseEntity<ErrorResponse> {
        logger.warn("Not found: {}", e.message)
        return ResponseEntity
            .status(HttpStatus.NOT_FOUND)
            .body(ErrorResponse(404, "Not Found", e.message ?: "Resource not found"))
    }

    @ExceptionHandler(FragmentError::class)
    fun handleFragmentError(e: FragmentError): ResponseEntity<ErrorResponse> {
        logger.error("Fragment error", e)
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ErrorResponse(500, "Internal Server Error", "An unexpected error occurred"))
    }

    @ExceptionHandler(Exception::class)
    fun handleGeneral(e: Exception): ResponseEntity<ErrorResponse> {
        logger.error("Unhandled exception", e)
        return ResponseEntity
            .status(HttpStatus.INTERNAL_SERVER_ERROR)
            .body(ErrorResponse(500, "Internal Server Error", "An unexpected error occurred"))
    }
}
