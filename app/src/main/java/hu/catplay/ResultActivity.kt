package hu.catplay

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import hu.catplay.game.PlayStyle
import hu.catplay.game.PreyKind
import hu.catplay.game.formatPlayTime

/** A játék végén: játékidő, elkapások száma és javaslat a lezárásra. */
class ResultActivity : Activity() {

    private var isTest = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val seconds = intent.getFloatExtra(EXTRA_SECONDS, 0f)
        val catches = intent.getIntExtra(EXTRA_CATCHES, 0)
        val touches = intent.getIntExtra(EXTRA_TOUCHES, 0)
        val favorite = PreyKind.entries.getOrNull(intent.getIntExtra(EXTRA_FAVORITE, -1))
        val rec = intent.getStringExtra(EXTRA_REC) ?: ""
        val profile = intent.getStringExtra(EXTRA_PROFILE) ?: ""
        val styleNow = PlayStyle.entries.getOrNull(intent.getIntExtra(EXTRA_STYLE, 0))
        val tv = styleNow == PlayStyle.TV
        isTest = styleNow == PlayStyle.TEST
        setContentView(buildUi(seconds, catches, touches, favorite, rec, profile, tv))
        SystemUi.hide(window)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) SystemUi.hide(window)
    }

    private fun buildUi(
        seconds: Float,
        catches: Int,
        touches: Int,
        favorite: PreyKind?,
        rec: String,
        profile: String,
        tv: Boolean,
    ): ScrollView {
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
        if (profile.isNotEmpty()) {
            column.addView(
                Ui.text(this, getString(R.string.result_profile, profile), 16f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER },
                top(2f),
            )
        }
        if (tv) {
            // Cica-TV: a préda nem fogható el, a támadás (érintés) a jel.
            column.addView(
                Ui.text(this, getString(R.string.result_attacks, touches), 24f).apply { gravity = Gravity.CENTER },
                top(6f),
            )
        } else {
            column.addView(
                Ui.text(this, getString(R.string.result_catches, catches), 24f).apply { gravity = Gravity.CENTER },
                top(6f),
            )
            column.addView(
                Ui.text(this, getString(R.string.result_touches, touches), 18f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER },
                top(4f),
            )
        }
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
            val msg = when {
                rec == "!" -> getString(R.string.result_rec_failed)
                rec.startsWith("!") -> getString(R.string.result_rec_failed_why, rec.substring(1))
                else -> getString(R.string.result_rec_saved, rec)
            }
            column.addView(
                Ui.text(this, msg, 16f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER },
                top(10f),
            )
        }
        if (isTest) addTestTable(column)
        if (LastSession.segments.isNotEmpty() && !LastSession.rated) addRating(column)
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

        val stats = Ui.button(this, getString(R.string.result_stats), 16f, Ui.BUTTON)
        stats.setOnClickListener { startActivity(Intent(this, StatsActivity::class.java)) }
        column.addView(stats, LinearLayout.LayoutParams(Ui.dp(this, 280f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@ResultActivity, 12f)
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

    /** Teszt mód: fajtánként a látott idő, érintés, elkapás és átlagos reakcióidő; a legjobb érintési arányú kiemelve. */
    private fun addTestTable(column: LinearLayout) {
        val secs = DoubleArray(PreyKind.entries.size)
        val touches = IntArray(secs.size)
        val catches = IntArray(secs.size)
        val rSum = DoubleArray(secs.size)
        val rCnt = IntArray(secs.size)
        for (seg in LastSession.segments) {
            val o = seg.obs
            for (k in secs.indices) {
                secs[k] += o.exposure[k].sum()
                touches[k] += o.touches[k].sum()
                catches[k] += o.catches[k]
                rSum[k] += o.reactionSum[k]
                rCnt[k] += o.reactionCount[k]
            }
        }
        column.addView(Ui.text(this, getString(R.string.test_title), 18f).apply { gravity = Gravity.CENTER }, top(16f))
        val rate = DoubleArray(secs.size) { if (secs[it] >= 10.0) touches[it] / (secs[it] / 60.0) else -1.0 }
        val best = rate.indices.maxByOrNull { rate[it] }?.takeIf { rate[it] > 0.0 }
        for (kind in PreyKind.entries) {
            val k = kind.ordinal
            val name = getString(
                when (kind) {
                    PreyKind.MOUSE -> R.string.prey_mouse
                    PreyKind.INSECT -> R.string.prey_insect
                    PreyKind.FISH -> R.string.prey_fish
                    PreyKind.BIRD -> R.string.prey_bird
                },
            )
            val react = if (rCnt[k] > 0) String.format(java.util.Locale.ROOT, "%.1f mp", rSum[k] / rCnt[k]) else "–"
            val line = "$name: ${secs[k].toInt()} mp · ${touches[k]} érintés · ${catches[k]} elkapás · reakció $react" +
                if (k == best) "  ★" else ""
            column.addView(
                Ui.text(this, line, 15f, if (k == best) Ui.BUTTON_SELECTED else Ui.TEXT_DIM).apply { gravity = Gravity.CENTER },
                top(3f),
            )
        }
    }

    /** A gazdi értékelése: lekötötte-e a cicát (érintés nélkül is) – ebből tanul a profil. */
    private fun addRating(column: LinearLayout) {
        column.addView(
            Ui.text(this, getString(R.string.rating_q), 16f).apply { gravity = Gravity.CENTER },
            top(16f),
        )
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val thanks = Ui.text(this, "", 14f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER }
        val labels = listOf(R.string.rating_1, R.string.rating_2, R.string.rating_3)
        for ((i, label) in labels.withIndex()) {
            val b = Ui.chipButton(this, getString(label), 15f)
            b.setOnClickListener {
                if (LastSession.rated) return@setOnClickListener
                LastSession.rated = true
                applyRating(i + 1)
                for (k in 0 until row.childCount) {
                    val c = row.getChildAt(k)
                    c.isEnabled = false
                    c.alpha = if (k == i) 1f else 0.4f
                }
                b.background = Ui.rounded(this, Ui.BUTTON_SELECTED, 10f)
                b.setTextColor(Ui.BG)
                thanks.text = getString(R.string.rating_thanks)
            }
            row.addView(b, LinearLayout.LayoutParams(Ui.dp(this, 96f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = Ui.dp(this@ResultActivity, 4f)
                marginEnd = Ui.dp(this@ResultActivity, 4f)
            })
        }
        column.addView(row, top(6f))
        column.addView(thanks, top(4f))
    }

    private fun applyRating(rating: Int) {
        val store = ProfileStore(this)
        val seen = HashSet<String>()
        for (seg in LastSession.segments) {
            val model = store.model(seg.profileId)
            model.addRating(rating, seg.obs)
            if (seen.add(seg.profileId)) model.setLastRating(rating)
            store.saveModel(seg.profileId)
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
        const val EXTRA_PROFILE = "profile"
        const val EXTRA_STYLE = "style"
    }
}
