# Medium-Impact Refactoring Batch

## Scope

Four independent refactorings targeting medium-impact improvements.

---

## 5. Consolidate Duplicated Caching Pattern

### Problem
Three FileSystem repositories (`FileSystemFragmentRepository`, `FileSystemAuthorRepository`, `FileSystemContentSeriesRepository`) plus `ClasspathFragmentRepository` share an identical caching pattern:
- `@Volatile private var cachedX: List<X> = emptyList()`
- `@Volatile private var lastLoaded: LocalDateTime = LocalDateTime.MIN` (or `loaded: Boolean`)
- Lazy-load guard: `if (cachedX.isEmpty() || lastLoaded.isEqual(LocalDateTime.MIN))`
- `invalidateCache()` / `reload()` that reset cache + timestamp
- `cacheUpdatedX()` single-item update: `indexOfFirst` → `toMutableList().apply { this[idx] = updated }`

### Approach
Extract a generic `CachedRepository<T>` base class that encapsulates:
- `@Volatile` cache list + timestamp
- `load()` with lazy-load guard
- `reload()` / `invalidateCache()`
- `cacheUpdatedItem(item: T, matchPredicate: (T) -> Boolean)` — replaces the copy-pasted single-item update

Each repository subclass provides only:
- `loadFromDisk(): List<T>` — disk-reading logic (unique per repo)
- The domain-specific query methods

**Skip ClasspathFragmentRepository** — it has a simpler boolean flag instead of `lastLoaded`, no `invalidateCache()`, and no single-item update. Forcing it into the same base class would add complexity for no gain.

### Files Changed
- NEW: `fragments-core/.../CachedRepository.kt` — generic base class
- `fragments-core/.../FileSystemFragmentRepository.kt` — extend base, remove duplicated cache code
- `fragments-core/.../FileSystemAuthorRepository.kt` — extend base, remove duplicated cache code
- `fragments-core/.../FileSystemContentSeriesRepository.kt` — extend base, remove duplicated cache code

---

## 6. Standardize Error Handlers Across 5 Adapters

### Problem
All 5 adapters have identical 4-case exception dispatch (`ValidationFailed`→400, `NotFound`→404, `FragmentError`→500, fallback→500) but:
- Javalin is missing the generic `Exception` catch-all and logging
- Spring Boot, Quarkus, Micronaut construct `ErrorResponse` directly instead of using factory methods
- Each adapter re-implements the same dispatch logic in framework-specific boilerplate

### Approach
Add a dispatch method to `ErrorResponse.Companion` that maps any `Exception` to the correct `ErrorResponse` + status code:

```kotlin
fun fromException(e: Exception): Pair<Int, ErrorResponse>
```

Each adapter's error handler becomes a thin framework-specific wrapper calling this method. This:
- Fixes Javalin's missing catch-all and logging
- Standardizes all adapters to use the same mapping
- Removes ~15 lines of duplicated dispatch logic per adapter (3 of them in separate GlobalExceptionHandler files)

### Files Changed
- `fragments-adapter-core/.../ErrorResponse.kt` — add `fromException()` + status mapping
- `fragments-http4k/.../FragmentsHttp4kAdapter.kt` — simplify error filter
- `fragments-javalin/.../FragmentsJavalinAdapter.kt` — add catch-all + logging, simplify
- `fragments-spring-boot/.../GlobalExceptionHandler.kt` — simplify to use `fromException()`
- `fragments-quarkus/.../GlobalExceptionMapper.kt` — simplify to use `fromException()`
- `fragments-micronaut/.../GlobalExceptionHandler.kt` — simplify to use `fromException()`

---

## 7. Remove Deprecated Fragment.content Extension Property

### Problem
`Fragment.content` is a deprecated extension property (line 282-288 of Fragment.kt) that just delegates to `htmlContent`. 9 usages remain:
- 1 in production code (`FileSystemFragmentRepository.revertToRevision` — `append(result.content)`)
- 3 in CLI template generation (string literals in Twig/Thymeleaf/JTE templates)
- 5 in tests

### Approach
Replace all 9 usages with `htmlContent`, then delete the deprecated extension property.

The CLI template strings (`{{ fragment.content|raw }}`, `${fragment.content}`, etc.) are just text templates stored as Kotlin strings — replace `content` with `htmlContent` in those string literals.

### Files Changed
- `fragments-core/.../Fragment.kt` — delete deprecated extension property
- `fragments-core/.../FileSystemFragmentRepository.kt` — `result.content` → `result.htmlContent`
- `fragments-core/.../FileSystemFragmentRepositoryTest.kt` — `.content` → `.htmlContent`
- `fragments-core/.../FragmentRevisionTest.kt` — `.content` → `.htmlContent`
- `fragments-cli/.../ProjectGenerator.kt` — template string replacements

---

## 8. Remove Dead-Code getSuggestions() Alias

### Problem
`LuceneSearchEngine.getSuggestions(query, limit)` is a one-liner alias that just calls `autocomplete(query, limit)`. It's declared on the `SearchEngine` interface but only used by `CachedLuceneSearchEngine` and its test. All production adapters and `FragmentsEngine` call `autocomplete()` directly.

### Approach
1. Remove `getSuggestions()` from `SearchEngine` interface
2. Remove `getSuggestions()` override from `LuceneSearchEngine`
3. Remove `getSuggestions()` override from `CachedLuceneSearchEngine` (and its cache)
4. Update `CachedLuceneSearchEngineTest` — rename test that tested `getSuggestions` to test `autocomplete` cache behavior instead

### Files Changed
- `fragments-lucene-core/.../LuceneSearchEngine.kt` — delete `getSuggestions()`
- `fragments-lucene-core/.../CachedLuceneSearchEngine.kt` — delete `getSuggestions()` override
- `fragments-lucene-core/.../SearchEngine.kt` (or wherever the interface is) — remove declaration
- `fragments-lucene-core/.../CachedLuceneSearchEngineTest.kt` — update test

## Execution Order

1. **#7 first** (remove Fragment.content) — smallest, safest
2. **#8 second** (remove getSuggestions) — small, isolated
3. **#6 third** (standardize error handlers) — touches 6 files but mechanical
4. **#5 last** (consolidate caching) — new base class, most design judgment

## Branch Strategy
Single feature branch `refactor/medium-impact-batch` targeting `develop`.
