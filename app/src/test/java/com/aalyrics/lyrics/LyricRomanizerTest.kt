package com.aalyrics.lyrics

import com.ibm.icu.text.Transliterator
import org.junit.Assert.*
import org.junit.Test

class LyricRomanizerTest {
    private fun romanizer(): LyricRomanizer {
        val icu = Transliterator.getInstance("Any-Latin; Latin-ASCII")
        return LyricRomanizer { icu.transliterate(it) }
    }

    @Test fun preservesMalayalamEvenBesideOtherScripts() {
        val r = romanizer()
        assertEquals("നമസ്കാരം", r.text("നമസ്കാരം"))
        assertEquals("നമസ്കാരംvanakkam — Hello\nമലയാളം", r.text("നമസ്കാരംவணக்கம் — Hello\nമലയാളം"))
        assertEquals("മലയാളം vanakkam", r.text("മലയാളം வணக்கம்"))
    }

    @Test fun romanizesTamilWithoutTranslatingItsMeaning() {
        assertEquals("vanakkam", romanizer().text("வணக்கம்"))
    }

    @Test fun handlesRepresentativeScriptsWithoutDiscardingText() {
        val r = romanizer()
        listOf("नमस्ते", "నమస్కారం", "ನಮಸ್ಕಾರ", "নমস্কার", "こんにちは", "안녕하세요", "你好", "Привет", "Γεια", "مرحبا", "שלום")
            .forEach { original ->
                val result = r.text(original)
                assertTrue("Empty output for $original", result.isNotBlank())
                assertNotEquals(original, original, result)
                assertFalse("Unconverted letters for $original: $result", result.codePoints().anyMatch { cp ->
                    Character.isLetter(cp) && Character.UnicodeScript.of(cp) != Character.UnicodeScript.LATIN
                })
            }
    }

    @Test fun preservesEnglishAccentsPunctuationNumbersAndLineBreaks() {
        assertEquals("Beyoncé — vanakkam!\n♪ 123 (hello)", romanizer().text("Beyoncé — வணக்கம்!\n♪ 123 (hello)"))
    }

    @Test fun keepsTimestampsEmptyInstrumentalRowsAndDuration() {
        val source = Lyrics.Synced(listOf(LyricLine(1000, "வணக்கம்"), LyricLine(2400, ""), LyricLine(3000, "hello")), 45000)
        val r = romanizer()
        val result = r.lyrics(source, true) as Lyrics.Synced
        assertEquals(source.lines.map { it.timeMs }, result.lines.map { it.timeMs })
        assertEquals(45000L, result.sourceDurationMs)
        assertEquals("", result.lines[1].text)
        assertEquals("வணக்கம்", source.lines[0].text)
        assertSame(source, r.lyrics(source, false))
        assertSame(result, r.lyrics(source, true))
    }

    @Test fun leavesUnsupportedTextIntactAndRecoversFromConverterFailures() {
        val original = "வணக்கம்"
        assertEquals(original, LyricRomanizer { throw IllegalArgumentException("Unsupported") }.text(original))
        assertEquals(original, LyricRomanizer { "" }.text(original))
        assertEquals(original, LyricRomanizer { it }.text(original))
    }

    @Test fun convertsPlainLyricsAndPreservesSentinelStates() {
        val r = romanizer()
        assertEquals(Lyrics.Plain("vanakkam\nHello"), r.lyrics(Lyrics.Plain("வணக்கம்\nHello"), true))
        assertSame(Lyrics.NotFound, r.lyrics(Lyrics.NotFound, true))
        assertSame(Lyrics.Instrumental, r.lyrics(Lyrics.Instrumental, true))
    }
}
