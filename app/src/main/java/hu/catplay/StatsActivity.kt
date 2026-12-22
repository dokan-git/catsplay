package hu.catplay

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import hu.catplay.game.CatModel
import hu.catplay.game.MoveClass
import hu.catplay.game.PlayStyle
import hu.catplay.game.PreyKind
import hu.catplay.game.formatPlayTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Statisztika cicánként: lekötött idő, elkapott préda, reakcióidő, kedvenc préda és mozgás, napszak, előzmények.
 * A számok egyszerű mérések; a "mit szeret" jellegű sorok csak elegendő adat után jelennek meg.
 */
class StatsActivity : Activity() {

    private lateinit var store: ProfileStore
    private lateinit var content: LinearLayout
    private lateinit var picker: LinearLayout
    private var shown = CatProfile.DEFAULT_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ProfileStore(this)
        shown = store.activeId
        val pad = Ui.dp(this, 16f)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        val head = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        head.addView(Ui.text(this, getString(R.string.stats_title), 26f), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val back = Ui.chipButton(this, getString(R.string.stats_back), 14f)
        back.setOnClickListener { finish() }
        head.addView(back)
        column.addView(head)

        picker = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        column.addView(
            HorizontalScrollView(this).apply {
                isHorizontalScrollBarEnabled = false
                addView(picker)
            },
        )
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.addView(content)
        setContentView(
            ScrollView(this).apply {
                setBackgroundColor(Ui.BG)
                addView(column)
            },
        )
        render()
        SystemUi.hide(window)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) SystemUi.hide(window)
    }

    private fun render() {
        picker.removeAllViews()
        for (p in store.all()) {
            picker.addView(ProfileUi.chip(this, store, p, p.id == shown, 40f, onClick = {
                shown = p.id
                render()
            }))
        }
        content.removeAllViews()
        val model = store.model(shown)
        val seconds = model.history.sumOf { it.seconds.toDouble() }.toFloat()
        val hist = model.history

        if (model.sessionCount == 0 && hist.isEmpty()) {
            content.addView(line("Még nincs adat ennél a profilnál – játssz egy menetet.", dim = true), top(12f))
            return
        }

        content.addView(heading("Összesítés"), top(10f))
        content.addView(line("Játékidő (utolsó ${hist.size} menet): ${formatPlayTime(seconds)}"))
        content.addView(line("Menetek: ${model.sessionCount}"))
        val tvCount = hist.count { it.style == PlayStyle.TV }
        content.addView(line("Elkapott préda: ${model.totalCatches} · érintés/támadás: ${model.totalTouches}"))
        model.catchRate()?.let { content.addView(line("Érintésből elkapás: ${(it * 100).toInt()}%")) }
        model.averageReaction()?.let { content.addView(line("Átlagos reakcióidő: ${"%.1f".format(Locale.ROOT, it)} mp")) }
        if (tvCount > 0) content.addView(line("Cica-TV menetek: $tvCount (a lekötöttséget az értékelésed jelzi)", dim = true))

        content.addView(heading("Mi köti le?"), top(12f))
        val kinds = PreyKind.entries.filter { model.secondsOf(it) > 0.0 }
        if (kinds.isEmpty()) {
            content.addView(line("Még kevés az adat.", dim = true))
        } else {
            val max = kinds.maxOf { model.interest(it) }.coerceAtLeast(0.0001)
            for (k in kinds.sortedByDescending { model.interest(it) }) {
                content.addView(bar(kindName(k), (model.interest(k) / max).toFloat(), "${"%.1f".format(Locale.ROOT, model.interest(k))} /perc"), top(4f))
            }
        }
        model.favoriteKind()?.let { content.addView(line("Kedvenc préda: ${kindName(it)}"), top(6f)) }
        model.favoriteMove()?.let { content.addView(line("Leginkább ez a mozgás kapja el: ${moveName(it)}")) }
        val h = model.bestHour()
        if (h >= 0) content.addView(line("Legaktívabb napszak: $h–${(h + 1) % 24} óra"))
        if (model.speedAdjust != 1f) {
            content.addView(line("A program a tempót ${"%.0f".format(Locale.ROOT, model.speedAdjust * 100)}%-ra hangolta ehhez a cicához", dim = true))
        }

        if (hist.isNotEmpty()) {
            content.addView(heading("Utolsó menetek"), top(12f))
            val fmt = SimpleDateFormat("MM.dd. HH:mm", Locale.ROOT)
            for (r in hist.takeLast(8).reversed()) {
                val mode = when (r.style) {
                    PlayStyle.HUNT -> "Vadászat"
                    PlayStyle.HIDE -> "Bújócska"
                    PlayStyle.TV -> "Cica-TV"
                    PlayStyle.TEST -> "Teszt"
                }
                val rating = when (r.rating) {
                    1 -> " · alig kötötte le"
                    2 -> " · közepesen"
                    3 -> " · nagyon lekötötte"
                    else -> ""
                }
                content.addView(
                    line("${fmt.format(Date(r.timestamp))} · $mode · ${formatPlayTime(r.seconds)} · ${r.catches} elkapás / ${r.touches} érintés$rating", dim = true),
                )
            }
        }
    }

    private fun kindName(k: PreyKind) = getString(
        when (k) {
            PreyKind.MOUSE -> R.string.prey_mouse
            PreyKind.INSECT -> R.string.prey_insect
            PreyKind.FISH -> R.string.prey_fish
            PreyKind.BIRD -> R.string.prey_bird
        },
    )

    private fun moveName(c: MoveClass) = when (c) {
        MoveClass.RUN -> "futás"
        MoveClass.FLEE -> "menekülés"
        MoveClass.STILL -> "megállás, rezgés"
        MoveClass.SNEAK -> "settenkedés, kukucskálás"
    }

    private fun heading(s: String): TextView = Ui.text(this, s, 17f, Ui.BUTTON_SELECTED)

    private fun line(s: String, dim: Boolean = false): TextView =
        Ui.text(this, s, 14f, if (dim) Ui.TEXT_DIM else Ui.TEXT).apply { setPadding(0, Ui.dp(this@StatsActivity, 2f), 0, 0) }

    /** Egy vízszintes sáv: felirat, kitöltött arány, érték. */
    private fun bar(label: String, frac: Float, value: String): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        row.addView(Ui.text(this, label, 14f), LinearLayout.LayoutParams(Ui.dp(this, 70f), ViewGroup.LayoutParams.WRAP_CONTENT))
        val track = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = Ui.rounded(this@StatsActivity, Ui.BUTTON, 5f)
        }
        val f = frac.coerceIn(0.03f, 1f)
        val fill = View(this).apply { background = Ui.rounded(this@StatsActivity, Ui.BUTTON_SELECTED, 5f) }
        track.addView(fill, LinearLayout.LayoutParams(0, Ui.dp(this, 14f), f))
        track.addView(View(this), LinearLayout.LayoutParams(0, Ui.dp(this, 14f), 1f - f + 0.0001f))
        row.addView(track, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(Ui.text(this, value, 12f, Ui.TEXT_DIM).apply { gravity = Gravity.END }, LinearLayout.LayoutParams(Ui.dp(this, 80f), ViewGroup.LayoutParams.WRAP_CONTENT))
        return row
    }

    private fun top(dp: Float) =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@StatsActivity, dp)
        }
}
