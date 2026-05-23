package io.github.rygel.fragments.adapter

import io.github.rygel.fragments.FragmentError

data class ErrorResponse(
    val status: Int,
    val error: String,
    val message: String,
) {
    companion object {
        fun badRequest(message: String) = ErrorResponse(400, "Bad Request", message)

        fun notFound(message: String) = ErrorResponse(404, "Not Found", message)

        fun internalError() = ErrorResponse(500, "Internal Server Error", "An unexpected error occurred")

        fun fromException(e: Exception): Pair<Int, ErrorResponse> =
            when (e) {
                is FragmentError.ValidationFailed -> {
                    400 to badRequest(e.message ?: "Invalid request")
                }

                is FragmentError.NotFound -> {
                    404 to notFound(e.message ?: "Resource not found")
                }

                is IllegalArgumentException -> {
                    400 to badRequest(e.message ?: "Invalid request")
                }

                is FragmentError -> {
                    500 to internalError()
                }

                else -> {
                    500 to internalError()
                }
            }
    }
}
