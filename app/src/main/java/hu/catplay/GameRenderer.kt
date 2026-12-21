package hu.catplay

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import hu.catplay.game.Cover
import hu.catplay.game.Prey
import hu.catplay.game.PreyKind
import hu.catplay.game.PreyState
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * A játéktér rajzolása Canvasszal. Csak olvassa a [Prey] állapotát; játéklogikát nem tartalmaz.
 *
 * Színek: a macska a kék–sárga tartományban lát jól (a vöröset nem különbözteti meg a zölddel),
 * ezért a préda és a háttér fényességben és árnyalatban is elüt egymástól. Fajtánként más a
 * háttér, a váltás lassú átúsztatással történik (nincs villanás).
 */
class GameRenderer {

    private class Theme(val center: Int, val edge: Int)

    private val themes = mapOf(
        PreyKind.MOUSE to Theme(Color.parseColor("#35565E"), Color.parseColor("#294249")),
        PreyKind.INSECT to Theme(Color.parseColor("#5A4C34"), Color.parseColor("#3E3524")),
        PreyKind.FISH to Theme(Color.parseColor("#1F5C8E"), Color.parseColor("#143F66")),
    )

    private var width = 0f
    private var height = 0f
    private val background = Paint()
    private var fromCenter = themes.getValue(PreyKind.MOUSE).center
    private var fromEdge = themes.getValue(PreyKind.MOUSE).edge
    private var target = themes.getValue(PreyKind.MOUSE)
    private var fade = 1f
    private var lastNanos = 0L

