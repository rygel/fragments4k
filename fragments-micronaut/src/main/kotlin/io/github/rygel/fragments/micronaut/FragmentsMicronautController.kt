package io.github.rygel.fragments.micronaut

import io.github.rygel.fragments.FragmentError
import io.github.rygel.fragments.FragmentViewModel
import io.github.rygel.fragments.adapter.FragmentsEngine
import io.micronaut.http.HttpHeaders
import io.micronaut.http.HttpResponse
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Get
import io.micronaut.http.annotation.Produces
import io.micronaut.http.annotation.QueryValue
import jakarta.inject.Inject

@Controller("/")
class FragmentsMicronautController
    @Inject
    constructor(
        private val engine: FragmentsEngine,
    ) {
        @Get("/")
        suspend fun home(headers: HttpHeaders): HttpResponse<Any> {
            val fragments = engine.getHome()
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createHomeViewModel(fragments, isPartial)
            return HttpResponse.ok(viewModel)
        }

        @Get("/page/{slug}")
        suspend fun page(
            slug: String,
            headers: HttpHeaders,
        ): HttpResponse<Any> {
            val fragment = engine.getPage(slug)
            val isPartial = isHtmxRequest(headers)
            return if (fragment != null) {
                val contentViewModel = engine.createContentViewModel(fragment, isPartial)
                HttpResponse.ok(contentViewModel)
            } else {
                throw FragmentError.NotFound(slug)
            }
        }

        @Get("/blog")
        suspend fun blogOverview(
            @QueryValue(defaultValue = "1") page: Int,
            headers: HttpHeaders,
        ): HttpResponse<Any> {
            val pageResult = engine.getBlogOverview(page)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createBlogOverviewViewModel(pageResult, isPartial)
            return HttpResponse.ok(viewModel)
        }

        @Get("/blog/page/{page}")
        suspend fun blogOverviewByPath(
            page: Int,
            headers: HttpHeaders,
        ): HttpResponse<Any> = blogOverview(page, headers)

        @Get("/blog/{year}/{month}/{slug}")
        suspend fun blogPost(
            year: String,
            month: String,
            slug: String,
            headers: HttpHeaders,
        ): HttpResponse<Any> {
            val fragment = engine.getBlogPost(year, month, slug)
            val isPartial = isHtmxRequest(headers)
            return if (fragment != null) {
                val contentViewModel = engine.createContentViewModel(fragment, isPartial)
                HttpResponse.ok(contentViewModel)
            } else {
                throw FragmentError.NotFound(slug)
            }
        }

        @Get("/blog/tag/{tag}")
        suspend fun byTag(
            tag: String,
            @QueryValue(defaultValue = "1") page: Int,
            headers: HttpHeaders,
        ): HttpResponse<Any> {
            val pageResult = engine.getByTag(tag, page)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createTagViewModel(tag, pageResult, isPartial)
            return HttpResponse.ok(viewModel)
        }

        @Get("/blog/category/{category}")
        suspend fun byCategory(
            category: String,
            @QueryValue(defaultValue = "1") page: Int,
            headers: HttpHeaders,
        ): HttpResponse<Any> {
            val pageResult = engine.getByCategory(category, page)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createCategoryViewModel(category, pageResult, isPartial)
            return HttpResponse.ok(viewModel)
        }

        @Get("/blog/author/{slug}")
        suspend fun byAuthor(
            slug: String,
            @QueryValue(defaultValue = "1") page: Int,
            headers: HttpHeaders,
        ): HttpResponse<Any> {
            val pageResult = engine.getByAuthor(slug, page)
            val isPartial = isHtmxRequest(headers)
            val author = engine.getAuthor(slug)
            val viewModel = engine.createAuthorPageViewModel(slug, pageResult, author, isPartial)
            return HttpResponse.ok(viewModel)
        }

        @Get("/blog/{year}/{month}/{slug}/related")
        suspend fun relatedPosts(
            year: String,
            month: String,
            slug: String,
        ): HttpResponse<Any> {
            val html = engine.getRelatedPostsFragment(year, month, slug)
            return if (html != null) {
                HttpResponse.ok(html)
            } else {
                HttpResponse.noContent()
            }
        }

        private fun isHtmxRequest(headers: HttpHeaders): Boolean = engine.isHtmxRequest(headers.get(FragmentViewModel.HTMX_REQUEST_HEADER))

        @Get("/rss.xml")
        @Produces(value = ["application/rss+xml;charset=utf-8"])
        suspend fun rss(): HttpResponse<String> {
            val rssXml = engine.generateRssFeed()
            return HttpResponse
                .ok(rssXml)
                .header("Content-Type", "application/rss+xml; charset=utf-8")
        }

        @Get("/feed.xml")
        @Produces(value = ["application/rss+xml;charset=utf-8"])
        suspend fun feed(): HttpResponse<String> = rss()

        @Get("/blog/archive/{year}")
        suspend fun archiveYear(
            year: String,
            headers: HttpHeaders,
        ): HttpResponse<Any> {
            val yearInt = year.toIntOrNull() ?: throw IllegalArgumentException("Invalid year")
            val fragments = engine.getByYear(yearInt)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createArchiveViewModel("year", year, null, fragments, isPartial, yearInt, null)
            return HttpResponse.ok(viewModel)
        }

        @Get("/blog/archive/{year}/{month}")
        suspend fun archiveYearMonth(
            year: String,
            month: String,
            headers: HttpHeaders,
        ): HttpResponse<Any> {
            val yearInt = year.toIntOrNull() ?: throw IllegalArgumentException("Invalid year")
            val monthInt = month.toIntOrNull() ?: throw IllegalArgumentException("Invalid month")
            val fragments = engine.getByYearMonth(yearInt, monthInt)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createArchiveViewModel("year-month", year, month, fragments, isPartial, yearInt, monthInt)
            return HttpResponse.ok(viewModel)
        }

        @Get("/search")
        suspend fun search(
            @QueryValue("q") query: String,
            headers: HttpHeaders,
        ): HttpResponse<Any> {
            val results = engine.search(query)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createSearchViewModel(query, results, isPartial)
            return HttpResponse.ok(viewModel)
        }

        @Get("/api/autocomplete")
        @Produces(MediaType.APPLICATION_JSON)
        suspend fun autocomplete(
            @QueryValue q: String,
            @QueryValue(defaultValue = "10") limit: Int,
        ): HttpResponse<Any> = HttpResponse.ok(engine.autocomplete(q, limit))

        @Get("/sitemap.xml")
        @Produces("application/xml;charset=utf-8")
        suspend fun sitemap(): HttpResponse<String> {
            val sitemapXml = engine.generateSitemap()
            return HttpResponse
                .ok(sitemapXml)
                .header("Content-Type", "application/xml; charset=utf-8")
        }

        @Get("/robots.txt")
        @Produces("text/plain;charset=utf-8")
        fun robotsTxt(): HttpResponse<String> {
            val body = engine.generateRobotsTxt()
            return HttpResponse
                .ok(body)
                .header("Content-Type", "text/plain; charset=utf-8")
        }

        @Get("/llms.txt")
        @Produces("text/plain;charset=utf-8")
        suspend fun llmsTxt(): HttpResponse<String> {
            val body = engine.generateLlmsTxt()
            return HttpResponse
                .ok(body)
                .header("Content-Type", "text/plain; charset=utf-8")
        }
    }
