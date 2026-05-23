# Remove runBlocking + Extract FrontMatterWriter

## 1. Remove `runBlocking` from Production and Test Code

### Problem

`runBlocking` appears 482 times in test code and 15 times in the http4k adapter's production code. In production, `runBlocking` blocks the HTTP server thread while waiting for coroutine completion, preventing true async I/O. In tests, `runBlocking` bypasses coroutine test isolation and virtual time control.

### Production: http4k adapter

The http4k adapter wraps every `suspend` repository call in `runBlocking { }`. http4k handlers return `Response` synchronously — the adapter must bridge to the `suspend` world.

**Approach**: Replace `runBlocking` with a shared `suspend`-aware handler helper. Since http4k's core contract is synchronous (`HttpHandler = (Request) -> Response`), the bridge is unavoidable at the handler boundary. However, the current pattern creates a new coroutine scope per call with no structured concurrency.

Create a single `CoroutineScope` owned by the adapter (backed by `Dispatchers.Default`), and replace all `runBlocking` calls with `scope.future { }.get()` or simply keep `runBlocking` in a centralized helper method to reduce duplication and make the bridge point explicit.

**Decision**: Keep `runBlocking` at the handler boundary (http4k's contract is synchronous), but extract it into a single private helper so the bridge is explicit and isolated to one place. This reduces 15 scattered `runBlocking` calls to 15 calls to a single `await` helper.

```kotlin
private fun <T> await(block: suspend () -> T): T = runBlocking { block() }
```

The demo applications (`demo-http4k`, `demo-javalin`, `demo-quarkus`, `demo-micronaut`) use `runBlocking` in their `main()` functions to call suspend initialization — this is correct and idiomatic, no change needed.

### Tests: replace `runBlocking` with `runTest`

Replace all test `runBlocking { }` with `runTest { }` from `kotlinx-coroutines-test`.

**Changes**:
- Add `kotlinx-coroutines-test` test dependency to affected modules
- Replace `import kotlinx.coroutines.runBlocking` with `import kotlinx.coroutines.test.runTest`
- Replace `runBlocking {` with `runTest {` mechanically in all test files
- Tests using `= runBlocking { ... }` single-expression form become `= runTest { ... }`

**Affected modules** (30 test files):
- `fragments-core` (12 test files)
- `fragments-cache-core` (4 test files)
- `fragments-lucene-core` (2 test files)
- `fragments-live-reload` (1 test file)
- `fragments-test-data-factories` (0 — its InMemoryFragmentRepository uses `runBlocking` internally for `runCatching`, not tests)
- `fragments-static-core` (1 test file)
- `fragments-blog-core` (2 test files)
- `fragments-rss-core` (1 test file)
- `fragments-sitemap-core` (1 test file)
- `fragments-http4k` (1 test file)
- `fragments-javalin` (1 test file)
- `fragments-image-optimization-core` (1 test file)
- `fragments-chat-core` (1 test file)

**Note on `delay()`**: `runTest` uses virtual time — any `delay()` calls in the code under test complete instantly. Tests that rely on real wall-clock time (e.g., `LiveReloadManagerTest` with file watchers) may need `TestResult` or `advanceUntilIdle()` adjustments.

### Implementation order

1. Add `kotlinx-coroutines-test` dependency to parent POM's `<dependencyManagement>` and each module's `<scope>test</scope>`
2. Replace `runBlocking` with `runTest` in all test files (mechanical)
3. Extract `await` helper in http4k adapter, consolidate production `runBlocking`
4. Run `mvn verify -Pintegration -T 4` to confirm all tests pass

---

## 2. Extract `FrontMatterWriter`

### Problem

`FileSystemFragmentRepository` contains 3 nearly identical write patterns (~80 lines total), plus ~80 lines of YAML serialization helpers (`dumpFrontMatter`, `dumpValue`, `dumpListItem`, `yamlEscape`). The serialization logic is reusable for any code that needs to write YAML front matter.

### Design

Extract into `FrontMatterWriter` — a utility class responsible for:
1. Serializing a `Map<String, Any>` to YAML front matter string
2. Updating a Markdown file's front matter in place

```kotlin
class FrontMatterWriter(private val parser: MarkdownParser) {

    fun serialize(frontMatter: Map<String, Any>): String

    fun updateFile(file: File, mutations: Map<String, Any?>): File

    // Private helpers moved from FileSystemFragmentRepository:
    // dumpValue, dumpListItem, yamlEscape
}
```

**`serialize(frontMatter)`**: Returns the YAML content between the `---` delimiters (no delimiters included — caller adds them).

**`updateFile(file, mutations)`**:
1. Reads `file.readText()`
2. Parses with `parser.parse(content)` to extract current front matter and markdown content
3. Applies mutations: `mutations.forEach { (k, v) -> if (v == null) map.remove(k) else map[k] = v }`
4. Writes back with delimiters: `---\n{serialized}\n---\n{content}`

This eliminates the 3 copy-pasted "read → parse → mutate → buildString → write" blocks in `FileSystemFragmentRepository`.

### Files changed

- **New**: `fragments-core/src/main/kotlin/io/github/rygel/fragments/FrontMatterWriter.kt`
- **New**: `fragments-core/src/test/kotlin/io/github/rygel/fragments/FrontMatterWriterTest.kt`
- **Modified**: `FileSystemFragmentRepository.kt` — inject `FrontMatterWriter`, delete `dumpFrontMatter`/`dumpValue`/`dumpListItem`/`yamlEscape`, replace 3 write blocks with `frontMatterWriter.updateFile()` calls
- **Modified**: `FileSystemFragmentRevisionRepository.kt` — if it does its own front matter writing (check), delegate to `FrontMatterWriter`

### Implementation order

1. Create `FrontMatterWriter` with `serialize` and `updateFile`
2. Write tests for `FrontMatterWriter` (round-trip serialization, mutations, edge cases)
3. Refactor `FileSystemFragmentRepository` to use `FrontMatterWriter`
4. Run `mvn verify -Pintegration -T 4`
