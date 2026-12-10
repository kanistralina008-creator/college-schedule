package ru.mycollege.schedule

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val pageUrl = "https://www.kpias.ru/raspisanie/cg48.htm"
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private var days: List<DaySchedule> = emptyList()
    private var selectedDay = 0

    private val bg = Color.rgb(15, 17, 22)
    private val panel = Color.rgb(25, 29, 37)
    private val accent = Color.rgb(112, 145, 255)
    private val muted = Color.rgb(155, 164, 180)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        createNotificationChannel()
        requestNotificationPermission()
        scheduleChecks()
        buildScreen()
        loadCache()
        refreshSchedule()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(18), dp(12), dp(18), dp(8))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val titleBlock = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titleBlock.addView(TextView(this).apply {
            text = "МОЁ РАСПИСАНИЕ"
            textSize = 21f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            letterSpacing = .04f
        })
        titleBlock.addView(TextView(this).apply {
            text = "КПиАС • группа 48 • актуальное расписание"
            textSize = 13f
            setTextColor(muted)
            setPadding(0, dp(3), 0, 0)
        })
        header.addView(titleBlock, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(TextView(this).apply {
            text = "↻"
            textSize = 28f
            setTextColor(accent)
            gravity = Gravity.CENTER
            setPadding(dp(12), 0, dp(4), 0)
            setOnClickListener { refreshSchedule() }
        })
        root.addView(header)
        status = TextView(this).apply {
            text = "Загружаю расписание…"
            textSize = 12f
            setTextColor(muted)
            setPadding(0, dp(12), 0, dp(10))
        }
        root.addView(status)
        val scroll = ScrollView(this)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun refreshSchedule() {
        status.text = "Обновляю расписание…"
        executor.execute {
            try {
                val connection = (URL(pageUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                    setRequestProperty("User-Agent", "Mozilla/5.0 MyCollegeSchedule/2.0")
                }
                val html = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                connection.disconnect()
                val parsed = ScheduleParser.parse(html)
                if (parsed.isEmpty()) throw IllegalStateException("Не удалось распознать таблицу расписания")
                val json = ScheduleParser.toJson(parsed)
                getSharedPreferences("schedule_cache", MODE_PRIVATE).edit()
                    .putString("schedule_json", json).putString("html", html).apply()
                runOnUiThread {
                    days = parsed
                    selectedDay = selectedDay.coerceIn(0, (days.size - 1).coerceAtLeast(0))
                    status.text = "Обновлено только что"
                    render()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = if (days.isEmpty()) "Не удалось загрузить. Проверь интернет и нажми ↻." else "Нет соединения • показываю сохранённое расписание"
                }
            }
        }
    }

    private fun loadCache() {
        val json = getSharedPreferences("schedule_cache", MODE_PRIVATE).getString("schedule_json", null) ?: return
        try {
            days = ScheduleParser.fromJson(json)
            status.text = "Сохранённое расписание"
            render()
        } catch (_: Exception) { }
    }

    private fun render() {
        content.removeAllViews()
        if (days.isEmpty()) {
            content.addView(TextView(this).apply {
                text = "Пока нет данных о занятиях. Нажми ↻, чтобы загрузить расписание."
                textSize = 16f
                setTextColor(Color.WHITE)
                setPadding(dp(4), dp(32), dp(4), dp(20))
            })
            return
        }
        val dayScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        val dayRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        days.forEachIndexed { index, day ->
            val selected = index == selectedDay
            val chip = TextView(this).apply {
                text = day.title
                textSize = 13f
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) Color.WHITE else muted)
                setBackgroundColor(if (selected) accent else panel)
                gravity = Gravity.CENTER
                setPadding(dp(15), dp(11), dp(15), dp(11))
                setOnClickListener { selectedDay = index; render() }
            }
            val lp = LinearLayout.LayoutParams(-2, -2)
            lp.marginEnd = dp(8)
            dayRow.addView(chip, lp)
        }
        dayScroll.addView(dayRow)
        content.addView(dayScroll)
        val day = days[selectedDay]
        content.addView(TextView(this).apply {
            text = day.date.ifBlank { day.title }
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            setPadding(dp(2), dp(22), 0, dp(12))
        })
        if (day.lessons.isEmpty()) {
            content.addView(TextView(this).apply { text = "Занятий нет"; setTextColor(muted); textSize = 15f })
        }
        day.lessons.forEach { lesson ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundColor(panel)
                setPadding(dp(14), dp(14), dp(14), dp(14))
                gravity = Gravity.CENTER_VERTICAL
            }
            val number = TextView(this).apply {
                text = lesson.number
                textSize = 22f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(accent)
                gravity = Gravity.CENTER
            }
            card.addView(number, LinearLayout.LayoutParams(dp(36), -2))
            val details = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(12), 0, 0, 0)
            }
            if (lesson.time.isNotBlank()) details.addView(TextView(this).apply {
                text = lesson.time
                textSize = 12f
                setTextColor(accent)
            })
            details.addView(TextView(this).apply {
                text = lesson.details
                textSize = 14f
                setTextColor(Color.WHITE)
                setLineSpacing(dp(3).toFloat(), 1f)
            })
            card.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.bottomMargin = dp(9)
            content.addView(card, lp)
        }
    }

    private fun scheduleChecks() {
        val request = PeriodicWorkRequestBuilder<ScheduleWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("schedule-change-check", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel("schedule_changes", "Изменения расписания", NotificationManager.IMPORTANCE_DEFAULT)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 100)
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        executor.shutdown()
        super.onDestroy()
    }
}
