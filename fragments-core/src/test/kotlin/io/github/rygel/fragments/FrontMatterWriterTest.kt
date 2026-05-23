package io.github.rygel.fragments

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class FrontMatterWriterTest {
    private val parser = MarkdownParser()
    private val writer = FrontMatterWriter(parser)

    @Test
    fun serializeSimpleMap() {
        val frontMatter =
            mapOf<String, Any>(
                "title" to "Hello World",
                "published" to true,
                "count" to 42,
            )
        val yaml = writer.serialize(frontMatter)

        assertTrue(yaml.contains("title: \"Hello World\""))
        assertTrue(yaml.contains("published: true"))
        assertTrue(yaml.contains("count: 42"))
    }

    @Test
    fun serializeNullValues() {
        val frontMatter =
            mapOf<String, Any?>(
                "title" to "Test",
                "subtitle" to null,
            )

        @Suppress("UNCHECKED_CAST")
        val yaml = writer.serialize(frontMatter as Map<String, Any>)

        assertTrue(yaml.contains("title: \"Test\""))
        assertTrue(yaml.contains("subtitle: null"))
    }

    @Test
    fun serializeNestedMaps() {
        val frontMatter =
            mapOf<String, Any>(
                "title" to "Nested",
                "author" to mapOf("name" to "Alice", "email" to "alice@example.com"),
            )
        val yaml = writer.serialize(frontMatter)

        assertTrue(yaml.contains("author:"))
        assertTrue(yaml.contains("  name: \"Alice\""))
        assertTrue(yaml.contains("  email: \"alice@example.com\""))
    }

    @Test
    fun serializeLists() {
        val frontMatter =
            mapOf<String, Any>(
                "title" to "List Test",
                "tags" to listOf("kotlin", "jvm", "yaml"),
            )
        val yaml = writer.serialize(frontMatter)

        assertTrue(yaml.contains("tags:"))
        assertTrue(yaml.contains("  - \"kotlin\""))
        assertTrue(yaml.contains("  - \"jvm\""))
        assertTrue(yaml.contains("  - \"yaml\""))
    }

    @Test
    fun serializeListOfMaps() {
        val frontMatter =
            mapOf<String, Any>(
                "title" to "FAQ",
                "faq" to
                    listOf(
                        mapOf("q" to "What?", "a" to "This."),
                        mapOf("q" to "Why?", "a" to "Because."),
                    ),
            )
        val yaml = writer.serialize(frontMatter)

        assertTrue(yaml.contains("faq:"))
        assertTrue(yaml.contains("- q: \"What?\""))
        assertTrue(yaml.contains("  a: \"This.\""))
        assertTrue(yaml.contains("- q: \"Why?\""))
        assertTrue(yaml.contains("  a: \"Because.\""))
    }

    @Test
    fun serializeEscapesSpecialCharacters() {
        val frontMatter =
            mapOf<String, Any>(
                "quote" to "He said \"hello\"",
                "path" to "C:\\Users\\test",
                "multiline" to "line1\nline2",
            )
        val yaml = writer.serialize(frontMatter)

        assertTrue(yaml.contains("quote: \"He said \\\"hello\\\"\""))
        assertTrue(yaml.contains("path: \"C:\\\\Users\\\\test\""))
        assertTrue(yaml.contains("multiline: \"line1\\nline2\""))
    }

    @Test
    fun updateFileUpdatesExistingFields(
        @TempDir tempDir: File,
    ) {
        val file = File(tempDir, "test.md")
        file.writeText(
            """
            ---
            title: "Old Title"
            status: DRAFT
            ---
            Some content here.
            """.trimIndent(),
        )

        writer.updateFile(file, mapOf("title" to "New Title", "status" to "PUBLISHED"))

        val updated = file.readText()
        assertTrue(updated.contains("title: \"New Title\""))
        assertTrue(updated.contains("status: \"PUBLISHED\""))
        assertTrue(updated.contains("Some content here."))
        assertFalse(updated.contains("Old Title"))
    }

    @Test
    fun updateFileAddsNewFields(
        @TempDir tempDir: File,
    ) {
        val file = File(tempDir, "test.md")
        file.writeText(
            """
            ---
            title: "Test"
            ---
            Content.
            """.trimIndent(),
        )

        writer.updateFile(file, mapOf("author" to "Alice", "priority" to 1))

        val updated = file.readText()
        assertTrue(updated.contains("title: \"Test\""))
        assertTrue(updated.contains("author: \"Alice\""))
        assertTrue(updated.contains("priority: 1"))
        assertTrue(updated.contains("Content."))
    }

    @Test
    fun updateFileRemovesFieldsWhenNull(
        @TempDir tempDir: File,
    ) {
        val file = File(tempDir, "test.md")
        file.writeText(
            """
            ---
            title: "Test"
            subtitle: "Remove me"
            status: DRAFT
            ---
            Body text.
            """.trimIndent(),
        )

        writer.updateFile(
            file,
            mapOf<String, Any?>("subtitle" to null),
        )

        val updated = file.readText()
        assertTrue(updated.contains("title: \"Test\""))
        assertTrue(updated.contains("status: \"DRAFT\""))
        assertFalse(updated.contains("subtitle"))
        assertTrue(updated.contains("Body text."))
    }

    @Test
    fun updateFilePreservesMarkdownContent(
        @TempDir tempDir: File,
    ) {
        val markdown =
            """
            # Heading

            - item 1
            - item 2

            Some **bold** and *italic* text.
            """.trimIndent()
        val file = File(tempDir, "test.md")
        file.writeText(
            """
            ---
            title: "Test"
            ---
            $markdown
            """.trimIndent(),
        )

        writer.updateFile(file, mapOf("title" to "Updated"))

        val updated = file.readText()
        assertTrue(updated.contains(markdown))
        assertFalse(updated.contains("Old Title"))
    }

    @Test
    fun updateFileRoundTripParsesToSameData(
        @TempDir tempDir: File,
    ) {
        val file = File(tempDir, "roundtrip.md")
        val originalFrontMatter =
            mapOf<String, Any>(
                "title" to "Round Trip",
                "tags" to listOf("a", "b"),
                "count" to 10,
                "active" to true,
            )
        val originalYaml =
            buildString {
                append("---\n")
                writer.serialize(originalFrontMatter).lines().forEach { append("$it\n") }
                append("---\n")
                append("Content here.\n")
            }
        file.writeText(originalYaml)

        writer.updateFile(file, mapOf("extra" to "value"))

        val reparsed = parser.parse(file.readText())
        assertEquals("Round Trip", reparsed.frontMatter["title"])
        assertEquals(10, reparsed.frontMatter["count"])
        assertEquals(true, reparsed.frontMatter["active"])
        assertEquals("value", reparsed.frontMatter["extra"])
        assertTrue(reparsed.content.contains("Content here."))
    }
}
