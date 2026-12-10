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

class ScheduleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val connection = (URL("https://www.kpias.ru/raspisanie/cg48.htm").openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("User-Agent", "Mozilla/5.0 MyCollegeSchedule/2.1")
                setRequestProperty("Accept-Charset", "utf-8, windows-1251;q=0.8")
            }
            val bytes = connection.inputStream.use { it.readBytes() }
            val declared = Regex("""(?i)charset\s*=\s*["']?([a-z0-9._-]+)""")
                .find(connection.contentType.orEmpty())?.groupValues?.get(1)
            connection.disconnect()
            val html = try {
                String(bytes, Charset.forName(declared ?: "windows-1251"))
            } catch (_: Exception) {
                String(bytes, Charsets.UTF_8)
            }

            val days = ScheduleParser.parse(html)
            if (days.isEmpty()) return Result.retry()
            val json = ScheduleParser.toJson(days)
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(json.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }

            val prefs = applicationContext.getSharedPreferences("schedule_cache", Context.MODE_PRIVATE)
            val previous = prefs.getString("schedule_hash", null)
            prefs.edit().putString("schedule_json", json).putString("schedule_hash", hash).apply()

            if (previous != null && previous != hash) {
                val notification = NotificationCompat.Builder(applicationContext, "schedule_changes")
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle("Расписание изменилось")
                    .setContentText("Открой приложение — занятия уже обновлены.")
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
                applicationContext.getSystemService(NotificationManager::class.java).notify(101, notification)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
