package hu.catplay

import android.app.Activity
import android.content.ContentValues
import android.graphics.SurfaceTexture
import android.hardware.Camera
import android.media.CamcorderProfile
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.min

/**
 * Videófelvétel a játék közben (hang nélkül, csak a kép): az előlapi kamerát használja (a készülék
 * képernyőjét néző macskát látja), ennek hiányában a hátlapit. A régi, de minden eszközön működő
 * [Camera] + [MediaRecorder] párost használja, külső függőség nélkül.
 *
 * A felvétel az alkalmazás saját mappájába készül; Android 10-től a végén átmásolódik a
 * Filmek/CatPlay mappába (látszik a galériában).
 */
@Suppress("DEPRECATION")
class Recorder(private val activity: Activity) {

    private var camera: Camera? = null
    private var recorder: MediaRecorder? = null
    private var texture: SurfaceTexture? = null
    private var file: File? = null

    val active: Boolean get() = recorder != null

    /** Hol találja meg a gazdi a felvételeket (az eredményképernyőn jelenik meg). */
    val location: String
        get() = if (Build.VERSION.SDK_INT >= 29) "Filmek/CatPlay" else "Android/data/hu.catplay/files/Movies"

    /** Felvétel indítása. @return igaz, ha elindult. */
    fun start(): Boolean {
        if (active) return true
        var cam: Camera? = null
        var mr: MediaRecorder? = null
        try {
            val id = pickCamera()
            if (id < 0) return false
            val info = Camera.CameraInfo()
            Camera.getCameraInfo(id, info)

            val dir = activity.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: activity.filesDir
            dir.mkdirs()
            val f = File(dir, "CatPlay_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date()) + ".mp4")

            cam = Camera.open(id)
            val tex = SurfaceTexture(10)
            cam.setPreviewTexture(tex)
            cam.startPreview()
            cam.unlock()

            val profile = if (CamcorderProfile.hasProfile(id, CamcorderProfile.QUALITY_480P)) {
                CamcorderProfile.get(id, CamcorderProfile.QUALITY_480P)
            } else {
                CamcorderProfile.get(id, CamcorderProfile.QUALITY_LOW)
            }

            mr = MediaRecorder()
            mr.setCamera(cam)
            mr.setVideoSource(MediaRecorder.VideoSource.CAMERA)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            mr.setVideoSize(profile.videoFrameWidth, profile.videoFrameHeight)
            mr.setVideoFrameRate(min(profile.videoFrameRate, 30))
            mr.setVideoEncodingBitRate(min(profile.videoBitRate, 3_000_000))
            mr.setOrientationHint(orientationHint(info))
            mr.setOutputFile(f.absolutePath)
            mr.prepare()
            mr.start()

            camera = cam
            texture = tex
            recorder = mr
            file = f
            return true
        } catch (e: Exception) {
            try {
                mr?.release()
            } catch (_: Exception) {
            }
            try {
                cam?.release()
            } catch (_: Exception) {
            }
            camera = null
            recorder = null
            return false
        }
    }

    /** A felvétel lezárása és (Android 10-től) átmásolása a galériába. Többszörös hívás is biztonságos. */
    fun stop() {
        val mr = recorder ?: return
        val cam = camera
        val f = file
        recorder = null
        camera = null
        var ok = true
        try {
            mr.stop()
        } catch (e: RuntimeException) {
            ok = false // túl rövid felvétel
        }
        try {
            mr.reset()
            mr.release()
        } catch (_: Exception) {
        }
        try {
            cam?.lock()
            cam?.stopPreview()
            cam?.release()
            texture?.release()
        } catch (_: Exception) {
        }
        texture = null
        file = null
        if (f == null) return
        if (!ok) {
            f.delete()
            return
        }
        if (Build.VERSION.SDK_INT >= 29) {
            val name = f.name
            Thread {
                try {
                    val values = ContentValues()
                    values.put(MediaStore.MediaColumns.DISPLAY_NAME, name)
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
            }.start()
        }
    }

    private fun pickCamera(): Int {
        val n = Camera.getNumberOfCameras()
        if (n <= 0) return -1
        val info = Camera.CameraInfo()
        for (i in 0 until n) {
            Camera.getCameraInfo(i, info)
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) return i
        }
        return 0
    }

    private fun orientationHint(info: Camera.CameraInfo): Int {
        val degrees = when (activity.windowManager.defaultDisplay.rotation) {
            0 -> 0
            1 -> 90
            2 -> 180
            else -> 270
        }
        return if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
            (info.orientation + degrees) % 360
        } else {
            (info.orientation - degrees + 360) % 360
        }
    }
}
