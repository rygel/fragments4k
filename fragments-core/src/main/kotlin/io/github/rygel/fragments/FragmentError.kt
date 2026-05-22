package io.github.rygel.fragments

import java.io.IOException

sealed class FragmentError(
    message: String,
) : Exception(message) {
    data class NotFound(
        val slug: String,
    ) : FragmentError("Fragment not found: $slug")

    data class InvalidTransition(
        val from: FragmentStatus,
        val to: FragmentStatus,
        val slug: String,
    ) : FragmentError("Invalid transition from $from to $to for fragment: $slug")

    data class IoError(
        val detail: String,
        override val cause: IOException,
    ) : FragmentError("I/O error: $detail")

    data class ReadOnly(
        val operation: String,
    ) : FragmentError("Read-only repository cannot perform: $operation")

    data class ValidationFailed(
        override val message: String,
    ) : FragmentError(message)
}
