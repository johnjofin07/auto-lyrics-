package com.aalyrics.lyrics

/** Display-only romanization. Never changes stored lyrics, line boundaries or timestamps. */
class LyricRomanizer(private val convert: (String) -> String) {
    private val words = Regex("[\\p{L}\\p{M}&&[^\\p{IsMalayalam}]]+")
    private val cache = object : LinkedHashMap<String, String>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 512
    }
    private var lastOriginal: Lyrics? = null
    private var lastConverted: Lyrics? = null

    @Synchronized
    fun text(original: String): String = cache.getOrPut(original) {
        words.replace(original) { match ->
            val word = match.value
            val hasOtherScript = word.codePoints().anyMatch { cp ->
                Character.isLetter(cp) && Character.UnicodeScript.of(cp) != Character.UnicodeScript.LATIN
            }
            if (!hasOtherScript) word else runCatching { convert(word) }.getOrDefault(word).ifBlank { word }
        }
    }

    @Synchronized
    fun lyrics(original: Lyrics, enabled: Boolean): Lyrics {
        if (!enabled) return original
        if (lastOriginal === original) return lastConverted ?: original
        val converted = when (original) {
            is Lyrics.Synced -> original.copy(lines = original.lines.map { it.copy(text = text(it.text)) })
            is Lyrics.Plain -> original.copy(text = text(original.text))
            else -> original
        }
        lastOriginal = original
        lastConverted = converted
        return converted
    }
}
