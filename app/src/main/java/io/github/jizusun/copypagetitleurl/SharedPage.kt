package io.github.jizusun.copypagetitleurl

data class SharedPage(val urls: List<String>, val title: String?) {
    companion object {
        fun parse(text: String, subject: String?): SharedPage {
            val urls = Regex("https?://[^\\s]+").findAll(text).map { it.value }.toList()
            if (urls.size != 1) return SharedPage(urls, null)
            val title = subject?.trim()?.takeIf { it.isNotBlank() && it != urls.single() }
                ?: text.replace(urls.single(), "").trim()
            return SharedPage(urls, title.ifBlank { null })
        }
    }
}
