# Split FragmentRepository Interface Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Split `FragmentRepository` into `FragmentReadRepository` and `FragmentWriteRepository`, remove redundant revision methods, narrow consumer dependencies.

**Architecture:** Extract two sub-interfaces from the existing `FragmentRepository`. `FragmentRepository` extends both. Remove 3 revision methods (already on `FragmentRevisionRepository`). Migrate read-only consumers to `FragmentReadRepository`. `ClasspathFragmentRepository` implements only `FragmentReadRepository`.

**Tech Stack:** Kotlin 2.2.0, Maven, JUnit 5, ktlint

---

### Task 1: Create `FragmentReadRepository` interface

**Files:**
- Create: `fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentReadRepository.kt`

- [ ] **Step 1: Create the interface**

```kotlin
package io.github.rygel.fragments

import java.time.LocalDateTime
import java.time.ZoneOffset

interface FragmentReadRepository {
    suspend fun getAll(): List<Fragment>

    suspend fun getAllVisible(): List<Fragment>

    suspend fun getBySlug(slug: String): Fragment?

    suspend fun getByYearMonthAndSlug(
        year: String,
        month: String,
        slug: String,
    ): Fragment?

    suspend fun getByTag(tag: String): List<Fragment>

    suspend fun getByCategory(category: String): List<Fragment>

    suspend fun getByStatus(status: FragmentStatus): List<Fragment>

    suspend fun getByAuthor(authorId: String): List<Fragment>

    suspend fun getByAuthors(authorIds: List<String>): List<Fragment>

    suspend fun getRelationships(
        slug: String,
        config: RelationshipConfig = RelationshipConfig(),
    ): ContentRelationships?

    suspend fun getFragmentsExpiringSoon(threshold: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC).plusDays(7)): List<Fragment>

    suspend fun getScheduledFragmentsDueForPublication(threshold: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC)): List<Fragment>

    suspend fun reload()
}
```

Note: `getFragmentsExpiringSoon` and `getScheduledFragmentsDueForPublication` are read queries (they return `List<Fragment>`, not `Result`), so they go on the read interface. `reload()` is infrastructure but read-adjacent (forces re-read of backing store).

- [ ] **Step 2: Run compile check**

Run: `mvn compile -pl fragments-core -T 4`
Expected: PASS (new file, no consumers yet)

- [ ] **Step 3: Commit**

```bash
git add fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentReadRepository.kt
git commit -m "feat: add FragmentReadRepository interface"
```

---

### Task 2: Create `FragmentWriteRepository` interface

**Files:**
- Create: `fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentWriteRepository.kt`

- [ ] **Step 1: Create the interface**

```kotlin
package io.github.rygel.fragments

import java.time.LocalDateTime
import java.time.ZoneOffset

interface FragmentWriteRepository {
    suspend fun updateFragmentStatus(
        slug: String,
        status: FragmentStatus,
        force: Boolean = false,
        changedBy: String? = null,
        reason: String? = null,
    ): Result<Fragment>

    suspend fun updateMultipleFragmentsStatus(
        slugs: List<String>,
        status: FragmentStatus,
        force: Boolean = false,
        changedBy: String? = null,
        reason: String? = null,
    ): List<Result<Fragment>>

    suspend fun publishMultiple(
        slugs: List<String>,
        changedBy: String? = null,
        reason: String? = null,
    ): List<Result<Fragment>>

    suspend fun unpublishMultiple(
        slugs: List<String>,
        changedBy: String? = null,
        reason: String? = null,
    ): List<Result<Fragment>>

    suspend fun archiveMultiple(
        slugs: List<String>,
        changedBy: String? = null,
        reason: String? = null,
    ): List<Result<Fragment>>

    suspend fun publishScheduledFragments(threshold: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC)): List<Result<Fragment>>

    suspend fun scheduleMultiple(
        slugs: List<String>,
        publishDate: LocalDateTime,
        changedBy: String? = null,
        reason: String? = null,
    ): List<Result<Fragment>>

    suspend fun expireFragments(threshold: LocalDateTime = LocalDateTime.now(ZoneOffset.UTC)): List<Result<Fragment>>
}
```

- [ ] **Step 2: Run compile check**

Run: `mvn compile -pl fragments-core -T 4`
Expected: PASS

