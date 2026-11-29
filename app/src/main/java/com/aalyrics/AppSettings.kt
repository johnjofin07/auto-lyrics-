package com.aalyrics

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** User options set on the phone and read live by the car screen. */
object AppSettings {
    private const val PREFS = "app_settings"
    private const val KEY_KARAOKE = "karaoke_highlight"

    private val _karaoke = MutableStateFlow(false)
    /** Estimated word-by-word sweep on the current line. Off by default. */
    val karaoke: StateFlow<Boolean> = _karaoke.asStateFlow()

    private val _onlineLyrics = MutableStateFlow(false)
    val onlineLyrics: StateFlow<Boolean> = _onlineLyrics.asStateFlow()

    fun setOnlineLyrics(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean("online_lyrics", enabled) }
        _onlineLyrics.value = enabled
    }

    private val _englishLetters = MutableStateFlow(true)
    val englishLetters: StateFlow<Boolean> = _englishLetters.asStateFlow()

    fun setEnglishLetters(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean("english_letters", enabled) }
        _englishLetters.value = enabled
    }

    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        _englishLetters.value = prefs(context).getBoolean("english_letters", true)
        _onlineLyrics.value = prefs(context).getBoolean("online_lyrics", false)
        _karaoke.value = prefs(context).getBoolean(KEY_KARAOKE, false)
    }

    fun setKaraoke(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_KARAOKE, enabled) }
        _karaoke.value = enabled
    }

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
