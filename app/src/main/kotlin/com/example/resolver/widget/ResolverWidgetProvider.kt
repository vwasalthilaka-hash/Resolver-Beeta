package com.example.resolver.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.resolver.MainActivity
import com.example.resolver.R
import com.example.resolver.player.PlaybackService

class ResolverWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (appWidgetId in appWidgetIds) {
            updateWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_WIDGET_NEXT -> {
                PlaybackService.onNextRequested?.invoke()
                refreshAll(context)
            }
            ACTION_WIDGET_PLAY_PAUSE -> {
                val launchIntent = Intent(context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                context.startActivity(launchIntent)
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_NEXT = "com.example.resolver.widget.ACTION_NEXT"
        const val ACTION_WIDGET_PLAY_PAUSE = "com.example.resolver.widget.ACTION_PLAY_PAUSE"

        fun refreshAll(context: Context) {
            val mgr = AppWidgetManager.getInstance(context)
            val cn = ComponentName(context, ResolverWidgetProvider::class.java)
            val ids = mgr.getAppWidgetIds(cn)
            if (ids.isNotEmpty()) {
                val provider = ResolverWidgetProvider()
                ids.forEach { provider.updateWidget(context, mgr, it) }
            }
        }
    }

    private fun updateWidget(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
    ) {
        val views = RemoteViews(context.packageName, R.layout.widget_resolver_player)

        val openAppIntent = PendingIntent.getActivity(
            context,
            10,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_title, openAppIntent)
        views.setOnClickPendingIntent(R.id.widget_art, openAppIntent)

        val playIntent = Intent(context, ResolverWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_PLAY_PAUSE
        }
        val playPending = PendingIntent.getBroadcast(
            context,
            11,
            playIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_play_pause, playPending)

        val nextIntent = Intent(context, ResolverWidgetProvider::class.java).apply {
            action = ACTION_WIDGET_NEXT
        }
        val nextPending = PendingIntent.getBroadcast(
            context,
            12,
            nextIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        views.setOnClickPendingIntent(R.id.widget_next, nextPending)

        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}
