package io.github.rygel.fragments.static

import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentReadRepository
import io.github.rygel.fragments.FragmentTemplates

class StaticPageEngine(
    private val repository: FragmentReadRepository,
) {
    fun getRepository(): FragmentReadRepository = repository

    suspend fun getPage(slug: String): Fragment? = repository.getBySlug(slug)

    suspend fun getAllStaticPages(includeDrafts: Boolean = false): List<Fragment> {
        val allFragments =
            if (includeDrafts) {
                repository.getAll()
            } else {
                repository.getAllVisible()
            }
        return allFragments
            .filter { it.template == FragmentTemplates.STATIC || it.template.isEmpty() || it.template == FragmentTemplates.DEFAULT }
    }
}
