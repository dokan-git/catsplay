package hu.catplay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import hu.catplay.game.GameSession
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
    private val onEnd: () -> Unit,
) : View(context) {

    private val renderer = GameRenderer()
    private var lastDashCount = 0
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
                session.update(dt.coerceIn(0f, MAX_FRAME_SEC))
            }
            lastFrameNanos = frameTimeNanos
            if (session.prey.dashCount != lastDashCount) {
                lastDashCount = session.prey.dashCount
                sound?.playRustle()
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
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        renderer.onSize(w, h)
        session.resize(w.toFloat(), h.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        renderer.draw(canvas, session.prey)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN -> {
                // Csak az újonnan letett ujj számít (a mozgás és a tartás nem), így egy ujj nem fog többször találni.
                val i = event.actionIndex
                val x = event.getX(i)
                val y = event.getY(i)
                renderer.addRipple(x, y)
                val kind = session.prey.kind
                if (session.touchDown(x, y) == TouchResult.HIT) sound?.playCatch(kind)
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
                if (event.getPointerId(event.actionIndex) == exitPointerId) cancelExit()
            }
            MotionEvent.ACTION_CANCEL -> cancelExit()
        }
        return true
    }

    private fun inExitCorner(x: Float, y: Float): Boolean {
        val size = session.config.exitCornerSize * minOf(width, height)
        return x in 0f..size && y in 0f..size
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
