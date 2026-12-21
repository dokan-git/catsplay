package hu.catplay

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import hu.catplay.game.PreyKind
import hu.catplay.game.formatPlayTime

/** A játék végén: játékidő, elkapások száma és javaslat a lezárásra. */
class ResultActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val seconds = intent.getFloatExtra(EXTRA_SECONDS, 0f)
        val catches = intent.getIntExtra(EXTRA_CATCHES, 0)
        val touches = intent.getIntExtra(EXTRA_TOUCHES, 0)
        val favorite = PreyKind.entries.getOrNull(intent.getIntExtra(EXTRA_FAVORITE, -1))
        val rec = intent.getStringExtra(EXTRA_REC) ?: ""
        setContentView(buildUi(seconds, catches, touches, favorite, rec))
        SystemUi.hide(window)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) SystemUi.hide(window)
    }

    private fun buildUi(seconds: Float, catches: Int, touches: Int, favorite: PreyKind?, rec: String): ScrollView {
        val pad = Ui.dp(this, 24f)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(pad, pad, pad, pad)
        }
        column.addView(Ui.text(this, getString(R.string.result_title), 36f).apply { gravity = Gravity.CENTER })
        column.addView(
            Ui.text(this, getString(R.string.result_time, formatPlayTime(seconds)), 24f).apply {
                gravity = Gravity.CENTER
            },
            top(20f),
        )
        column.addView(
            Ui.text(this, getString(R.string.result_catches, catches), 24f).apply { gravity = Gravity.CENTER },
            top(6f),
        )
        column.addView(
            Ui.text(this, getString(R.string.result_touches, touches), 18f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER },
            top(4f),
        )
        if (favorite != null && touches >= 5) {
            val name = getString(
                when (favorite) {
                    PreyKind.MOUSE -> R.string.prey_mouse
                    PreyKind.INSECT -> R.string.prey_insect
                    PreyKind.FISH -> R.string.prey_fish
                    PreyKind.BIRD -> R.string.prey_bird
                },
            )
            column.addView(
                Ui.text(this, getString(R.string.result_favorite, name), 18f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER },
                top(2f),
            )
        }
        if (rec.isNotEmpty()) {
            val msg = if (rec == "!") getString(R.string.result_rec_failed) else getString(R.string.result_rec_saved, rec)
            column.addView(
                Ui.text(this, msg, 16f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER },
                top(10f),
            )
        }
        column.addView(
            Ui.text(this, getString(R.string.result_suggestion), 16f, Ui.TEXT_DIM).apply {
                gravity = Gravity.CENTER
                maxWidth = Ui.dp(this@ResultActivity, 560f)
            },
            top(22f),
        )

        val again = Ui.button(this, getString(R.string.result_again), 22f, Ui.PRIMARY)
        again.setOnClickListener {
            startActivity(Intent(this, GameActivity::class.java))
            finish()
        }
        column.addView(again, LinearLayout.LayoutParams(Ui.dp(this, 280f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@ResultActivity, 26f)
        })

        val menu = Ui.button(this, getString(R.string.result_menu), 18f, Ui.BUTTON)
        menu.setOnClickListener { finish() }
        column.addView(menu, LinearLayout.LayoutParams(Ui.dp(this, 280f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@ResultActivity, 12f)
        })

        return ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            isFillViewport = true
            addView(column, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun top(dp: Float) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@ResultActivity, dp)
        }

    companion object {
        const val EXTRA_SECONDS = "seconds"
        const val EXTRA_CATCHES = "catches"
        const val EXTRA_TOUCHES = "touches"
        const val EXTRA_FAVORITE = "favorite"
        const val EXTRA_REC = "rec"
    }
}
