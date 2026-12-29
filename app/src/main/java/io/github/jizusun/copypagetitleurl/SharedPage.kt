package io.github.jizusun.copypagetitleurl

data class SharedPage(val urls: List<String>, val title: String?) {
    companion object {
        fun parse(text: String, subject: String?): SharedPage {
            val urls = Regex("https?://[^\\s]+").findAll(text).map { it.value }.toList()
            if (urls.size != 1) return SharedPage(urls, null)
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val textTitle = if (lines.size == 2 && urls.single() in lines) {
                lines.first { it != urls.single() }
            } else {
                null
            }
            val title = subject?.trim()?.takeIf { it.isNotBlank() && it != urls.single() } ?: textTitle
            return SharedPage(urls, title)
        }
    }
}
