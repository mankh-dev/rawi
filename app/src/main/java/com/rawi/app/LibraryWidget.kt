package com.rawi.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

/**
 * ويدجت المكتبة: بيوري اسم التطبيق وحالة المكتبة، وبيفتح التطبيق على المكتبة لما يتضغط.
 * مفيش أي بيانات تانية بتتحط على الشاشة الرئيسية — الحالة بتتقرا من Repo لو كان متحمّل.
 */
class LibraryWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_library)
            val count = Repo.books.value.size
            views.setTextViewText(
                R.id.widget_sub,
                if (count > 0) context.getString(R.string.widget_count, count.toString())
                else context.getString(R.string.widget_sub),
            )
            val open = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val pending = PendingIntent.getActivity(
                context, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, pending)
            manager.updateAppWidget(id, views)
        }
    }
}
