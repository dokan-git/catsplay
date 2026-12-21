package hu.catplay

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import hu.catplay.game.GameConfig
import hu.catplay.game.GameSession
import hu.catplay.game.PlayStyle
import kotlin.random.Random

/** A játék képernyője: teljes képernyő, látható menük és gombok nélkül. */
class GameActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var session: GameSession
    private lateinit var gameView: GameView
    private var sound: SoundPlayer? = null
    private var haptics: Haptics? = null
    private var recorder: Recorder? = null
    private var wantRecord = false
    private var everRecorded = false
    private var ended = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val settings = Settings(this)
        this.settings = settings
        session = GameSession(
            GameConfig.forSpeed(settings.speed),
            Random.Default,
            settings.mode,
            settings.rates(),
            count = FIGURES,
            style = settings.style,
        )
        wantRecord = intent.getBooleanExtra(EXTRA_RECORD, false)
        if (wantRecord) recorder = Recorder(this)
        haptics = if (settings.style == PlayStyle.HIDE) Haptics(this) else null
        sound = if (settings.sound) SoundPlayer() else null
        gameView = GameView(this, session, sound, haptics, ::endGame)
        setContentView(gameView)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        SystemUi.hide(window)
    }

    override fun onResume() {
        super.onResume()
        SystemUi.hide(window)
        if (!ended) {
            gameView.resumeGame()
            if (wantRecord && recorder?.start() == true) everRecorded = true
        }
    }

    override fun onPause() {
        gameView.pauseGame()
        recorder?.stop()
        haptics?.stop()
        super.onPause()
    }

    companion object {
        const val EXTRA_RECORD = "record"

        /** Egyszerre a képernyőn lévő figurák száma. */
        const val FIGURES = 3
    }

    override fun onDestroy() {
        recorder?.stop()
        sound?.release()
        sound = null
        super.onDestroy()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) SystemUi.hide(window)
    }

    /** Az Android vissza művelete: kilép az eredményképernyőre. */
    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onBackPressed() {
        endGame()
    }

    private fun endGame() {
        if (ended) return
        ended = true
        gameView.pauseGame()
        recorder?.stop()
        haptics?.stop()
        settings.mergeRates(session.engagementRates())
        startActivity(
            Intent(this, ResultActivity::class.java)
                .putExtra(ResultActivity.EXTRA_SECONDS, session.elapsed)
                .putExtra(ResultActivity.EXTRA_CATCHES, session.catches)
                .putExtra(ResultActivity.EXTRA_TOUCHES, session.touches)
                .putExtra(ResultActivity.EXTRA_FAVORITE, session.favoriteKind()?.ordinal ?: -1)
                .putExtra(
                    ResultActivity.EXTRA_REC,
                    when {
                        !wantRecord -> ""
                        everRecorded -> recorder?.location ?: ""
                        else -> "!"
                    },
                ),
        )
        finish()
    }
}
