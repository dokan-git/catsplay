package hu.catplay

import android.app.Activity
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView

/** Az emberi menü: alulról vagy jobb oldalról csúszik be, néhány másodperc tétlenség után becsukódik. */
class HumanMenu(
    private val activity: Activity,
    root: FrameLayout,
    private val fromBottom: Boolean,
    private val fill: (LinearLayout) -> Unit,
) {
    var isOpen = false
        private set

    private val scrim = View(activity).apply {
        setBackgroundColor(android.graphics.Color.argb(90, 0, 0, 0))
        visibility = View.GONE
        isClickable = true
        setOnClickListener { close() }
    }
    private val body = LinearLayout(activity).apply {
        orientation = LinearLayout.VERTICAL
        val p = Ui.dp(activity, 14f)
        setPadding(p, p, p, p)
    }
    private val panel = ScrollView(activity).apply {
        setBackgroundColor(Ui.BG)
        visibility = View.GONE
        isClickable = true
        addView(body)
    }
    private val autoClose = Runnable { close() }

    init {
        root.addView(scrim, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(
            panel,
            if (fromBottom) {
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM)
            } else {
                FrameLayout.LayoutParams(Ui.dp(activity, 270f), ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END)
            },
        )
    }

    private val distance: Float get() = Ui.dp(activity, if (fromBottom) 420f else 270f).toFloat()

    fun open() {
        if (isOpen) return
        isOpen = true
        refresh()
        scrim.visibility = View.VISIBLE
        panel.visibility = View.VISIBLE
        if (fromBottom) panel.translationY = distance else panel.translationX = distance
        panel.animate().translationX(0f).translationY(0f).setDuration(180L).withEndAction(null).start()
        keepOpen()
    }

    fun close() {
        if (!isOpen) return
        isOpen = false
        panel.removeCallbacks(autoClose)
        scrim.visibility = View.GONE
        val a = panel.animate().setDuration(160L)
        if (fromBottom) a.translationY(distance) else a.translationX(distance)
        a.withEndAction { if (!isOpen) panel.visibility = View.GONE }.start()
    }

    fun refresh() {
        if (!isOpen) return
        body.removeAllViews()
        fill(body)
    }

    /** Minden érintés újraindítja az automatikus becsukás óráját. */
    fun keepOpen() {
        panel.removeCallbacks(autoClose)
        panel.postDelayed(autoClose, AUTOCLOSE_MS)
    }

    private companion object {
        const val AUTOCLOSE_MS = 8000L
    }
}

/**
 * 4 gyors koppintás ugyanarra a helyre (egy ujjal, 1,4 mp-en belül). A helyhez kötés azért kell, hogy a
 * préda után kapkodó mancs ne nyissa meg véletlenül a menüt.
 */
class QuadTap {
    private var count = 0
    private var firstTime = 0L
    private var x = 0f
    private var y = 0f

    fun feed(ev: MotionEvent, radius: Float): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_POINTER_DOWN) {
            count = 0
            return false
        }
        if (ev.actionMasked != MotionEvent.ACTION_DOWN) return false
        val near = Math.hypot((ev.x - x).toDouble(), (ev.y - y).toDouble()) <= radius
        if (count == 0 || !near || ev.eventTime - firstTime > WINDOW_MS) {
            count = 1
            firstTime = ev.eventTime
            x = ev.x
            y = ev.y
            return false
        }
        count++
        if (count < 4) return false
        count = 0
        return true
    }

    private companion object {
        const val WINDOW_MS = 1400L
    }
}
