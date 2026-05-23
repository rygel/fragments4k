package io.github.rygel.fragments.adapter

import io.github.rygel.fragments.Fragment
import io.github.rygel.fragments.FragmentReadRepository
import io.github.rygel.fragments.blog.BlogEngine
import io.github.rygel.fragments.blog.Page
import io.github.rygel.fragments.static.StaticPageEngine
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class FragmentsEngineTest {
    private lateinit var engine: FragmentsEngine
    private lateinit var mockStaticEngine: StaticPageEngine
    private lateinit var mockBlogEngine: BlogEngine

    @BeforeEach
    fun setUp() {
        mockStaticEngine = mockk<StaticPageEngine>()
        mockBlogEngine = mockk<BlogEngine>()
        val mockStaticRepo = mockk<FragmentReadRepository>()
        val mockBlogRepo = mockk<FragmentReadRepository>()
        every { mockStaticEngine.getRepository() } returns mockStaticRepo
        every { mockBlogEngine.getRepository() } returns mockBlogRepo
        engine = FragmentsEngine(staticEngine = mockStaticEngine, blogEngine = mockBlogEngine)
    }

    @Test
    fun testIsHtmxRequestWithTrue() {
        assertTrue(engine.isHtmxRequest("true"))
    }

    @Test
    fun testIsHtmxRequestWithFalse() {
        assertFalse(engine.isHtmxRequest(null))
    }

    @Test
    fun testIsHtmxRequestWithMixedCase() {
        assertTrue(engine.isHtmxRequest("True"))
    }

    @Test
    fun testIsHtmxRequestWithFalseValue() {
        assertFalse(engine.isHtmxRequest("false"))
    }

    @Test
    fun testSearchFormReturnsConfig() {
        val config = engine.searchForm()
        assertNotNull(config)
        assertEquals("/search", config.actionUrl)
        assertEquals("q", config.paramName)
        assertEquals("get", config.method)
    }

    @Test
    fun testCspHeaderReturnsStrictDefault() {
        val csp = engine.cspHeader()
        assertNotNull(csp)
        assertTrue(csp.contains("default-src 'self'"))
        assertTrue(csp.contains("script-src 'self'"))
        assertTrue(csp.contains("object-src 'none'"))
        assertTrue(csp.contains("frame-ancestors 'none'"))
        assertFalse(csp.contains("cdnjs.cloudflare.com"), "Default CSP should not allow external CDNs")
    }

    @Test
    fun testCspHeaderCanBeOverridden() {
        val customEngine =
            FragmentsEngine(
                staticEngine = mockStaticEngine,
                blogEngine = mockBlogEngine,
                contentSecurityPolicy = "default-src 'self'; script-src 'self' cdnjs.cloudflare.com",
            )
        assertTrue(customEngine.cspHeader().contains("cdnjs.cloudflare.com"))
    }

    @Test
    fun testNavReturnsDefaultMenu() {
        val nav = engine.nav()
        assertNotNull(nav)
        assertTrue(nav.isNotEmpty())
        assertEquals("Home", nav[0].label)
        assertEquals("Blog", nav[1].label)
    }

    @Test
    fun testFooterReturnsDefaultConfig() {
        val footer = engine.footer()
        assertNotNull(footer)
        assertEquals("Fragments4k", footer.poweredByName)
        assertEquals("\u00a9", footer.copyrightText)
    }

    @Test
    fun testGenerateRobotsTxt() {
        val robotsTxt = engine.generateRobotsTxt()
        assertTrue(robotsTxt.contains("User-agent: *"))
        assertTrue(robotsTxt.contains("Allow: /"))
        assertTrue(robotsTxt.contains("Sitemap: http://localhost:8080/sitemap.xml"))
    }

    @Test
    fun testPaginationGeneratesCorrectInfo() {
        val result = engine.pagination(1, 5, "/blog")
        assertEquals(1, result.currentPage)
        assertEquals(5, result.totalPages)
        assertFalse(result.hasPrevious)
        assertTrue(result.hasNext)
        assertEquals("Page 1 of 5", result.text)
    }

    @Test
    fun testGenerateArchiveYearLinks() {
        val links = engine.generateArchiveYearLinks(2024)
        assertNotNull(links)
        assertTrue(links.isNotEmpty())
        assertTrue(links.any { it.label == "2024" && it.isActive })
    }

    @Test
    fun testGenerateArchiveMonthLinks() {
        val links = engine.generateArchiveMonthLinks(2025, 6)
        assertNotNull(links)
        assertEquals(12, links.size)
        assertTrue(links.any { it.label == "Jun" && it.isActive })
    }

    @Test
    fun testGenerateArchiveBreadcrumbs() {
        val breadcrumbs = engine.generateArchiveBreadcrumbs(2025)
        assertNotNull(breadcrumbs)
        assertTrue(breadcrumbs.isNotEmpty())
        assertEquals("Blog", breadcrumbs[0].label)
        assertEquals("/blog", breadcrumbs[0].url)
        assertEquals("2025", breadcrumbs[1].label)
        assertEquals("/blog/archive/2025", breadcrumbs[1].url)
    }

    @Test
    fun testSocialShareLinksReturnsNonEmpty() {
        val links = engine.socialShareLinks("Title", "http://example.com")
        assertNotNull(links)
        assertTrue(links.isNotEmpty())
    }

    @Test
    fun testSecurityHeadersIncludesAllRequiredHeaders() {
        val headers = engine.securityHeaders()
        assertEquals("nosniff", headers["X-Content-Type-Options"])
        assertEquals("DENY", headers["X-Frame-Options"])
        assertEquals("strict-origin-when-cross-origin", headers["Referrer-Policy"])
        assertTrue(headers.containsKey("Content-Security-Policy"))
    }

    @Test
    fun testSecurityHeadersIncludesPermissionsPolicy() {
        val headers = engine.securityHeaders()
        assertEquals("camera=(), microphone=(), geolocation=()", headers["Permissions-Policy"])
    }

    @Test
    fun testSecurityHeadersOmitsHstsForHttpSiteUrl() {
        val headers = engine.securityHeaders()
        assertFalse(headers.containsKey("Strict-Transport-Security"), "HSTS should be absent for HTTP siteUrl")
    }

    @Test
    fun testSecurityHeadersIncludesHstsForHttpsSiteUrl() {
        val httpsEngine =
            FragmentsEngine(
                staticEngine = mockStaticEngine,
                blogEngine = mockBlogEngine,
                siteUrl = "https://example.com",
            )
        val headers = httpsEngine.securityHeaders()
        assertTrue(headers.containsKey("Strict-Transport-Security"), "HSTS should be present for HTTPS siteUrl")
        val hsts = headers["Strict-Transport-Security"]!!
        assertTrue(hsts.contains("max-age="), "HSTS should contain max-age directive")
        assertTrue(hsts.contains("includeSubDomains"), "HSTS should contain includeSubDomains")
    }

    @Test
    fun testSearchReturnsEmptyWhenNoSearchEngine() =
        runTest {
            val results = engine.search("test")
            assertEquals(emptyList<Any>(), results)
        }

    @Test
    fun testAutocompleteReturnsEmptyWhenNoSearchEngine() =
        runTest {
            val results = engine.autocomplete("test")
            assertEquals(emptyList<Any>(), results)
        }

    @Test
    fun testGetAuthorReturnsNullWhenNoAuthorRepository() =
        runTest {
            val result = engine.getAuthor("john-doe")
            assertNull(result)
        }

    @Test
    fun testGetAuthorReturnsNullForInvalidSlug() =
        runTest {
            val result = engine.getAuthor("")
            assertNull(result)
        }

    @Test
    fun testCreateFragmentViewModelSetsFields() {
        val fragment = testFragment()
        val vm = engine.createFragmentViewModel(fragment, false)
        assertEquals("test-post", vm.fragment.slug)
        assertEquals("Test Post", vm.fragment.title)
        assertFalse(vm.isPartialRender)
    }

    @Test
    fun testCreateFragmentViewModelWithHtmx() {
        val fragment = testFragment()
        val vm = engine.createFragmentViewModel(fragment, true)
        assertTrue(vm.isPartialRender)
    }

    @Test
    fun testCreateContentViewModelSetsTemplateAndShareLinks() {
        val fragment = testFragment()
        val vm = engine.createContentViewModel(fragment, false)
        assertEquals("blog", vm.templateName)
        assertNotNull(vm.viewModel)
        assertTrue(vm.socialShareLinks.isNotEmpty())
        assertTrue(vm.navigationMenu.isNotEmpty())
    }

    @Test
    fun testCreateHomeViewModelSetsPartialRender() {
        val fragments = listOf(testFragment())
        val vm = engine.createHomeViewModel(fragments, true)
        assertTrue(vm.isPartialRender)
        assertEquals(1, vm.fragments.size)
    }

    @Test
    fun testCreateBlogOverviewViewModelMapsPageFields() {
        val page =
            Page(
                items = listOf(testFragment()),
                currentPage = 1,
                pageSize = 10,
                totalPages = 3,
                totalItems = 25,
                hasNext = true,
                hasPrevious = false,
            )
        val vm = engine.createBlogOverviewViewModel(page, false)
        assertEquals(1, vm.currentPage)
        assertEquals(3, vm.totalPages)
        assertTrue(vm.hasNext)
        assertFalse(vm.hasPrevious)
        assertFalse(vm.isPartialRender)
        assertEquals(1, vm.fragments.size)
    }

    @Test
    fun testCreateSearchViewModelSetsQuery() {
        val vm = engine.createSearchViewModel("kotlin", emptyList(), false)
        assertEquals("kotlin", vm.query)
        assertEquals("My Blog", vm.siteTitle)
        assertNotNull(vm.searchForm)
    }

    @Test
    fun testGenerateRobotsTxtUsesCustomSiteUrl() {
        val customEngine =
            FragmentsEngine(
                staticEngine = mockStaticEngine,
                blogEngine = mockBlogEngine,
                siteUrl = "https://mysite.com",
            )
        val robots = customEngine.generateRobotsTxt()
        assertTrue(robots.contains("Sitemap: https://mysite.com/sitemap.xml"))
    }
}

private fun testFragment(
    slug: String = "test-post",
    title: String = "Test Post",
    template: String = "blog",
) = Fragment(
    slug = slug,
    title = title,
    htmlContent = "<p>content</p>",
    preview = "content",
    date = LocalDateTime.of(2024, 6, 15, 10, 0),
    publishDate = LocalDateTime.of(2024, 6, 15, 10, 0),
    template = template,
    visible = true,
    tags = listOf("kotlin"),
    categories = listOf("tech"),
    frontMatter = emptyMap(),
)
