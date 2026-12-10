package ru.mycollege.schedule

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.Dialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val pageUrl = "https://www.kpias.ru/raspisanie/cg48.htm"
    private val executor = Executors.newSingleThreadExecutor()
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private lateinit var refresh: TextView
    private var days: List<DaySchedule> = emptyList()
    private var selectedDay = 0

    private val themeName: String get() = getSharedPreferences("ui_settings", MODE_PRIVATE).getString("theme", null)
        ?: if (getSharedPreferences("ui_settings", MODE_PRIVATE).getString("accent_theme", "violet") == "teal") "emerald" else "violet"
    private val isLight: Boolean get() = themeName == "light"
    private val bg: Int get() = when (themeName) {
        "light" -> Color.rgb(245, 247, 252)
        "ocean" -> Color.rgb(7, 18, 30)
        "emerald" -> Color.rgb(8, 22, 21)
        "sunset" -> Color.rgb(27, 15, 23)
        "midnight" -> Color.rgb(10, 13, 21)
        else -> Color.rgb(12, 11, 25)
    }
    private val surface: Int get() = when (themeName) {
        "light" -> Color.rgb(255, 255, 255)
        "ocean" -> Color.rgb(17, 34, 51)
        "emerald" -> Color.rgb(18, 39, 36)
        "sunset" -> Color.rgb(43, 27, 39)
        "midnight" -> Color.rgb(20, 25, 38)
        else -> Color.rgb(27, 23, 48)
    }
    private val surface2: Int get() = when (themeName) {
        "light" -> Color.rgb(232, 237, 247)
        "ocean" -> Color.rgb(25, 48, 69)
        "emerald" -> Color.rgb(25, 54, 48)
        "sunset" -> Color.rgb(59, 36, 49)
        "midnight" -> Color.rgb(27, 34, 51)
        else -> Color.rgb(39, 32, 68)
    }
    private val accent: Int get() = when (themeName) {
        "light" -> Color.rgb(76, 91, 220)
        "ocean" -> Color.rgb(45, 164, 220)
        "emerald" -> Color.rgb(38, 190, 150)
        "sunset" -> Color.rgb(255, 126, 111)
        "midnight" -> Color.rgb(112, 137, 255)
        else -> Color.rgb(151, 112, 255)
    }
    private val accent2: Int get() = when (themeName) {
        "light" -> Color.rgb(128, 112, 235)
        "ocean" -> Color.rgb(63, 117, 230)
        "emerald" -> Color.rgb(30, 133, 160)
        "sunset" -> Color.rgb(239, 91, 148)
        "midnight" -> Color.rgb(145, 105, 255)
        else -> Color.rgb(213, 101, 205)
    }
    private val muted: Int get() = if (isLight) Color.rgb(100, 111, 132) else Color.rgb(145, 155, 177)
    private val white: Int get() = if (isLight) Color.rgb(27, 34, 51) else Color.rgb(244, 246, 255)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        if (Build.VERSION.SDK_INT >= 26) window.decorView.systemUiVisibility = if (isLight) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
        if (Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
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
            setPadding(dp(20), dp(14), dp(20), dp(8))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(dp(20), dp(14) + systemBars.top, dp(20), dp(8) + systemBars.bottom)
            insets
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val mark = TextView(this).apply {
            text = "▦"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(intArrayOf(accent, accent2), dp(17).toFloat())
        }
        header.addView(mark, LinearLayout.LayoutParams(dp(48), dp(48)))
        val titleBlock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), 0, 0, 0)
        }
        titleBlock.addView(TextView(this).apply {
            text = "Моё расписание"
            textSize = 22f
            setTextColor(white)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
        })
        titleBlock.addView(TextView(this).apply {
            text = "КПиАС  •  группа 28"
            textSize = 13f
            setTextColor(muted)
            setPadding(0, dp(3), 0, 0)
        })
        header.addView(titleBlock, LinearLayout.LayoutParams(0, -2, 1f))
        val settingsButton = TextView(this).apply {
            text = "⚙"
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(white)
            background = rounded(intArrayOf(surface2, surface), dp(15).toFloat())
            setOnClickListener { showSettings() }
        }
        val settingsLp = LinearLayout.LayoutParams(dp(42), dp(46))
        settingsLp.marginEnd = dp(8)
        header.addView(settingsButton, settingsLp)
        refresh = TextView(this).apply {
            text = "↻"
            textSize = 25f
            gravity = Gravity.CENTER
            setTextColor(white)
            background = rounded(intArrayOf(surface2, surface), dp(15).toFloat())
            setOnClickListener { refreshSchedule() }
        }
        header.addView(refresh, LinearLayout.LayoutParams(dp(46), dp(46)))
        root.addView(header)

        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(14), dp(10))
            background = rounded(surface2, dp(14).toFloat())
        }
        statusRow.addView(TextView(this).apply {
            text = "●"
            textSize = 9f
            setTextColor(Color.rgb(85, 211, 157))
        })
        status = TextView(this).apply {
            text = "Подключаюсь к расписанию…"
            textSize = 12f
            setTextColor(muted)
            setPadding(dp(7), 0, 0, 0)
        }
        statusRow.addView(status)
        root.addView(statusRow)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, dp(24))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    private fun refreshSchedule() {
        status.text = "Обновляю расписание…"
        refresh.isEnabled = false
        executor.execute {
            try {
                val connection = (URL(pageUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                    setRequestProperty("User-Agent", "Mozilla/5.0 MyCollegeSchedule/2.1")
                    setRequestProperty("Accept-Charset", "utf-8, windows-1251;q=0.8")
                }
                val bytes = connection.inputStream.use { it.readBytes() }
                val declared = Regex("""(?i)charset\s*=\s*["']?([a-z0-9._-]+)""")
                    .find(connection.contentType.orEmpty())?.groupValues?.get(1)
                connection.disconnect()
                val charsetName = declared ?: "windows-1251"
                val html = try { String(bytes, Charset.forName(charsetName)) } catch (_: Exception) { String(bytes, Charsets.UTF_8) }
                val parsed = ScheduleParser.parse(html)
                if (parsed.isEmpty()) throw IllegalStateException("Не удалось распознать таблицу расписания")
                val json = ScheduleParser.toJson(parsed)
                getSharedPreferences("schedule_cache", MODE_PRIVATE).edit().putString("schedule_json", json).apply()
                runOnUiThread { updateScheduleWidget() }
                runOnUiThread {
                    days = parsed
                    selectedDay = selectedDay.coerceIn(0, (days.size - 1).coerceAtLeast(0))
                    status.text = "Расписание обновлено"
                    refresh.isEnabled = true
                    render()
                }
            } catch (e: Exception) {
                runOnUiThread {
                    status.text = if (days.isEmpty()) "Не удалось загрузить • проверь интернет" else "Офлайн-режим • показана сохранённая версия"
                    refresh.isEnabled = true
                }
            }
        }
    }

    private fun loadCache() {
        val json = getSharedPreferences("schedule_cache", MODE_PRIVATE).getString("schedule_json", null) ?: return
        try {
            days = ScheduleParser.fromJson(json)
            status.text = "Показана сохранённая версия"
            render()
            updateScheduleWidget()
        } catch (_: Exception) { }
    }

    private fun render() {
        content.removeAllViews()
        if (days.isEmpty()) {
            content.addView(TextView(this).apply {
                text = "Пока нет занятий для отображения. Нажми обновить."
                textSize = 15f
                setTextColor(muted)
                setPadding(dp(4), dp(30), dp(4), dp(20))
            })
            return
        }
        val dayScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            clipToPadding = false
        }
        val dayRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(3), 0, dp(4))
        }
        days.forEachIndexed { index, day ->
            val selected = index == selectedDay
            val chip = TextView(this).apply {
                text = day.title
                textSize = 13f
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) Color.WHITE else muted)
                background = rounded(if (selected) intArrayOf(accent, accent2) else intArrayOf(surface2, surface), dp(14).toFloat())
                gravity = Gravity.CENTER
                setPadding(dp(18), dp(12), dp(18), dp(12))
                elevation = if (selected) dp(3).toFloat() else 0f
                setOnClickListener { selectedDay = index; render() }
            }
            val lp = LinearLayout.LayoutParams(-2, -2)
            lp.marginEnd = dp(9)
            dayRow.addView(chip, lp)
        }
        dayScroll.addView(dayRow)
        content.addView(dayScroll)

        val day = days[selectedDay]
        content.addView(TextView(this).apply {
            text = day.date.ifBlank { day.title }
            textSize = 21f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(white)
            setPadding(dp(2), dp(22), 0, dp(5))
        })
        val count = day.lessons.size
        content.addView(TextView(this).apply {
            text = if (count == 0) "Свободный день" else count.toString() + " " + lessonWord(count) + " сегодня"
            textSize = 12f
            setTextColor(muted)
            setPadding(dp(2), 0, 0, dp(15))
        })

        if (day.lessons.isEmpty()) {
            content.addView(TextView(this).apply {
                text = "На этот день занятий нет"
                textSize = 15f
                setTextColor(muted)
                gravity = Gravity.CENTER
                background = rounded(surface, dp(18).toFloat())
                setPadding(dp(20), dp(28), dp(20), dp(28))
            })
        }
        day.lessons.forEach { lesson ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = rounded(surface, dp(18).toFloat(), if (isLight) Color.rgb(222, 227, 239) else Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent)))
                elevation = dp(2).toFloat()
                val compact = getSharedPreferences("ui_settings", MODE_PRIVATE).getBoolean("compact_cards", false)
                setPadding(dp(15), if (compact) dp(10) else dp(16), dp(15), if (compact) dp(10) else dp(16))
            }
            val number = TextView(this).apply {
                text = lesson.number
                textSize = 20f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
                background = rounded(intArrayOf(accent, accent2), dp(13).toFloat())
            }
            card.addView(number, LinearLayout.LayoutParams(dp(43), dp(43)))
            val details = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(13), 0, 0, 0)
            }
            details.addView(TextView(this).apply {
                text = lesson.time.ifBlank { BellSchedule.time(lesson.number) ?: "ЗАНЯТИЕ " + lesson.number }
                textSize = 11f
                letterSpacing = .06f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(accent)
            })
            details.addView(TextView(this).apply {
                text = lesson.details
                textSize = 14f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(white)
                setPadding(0, dp(5), 0, 0)
                setLineSpacing(dp(3).toFloat(), 1f)
            })
            card.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            val lp = LinearLayout.LayoutParams(-1, -2)
            lp.bottomMargin = dp(11)
            content.addView(card, lp)
        }
    }

    private fun showSettings() {
        val prefs = getSharedPreferences("ui_settings", MODE_PRIVATE)
        val cache = getSharedPreferences("schedule_cache", MODE_PRIVATE)
        val dialog = Dialog(this)
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(18))
            background = rounded(surface, dp(26).toFloat(), if (isLight) Color.rgb(220, 226, 238) else Color.rgb(48, 55, 76))
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val headingText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        headingText.addView(TextView(this).apply {
            text = "Оформление"
            textSize = 23f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(white)
        })
        headingText.addView(TextView(this).apply {
            text = "Настрой приложение под себя"
            textSize = 12f
            setTextColor(muted)
            setPadding(0, dp(3), 0, 0)
        })
        heading.addView(headingText, LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(TextView(this).apply {
            text = "✕"; textSize = 18f; gravity = Gravity.CENTER; setTextColor(muted)
            setOnClickListener { dialog.dismiss() }
        }, LinearLayout.LayoutParams(dp(36), dp(36)))
        panel.addView(heading)
        panel.addView(settingSection("ЦВЕТОВАЯ ТЕМА"))

        val themeScroll = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; clipToPadding = false }
        val themeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val themes = listOf(
            Triple("violet", "Aurora", intArrayOf(Color.rgb(151,112,255), Color.rgb(213,101,205))),
            Triple("midnight", "Midnight", intArrayOf(Color.rgb(112,137,255), Color.rgb(145,105,255))),
            Triple("ocean", "Ocean", intArrayOf(Color.rgb(45,164,220), Color.rgb(63,117,230))),
            Triple("emerald", "Forest", intArrayOf(Color.rgb(38,190,150), Color.rgb(30,133,160))),
            Triple("sunset", "Sunset", intArrayOf(Color.rgb(255,126,111), Color.rgb(239,91,148))),
            Triple("light", "Light", intArrayOf(Color.rgb(128,112,235), Color.rgb(76,91,220)))
        )
        themes.forEach { (id, label, colors) ->
            val selected = themeName == id
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(9), dp(9), dp(9), dp(9))
                background = rounded(if (selected) surface2 else bg, dp(17).toFloat(), if (selected) accent else Color.TRANSPARENT)
                setOnClickListener {
                    prefs.edit().putString("theme", id).apply()
                    window.statusBarColor = bg
                    window.navigationBarColor = bg
                    if (Build.VERSION.SDK_INT >= 26) {
                        window.decorView.systemUiVisibility = if (id == "light") View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
                    }
                    render()
                    dialog.dismiss()
                }
            }
            tile.addView(View(this).apply { background = rounded(colors, dp(12).toFloat()) }, LinearLayout.LayoutParams(dp(54), dp(36)))
            tile.addView(TextView(this).apply {
                text = label + if (selected) " ✓" else ""
                textSize = 10f
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(white)
                gravity = Gravity.CENTER
                setPadding(0, dp(7), 0, 0)
            })
            val lp = LinearLayout.LayoutParams(-2, -2)
            lp.marginEnd = dp(8)
            themeRow.addView(tile, lp)
        }
        themeScroll.addView(themeRow)
        panel.addView(themeScroll)

        panel.addView(settingSection("УВЕДОМЛЕНИЯ"))
        val enabled = cache.getBoolean("reminders_enabled", true)
        val reminderRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(surface2, dp(16).toFloat())
            setOnClickListener {
                cache.edit().putBoolean("reminders_enabled", !cache.getBoolean("reminders_enabled", true)).apply()
                dialog.dismiss()
                showSettings()
            }
        }
        val reminderText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        reminderText.addView(TextView(this).apply { text = "Напоминать о парах"; textSize = 14f; typeface = Typeface.DEFAULT_BOLD; setTextColor(white) })
        reminderText.addView(TextView(this).apply { text = "Уведомление перед началом занятия"; textSize = 11f; setTextColor(muted); setPadding(0, dp(3), 0, 0) })
        reminderRow.addView(reminderText, LinearLayout.LayoutParams(0, -2, 1f))
        reminderRow.addView(TextView(this).apply {
            text = if (enabled) "ВКЛ" else "ВЫКЛ"
            textSize = 11f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(intArrayOf(if (enabled) accent else muted, if (enabled) accent2 else muted), dp(20).toFloat())
        }, LinearLayout.LayoutParams(dp(54), dp(32)))
        panel.addView(reminderRow)
        panel.addView(TextView(this).apply {
            text = "ЗА СКОЛЬКО МИНУТ"
            textSize = 10f; letterSpacing = .08f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(muted); setPadding(dp(3), dp(14), 0, dp(8))
        })
        val selectedLead = cache.getInt("reminder_minutes", 15)
        val leadRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(5, 10, 15, 30).forEach { mins ->
            val active = mins == selectedLead
            val pill = TextView(this).apply {
                text = "$mins мин"
                textSize = 12f
                gravity = Gravity.CENTER
                typeface = if (active) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (active) Color.WHITE else muted)
                background = rounded(if (active) intArrayOf(accent, accent2) else intArrayOf(surface2, surface2), dp(13).toFloat())
                setPadding(dp(10), dp(11), dp(10), dp(11))
                setOnClickListener {
                    cache.edit().putInt("reminder_minutes", mins).apply()
                    dialog.dismiss()
                    showSettings()
                }
            }
            val lp = LinearLayout.LayoutParams(0, dp(40), 1f)
            if (mins != 5) lp.marginStart = dp(6)
            leadRow.addView(pill, lp)
        }
        panel.addView(leadRow)

        panel.addView(settingSection("ВИД"))
        val compact = prefs.getBoolean("compact_cards", false)
        val compactRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(13), dp(12), dp(13), dp(12))
            background = rounded(surface2, dp(16).toFloat())
            setOnClickListener {
                prefs.edit().putBoolean("compact_cards", !prefs.getBoolean("compact_cards", false)).apply()
                dialog.dismiss()
                render()
                showSettings()
            }
        }
        compactRow.addView(TextView(this).apply {
            text = "Компактные карточки"
            textSize = 13f; setTextColor(white)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        compactRow.addView(TextView(this).apply {
            text = if (compact) "ВКЛ" else "ВЫКЛ"
            textSize = 11f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = rounded(intArrayOf(if (compact) accent else muted, if (compact) accent2 else muted), dp(20).toFloat())
        }, LinearLayout.LayoutParams(dp(54), dp(30)))
        panel.addView(compactRow)

        val scroll = ScrollView(this).apply { isFillViewport = false; addView(panel) }
        dialog.setContentView(scroll)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout((resources.displayMetrics.widthPixels - dp(28)), -2)
    }

    private fun settingSection(label: String): TextView = TextView(this).apply {
        text = label
        textSize = 10f
        letterSpacing = .12f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(accent)
        setPadding(dp(3), dp(20), 0, dp(10))
    }

    private fun updateScheduleWidget() {
        val manager = AppWidgetManager.getInstance(this)
        val ids = manager.getAppWidgetIds(ComponentName(this, ScheduleWidgetProvider::class.java))
        if (ids.isNotEmpty()) ScheduleWidgetProvider().onUpdate(this, manager, ids)
    }

    private fun lessonWord(n: Int): String = when {
        n % 10 == 1 && n % 100 != 11 -> "пара"
        n % 10 in 2..4 && n % 100 !in 12..14 -> "пары"
        else -> "пар"
    }

    private fun rounded(color: Int, radius: Float, stroke: Int? = null): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = radius
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun rounded(colors: IntArray, radius: Float): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply { cornerRadius = radius }

    private fun scheduleChecks() {
        val request = PeriodicWorkRequestBuilder<ScheduleWorker>(15, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("schedule-change-check", ExistingPeriodicWorkPolicy.KEEP, request)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel("schedule_changes", "Изменения расписания", NotificationManager.IMPORTANCE_DEFAULT))
            manager.createNotificationChannel(NotificationChannel("lesson_reminders", "Напоминания о парах", NotificationManager.IMPORTANCE_HIGH))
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
