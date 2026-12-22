package hu.catplay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import hu.catplay.game.GameSession
import hu.catplay.game.PlayStyle
import hu.catplay.game.Prey
import hu.catplay.game.TouchResult

/**
 * Az egyetlen játéknézet: időalapú játékhurok (Choreographer), rajzolás és érintéskezelés.
 * A játékidő lejártakor vagy a gazdi kilépésekor (hosszú érintés a bal felső sarokban) [onEnd]-et hív.
 */
@SuppressLint("ViewConstructor")
class GameView(
    context: Context,
    private val session: GameSession,
    private val sound: SoundPlayer?,
    private val haptics: Haptics?,
    private val onEnd: () -> Unit,
) : View(context) {

    /** A jobb szélről behúzó, szándékos oldalirányú húzás: megnyitja az oldalsó menüt. */
    var onDrawerSwipe: (() -> Unit)? = null
    private var edgePointerId = NO_POINTER
    private var edgeStartX = 0f

    private var dtLast = 0f
    private var ambientLeft = 3f
    private val renderer = GameRenderer()
    private var lastDashCount = 0
    private var buzzing = false
    private val grabbed = HashMap<Int, Prey>()
    private var running = false
    private var lastFrameNanos = 0L
    private var exitPointerId = NO_POINTER
    private val exitRunnable = Runnable {
        exitPointerId = NO_POINTER
        onEnd()
    }

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            if (lastFrameNanos != 0L) {
                val dt = ((frameTimeNanos - lastFrameNanos) / 1_000_000_000.0).toFloat()
                dtLast = dt.coerceIn(0f, MAX_FRAME_SEC)
                session.update(dt.coerceIn(0f, MAX_FRAME_SEC))
            }
            lastFrameNanos = frameTimeNanos
            val dashes = session.preys.sumOf { it.dashCount }
            if (dashes != lastDashCount) {
                lastDashCount = dashes
                sound?.playRustle()
            }
            // Időnként madárcsicsergés / egércincogás a látható préda fajtájától függően.
            ambientLeft -= dtLast
            if (ambientLeft <= 0f) {
                ambientLeft = 5f + (Math.random() * 6.0).toFloat()
                session.preys.filter { it.present }.randomOrNull()?.let { sound?.playAmbient(it.kind) }
            }
            // Megfogott préda: a készülék addig rezeg, amíg az ujj lent van.
            val held = session.held
            if (held != buzzing) {
                buzzing = held
                if (held) haptics?.startBuzz() else haptics?.stop()
            }
            invalidate()
            if (session.finished) {
                running = false
                onEnd()
            } else {
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
    }

    init {
        keepScreenOn = true
    }

    /** Indítás / folytatás (onResume). */
    fun resumeGame() {
        if (running) return
        running = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(frameCallback)
    }

    /** Megállítás (onPause): háttérbe kerüléskor a játék áll, az idő sem telik. */
    fun pauseGame() {
        running = false
        Choreographer.getInstance().removeFrameCallback(frameCallback)
        cancelExit()
        releaseAll()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        renderer.onSize(w, h)
        session.resize(w.toFloat(), h.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        renderer.draw(canvas, session.preys, session.covers)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (handleEdge(event)) return true
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                // Csak az újonnan letett ujj számít (a mozgás és a tartás nem), így egy ujj nem fog többször találni.
                val i = event.actionIndex
                val x = event.getX(i)
                val y = event.getY(i)
                renderer.addRipple(x, y)
                if (session.touchDown(x, y) == TouchResult.HIT) {
                    val hit = session.lastHit
                    if (hit != null) {
                        sound?.playCatch(hit.kind)
                        if (session.style == PlayStyle.HIDE) grabbed[event.getPointerId(i)] = hit
                    }
                }
                if (exitPointerId == NO_POINTER && inExitCorner(x, y)) {
                    exitPointerId = event.getPointerId(i)
                    postDelayed(exitRunnable, session.config.exitHoldMillis)
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (exitPointerId != NO_POINTER) {
                    val i = event.findPointerIndex(exitPointerId)
                    if (i < 0 || !inExitCorner(event.getX(i), event.getY(i))) cancelExit()
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                val id = event.getPointerId(event.actionIndex)
                if (id == exitPointerId) cancelExit()
                // Az ujj felemelése elengedi a megfogott prédát, amely menekülni próbál.
                grabbed.remove(id)?.let { session.release(it) }
                if (event.actionMasked == MotionEvent.ACTION_UP) releaseAll()
            }
            MotionEvent.ACTION_CANCEL -> {
                cancelExit()
                releaseAll()
            }
        }
        return true
    }

    /** A jobb szél sávjában kezdett húzás nem játékérintés; elég hosszú balra húzásra menüt nyit. */
    private fun handleEdge(event: MotionEvent): Boolean {
        val strip = Ui.dp(context, 28f)
        val need = Ui.dp(context, 70f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                val i = event.actionIndex
                if (edgePointerId == NO_POINTER && event.getX(i) >= width - strip) {
                    edgePointerId = event.getPointerId(i)
                    edgeStartX = event.getX(i)
                    return true
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (edgePointerId != NO_POINTER) {
                    val i = event.findPointerIndex(edgePointerId)
                    if (i >= 0 && edgeStartX - event.getX(i) >= need) {
                        edgePointerId = NO_POINTER
                        onDrawerSwipe?.invoke()
                    }
                    return true
                }
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                if (edgePointerId != NO_POINTER && event.getPointerId(event.actionIndex) == edgePointerId) {
                    edgePointerId = NO_POINTER
                    return true
                }
            }
            MotionEvent.ACTION_CANCEL -> edgePointerId = NO_POINTER
        }
        return false
    }

    private fun inExitCorner(x: Float, y: Float): Boolean {
        val size = session.config.exitCornerSize * minOf(width, height)
        return x in 0f..size && y in 0f..size
    }

    private fun releaseAll() {
        grabbed.clear()
        session.release()
    }

    private fun cancelExit() {
        removeCallbacks(exitRunnable)
        exitPointerId = NO_POINTER
    }

    private companion object {
        const val NO_POINTER = -1
        const val MAX_FRAME_SEC = 0.25f
    }
}
