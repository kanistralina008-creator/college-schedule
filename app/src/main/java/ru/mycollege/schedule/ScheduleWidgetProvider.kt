package ru.mycollege.schedule

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScheduleWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val prefs = context.getSharedPreferences("schedule_cache", Context.MODE_PRIVATE)
        val json = prefs.getString("schedule_json", null)
        val today = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date())
        val day = try {
            json?.let { ScheduleParser.fromJson(it).firstOrNull { d -> d.date == today } }
        } catch (_: Exception) { null }
        val next = day?.lessons?.firstOrNull()
        val views = RemoteViews(context.packageName, R.layout.widget_schedule)
        views.setTextViewText(R.id.widget_title, "МОЁ РАСПИСАНИЕ")
        views.setTextViewText(R.id.widget_subtitle, "КПиАС • группа 28")
        views.setTextViewText(R.id.widget_lesson, next?.let { "Пара ${it.number} • ${BellSchedule.time(it.number) ?: ""}" } ?: "Сегодня занятий нет")
        views.setTextViewText(R.id.widget_subject, next?.details ?: "Хорошего дня!")
        manager.updateAppWidget(ids, views)
    }
}
