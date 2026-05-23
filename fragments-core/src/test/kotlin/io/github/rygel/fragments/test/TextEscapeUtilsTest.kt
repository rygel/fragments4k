package io.github.rygel.fragments.test

import io.github.rygel.fragments.TextEscapeUtils
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class TextEscapeUtilsTest {
    @Test
    fun testEscapeHtmlAmpersand() {
        assertEquals("&amp;", TextEscapeUtils.escapeHtml("&"))
    }

    @Test
    fun testEscapeHtmlLessThan() {
        assertEquals("&lt;", TextEscapeUtils.escapeHtml("<"))
    }

    @Test
    fun testEscapeHtmlGreaterThan() {
        assertEquals("&gt;", TextEscapeUtils.escapeHtml(">"))
    }

    @Test
    fun testEscapeHtmlDoubleQuote() {
        assertEquals("&quot;", TextEscapeUtils.escapeHtml("\""))
    }

    @Test
    fun testEscapeHtmlSingleQuote() {
        assertEquals("&#x27;", TextEscapeUtils.escapeHtml("'"))
    }

    @Test
    fun testEscapeHtmlForwardSlash() {
        assertEquals("&#x2F;", TextEscapeUtils.escapeHtml("/"))
    }

    @Test
    fun testEscapeHtmlPlainString() {
        assertEquals("hello world", TextEscapeUtils.escapeHtml("hello world"))
    }

    @Test
    fun testEscapeHtmlMixed() {
        assertEquals(
            "&lt;b&gt;bold &amp;amp;&quot;text&quot;&#x27;s&lt;&#x2F;b&gt;",
            TextEscapeUtils.escapeHtml("<b>bold &amp;\"text\"'s</b>"),
        )
    }

    @Test
    fun testEscapeHtmlEmpty() {
        assertEquals("", TextEscapeUtils.escapeHtml(""))
    }

    @Test
    fun testTitleCaseSimpleSlug() {
        assertEquals("Hello World", TextEscapeUtils.titleCase("hello-world"))
    }

    @Test
    fun testTitleCaseSingleWord() {
        assertEquals("Hello", TextEscapeUtils.titleCase("hello"))
    }

    @Test
    fun testTitleCaseMultipleDashes() {
        assertEquals("A B C D", TextEscapeUtils.titleCase("a-b-c-d"))
    }

    @Test
    fun testTitleCaseAlreadyCapitalized() {
        assertEquals("Hello World", TextEscapeUtils.titleCase("Hello-World"))
    }

    @Test
    fun testTitleCaseNoDashes() {
        assertEquals("Hello", TextEscapeUtils.titleCase("hello"))
    }

    @Test
    fun testTitleCaseEmpty() {
        assertEquals("", TextEscapeUtils.titleCase(""))
    }
}
