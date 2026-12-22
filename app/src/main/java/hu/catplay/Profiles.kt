package hu.catplay

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import android.view.View
import hu.catplay.game.CatModel
import java.io.File
import java.util.Locale

/** Egy macskaprofil. Az alap profil (azonosítója üres) mindig létezik, nem törölhető. */
data class CatProfile(val id: String, val name: String) {
    val isDefault: Boolean get() = id == DEFAULT_ID

    companion object {
        const val DEFAULT_ID = ""
    }
}

/**
 * A macskaprofilok tárolása helyben: a lista és az aktív profil SharedPreferences-ben, a tanult modell
 * ([CatModel]) profilonként szövegként, a fotó a belső tárban (256 px-es négyzet). Cicaprofil létrehozása nem
 * kötelező: profil nélkül az alap profil tanul.
 */
class ProfileStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("catplay_profiles", Context.MODE_PRIVATE)
    private val models = HashMap<String, CatModel>()
    private val avatars = HashMap<String, Bitmap?>()

    val defaultProfile = CatProfile(CatProfile.DEFAULT_ID, "Alap")

    /** Az alap profil és a létrehozott profilok (létrehozás sorrendjében). */
    fun all(): List<CatProfile> = listOf(defaultProfile) + custom()

    /** Csak a létrehozott profilok. */
    fun custom(): List<CatProfile> {
        val raw = prefs.getString(KEY_LIST, "") ?: ""
        return raw.lines().mapNotNull { line ->
            val i = line.indexOf('\t')
            if (i <= 0) null else CatProfile(line.substring(0, i), line.substring(i + 1))
        }
    }

    fun get(id: String): CatProfile = all().firstOrNull { it.id == id } ?: defaultProfile

    /** Az aktív profil azonosítója (üres = alap); ha a profilt törölték, az alapra esik vissza. */
    var activeId: String
        get() {
            val id = prefs.getString(KEY_ACTIVE, CatProfile.DEFAULT_ID) ?: CatProfile.DEFAULT_ID
            return if (all().any { it.id == id }) id else CatProfile.DEFAULT_ID
        }
        set(value) {
            prefs.edit().putString(KEY_ACTIVE, value).apply()
        }

    val active: CatProfile get() = get(activeId)

    /** Új profil; a név tisztítva (nincs tabulátor/sortörés), üres név helyett "Cica". */
    fun add(name: String): CatProfile {
        val clean = name.replace(Regex("[\\t\\r\\n]"), " ").trim().take(24).ifEmpty { "Cica" }
        val id = java.lang.Long.toString(System.currentTimeMillis(), 36) + java.lang.Integer.toString((Math.random() * 1296).toInt(), 36)
        val profile = CatProfile(id, clean)
        writeList(custom() + profile)
        return profile
    }

    fun delete(id: String) {
        if (id == CatProfile.DEFAULT_ID) return
        writeList(custom().filter { it.id != id })
        prefs.edit().remove(modelKey(id)).apply()
        photoFile(id).delete()
        models.remove(id)
        avatars.remove(id)
        if (prefs.getString(KEY_ACTIVE, "") == id) activeId = CatProfile.DEFAULT_ID
    }

    private fun writeList(list: List<CatProfile>) {
        prefs.edit().putString(KEY_LIST, list.joinToString("\n") { it.id + "\t" + it.name }).apply()
    }

    // ------------------------------------------------------------------ modell

    /** A profil tanult modellje (memóriában tartott, mentéskor szövegként a készüléken). */
    fun model(id: String): CatModel = models.getOrPut(id) { CatModel.fromText(prefs.getString(modelKey(id), null)) }

    fun saveModel(id: String) {
        val m = models[id] ?: return
        prefs.edit().putString(modelKey(id), m.toText()).apply()
    }

    // ------------------------------------------------------------------ fotó

    private fun photoFile(id: String) = File(context.filesDir, "cat_$id.jpg")

    /** A profil fotója négyzet alakú bitmapként (vagy null, ha nincs). */
    fun avatar(id: String): Bitmap? = avatars.getOrPut(id) {
        val f = photoFile(id)
        if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    }

    /** A kiválasztott kép beolvasása négyzetre vágva (256 px), vagy null, ha nem olvasható. */
    fun readSquare(uri: Uri): Bitmap? = try {
        loadSquare(uri)
    } catch (_: Exception) {
        null
    }

    /** A profil fotójának mentése. @return igaz, ha sikerült. */
    fun savePhoto(id: String, bmp: Bitmap): Boolean = try {
        photoFile(id).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        avatars.remove(id)
        true
    } catch (_: Exception) {
        false
    }

    private fun loadSquare(uri: Uri): Bitmap? {
        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= SIZE * 2 && bounds.outHeight / (sample * 2) >= SIZE * 2) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        var bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val rotation = try {
            resolver.openInputStream(uri)?.use {
                when (ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        } catch (_: Exception) {
            0f
        }
        if (rotation != 0f) {
            val m = Matrix().apply { postRotate(rotation) }
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val side = minOf(bmp.width, bmp.height)
        val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        return Bitmap.createScaledBitmap(square, SIZE, SIZE, true)
    }

    private fun modelKey(id: String) = "model_" + id.ifEmpty { "default" }

    private companion object {
        const val KEY_LIST = "list"
        const val KEY_ACTIVE = "active"
        const val SIZE = 256
    }
}

/**
 * Kerek macskaavatár: a profil fotója, ennek hiányában színes kör a név kezdőbetűjével (az alap profilé egy mancs).
 * A kijelölt avatár kiemelt gyűrűt kap.
 */
class AvatarView(context: Context) : View(context) {

    var bitmap: Bitmap? = null
        set(value) {
            field = value
            invalidate()
        }
    var label: String = ""
        set(value) {
            field = value
            invalidate()
        }
    var paw: Boolean = false
        set(value) {
            field = value
            invalidate()
        }
    var selectedRing: Boolean = false
        set(value) {
            field = value
            invalidate()
        }
    var plus: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Ui.TEXT
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val mask = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val d = minOf(w, h)
        val stroke = d * 0.07f
        val cx = w / 2f
        val cy = h / 2f
        val r = d / 2f - stroke
        val bmp = bitmap
        if (bmp != null) {
            val layer = canvas.saveLayer(0f, 0f, w, h, null)
            canvas.drawCircle(cx, cy, r, mask)
            mask.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            rect.set(cx - r, cy - r, cx + r, cy + r)
            canvas.drawBitmap(bmp, null, rect, mask)
            mask.xfermode = null
            canvas.restoreToCount(layer)
        } else {
            fill.color = if (plus) Ui.BUTTON else colorFor(label)
            canvas.drawCircle(cx, cy, r, fill)
            text.textSize = r * 1.1f
            val s = when {
                plus -> "+"
                paw -> "\u2665"
                else -> label.take(1).uppercase(Locale.ROOT)
            }
            canvas.drawText(s, cx, cy + text.textSize * 0.35f, text)
        }
        ring.strokeWidth = stroke
        ring.color = if (selectedRing) Ui.BUTTON_SELECTED else Color.argb(60, 255, 255, 255)
        canvas.drawCircle(cx, cy, r, ring)
    }

    private fun colorFor(name: String): Int {
        val palette = intArrayOf(0xFF7C9A4A.toInt(), 0xFFB57A5A.toInt(), 0xFF6A8CAF.toInt(), 0xFF9A6FA8.toInt(), 0xFFC9A55A.toInt())
        return palette[(name.hashCode() and 0x7fffffff) % palette.size]
    }
}

/** A legutóbbi menet mérései (profilonként), hogy az eredményképernyőn adott értékelés a tanuláshoz csatolható legyen. */
object LastSession {
    class Segment(val profileId: String, val obs: hu.catplay.game.Observations)

    var segments: List<Segment> = emptyList()
    var rated = false
}
