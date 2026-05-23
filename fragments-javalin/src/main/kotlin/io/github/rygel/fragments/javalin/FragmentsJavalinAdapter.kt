package io.github.rygel.fragments.javalin

import io.github.rygel.fragments.FragmentError
import io.github.rygel.fragments.FragmentTemplates
import io.github.rygel.fragments.FragmentViewModel
import io.github.rygel.fragments.TextEscapeUtils
import io.github.rygel.fragments.adapter.ErrorResponse
import io.github.rygel.fragments.adapter.FragmentsEngine
import io.javalin.config.JavalinConfig
import io.javalin.config.RoutesConfig
import io.javalin.http.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.CompletableFuture

fun RoutesConfig.fragmentsRoutes(
    engine: FragmentsEngine,
    renderer: TemplateRenderer?,
    javalinConfig: JavalinConfig? = null,
) {
    val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    javalinConfig?.events?.serverStopped {
        scope.cancel()
    }

    fun Context.handleAsync(block: suspend () -> Unit) {
        future {
            val cf = CompletableFuture<Void?>()
            scope.launch {
                val result = runCatching { block() }
                result.fold(
                    onSuccess = { cf.complete(null) },
                    onFailure = { cf.completeExceptionally(it) },
                )
            }
            cf
        }
    }

    before("*") { ctx ->
        engine.securityHeaders().forEach { (name, value) ->
            ctx.header(name, value)
        }
    }

    exception(FragmentError.ValidationFailed::class.java) { e, ctx ->
        ctx.status(400).json(ErrorResponse.badRequest(e.message ?: "Invalid request"))
    }

    exception(FragmentError.NotFound::class.java) { e, ctx ->
        ctx.status(404).json(ErrorResponse.notFound(e.message ?: "Resource not found"))
    }

    exception(FragmentError::class.java) { e, ctx ->
        ctx.status(500).json(ErrorResponse.internalError())
    }

    val render: (Context, String, Any) -> Unit = { ctx, template, viewModel ->
        val html = renderer?.render(template, viewModel) ?: ""
        ctx.html(html)
    }

    fun Context.writeJson(error: ErrorResponse) {
        contentType("application/json")
        val escapedError = TextEscapeUtils.escapeJson(error.error)
        val escapedMessage = TextEscapeUtils.escapeJson(error.message)
        result("{\"status\":${error.status},\"error\":\"$escapedError\",\"message\":\"$escapedMessage\"}")
    }

    val isHtmxRequest: (Context) -> Boolean = { ctx ->
        engine.isHtmxRequest(ctx.header(FragmentViewModel.HTMX_REQUEST_HEADER))
    }

    get("/") { ctx ->
        ctx.handleAsync {
            val fragments = engine.getHome()
            val viewModel = engine.createHomeViewModel(fragments, isHtmxRequest(ctx))
            render(ctx, FragmentTemplates.INDEX, viewModel)
        }
    }

    get("/page/{slug}") { ctx ->
        val slug = ctx.pathParam("slug")
        ctx.handleAsync {
            val fragment = engine.getPage(slug)
            if (fragment != null) {
                val viewModel = engine.createContentViewModel(fragment, isHtmxRequest(ctx))
                render(ctx, fragment.template, viewModel)
            } else {
                ctx.status(404).writeJson(ErrorResponse.notFound("Page not found: $slug"))
            }
        }
    }

    get("/blog") { ctx ->
        ctx.handleAsync {
            val pageResult = engine.getBlogOverview(page = 1)
            val viewModel = engine.createBlogOverviewViewModel(pageResult, isHtmxRequest(ctx))
            render(ctx, FragmentTemplates.BLOG_OVERVIEW, viewModel)
        }
    }

    get("/blog/page/{page}") { ctx ->
        val page = ctx.pathParam("page").toIntOrNull() ?: 1
        ctx.handleAsync {
            val pageResult = engine.getBlogOverview(page = page)
            val viewModel = engine.createBlogOverviewViewModel(pageResult, isHtmxRequest(ctx))
            render(ctx, FragmentTemplates.BLOG_OVERVIEW, viewModel)
        }
    }

    get("/blog/{year}/{month}/{slug}") { ctx ->
        val year = ctx.pathParam("year")
        val month = ctx.pathParam("month")
        val slug = ctx.pathParam("slug")
        ctx.handleAsync {
            val fragment = engine.getBlogPost(year, month, slug)
            if (fragment != null) {
                val viewModel = engine.createContentViewModel(fragment, isHtmxRequest(ctx))
                render(ctx, fragment.template, viewModel)
            } else {
                ctx.status(404).writeJson(ErrorResponse.notFound("Post not found"))
            }
        }
    }

    get("/blog/{year}/{month}/{slug}/related") { ctx ->
        val year = ctx.pathParam("year")
        val month = ctx.pathParam("month")
        val slug = ctx.pathParam("slug")
        ctx.handleAsync {
            val html = engine.getRelatedPostsFragment(year, month, slug)
            if (html != null) {
                ctx.html(html)
            } else {
                ctx.status(204)
            }
        }
    }

    get("/blog/tag/{tag}") { ctx ->
        val tag = ctx.pathParam("tag")
        val page = ctx.queryParam("page")?.toIntOrNull() ?: 1
        ctx.handleAsync {
            val pageResult = engine.getByTag(tag, page)
            val viewModel = engine.createTagViewModel(tag, pageResult, isHtmxRequest(ctx))
            render(ctx, FragmentTemplates.BLOG_OVERVIEW, viewModel)
        }
    }

    get("/blog/category/{category}") { ctx ->
        val category = ctx.pathParam("category")
        val page = ctx.queryParam("page")?.toIntOrNull() ?: 1
        ctx.handleAsync {
            val pageResult = engine.getByCategory(category, page)
            val viewModel = engine.createCategoryViewModel(category, pageResult, isHtmxRequest(ctx))
            render(ctx, FragmentTemplates.BLOG_OVERVIEW, viewModel)
        }
    }

    get("/blog/author/{slug}") { ctx ->
        val slug = ctx.pathParam("slug")
        val page = ctx.queryParam("page")?.toIntOrNull() ?: 1
        ctx.handleAsync {
            val pageResult = engine.getByAuthor(slug, page)
            val authorViewModel = engine.getAuthor(slug)
            val viewModel = engine.createAuthorPageViewModel(slug, pageResult, authorViewModel, isHtmxRequest(ctx))
            render(ctx, FragmentTemplates.BLOG_OVERVIEW, viewModel)
        }
    }

    get("/blog/archive/{year}") { ctx ->
        val year = ctx.pathParam("year")
        val yearInt = year.toIntOrNull() ?: throw IllegalArgumentException("Invalid year")
        ctx.handleAsync {
            val fragments = engine.getByYear(yearInt)
            val viewModel = engine.createArchiveViewModel("year", year, null, fragments, isHtmxRequest(ctx), yearInt, null)
            render(ctx, FragmentTemplates.ARCHIVE, viewModel)
        }
    }

    get("/blog/archive/{year}/{month}") { ctx ->
        val year = ctx.pathParam("year")
        val month = ctx.pathParam("month")
        val yearInt = year.toIntOrNull() ?: throw IllegalArgumentException("Invalid year")
        val monthInt = month.toIntOrNull() ?: throw IllegalArgumentException("Invalid month")

        ctx.handleAsync {
            val fragments = engine.getByYearMonth(yearInt, monthInt)
            val viewModel = engine.createArchiveViewModel("month", year, month, fragments, isHtmxRequest(ctx), yearInt, monthInt)
            render(ctx, FragmentTemplates.ARCHIVE, viewModel)
        }
    }

    val rssHandler: (Context) -> Unit = { ctx ->
        ctx.handleAsync {
            val rssXml = engine.generateRssFeed()
            ctx.contentType("application/rss+xml")
            ctx.result(rssXml)
        }
    }

    get("/rss.xml", rssHandler)
    get("/feed.xml", rssHandler)

    get("/sitemap.xml") { ctx ->
        ctx.handleAsync {
            val sitemapXml = engine.generateSitemap()
            ctx.contentType("application/xml")
            ctx.result(sitemapXml)
        }
    }

    get("/robots.txt") { ctx ->
        val body = engine.generateRobotsTxt()
        ctx.contentType("text/plain")
        ctx.result(body)
    }

    get("/llms.txt") { ctx ->
        ctx.handleAsync {
            val body = engine.generateLlmsTxt()
            ctx.contentType("text/plain")
            ctx.result(body)
        }
    }

    get("/search") { ctx ->
        val query = ctx.queryParam("q") ?: throw IllegalArgumentException("Query parameter 'q' is required")
        ctx.handleAsync {
            val results = engine.search(query)
            val viewModel = engine.createSearchViewModel(query, results, isHtmxRequest(ctx))
            render(ctx, FragmentTemplates.SEARCH, viewModel)
        }
    }

    get("/api/autocomplete") { ctx ->
        val query = ctx.queryParam("q") ?: throw IllegalArgumentException("Query parameter 'q' is required")
        val limit = ctx.queryParam("limit")?.toIntOrNull() ?: 10
        ctx.handleAsync {
            val suggestions = engine.autocomplete(query, limit)
            ctx.json(suggestions)
        }
    }
}

interface TemplateRenderer {
    fun render(
        template: String,
        viewModel: Any,
    ): String
}
