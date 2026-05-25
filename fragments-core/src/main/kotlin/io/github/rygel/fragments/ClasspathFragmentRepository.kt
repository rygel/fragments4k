package io.github.rygel.fragments

import org.slf4j.LoggerFactory

class ClasspathFragmentRepository(
    private val basePath: String,
    val baseUrl: String = "",
    val urlBuilder: ((Fragment) -> String)? = null,
    private val classLoader: ClassLoader =
        Thread.currentThread().contextClassLoader
            ?: ClasspathFragmentRepository::class.java.classLoader,
    private val parser: MarkdownParser = MarkdownParser(),
    private val fragmentParser: FragmentParser = FragmentParser(baseUrl, urlBuilder),
) : AbstractFragmentRepository() {
    private val logger = LoggerFactory.getLogger(ClasspathFragmentRepository::class.java)
    private val normalizedBase = basePath.trimEnd('/')

    companion object {
        const val INDEX_FILE_NAME = "index.list"
    }

    override fun loadRawFragments(): List<Fragment> {
        val indexPath = "$normalizedBase/$INDEX_FILE_NAME"
        val indexStream = classLoader.getResourceAsStream(indexPath)
        if (indexStream == null) {
            logger.warn("Content index not found on classpath: $indexPath — no fragments loaded")
            return emptyList()
        }

        val filenames =
            indexStream
                .bufferedReader()
                .use { it.readLines() }
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.startsWith("#") }

        return filenames
            .mapNotNull { filename ->
                val resourcePath = "$normalizedBase/$filename"
                val stream = classLoader.getResourceAsStream(resourcePath)
                if (stream == null) {
                    logger.warn("Fragment resource not found on classpath: $resourcePath")
                    return@mapNotNull null
                }
                try {
                    stream.bufferedReader().use { it.readText() }.let { content ->
                        val nameWithoutExtension = filename.substringAfterLast('/').removeSuffix(".md")
                        parseFragment(content, nameWithoutExtension)
                    }
                } catch (e: IllegalArgumentException) {
                    logger.error("Error parsing classpath fragment: $resourcePath", e)
                    null
                } catch (e: IllegalStateException) {
                    logger.error("Error parsing classpath fragment: $resourcePath", e)
                    null
                } catch (e: java.io.IOException) {
                    logger.error("Error parsing classpath fragment: $resourcePath", e)
                    null
                }
            }.sortedBy { it.order }
    }

    private fun parseFragment(
        content: String,
        nameWithoutExtension: String,
    ): Fragment {
        val parsed = parser.parse(content)
        return fragmentParser.parse(parsed.frontMatter, parsed.content, parsed.htmlContent, nameWithoutExtension)
    }
}
