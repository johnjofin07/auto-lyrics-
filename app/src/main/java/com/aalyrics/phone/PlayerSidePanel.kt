package com.aalyrics.phone

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.media.MediaMetadata
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.core.graphics.ColorUtils
import com.aalyrics.*
import com.aalyrics.car.CoverTones
import com.aalyrics.source.NowPlayingTracker
import kotlin.math.abs
import kotlin.math.min

/** One continuous artwork/settings column. The player backdrop remains visible beneath it. */
class PlayerSidePanel(private val activity: ComponentActivity) : ScrollView(activity) {
    var onFullscreen: (() -> Unit)? = null
    private val buttons = mutableListOf<TextView>()
    private val icons = mutableListOf<ImageButton>()
    private val switches = mutableListOf<Pair<Switch, () -> Boolean>>()
    private val sizes = mutableListOf<Pair<TextView, Float>>()
    private val prefs = context.getSharedPreferences("lyrics_view", 0)
    private val body = column()
    private val hero = column()
    private val settings = column()
    private val artwork = ImageView(context)
    private val song = label("Waiting for music", 19f, true)
    private val artist = label("Play a song in YouTube Music", 13f)
    private val timing = label("No adjustment", 12f)
    private val access = action("Connect YouTube Music") {
        activity.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }
    private val statusNotification = action("Allow status notifications") {
        if (Build.VERSION.SDK_INT >= 33) activity.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
    }
    private var syncing = false
    private var artKey = ""
    private var accent = PlayerAppearance.accent
    private var viewportHeight = 0
    private var viewportWidth = 0
    private var pendingSettings = false

