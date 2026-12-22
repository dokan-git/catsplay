package hu.catplay

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Bitmap
import android.text.InputFilter
import android.view.View
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import hu.catplay.game.PlayStyle
import hu.catplay.game.PreyMode
import hu.catplay.game.Speed

/**
 * Kezdőképernyő: az indítógomb egy rejtekhely. Egy koppintás elindítja a játékot, két gyors
 * koppintás felvétellel (kamera) indítja. Ezen kívül: játékmód, préda, sebesség, hang.
 */
class MainActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var haptics: Haptics
    private lateinit var hideout: HideoutButton
    private lateinit var hint: TextView
    private val speedButtons = LinkedHashMap<Speed, Button>()
    private val modeButtons = LinkedHashMap<PreyMode, Button>()
    private val styleButtons = LinkedHashMap<PlayStyle, Button>()
    private lateinit var soundButton: Button
    private lateinit var profileRow: LinearLayout
    private lateinit var store: ProfileStore
    private var pendingPhoto: Bitmap? = null
    private var previewView: AvatarView? = null

    private var lastTapNanos = 0L
    private var singleTapStart: Runnable? = null
    private var launching = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        haptics = Haptics(this)
        store = ProfileStore(this)
        setContentView(buildUi())
        refresh()
        SystemUi.hide(window)
    }

    override fun onResume() {
        super.onResume()
        rebuildProfiles()
        // Visszatéréskor újra lehessen indítani.
        launching = false
        hideout.recording = false
        hint.text = getString(R.string.start_hint)
        hint.setTextColor(Ui.TEXT_DIM)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) SystemUi.hide(window)
    }

    private fun buildUi(): ScrollView {
        val pad = Ui.dp(this, 14f)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, Ui.dp(this@MainActivity, 8f), pad, Ui.dp(this@MainActivity, 8f))
        }

        // Bal oszlop: cím, rejtekhely-gomb, felirat.
        val left = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        left.addView(Ui.text(this, getString(R.string.app_name), 30f).apply { gravity = Gravity.CENTER })
        hideout = HideoutButton(this)
        hideout.setOnClickListener { onHideoutTapped() }
        left.addView(hideout, LinearLayout.LayoutParams(Ui.dp(this, 210f), Ui.dp(this, 128f)).apply {
            topMargin = Ui.dp(this@MainActivity, 4f)
        })
        hint = Ui.text(this, getString(R.string.start_hint), 12f, Ui.TEXT_DIM).apply { gravity = Gravity.CENTER }
        left.addView(hint, LinearLayout.LayoutParams(Ui.dp(this, 210f), ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@MainActivity, 4f)
        })
        root.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.36f))

        // Jobb oszlop: beállítások egy-egy sorban (felirat + gombok), így nem kell görgetni.
        val right = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        right.addView(
            settingRow(
                R.string.style_label,
                chips(
                    listOf(
                        PlayStyle.HUNT to R.string.style_hunt,
                        PlayStyle.HIDE to R.string.style_hide,
                        PlayStyle.TV to R.string.style_tv,
                        PlayStyle.TEST to R.string.style_test,
                    ),
                    styleButtons,
                ) { settings.style = it },
            ),
        )
        right.addView(
            settingRow(
                R.string.prey_label,
                chips(
                    listOf(
                        PreyMode.MIX to R.string.prey_mix,
                        PreyMode.MOUSE to R.string.prey_mouse,
                        PreyMode.INSECT to R.string.prey_insect,
                        PreyMode.FISH to R.string.prey_fish,
                        PreyMode.BIRD to R.string.prey_bird,
                    ),
                    modeButtons,
                ) { settings.mode = it },
            ),
        )
        right.addView(
            settingRow(
                R.string.speed_label,
                chips(
                    listOf(
                        Speed.SLOW to R.string.speed_slow,
                        Speed.MEDIUM to R.string.speed_medium,
                        Speed.FAST to R.string.speed_fast,
                    ),
                    speedButtons,
                ) { settings.speed = it },
            ),
        )

        soundButton = Ui.chipButton(this, "", 13f)
        soundButton.setOnClickListener {
            settings.sound = !settings.sound
            refresh()
        }
        val statsButton = Ui.chipButton(this, getString(R.string.stats_button), 13f)
        statsButton.setOnClickListener { startActivity(Intent(this, StatsActivity::class.java)) }
        val lastRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        lastRow.addView(soundButton, weighted())
        lastRow.addView(statsButton, weighted())
        right.addView(settingRow(0, lastRow))

        profileRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val profileScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(profileRow)
        }
        right.addView(settingRow(R.string.profile_label, profileScroll))

        root.addView(right, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 0.64f))

        return ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            isFillViewport = true
            addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    private fun weighted() =
        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
            marginStart = Ui.dp(this@MainActivity, 3f)
            marginEnd = Ui.dp(this@MainActivity, 3f)
        }

    /** Egy beállítássor: kis felirat balra, a vezérlők jobbra. A [label] 0 = nincs felirat. */
    private fun settingRow(label: Int, content: View): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val l = Ui.text(this, if (label == 0) "" else getString(label), 12f, Ui.TEXT_DIM)
        row.addView(l, LinearLayout.LayoutParams(Ui.dp(this, 66f), ViewGroup.LayoutParams.WRAP_CONTENT))
        row.addView(content, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@MainActivity, 5f)
        }
        return row
    }

    private fun <T> chips(
        items: List<Pair<T, Int>>,
        store: MutableMap<T, Button>,
        onPick: (T) -> Unit,
    ): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((value, label) in items) {
            val b = Ui.chipButton(this, getString(label), 13f)
            b.setOnClickListener {
                onPick(value)
                refresh()
            }
            store[value] = b
            row.addView(b, weighted())
        }
        return row
    }

    // ------------------------------------------------------------------ cicaprofilok

    /** A profilsor újraépítése: alap + létrehozott profilok + "Új". A profil választása nem kötelező. */
    private fun rebuildProfiles() {
        profileRow.removeAllViews()
        val active = store.activeId
        val size = 42f
        for (p in store.all()) {
            profileRow.addView(
                ProfileUi.chip(
                    this, store, p, p.id == active, size,
                    onClick = {
                        store.activeId = p.id
                        rebuildProfiles()
                    },
                    onLong = if (p.isDefault) null else ({ confirmDelete(p) }),
                ),
            )
        }
        profileRow.addView(ProfileUi.addChip(this, size) { showCreateDialog() })
    }

    private fun confirmDelete(p: CatProfile) {
        AlertDialog.Builder(this)
            .setMessage(getString(R.string.profile_delete_q, p.name))
            .setPositiveButton(R.string.profile_yes) { _, _ ->
                store.delete(p.id)
                rebuildProfiles()
            }
            .setNegativeButton(R.string.profile_cancel, null)
            .show()
    }

    private fun showCreateDialog() {
        pendingPhoto = null
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(this@MainActivity, 20f), Ui.dp(this@MainActivity, 8f), Ui.dp(this@MainActivity, 20f), 0)
        }
        val preview = AvatarView(this).apply { label = "?" }
        previewView = preview
        box.addView(preview, LinearLayout.LayoutParams(Ui.dp(this, 64f), Ui.dp(this, 64f)))
        val name = EditText(this).apply {
            hint = getString(R.string.profile_name_hint)
            setSingleLine()
            filters = arrayOf(InputFilter.LengthFilter(24))
        }
        box.addView(name, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        val photo = Button(this).apply {
            text = getString(R.string.profile_photo)
            setOnClickListener {
                val i = Intent(Intent.ACTION_GET_CONTENT).setType("image/*")
                try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(i, REQ_PHOTO)
                } catch (_: Exception) {
                }
            }
        }
        box.addView(photo)
        AlertDialog.Builder(this)
            .setTitle(R.string.profile_new)
            .setView(box)
            .setPositiveButton(R.string.profile_save) { _, _ ->
                val profile = store.add(name.text.toString())
                pendingPhoto?.let { store.savePhoto(profile.id, it) }
                store.activeId = profile.id
                pendingPhoto = null
                previewView = null
                rebuildProfiles()
            }
            .setNegativeButton(R.string.profile_cancel) { _, _ ->
                pendingPhoto = null
                previewView = null
            }
            .show()
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PHOTO || resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val bmp = store.readSquare(uri) ?: return
        pendingPhoto = bmp
        previewView?.bitmap = bmp
    }

    // ------------------------------------------------------------------ indítás

    /** Egy koppintás: játék felvétel nélkül; két gyors koppintás: játék felvétellel. */
    private fun onHideoutTapped() {
        if (launching) return
        val now = System.nanoTime()
        val pending = singleTapStart
        if (pending != null && now - lastTapNanos <= DOUBLE_TAP_NANOS) {
            hideout.removeCallbacks(pending)
            singleTapStart = null
            startWithRecording()
        } else {
            lastTapNanos = now
            val r = Runnable {
                singleTapStart = null
                launch(record = false)
            }
            singleTapStart = r
            hideout.postDelayed(r, DOUBLE_TAP_NANOS / 1_000_000L)
        }
    }

    private fun startWithRecording() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAMERA)
            return
        }
        announceRecordingAndLaunch()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_CAMERA) return
        if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            announceRecordingAndLaunch()
        } else {
            hint.text = getString(R.string.rec_denied)
            hint.setTextColor(Ui.PRIMARY)
            launching = true
            hideout.postDelayed({ launch(record = false) }, 1600L)
        }
    }

    /** Visszajelzés a felvétel indulásáról (piros gyűrű, REC, felirat, rezgés), majd indul a játék. */
    private fun announceRecordingAndLaunch() {
        launching = true
        hideout.recording = true
        hint.text = getString(R.string.rec_starting)
        hint.setTextColor(RED)
        haptics.confirm()
        hideout.postDelayed({ launch(record = true) }, 900L)
    }

    private fun launch(record: Boolean) {
        launching = true
        startActivity(Intent(this, GameActivity::class.java).putExtra(GameActivity.EXTRA_RECORD, record))
    }

    private fun refresh() {
        select(speedButtons, settings.speed)
        select(modeButtons, settings.mode)
        select(styleButtons, settings.style)
        soundButton.text = getString(if (settings.sound) R.string.sound_on else R.string.sound_off)
    }

    private fun <T> select(buttons: Map<T, Button>, current: T) {
        for ((value, button) in buttons) {
            button.background = Ui.rounded(this, if (value == current) Ui.BUTTON_SELECTED else Ui.BUTTON)
            button.setTextColor(if (value == current) Ui.BG else Ui.TEXT)
        }
    }

    private companion object {
        const val REQ_CAMERA = 17
        const val REQ_PHOTO = 18
        const val DOUBLE_TAP_NANOS = 350_000_000L
        val RED: Int = android.graphics.Color.parseColor("#FF6A5F")
    }
}
