package com.mateof.kanal.core

data class CleanTitle(val title: String, val year: Int?)

object TitleCleaner {
    private val LEADING_TAG = Regex("""^\s*(?:[\[(|]?\s*[A-Z]{2,4}(?:[-/][A-Z]{2,4})?\s*[\])|:]|[A-Z]{2,3}\s+-\s+)\s*""")
    private val BRACKETS = Regex("""\[[^\]]*]""")
    private val PARENS_YEAR = Regex("""\((19|20)\d{2}\)""")
    private val TRAILING_YEAR = Regex("""(?:^|[\s\-–—|(])((?:19|20)\d{2})\s*\)?\s*$""")
    private val NOISE = Regex(
        """\b(?:4K|UHD|FHD|HD|SD|HDR|HEVC|H\.?26[45]|x26[45]|1080p|720p|2160p|MULTI(?:[-\s]?SUB)?|MULTISUB|VOSE|VOS|DUAL|LAT(?:INO)?|CAST(?:ELLANO)?|SUB(?:S|TITULADA)?|ESP|3D)\b""",
        RegexOption.IGNORE_CASE
    )
    private val SEPARATORS = Regex("""[\s\-–—|:·.,_]+$""")
    private val LEADING_SEPARATORS = Regex("""^[\s\-–—|:·.,_]+""")
    private val SPACES = Regex("""\s{2,}""")

    fun clean(raw: String): CleanTitle {
        var text = raw.trim()
        var year: Int? = PARENS_YEAR.find(text)?.value?.trim('(', ')')?.toIntOrNull()
        text = LEADING_TAG.replace(text, "")
        text = BRACKETS.replace(text, " ")
        text = PARENS_YEAR.replace(text, " ")
        text = NOISE.replace(text, " ")
        text = SPACES.replace(text, " ").trim()
        TRAILING_YEAR.find(text)?.let { match ->
            val candidate = match.groupValues[1].toInt()
            val rest = text.substring(0, match.range.first).trim()
            if (rest.isNotBlank()) {
                year = year ?: candidate
                text = rest
            }
        }
        text = text.replace(SEPARATORS, "").replace(LEADING_SEPARATORS, "")
        text = text.replace("()", "").replace(SPACES, " ").trim()
        return CleanTitle(text.ifBlank { raw.trim() }, year)
    }

    fun comparable(text: String): String =
        java.text.Normalizer.normalize(clean(text).title.lowercase(), java.text.Normalizer.Form.NFD)
            .replace(Regex("""\p{M}+"""), "")
            .replace(Regex("""[^a-z0-9]+"""), " ")
            .trim()
}
