package hu.catplay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import hu.catplay.game.GameConfig
import hu.catplay.game.Mouse
import hu.catplay.game.MouseState
import kotlin.math.sin

/**
 * A játéktér rajzolása Canvasszal: nyugodt, sötét kékeszöld háttér és egy felülnézeti egér.
 * Csak olvassa a [Mouse] állapotát; játéklogikát nem tartalmaz. Nincs villogás: minden átmenet lágy.
 */
class GameRenderer(private val cfg: GameConfig) {

    private var width = 0f
    private var height = 0f
    private val background = Paint()

    private fun fill(hex: String) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(hex) }

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 0, 0, 0) }
    private val bodyPaint = fill("#B9B0A6")
    private val backPaint = fill("#CDC4B9")
    private val headPaint = fill("#C4BBB1")
    private val legPaint = fill("#A39A91")
    private val earInnerPaint = fill("#E0AEB0")
    private val eyePaint = fill("#1C1C1C")
    private val nosePaint = fill("#E58F95")
    private val tailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#D2A9A6")
        style = Paint.Style.STROKE
        strokeWidth = 0.05f
        strokeCap = Paint.Cap.ROUND
    }
    private val whiskerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 232, 226, 218)
        style = Paint.Style.STROKE
        strokeWidth = 0.012f
        strokeCap = Paint.Cap.ROUND
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    private val path = Path()
    private val oval = RectF()
    private val layerBounds = RectF(-1.3f, -0.7f, 1.0f, 0.7f)

    fun onSize(w: Int, h: Int) {
        width = w.toFloat()
        height = h.toFloat()
        // Nagyon finom, statikus vignetta; a kontraszt az egér és a háttér között marad.
        background.shader = RadialGradient(
            width / 2f, height / 2f, maxOf(width, height) * 0.7f,
            Color.parseColor("#35565E"), Color.parseColor("#294249"), Shader.TileMode.CLAMP,
        )
    }

    fun draw(canvas: Canvas, mouse: Mouse) {
        canvas.drawRect(0f, 0f, width, height, background)
        if (mouse.state == MouseState.CAUGHT) drawRing(canvas, mouse)
        if (!mouse.visible) return
        val alpha = mouse.alpha
        if (alpha <= 0.01f) return

        val unit = cfg.bodyLength * mouse.fieldScale * mouse.drawScale
        val wobble = if (mouse.state == MouseState.PAUSE) sin(mouse.tailPhase * 2.2f) * 3f else 0f
        canvas.save()
        canvas.translate(mouse.x, mouse.y)
        canvas.rotate(Math.toDegrees(mouse.heading.toDouble()).toFloat() + wobble)
        canvas.scale(unit, unit)
        val layered = alpha < 0.99f
        if (layered) canvas.saveLayerAlpha(layerBounds, (alpha * 255f).toInt())
        drawMouse(canvas, mouse)
        if (layered) canvas.restore()
        canvas.restore()
    }

    /** Lágy, halvány gyűrű az elkapás helyén. */
    private fun drawRing(canvas: Canvas, mouse: Mouse) {
        val p = mouse.caughtProgress
        val s = mouse.fieldScale
        ringPaint.strokeWidth = 0.012f * s
        ringPaint.color = Color.argb(((1f - p) * 90f).toInt(), 241, 236, 228)
        canvas.drawCircle(mouse.caughtX, mouse.caughtY, cfg.hitRadius * s * (0.5f + 0.9f * p), ringPaint)
    }

    /** Az egér rajza a saját koordináta-rendszerében: orr +x felé, 1 egység = törzshossz. */
    private fun drawMouse(canvas: Canvas, mouse: Mouse) {
        val g = sin(mouse.gaitPhase)
        val sway = sin(mouse.tailPhase) * 0.12f
        val sniff = if (mouse.state == MouseState.PAUSE) sin(mouse.tailPhase * 6f) * 0.02f else 0f

        // árnyék
        oval.set(-0.42f, -0.22f, 0.60f, 0.30f)
        canvas.drawOval(oval, shadowPaint)

        // farok
        path.reset()
        path.moveTo(-0.36f, 0f)
        path.cubicTo(-0.60f, 0.10f + sway, -0.80f, -0.12f - sway, -1.05f, sway * 0.8f)
        canvas.drawPath(path, tailPaint)

        // lábak (átlósan váltakozva)
        drawLeg(canvas, 0.20f + g * 0.07f, -0.22f)
        drawLeg(canvas, 0.20f - g * 0.07f, 0.22f)
        drawLeg(canvas, -0.18f - g * 0.07f, -0.23f)
        drawLeg(canvas, -0.18f + g * 0.07f, 0.23f)

        // törzs és hát
        oval.set(-0.42f, -0.23f, 0.30f, 0.23f)
        canvas.drawOval(oval, bodyPaint)
        oval.set(-0.34f, -0.12f, 0.22f, 0.12f)
        canvas.drawOval(oval, backPaint)

        // fülek
        canvas.drawCircle(0.14f, -0.20f, 0.095f, bodyPaint)
        canvas.drawCircle(0.14f, 0.20f, 0.095f, bodyPaint)
        canvas.drawCircle(0.14f, -0.20f, 0.06f, earInnerPaint)
        canvas.drawCircle(0.14f, 0.20f, 0.06f, earInnerPaint)

        // fej
        path.reset()
        path.moveTo(0.12f, -0.15f)
        path.quadTo(0.38f, -0.16f, 0.56f, 0f)
        path.quadTo(0.38f, 0.16f, 0.12f, 0.15f)
        path.close()
        canvas.drawPath(path, headPaint)

        // szemek, orr, bajusz
        canvas.drawCircle(0.31f, -0.075f, 0.028f, eyePaint)
        canvas.drawCircle(0.31f, 0.075f, 0.028f, eyePaint)
        canvas.drawCircle(0.56f, 0f, 0.035f, nosePaint)
        for (side in intArrayOf(-1, 1)) {
            val sd = side.toFloat()
            canvas.drawLine(0.47f, 0.03f * sd, 0.62f, (0.12f + sniff) * sd, whiskerPaint)
            canvas.drawLine(0.47f, 0.02f * sd, 0.64f, (0.05f + sniff) * sd, whiskerPaint)
            canvas.drawLine(0.47f, 0.01f * sd, 0.62f, (-0.02f - sniff) * sd, whiskerPaint)
        }
    }

    private fun drawLeg(canvas: Canvas, cx: Float, cy: Float) {
        oval.set(cx - 0.09f, cy - 0.05f, cx + 0.09f, cy + 0.05f)
        canvas.drawOval(oval, legPaint)
    }
}
