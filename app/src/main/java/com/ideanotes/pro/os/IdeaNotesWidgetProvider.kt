package com.ideanotes.pro.os

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.ideanotes.pro.MainActivity
import com.ideanotes.pro.R

data class WidgetNoteSnapshot(
    val noteId: Long,
    val title: String,
    val snippet: String,
    val updatedAt: Long
)

object WidgetNoteSnapshotStore {

    private const val PREFS_NAME = "ideanotes_widget_snapshot"
    private const val KEY_NOTE_ID = "note_id"
    private const val KEY_TITLE = "title"
    private const val KEY_SNIPPET = "snippet"
    private const val KEY_UPDATED_AT = "updated_at"
    private const val MAX_SNIPPET_LENGTH = 140

    private const val DEFAULT_TITLE = "IdeaNotes Pro"
    private const val DEFAULT_SNIPPET = "Tap + Quick Ink to start writing"

    fun saveLatestNote(context: Context, noteId: Long, title: String, snippet: String) {
        val cleanTitle = title.trim().ifEmpty { "Untitled Note" }
        val cleanSnippet = snippet.trim().take(MAX_SNIPPET_LENGTH)
        val now = System.currentTimeMillis()
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putLong(KEY_NOTE_ID, noteId)
            .putString(KEY_TITLE, cleanTitle)
            .putString(KEY_SNIPPET, cleanSnippet)
            .putLong(KEY_UPDATED_AT, now)
            .apply()
        requestWidgetRefresh(context)
    }

    fun loadSnapshot(context: Context): WidgetNoteSnapshot {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.contains(KEY_NOTE_ID) && !prefs.contains(KEY_TITLE)) {
            return WidgetNoteSnapshot(
                noteId = -1L,
                title = DEFAULT_TITLE,
                snippet = DEFAULT_SNIPPET,
                updatedAt = 0L
            )
        }
        val noteId = prefs.getLong(KEY_NOTE_ID, -1L)
        val title = prefs.getString(KEY_TITLE, null)?.trim().orEmpty().ifEmpty { DEFAULT_TITLE }
        val snippet = prefs.getString(KEY_SNIPPET, null)?.trim().orEmpty().ifEmpty { DEFAULT_SNIPPET }
        val updatedAt = prefs.getLong(KEY_UPDATED_AT, 0L)
        return WidgetNoteSnapshot(
            noteId = noteId,
            title = title,
            snippet = snippet,
            updatedAt = updatedAt
        )
    }

    fun requestWidgetRefresh(context: Context) {
        runCatching {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(
                ComponentName(appContext, IdeaNotesWidgetProvider::class.java)
            )
            if (ids.isNotEmpty()) {
                val updateIntent = Intent(appContext, IdeaNotesWidgetProvider::class.java).apply {
                    action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                }
                appContext.sendBroadcast(updateIntent)
            }
        }
    }
}

class IdeaNotesWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val snapshot = WidgetNoteSnapshotStore.loadSnapshot(context)

        val newInkIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_CREATE_NOTE
            putExtra("android.intent.extra.USE_STYLUS_MODE", true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val newInkPendingIntent = PendingIntent.getActivity(
            context,
            2001,
            newInkIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val openIntent = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            if (snapshot.noteId > 0L) {
                putExtra("com.ideanotes.pro.extra.OPEN_NOTE_ID", snapshot.noteId)
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openPendingIntent = PendingIntent.getActivity(
            context,
            2002,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        for (appWidgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_ideanotes_quick).apply {
                setTextViewText(R.id.widget_note_title, snapshot.title)
                setTextViewText(R.id.widget_note_snippet, snapshot.snippet)
                setOnClickPendingIntent(R.id.widget_btn_new_ink, newInkPendingIntent)
                setOnClickPendingIntent(R.id.widget_root, openPendingIntent)
            }
            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
