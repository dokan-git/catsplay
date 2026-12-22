package hu.catplay

import android.annotation.SuppressLint
import android.graphics.Color
import android.os.Bundle
import android.os.SystemClock
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.LinearLayout
import hu.catplay.game.MoveClass
import hu.catplay.game.Observations
import hu.catplay.game.PlayStyle
import hu.catplay.game.PreyKind

/**
 * Cica-TV (fekvő képernyő): kódból rajzolt, élő jelenetek (assets/tv), valódi hangfelvételekkel. Nem játék: nincs
 * elkapás és pontszám. Az érintést (mancsot) a jelenet állatai megérzik, és a profil statisztikájába kerül.
 */
class TvActivity : PlayActivity() {

    private lateinit var web: WebView
    private val lock = Any()
    private var obs = Observations()
    private var touches = 0
    private var watched = 0L
    private var resumedAt = 0L
    private var loaded = false
    private val autoEnd = Runnable { finishSession() }

    override val menuFromBottom = false
    override val playStyle = PlayStyle.TV
    override val elapsedSeconds: Float
        get() {
            val running = if (resumedAt > 0L) SystemClock.elapsedRealtime() - resumedAt else 0L
            return (watched + running) / 1000f
        }
    override val catchCount = 0
    override val touchCount: Int get() = synchronized(lock) { touches }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            this.settings.javaScriptEnabled = true
            this.settings.mediaPlaybackRequiresUserGesture = false
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            isLongClickable = false
            setOnLongClickListener { true }
            // Csak a csomagba épített saját oldal töltődik be; a híd ezért csak annak látható.
            addJavascriptInterface(Bridge(), "Android")
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    loaded = true
                    js("tv.sound(${this@TvActivity.settings.tvSound})")
                }
            }
            loadUrl("file:///android_asset/tv/index.html")
        }
        show(web)
    }

    private fun js(code: String) {
        web.evaluateJavascript("window.tv && $code", null)
    }

    private inner class Bridge {
        /** A látható állatfajták ideje mp-ben (a PreyKind sorrendjében). */
        @JavascriptInterface
        fun report(mouse: Double, insect: Double, fish: Double, bird: Double) {
            val seconds = doubleArrayOf(mouse, insect, fish, bird)
            synchronized(lock) {
                for (kind in PreyKind.entries) {
                    if (seconds[kind.ordinal] > 0.0) obs.addExposure(kind, MoveClass.RUN, seconds[kind.ordinal])
                }
            }
        }

        /** A mancs eltalált egy állatot. */
        @JavascriptInterface
        fun touch(kind: Int, moving: Int) {
            val k = PreyKind.entries.getOrNull(kind) ?: return
            synchronized(lock) {
                touches++
                obs.addTouch(k, if (moving == 1) MoveClass.RUN else MoveClass.STILL, false, null)
            }
        }
    }

    override fun drainObservations(): Observations = synchronized(lock) {
        val o = obs
        obs = Observations()
        o
    }

    override fun addMenuItems(body: LinearLayout) {
        val next: Button = Ui.chipButton(this, getString(R.string.tv_next), 14f)
        next.setOnClickListener { js("tv.next()") }
        body.addView(next, full(8f))
        val soundButton: Button = Ui.chipButton(this, getString(if (settings.tvSound) R.string.sound_on else R.string.sound_off), 14f)
        soundButton.setOnClickListener {
            settings.tvSound = !settings.tvSound
            js("tv.sound(${settings.tvSound})")
            refreshMenu()
        }
        body.addView(soundButton, full(8f))
    }

    override fun resumeContent() {
        if (resumedAt == 0L) resumedAt = SystemClock.elapsedRealtime()
        web.onResume()
        if (loaded) js("tv.pause(false)")
        web.removeCallbacks(autoEnd)
        web.postDelayed(autoEnd, maxOf(1000L, MAX_MS - watched))
    }

    override fun pauseContent() {
        web.removeCallbacks(autoEnd)
        if (resumedAt > 0L) {
            watched += SystemClock.elapsedRealtime() - resumedAt
            resumedAt = 0L
            js("tv.flush()")
            js("tv.pause(true)")
            web.onPause()
        }
    }

    /** Lezárás előtt a jelenet még átadja az utolsó méréseit. */
    private var flushing = false

    override fun finishSession() {
        if (ended || flushing) return
        flushing = true
        if (!loaded) {
            super.finishSession()
            return
        }
        web.evaluateJavascript("window.tv && tv.flush()") { super.finishSession() }
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    private companion object {
        /** Ennyi idő után magától lezár (kímélve az akkumulátort és a macskát). */
        const val MAX_MS = 30L * 60L * 1000L
    }
}
