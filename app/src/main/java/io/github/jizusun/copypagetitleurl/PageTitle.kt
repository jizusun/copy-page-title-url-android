package io.github.jizusun.copypagetitleurl

import org.jsoup.Jsoup

object PageTitle {
    fun fetch(url: String): String? {
        val page = Jsoup.connect(url).timeout(5000).maxBodySize(1_048_576).get()
        return page.selectFirst("meta[property=og:title]")?.attr("content")
            ?.takeIf { it.isNotBlank() } ?: page.title().ifBlank { null }
    }
}
