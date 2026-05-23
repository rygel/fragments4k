package io.github.rygel.fragments.quarkus

import io.github.rygel.fragments.FileSystemFragmentRepository
import io.github.rygel.fragments.FragmentRepository
import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.adapter.defaultUrlBuilder
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.lucene.LuceneSearchEngine
import io.github.rygel.fragments.static.StaticPageEngine
import jakarta.annotation.PreDestroy
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.inject.Produces
import org.eclipse.microprofile.config.inject.ConfigProperty

@ApplicationScoped
class FragmentsQuarkusConfiguration(
    @field:ConfigProperty(name = "fragments.path", defaultValue = "./content")
    private val fragmentsPath: String,
) {
    private lateinit var searchEngineBean: LuceneSearchEngine

    @Produces
    @ApplicationScoped
    fun fragmentRepository(): FragmentRepository =
        FileSystemFragmentRepository(
            basePath = fragmentsPath,
            urlBuilder = ::defaultUrlBuilder,
        )

    @Produces
    @ApplicationScoped
    fun staticPageEngine(repository: FragmentRepository): StaticPageEngine = StaticPageEngine(repository)

    @Produces
    @ApplicationScoped
    fun blogEngine(repository: FragmentRepository): BlogEngine = BlogEngine(repository)

    @Produces
    @ApplicationScoped
    fun searchEngine(repository: FragmentRepository): LuceneSearchEngine {
        searchEngineBean = LuceneSearchEngine(repository)
        return searchEngineBean
    }

    @Produces
    @ApplicationScoped
    fun fragmentsEngine(
        staticEngine: StaticPageEngine,
        blogEngine: BlogEngine,
        searchEngine: LuceneSearchEngine,
    ): FragmentsEngine =
        FragmentsEngine(
            staticEngine = staticEngine,
            blogEngine = blogEngine,
            searchEngine = searchEngine,
        )

    @PreDestroy
    fun cleanup() {
        if (::searchEngineBean.isInitialized) {
            searchEngineBean.close()
        }
    }
}
