package io.github.rygel.fragments.spring

import io.github.rygel.fragments.FragmentTemplates
import io.github.rygel.fragments.FragmentViewModel
import io.github.rygel.fragments.adapter.FragmentsEngine
import io.github.rygel.fragments.lucene.SearchSuggestion
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Controller
import org.springframework.ui.Model
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.ModelAttribute
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseBody
import org.springframework.web.server.ResponseStatusException

@Controller
class FragmentsSpringController(
    private val engine: FragmentsEngine,
) {
    @ModelAttribute
    fun setSecurityHeaders(response: HttpServletResponse) {
        engine.securityHeaders().forEach { (name, value) ->
            response.setHeader(name, value)
        }
    }

    @GetMapping("/")
    suspend fun home(
        @RequestHeader(value = FragmentViewModel.HTMX_REQUEST_HEADER, required = false) htmxRequest: String?,
        model: Model,
    ): String {
        val fragments = engine.getHome()
        val isPartial = engine.isHtmxRequest(htmxRequest)
        model.addAttribute("viewModel", engine.createHomeViewModel(fragments, isPartial))
        return FragmentTemplates.INDEX
    }

    @GetMapping("/page/{slug}")
    suspend fun page(
        @PathVariable slug: String,
        @RequestHeader(value = FragmentViewModel.HTMX_REQUEST_HEADER, required = false) htmxRequest: String?,
        model: Model,
    ): String {
        val fragment = engine.getPage(slug)
        val isPartial = engine.isHtmxRequest(htmxRequest)
        return if (fragment != null) {
            model.addAttribute("viewModel", engine.createContentViewModel(fragment, isPartial))
            fragment.template
        } else {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Page not found: $slug")
        }
    }

    @GetMapping("/blog")
    suspend fun blogOverview(
        @RequestParam(defaultValue = "1") page: Int,
        @RequestHeader(value = FragmentViewModel.HTMX_REQUEST_HEADER, required = false) htmxRequest: String?,
        model: Model,
    ): String {
        val pageResult = engine.getBlogOverview(page)
        val isPartial = engine.isHtmxRequest(htmxRequest)
        model.addAttribute("viewModel", engine.createBlogOverviewViewModel(pageResult, isPartial))
        return FragmentTemplates.BLOG_OVERVIEW
    }

    @GetMapping("/blog/page/{page}")
    suspend fun blogOverviewByPath(
        @PathVariable page: Int,
        @RequestHeader(value = FragmentViewModel.HTMX_REQUEST_HEADER, required = false) htmxRequest: String?,
        model: Model,
    ): String = blogOverview(page, htmxRequest, model)

    @GetMapping("/blog/{year}/{month}/{slug}")
    suspend fun blogPost(
        @PathVariable year: String,
        @PathVariable month: String,
        @PathVariable slug: String,
        @RequestHeader(value = FragmentViewModel.HTMX_REQUEST_HEADER, required = false) htmxRequest: String?,
        model: Model,
    ): String {
        val fragment = engine.getBlogPost(year, month, slug)
        val isPartial = engine.isHtmxRequest(htmxRequest)
        return if (fragment != null) {
            model.addAttribute("viewModel", engine.createContentViewModel(fragment, isPartial))
            fragment.template
        } else {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Blog post not found: $year/$month/$slug")
        }
    }

    @GetMapping("/blog/tag/{tag}")
    suspend fun byTag(
        @PathVariable tag: String,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestHeader(value = FragmentViewModel.HTMX_REQUEST_HEADER, required = false) htmxRequest: String?,
        model: Model,
    ): String {
        val pageResult = engine.getByTag(tag, page)
        val isPartial = engine.isHtmxRequest(htmxRequest)
        model.addAttribute("viewModel", engine.createTagViewModel(tag, pageResult, isPartial))
        return FragmentTemplates.BLOG_OVERVIEW
    }

    @GetMapping("/blog/category/{category}")
    suspend fun byCategory(
        @PathVariable category: String,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestHeader(value = FragmentViewModel.HTMX_REQUEST_HEADER, required = false) htmxRequest: String?,
        model: Model,
    ): String {
        val pageResult = engine.getByCategory(category, page)
        val isPartial = engine.isHtmxRequest(htmxRequest)
        model.addAttribute("viewModel", engine.createCategoryViewModel(category, pageResult, isPartial))
        return FragmentTemplates.BLOG_OVERVIEW
    }

    @GetMapping("/blog/author/{slug}")
    suspend fun byAuthor(
        @PathVariable slug: String,
        @RequestParam(defaultValue = "1") page: Int,
        @RequestHeader(value = FragmentViewModel.HTMX_REQUEST_HEADER, required = false) htmxRequest: String?,
        model: Model,
    ): String {
        val pageResult = engine.getByAuthor(slug, page)
        val isPartial = engine.isHtmxRequest(htmxRequest)
        val author = engine.getAuthor(slug)
        model.addAttribute("viewModel", engine.createAuthorPageViewModel(slug, pageResult, author, isPartial))
        return FragmentTemplates.BLOG_OVERVIEW
    }

    @GetMapping(value = ["/rss.xml", "/feed.xml"], produces = ["application/rss+xml;charset=utf-8", MediaType.APPLICATION_XML_VALUE])
    suspend fun rss(): String = engine.generateRssFeed()

    @GetMapping("/blog/archive/{year}")
    suspend fun archiveYear(
        @PathVariable year: String,
        @RequestHeader(value = FragmentViewModel.HTMX_REQUEST_HEADER, required = false) htmxRequest: String?,
        model: Model,
    ): String {
        val yearInt = year.toIntOrNull() ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid year")
        val fragments = engine.getByYear(yearInt)
        val isPartial = engine.isHtmxRequest(htmxRequest)
        model.addAttribute(
            "viewModel",
            engine.createArchiveViewModel("year", year, null, fragments, isPartial, yearInt, null),
        )
        return FragmentTemplates.ARCHIVE
    }

    @GetMapping("/blog/archive/{year}/{month}")
    suspend fun archiveYearMonth(
        @PathVariable year: String,
        @PathVariable month: String,
        @RequestHeader(value = FragmentViewModel.HTMX_REQUEST_HEADER, required = false) htmxRequest: String?,
        model: Model,
    ): String {
        val yearInt = year.toIntOrNull() ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid year")
        val monthInt = month.toIntOrNull() ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid month")
        val fragments = engine.getByYearMonth(yearInt, monthInt)
        val isPartial = engine.isHtmxRequest(htmxRequest)
        model.addAttribute(
            "viewModel",
            engine.createArchiveViewModel("year-month", year, month, fragments, isPartial, yearInt, monthInt),
        )
        return FragmentTemplates.ARCHIVE
    }

    @GetMapping("/search")
    suspend fun search(
        @RequestParam("q") query: String,
        @RequestHeader(value = FragmentViewModel.HTMX_REQUEST_HEADER, required = false) htmxRequest: String?,
        model: Model,
    ): String {
        val results = engine.search(query)
        val isPartial = engine.isHtmxRequest(htmxRequest)
        model.addAttribute("viewModel", engine.createSearchViewModel(query, results, isPartial))
        return FragmentTemplates.SEARCH
    }

    @GetMapping("/blog/{year}/{month}/{slug}/related")
    suspend fun relatedPosts(
        @PathVariable year: String,
        @PathVariable month: String,
        @PathVariable slug: String,
    ): ResponseEntity<String> {
        val html = engine.getRelatedPostsFragment(year, month, slug)
        return if (html != null) ResponseEntity.ok().body(html) else ResponseEntity.noContent().build()
    }

    @GetMapping("/api/autocomplete")
    @ResponseBody
    suspend fun autocomplete(
        @RequestParam("q") query: String,
        @RequestParam("limit", defaultValue = "10") limit: Int,
    ): List<SearchSuggestion> = engine.autocomplete(query, limit)

    @GetMapping(value = ["/sitemap.xml"], produces = [MediaType.APPLICATION_XML_VALUE])
    suspend fun sitemap(): String = engine.generateSitemap()

    @GetMapping(value = ["/robots.txt"], produces = [MediaType.TEXT_PLAIN_VALUE])
    fun robotsTxt(): String = engine.generateRobotsTxt()

    @GetMapping(value = ["/llms.txt"], produces = [MediaType.TEXT_PLAIN_VALUE])
    suspend fun llmsTxt(): String = engine.generateLlmsTxt()
}
