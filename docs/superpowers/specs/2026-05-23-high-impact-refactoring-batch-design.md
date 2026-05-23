# High-Impact Refactoring Batch

## Scope

Four targeted refactorings with clear, well-understood scope. Each is independent and can be implemented sequentially in a single feature branch.

---

## 1. Migrate 4 Adapters to ViewModel Factories

### Problem
The http4k adapter uses `engine.createXxxViewModel()` factory methods (1 line per ViewModel). The other 4 adapters (Javalin, Spring, Quarkus, Micronaut) manually construct ViewModels inline, duplicating the wiring of `nav()`, `footer()`, `pagination()`, `socialShareLinks()`, and `FragmentViewModel(...)` mapping. ~448 lines of duplicated construction code.

### Approach
Replace all manual ViewModel construction in the 4 adapters with calls to the existing factory methods on `FragmentsEngine`. The factory methods already exist and http4k already proves they work. This is a mechanical replacement — no new code needed in `FragmentsEngine`.

The 8 ViewModel types per adapter: `HomeViewModel`, `ContentViewModel` (x2 routes), `BlogOverviewViewModel`, `TagViewModel`, `CategoryViewModel`, `AuthorPageViewModel`, `ArchiveViewModel` (x2 routes), `SearchViewModel`.

### Javalin Special Cases
- Javalin has a duplicated `BlogOverviewViewModel` block (separate handlers for `/blog` and `/blog/page/{page}`). Both should use `engine.createBlogOverviewViewModel()`.
- Javalin error handler uses `TextEscapeUtils.escapeJson()` — leave that alone.
- Javalin uses `isHtmxRequest(ctx)` (Javalin `Context`). http4k uses `isHtmxRequest(request)` (http4k `Request`). Spring/Quarkus/Micronaut use a local `isPartial` boolean. Each adapter keeps its own `isHtmx`/`isPartial` determination — only the ViewModel construction changes.

### Files Changed
- `fragments-javalin/.../FragmentsJavalinAdapter.kt` — ~155 lines → ~30 lines
- `fragments-spring-boot/.../FragmentsSpringController.kt` — ~101 lines → ~30 lines
- `fragments-quarkus/.../FragmentsQuarkusResource.kt` — ~96 lines → ~30 lines
- `fragments-micronaut/.../FragmentsMicronautController.kt` — ~96 lines → ~30 lines

### Verification
- `mvn test -pl fragments-javalin,fragments-spring-boot,fragments-quarkus,fragments-micronaut`
- Each adapter has existing route tests that verify ViewModel rendering

---

## 2. Replace Hand-Rolled JSON in FileSystemFragmentRevisionRepository

### Problem
`FileSystemFragmentRevisionRepository` contains ~90 lines of hand-rolled JSON parsing (`parseJsonToMap()`, `parseJsonValue()`) and ~40 lines of hand-rolled JSON serialization (`serializeRevision()`, `saveIndex()`). The parser is a fragile character-by-character state machine that doesn't handle nested objects properly. The writer uses string templates with `TextEscapeUtils.escapeJson()`.

### Approach
Add `org.json:json` as a dependency to `fragments-core`. This is the simplest, lightest JSON library for Java/Kotlin — no framework coupling, no annotation processing, no code generation. A single JAR (~80KB).

Replace:
- `parseJsonToMap()` + `parseJsonValue()` → `JSONObject(content).toMap()`
- `serializeRevision()` → `JSONObject()` builder with `.put()` calls, then `.toString(2)`
- `saveIndex()` → `JSONObject()` builder with `.put()` for each entry, then `.toString(2)`
- `loadIndex()` → `JSONObject(content).toMap()` with type-safe conversion

The `TextEscapeUtils.escapeJson()` method stays — it's used by SEO module and Javalin adapter.

### Files Changed
- `fragments-core/pom.xml` — add `org.json:json` dependency (latest stable version in parent `<dependencyManagement>`)
- `parent pom.xml` — add `org.json:json` to `<dependencyManagement>`
- `fragments-core/.../FileSystemFragmentRevisionRepository.kt` — delete `parseJsonToMap()`, `parseJsonValue()`, rewrite `serializeRevision()`, `saveIndex()`, `loadRevision()`, `loadIndex()`
- `fragments-core/.../TextEscapeUtils.kt` — no changes (still used elsewhere)

### Verification
- `FileSystemFragmentRevisionRepositoryTest` — all 14 existing tests must pass (round-trip save/read, index file, special chars in YAML)
- Add test: revision with special characters in title/content (quotes, backslashes, Unicode) — the old parser would break on these