    private fun fill(hex: String) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(hex) }
    private fun stroke(hex: String, w: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor(hex)
        style = Paint.Style.STROKE
        strokeWidth = w
        strokeCap = Paint.Cap.ROUND
    }

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 0, 0, 0) }

    // egér
    private val furPaint = fill("#C9A66B")
    private val furBack = fill("#DCC089")
    private val furHead = fill("#D3B27A")
    private val furLeg = fill("#A98550")
    private val earInner = fill("#E0AEB0")
    private val eyePaint = fill("#1C1C1C")
    private val nosePaint = fill("#E58F95")
    private val tailPaint = stroke("#D8A6A0", 0.05f)
    private val whiskerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(190, 240, 232, 220)
        style = Paint.Style.STROKE
        strokeWidth = 0.012f
        strokeCap = Paint.Cap.ROUND
    }

    // rovar
    private val shellPaint = fill("#5FD3E8")
    private val shellLine = stroke("#1E6F86", 0.035f)
    private val shellGloss = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(120, 200, 245, 252) }
    private val bugHead = fill("#12303A")
    private val bugEye = fill("#E9FBFF")
    private val bugLeg = stroke("#CFEFF5", 0.045f)
    private val bugAntenna = stroke("#CFEFF5", 0.02f)

    // hal
    private val fishBody = fill("#F2B134")
    private val fishBelly = fill("#F8D27A")
    private val fishFin = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 224, 138, 30) }
    private val fishStripe = stroke("#C9781A", 0.03f)
    private val fishEyeWhite = fill("#F4F8FA")
    private val fishPupil = fill("#101820")

    // takarás
    private val leafPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bumpPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(45, 255, 250, 230) }
    private val leafColors = intArrayOf(
        Color.parseColor("#8A9A3F"), Color.parseColor("#A5A83F"),
        Color.parseColor("#6F8A3A"), Color.parseColor("#B8A640"),
    )
    private val padColors = intArrayOf(
        Color.parseColor("#2F8F6B"), Color.parseColor("#3FA37C"), Color.parseColor("#246F58"),
    )

    // érintési hullám
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private class Ripple(val x: Float, val y: Float, val t0: Long)
    private val ripples = ArrayList<Ripple>()

    private val path = Path()
    private val oval = RectF()
    private val layerBounds = RectF(-1.3f, -0.7f, 1.0f, 0.7f)

    fun onSize(w: Int, h: Int) {
        width = w.toFloat()
        height = h.toFloat()
        rebuildBackground(1f)
    }

    /** Minden érintésre lágy hullám jelenik meg (a macska azonnali visszajelzést kap). */
    fun addRipple(x: Float, y: Float) {
        if (ripples.size > 12) ripples.removeAt(0)
        ripples.add(Ripple(x, y, System.nanoTime()))
    }

    fun draw(canvas: Canvas, prey: Prey) {
        val now = System.nanoTime()
        val dt = if (lastNanos == 0L) 0f else ((now - lastNanos) / 1e9f).coerceIn(0f, 0.1f)
        lastNanos = now
        updateTheme(prey.themeKind, dt)

        canvas.drawRect(0f, 0f, width, height, background)
        drawRipples(canvas, now, prey.fieldScale)
        if (prey.state == PreyState.CAUGHT) drawCaughtRing(canvas, prey)
        drawPrey(canvas, prey)
        for (c in prey.covers) drawCover(canvas, c, prey)
    }

    // ------------------------------------------------------------------ háttér

    private fun lerpColor(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1f - t) + ((b shr shift) and 0xFF) * t).toInt()
        return Color.argb(255, ch(16), ch(8), ch(0))
    }

    private fun updateTheme(kind: PreyKind, dt: Float) {
        val wanted = themes.getValue(kind)
        if (wanted !== target) {
            fromCenter = lerpColor(fromCenter, target.center, fade)
            fromEdge = lerpColor(fromEdge, target.edge, fade)
            target = wanted
            fade = 0f
        }
        if (fade < 1f) {
            fade = (fade + dt / 1.5f).coerceAtMost(1f)
            rebuildBackground(fade)
        }
    }

    private fun rebuildBackground(t: Float) {
        if (width <= 0f) return
        // Nagyon finom, statikus vignetta; a kontraszt a préda és a háttér között marad.
        background.shader = RadialGradient(
            width / 2f, height / 2f, maxOf(width, height) * 0.7f,
            lerpColor(fromCenter, target.center, t), lerpColor(fromEdge, target.edge, t), Shader.TileMode.CLAMP,
        )
    }

    private fun drawRipples(canvas: Canvas, now: Long, scale: Float) {
        val it = ripples.iterator()
        while (it.hasNext()) {
            val r = it.next()
            val a = (now - r.t0) / 1e9f / 0.7f
            if (a >= 1f) {
                it.remove()
                continue
            }
            ringPaint.strokeWidth = 0.008f * scale
            ringPaint.color = Color.argb(((1f - a) * 80f).toInt(), 230, 240, 245)
            canvas.drawCircle(r.x, r.y, scale * (0.04f + 0.10f * a), ringPaint)
        }
    }

    /** Lágy, halvány gyűrű az elkapás helyén. */
    private fun drawCaughtRing(canvas: Canvas, prey: Prey) {
        val p = prey.caughtProgress
        ringPaint.strokeWidth = 0.012f * prey.fieldScale
        ringPaint.color = Color.argb(((1f - p) * 90f).toInt(), 241, 236, 228)
        canvas.drawCircle(prey.caughtX, prey.caughtY, prey.hitRadiusPx * (0.5f + 0.9f * p), ringPaint)
    }

    // ------------------------------------------------------------------ préda

    private fun drawPrey(canvas: Canvas, prey: Prey) {
        if (!prey.visible) return
        val alpha = prey.alpha
        if (alpha <= 0.01f) return

        val unit = prey.bodyLengthPx * prey.drawScale
        var angle = Math.toDegrees(prey.heading.toDouble()).toFloat()
        if (prey.state == PreyState.PAUSE) angle += sin(prey.tailPhase * 2.2f) * 3f
        if (prey.state == PreyState.PEEK) angle += sin(prey.tailPhase * 3f) * 4f
        if (prey.state == PreyState.CAUGHT) angle += sin(prey.stateTime * 45f) * 10f * (1f - prey.caughtProgress)
        canvas.save()
        canvas.translate(prey.x, prey.y)
        canvas.rotate(angle)
        canvas.scale(unit, unit)
        val layered = alpha < 0.99f
        if (layered) canvas.saveLayerAlpha(layerBounds, (alpha * 255f).toInt())
        when (prey.kind) {
            PreyKind.MOUSE -> drawMouse(canvas, prey)
            PreyKind.INSECT -> drawInsect(canvas, prey)
            PreyKind.FISH -> drawFish(canvas, prey)
        }
        if (layered) canvas.restore()
        canvas.restore()
    }

    /** Az egér rajza a saját koordináta-rendszerében: orr +x felé, 1 egység = törzshossz. */
    private fun drawMouse(canvas: Canvas, prey: Prey) {
        val g = sin(prey.gaitPhase)
        val sway = sin(prey.tailPhase) * 0.12f
        val sniff = if (prey.state == PreyState.PAUSE || prey.state == PreyState.PEEK) sin(prey.tailPhase * 6f) * 0.02f else 0f

        oval.set(-0.42f, -0.22f, 0.60f, 0.30f)
        canvas.drawOval(oval, shadowPaint)

        path.reset()
        path.moveTo(-0.36f, 0f)
        path.cubicTo(-0.60f, 0.10f + sway, -0.80f, -0.12f - sway, -1.05f, sway * 0.8f)
        canvas.drawPath(path, tailPaint)

        drawLeg(canvas, 0.20f + g * 0.07f, -0.22f, furLeg)
        drawLeg(canvas, 0.20f - g * 0.07f, 0.22f, furLeg)
        drawLeg(canvas, -0.18f - g * 0.07f, -0.23f, furLeg)
        drawLeg(canvas, -0.18f + g * 0.07f, 0.23f, furLeg)

        oval.set(-0.42f, -0.23f, 0.30f, 0.23f)
        canvas.drawOval(oval, furPaint)
        oval.set(-0.34f, -0.12f, 0.22f, 0.12f)
        canvas.drawOval(oval, furBack)

        canvas.drawCircle(0.14f, -0.20f, 0.095f, furPaint)
        canvas.drawCircle(0.14f, 0.20f, 0.095f, furPaint)
        canvas.drawCircle(0.14f, -0.20f, 0.06f, earInner)
        canvas.drawCircle(0.14f, 0.20f, 0.06f, earInner)

        path.reset()
        path.moveTo(0.12f, -0.15f)
        path.quadTo(0.38f, -0.16f, 0.56f, 0f)
        path.quadTo(0.38f, 0.16f, 0.12f, 0.15f)
        path.close()
        canvas.drawPath(path, furHead)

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

    /** Fürge, fényes hátú bogár: kecses lábmozgás és remegő csápok. */
    private fun drawInsect(canvas: Canvas, prey: Prey) {
        val g = prey.gaitPhase * 1.6f
        val twitch = sin(prey.tailPhase * 9f) * 0.03f

        oval.set(-0.36f, -0.26f, 0.46f, 0.34f)
        canvas.drawOval(oval, shadowPaint)

        for (i in 0 until 3) {
            val x = 0.14f - i * 0.17f
            val swing = sin(g + i * 2.1f) * 0.09f
            canvas.drawLine(x, 0.16f, x + swing + 0.05f, 0.48f, bugLeg)
            canvas.drawLine(x, -0.16f, x - swing + 0.05f, -0.48f, bugLeg)
        }
        canvas.drawLine(0.42f, 0.06f, 0.66f, 0.20f + twitch, bugAntenna)
        canvas.drawLine(0.42f, -0.06f, 0.66f, -0.20f - twitch, bugAntenna)

        oval.set(-0.38f, -0.28f, 0.30f, 0.28f)
        canvas.drawOval(oval, shellPaint)
        canvas.drawLine(-0.36f, 0f, 0.28f, 0f, shellLine)
        oval.set(-0.24f, -0.22f, 0.12f, -0.08f)
        canvas.drawOval(oval, shellGloss)
        canvas.drawCircle(0.36f, 0f, 0.16f, bugHead)
        canvas.drawCircle(0.44f, -0.08f, 0.035f, bugEye)
        canvas.drawCircle(0.44f, 0.08f, 0.035f, bugEye)
    }

    /** Felülnézeti aranyhal: hullámzó farok, lebegő mellúszók. */
    private fun drawFish(canvas: Canvas, prey: Prey) {
        val flap = sin(prey.tailPhase * 3f)
        val fin = sin(prey.tailPhase * 2f) * 0.03f

        oval.set(-0.40f, -0.20f, 0.52f, 0.28f)
        canvas.drawOval(oval, shadowPaint)

        // farokúszó
        path.reset()
        path.moveTo(-0.28f, 0f)
        path.lineTo(-0.66f, -0.22f + flap * 0.10f)
        path.lineTo(-0.56f, flap * 0.05f)
        path.lineTo(-0.66f, 0.22f + flap * 0.10f)
        path.close()
        canvas.drawPath(path, fishFin)

        // mellúszók
        oval.set(0.02f, -0.30f - fin, 0.24f, -0.17f - fin)
        canvas.drawOval(oval, fishFin)
        oval.set(0.02f, 0.17f + fin, 0.24f, 0.30f + fin)
        canvas.drawOval(oval, fishFin)

        oval.set(-0.36f, -0.20f, 0.52f, 0.20f)
        canvas.drawOval(oval, fishBody)
        oval.set(-0.22f, -0.11f, 0.40f, 0.11f)
        canvas.drawOval(oval, fishBelly)
        canvas.drawLine(-0.30f, 0f, 0.30f, 0f, fishStripe)

        canvas.drawCircle(0.36f, -0.10f, 0.045f, fishEyeWhite)
        canvas.drawCircle(0.36f, 0.10f, 0.045f, fishEyeWhite)
        canvas.drawCircle(0.375f, -0.10f, 0.022f, fishPupil)
        canvas.drawCircle(0.375f, 0.10f, 0.022f, fishPupil)
    }

    private fun drawLeg(canvas: Canvas, cx: Float, cy: Float, paint: Paint) {
        oval.set(cx - 0.09f, cy - 0.05f, cx + 0.09f, cy + 0.05f)
        canvas.drawOval(oval, paint)
    }

    // ------------------------------------------------------------------ takarás

    /** Levélkupac (egér, rovar) vagy tavirózsalevelek (hal). Takarás alatt a kupac "matat" a préda fölött. */
    private fun drawCover(canvas: Canvas, c: Cover, prey: Prey) {
        val rnd = Random(c.seed)
        val water = prey.kind == PreyKind.FISH
        val under = prey.underCover?.seed == c.seed
        val shiftX = if (under) (prey.x - c.x) * 0.22f else 0f
        val shiftY = if (under) (prey.y - c.y) * 0.22f else 0f
        val jitter = if (under) sin(prey.tailPhase * 7f) * 4f else 0f

        // alsó, mozdulatlan réteg, majd a dudor fölött elmozduló felső réteg
        for (layer in 0..1) {
            val count = if (layer == 0) 6 else 4
            for (i in 0 until count) {
                val ang = rnd.nextFloat() * 6.2832f
                val dist = rnd.nextFloat() * c.r * 0.55f
                val rot = rnd.nextFloat() * 180f
                val color = if (water) padColors[rnd.nextInt(padColors.size)] else leafColors[rnd.nextInt(leafColors.size)]
                val ox = if (layer == 1) shiftX else 0f
                val oy = if (layer == 1) shiftY else 0f
                canvas.save()
                canvas.translate(c.x + cos(ang) * dist + ox, c.y + sin(ang) * dist + oy)
                canvas.rotate(rot + (if (layer == 1) jitter else 0f))
                leafPaint.color = color
                val rx = c.r * (if (water) 0.5f else 0.62f)
                val ry = c.r * (if (water) 0.5f else 0.26f)
                oval.set(-rx, -ry, rx, ry)
                canvas.drawOval(oval, leafPaint)
                canvas.restore()
            }
        }
        if (under) canvas.drawCircle(prey.x, prey.y, c.r * 0.32f, bumpPaint)
    }
}
