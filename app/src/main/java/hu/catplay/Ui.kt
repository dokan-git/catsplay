package hu.catplay

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.widget.Button
import android.widget.TextView

/** Apró segédek a kódból épített menüképernyőkhöz. */
object Ui {
    val BG: Int = Color.parseColor("#2F4C54")
    val BUTTON: Int = Color.parseColor("#4B7480")
    val BUTTON_SELECTED: Int = Color.parseColor("#C9A55A")
    val PRIMARY: Int = Color.parseColor("#D08A55")
    val TEXT: Int = Color.parseColor("#F1ECE4")
    val TEXT_DIM: Int = Color.parseColor("#B8C4C6")

    fun dp(context: Context, value: Float): Int =
        (value * context.resources.displayMetrics.density + 0.5f).toInt()

    fun rounded(context: Context, color: Int, radiusDp: Float = 14f) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(context, radiusDp).toFloat()
    }

    fun button(context: Context, label: String, sizeSp: Float, color: Int): Button = Button(context).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(TEXT)
        isAllCaps = false
        stateListAnimator = null
        background = rounded(context, color)
        val h = dp(context, 20f)
        val v = dp(context, 12f)
        setPadding(h, v, h, v)
    }

    /** Kompakt gomb a sűrű menüsorokhoz. */
    fun chipButton(context: Context, label: String, sizeSp: Float): Button = Button(context).apply {
        text = label
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
        setTextColor(TEXT)
        isAllCaps = false
        stateListAnimator = null
        background = rounded(context, BUTTON, 10f)
        minHeight = 0
        minimumHeight = 0
        minWidth = 0
        minimumWidth = 0
        val h = dp(context, 8f)
        val v = dp(context, 7f)
        setPadding(h, v, h, v)
    }

    fun text(context: Context, label: CharSequence, sizeSp: Float, color: Int = TEXT): TextView =
        TextView(context).apply {
            text = label
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setTextColor(color)
        }
}