---

## 3. Remove Dead Code in HTTPCache Module

### Problem
The `fragments-cache-core` module contains ~180 lines of dead code with zero production callers:
- `HTTPCacheHeaders` data class + `ETagGenerator` + `CacheControlPolicy` + `HTTPResponseCache` — all in `HTTPCache.kt`
- `CachedFragmentRepository` — in `CachedFragmentRepository.kt`

Additionally:
- `HTTPCacheHeaders` has a bug: duplicate `staleIfError`/`staleIfErrorSeconds` fields that emit the same `stale-if-error` directive twice
- `HTTPCacheHeaders` has a bug: `proxyRevalidate` typed as `Int` but should be `Boolean` flag
- `FragmentCache` has dead caches: `searchResultCache` (declared but never exposed) and `parsedContentCache`/`ParsedContent` (never populated)
- `CacheConfiguration.enableStatistics` field is never read

### Approach
1. **Delete `HTTPCache.kt` entirely** — all 4 classes are dead code. The bugs become moot.
2. **Delete `CachedFragmentRepository.kt`** — dead code, never instantiated in production.
3. **Clean up `FragmentCache.kt`** — remove `searchResultCache` and `parsedContentCache` fields, remove `ParsedContent` data class. Remove references from `clearAll()`, `getStatistics()`, `resetStatistics()`.
4. **Clean up `CacheConfiguration`** — remove unused `enableStatistics` field.
5. **Delete associated test files** — `HTTPCacheTest.kt`, `CachedFragmentRepositoryTest.kt`.
6. **Clean up `FragmentCacheTest.kt`** — remove tests for deleted caches.

### Production Callers (KEEP)
- `InMemoryCache` — used by `FragmentCache` and `CachedLuceneSearchEngine`
- `CacheConfiguration` — used by `InMemoryCache` constructors
- `CacheStatistics` — used by `InMemoryCache` and `FragmentCache`
- `Cache<K,V>` interface — used by `InMemoryCache`
- `CacheEntry<T>` — used by `InMemoryCache`
- `FragmentCache` — used by... need to verify

### Verification
- `mvn test -pl fragments-cache-core` — remaining tests pass
- `mvn test -pl fragments-lucene-core` — `CachedLuceneSearchEngine` still works
- Full project compile to catch any missed references

---

## 4. Extract writeAndRefresh Pattern in FileSystemFragmentRepository

### Problem
Three methods in `FileSystemFragmentRepository` share an identical skeleton: find file → parse current → apply mutation → reparse from disk → update cache → return. The null guard, reparse, cache update, and error handling are copy-pasted across `updateFragmentStatus`, `scheduleMultiple`, and `revertToRevision`.

### Approach
Extract a private helper:

```kotlin
private suspend fun mutateFragmentFile(
    slug: String,
    operation: String,
    write: (file: File, currentFragment: Fragment) -> Unit,
): Result<Fragment>
```

The helper encapsulates:
1. Find file via `getFragmentFile(slug)` + null guard with warning log
2. Parse current state via `parseFragmentFile(file)`
3. Delegate to `write` lambda for the mutation-specific logic
4. Reparse from disk via `parseFragmentFile(file)`
5. Update cache via `cacheUpdatedFragment(updatedFragment)`
6. Return `Result.success(updatedFragment)`
7. Wrap in `try/catch (IOException)` → `Result.failure(FragmentError.IoError(...))`

Each caller provides only the `write` lambda — the mutation-specific front matter update or full file rewrite.

For `revertToRevision`, the lambda uses `file.writeText(newContent)` instead of `frontMatterWriter.updateFile()`, but the surrounding skeleton is identical.

### Files Changed
- `fragments-core/.../FileSystemFragmentRepository.kt` — extract helper, simplify 3 methods

### Verification
- `FileSystemFragmentRepositoryTest` — all existing tests pass (behavior unchanged)
- `mvn test -pl fragments-core`

---

## Execution Order

1. **#3 first** (HTTPCache dead code) — smallest change, no risk, reduces noise
2. **#4 second** (writeAndRefresh extraction) — self-contained in one file
3. **#2 third** (JSON replacement) — new dependency, but isolated to one file
4. **#1 last** (ViewModel factories) — largest change, touches 4 adapters, benefits from clean codebase

## Branch Strategy
Single feature branch `refactor/high-impact-batch` targeting `develop`.
