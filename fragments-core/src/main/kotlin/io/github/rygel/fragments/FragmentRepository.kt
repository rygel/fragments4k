package io.github.rygel.fragments

/**
 * Primary read/write contract for accessing and managing [Fragment] instances.
 *
 * Combines [FragmentReadRepository] (queries, reload, relationships) with
 * [FragmentWriteRepository] (status transitions, scheduling, expiry).
 *
 * The default implementation is [FileSystemFragmentRepository], which reads Markdown
 * files from a directory. Custom implementations can back this interface with a
 * database, CMS API, or in-memory store — use `fragments-test-data-factories` for
 * an `InMemoryFragmentRepository` suitable for tests.
 *
 * All operations are `suspend` functions and are safe to call from coroutine
 * contexts. Implementations are expected to run I/O on [kotlinx.coroutines.Dispatchers.IO].
 *
 * ## Authentication & Authorization
 *
 * The framework adapters (Spring Boot, Quarkus, Micronaut, Javalin, http4k) expose only
 * **read-only** HTTP endpoints. All write operations (create, update, delete, status changes)
 * are repository-level methods that are **not** exposed as HTTP endpoints. Consumers are
 * responsible for adding authentication to any custom endpoints that invoke write operations.
 *
 * ## Revision operations
 *
 * Revision operations are available on [FragmentRevisionRepository], which
 * [FileSystemFragmentRepository] delegates to internally. They are NOT on this interface —
 * depend on [FragmentRevisionRepository] directly if you need revision support.
 */
interface FragmentRepository :
    FragmentReadRepository,
    FragmentWriteRepository
