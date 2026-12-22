package hu.catplay

import android.content.Context
import android.view.View
import android.view.ViewGroup

/**
 * Egyetlen gyereket tart, és ha az magasabb lenne a képernyőnél, arányosan lekicsinyíti, így a gazdinak szánt
 * képernyők görgetés nélkül, egy oldalon jelennek meg.
 */
class FitBox(context: Context, child: View) : ViewGroup(context) {
    init {
        setBackgroundColor(Ui.BG)
        // Felül hely a kamerakivágásnak.
        setPadding(0, Ui.dp(context, 26f), 0, Ui.dp(context, 8f))
        addView(child)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        getChildAt(0).measure(
            MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED),
        )
        setMeasuredDimension(w, h)
    }

    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) {
        val child = getChildAt(0)
        val avail = (b - t) - paddingTop - paddingBottom
        val ch = child.measuredHeight
        val scale = if (ch > avail && ch > 0) avail.toFloat() / ch else 1f
        val top = paddingTop + if (ch < avail) (avail - ch) / 2 else 0
        child.layout(0, top, child.measuredWidth, top + ch)
        child.pivotX = child.measuredWidth / 2f
        child.pivotY = 0f
        child.scaleX = scale
        child.scaleY = scale
    }
}
