package hu.catplay

import android.os.Bundle
import hu.catplay.game.GameConfig
import hu.catplay.game.GameSession
import hu.catplay.game.Observations
import hu.catplay.game.PlayStyle
import hu.catplay.game.PreyMode
import hu.catplay.game.testMode
import kotlin.random.Random

/** A macskajáték képernyője (álló tájolás, teljes képernyő, látható menük nélkül). */
class GameActivity : PlayActivity() {

    private lateinit var session: GameSession
    private lateinit var gameView: GameView
    private var sound: SoundPlayer? = null
    private var haptics: Haptics? = null

    override val menuFromBottom = true
    override val playStyle: PlayStyle get() = settings.style
    override val elapsedSeconds: Float get() = session.elapsed
    override val catchCount: Int get() = session.catches
    override val touchCount: Int get() = session.touches
    override val favoriteOrdinal: Int get() = session.favoriteKind()?.ordinal ?: -1

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        var config = GameConfig.forSpeed(settings.speed)
        val test = settings.style == PlayStyle.TEST
        if (test) config = config.testMode()
        session = GameSession(
            config,
            Random.Default,
            if (test) PreyMode.MIX else settings.mode,
            settings.rates(),
            count = if (test) 1 else FIGURES,
            style = settings.style,
            model = store.model(segmentProfile),
        )
        haptics = if (settings.style == PlayStyle.HIDE) Haptics(this) else null
        sound = if (settings.sound) SoundPlayer() else null
        gameView = GameView(this, session, sound, haptics, ::finishSession)
        show(gameView)
    }

    override fun drainObservations(): Observations = session.drainObservations()

    override fun onProfileSwitched(id: String) {
        session.switchModel(store.model(id))
    }

    override fun resumeContent() {
        gameView.resumeGame()
    }

    override fun pauseContent() {
        gameView.pauseGame()
        haptics?.stop()
    }

    override fun finishSession() {
        if (!ended) settings.mergeRates(session.engagementRates())
        super.finishSession()
    }

    override fun onDestroy() {
        sound?.release()
        sound = null
        super.onDestroy()
    }

    companion object {
        /** Egyszerre a képernyőn lévő figurák száma. */
        const val FIGURES = 3
    }
}
