package ru.mycollege.schedule

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScheduleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val connection = (URL("https://www.kpias.ru/raspisanie/cg48.htm").openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("User-Agent", "Mozilla/5.0 MyCollegeSchedule/2.2")
                setRequestProperty("Accept-Charset", "utf-8, windows-1251;q=0.8")
            }
            val bytes = connection.inputStream.use { it.readBytes() }
            val declared = Regex("""(?i)charset\s*=\s*["']?([a-z0-9._-]+)""").find(connection.contentType.orEmpty())?.groupValues?.get(1)
            connection.disconnect()
            val html = try { String(bytes, Charset.forName(declared ?: "windows-1251")) } catch (_: Exception) { String(bytes, Charsets.UTF_8) }
            val days = ScheduleParser.parse(html)
            if (days.isEmpty()) return Result.retry()
            val json = ScheduleParser.toJson(days)
            val hash = MessageDigest.getInstance("SHA-256").digest(json.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
            val prefs = applicationContext.getSharedPreferences("schedule_cache", Context.MODE_PRIVATE)
            val previous = prefs.getString("schedule_hash", null)
            prefs.edit().putString("schedule_json", json).putString("schedule_hash", hash).apply()
            if (previous != null && previous != hash) {
                val n = NotificationCompat.Builder(applicationContext, "schedule_changes")
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle("Расписание изменилось")
                    .setContentText("Загляни в приложение — расписание обновлено.")
                    .setAutoCancel(true).build()
                applicationContext.getSystemService(NotificationManager::class.java).notify(101, n)
            }
            sendUpcomingReminder(prefs, days)
            ScheduleWidgetProvider().onUpdate(applicationContext, AppWidgetManagerCompat.ids(applicationContext), AppWidgetManagerCompat.ids(applicationContext))
            Result.success()
        } catch (_: Exception) { Result.retry() }
    }

    private fun sendUpcomingReminder(prefs: android.content.SharedPreferences, days: List<DaySchedule>) {
        if (!prefs.getBoolean("reminders_enabled", true)) return
        val today = SimpleDateFormat("dd.MM.yyyy", Locale.getDefault()).format(Date())
        val day = days.firstOrNull { it.date == today } ?: return
        val lead = prefs.getInt("reminder_minutes", 15)
        val now = System.currentTimeMillis()
        val format = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        for (lesson in day.lessons) {
            val start = BellSchedule.start(lesson.number) ?: continue
            val startAt = format.parse("$today $start")?.time ?: continue
            val minutes = ((startAt - now) / 60000L).toInt()
            if (minutes in 0..(lead + 14)) {
                val key = "$today-${lesson.number}"
                if (prefs.getString("last_reminder", null) == key) return
                prefs.edit().putString("last_reminder", key).apply()
                val notification = NotificationCompat.Builder(applicationContext, "lesson_reminders")
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("Скоро начнётся пара")
                    .setContentText("Пара ${lesson.number} через $minutes мин. • ${lesson.details.take(70)}")
                    .setAutoCancel(true).setPriority(NotificationCompat.PRIORITY_HIGH).build()
                applicationContext.getSystemService(NotificationManager::class.java).notify(202, notification)
                return
            }
        }
    }
}

/** Small helper to refresh all currently placed widgets after a background sync. */
private object AppWidgetManagerCompat {
    fun ids(context: Context): IntArray {
        val manager = android.appwidget.AppWidgetManager.getInstance(context)
        return manager.getAppWidgetIds(android.content.ComponentName(context, ScheduleWidgetProvider::class.java))
    }
}
