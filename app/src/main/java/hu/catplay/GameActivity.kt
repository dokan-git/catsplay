package hu.catplay

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import hu.catplay.game.GameConfig
import hu.catplay.game.GameSession
import hu.catplay.game.Observations
import hu.catplay.game.PlayStyle
import hu.catplay.game.SessionRecord
import hu.catplay.game.PreyMode
import hu.catplay.game.testMode
import hu.catplay.game.tvMode
import java.util.Calendar
import kotlin.random.Random

/**
 * A játék képernyője: teljes képernyő, látható menük nélkül. A jobb szélről behúzással oldalsó menü nyílik
 * (videófelvétel, cicaprofil-választás, játék vége); a bal felső sarok hosszú nyomása továbbra is kilép.
 */
class GameActivity : Activity() {

    /** A játék egy szakasza egy profillal (profilváltáskor új szakasz kezdődik). */
    private class Segment(val profileId: String, val obs: Observations, val seconds: Float)

    private lateinit var settings: Settings
    private lateinit var store: ProfileStore
    private lateinit var session: GameSession
    private lateinit var gameView: GameView
    private var sound: SoundPlayer? = null
    private var haptics: Haptics? = null
    private var recorder: Recorder? = null

    private val segments = ArrayList<Segment>()
    private var segmentProfile = CatProfile.DEFAULT_ID
    private var segmentStart = 0f

    /** A gazdi felvételt kért (a menüből vagy a kezdőképernyőről). */
    private var wantRecord = false
    private var recStarting = false
    private var everRecorded = false
    private var recFailReason: String? = null
    private var ended = false

    private lateinit var recDot: TextView
    private lateinit var scrim: View
    private lateinit var drawer: LinearLayout
    private lateinit var drawerBody: LinearLayout
    private var drawerOpen = false
    private val closeDrawerRunnable = Runnable { closeDrawer() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Settings(this)
        this.settings = settings
        store = ProfileStore(this)
        segmentProfile = store.activeId
        var config = GameConfig.forSpeed(settings.speed)
        if (settings.style == PlayStyle.TV) config = config.tvMode()
        val test = settings.style == PlayStyle.TEST
        if (test) config = config.testMode()
        session = GameSession(
            config,
            Random.Default,
            if (test) PreyMode.MIX else settings.mode,
            settings.rates(),
            count = if (test) 1 else FIGURES,
            style = settings.style,
            model = store.model(segmentProfile),
        )
        wantRecord = intent.getBooleanExtra(EXTRA_RECORD, false)
        recorder = Recorder(this)
        haptics = if (settings.style == PlayStyle.HIDE) Haptics(this) else null
        sound = if (settings.sound) SoundPlayer() else null
        gameView = GameView(this, session, sound, haptics, ::endGame)
        gameView.onDrawerSwipe = { openDrawer() }
        setContentView(buildContent())
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        SystemUi.hide(window)
    }

    // ------------------------------------------------------------------ felület

