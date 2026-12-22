package hu.catplay

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/** Közös macskaavatár-elemek (kezdőképernyő, játékmenü, statisztika). */
object ProfileUi {

    /** Egy profil avatárja a neve alatt; [onClick] a kijelölés, [onLong] a hosszú nyomás (pl. törlés). */
    fun chip(
        ctx: Context,
        store: ProfileStore,
        profile: CatProfile,
        selected: Boolean,
        sizeDp: Float,
        onClick: () -> Unit,
        onLong: (() -> Unit)? = null,
    ): LinearLayout {
        val avatar = AvatarView(ctx).apply {
            bitmap = store.avatar(profile.id)
            label = profile.name
            paw = profile.isDefault
            selectedRing = selected
        }
        return wrap(ctx, avatar, profile.name, sizeDp, selected, onClick, onLong)
    }

    /** A "+" elem új profil létrehozásához. */
    fun addChip(ctx: Context, sizeDp: Float, onClick: () -> Unit): LinearLayout {
        val avatar = AvatarView(ctx).apply { plus = true }
        return wrap(ctx, avatar, "Új", sizeDp, false, onClick, null)
    }

    private fun wrap(
        ctx: Context,
        avatar: AvatarView,
        name: String,
        sizeDp: Float,
        selected: Boolean,
        onClick: () -> Unit,
        onLong: (() -> Unit)?,
    ): LinearLayout {
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(Ui.dp(ctx, 4f), Ui.dp(ctx, 2f), Ui.dp(ctx, 4f), Ui.dp(ctx, 2f))
            isClickable = true
            setOnClickListener { onClick() }
            if (onLong != null) {
                setOnLongClickListener {
                    onLong()
                    true
                }
            }
        }
        // Az avatár nem fogadja az érintést, hogy az egész elem kattintható legyen.
        avatar.isClickable = false
        box.addView(avatar, LinearLayout.LayoutParams(Ui.dp(ctx, sizeDp), Ui.dp(ctx, sizeDp)))
        val label = TextView(ctx).apply {
            text = name
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setTextColor(if (selected) Ui.BUTTON_SELECTED else Ui.TEXT_DIM)
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        box.addView(label, LinearLayout.LayoutParams(Ui.dp(ctx, sizeDp + 14f), ViewGroup.LayoutParams.WRAP_CONTENT))
        return box
    }

    /** Az elemek sorba rendezése egy vízszintes sorban. */
    fun row(ctx: Context): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    fun spacer(ctx: Context, widthDp: Float): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(Ui.dp(ctx, widthDp), 1)
    }
}
