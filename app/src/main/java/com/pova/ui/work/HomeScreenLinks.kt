package com.pova.ui.work

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Precision
import coil3.size.Scale
import com.pova.ui.AppLink
import com.pova.ui.MainActivity
import com.pova.ui.PovaApp
import com.pova.ui.R
import com.pova.ui.data.CatalogItem
import com.pova.ui.data.PinLock
import com.pova.ui.data.PovaStorage
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The home screen widget: the last title, and the two before it when there is room. */
class ContinueWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refresh(context)

    private fun refresh(context: Context) {
        val pending = goAsync()
        PovaApp.scope.launch {
            try {
                withTimeoutOrNull(9_000L) { updateWidgets(context.applicationContext, PovaApp.ready().storage) }
            } finally {
                pending.finish()
            }
        }
    }
}

/** What the widget and the shortcuts showed last. Null when a picture was missing: then it is tried again. */
@Volatile private var shownLast: String? = null
@Volatile private var pictureMissed = false

/** Brings the widget and the icon's shortcuts up to date with what was watched. Called whenever the app is left, so it does nothing when nothing changed. */
suspend fun refreshHomeScreenLinks(context: Context) {
    val storage = PovaApp.ready().storage
    val now = started(storage).take(3).joinToString("\n", com.pova.ui.data.Lang.current.name) {
        listOf(it.type, it.id, it.title, it.posterUrl, it.backgroundUrl, it.lastEpisodeLabel, it.positionMs, it.durationMs).joinToString("|")
    }
    if (now == shownLast) return
    pictureMissed = false
    updateWidgets(context, storage)
    runCatching { updateShortcuts(context, storage) }
        .onFailure { android.util.Log.w("HomeScreenLinks", "Shortcuts were not updated", it) }
    shownLast = now.takeIf { !pictureMissed }
}

internal fun started(storage: PovaStorage): List<CatalogItem> {
    // What somebody with a PIN watches is not for the home screen.
    if (PinLock(storage, storage.lastPerson).isSet) return emptyList()
    val enabled = storage.loadAddons().filter { it.enabled }.map { it.baseUrl }.toSet()
    return storage.libraryOf(storage.lastPerson).progress.filter { it.addonBaseUrl.isBlank() || it.addonBaseUrl in enabled }
}

private suspend fun updateWidgets(context: Context, storage: PovaStorage) {
    val manager = AppWidgetManager.getInstance(context) ?: return
    val ids = manager.getAppWidgetIds(ComponentName(context, ContinueWidget::class.java))
    if (ids.isEmpty()) return
    val items = started(storage).take(3)
    val art = items.map { artwork(context, it.backgroundUrl ?: it.posterUrl, 560, 315) }
    for (id in ids) {
        val tall = manager.getAppWidgetOptions(id).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT) >= 200
        manager.updateAppWidget(id, widgetViews(context, items, art, tall))
    }
}

internal fun widgetViews(context: Context, items: List<CatalogItem>, art: List<Bitmap?>, tall: Boolean): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_continue)
    val first = items.firstOrNull()
    views.setViewVisibility(R.id.widget_empty, if (first == null) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.widget_main, if (first == null) View.GONE else View.VISIBLE)
    views.setViewVisibility(R.id.widget_more, if (tall && items.size > 1) View.VISIBLE else View.GONE)
    views.setOnClickPendingIntent(R.id.widget_empty, open(context, 0, null))
    if (first == null) return views
    views.setTextViewText(R.id.widget_title, first.title)
    views.setTextViewText(R.id.widget_note, note(first))
    views.setProgressBar(R.id.widget_progress, 100, (first.progress * 100).toInt(), false)
    art.firstOrNull()?.let { views.setImageViewBitmap(R.id.widget_art, it) }
    views.setOnClickPendingIntent(R.id.widget_main, open(context, 1, first))
    val rows = listOf(
        listOf(R.id.widget_row_2, R.id.widget_art_2, R.id.widget_title_2, R.id.widget_note_2),
        listOf(R.id.widget_row_3, R.id.widget_art_3, R.id.widget_title_3, R.id.widget_note_3),
    )
    rows.forEachIndexed { index, (row, image, title, note) ->
        val item = items.getOrNull(index + 1)
        views.setViewVisibility(row, if (item == null) View.GONE else View.VISIBLE)
        if (item == null) return@forEachIndexed
        views.setTextViewText(title, item.title)
        views.setTextViewText(note, note(item))
        art.getOrNull(index + 1)?.let { views.setImageViewBitmap(image, Bitmap.createScaledBitmap(it, 224, 126, true)) }
        views.setOnClickPendingIntent(row, open(context, index + 2, item))
    }
    return views
}

private fun note(item: CatalogItem) =
    listOf(item.lastEpisodeLabel?.takeIf { it != item.title }.orEmpty(), item.timeLeftLabel).filter { it.isNotBlank() }.joinToString(" · ")

private fun open(context: Context, request: Int, item: CatalogItem?): PendingIntent {
    val intent = item?.let { AppLink.Resume(it.type, it.id).intent(context) }
        ?: android.content.Intent(context, MainActivity::class.java)
    return PendingIntent.getActivity(context, request, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

private suspend fun updateShortcuts(context: Context, storage: PovaStorage) {
    val last = started(storage).firstOrNull()
    val shortcuts = buildList {
        if (last != null) {
            val cover = artwork(context, last.posterUrl ?: last.backgroundUrl, 192, 192)
            add(
                shortcut(
                    context, "resume", last.title, AppLink.Resume(last.type, last.id),
                    cover?.let(IconCompat::createWithBitmap) ?: IconCompat.createWithResource(context, R.drawable.ic_shortcut_play),
                ),
            )
        }
        add(shortcut(context, "search", context.getString(R.string.shortcut_search), AppLink.Search, IconCompat.createWithResource(context, R.drawable.ic_shortcut_search)))
        add(shortcut(context, "downloads", context.getString(R.string.shortcut_downloads), AppLink.Downloads, IconCompat.createWithResource(context, R.drawable.ic_shortcut_download)))
    }
    ShortcutManagerCompat.setDynamicShortcuts(context, shortcuts)
}

private fun shortcut(context: Context, id: String, label: String, link: AppLink, icon: IconCompat) =
    ShortcutInfoCompat.Builder(context, id).setShortLabel(label.take(40)).setIcon(icon).setIntent(link.intent(context)).build()

/** A cropped copy of [url], small enough to hand to the launcher. */
private suspend fun artwork(context: Context, url: String?, width: Int, height: Int): Bitmap? {
    if (url.isNullOrBlank()) return null
    val request = ImageRequest.Builder(context).data(url).size(width, height)
        .scale(Scale.FILL).precision(Precision.EXACT).allowHardware(false).build()
    val result = withTimeoutOrNull(5_000L) { context.imageLoader.execute(request) } as? SuccessResult ?: run {
        pictureMissed = true
        return null
    }
    val source = (result.image.asDrawable(context.resources) as? BitmapDrawable)?.bitmap ?: return null
    val scale = maxOf(width / source.width.toFloat(), height / source.height.toFloat())
    val cropWidth = (width / scale).toInt().coerceIn(1, source.width)
    val cropHeight = (height / scale).toInt().coerceIn(1, source.height)
    val crop = Bitmap.createBitmap(source, (source.width - cropWidth) / 2, (source.height - cropHeight) / 2, cropWidth, cropHeight)
    return Bitmap.createScaledBitmap(crop, width, height, true)
}
