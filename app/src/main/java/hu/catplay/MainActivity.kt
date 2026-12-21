package hu.catplay

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import hu.catplay.game.PlayStyle
import hu.catplay.game.PreyMode
import hu.catplay.game.Speed

/**
 * Kezdőképernyő: az indítógomb egy rejtekhely. Egy koppintás elindítja a játékot, két gyors
 * koppintás felvétellel (kamera) indítja. Ezen kívül: játékmód, préda, sebesség, hang.
 */
class MainActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var haptics: Haptics
    private lateinit var hideout: HideoutButton
    private lateinit var hint: TextView
    private val speedButtons = LinkedHashMap<Speed, Button>()
    private val modeButtons = LinkedHashMap<PreyMode, Button>()
    private val styleButtons = LinkedHashMap<PlayStyle, Button>()
    private lateinit var soundButton: Button

    private var lastTapNanos = 0L
    private var singleTapStart: Runnable? = null
    private var launching = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        haptics = Haptics(this)
        setContentView(buildUi())
        refresh()
        SystemUi.hide(window)
    }

    override fun onResume() {
        super.onResume()
        // Visszatéréskor újra lehessen indítani.
        launching = false
        hideout.recording = false
        hint.text = getString(R.string.start_hint)
        hint.setTextColor(Ui.TEXT_DIM)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) SystemUi.hide(window)
    }

    private fun buildUi(): ScrollView {
        val pad = Ui.dp(this, 20f)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
        }

        column.addView(Ui.text(this, getString(R.string.app_name), 40f).apply {
            gravity = Gravity.CENTER
        })

        hideout = HideoutButton(this)
        hideout.setOnClickListener { onHideoutTapped() }
        column.addView(hideout, LinearLayout.LayoutParams(Ui.dp(this, 280f), Ui.dp(this, 170f)).apply {
            topMargin = Ui.dp(this@MainActivity, 8f)
        })
        hint = Ui.text(this, getString(R.string.start_hint), 14f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER }
        column.addView(hint, matchWidth(topDp = 4f))

        column.addView(sectionLabel(R.string.style_label), matchWidth(topDp = 16f))
        column.addView(
            buttonRow(
                listOf(PlayStyle.HUNT to R.string.style_hunt, PlayStyle.HIDE to R.string.style_hide),
                styleButtons,
                widthDp = 360f,
            ) { settings.style = it },
            rowParams(360f),
        )

        column.addView(sectionLabel(R.string.prey_label), matchWidth(topDp = 12f))
        column.addView(
            buttonRow(
                listOf(
                    PreyMode.MIX to R.string.prey_mix,
                    PreyMode.MOUSE to R.string.prey_mouse,
                    PreyMode.INSECT to R.string.prey_insect,
                    PreyMode.FISH to R.string.prey_fish,
                    PreyMode.BIRD to R.string.prey_bird,
                ),
                modeButtons,
                widthDp = 600f,
            ) { settings.mode = it },
            rowParams(600f),
        )

        column.addView(sectionLabel(R.string.speed_label), matchWidth(topDp = 12f))
        column.addView(
            buttonRow(
                listOf(
                    Speed.SLOW to R.string.speed_slow,
                    Speed.MEDIUM to R.string.speed_medium,
                    Speed.FAST to R.string.speed_fast,
                ),
                speedButtons,
                widthDp = 420f,
            ) { settings.speed = it },
            rowParams(420f),
        )

        soundButton = Ui.button(this, "", 18f, Ui.BUTTON)
        soundButton.setOnClickListener {
            settings.sound = !settings.sound
            refresh()
        }
        column.addView(soundButton, LinearLayout.LayoutParams(Ui.dp(this, 220f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@MainActivity, 14f)
        })

        column.addView(
            Ui.text(this, getString(R.string.exit_hint), 13f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER },
            matchWidth(topDp = 20f),
        )

        return ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            isFillViewport = true
            addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun sectionLabel(res: Int) =
        Ui.text(this, getString(res), 16f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER }

    private fun <T> buttonRow(
        items: List<Pair<T, Int>>,
        store: MutableMap<T, Button>,
        widthDp: Float,
        onPick: (T) -> Unit,
    ): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((value, label) in items) {
            val b = Ui.button(this, getString(label), 17f, Ui.BUTTON)
            b.setOnClickListener {
                onPick(value)
                refresh()
            }
            store[value] = b
            row.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = Ui.dp(this@MainActivity, 4f)
                marginEnd = Ui.dp(this@MainActivity, 4f)
            })
        }
        return row
    }

    private fun rowParams(widthDp: Float) =
        LinearLayout.LayoutParams(Ui.dp(this, widthDp), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@MainActivity, 6f)
        }

    private fun matchWidth(topDp: Float) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@MainActivity, topDp)
        }

    // ------------------------------------------------------------------ indítás

    /** Egy koppintás: játék felvétel nélkül; két gyors koppintás: játék felvétellel. */
    private fun onHideoutTapped() {
        if (launching) return
        val now = System.nanoTime()
        val pending = singleTapStart
        if (pending != null && now - lastTapNanos <= DOUBLE_TAP_NANOS) {
            hideout.removeCallbacks(pending)
            singleTapStart = null
            startWithRecording()
        } else {
            lastTapNanos = now
            val r = Runnable {
                singleTapStart = null
                launch(record = false)
            }
            singleTapStart = r
            hideout.postDelayed(r, DOUBLE_TAP_NANOS / 1_000_000L)
        }
    }

    private fun startWithRecording() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAMERA)
            return
        }
        announceRecordingAndLaunch()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_CAMERA) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            announceRecordingAndLaunch()
        } else {
            hint.text = getString(R.string.rec_denied)
            hint.setTextColor(Ui.PRIMARY)
            launching = true
            hideout.postDelayed({ launch(record = false) }, 1600L)
        }
    }

    /** Visszajelzés a felvétel indulásáról (piros gyűrű, REC, felirat, rezgés), majd indul a játék. */
    private fun announceRecordingAndLaunch() {
        launching = true
        hideout.recording = true
        hint.text = getString(R.string.rec_starting)
        hint.setTextColor(RED)
        haptics.confirm()
        hideout.postDelayed({ launch(record = true) }, 900L)
    }

    private fun launch(record: Boolean) {
        launching = true
        startActivity(Intent(this, GameActivity::class.java).putExtra(GameActivity.EXTRA_RECORD, record))
    }

    private fun refresh() {
        select(speedButtons, settings.speed)
        select(modeButtons, settings.mode)
        select(styleButtons, settings.style)
        soundButton.text = getString(if (settings.sound) R.string.sound_on else R.string.sound_off)
    }

    private fun <T> select(buttons: Map<T, Button>, current: T) {
        for ((value, button) in buttons) {
            button.background = Ui.rounded(this, if (value == current) Ui.BUTTON_SELECTED else Ui.BUTTON)
            button.setTextColor(if (value == current) Ui.BG else Ui.TEXT)
        }
    }

    private companion object {
        const val REQ_CAMERA = 17
        const val DOUBLE_TAP_NANOS = 350_000_000L
        val RED: Int = android.graphics.Color.parseColor("#FF6A5F")
    }
}
