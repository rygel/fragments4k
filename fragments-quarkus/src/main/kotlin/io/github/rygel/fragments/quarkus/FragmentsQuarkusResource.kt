package io.github.rygel.fragments.quarkus

import io.github.rygel.fragments.FragmentError
import io.github.rygel.fragments.FragmentViewModel
import io.github.rygel.fragments.adapter.FragmentsEngine
import jakarta.inject.Inject
import jakarta.ws.rs.DefaultValue
import jakarta.ws.rs.GET
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.Produces
import jakarta.ws.rs.QueryParam
import jakarta.ws.rs.core.Context
import jakarta.ws.rs.core.HttpHeaders
import jakarta.ws.rs.core.MediaType
import jakarta.ws.rs.core.Response

@Path("/")
class FragmentsQuarkusResource
    @Inject
    constructor(
        private val engine: FragmentsEngine,
    ) {
        @GET
        suspend fun home(
            @Context headers: HttpHeaders,
        ): Response {
            val fragments = engine.getHome()
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createHomeViewModel(fragments, isPartial)
            return Response.ok(viewModel).build()
        }

        @GET
        @Path("/page/{slug}")
        suspend fun page(
            @PathParam("slug") slug: String,
            @Context headers: HttpHeaders,
        ): Response {
            val fragment = engine.getPage(slug)
            val isPartial = isHtmxRequest(headers)
            return if (fragment != null) {
                val contentViewModel = engine.createContentViewModel(fragment, isPartial)
                Response.ok(contentViewModel).build()
            } else {
                throw FragmentError.NotFound(slug)
            }
        }

        @GET
        @Path("/blog")
        suspend fun blogOverview(
            @QueryParam("page") page: Int?,
            @Context headers: HttpHeaders,
        ): Response {
            val pageResult = engine.getBlogOverview(page ?: 1)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createBlogOverviewViewModel(pageResult, isPartial)
            return Response.ok(viewModel).build()
        }

        @GET
        @Path("/blog/page/{page}")
        suspend fun blogOverviewByPath(
            @PathParam("page") page: Int,
            @Context headers: HttpHeaders,
        ): Response = blogOverview(page, headers)

        @GET
        @Path("/blog/{year}/{month}/{slug}")
        suspend fun blogPost(
            @PathParam("year") year: String,
            @PathParam("month") month: String,
            @PathParam("slug") slug: String,
            @Context headers: HttpHeaders,
        ): Response {
            val fragment = engine.getBlogPost(year, month, slug)
            val isPartial = isHtmxRequest(headers)
            return if (fragment != null) {
                val contentViewModel = engine.createContentViewModel(fragment, isPartial)
                Response.ok(contentViewModel).build()
            } else {
                throw FragmentError.NotFound(slug)
            }
        }

        @GET
        @Path("/blog/tag/{tag}")
        suspend fun byTag(
            @PathParam("tag") tag: String,
            @QueryParam("page") page: Int?,
            @Context headers: HttpHeaders,
        ): Response {
            val pageResult = engine.getByTag(tag, page ?: 1)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createTagViewModel(tag, pageResult, isPartial)
            return Response.ok(viewModel).build()
        }

        @GET
        @Path("/blog/category/{category}")
        suspend fun byCategory(
            @PathParam("category") category: String,
            @QueryParam("page") page: Int?,
            @Context headers: HttpHeaders,
        ): Response {
            val pageResult = engine.getByCategory(category, page ?: 1)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createCategoryViewModel(category, pageResult, isPartial)
            return Response.ok(viewModel).build()
        }

        @GET
        @Path("/blog/author/{slug}")
        suspend fun byAuthor(
            @PathParam("slug") slug: String,
            @QueryParam("page") page: Int?,
            @Context headers: HttpHeaders,
        ): Response {
            val pageResult = engine.getByAuthor(slug, page ?: 1)
            val isPartial = isHtmxRequest(headers)
            val author = engine.getAuthor(slug)
            val viewModel = engine.createAuthorPageViewModel(slug, pageResult, author, isPartial)
            return Response.ok(viewModel).build()
        }

        @GET
        @Path("/blog/{year}/{month}/{slug}/related")
        suspend fun relatedPosts(
            @PathParam("year") year: String,
            @PathParam("month") month: String,
            @PathParam("slug") slug: String,
        ): Response {
            val html = engine.getRelatedPostsFragment(year, month, slug)
            return if (html != null) {
                Response.ok(html).build()
            } else {
                Response.noContent().build()
            }
        }

        private fun isHtmxRequest(headers: HttpHeaders): Boolean =
            engine.isHtmxRequest(headers.getHeaderString(FragmentViewModel.HTMX_REQUEST_HEADER))

        @GET
        @Path("/rss.xml")
        @Produces("application/rss+xml")
        suspend fun rss(): Response {
            val rssXml = engine.generateRssFeed()
            return Response
                .ok()
                .header("Content-Type", "application/rss+xml; charset=utf-8")
                .entity(rssXml)
                .build()
        }

        @GET
        @Path("/feed.xml")
        @Produces("application/rss+xml")
        suspend fun feed(): Response = rss()

        @GET
        @Path("/blog/archive/{year}")
        suspend fun archiveYear(
            @PathParam("year") year: String,
            @Context headers: HttpHeaders,
        ): Response {
            val yearInt = year.toIntOrNull() ?: throw IllegalArgumentException("Invalid year")
            val fragments = engine.getByYear(yearInt)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createArchiveViewModel("year", year, null, fragments, isPartial, yearInt, null)
            return Response.ok(viewModel).build()
        }

        @GET
        @Path("/blog/archive/{year}/{month}")
        suspend fun archiveYearMonth(
            @PathParam("year") year: String,
            @PathParam("month") month: String,
            @Context headers: HttpHeaders,
        ): Response {
            val yearInt = year.toIntOrNull() ?: throw IllegalArgumentException("Invalid year")
            val monthInt = month.toIntOrNull() ?: throw IllegalArgumentException("Invalid month")
            val fragments = engine.getByYearMonth(yearInt, monthInt)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createArchiveViewModel("year-month", year, month, fragments, isPartial, yearInt, monthInt)
            return Response.ok(viewModel).build()
        }

        @GET
        @Path("/search")
        suspend fun search(
            @QueryParam("q") query: String?,
            @Context headers: HttpHeaders,
        ): Response {
            if (query.isNullOrBlank()) throw IllegalArgumentException("Query parameter 'q' is required")
            val results = engine.search(query)
            val isPartial = isHtmxRequest(headers)
            val viewModel = engine.createSearchViewModel(query, results, isPartial)
            return Response.ok(viewModel).build()
        }

        @GET
        @Path("/api/autocomplete")
        @Produces(MediaType.APPLICATION_JSON)
        suspend fun autocomplete(
            @QueryParam("q") query: String,
            @QueryParam("limit") @DefaultValue("10") limit: Int,
        ): Response = Response.ok(engine.autocomplete(query, limit)).build()

        @GET
        @Path("/sitemap.xml")
        @Produces("application/xml")
        suspend fun sitemap(): Response {
            val sitemapXml = engine.generateSitemap()
            return Response
                .ok()
                .header("Content-Type", "application/xml; charset=utf-8")
                .entity(sitemapXml)
                .build()
        }

        @GET
        @Path("/robots.txt")
        @Produces("text/plain")
        fun robotsTxt(): Response {
            val body = engine.generateRobotsTxt()
            return Response
                .ok()
                .header("Content-Type", "text/plain; charset=utf-8")
                .entity(body)
                .build()
        }

        @GET
        @Path("/llms.txt")
        @Produces("text/plain")
        suspend fun llmsTxt(): Response {
            val body = engine.generateLlmsTxt()
            return Response
                .ok()
                .header("Content-Type", "text/plain; charset=utf-8")
                .entity(body)
                .build()
        }
    }
