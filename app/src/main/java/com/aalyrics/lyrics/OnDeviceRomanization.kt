package com.aalyrics.lyrics

import android.icu.text.Transliterator

/** Android's bundled ICU rules: no network requests or extra permissions. */
object OnDeviceRomanization {
    private val latin by lazy { Transliterator.getInstance("Any-Latin; Latin-ASCII") }
    val lyrics = LyricRomanizer { latin.transliterate(it) }
}
