package app.olauncher.ui

import android.Manifest
import android.content.Intent
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.NumberPicker
import android.widget.TextView
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import app.olauncher.R
import app.olauncher.data.Extras
import app.olauncher.helper.NextEvent
import app.olauncher.helper.NowPlaying
import app.olauncher.helper.SettingsBackup
import app.olauncher.helper.showPopupMenu
import app.olauncher.helper.showToast

/**
 * The settings rows for the features this fork adds, built in code so the portrait and
 * landscape settings layouts share one definition. See [attach] for where each row goes.
 */
class PlusSettings(private val fragment: Fragment, private val onHomeChanged: () -> Unit) {

    private val ctx get() = fragment.requireContext()
    private val extras by lazy { Extras(ctx) }

    private val calendarPermission: ActivityResultLauncher<String> =
        fragment.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val pending = pendingPlace
            pendingPlace = null
            if (granted && pending != null) extras.setPlacement(pending.first, pending.second)
            if (!granted) ctx.showToast(R.string.calendar_permission_needed)
            changed()
        }
    private val notificationPermission: ActivityResultLauncher<String> =
        fragment.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (granted) enableLockVerse() else ctx.showToast(R.string.notification_permission_needed)
        }

    private fun enableLockVerse() {
        extras.verseOnLockScreen = true
        extras.verseNotifiedDay = app.olauncher.helper.Verses.dayKey()
        app.olauncher.helper.VerseNotification.show(ctx, app.olauncher.helper.Verses.ofDay())
        refresh()
    }

    private val backupFile = fragment.registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri ?: return@registerForActivityResult
        try {
            SettingsBackup.write(ctx, uri)
            ctx.showToast(R.string.backup_saved)
        } catch (e: Exception) {
            ctx.showToast(R.string.backup_failed)
        }
    }
    private val restoreFile = fragment.registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@registerForActivityResult
        try {
            SettingsBackup.read(ctx, uri)
            ctx.showToast(R.string.restore_done)
            fragment.requireActivity().recreate()
        } catch (e: Exception) {
            ctx.showToast(R.string.restore_failed)
        }
    }

    private var homeSlot: LinearLayout? = null
    private var widgetsCard: LinearLayout? = null
    private var lookSlot: LinearLayout? = null
    private var appsCard: LinearLayout? = null
    private var topSlot: LinearLayout? = null

    /**
     * Each option goes into the card it belongs to: home-screen lines into Home screen, font and
     * brightness into Appearance, backup beside Check for updates, and the app-list options into
     * their own "Apps and search" card ([appsSection], the empty card in the layout).
     */
    fun attach(homeCard: LinearLayout, appearanceCard: LinearLayout, appsSection: LinearLayout,
               topCard: LinearLayout, topAnchor: View) {
        homeSlot = slot().also { homeCard.addView(it) }
        // A card of its own for the widgets, right under Home screen, styled like the cards
        val scroll = homeCard.parent as android.view.ViewGroup
        widgetsCard = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = homeCard.background?.constantState?.newDrawable()?.mutate()
            setPadding(homeCard.paddingLeft, homeCard.paddingTop, homeCard.paddingRight, homeCard.paddingBottom)
            layoutParams = LinearLayout.LayoutParams(homeCard.layoutParams as android.view.ViewGroup.MarginLayoutParams)
        }.also { scroll.addView(it, scroll.indexOfChild(homeCard) + 1) }
        lookSlot = slot().also { appearanceCard.addView(it) }
        appsCard = appsSection
        topSlot = slot().also { topCard.addView(it, topCard.indexOfChild(topAnchor) + 1) }
        refresh()
    }

    private fun slot() = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    }

    /** Re-reads settings; call from onResume so returning from a system screen updates the rows. */
    fun refresh() {
        val home = homeSlot ?: return
        val look = lookSlot ?: return
        val apps = appsCard ?: return
        val widgets = widgetsCard ?: return
        val top = topSlot ?: return
        if (extras.showNowPlaying && !NowPlaying.hasAccess(ctx)) extras.showNowPlaying = false
        if (extras.showNextEvent && !NextEvent.hasPermission(ctx)) extras.showNextEvent = false
        listOf(home, look, apps, top, widgets).forEach { it.removeAllViews() }

        // Home screen card
        row(home, R.string.persian_date, persianText()) { v ->
            v.showPopupMenu(configure = { m ->
                m.add(0, 0, 0, R.string.off)
                m.add(0, 1, 1, R.string.persian_beside_fa)
                m.add(0, 2, 2, R.string.persian_beside_en)
                m.add(0, 3, 3, R.string.persian_only_fa)
                m.add(0, 4, 4, R.string.persian_only_en)
            }) {
                extras.persianDate = when (it.itemId) {
                    1, 2 -> Extras.PERSIAN_BESIDE
                    3, 4 -> Extras.PERSIAN_ONLY
                    else -> Extras.PERSIAN_OFF
                }
                extras.persianLatin = it.itemId == 2 || it.itemId == 4
                changed()
            }
        }
        // Widgets card
        buildWidgets(widgets)

        // Appearance card
        row(look, R.string.text_brightness, "${extras.textOpacity}%") { v ->
            v.showPopupMenu(configure = { m -> listOf(100, 80, 60, 40).forEachIndexed { i, p -> m.add(0, p, i, "$p%") } }) {
                extras.textOpacity = it.itemId; changed()
            }
        }
        row(look, R.string.wallpaper_dim, if (extras.wallpaperDim == 0) ctx.getString(R.string.off) else "${extras.wallpaperDim}%") { v ->
            v.showPopupMenu(configure = { m ->
                m.add(0, 0, 0, R.string.off)
                listOf(20, 35, 50).forEachIndexed { i, p -> m.add(0, p, i + 1, "$p%") }
            }) { extras.wallpaperDim = it.itemId; changed() }
        }
        row(look, R.string.font, fontText()) { v ->
            v.showPopupMenu(configure = { m ->
                m.add(0, Extras.FONT_DEFAULT, 0, R.string.font_default)
                m.add(0, Extras.FONT_SERIF, 1, R.string.font_serif)
                m.add(0, Extras.FONT_MONO, 2, R.string.font_mono)
            }) {
                if (extras.font != it.itemId) {
                    extras.font = it.itemId
                    fragment.requireActivity().recreate()
                }
            }
        }

        // Apps and search card
        header(apps, R.string.section_apps)
        row(apps, R.string.auto_open_single, onOff(extras.autoOpenSingle)) {
            extras.autoOpenSingle = !extras.autoOpenSingle; changed()
        }
        row(apps, R.string.rank_by_usage, onOff(extras.sortByUsage)) {
            extras.sortByUsage = !extras.sortByUsage; changed()
        }
        row(apps, R.string.mindful_pause, ctx.getString(R.string.mindful_value, extras.mindfulApps.size, extras.mindfulSeconds)) { v ->
            v.showPopupMenu(configure = { m -> listOf(3, 5, 10, 15, 30).forEachIndexed { i, s -> m.add(0, s, i, ctx.getString(R.string.seconds_n, s)) } }) {
                extras.mindfulSeconds = it.itemId; changed()
            }
        }
        hint(apps, R.string.mindful_hint)
        row(apps, R.string.focus_mode, focusText()) { v ->
            v.showPopupMenu(configure = { m ->
                m.add(0, 0, 0, R.string.off)
                m.add(0, 1, 1, R.string.focus_set_hours)
            }) { if (it.itemId == 0) { extras.focusEnabled = false; changed() } else askFocusHours() }
        }
        hint(apps, R.string.focus_hint)
        hint(apps, R.string.groups_hint)

        // Top card, beside Check for updates: plain actions in its own style
        action(top, R.string.backup_settings) { backupFile.launch("settings.json") }
        action(top, R.string.restore_settings) { restoreFile.launch(arrayOf("application/json", "text/plain", "*/*")) }
    }

    private fun placeText(place: Int) = ctx.getString(
        when (place) {
            Extras.TOP -> R.string.place_top
            Extras.BOTTOM -> R.string.place_bottom
            else -> R.string.off
        }
    )

    private fun widgetTitle(id: String) = when (id) {
        Extras.W_EVENT -> R.string.next_event
        Extras.W_MUSIC -> R.string.now_playing
        Extras.W_VERSE -> R.string.daily_verse
        Extras.W_NOTE -> R.string.note
        Extras.W_PROGRESS -> R.string.day_progress
        Extras.W_NOWRUZ -> R.string.nowruz_countdown
        else -> R.string.groups_on_home
    }

    /** Turning a widget on may need a permission first; the placement is saved once granted. */
    private var pendingPlace: Pair<String, Int>? = null

    private fun place(id: String, place: Int) {
        if (place != Extras.OFF) {
            if (id == Extras.W_EVENT && !NextEvent.hasPermission(ctx)) {
                pendingPlace = id to place
                calendarPermission.launch(Manifest.permission.READ_CALENDAR)
                return
            }
            if (id == Extras.W_MUSIC && !NowPlaying.hasAccess(ctx)) {
                ctx.showToast(R.string.now_playing_access)
                NowPlaying.setListenerEnabled(ctx, true)
                extras.setPlacement(id, place)
                fragment.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                return
            }
        }
        extras.setPlacement(id, place)
        if (id == Extras.W_MUSIC) NowPlaying.setListenerEnabled(ctx, place != Extras.OFF)
        changed()
    }

    private fun buildWidgets(card: LinearLayout) {
        header(card, R.string.widgets)
        val order = extras.widgetOrder
        order.forEachIndexed { index, id ->
            row(card, widgetTitle(id), placeText(extras.placement(id))) { v ->
                v.showPopupMenu(configure = { m ->
                    m.add(0, Extras.TOP, 0, R.string.place_top)
                    m.add(0, Extras.BOTTOM, 1, R.string.place_bottom)
                    m.add(0, Extras.OFF, 2, R.string.off)
                    if (index > 0) m.add(0, 100, 3, R.string.move_up)
                }) {
                    if (it.itemId == 100) { extras.moveWidgetUp(id); changed() } else place(id, it.itemId)
                }
            }
        }
        hint(card, R.string.widgets_hint)
        val fontNames = listOf(R.string.font_vazir, R.string.font_nastaliq, R.string.font_default)
        row(card, R.string.verse_font, ctx.getString(fontNames[extras.verseFont.coerceIn(0, 2)])) { v ->
            v.showPopupMenu(configure = { m -> fontNames.forEachIndexed { i, n -> m.add(0, i, i, n) } }) {
                extras.verseFont = it.itemId; changed()
            }
        }
        row(card, R.string.verse_lock_screen, onOff(extras.verseOnLockScreen)) {
            if (extras.verseOnLockScreen) {
                extras.verseOnLockScreen = false
                app.olauncher.helper.VerseNotification.cancel(ctx)
                changed()
            } else if (app.olauncher.helper.VerseNotification.canPost(ctx)) {
                enableLockVerse()
            } else notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun action(parent: LinearLayout, title: Int, onClick: () -> Unit) {
        parent.addView(TextView(ctx, null, 0, R.style.TextSmall).apply {
            setText(title)
            setPadding(dp(8), dp(16), dp(8), dp(8))
            setOnClickListener { onClick() }
        })
    }

    private fun changed() {
        refresh()
        onHomeChanged()
    }

    private fun askFocusHours() {
        fun picker(value: Int) = NumberPicker(ctx).apply { minValue = 0; maxValue = 23; this.value = value; wrapSelectorWheel = true }
        val from = picker(extras.focusStart)
        val to = picker(extras.focusEnd)
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            addView(from)
            addView(TextView(ctx).apply { text = "  –  " })
            addView(to)
        }
        AlertDialog.Builder(ctx)
            .setTitle(R.string.focus_mode)
            .setView(box)
            .setPositiveButton(R.string.okay) { _, _ ->
                extras.focusStart = from.value
                extras.focusEnd = to.value
                extras.focusEnabled = true
                changed()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun onOff(on: Boolean) = ctx.getString(if (on) R.string.on else R.string.off)
    private fun persianText() = ctx.getString(
        when (extras.persianDate) {
            Extras.PERSIAN_BESIDE -> if (extras.persianLatin) R.string.persian_beside_en else R.string.persian_beside_fa
            Extras.PERSIAN_ONLY -> if (extras.persianLatin) R.string.persian_only_en else R.string.persian_only_fa
            else -> R.string.off
        }
    )
    private fun focusText() = if (!extras.focusEnabled) ctx.getString(R.string.off)
    else "%02d:00–%02d:00".format(extras.focusStart, extras.focusEnd)
    private fun fontText() = ctx.getString(
        when (extras.font) {
            Extras.FONT_SERIF -> R.string.font_serif
            Extras.FONT_MONO -> R.string.font_mono
            else -> R.string.font_default
        }
    )

    private fun dp(v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    private fun header(parent: LinearLayout, title: Int) {
        parent.addView(TextView(ctx, null, 0, R.style.TextLarge).apply {
            setText(title)
            setTextColor(primaryColor())
            setPadding(dp(8), dp(8), dp(8), dp(4))
        })
    }

    private fun hint(parent: LinearLayout, text: Int) {
        parent.addView(TextView(ctx, null, 0, R.style.TextSmall).apply {
            setText(text)
            textSize = 12f
            alpha = 0.6f
            setPadding(dp(8), 0, dp(8), dp(4))
        })
    }

    private fun row(parent: LinearLayout, title: Int, value: String, onClick: (View) -> Unit) {
        val frame = FrameLayout(ctx).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(12) }
        }
        val label = TextView(ctx, null, 0, R.style.TextSmall).apply {
            setText(title)
            setTextColor(primaryColor())
            setPadding(dp(8), dp(8), dp(88), dp(8))
        }
        val valueView = TextView(ctx, null, 0, R.style.TextSmallBold).apply {
            text = value
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        frame.addView(label, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        frame.addView(valueView, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.END or Gravity.BOTTOM).apply { marginEnd = dp(4) })
        val click = View.OnClickListener { onClick(valueView) }
        label.setOnClickListener(click)
        valueView.setOnClickListener(click)
        parent.addView(frame)
    }

    private fun primaryColor(): Int {
        val tv = android.util.TypedValue()
        ctx.theme.resolveAttribute(R.attr.primaryColor, tv, true)
        return tv.data
    }
}
