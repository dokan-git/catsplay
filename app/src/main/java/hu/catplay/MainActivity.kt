package hu.catplay

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import hu.catplay.game.Speed

/** Kezdőképernyő: játék indítása, sebesség (lassú/közepes/gyors), hang be/ki. */
class MainActivity : Activity() {

    private lateinit var settings: Settings
    private val speedButtons = LinkedHashMap<Speed, Button>()
    private lateinit var soundButton: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        setContentView(buildUi())
        refresh()
        SystemUi.hide(window)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) SystemUi.hide(window)
    }

    private fun buildUi(): ScrollView {
        val pad = Ui.dp(this, 24f)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
        }

        column.addView(Ui.text(this, getString(R.string.app_name), 44f).apply {
            gravity = Gravity.CENTER
        })
        column.addView(
            Ui.text(this, getString(R.string.tagline), 16f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER },
            matchWidth(topDp = 4f),
        )

        val start = Ui.button(this, getString(R.string.start_game), 24f, Ui.PRIMARY)
        start.setOnClickListener { startActivity(Intent(this, GameActivity::class.java)) }
        column.addView(start, LinearLayout.LayoutParams(Ui.dp(this, 320f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@MainActivity, 24f)
        })

        column.addView(
            Ui.text(this, getString(R.string.speed_label), 16f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER },
            matchWidth(topDp = 20f),
        )
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((speed, label) in listOf(
            Speed.SLOW to R.string.speed_slow,
            Speed.MEDIUM to R.string.speed_medium,
            Speed.FAST to R.string.speed_fast,
        )) {
            val b = Ui.button(this, getString(label), 18f, Ui.BUTTON)
            b.setOnClickListener {
                settings.speed = speed
                refresh()
            }
            speedButtons[speed] = b
            row.addView(b, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = Ui.dp(this@MainActivity, 4f)
                marginEnd = Ui.dp(this@MainActivity, 4f)
            })
        }
        column.addView(row, LinearLayout.LayoutParams(Ui.dp(this, 420f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@MainActivity, 6f)
        })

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
            matchWidth(topDp = 24f),
        )

        return ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            isFillViewport = true
            addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun matchWidth(topDp: Float) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@MainActivity, topDp)
        }

    private fun refresh() {
        val current = settings.speed
        for ((speed, button) in speedButtons) {
            button.background = Ui.rounded(this, if (speed == current) Ui.BUTTON_SELECTED else Ui.BUTTON)
            button.setTextColor(if (speed == current) Ui.BG else Ui.TEXT)
        }
        soundButton.text = getString(if (settings.sound) R.string.sound_on else R.string.sound_off)
    }
}
