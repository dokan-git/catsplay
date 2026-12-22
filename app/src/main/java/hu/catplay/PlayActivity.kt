package hu.catplay

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import hu.catplay.game.Observations
import hu.catplay.game.PlayStyle
import hu.catplay.game.SessionRecord
import java.util.Calendar

/**
 * A játék és a Cica-TV közös váza: a macskának látható kezelőelem nincs, az emberi menüt 4 gyors koppintás
 * (ugyanarra a helyre) hozza elő. Itt van a videófelvétel, a profilváltás és a menet lezárása is.
 */
abstract class PlayActivity : Activity() {

    /** A menet egy szakasza egy profillal (profilváltáskor új szakasz kezdődik). */
    private class Segment(val profileId: String, val obs: Observations, val seconds: Float)

    protected lateinit var settings: Settings
    protected lateinit var store: ProfileStore
    protected var segmentProfile = CatProfile.DEFAULT_ID
        private set
    private val segments = ArrayList<Segment>()
    private var segmentStart = 0f

    private var recorder: Recorder? = null
    private var wantRecord = false
    private var recStarting = false
    private var everRecorded = false
    private var recFailReason: String? = null
    protected var ended = false
        private set

    private lateinit var recDot: TextView
    private var menu: HumanMenu? = null
    private val quadTap = QuadTap()

    /** Honnan jön be a menü: alulról (játék, álló) vagy oldalról (TV, fekvő). */
    protected abstract val menuFromBottom: Boolean
    protected abstract val playStyle: PlayStyle
    protected abstract val elapsedSeconds: Float
    protected abstract val catchCount: Int
    protected abstract val touchCount: Int
    protected open val favoriteOrdinal: Int get() = -1

    /** Az előző hívás óta gyűjtött mérések. */
    protected abstract fun drainObservations(): Observations
    protected open fun onProfileSwitched(id: String) {}
    protected open fun addMenuItems(body: LinearLayout) {}
    protected open fun resumeContent() {}
    protected open fun pauseContent() {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        store = ProfileStore(this)
        segmentProfile = store.activeId
        wantRecord = intent.getBooleanExtra(EXTRA_RECORD, false)
        recorder = Recorder(this)
    }

    /** A tartalom beállítása a fölé tett felvételjelzővel és menüvel. */
    protected fun show(content: View) {
        val root = FrameLayout(this)
        root.addView(content, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        recDot = TextView(this).apply {
            text = "●"
            setTextColor(android.graphics.Color.argb(200, 255, 80, 70))
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 14f)
            visibility = View.GONE
        }
        root.addView(
            recDot,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.END or Gravity.TOP).apply {
                topMargin = Ui.dp(this@PlayActivity, 28f)
                marginEnd = Ui.dp(this@PlayActivity, 14f)
            },
        )
        menu = HumanMenu(this, root, menuFromBottom, ::fillMenu)
        setContentView(root)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        SystemUi.hide(window)
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val m = menu
        if (m != null && !ended) {
            if (m.isOpen) {
                m.keepOpen()
            } else if (quadTap.feed(ev, Ui.dp(this, 56f).toFloat())) {
                m.open()
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    // ------------------------------------------------------------------ menü

    private fun fillMenu(body: LinearLayout) {
        body.addView(Ui.text(this, getString(R.string.drawer_cats), 12f, Ui.TEXT_DIM))
        val row = ProfileUi.row(this)
        for (p in store.all()) {
            row.addView(ProfileUi.chip(this, store, p, p.id == segmentProfile, 46f, onClick = { switchProfile(p.id) }))
        }
        body.addView(
            HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(row)
            },
            full(2f),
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
            menu?.refresh()
        }
        body.addView(rec, full(8f))
        addMenuItems(body)
        val end: Button = Ui.chipButton(this, getString(R.string.drawer_end), 14f)
        end.background = Ui.rounded(this, Ui.PRIMARY, 10f)
        // Szándékos kilépés: hosszú nyomás, hogy a macska mancsa ne zárja le véletlenül.
        end.setOnLongClickListener {
            finishSession()
            true
        }
        body.addView(end, full(8f))
    }

    protected fun full(topDp: Float) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@PlayActivity, topDp)
        }

    protected fun refreshMenu() {
        menu?.refresh()
    }

    // ------------------------------------------------------------------ profilok

    private fun closeSegment() {
        val now = elapsedSeconds
        segments.add(Segment(segmentProfile, drainObservations(), now - segmentStart))
        segmentStart = now
    }

    /** Cicaváltás: az eddigi mérések a régi profilé, onnantól az új profil tanul. */
    private fun switchProfile(id: String) {
        if (id == segmentProfile) return
        closeSegment()
        segmentProfile = id
        store.activeId = id
        onProfileSwitched(id)
        menu?.refresh()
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
        if (hasCamera()) startRecorder() else requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAMERA)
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
            menu?.refresh()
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
            resumeContent()
            if (wantRecord && hasCamera()) startRecorder()
        }
    }

    override fun onPause() {
        pauseContent()
        recorder?.stop()
        recDot.visibility = View.GONE
        super.onPause()
    }

    override fun onDestroy() {
        recorder?.stop()
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) SystemUi.hide(window)
    }

    /** Az Android vissza művelete: ha nyitva a menü, becsukja; egyébként kilép az eredményképernyőre. */
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onBackPressed() {
        if (menu?.isOpen == true) menu?.close() else finishSession()
    }

    // ------------------------------------------------------------------ lezárás

    protected open fun finishSession() {
        if (ended) return
        ended = true
        pauseContent()
        recorder?.stop()
        closeSegment()

        // A mérések beépítése a profilok modelljeibe, és a menet rögzítése az előzményekben.
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val now = System.currentTimeMillis()
        for (seg in segments) {
            if (seg.seconds < MIN_SEGMENT_SEC && seg.obs.totalTouches == 0) continue
            val model = store.model(seg.profileId)
            // A TV-ben nincs elkapás, ezért abból a játék tempója nem tanul.
            model.merge(seg.obs, hour, adapt = playStyle != PlayStyle.TV)
            val n = seg.obs.reactionCount.sum()
            val avg = if (n > 0) (seg.obs.reactionSum.sum() / n).toFloat() else -1f
            model.addRecord(SessionRecord(now, seg.seconds, seg.obs.totalTouches, seg.obs.totalCatches, playStyle, 0, avg))
            store.saveModel(seg.profileId)
        }
        LastSession.segments = segments.filter { it.obs.totalSeconds > 0.0 }.map { LastSession.Segment(it.profileId, it.obs) }
        LastSession.rated = false

        val primary = segments.maxByOrNull { it.seconds }?.profileId ?: segmentProfile
        startActivity(
            Intent(this, ResultActivity::class.java)
                .putExtra(ResultActivity.EXTRA_SECONDS, elapsedSeconds)
                .putExtra(ResultActivity.EXTRA_CATCHES, catchCount)
                .putExtra(ResultActivity.EXTRA_TOUCHES, touchCount)
                .putExtra(ResultActivity.EXTRA_FAVORITE, favoriteOrdinal)
                .putExtra(ResultActivity.EXTRA_PROFILE, store.get(primary).name)
                .putExtra(ResultActivity.EXTRA_STYLE, playStyle.ordinal)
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

    companion object {
        const val EXTRA_RECORD = "record"
        private const val REQ_CAMERA = 21
        private const val MIN_SEGMENT_SEC = 3f
    }
}
