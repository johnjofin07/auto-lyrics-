package com.aalyrics

import android.graphics.Rect
import android.media.session.PlaybackState
import android.os.Bundle
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.ViewConfiguration
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.aalyrics.R
import androidx.car.app.SurfaceContainer
import com.aalyrics.AppSettings
import com.aalyrics.CrashLog
import com.aalyrics.LyricsEngine
import com.aalyrics.car.CarKeepAliveService
import com.aalyrics.car.DemoMode
import com.aalyrics.car.LyricsRenderer
import com.aalyrics.source.NowPlayingTracker
import com.aalyrics.source.wantsToPlay
import androidx.activity.ComponentActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.ViewCompat
import android.content.Intent
import android.widget.Button
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlin.math.abs

/** Phone player using the same renderer and gestures as the Android Auto display. */
class PlayerActivity : ComponentActivity() {
    private lateinit var renderer: LyricsRenderer
    private lateinit var lyricsView: SurfaceView
    private lateinit var sidePanel: com.aalyrics.phone.PlayerSidePanel
    private lateinit var fullscreenTransport: android.widget.ImageButton
    private lateinit var exitFullscreen: android.widget.ImageButton
    private var transportPlaying: Boolean? = null
    private var cutout = androidx.core.graphics.Insets.NONE
    private val scope = MainScope() + CrashLog.handler

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        NowPlayingTracker.ensureStarted(this)
        LyricsEngine.start(this)
        AppSettings.load(this)
        hideSystemBars()

        renderer = LyricsRenderer(this, externalArtworkPanel = true)
        renderer.onControl = ::handleControl
        renderer.onSeek = { NowPlayingTracker.state.value.controller?.transportControls?.seekTo(it) }
        renderer.onLyricSeek = NowPlayingTracker::playLyricAt
        // No host to ask for a fresh surface here; the SurfaceView recreates its own.
        renderer.onSurfaceLost = {}

