package io.github.jizusun.copypagetitleurl

data class SharedPage(val urls: List<String>, val title: String?) {
    companion object {
        fun parse(text: String, subject: String?): SharedPage {
            val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val urls = Regex("https?://[^\\s<>\"“”]+").findAll(text)
                .map { if (it.value in lines) it.value else trimUrlPunctuation(it.value) }.toList()
            if (urls.size != 1) return SharedPage(urls, null)
            val textTitle = if (lines.size == 2 && urls.single() in lines) {
                lines.first { it != urls.single() }
            } else {
                null
            }
            val title = subject?.trim()?.takeIf { it.isNotBlank() && it != urls.single() } ?: textTitle
            return SharedPage(urls, title)
        }

        private fun trimUrlPunctuation(value: String): String {
            var url = value
            while (url.isNotEmpty()) {
                val last = url.last()
                val opening = when (last) {
                    ')' -> '('
                    ']' -> '['
                    '}' -> '{'
                    else -> null
                }
                if (last in ".,!?;:'" ||
                    (opening != null && url.count { it == last } > url.count { it == opening })
                ) {
                    url = url.dropLast(1)
                } else {
                    break
                }
            }
            return url
        }
    }
}
