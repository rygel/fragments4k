# Consolidated Error Handling Design

**Date**: 2026-05-22
**Status**: Approved

## Problem

Error handling across fragments4k is inconsistent and untyped:

- **Read operations** return `null` for "not found"
- **Write operations** return `Result<T>` with untyped failures (`IllegalArgumentException`, `IllegalStateException`, `IOException`)
- **Validation** uses a custom `ValidationResult<T>` that bridges to `throw IllegalArgumentException`
- **HTTP adapters** catch generic exception types (`IAE→400`, `NoSuchElementException→404`, `Exception→500`)
- **No domain error types** — callers cannot distinguish failure reasons without string matching

## Approach

Introduce a sealed `FragmentError` hierarchy that extends `Exception`. Keep `Result<T>` for writes and `T?` for reads. Replace `ValidationResult<T>` with `Result<T>`. Update all layers to use typed errors.

## Design

### 1. `FragmentError` sealed hierarchy

New file: `fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentError.kt`

```kotlin
sealed class FragmentError(message: String) : Exception(message) {
    data class NotFound(val slug: String) : FragmentError("Fragment not found: $slug")
    data class InvalidTransition(
        val from: FragmentStatus,
        val to: FragmentStatus,
        val slug: String,
    ) : FragmentError("Invalid transition from $from to $to for fragment: $slug")
    data class IoError(
        val detail: String,
        override val cause: IOException,
    ) : FragmentError("I/O error: $detail")
    data class ReadOnly(val operation: String) : FragmentError("Read-only repository cannot perform: $operation")
    data class ValidationFailed(override val message: String) : FragmentError(message)
}
```

Extends `Exception` because Kotlin's `Result<T>` only holds `Throwable` failures. This avoids introducing a custom `Either` type or Arrow dependency.

### 2. Repository layer

**Read operations**: No change. Return `T?` for "not found" — idiomatic Kotlin.

**Write operations**: Replace generic exceptions in `Result.failure(...)`:

| Before | After |
|--------|-------|
| `Result.failure(IllegalArgumentException("Fragment not found: $slug"))` | `Result.failure(FragmentError.NotFound(slug))` |
| `Result.failure(IllegalStateException("Invalid transition..."))` | `Result.failure(FragmentError.InvalidTransition(...))` |
| `Result.failure(IOException("Failed to...", cause))` | `Result.failure(FragmentError.IoError(detail, cause))` |
| `Result.failure(UnsupportedOperationException("Read-only..."))` | `Result.failure(FragmentError.ReadOnly(operation))` |

**Parse operations**: No change. Catch-and-return-null/empty is internal resilience, not domain errors.

**Affected implementations**: `FileSystemFragmentRepository`, `ClasspathFragmentRepository`, `InMemoryFragmentRepository`.

### 3. Engine & Validation layer

**Delete `ValidationResult<T>`**: Replace with `Result<T>`.

| Before | After |
|--------|-------|
| `ValidationResult(value, isValid = false, errorMessage = msg)` | `Result.failure(FragmentError.ValidationFailed(msg))` |
| `ValidationResult(value)` | `Result.success(value)` |

**`RequestValidation`**: All methods return `Result<T>` instead of `ValidationResult<T>`. Methods that clamp values (e.g. `validatePage`) return `Result.success(clamped)`.

**`FragmentsEngine`**: Methods that currently do:
```kotlin
val vr = RequestValidation.validateSlug(slug)
vr.takeIf { it.isValid } ?: throw IllegalArgumentException(vr.errorMessage)
```
Become:
```kotlin
val slug = RequestValidation.validateSlug(slug).getOrThrow()
```

For null-returns from repo reads that become `NoSuchElementException`, switch to `FragmentError.NotFound`:
```kotlin
// Before
fragment ?: throw NoSuchElementException("Page not found: $slug")
// After
fragment ?: throw FragmentError.NotFound(slug)
```

### 4. HTTP adapter layer

All 5 adapters (http4k, Spring, Quarkus, Micronaut, Javalin) update their exception handlers:

```kotlin
// Before
catch (e: IllegalArgumentException) -> 400
catch (e: NoSuchElementException) -> 404
catch (e: Exception) -> 500

// After
catch (e: FragmentError.ValidationFailed) -> 400
catch (e: FragmentError.NotFound) -> 404
catch (e: FragmentError) -> 500
catch (e: Exception) -> 500
```

`ErrorResponse` DTO stays unchanged.

### 5. What does NOT change

- `ScheduledPublicationJob` / `ScheduledPublicationResult` — already consume `Result<Fragment>`, typed errors flow through automatically
- Parse operations — catch-and-degrade stays as-is
- `LiveReloadManager` — I/O errors in watch service are unrelated to domain errors
- `BasicImageOptimizer` — image processing errors are not domain errors
- `PathSafety` — low-level path validation stays with `require()` / `IllegalArgumentException`
- `LuceneSearchEngine` — search parse errors stay internal

## Files changed

### New
- `fragments-core/.../FragmentError.kt` — sealed error hierarchy

### Modified
- `fragments-core/.../FragmentRepository.kt` — update KDoc to reference `FragmentError`
- `fragments-core/.../FileSystemFragmentRepository.kt` — use `FragmentError` subtypes in `Result.failure`
- `fragments-core/.../ClasspathFragmentRepository.kt` — use `FragmentError.ReadOnly`, `FragmentError.NotFound`
- `fragments-test-data-factories/.../InMemoryFragmentRepository.kt` — use `FragmentError` subtypes
- `fragments-adapter-core/.../RequestValidation.kt` — return `Result<T>` instead of `ValidationResult<T>`
- `fragments-adapter-core/.../FragmentsEngine.kt` — consume `Result<T>` from validation, throw `FragmentError.NotFound`
- `fragments-adapter-core/.../ErrorResponse.kt` — no change
- `fragments-http4k/.../FragmentsHttp4kAdapter.kt` — catch `FragmentError` subtypes
- Spring adapter global exception handler
- Quarkus adapter global exception mapper
- Micronaut adapter global exception handler
- Javalin adapter exception handler

### Deleted
- `fragments-adapter-core/.../ValidationResult.kt` — absorbed into `Result<T>`

## Testing

- New unit tests for `FragmentError` subtypes (message formatting, equality)
- Update `InMemoryFragmentRepositoryTest` — assert on `FragmentError` subtypes instead of `result.isFailure`
- Update `FragmentParserTest` — no change (parser doesn't use `FragmentError`)
- Integration tests: error responses still return correct HTTP status codes and JSON bodies
