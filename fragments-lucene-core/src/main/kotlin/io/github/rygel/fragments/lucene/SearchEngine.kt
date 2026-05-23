package io.github.rygel.fragments.lucene

import io.github.rygel.fragments.Fragment

interface SearchEngine {
    suspend fun search(
        queryString: String,
        maxResults: Int = 10,
    ): List<SearchResult>

    suspend fun search(options: SearchOptions): List<SearchResult>

    suspend fun searchByTag(tag: String): List<Fragment>

    suspend fun searchByCategory(category: String): List<Fragment>

    suspend fun autocomplete(
        query: String,
        limit: Int = 10,
    ): List<SearchSuggestion>

    suspend fun invalidateSearchCache()

    suspend fun invalidateFragmentSearchResults(fragmentSlug: String)

    suspend fun invalidateTagSearchResults(tag: String)

    suspend fun invalidateCategorySearchResults(category: String)
}