- [ ] **Step 3: Commit**

```bash
git add fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentWriteRepository.kt
git commit -m "feat: add FragmentWriteRepository interface"
```

---

### Task 3: Refactor `FragmentRepository` to extend both

**Files:**
- Modify: `fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentRepository.kt`

- [ ] **Step 1: Replace the interface**

The current `FragmentRepository` has 21 method signatures. Replace the entire file with:

```kotlin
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
 * Revision operations ([createRevision], [getFragmentRevisions], [revertToRevision])
 * are available on [FragmentRevisionRepository], which [FileSystemFragmentRepository]
 * delegates to internally. They are NOT on this interface — depend on
 * [FragmentRevisionRepository] directly if you need revision support.
 */
interface FragmentRepository : FragmentReadRepository, FragmentWriteRepository
```

This removes all 21 method declarations (they're now inherited) and removes the 3 revision methods entirely.

- [ ] **Step 2: Run compile check**

Run: `mvn compile -pl fragments-core -T 4`
Expected: PASS — implementations already have all methods, they just now satisfy the sub-interfaces too

- [ ] **Step 3: Run tests**

Run: `mvn test -pl fragments-core -T 4`
Expected: PASS

- [ ] **Step 4: Commit**

```bash
git add fragments-core/src/main/kotlin/io/github/rygel/fragments/FragmentRepository.kt
git commit -m "refactor: FragmentRepository extends FragmentReadRepository and FragmentWriteRepository"
```

---

### Task 4: Remove revision methods from implementations

**Files:**
- Modify: `fragments-core/src/main/kotlin/io/github/rygel/fragments/FileSystemFragmentRepository.kt`
- Modify: `fragments-core/src/main/kotlin/io/github/rygel/fragments/ClasspathFragmentRepository.kt`
- Modify: `fragments-test-data-factories/src/main/kotlin/io/github/rygel/fragments/test/InMemoryFragmentRepository.kt`
- Modify: `fragments-cache-core/src/main/kotlin/io/github/rygel/fragments/cache/CachedFragmentRepository.kt`

- [ ] **Step 1: Remove revision methods from FileSystemFragmentRepository**

Search for and remove these three method overrides:
- `override suspend fun createRevision(slug: String, changedBy: String?, reason: String?): Result<FragmentRevision>`
- `override suspend fun getFragmentRevisions(slug: String): List<FragmentRevision>`
- `override suspend fun revertToRevision(slug: String, revisionId: String, changedBy: String?, reason: String?): Result<Fragment>`

These delegate to `revisionRepository` internally. The methods still exist on `FragmentRevisionRepository`, so callers that need revisions should use `revisionRepository` directly.

**IMPORTANT:** Only remove the `override` methods. Keep the `private val revisionRepository: FragmentRevisionRepository` field and any internal usage of it. If the revision methods are the only callers of specific private helpers, keep those helpers too.

- [ ] **Step 2: Remove write stubs and revision stubs from ClasspathFragmentRepository**

Delete ALL methods from line 173 to line 233 (the "Write operations — not supported" section plus the revision stubs). The class declaration changes from `) : FragmentRepository {` to `) : FragmentReadRepository {`.

Also update the KDoc comment at line 40-43: remove the "Write operations" section since the class no longer implements write operations.

Update import: remove `import java.time.LocalDateTime` if no longer used (it IS still used by `getScheduledFragmentsDueForPublication` and `getFragmentsExpiringSoon` on the read interface — so keep it).

- [ ] **Step 3: Remove revision stubs from InMemoryFragmentRepository**

Remove these three method overrides:
- `override suspend fun createRevision(...)`
- `override suspend fun getFragmentRevisions(...)`
- `override suspend fun revertToRevision(...)`

These return `FragmentError.ReadOnly`. The class still implements `FragmentRepository` (both read + write) for test flexibility.

- [ ] **Step 4: Remove revision delegations from CachedFragmentRepository**

Remove these three method overrides:
- `override suspend fun createRevision(...)` (delegates to `delegate.createRevision(...)`)
- `override suspend fun getFragmentRevisions(...)` (delegates to `delegate.getFragmentRevisions(...)`)
- `override suspend fun revertToRevision(...)` (delegates to `delegate.revertToRevision(...)`)

- [ ] **Step 5: Run tests**

Run: `mvn test -pl fragments-core,fragments-test-data-factories,fragments-cache-core -am -T 4`
Expected: Some test failures — any test that calls `repository.createRevision()`, `repository.getFragmentRevisions()`, or `repository.revertToRevision()` through a `FragmentRepository`-typed variable will fail to compile. Fix these by changing the variable type to `FileSystemFragmentRepository` or using the `revisionRepository` field directly.

Run: `mvn compile -pl fragments-core,fragments-test-data-factories,fragments-cache-core -am -T 4` first to find compilation errors, then fix.

- [ ] **Step 6: Commit**

```bash
git add fragments-core/ fragments-test-data-factories/ fragments-cache-core/
git commit -m "refactor: remove revision methods from FragmentRepository implementations"
```

---

### Task 5: Migrate read-only consumers to `FragmentReadRepository`

**Files:**
- Modify: `fragments-static-core/src/main/kotlin/io/github/rygel/fragments/static/StaticPageEngine.kt`
- Modify: `fragments-blog-core/src/main/kotlin/io/github/rygel/fragments/blog/BlogEngine.kt`
- Modify: `fragments-lucene-core/src/main/kotlin/io/github/rygel/fragments/lucene/LuceneSearchEngine.kt`
- Modify: `fragments-rss-core/src/main/kotlin/io/github/rygel/fragments/rss/RssGenerator.kt`
- Modify: `fragments-sitemap-core/src/main/kotlin/io/github/rygel/fragments/sitemap/SitemapGenerator.kt`
- Modify: `fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/FragmentsEngine.kt`

- [ ] **Step 1: Update StaticPageEngine**

Change:
```kotlin
import io.github.rygel.fragments.FragmentRepository
```
To:
```kotlin
import io.github.rygel.fragments.FragmentReadRepository
```

Change:
```kotlin
class StaticPageEngine(
    private val repository: FragmentRepository,
) {
    fun getRepository(): FragmentRepository = repository
```
To:
```kotlin
class StaticPageEngine(
    private val repository: FragmentReadRepository,
) {
    fun getRepository(): FragmentReadRepository = repository
```

- [ ] **Step 2: Update BlogEngine**

Change:
```kotlin
import io.github.rygel.fragments.FragmentRepository
```
To:
```kotlin
import io.github.rygel.fragments.FragmentReadRepository
```

Change:
```kotlin
class BlogEngine(
    private val repository: FragmentRepository,
```
To:
```kotlin
class BlogEngine(
    private val repository: FragmentReadRepository,
```

Change:
```kotlin
    fun getRepository(): FragmentRepository = repository
```
To:
```kotlin
    fun getRepository(): FragmentReadRepository = repository
```

- [ ] **Step 3: Update LuceneSearchEngine**

Change:
```kotlin
import io.github.rygel.fragments.FragmentRepository
```
To:
```kotlin
import io.github.rygel.fragments.FragmentReadRepository
```

Change:
```kotlin
class LuceneSearchEngine(
    private val repositories: List<FragmentRepository>,
    private val indexPath: Path? = null,
) {
    constructor(repository: FragmentRepository, indexPath: Path? = null) : this(listOf(repository), indexPath)
```
To:
```kotlin
class LuceneSearchEngine(
    private val repositories: List<FragmentReadRepository>,
    private val indexPath: Path? = null,
) {
    constructor(repository: FragmentReadRepository, indexPath: Path? = null) : this(listOf(repository), indexPath)
```

- [ ] **Step 4: Update RssGenerator**

File: `fragments-rss-core/src/main/kotlin/io/github/rygel/fragments/rss/RssGenerator.kt`

Change:
```kotlin
import io.github.rygel.fragments.FragmentRepository
```
To:
```kotlin
import io.github.rygel.fragments.FragmentReadRepository
```

Change constructor parameter type:
```kotlin
class RssGenerator(
    private val repositories: List<FragmentReadRepository>,
```

And the convenience constructor:
```kotlin
    constructor(repository: FragmentReadRepository) : this(listOf(repository))
```

- [ ] **Step 5: Update SitemapGenerator**

File: `fragments-sitemap-core/src/main/kotlin/io/github/rygel/fragments/sitemap/SitemapGenerator.kt`

Same pattern as RssGenerator: `FragmentRepository` → `FragmentReadRepository` in import and all constructor parameters.

- [ ] **Step 6: Update FragmentsEngine**

File: `fragments-adapter-core/src/main/kotlin/io/github/rygel/fragments/adapter/FragmentsEngine.kt`

Change:
```kotlin
    private val additionalRepositories: List<FragmentRepository> = emptyList(),
```
To:
```kotlin
    private val additionalRepositories: List<FragmentReadRepository> = emptyList(),
```

Change:
```kotlin
    private val allRepositories: List<FragmentRepository> =
        listOf(staticEngine.getRepository(), blogEngine.getRepository()) + additionalRepositories
```
To:
```kotlin
    private val allRepositories: List<FragmentReadRepository> =
        listOf(staticEngine.getRepository(), blogEngine.getRepository()) + additionalRepositories
```

- [ ] **Step 7: Run full compile**

Run: `mvn compile -pl fragments-core,fragments-static-core,fragments-blog-core,fragments-lucene-core,fragments-rss-core,fragments-sitemap-core,fragments-adapter-core,fragments-http4k -am -T 4`
Expected: PASS

- [ ] **Step 8: Run tests**

Run: `mvn test -pl fragments-core,fragments-static-core,fragments-blog-core,fragments-lucene-core,fragments-rss-core,fragments-sitemap-core,fragments-adapter-core -am -T 4`
Expected: PASS

- [ ] **Step 9: Commit**

```bash
git add fragments-static-core/ fragments-blog-core/ fragments-lucene-core/ fragments-rss-core/ fragments-sitemap-core/ fragments-adapter-core/
git commit -m "refactor: migrate read-only consumers to FragmentReadRepository"
```

---

### Task 6: Update framework configuration classes

**Files:**
- Check and update all Spring Boot, Quarkus, Micronaut, Javalin configuration files

- [ ] **Step 1: Check framework configs for FragmentRepository type changes**

Run: `grep -r "FragmentRepository" --include="*.kt" fragments-spring-boot/ fragments-quarkus/ fragments-micronaut/ fragments-javalin/`

The configuration classes create `FileSystemFragmentRepository` and pass it to `StaticPageEngine`, `BlogEngine`, `LuceneSearchEngine`. Since `FileSystemFragmentRepository` implements `FragmentRepository` (which extends `FragmentReadRepository`), the assignment is compatible — but check if any config class explicitly types a variable as `FragmentRepository` and passes it to an engine.

If a config does:
```kotlin
val repository: FragmentRepository = FileSystemFragmentRepository(...)
val staticEngine = StaticPageEngine(repository)
```
This will still compile because `FileSystemFragmentRepository` implements both interfaces. No change needed unless the variable type is explicitly `FragmentRepository` and causes a type mismatch.

- [ ] **Step 2: Run full compile**

Run: `mvn compile -pl fragments-spring-boot,fragments-quarkus,fragments-micronaut,fragments-javalin -am -T 4`
Expected: PASS

- [ ] **Step 3: Commit if any changes needed**

```bash
git add fragments-spring-boot/ fragments-quarkus/ fragments-micronaut/ fragments-javalin/
git commit -m "refactor: update framework configs for FragmentReadRepository"
```

---

### Task 7: Full verify and clean up

**Files:**
- Verify all modules

- [ ] **Step 1: Run full verify**

Run: `mvn verify -pl fragments-core,fragments-test-data-factories,fragments-static-core,fragments-blog-core,fragments-lucene-core,fragments-rss-core,fragments-sitemap-core,fragments-cache-core,fragments-adapter-core,fragments-http4k,fragments-spring-boot,fragments-quarkus,fragments-micronaut,fragments-javalin -am -T 4`
Expected: BUILD SUCCESS

- [ ] **Step 2: Verify no unnecessary FragmentRepository dependencies**

Run: `grep -r "FragmentRepository" --include="*.kt" fragments-static-core/ fragments-blog-core/ fragments-lucene-core/ fragments-rss-core/ fragments-sitemap-core/`
Expected: Only `FragmentReadRepository` references, no bare `FragmentRepository`

- [ ] **Step 3: Commit any cleanup**

```bash
git add -A
git commit -m "chore: clean up after repository interface split"
```
