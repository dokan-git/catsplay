package hu.catplay

import android.content.Context
import hu.catplay.game.Speed

/** A kezdőképernyő beállításai (sebesség, hang), helyben, SharedPreferences-ben. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("catplay", Context.MODE_PRIVATE)

    var speed: Speed
        get() = Speed.entries.getOrElse(prefs.getInt(KEY_SPEED, Speed.MEDIUM.ordinal)) { Speed.MEDIUM }
        set(value) {
            prefs.edit().putInt(KEY_SPEED, value.ordinal).apply()
        }

    /** A hang alapértelmezetten kikapcsolt. */
    var sound: Boolean
        get() = prefs.getBoolean(KEY_SOUND, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SOUND, value).apply()
        }

    private companion object {
        const val KEY_SPEED = "speed"
        const val KEY_SOUND = "sound"
    }
}
