# Split FragmentRepository Interface Design

**Date**: 2026-05-23
**Status**: Approved

## Problem

`FragmentRepository` has 21 methods spanning reads, writes, scheduling, and revisions. All consumers depend on the full interface even when they only need reads. `ClasspathFragmentRepository` is read-only but must implement 10 write stubs that return `FragmentError.ReadOnly`. Revision methods delegate to an existing `FragmentRevisionRepository` — they're redundant.

## Approach

Split into `FragmentReadRepository` and `FragmentWriteRepository`. `FragmentRepository` extends both. Remove the 3 revision methods from `FragmentRepository` (they already live on `FragmentRevisionRepository`).

## Design

### Interface hierarchy

```
FragmentReadRepository (11 methods)
  getAll(), getAllVisible(), getBySlug(), getByYearMonthAndSlug()
  getByTag(), getByCategory(), getByStatus(), getByAuthor(), getByAuthors()
  reload(), getRelationships()

FragmentWriteRepository (10 methods)
  updateFragmentStatus(), updateMultipleFragmentsStatus()
  publishMultiple(), unpublishMultiple(), archiveMultiple()
  getScheduledFragmentsDueForPublication(), publishScheduledFragments()
  scheduleMultiple(), expireFragments(), getFragmentsExpiringSoon()

FragmentRepository : FragmentReadRepository, FragmentWriteRepository
  (empty — union of both)
```

### Removed methods (3)

`createRevision`, `getFragmentRevisions`, `revertToRevision` — removed from `FragmentRepository`. These already exist on `FragmentRevisionRepository` and `FileSystemFragmentRepository` delegates to it internally. Callers that need revisions should depend on `FragmentRevisionRepository` directly.

### Implementation changes

| Implementation | Change |
|---|---|
| `FileSystemFragmentRepository` | Implements `FragmentRepository` (both). Remove 3 revision method overrides (delegation already internal). |
| `ClasspathFragmentRepository` | Implements `FragmentReadRepository` only. Delete 10 write stubs and 3 revision stubs. |
| `InMemoryFragmentRepository` | Implements `FragmentRepository` (both, for test flexibility). Remove 3 revision stubs. |
| `CachedFragmentRepository` | Implements `FragmentRepository` (both). Remove 3 revision method delegations. |

### Consumer migration

| Consumer | Current dependency | New dependency |
|---|---|---|
| `StaticPageEngine` | `FragmentRepository` | `FragmentReadRepository` |
| `BlogEngine` | `FragmentRepository` | `FragmentReadRepository` |
| `LuceneSearchEngine` | `List<FragmentRepository>` | `List<FragmentReadRepository>` |
| `FragmentsEngine` (read path) | `List<FragmentRepository>` via engines | `List<FragmentReadRepository>` via engine `getRepository()` |
| `DefaultScheduledPublicationJob` | `FragmentRepository` | `FragmentRepository` (needs both read + write schedule) |
| Spring/Quarkus/Micronaut config | Creates `FileSystemFragmentRepository` | Unchanged (still creates full impl) |

### Engine facade method changes

`StaticPageEngine` and `BlogEngine` expose `getRepository(): FragmentRepository` for use by `FragmentsEngine`. Change return type to `FragmentReadRepository`.

### Fragment data class

No changes. The 26-field flat data class stays as-is — the cost of restructuring (183 constructor calls, 45 copy calls) outweighs the benefit.

## Files changed

### New
- `fragments-core/.../FragmentReadRepository.kt` — read interface
- `fragments-core/.../FragmentWriteRepository.kt` — write interface

### Modified
- `fragments-core/.../FragmentRepository.kt` — extends both, remove revision methods
- `fragments-core/.../FileSystemFragmentRepository.kt` — remove 3 revision overrides
- `fragments-core/.../ClasspathFragmentRepository.kt` — implement ReadRepository only, delete 13 methods
- `fragments-test-data-factories/.../InMemoryFragmentRepository.kt` — remove 3 revision stubs
- `fragments-cache-core/.../CachedFragmentRepository.kt` — remove 3 revision delegations
- `fragments-static-core/.../StaticPageEngine.kt` — depend on FragmentReadRepository
- `fragments-blog-core/.../BlogEngine.kt` — depend on FragmentReadRepository
- `fragments-lucene-core/.../LuceneSearchEngine.kt` — depend on FragmentReadRepository
- `fragments-adapter-core/.../FragmentsEngine.kt` — update engine getRepository() return types

### Deleted
- Nothing (ClasspathFragmentRepository write stubs are deleted from the file, not moved)
