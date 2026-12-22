package hu.catplay

import android.content.Context
import hu.catplay.game.PlayStyle
import hu.catplay.game.PreyKind
import hu.catplay.game.PreyMode
import hu.catplay.game.Speed

/** A kezdőképernyő beállításai (sebesség, hang), helyben, SharedPreferences-ben. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("catplay", Context.MODE_PRIVATE)

    var speed: Speed
        get() = Speed.entries.getOrElse(prefs.getInt(KEY_SPEED, Speed.MEDIUM.ordinal)) { Speed.MEDIUM }
        set(value) {
            prefs.edit().putInt(KEY_SPEED, value.ordinal).apply()
        }

    /** Préda: vegyes (alapértelmezett) vagy egyetlen fajta. */
    var mode: PreyMode
        get() = PreyMode.entries.getOrElse(prefs.getInt(KEY_MODE, PreyMode.MIX.ordinal)) { PreyMode.MIX }
        set(value) {
            prefs.edit().putInt(KEY_MODE, value.ordinal).apply()
        }

    /** Játékstílus: vadászat, bújócska vagy teszt (a Cica-TV külön képernyő, nem játékstílus). */
    var style: PlayStyle
        get() = PlayStyle.entries.getOrElse(prefs.getInt(KEY_STYLE, PlayStyle.HUNT.ordinal)) { PlayStyle.HUNT }
            .let { if (it == PlayStyle.TV) PlayStyle.HUNT else it }
        set(value) {
            prefs.edit().putInt(KEY_STYLE, value.ordinal).apply()
        }

    /** Korábbi játékokból tárolt érdeklődés (érintés/perc) fajtánként; a vegyes mód súlyozza vele a váltást. */
    fun rates(): Map<PreyKind, Float> = PreyKind.entries.associateWith { prefs.getFloat(rateKey(it), 0f) }

    /** Az új játék mért érdeklődésének beépítése (mozgóátlag), hogy egy rossz nap ne írjon felül mindent. */
    fun mergeRates(session: Map<PreyKind, Float>) {
        val e = prefs.edit()
        for ((kind, rate) in session) {
            if (rate <= 0f) continue
            val old = prefs.getFloat(rateKey(kind), 0f)
            e.putFloat(rateKey(kind), if (old <= 0f) rate else 0.7f * old + 0.3f * rate)
        }
        e.apply()
    }

    /** A hang alapértelmezetten kikapcsolt. */
    var sound: Boolean
        get() = prefs.getBoolean(KEY_SOUND, false)
        set(value) {
            prefs.edit().putBoolean(KEY_SOUND, value).apply()
        }

    /** A Cica-TV hangja alapértelmezetten bekapcsolt. */
    var tvSound: Boolean
        get() = prefs.getBoolean("tvSound", true)
        set(value) {
            prefs.edit().putBoolean("tvSound", value).apply()
        }

    private companion object {
        const val KEY_SPEED = "speed"
        const val KEY_SOUND = "sound"
        const val KEY_MODE = "mode"
        const val KEY_STYLE = "style"
        fun rateKey(kind: PreyKind) = "rate_" + kind.name
    }
}
