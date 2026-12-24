package com.hideout.app.esde

object TitleCleaner {
    private val tagRegex = Regex("""[\(\[][^\)\]]*[\)\]]""")
    private val extraSpace = Regex("""\s+""")

    fun clean(filename: String): String {
        val withoutExt = filename.substringBeforeLast('.', filename)
            .removeSuffix(".m3u")
        return withoutExt
            .replace(tagRegex, " ")
            .replace('_', ' ')
            .replace(extraSpace, " ")
            .trim()
            .ifBlank { withoutExt }
    }

    fun basename(filename: String): String {
        val name = filename.substringAfterLast('/').substringAfterLast('\\')
        return if (name.endsWith(".m3u", ignoreCase = true) && name.count { it == '.' } > 1) {
            name.removeSuffix(".m3u").substringBeforeLast('.', name.removeSuffix(".m3u"))
        } else {
            name.substringBeforeLast('.', name)
        }
    }
}
