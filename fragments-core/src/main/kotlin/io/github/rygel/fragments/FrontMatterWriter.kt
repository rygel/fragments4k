package io.github.rygel.fragments

import java.io.File
import java.time.LocalDateTime

class FrontMatterWriter(
    private val parser: MarkdownParser,
) {
    fun serialize(frontMatter: Map<String, Any>): String =
        buildString {
            dumpFrontMatter(frontMatter, this)
        }

    fun updateFile(
        file: File,
        mutations: Map<String, Any?>,
    ): File {
        val content = file.readText()
        val parsed = parser.parse(content)
        val updatedFrontMatter = parsed.frontMatter.toMutableMap()
        mutations.forEach { (k, v) ->
            if (v == null) updatedFrontMatter.remove(k) else updatedFrontMatter[k] = v
        }
        val newContent =
            buildString {
                append("---\n")
                dumpFrontMatter(updatedFrontMatter, this)
                append("---\n")
                append(parsed.content)
            }
        file.writeText(newContent)
        return file
    }

    private fun dumpFrontMatter(
        frontMatter: Map<String, Any>,
        output: StringBuilder,
    ) {
        frontMatter.forEach { (key, value) ->
            dumpValue(key, value, output, indent = "")
        }
    }

    private fun dumpValue(
        key: String,
        value: Any?,
        output: StringBuilder,
        indent: String,
    ) {
        when (value) {
            null -> {
                output.append("$indent$key: null\n")
            }

            is String -> {
                output.append("$indent$key: \"${value.yamlEscape()}\"\n")
            }

            is Boolean -> {
                output.append("$indent$key: $value\n")
            }

            is Number -> {
                output.append("$indent$key: $value\n")
            }

            is LocalDateTime -> {
                output.append("$indent$key: \"$value\"\n")
            }

            is Map<*, *> -> {
                output.append("$indent$key:\n")
                value.forEach { (k, v) -> dumpValue(k.toString(), v, output, "$indent  ") }
            }

            is List<*> -> {
                output.append("$indent$key:\n")
                value.forEach { item -> dumpListItem(item, output, "$indent  ") }
            }

            else -> {
                output.append("$indent$key: \"${value.toString().yamlEscape()}\"\n")
            }
        }
    }

    private fun dumpListItem(
        item: Any?,
        output: StringBuilder,
        indent: String,
    ) {
        when (item) {
            is Map<*, *> -> {
                val entries = item.entries.toList()
                if (entries.isEmpty()) {
                    output.append("$indent- {}\n")
                    return
                }
                val innerIndent = "$indent  "
                entries.forEachIndexed { index, (k, v) ->
                    if (index == 0) {
                        output.append("$indent- ")
                        dumpValue(k.toString(), v, output, "")
                    } else {
                        dumpValue(k.toString(), v, output, innerIndent)
                    }
                }
            }

            else -> {
                output.append("$indent- \"${item?.toString().orEmpty().yamlEscape()}\"\n")
            }
        }
    }

    private fun String.yamlEscape(): String =
        this
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
}