    init {
        id = View.generateViewId()
        isFillViewport = false
        isSmoothScrollingEnabled = true
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        clipToPadding = false
        addView(body, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        hero.gravity = Gravity.CENTER
        hero.setPadding(dp(18), dp(12), dp(18), dp(12))
        artwork.scaleType = ImageView.ScaleType.CENTER_CROP
        artwork.contentDescription = "Open YouTube Music"
        artwork.tooltipText = "Open YouTube Music"
        artwork.isFocusable = true
        artwork.foreground = RippleDrawable(ColorStateList.valueOf(0x40FFFFFF), null, rounded(Color.WHITE, 14f))
        artwork.setOnClickListener {
            val launch = context.packageManager.getLaunchIntentForPackage("com.google.android.apps.youtube.music")
            if (launch == null) {
                Toast.makeText(context, "YouTube Music is not installed", Toast.LENGTH_SHORT).show()
            } else {
                try {
                    activity.startActivity(launch)
                } catch (_: android.content.ActivityNotFoundException) {
                    Toast.makeText(context, "YouTube Music is unavailable", Toast.LENGTH_SHORT).show()
                }
            }
        }
        artwork.background = rounded(0x16FFFFFF, 14f)
        artwork.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(14).toFloat())
            }
        }
        artwork.clipToOutline = true
        artwork.setImageResource(R.drawable.ic_stat_lyrics)
        hero.addView(artwork, LinearLayout.LayoutParams(dp(190), dp(190)))
        song.maxLines = 2
        song.ellipsize = TextUtils.TruncateAt.END
        hero.addView(song, matchWrap().apply { topMargin = dp(14) })
        artist.maxLines = 1
        artist.ellipsize = TextUtils.TruncateAt.END
        hero.addView(artist, matchWrap().apply { topMargin = dp(2) })
        val actions = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL or Gravity.END }
        actions.addView(icon(R.drawable.ic_fullscreen_outline, "Fullscreen lyrics") { onFullscreen?.invoke() }, iconParams())
        actions.addView(icon(R.drawable.ic_settings_outline, "Settings") { showSettings() }, iconParams().apply { leftMargin = dp(8) })
        hero.addView(actions, matchWrap().apply { topMargin = dp(8) })
        body.addView(hero, matchWrap())

        settings.setPadding(dp(18), dp(4), dp(18), dp(28))
        divider(settings)
        val heading = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        heading.addView(label("Settings", 20f, true), LinearLayout.LayoutParams(0, dp(56), 1f).apply { gravity = Gravity.CENTER_VERTICAL })
        heading.addView(icon(R.drawable.ic_chevron_up, "Back to artwork") { showArtwork() }, iconParams())
        settings.addView(heading, matchWrap())
        section("LYRICS") {
            addView(label("Text size", 14f, true), matchWrap().apply { topMargin = dp(4); bottomMargin = dp(8) })
            val row = LinearLayout(context).apply { background = rounded(0x14FFFFFF, 12f); setPadding(dp(3), dp(3), dp(3), dp(3)) }
            listOf("Aa" to .85f, "Aa" to 1f, "Aa" to 1.2f).forEachIndexed { index, (name, scale) ->
                val chip = action(name) { prefs.edit().putFloat("text_scale", scale).apply(); refreshSizes() }
                chip.textSize = listOf(12f, 16f, 20f)[index]
                chip.gravity = Gravity.CENTER
                chip.contentDescription = listOf("Small lyrics", "Medium lyrics", "Large lyrics")[index]
                sizes.add(chip to scale)
                row.addView(chip, LinearLayout.LayoutParams(0, dp(48), 1f))
            }
            addView(row, matchWrap().apply { bottomMargin = dp(10) })
            toggle(this, "English letters", "Malayalam stays original. Others use English letters.",
                { AppSettings.englishLetters.value }) { AppSettings.setEnglishLetters(context, it) }
            toggle(this, "Word highlight", "Estimated karaoke timing.",
                { AppSettings.karaoke.value }) { AppSettings.setKaraoke(context, it) }
            toggle(this, "Background motion", null,
                { prefs.getBoolean("moving_background", true) }) { prefs.edit().putBoolean("moving_background", it).apply() }
        }
        section("TIMING") {
            addView(timing, matchWrap().apply { bottomMargin = dp(8) })
            val row = LinearLayout(context).apply { background = rounded(0x14FFFFFF, 12f) }
            listOf("−0.5s" to { LyricsEngine.nudge(LyricsEngine.SYNC_STEP_MS) },
                "Reset" to { LyricsEngine.resetOffset() },
                "+0.5s" to { LyricsEngine.nudge(-LyricsEngine.SYNC_STEP_MS) }).forEachIndexed { index, (name, run) ->
                val b = action(name, run).apply { gravity = Gravity.CENTER }
                b.contentDescription = listOf("Show lyrics half a second earlier", "Reset lyrics timing", "Show lyrics half a second later")[index]
                row.addView(b, LinearLayout.LayoutParams(0, dp(48), 1f))
            }
            addView(row, matchWrap())
            addView(label("− earlier     ·     + later", 11f), matchWrap().apply { topMargin = dp(6); bottomMargin = dp(8) })
            addView(action("Edit lyric timing  →") { activity.startActivity(Intent(context, SyncEditorActivity::class.java)) }, matchWrap())
        }
        disclosure("Connection & privacy", "YouTube Music · lyric sources", !NowPlayingTracker.hasNotificationAccess(context)) {
            addView(access, matchWrap())
            addView(label("Android grants broad notification access. This app uses only the official YouTube Music player.", 12f), matchWrap().apply { bottomMargin = dp(12) })
            toggle(this, "Online lyrics", "Shares song titles and artists with lyric providers.",
                { AppSettings.onlineLyrics.value }) { AppSettings.setOnlineLyrics(context, it) }
            addView(label("YouTube Music, LRCLIB and LyricsTranslate also see your IP address. Off uses saved or pasted lyrics. Letter conversion stays on your phone.", 12f), matchWrap().apply { bottomMargin = dp(8) })
            addView(statusNotification, matchWrap())
        }
        disclosure("Android Auto", "Car launcher setup") {
            addView(label("If the app is missing after an update, reinstall for Android Auto and reconnect while parked.", 12f), matchWrap().apply { bottomMargin = dp(8) })
            addView(action("Install for Android Auto  →") { AutoInstaller.reinstallForAndroidAuto(activity) }, matchWrap())
        }
        disclosure("About & diagnostics", "Lyrics Auto · 0.2.4") {
            addView(label("Based on 7x Lyrics by 7X Devs", 12f), matchWrap())
            val error = label("", 12f).apply { visibility = View.GONE; setTextIsSelectable(true) }
            addView(action("View error log") {
                error.text = CrashLog.read() ?: "No errors recorded."
                error.visibility = if (error.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }, matchWrap())
            addView(error, matchWrap())
            addView(action("Clear error log") { CrashLog.clear(); error.text = "No errors recorded." }, matchWrap())
        }
        body.addView(settings, matchWrap())
        refresh()
        setPalette(CoverTones.Tones(accent, PlayerAppearance.onAccent))
    }

    fun setViewport(width: Int, height: Int) {
        if (width <= 0 || height <= 0 || (width == viewportWidth && height == viewportHeight)) return
        viewportWidth = width; viewportHeight = height
        val size = min(width - dp(36), height - dp(164)).coerceAtLeast(dp(80))
        artwork.layoutParams = LinearLayout.LayoutParams(size, size)
        hero.minimumHeight = height
        if (pendingSettings) post { showSettings() }
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        super.onLayout(changed, l, t, r, b)
        if (pendingSettings && settings.top > 0) post { showSettings() }
    }

    fun showSettings() {
        if (viewportHeight == 0 || settings.top == 0) { pendingSettings = true; return }
        pendingSettings = false
        smoothScrollTo(0, settings.top)
    }
    fun showArtwork() { smoothScrollTo(0, 0) }

    fun update(source: NowPlayingTracker.Source, display: LyricsEngine.Display) {
        val nextTitle = display.track?.title ?: "Waiting for music"
        val nextArtist = display.track?.artist?.takeIf { it.isNotBlank() } ?: "Play a song in YouTube Music"
        if (song.text.toString() != nextTitle) song.text = nextTitle
        if (artist.text.toString() != nextArtist) artist.text = nextArtist
        val art = source.metadata?.let { it.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: it.getBitmap(MediaMetadata.METADATA_KEY_ART) }
        val key = "$nextTitle|$nextArtist|${art?.generationId}"
        if (key != artKey) {
            artKey = key
            if (art != null) artwork.setImageBitmap(art) else artwork.setImageResource(R.drawable.ic_stat_lyrics)
        }
        val nextTiming = if (display.offsetMs == 0L) "In sync · no adjustment" else "%.1fs %s".format(abs(display.offsetMs) / 1000f, if (display.offsetMs > 0) "earlier" else "later")
        if (timing.text.toString() != nextTiming) timing.text = nextTiming
    }

    fun refresh() {
        syncing = true
        switches.forEach { (control, read) -> control.isChecked = read() }
        syncing = false
        access.text = if (NowPlayingTracker.hasNotificationAccess(context)) "Manage player access  →" else "Connect YouTube Music  →"
        statusNotification.visibility = if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) View.VISIBLE else View.GONE
        refreshSizes()
    }

    fun setPalette(tones: CoverTones.Tones) {
        accent = tones.light
        PlayerAppearance.accent = tones.light; PlayerAppearance.onAccent = tones.onLight
        buttons.forEach { it.setTextColor(accent); it.background = ripple() }
        icons.forEach { it.imageTintList = ColorStateList.valueOf(accent) }
        switches.forEach { (control, _) ->
            control.thumbTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(accent, 0xFFAAAAAA.toInt()))
            control.trackTintList = ColorStateList(arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(ColorUtils.setAlphaComponent(accent, 95), 0x44FFFFFF))
        }
        refreshSizes()
    }
    private fun refreshSizes() {
        val scale = prefs.getFloat("text_scale", 1f)
        sizes.forEach { (chip, value) ->
            chip.isSelected = abs(scale - value) < .01f
            chip.setTextColor(if (chip.isSelected) PlayerAppearance.onAccent else accent)
            chip.background = rounded(if (chip.isSelected) accent else Color.TRANSPARENT, 9f)
        }
    }
    private fun section(title: String, block: LinearLayout.() -> Unit) {
        settings.addView(label(title, 10f, true).apply { letterSpacing = .14f; setTextColor(0xA6FFFFFF.toInt()) }, matchWrap().apply { topMargin = dp(16); bottomMargin = dp(12) })
        settings.addView(column().apply { block() }, matchWrap().apply { bottomMargin = dp(12) })
        divider(settings)
    }
    private fun disclosure(title: String, subtitle: String, expanded: Boolean = false, block: LinearLayout.() -> Unit) {
        val detail = column().apply { visibility = if (expanded) View.VISIBLE else View.GONE; block(); setPadding(0, 0, 0, dp(14)) }
        val arrow = ImageView(context).apply { setImageResource(if (expanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val row = LinearLayout(context).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(14), 0, dp(14)); minimumHeight = dp(64)
            background = ripple(); isClickable = true; isFocusable = true
            contentDescription = title + if (expanded) ", expanded" else ", collapsed"
            setOnClickListener {
                val open = detail.visibility != View.VISIBLE
                detail.visibility = if (open) View.VISIBLE else View.GONE
                arrow.setImageResource(if (open) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down)
                contentDescription = title + if (open) ", expanded" else ", collapsed"
            }
        }
        row.addView(column().apply { addView(label(title, 14f, true)); addView(label(subtitle, 11f), matchWrap().apply { topMargin = dp(3) }); importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(arrow, LinearLayout.LayoutParams(dp(20), dp(20)).apply { leftMargin = dp(8) })
        settings.addView(row, matchWrap()); settings.addView(detail, matchWrap()); divider(settings)
    }
    private fun toggle(parent: LinearLayout, title: String, detail: String?, read: () -> Boolean, write: (Boolean) -> Unit) {
        val control = Switch(context).apply {
            text = title; textSize = 14f; setTextColor(Color.WHITE); minHeight = dp(48); switchPadding = dp(8)
            isChecked = read()
            setOnCheckedChangeListener { _, checked -> if (!syncing) write(checked) }
        }
        switches.add(control to read); parent.addView(control, matchWrap())
        if (detail != null) parent.addView(label(detail, 11f), matchWrap().apply { bottomMargin = dp(10) })
    }
    private fun action(text: String, run: () -> Unit): TextView = label(text, 13f, true).apply {
        gravity = Gravity.CENTER_VERTICAL; minHeight = dp(48); setPadding(dp(4), dp(8), dp(4), dp(8))
        isClickable = true; isFocusable = true; setOnClickListener { run() }; buttons.add(this)
    }
    private fun icon(drawable: Int, description: String, run: () -> Unit) = ImageButton(context).apply {
        setImageResource(drawable); contentDescription = description; tooltipText = description
        setPadding(dp(12), dp(12), dp(12), dp(12)); background = RippleDrawable(ColorStateList.valueOf(0x30FFFFFF), rounded(0x10FFFFFF, 24f), null)
        setOnClickListener { run() }; icons.add(this)
    }
    private fun iconParams() = LinearLayout.LayoutParams(dp(48), dp(48))
    private fun divider(parent: LinearLayout) { parent.addView(View(context).apply { setBackgroundColor(0x20FFFFFF) }, LinearLayout.LayoutParams(-1, dp(1))) }
    private fun ripple() = RippleDrawable(ColorStateList.valueOf(0x24FFFFFF), null, rounded(Color.WHITE, 10f))
    private fun column() = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private fun label(value: String, size: Float, bold: Boolean = false) = TextView(context).apply {
        text = value; textSize = size; setTextColor(if (bold) Color.WHITE else 0xBFFFFFFF.toInt())
        if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        textDirection = View.TEXT_DIRECTION_FIRST_STRONG; gravity = Gravity.CENTER_VERTICAL
        setLineSpacing(dp(2).toFloat(), 1f)
    }
    private fun matchWrap() = LinearLayout.LayoutParams(-1, -2)
    private fun rounded(color: Int, radius: Float) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius.toInt()).toFloat() }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}

object PlayerAppearance {
    var accent: Int = CoverTones.NEUTRAL.light
    var onAccent: Int = CoverTones.NEUTRAL.onLight
}
