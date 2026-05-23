package io.github.rygel.fragments.micronaut

import io.github.rygel.fragments.adapter.ErrorResponse
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpResponse
import io.micronaut.http.HttpStatus
import io.micronaut.http.server.exceptions.ExceptionHandler
import jakarta.inject.Singleton
import org.slf4j.LoggerFactory

@Singleton
class GlobalExceptionHandler : ExceptionHandler<Exception, HttpResponse<ErrorResponse>> {
    private val logger = LoggerFactory.getLogger(GlobalExceptionHandler::class.java)

    override fun handle(
        request: HttpRequest<*>,
        exception: Exception,
    ): HttpResponse<ErrorResponse> {
        val (status, body) = ErrorResponse.fromException(exception)
        when {
            status < 500 -> logger.warn("Client error: {}", exception.message)
            else -> logger.error("Server error", exception)
        }
        return HttpResponse
            .status<ErrorResponse>(HttpStatus.valueOf(status))
            .body(body)
    }
}
