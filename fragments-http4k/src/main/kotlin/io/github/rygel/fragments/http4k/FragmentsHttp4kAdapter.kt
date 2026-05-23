package io.github.rygel.fragments.http4k

import io.github.rygel.fragments.FragmentError
import io.github.rygel.fragments.FragmentTemplates
import io.github.rygel.fragments.FragmentViewModel
import io.github.rygel.fragments.adapter.ErrorResponse
import io.github.rygel.fragments.adapter.FragmentsEngine
import kotlinx.coroutines.runBlocking
import org.http4k.core.Filter
import org.http4k.core.Method.GET
import org.http4k.core.Request
import org.http4k.core.Response
import org.http4k.core.Status
import org.http4k.core.then
import org.http4k.format.Jackson
import org.http4k.routing.RoutingHttpHandler
import org.http4k.routing.bind
import org.http4k.routing.path
import org.http4k.routing.routes
import org.http4k.template.TemplateRenderer
import org.http4k.template.ViewModel
import org.slf4j.LoggerFactory

class FragmentsHttp4kAdapter(
    private val engine: FragmentsEngine,
    private val renderer: TemplateRenderer,
) {
    private val logger = LoggerFactory.getLogger(FragmentsHttp4kAdapter::class.java)

    private val json = Jackson

    @Suppress("TooGenericExceptionCaught")
    private val errorFilter =
        Filter { next ->
            { request ->
                try {
                    next(request)
                } catch (e: FragmentError.ValidationFailed) {
                    logger.warn("Bad request: {}", e.message)
                    Response(Status.BAD_REQUEST)
                        .header("Content-Type", "application/json")
                        .body(json.asFormatString(ErrorResponse.badRequest(e.message ?: "Invalid request")))
                } catch (e: FragmentError.NotFound) {
                    logger.warn("Not found: {}", e.message)
                    Response(Status.NOT_FOUND)
                        .header("Content-Type", "application/json")
                        .body(json.asFormatString(ErrorResponse.notFound(e.message ?: "Resource not found")))
                } catch (e: FragmentError) {
                    logger.error("Fragment error", e)
                    Response(Status.INTERNAL_SERVER_ERROR)
                        .header("Content-Type", "application/json")
                        .body(json.asFormatString(ErrorResponse.internalError()))
                } catch (e: Exception) {
                    logger.error("Unhandled exception", e)
                    Response(Status.INTERNAL_SERVER_ERROR)
                        .header("Content-Type", "application/json")
                        .body(json.asFormatString(ErrorResponse.internalError()))
                }
            }
        }

    fun createRoutes(): RoutingHttpHandler {
        val securityFilter =
            Filter { next ->
                { request ->
                    var response = next(request)
                    for ((name, value) in engine.securityHeaders()) {
                        response = response.header(name, value)
                    }
                    response
                }
            }
        return errorFilter.then(securityFilter).then(
            routes(
                "/" bind GET to { request -> handleHome(request) },
                "/page/{slug}" bind GET to { request -> handlePage(request) },
                "/blog" bind GET to { request -> handleBlogOverview(request) },
                "/blog/page/{page}" bind GET to { request -> handleBlogOverview(request) },
                "/blog/{year}/{month}/{slug}" bind GET to { request -> handleBlogPost(request) },
                "/blog/{year}/{month}/{slug}/related" bind GET to { request -> handleRelatedPosts(request) },
                "/blog/tag/{tag}" bind GET to { request -> handleByTag(request) },
                "/blog/category/{category}" bind GET to { request -> handleByCategory(request) },
                "/blog/author/{slug}" bind GET to { request -> handleByAuthor(request) },
                "/blog/archive/{year}" bind GET to { request -> handleArchiveYear(request) },
                "/blog/archive/{year}/{month}" bind GET to { request -> handleArchiveYearMonth(request) },
                "/search" bind GET to { request -> handleSearch(request) },
                "/api/autocomplete" bind GET to { request -> handleAutocomplete(request) },
                "/rss.xml" bind GET to { _ -> handleRss() },
                "/feed.xml" bind GET to { _ -> handleRss() },
                "/sitemap.xml" bind GET to { _ -> handleSitemap() },
                "/robots.txt" bind GET to { _ -> handleRobotsTxt() },
                "/llms.txt" bind GET to { _ -> handleLlmsTxt() },
            ),
        )
    }

    private fun handleHome(request: Request): Response =
        runBlocking {
            val fragments = engine.getHome()
            val vm = engine.createHomeViewModel(fragments, isHtmxRequest(request))
            renderResponse(Http4kViewModel(FragmentTemplates.INDEX, vm))
        }

    private fun handlePage(request: Request): Response {
        val slug = request.path("slug") ?: return Response(Status.NOT_FOUND)
        return runBlocking {
            val fragment = engine.getPage(slug)
            if (fragment != null) {
                val vm = engine.createContentViewModel(fragment, isHtmxRequest(request))
                renderResponse(Http4kViewModel(fragment.template, vm))
            } else {
                throw FragmentError.NotFound(slug)
            }
        }
    }

    private fun handleBlogOverview(request: Request): Response {
        val page = request.path("page")?.toIntOrNull() ?: 1
        return runBlocking {
            val pageResult = engine.getBlogOverview(page)
            val vm = engine.createBlogOverviewViewModel(pageResult, isHtmxRequest(request))
            renderResponse(Http4kViewModel(FragmentTemplates.BLOG_OVERVIEW, vm))
        }
    }

    private fun handleBlogPost(request: Request): Response {
        val year = request.path("year") ?: return Response(Status.NOT_FOUND)
        val month = request.path("month") ?: return Response(Status.NOT_FOUND)
        val slug = request.path("slug") ?: return Response(Status.NOT_FOUND)

        return runBlocking {
            val fragment = engine.getBlogPost(year, month, slug)
            if (fragment != null) {
                val vm = engine.createContentViewModel(fragment, isHtmxRequest(request))
                renderResponse(Http4kViewModel(fragment.template, vm))
            } else {
                throw FragmentError.NotFound(slug)
            }
        }
    }

    private fun handleByTag(request: Request): Response {
        val tag = request.path("tag") ?: return Response(Status.NOT_FOUND)
        val page = request.query("page")?.toIntOrNull() ?: 1
        return runBlocking {
            val pageResult = engine.getByTag(tag, page)
            val vm = engine.createTagViewModel(tag, pageResult, isHtmxRequest(request))
            renderResponse(Http4kViewModel(FragmentTemplates.BLOG_OVERVIEW, vm))
        }
    }

    private fun handleByCategory(request: Request): Response {
        val category = request.path("category") ?: return Response(Status.NOT_FOUND)
        val page = request.query("page")?.toIntOrNull() ?: 1
        return runBlocking {
            val pageResult = engine.getByCategory(category, page)
            val vm = engine.createCategoryViewModel(category, pageResult, isHtmxRequest(request))
            renderResponse(Http4kViewModel(FragmentTemplates.BLOG_OVERVIEW, vm))
        }
    }

    private fun handleByAuthor(request: Request): Response {
        val slug = request.path("slug") ?: return Response(Status.NOT_FOUND)
        val page = request.query("page")?.toIntOrNull() ?: 1
        return runBlocking {
            val pageResult = engine.getByAuthor(slug, page)
            val authorViewModel = engine.getAuthor(slug)
            val vm = engine.createAuthorPageViewModel(slug, pageResult, authorViewModel, isHtmxRequest(request))
            renderResponse(Http4kViewModel(FragmentTemplates.BLOG_OVERVIEW, vm))
        }
    }

    private fun handleRss(): Response =
        runBlocking {
            val rssXml = engine.generateRssFeed()
            Response(Status.OK)
                .header("Content-Type", "application/rss+xml; charset=utf-8")
                .body(rssXml)
        }

    private fun handleSitemap(): Response =
        runBlocking {
            val sitemapXml = engine.generateSitemap()
            Response(Status.OK)
                .header("Content-Type", "application/xml; charset=utf-8")
                .body(sitemapXml)
        }

    private fun handleRobotsTxt(): Response {
        val body = engine.generateRobotsTxt()
        return Response(Status.OK)
            .header("Content-Type", "text/plain; charset=utf-8")
            .body(body)
    }

    private fun handleLlmsTxt(): Response =
        runBlocking {
            val body = engine.generateLlmsTxt()
            Response(Status.OK)
                .header("Content-Type", "text/plain; charset=utf-8")
                .body(body)
        }

    private fun handleSearch(request: Request): Response {
        val query = request.query("q") ?: throw FragmentError.ValidationFailed("Query parameter 'q' is required")
        return runBlocking {
            val results = engine.search(query)
            val vm = engine.createSearchViewModel(query, results, isHtmxRequest(request))
            renderResponse(Http4kViewModel(FragmentTemplates.SEARCH, vm))
        }
    }

    private fun handleAutocomplete(request: Request): Response {
        val query = request.query("q") ?: throw FragmentError.ValidationFailed("Query parameter 'q' is required")
        val limit = request.query("limit")?.toIntOrNull() ?: 10
        return runBlocking {
            val suggestions = engine.autocomplete(query, limit)
            Response(Status.OK)
                .header("Content-Type", "application/json; charset=utf-8")
                .body(json.asFormatString(suggestions))
        }
    }

    private fun handleArchiveYear(request: Request): Response {
        val year = request.path("year") ?: return Response(Status.NOT_FOUND)
        return runBlocking {
            val yearInt = year.toIntOrNull() ?: throw FragmentError.ValidationFailed("Invalid year")
            val fragments = engine.getByYear(yearInt)
            val vm =
                engine.createArchiveViewModel(
                    type = "year",
                    year = year,
                    month = null,
                    fragments = fragments,
                    isHtmx = isHtmxRequest(request),
                    yearInt = yearInt,
                    monthInt = null,
                )
            renderResponse(Http4kViewModel(FragmentTemplates.ARCHIVE, vm))
        }
    }

    private fun handleArchiveYearMonth(request: Request): Response {
        val year = request.path("year") ?: return Response(Status.NOT_FOUND)
        val month = request.path("month") ?: return Response(Status.NOT_FOUND)
        return runBlocking {
            val yearInt = year.toIntOrNull() ?: throw FragmentError.ValidationFailed("Invalid year")
            val monthInt = month.toIntOrNull() ?: throw FragmentError.ValidationFailed("Invalid month")
            val fragments = engine.getByYearMonth(yearInt, monthInt)
            val vm =
                engine.createArchiveViewModel(
                    type = "year-month",
                    year = year,
                    month = month,
                    fragments = fragments,
                    isHtmx = isHtmxRequest(request),
                    yearInt = yearInt,
                    monthInt = monthInt,
                )
            renderResponse(Http4kViewModel(FragmentTemplates.ARCHIVE, vm))
        }
    }

    private fun handleRelatedPosts(request: Request): Response {
        val year = request.path("year") ?: return Response(Status.NOT_FOUND)
        val month = request.path("month") ?: return Response(Status.NOT_FOUND)
        val slug = request.path("slug") ?: return Response(Status.NOT_FOUND)
        return runBlocking {
            val html = engine.getRelatedPostsFragment(year, month, slug)
            if (html != null) {
                Response(Status.OK).body(html)
            } else {
                Response(Status.NO_CONTENT)
            }
        }
    }

    private fun isHtmxRequest(request: Request): Boolean = engine.isHtmxRequest(request.header(FragmentViewModel.HTMX_REQUEST_HEADER))

    private fun renderResponse(viewModel: ViewModel): Response {
        val rendered = renderer(viewModel)
        return Response(Status.OK).body(rendered)
    }

    private data class Http4kViewModel(
        private val templateName: String,
        val model: Any,
    ) : ViewModel {
        override fun template(): String = templateName
    }
}
