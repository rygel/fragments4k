# Medium-Priority Batch Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Fix Javalin archive type inconsistency, Spring 404 error handling, and fragile CI version extraction.

**Architecture:** Three independent one-file changes. No cross-dependencies. Each task is self-contained and can be verified independently.

**Tech Stack:** Kotlin, GitHub Actions YAML, Maven

---

## File Structure

| File | Action | Purpose |
|------|--------|---------|
| `fragments-javalin/.../FragmentsJavalinAdapter.kt` | Modify | Fix archive type string |
| `fragments-spring-boot/.../FragmentsSpringController.kt` | Modify | Replace `"error/404"` with `ResponseStatusException` |
| `.github/workflows/release.yml` | Modify | Use `mvn help:evaluate` for version |
| `.github/workflows/publish-central.yml` | Modify | Use `mvn help:evaluate` for version |

---

### Task 1: Fix Javalin archive type

**Files:**
- Modify: `fragments-javalin/src/main/kotlin/io/github/rygel/fragments/javalin/FragmentsJavalinAdapter.kt:202`

- [ ] **Step 1: Change `"month"` to `"year-month"` on line 202**

The `archiveYearMonth` handler passes `"month"` while all other adapters pass `"year-month"`. Change:

```kotlin
            val viewModel = engine.createArchiveViewModel("month", year, month, fragments, isHtmxRequest(ctx), yearInt, monthInt)
```

to:

```kotlin
            val viewModel = engine.createArchiveViewModel("year-month", year, month, fragments, isHtmxRequest(ctx), yearInt, monthInt)
```

- [ ] **Step 2: Verify build**

Run: `mvn verify -pl fragments-javalin -am -T 4`
Expected: BUILD SUCCESS

- [ ] **Step 3: Commit**

```bash
git add fragments-javalin/
git commit -m "fix: standardize Javalin archive type to year-month"
```

---

### Task 2: Fix Spring 404 handling

**Files:**
- Modify: `fragments-spring-boot/src/main/kotlin/io/github/rygel/fragments/spring/FragmentsSpringController.kt:55,92`

- [ ] **Step 1: Replace `"error/404"` in `page()` handler (line 55)**

The `page()` method currently returns `"error/404"` when a fragment is not found. No such template exists. Replace:

```kotlin
        return if (fragment != null) {
            model.addAttribute("viewModel", engine.createContentViewModel(fragment, isPartial))
            fragment.template
        } else {
            "error/404"
        }
```

with:

```kotlin
        return if (fragment != null) {
            model.addAttribute("viewModel", engine.createContentViewModel(fragment, isPartial))
            fragment.template
        } else {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Page not found: $slug")
        }
```

- [ ] **Step 2: Replace `"error/404"` in `blogPost()` handler (line 92)**

Same pattern in `blogPost()`. Replace:

```kotlin
        return if (fragment != null) {
            model.addAttribute("viewModel", engine.createContentViewModel(fragment, isPartial))
            fragment.template
        } else {
            "error/404"
        }
```

with:

```kotlin
        return if (fragment != null) {
            model.addAttribute("viewModel", engine.createContentViewModel(fragment, isPartial))
            fragment.template
        } else {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Blog post not found: $year/$month/$slug")
        }
```

- [ ] **Step 3: Verify build**

Run: `mvn verify -pl fragments-spring-boot -am -T 4`
Expected: BUILD SUCCESS

- [ ] **Step 4: Commit**

```bash
git add fragments-spring-boot/
git commit -m "fix: replace missing error/404 template with ResponseStatusException in Spring adapter"
```

---

### Task 3: Fix CI version extraction in release.yml

**Files:**
- Modify: `.github/workflows/release.yml:26-28`

- [ ] **Step 1: Replace grep-based version extraction**

Replace the `Extract version from pom.xml` step:

```yaml
      - name: Extract version from pom.xml
        id: version
        run: |
          VERSION=$(grep -m1 '<version>' pom.xml | sed 's/.*<version>\(.*\)<\/version>.*/\1/')
          echo "version=$VERSION" >> "$GITHUB_OUTPUT"
          echo "tag=v$VERSION" >> "$GITHUB_OUTPUT"
```

with:

```yaml
      - name: Extract version from pom.xml
        id: version
        run: |
          VERSION=$(mvn help:evaluate -Dexpression=project.version -q -DforceStdout)
          echo "version=$VERSION" >> "$GITHUB_OUTPUT"
          echo "tag=v$VERSION" >> "$GITHUB_OUTPUT"
```

- [ ] **Step 2: Commit**

```bash
git add .github/workflows/release.yml
git commit -m "ci: use mvn help:evaluate for robust version extraction in release workflow"
```

---

### Task 4: Fix CI version extraction in publish-central.yml

**Files:**
- Modify: `.github/workflows/publish-central.yml:30-32`

- [ ] **Step 1: Replace grep-based version extraction**

Replace the `Extract version from pom.xml` step:

```yaml
      - name: Extract version from pom.xml
        id: version
        run: |
          VERSION=$(grep -m1 '<version>' pom.xml | sed 's/.*<version>\(.*\)<\/version>.*/\1/')
          echo "version=$VERSION" >> "$GITHUB_OUTPUT"
```

with:

```yaml
      - name: Extract version from pom.xml
        id: version
        run: |
          VERSION=$(mvn help:evaluate -Dexpression=project.version -q -DforceStdout)
          echo "version=$VERSION" >> "$GITHUB_OUTPUT"
```

- [ ] **Step 2: Commit**

```bash
git add .github/workflows/publish-central.yml
git commit -m "ci: use mvn help:evaluate for robust version extraction in publish-central workflow"
```

---

### Task 5: Full verification and PR

- [ ] **Step 1: Run full build with integration tests**

Run: `mvn verify -Pintegration -T 4`
Expected: BUILD SUCCESS

- [ ] **Step 2: Create feature branch and push**

```bash
git checkout -b fix/medium-priority-batch
git push origin fix/medium-priority-batch
```

- [ ] **Step 3: Open PR against develop**

```bash
gh pr create --base develop --title "fix: medium-priority batch — Javalin archive type, Spring 404, CI version extraction" --body "..."
```
