package hu.catplay

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.HandlerThread
import android.provider.MediaStore
import android.util.Size
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Videófelvétel a játék közben (hang nélkül, csak a kép): az előlapi kamerát használja (a készülék
 * képernyőjét néző macskát látja), ennek hiányában a hátlapit. Camera2 + [MediaRecorder] (felületforrással),
 * külső függőség nélkül; a régi Camera API sok készüléken elbukott, ezért lecserélődött.
 *
 * Az indítás aszinkron: az eredményt (siker vagy a hiba oka) a [start] visszahívása kapja a fő szálon.
 * A felvétel az alkalmazás saját mappájába készül; Android 10-től a végén átmásolódik a Filmek/CatPlay
 * mappába (látszik a galériában).
 */
class Recorder(private val activity: Activity) {

    private enum class State { IDLE, STARTING, RECORDING }

    @Volatile
    private var state = State.IDLE

    @Volatile
    private var stopRequested = false

    // A következők csak a felvételi szálon változnak.
    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var camera: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var finished = false
    private var onResult: ((Boolean, String?) -> Unit)? = null

    /** Folyamatban van-e a felvétel (vagy az indítása). */
    val active: Boolean get() = state != State.IDLE

    /** Hol találja meg a gazdi a felvételeket (az eredményképernyőn jelenik meg). */
    val location: String
        get() = if (Build.VERSION.SDK_INT >= 29) "Filmek/CatPlay" else "Android/data/hu.catplay/files/Movies"

    /**
     * Felvétel indítása. A [result] (fő szálon) igaz értékkel jelzi az elindulást, vagy hamissal és a hiba okával.
     * Már futó felvétel mellett nem csinál semmit.
     */
    fun start(result: (Boolean, String?) -> Unit = { _, _ -> }) {
        if (state != State.IDLE) return
        state = State.STARTING
        stopRequested = false
        finished = false
        camera = null
        session = null
        recorder = null
        file = null
        onResult = result
        val t = HandlerThread("catplay-rec")
        t.start()
        thread = t
        val h = Handler(t.looper)
        handler = h
        h.post { open() }
    }

    /** A felvétel lezárása és (Android 10-től) átmásolása a galériába. Többszörös hívás is biztonságos. */
    fun stop() {
        val h = handler ?: return
        if (state == State.IDLE) return
        stopRequested = true
        h.post { finish() }
    }

    // ------------------------------------------------------------------ felvételi szál

    private fun open() {
        try {
            val mgr = activity.getSystemService(Context.CAMERA_SERVICE) as CameraManager
            val id = pickCamera(mgr) ?: return fail("nincs kamera a készüléken")
            val ch = mgr.getCameraCharacteristics(id)
            val map = ch.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP) ?: return fail("a kamera nem ad felvételi méretet")
            val size = pickSize(map.getOutputSizes(MediaRecorder::class.java)) ?: return fail("nincs használható felvételi méret")
            val sensor = ch.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0
            val front = ch.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_FRONT

            val dir = activity.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: activity.filesDir
            dir.mkdirs()
            val f = File(dir, "CatPlay_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date()) + ".mp4")
            file = f

            @Suppress("DEPRECATION")
            val mr = MediaRecorder()
            recorder = mr
            mr.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setOutputFile(f.absolutePath)
            mr.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            mr.setVideoEncodingBitRate(3_000_000)
            mr.setVideoFrameRate(30)
            mr.setVideoSize(size.width, size.height)
            mr.setOrientationHint(orientationHint(sensor, front))
            mr.prepare()

            if (stopRequested) return finish()
            @Suppress("MissingPermission")
            mgr.openCamera(
                id,
                object : CameraDevice.StateCallback() {
                    override fun onOpened(cam: CameraDevice) {
                        if (finished) {
                            cam.close()
                            return
                        }
                        camera = cam
                        if (stopRequested) return finish()
                        createSession(cam, mr)
                    }

                    override fun onDisconnected(cam: CameraDevice) {
                        cam.close()
                        fail("a kamera megszakadt (másik alkalmazás használja?)")
                    }

                    override fun onError(cam: CameraDevice, error: Int) {
                        cam.close()
                        fail("kamerahiba ($error)")
                    }
                },
                handler,
            )
        } catch (e: SecurityException) {
            fail("nincs kamera-engedély")
        } catch (e: CameraAccessException) {
            fail("a kamera nem érhető el")
        } catch (e: Exception) {
            fail(e.message ?: e.javaClass.simpleName)
        }
    }

