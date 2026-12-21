package hu.catplay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View

/**
 * Az indítógomb: egy rejtekhely (földdomb barlangnyílással), amelyből két szem les ki.
 * Egy koppintás elindítja a játékot, két gyors koppintás felvétellel indítja; a felvételt
 * pulzáló piros gyűrű és REC-pont jelzi ([recording]).
 */
@SuppressLint("ViewConstructor")
class HideoutButton(context: Context) : View(context) {

    /** Igaz, ha a felvétel indulását kell jelezni. */
    var recording: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private fun fill(hex: String) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(hex) }

    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 0, 0, 0) }
    private val moundDark = fill("#5E7A3A")
    private val moundLight = fill("#7C9A4A")
    private val hole = fill("#14231F")
    private val holeInner = fill("#0B1512")
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#B9A27A")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val tuft = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9DBB62")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val eye = fill("#FFE9A3")
    private val pupil = fill("#101010")
    private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F1ECE4")
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val recRing = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val recDot = fill("#E5413A")

    private val path = Path()
    private val oval = RectF()

    init {
        isClickable = true
        isFocusable = true
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val now = System.currentTimeMillis()
        val press = if (isPressed) 1.25f else 1f

        // árnyék és domb
        oval.set(w * 0.03f, h * 0.70f, w * 0.97f, h * 0.99f)
        canvas.drawOval(oval, shadow)
        path.reset()
        path.moveTo(w * 0.04f, h * 0.90f)
        path.cubicTo(w * 0.08f, h * 0.10f, w * 0.92f, h * 0.10f, w * 0.96f, h * 0.90f)
        path.close()
        canvas.drawPath(path, moundDark)
        path.reset()
        path.moveTo(w * 0.12f, h * 0.55f)
        path.cubicTo(w * 0.22f, h * 0.16f, w * 0.78f, h * 0.16f, w * 0.88f, h * 0.55f)
        path.cubicTo(w * 0.70f, h * 0.30f, w * 0.30f, h * 0.30f, w * 0.12f, h * 0.55f)
        path.close()
        canvas.drawPath(path, moundLight)

        // barlangnyílás
        path.reset()
        path.moveTo(w * 0.30f, h * 0.90f)
        path.cubicTo(w * 0.30f, h * 0.42f, w * 0.70f, h * 0.42f, w * 0.70f, h * 0.90f)
        path.close()
        canvas.drawPath(path, hole)
        path.reset()
        path.moveTo(w * 0.36f, h * 0.90f)
        path.cubicTo(w * 0.36f, h * 0.55f, w * 0.64f, h * 0.55f, w * 0.64f, h * 0.90f)
        path.close()
        canvas.drawPath(path, holeInner)
        rim.strokeWidth = h * 0.03f
        path.reset()
        path.moveTo(w * 0.30f, h * 0.90f)
        path.cubicTo(w * 0.30f, h * 0.42f, w * 0.70f, h * 0.42f, w * 0.70f, h * 0.90f)
        canvas.drawPath(path, rim)

        // fűcsomók
        tuft.strokeWidth = h * 0.018f
        for (i in 0 until 5) {
            val tx = w * (0.10f + 0.20f * i)
            val ty = h * 0.88f
            canvas.drawLine(tx, ty, tx - w * 0.015f, ty - h * 0.07f, tuft)
            canvas.drawLine(tx, ty, tx + w * 0.012f, ty - h * 0.09f, tuft)
            canvas.drawLine(tx, ty, tx + w * 0.03f, ty - h * 0.06f, tuft)
        }

        // a nyílásból kilesve két szem; időnként pislog
        val blink = (now % 4000L) < 140L
        val er = h * 0.045f * press
        val ey = h * 0.74f
        for (dx in floatArrayOf(-0.065f, 0.065f)) {
            val ex = w * (0.5f + dx)
            if (blink) {
                canvas.drawLine(ex - er, ey, ex + er, ey, rim)
            } else {
                canvas.drawCircle(ex, ey, er, eye)
                canvas.drawCircle(ex + er * 0.15f, ey, er * 0.5f, pupil)
            }
        }

        // felirat a dombon
        label.textSize = h * 0.13f
        canvas.drawText("INDÍTÁS", w * 0.5f, h * 0.40f, label)

        if (recording) {
            val pulse = 0.5f + 0.5f * kotlin.math.sin(now / 160.0).toFloat()
            recRing.strokeWidth = h * 0.025f
            recRing.color = Color.argb((120 + 120 * pulse).toInt(), 229, 65, 58)
            oval.set(w * 0.01f, h * 0.02f, w * 0.99f, h * 0.99f)
            canvas.drawRoundRect(oval, h * 0.12f, h * 0.12f, recRing)
            canvas.drawCircle(w * 0.90f, h * 0.12f, h * (0.045f + 0.012f * pulse), recDot)
            label.textSize = h * 0.08f
            canvas.drawText("REC", w * 0.90f, h * 0.27f, label)
        }

        // villogó szemek / REC pulzálás miatt folyamatos frissítés
        postInvalidateDelayed(if (recording) 40L else 100L)
    }
}
