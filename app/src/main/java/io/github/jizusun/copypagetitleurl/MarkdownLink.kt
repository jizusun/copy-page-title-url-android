package io.github.jizusun.copypagetitleurl

object MarkdownLink {
    fun format(title: String, url: String): String {
        val label = title.trim().replace(Regex("\\s+"), " ")
            .replace(Regex("[\\\\`*_\\[\\]<>~|&]")) { "\\${it.value}" }
        val destination = url.trim().replace("\\", "\\\\")
            .replace("(", "\\(").replace(")", "\\)").replace("&", "\\&")
        return "[$label]($destination)"
    }
}
