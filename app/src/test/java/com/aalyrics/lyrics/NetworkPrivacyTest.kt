package com.aalyrics.lyrics

import com.aalyrics.AppSettings
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class NetworkPrivacyTest {
    @Test fun onlineLookupsAreOffByDefault() {
        assertFalse(AppSettings.onlineLyrics.value)
    }

    @Test fun lyricProvidersRejectRequestsWithoutConsent() {
        val calls: List<() -> Any?> = listOf(
            { YouTubeMusicLyrics().find("private title", "artist", 1000L) },
            { LrcLibClient("http://127.0.0.1:1").search("private title", "artist") },
            { LyricsTranslateLyrics().fromUrl("https://lyricstranslate.com/en/test-lyrics.html") }
        )
        calls.forEach { call ->
            try {
                call()
                fail("Lookup should be blocked before opening a connection")
            } catch (e: IOException) {
                assertEquals("Online lyrics are disabled", e.message)
            }
        }
    }

    @Test fun pastedLinksRejectOtherSchemesHostsAndCredentials() {
        val client = LyricsTranslateLyrics()
        listOf("file:///sdcard/private.jpg", "http://lyricstranslate.com/en/test.html",
            "https://lyricstranslate.com.evil.test/test", "https://user:secret@lyricstranslate.com/test",
            "https://lyricstranslate.com:8443/test")
            .forEach { assertNull(it, client.fromUrl(it)) }
    }
}
