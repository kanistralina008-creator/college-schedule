package ru.mycollege.schedule

import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class ScheduleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        return try {
            val connection = (URL("https://www.kpias.ru/raspisanie/cg48.htm").openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) MyCollegeSchedule/1.0")
            }
            val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            connection.disconnect()

            val normalized = html
                .replace(Regex("(?is)<script.*?</script>"), "")
                .replace(Regex("(?is)<style.*?</style>"), "")
                .replace(Regex("(?is)<!--.*?-->"), "")
                .replace(Regex("<[^>]+>"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            val hash = MessageDigest.getInstance("SHA-256")
                .digest(normalized.toByteArray()).joinToString("") { "%02x".format(it) }

            val prefs = applicationContext.getSharedPreferences("schedule_cache", Context.MODE_PRIVATE)
            prefs.edit().putString("html", html).apply()
            val previous = prefs.getString("content_hash", null)
            prefs.edit().putString("content_hash", hash).apply()

            if (previous != null && previous != hash) {
                val notification = NotificationCompat.Builder(applicationContext, "schedule_changes")
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle("Расписание изменилось")
                    .setContentText("Проверь новое расписание своей группы.")
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build()
                applicationContext.getSystemService(NotificationManager::class.java)
                    .notify(101, notification)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }
}