    @Suppress("DEPRECATION")
    private fun createSession(cam: CameraDevice, mr: MediaRecorder) {
        try {
            val surface = mr.surface
            val request = cam.createCaptureRequest(CameraDevice.TEMPLATE_RECORD)
            request.addTarget(surface)
            request.set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            cam.createCaptureSession(
                listOf(surface),
                object : CameraCaptureSession.StateCallback() {
                    override fun onConfigured(s: CameraCaptureSession) {
                        if (finished) {
                            s.close()
                            return
                        }
                        session = s
                        if (stopRequested) return finish()
                        try {
                            s.setRepeatingRequest(request.build(), null, handler)
                            mr.start()
                            state = State.RECORDING
                            val cb = onResult
                            onResult = null
                            activity.runOnUiThread { cb?.invoke(true, null) }
                        } catch (e: Exception) {
                            fail(e.message ?: "a felvétel nem indult el")
                        }
                    }

                    override fun onConfigureFailed(s: CameraCaptureSession) {
                        s.close()
                        fail("a kamera nem állítható be felvételre")
                    }
                },
                handler,
            )
        } catch (e: Exception) {
            fail(e.message ?: "a felvételi munkamenet nem jött létre")
        }
    }

    /** Hiba: mindent lezár, törli a félkész fájlt, és jelzi az okot. */
    private fun fail(reason: String) {
        val cb = onResult
        onResult = null
        cleanup(save = false)
        activity.runOnUiThread { cb?.invoke(false, reason) }
    }

    /** Szabályos lezárás: a felvétel mentése. */
    private fun finish() {
        if (finished) return
        val wasRecording = state == State.RECORDING
        val cb = onResult
        onResult = null
        cleanup(save = wasRecording)
        // Ha az indítás még nem fejeződött be, a hívó ne maradjon válasz nélkül.
        if (cb != null) activity.runOnUiThread { cb.invoke(false, "a felvétel az indulás előtt véget ért") }
    }

    private fun cleanup(save: Boolean) {
        if (finished) return
        finished = true
        val mr = recorder
        val cam = camera
        val s = session
        val f = file
        var ok = save
        try {
            s?.stopRepeating()
            s?.abortCaptures()
        } catch (_: Exception) {
        }
        if (save) {
            try {
                mr?.stop()
            } catch (e: RuntimeException) {
                ok = false // túl rövid felvétel
            }
        }
        try {
            mr?.reset()
            mr?.release()
        } catch (_: Exception) {
        }
        try {
            s?.close()
        } catch (_: Exception) {
        }
        try {
            cam?.close()
        } catch (_: Exception) {
        }
        camera = null
        session = null
        recorder = null
        file = null
        if (f != null) {
            if (!ok) f.delete() else copyToGallery(f)
        }
        state = State.IDLE
        thread?.quitSafely()
        thread = null
        handler = null
    }

    private fun copyToGallery(f: File) {
        if (Build.VERSION.SDK_INT < 29) return
        try {
            val values = ContentValues()
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, f.name)
            values.put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, "Movies/CatPlay")
            val resolver = activity.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                resolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
                f.delete()
            }
        } catch (_: Exception) {
            // marad az alkalmazás saját mappájában
        }
    }

    // ------------------------------------------------------------------ segédek

    private fun pickCamera(mgr: CameraManager): String? {
        val ids = mgr.cameraIdList
        if (ids.isEmpty()) return null
        for (id in ids) {
            val facing = mgr.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)
            if (facing == CameraCharacteristics.LENS_FACING_FRONT) return id
        }
        return ids[0]
    }

    /** A legnagyobb, legfeljebb 1280x720-as felvételi méret (a kisebb fájl és a megbízhatóság miatt). */
    private fun pickSize(sizes: Array<Size>?): Size? {
        if (sizes == null || sizes.isEmpty()) return null
        val ok = sizes.filter { it.width <= 1280 && it.height <= 720 }
        return ok.maxByOrNull { it.width.toLong() * it.height } ?: sizes.minByOrNull { it.width.toLong() * it.height }
    }

    @Suppress("DEPRECATION")
    private fun orientationHint(sensor: Int, front: Boolean): Int {
        val degrees = when (activity.windowManager.defaultDisplay.rotation) {
            0 -> 0
            1 -> 90
            2 -> 180
            else -> 270
        }
        return if (front) (sensor + degrees) % 360 else (sensor - degrees + 360) % 360
    }
}