    private fun buildContent(): FrameLayout {
        val root = FrameLayout(this)
        root.addView(gameView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Halvány fogantyú a jobb szélen: jelzi, hogy innen húzható be a menü (nem kattintható).
        val handle = View(this).apply {
            background = Ui.rounded(this@GameActivity, android.graphics.Color.argb(55, 255, 255, 255), 3f)
            isClickable = false
        }
        root.addView(
            handle,
            FrameLayout.LayoutParams(Ui.dp(this, 5f), Ui.dp(this, 56f), Gravity.END or Gravity.CENTER_VERTICAL).apply {
                marginEnd = Ui.dp(this@GameActivity, 3f)
            },
        )

        recDot = TextView(this).apply {
            text = "●"
            setTextColor(android.graphics.Color.argb(200, 255, 80, 70))
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
            visibility = View.GONE
        }
        root.addView(
            recDot,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.TOP).apply {
                topMargin = Ui.dp(this@GameActivity, 8f)
                marginEnd = Ui.dp(this@GameActivity, 12f)
            },
        )

        scrim = View(this).apply {
            setBackgroundColor(android.graphics.Color.argb(90, 0, 0, 0))
            visibility = View.GONE
            isClickable = true
            setOnClickListener { closeDrawer() }
        }
        root.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        drawerBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(Ui.dp(this@GameActivity, 14f), Ui.dp(this@GameActivity, 10f), Ui.dp(this@GameActivity, 14f), Ui.dp(this@GameActivity, 10f))
        }
        drawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            visibility = View.GONE
            isClickable = true
            addView(
                ScrollView(this@GameActivity).apply { addView(drawerBody) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT),
            )
        }
        root.addView(
            drawer,
            FrameLayout.LayoutParams(Ui.dp(this, DRAWER_DP), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END),
        )
        return root
    }

    private fun refreshDrawer() {
        drawerBody.removeAllViews()
        drawerBody.addView(Ui.text(this, getString(R.string.drawer_title), 18f))

        drawerBody.addView(Ui.text(this, getString(R.string.drawer_cats), 12f, Ui.TEXT_DIM), top(8f))
        val row = ProfileUi.row(this)
        for (p in store.all()) {
            row.addView(
                ProfileUi.chip(this, store, p, p.id == segmentProfile, 46f, onClick = {
                    switchProfile(p.id)
                }),
            )
        }
        drawerBody.addView(
            HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(row)
            },
            top(2f),
        )

        val rec: Button = Ui.chipButton(
            this,
            getString(
                when {
                    recStarting -> R.string.drawer_rec_wait
                    wantRecord -> R.string.drawer_rec_on
                    else -> R.string.drawer_rec_off
                },
            ),
            14f,
        )
        rec.setOnClickListener {
            toggleRecording()
            scheduleClose()
            refreshDrawer()
        }
        drawerBody.addView(rec, top(10f))

        val end: Button = Ui.chipButton(this, getString(R.string.drawer_end), 14f)
        end.background = Ui.rounded(this, Ui.PRIMARY, 10f)
        // Szándékos kilépés: hosszú nyomás, hogy a macska mancsa ne zárja le véletlenül a játékot.
        end.setOnLongClickListener {
            endGame()
            true
        }
        drawerBody.addView(end, top(8f))
    }

    private fun top(dp: Float) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@GameActivity, dp)
        }

    private fun openDrawer() {
        if (drawerOpen || ended) return
        drawerOpen = true
        refreshDrawer()
        scrim.visibility = View.VISIBLE
        drawer.visibility = View.VISIBLE
        drawer.translationX = Ui.dp(this, DRAWER_DP).toFloat()
        drawer.animate().translationX(0f).setDuration(180L).start()
        scheduleClose()
    }

    private fun closeDrawer() {
        if (!drawerOpen) return
        drawerOpen = false
        drawer.removeCallbacks(closeDrawerRunnable)
        scrim.visibility = View.GONE
        drawer.animate().translationX(Ui.dp(this, DRAWER_DP).toFloat()).setDuration(160L)
            .withEndAction { if (!drawerOpen) drawer.visibility = View.GONE }.start()
    }

    /** A menü néhány másodperc után magától becsukódik. */
    private fun scheduleClose() {
        drawer.removeCallbacks(closeDrawerRunnable)
        drawer.postDelayed(closeDrawerRunnable, DRAWER_AUTOCLOSE_MS)
    }

    // ------------------------------------------------------------------ profilok

    private fun closeSegment() {
        val now = session.elapsed
        segments.add(Segment(segmentProfile, session.drainObservations(), now - segmentStart))
        segmentStart = now
    }

    /** Cicaváltás: az eddigi mérések a régi profilé, onnantól az új profil ízlése szerint játszik a program. */
    private fun switchProfile(id: String) {
        if (id == segmentProfile) {
            scheduleClose()
            return
        }
        closeSegment()
        segmentProfile = id
        store.activeId = id
        session.switchModel(store.model(id))
        refreshDrawer()
        scheduleClose()
    }

    // ------------------------------------------------------------------ felvétel

    private fun hasCamera(): Boolean =
        Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    private fun toggleRecording() {
        if (wantRecord) {
            wantRecord = false
            recStarting = false
            recorder?.stop()
            recDot.visibility = View.GONE
            return
        }
        wantRecord = true
        if (hasCamera()) {
            startRecorder()
        } else {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAMERA)
        }
    }

    private fun startRecorder() {
        val r = recorder ?: return
        if (!wantRecord || ended || r.active) return
        recStarting = true
        r.start { ok, reason ->
            recStarting = false
            if (ok) {
                everRecorded = true
                recDot.visibility = if (wantRecord) View.VISIBLE else View.GONE
            } else {
                wantRecord = false
                recFailReason = reason
                recDot.visibility = View.GONE
                Toast.makeText(this, getString(R.string.rec_failed_toast, reason ?: "?"), Toast.LENGTH_LONG).show()
            }
            if (drawerOpen) refreshDrawer()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_CAMERA) return
        if (grantResults.isEmpty() || grantResults[0] != PackageManager.PERMISSION_GRANTED) {
            wantRecord = false
            recFailReason = getString(R.string.rec_denied_toast)
            Toast.makeText(this, R.string.rec_denied_toast, Toast.LENGTH_LONG).show()
        }
        // A felvétel indítását az onResume végzi (az engedélykérés megszakítja és folytatja az activity-t).
    }

    // ------------------------------------------------------------------ életciklus

    override fun onResume() {
        super.onResume()
        SystemUi.hide(window)
        if (!ended) {
            gameView.resumeGame()
            if (wantRecord && hasCamera()) startRecorder()
        }
    }

    override fun onPause() {
        gameView.pauseGame()
        recorder?.stop()
        recDot.visibility = View.GONE
        haptics?.stop()
        super.onPause()
    }

    companion object {
        const val EXTRA_RECORD = "record"

        /** Egyszerre a képernyőn lévő figurák száma. */
        const val FIGURES = 3

        private const val REQ_CAMERA = 21
        private const val DRAWER_DP = 250f
        private const val DRAWER_AUTOCLOSE_MS = 8000L
    }

    override fun onDestroy() {
        recorder?.stop()
        sound?.release()
        sound = null
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) SystemUi.hide(window)
    }

    /** Az Android vissza művelete: ha nyitva a menü, becsukja; egyébként kilép az eredményképernyőre. */
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onBackPressed() {
        if (drawerOpen) closeDrawer() else endGame()
    }

    private fun endGame() {
        if (ended) return
        ended = true
        gameView.pauseGame()
        recorder?.stop()
        haptics?.stop()
        closeSegment()

        // A mérések beépítése a profilok modelljeibe, és a menet rögzítése az előzményekben.
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val now = System.currentTimeMillis()
        for (seg in segments) {
            if (seg.seconds < MIN_SEGMENT_SEC && seg.obs.totalTouches == 0) continue
            val model = store.model(seg.profileId)
            model.merge(seg.obs, hour)
            val n = seg.obs.reactionCount.sum()
            val avg = if (n > 0) (seg.obs.reactionSum.sum() / n).toFloat() else -1f
            model.addRecord(
                SessionRecord(now, seg.seconds, seg.obs.totalTouches, seg.obs.totalCatches, settings.style, 0, avg),
            )
            store.saveModel(seg.profileId)
        }
        LastSession.segments = segments.filter { it.obs.totalSeconds > 0.0 }.map { LastSession.Segment(it.profileId, it.obs) }
        LastSession.rated = false

        val primary = segments.maxByOrNull { it.seconds }?.profileId ?: segmentProfile
        startActivity(
            Intent(this, ResultActivity::class.java)
                .putExtra(ResultActivity.EXTRA_SECONDS, session.elapsed)
                .putExtra(ResultActivity.EXTRA_CATCHES, session.catches)
                .putExtra(ResultActivity.EXTRA_TOUCHES, session.touches)
                .putExtra(ResultActivity.EXTRA_FAVORITE, session.favoriteKind()?.ordinal ?: -1)
                .putExtra(ResultActivity.EXTRA_PROFILE, store.get(primary).name)
                .putExtra(ResultActivity.EXTRA_STYLE, settings.style.ordinal)
                .putExtra(
                    ResultActivity.EXTRA_REC,
                    when {
                        everRecorded -> recorder?.location ?: ""
                        recFailReason != null -> "!" + recFailReason
                        else -> ""
                    },
                ),
        )
        finish()
    }
}

private const val MIN_SEGMENT_SEC = 3f