        val view = SurfaceView(this)
        lyricsView = view
        // A SurfaceView normally sits behind the window, and the SDK paints its (hidden) app-bar
        // background over the top strip of that window. Draw above the window instead.
        view.setZOrderOnTop(false)
        view.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) = Unit

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                if (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE != 0) {
                    // Debug: where Android Auto put us (full screen or beside another app).
                    val loc = IntArray(2).also { lyricsView.getLocationOnScreen(it) }
                    val screen = resources.displayMetrics
                    android.util.Log.i("CarSurface", "lyrics ${width}x$height at ${loc[0]},${loc[1]} on ${screen.widthPixels}x${screen.heightPixels} dpi=${screen.densityDpi}")
                }
                val dpi = resources.displayMetrics.densityDpi
                renderer.onSurfaceAvailable(SurfaceContainer(holder.surface, width, height, dpi))
                updateViewport()
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                renderer.onSurfaceDestroyed(SurfaceContainer(holder.surface, 0, 0, 0))
            }
        })
        // Taps go to buttons and lyric lines; a drag that starts on the lyrics scrolls them.
        val slop = ViewConfiguration.get(this).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var lastY = 0f
        var dragging = false
        var canDrag = false
        var velocity: VelocityTracker? = null
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.x
                    downY = event.y
                    lastY = event.y
                    dragging = false
                    canDrag = renderer.isOverLyrics(event.x, event.y)
                    velocity?.recycle()
                    velocity = VelocityTracker.obtain().apply { addMovement(event) }
                }
                MotionEvent.ACTION_MOVE -> {
                    velocity?.addMovement(event)
                    if (!dragging && kotlin.math.hypot(event.x - downX, event.y - downY) > slop) dragging = true
                    if (dragging && canDrag) renderer.onScroll(0f, lastY - event.y)
                    lastY = event.y
                }
                MotionEvent.ACTION_POINTER_DOWN -> { dragging = true; canDrag = false }
                MotionEvent.ACTION_UP -> {
                    if (kotlin.math.hypot(event.x - downX, event.y - downY) > slop) dragging = true
                    velocity?.addMovement(event)
                    if (dragging) {
                        velocity?.computeCurrentVelocity(1000)
                        if (canDrag) renderer.onFling(0f, velocity?.yVelocity ?: 0f)
                    } else {
                        renderer.onClick(event.x, event.y)
                        v.performClick()
                    }
                    velocity?.recycle()
                    velocity = null
                }
                MotionEvent.ACTION_CANCEL -> {
                    velocity?.recycle()
                    velocity = null
                }
            }
            true
        }
        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(view, FrameLayout.LayoutParams(-1, -1))
        sidePanel = com.aalyrics.phone.PlayerSidePanel(this)
        sidePanel.onFullscreen = { renderer.setLyricsOnly(true) }
        renderer.onPaletteChanged = sidePanel::setPalette
        renderer.onFullscreenChanged = { active ->
            sidePanel.visibility = if (active) View.GONE else View.VISIBLE
            exitFullscreen.visibility = if (active) View.VISIBLE else View.GONE
        }
        root.addView(sidePanel, FrameLayout.LayoutParams(1, -1, Gravity.RIGHT))
        exitFullscreen = android.widget.ImageButton(this).apply {
            setImageResource(R.drawable.ic_fullscreen_exit)
            contentDescription = "Exit fullscreen"; tooltipText = "Exit fullscreen"
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x30FFFFFF),
                GradientDrawable().apply { setColor(0x55151515); cornerRadius = dp(24).toFloat() }, null)
            visibility = View.GONE
            setOnClickListener { renderer.setLyricsOnly(false) }
        }
        root.addView(exitFullscreen, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.RIGHT).apply { topMargin = dp(8); rightMargin = dp(8) })
        fullscreenTransport = android.widget.ImageButton(this).apply {
            setImageResource(R.drawable.ic_play_outline)
            contentDescription = "Play"; tooltipText = "Play"
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x30FFFFFF),
                GradientDrawable().apply { setColor(0xAA151515.toInt()); cornerRadius = dp(24).toFloat() }, null)
            visibility = View.GONE
            setOnClickListener {
                renderer.revealFullscreenTransport()
                handleControl(LyricsRenderer.Control.PLAY_PAUSE)
            }
        }
        root.addView(fullscreenTransport, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.RIGHT).apply { topMargin = dp(8); rightMargin = dp(64) })
        renderer.onFullscreenTransportChanged = { visible ->
            fullscreenTransport.animate().cancel()
            fullscreenTransport.isClickable = visible
            if (visible) {
                fullscreenTransport.alpha = 1f
                fullscreenTransport.visibility = View.VISIBLE
            } else if (fullscreenTransport.visibility == View.VISIBLE) {
                fullscreenTransport.animate().alpha(0f).setDuration(180L).withEndAction { fullscreenTransport.visibility = View.GONE }.start()
            }
        }
        root.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateViewport() }
        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            cutout = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            updateViewport()
            insets
        }
        setContentView(root)
        if (intent.getBooleanExtra("show_settings", false) || !NowPlayingTracker.hasNotificationAccess(this)) sidePanel.showSettings()
        onBackPressedDispatcher.addCallback(this, object : androidx.activity.OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    renderer.lyricsOnly -> renderer.setLyricsOnly(false)
                    sidePanel.scrollY > 0 -> sidePanel.showArtwork()
                    else -> finish()
                }
            }
        })

        scope.launch {
            // Debug builds can show made-up songs instead (README screenshots); see DemoMode.
            val frames = DemoMode.wrap(this@PlayerActivity, combine(NowPlayingTracker.state, LyricsEngine.display, ::Pair))
            frames.collect { (source, display) ->
                try {
                    renderer.update(source, display)
                    sidePanel.update(source, display)
                    val playing = source.playback.wantsToPlay || source.loading
                    if (transportPlaying != playing) {
                        transportPlaying = playing
                        fullscreenTransport.setImageResource(if (playing) R.drawable.ic_pause_outline else R.drawable.ic_play_outline)
                        fullscreenTransport.contentDescription = if (playing) "Pause" else "Play"
                        fullscreenTransport.tooltipText = fullscreenTransport.contentDescription
                    }
                } catch (e: Exception) {
                    CrashLog.record("legacy renderer.update", e)
                }
            }
        }
        scope.launch { AppSettings.karaoke.collect(renderer::setKaraoke) }
    }

    private fun updateViewport() {
        if (!::sidePanel.isInitialized || lyricsView.width == 0) return
        val safe = Rect(cutout.left, cutout.top, lyricsView.width - cutout.right, lyricsView.height - cutout.bottom)
        renderer.onVisibleAreaChanged(safe)
        val exitParams = exitFullscreen.layoutParams as FrameLayout.LayoutParams
        if (exitParams.rightMargin != cutout.right + dp(8) || exitParams.topMargin != cutout.top + dp(8)) {
            exitParams.rightMargin = cutout.right + dp(8); exitParams.topMargin = cutout.top + dp(8)
            exitFullscreen.layoutParams = exitParams
        }
        val transportParams = fullscreenTransport.layoutParams as FrameLayout.LayoutParams
        if (transportParams.rightMargin != cutout.right + dp(64) || transportParams.topMargin != cutout.top + dp(8)) {
            transportParams.rightMargin = cutout.right + dp(64); transportParams.topMargin = cutout.top + dp(8)
            fullscreenTransport.layoutParams = transportParams
        }
        val width = (safe.width() * .30f).toInt()
        val p = sidePanel.layoutParams as FrameLayout.LayoutParams
        if (p.width != width || p.height != safe.height() || p.rightMargin != cutout.right || p.topMargin != cutout.top) {
            p.width = width; p.height = safe.height(); p.rightMargin = cutout.right; p.topMargin = cutout.top
            sidePanel.layoutParams = p
            sidePanel.setViewport(width, safe.height())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("show_settings", false)) { renderer.setLyricsOnly(false); sidePanel.showSettings() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        NowPlayingTracker.ensureStarted(this)
        if (::sidePanel.isInitialized) sidePanel.refresh()
    }

    private fun handleControl(control: LyricsRenderer.Control) {
        val controls = NowPlayingTracker.state.value.controller?.transportControls
        val playing = NowPlayingTracker.state.value.let { it.playback.wantsToPlay || it.loading }
        when (control) {
            LyricsRenderer.Control.PREVIOUS -> { NowPlayingTracker.noteSkipRequested(); controls?.skipToPrevious() }
            LyricsRenderer.Control.PLAY_PAUSE -> if (playing) { NowPlayingTracker.notePauseRequested(); controls?.pause() } else controls?.play()
            LyricsRenderer.Control.NEXT -> { NowPlayingTracker.noteSkipRequested(); controls?.skipToNext() }
            LyricsRenderer.Control.LIKE -> NowPlayingTracker.press(NowPlayingTracker.Toggle.LIKE)
            LyricsRenderer.Control.DISLIKE -> NowPlayingTracker.press(NowPlayingTracker.Toggle.DISLIKE)
            LyricsRenderer.Control.SHUFFLE -> NowPlayingTracker.press(NowPlayingTracker.Toggle.SHUFFLE)
            LyricsRenderer.Control.REPEAT -> NowPlayingTracker.press(NowPlayingTracker.Toggle.REPEAT)
            LyricsRenderer.Control.EARLIER -> LyricsEngine.nudge(LyricsEngine.SYNC_STEP_MS)
            LyricsRenderer.Control.LATER -> LyricsEngine.nudge(-LyricsEngine.SYNC_STEP_MS)
            LyricsRenderer.Control.RESET -> LyricsEngine.resetOffset()
            LyricsRenderer.Control.DISMISS -> LyricsEngine.dismissTimingWarning()
            LyricsRenderer.Control.VIDEO -> Unit
            LyricsRenderer.Control.ADJUST, LyricsRenderer.Control.DONE -> Unit
        }
    }

    override fun onDestroy() {
        scope.cancel()
        renderer.release()
        super.onDestroy()
    }

}
