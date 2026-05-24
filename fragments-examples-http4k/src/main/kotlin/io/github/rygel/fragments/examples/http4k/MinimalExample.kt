package io.github.rygel.fragments.examples.http4k

import io.github.rygel.fragments.FileSystemFragmentRepository
import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.adapter.defaultUrlBuilder
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.http4k.FragmentsHttp4kAdapter
import io.github.rygel.fragments.lucene.LuceneSearchEngine
import io.github.rygel.fragments.static.StaticPageEngine
import kotlinx.coroutines.runBlocking
import org.http4k.server.Netty
import org.http4k.server.asServer
import org.http4k.template.PebbleTemplates

fun main() {
    val contentPath = System.getProperty("fragments.path") ?: "./content"

    val repository =
        FileSystemFragmentRepository(
            basePath = contentPath,
            urlBuilder = { fragment -> defaultUrlBuilder(fragment) },
        )

    runBlocking {
        val searchEngine = LuceneSearchEngine(repository, null)
        searchEngine.index()

        val engine =
            FragmentsEngine(
                staticEngine = StaticPageEngine(repository),
                blogEngine = BlogEngine(repository),
                searchEngine = searchEngine,
                siteTitle = "My Fragments4k Blog",
                siteDescription = "A minimal blog powered by Fragments4k",
                siteUrl = "http://localhost:8080",
            )

        Runtime.getRuntime().addShutdownHook(Thread({ engine.close() }, "shutdown"))

        val renderer = PebbleTemplates().HotReload("src/main/resources/templates")
        val adapter = FragmentsHttp4kAdapter(engine, renderer)

        adapter.createRoutes().asServer(Netty(8080)).start()

        println("Fragments4k running at http://localhost:8080")
        println("RSS feed at http://localhost:8080/rss.xml")
        println("Press Ctrl+C to stop")
        Thread.currentThread().join()
    }
}
