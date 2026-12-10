package ru.mycollege.schedule

import org.jsoup.Jsoup
import org.json.JSONArray
import org.json.JSONObject

data class Lesson(val number: String, val time: String, val details: String)
data class DaySchedule(val date: String, val title: String, val lessons: List<Lesson>)

object ScheduleParser {
    fun parse(html: String): List<DaySchedule> {
        val doc = Jsoup.parse(html)
        val days = mutableListOf<DaySchedule>()
        var currentDate = ""
        var currentTitle = ""
        var currentLessons = mutableListOf<Lesson>()
        val dateRx = Regex("""\b\d{2}\.\d{2}\.\d{4}\b""")
        val weekdayRx = Regex("""(?i)\b(пн|вт|ср|чт|пт|сб|вс)(?:[-–]\d)?\b""")

        fun finish() {
            if (currentDate.isNotBlank() || currentLessons.isNotEmpty()) {
                days.add(DaySchedule(currentDate, currentTitle.ifBlank { currentDate }, currentLessons.toList()))
            }
            currentLessons = mutableListOf()
        }

        for (row in doc.select("table tr")) {
            val cells = row.select("th, td")
            if (cells.isEmpty()) continue
            val texts = cells.map { cell ->
                cell.html().replace(Regex("""(?i)<br\s*/?>"""), "\n")
                    .let { Jsoup.parse(it).text().trim() }
            }
            val joined = texts.joinToString(" ").replace(Regex("""\s+"""), " ").trim()
            val date = dateRx.find(joined)?.value
            if (date != null) {
                if (currentDate.isNotBlank() || currentLessons.isNotEmpty()) finish()
                currentDate = date
                currentTitle = weekdayRx.find(joined)?.value?.uppercase() ?: date
                continue
            }

            val dayMatch = weekdayRx.find(joined)
            if (dayMatch != null && (cells.size <= 3 || texts.firstOrNull()?.matches(Regex("""(?i)\s*(пн|вт|ср|чт|пт|сб|вс).*""")) == true)) {
                currentTitle = dayMatch.value.uppercase()
            }

            val pairIndex = texts.indexOfFirst { it.trim().matches(Regex("""\d{1,2}""")) }
            if (pairIndex < 0) continue
            val pair = texts[pairIndex].trim()
            if ((pair.toIntOrNull() ?: 0) !in 1..12) continue
            val detailParts = texts.drop(pairIndex + 1).filter {
                it.isNotBlank() && !it.matches(Regex("""\d{1,2}"""))
            }
            val details = detailParts.joinToString("\n").trim()
            if (details.isBlank()) continue
            val time = Regex("""\b\d{1,2}[:.]\d{2}\s*[-–]\s*\d{1,2}[:.]\d{2}\b""").find(details)?.value ?: ""
            currentLessons.add(Lesson(pair, time, details))
        }
        finish()
        return days.filter { it.lessons.isNotEmpty() }
    }

    fun toJson(days: List<DaySchedule>): String {
        val array = JSONArray()
        days.forEach { day ->
            val d = JSONObject().put("date", day.date).put("title", day.title)
            val lessons = JSONArray()
            day.lessons.forEach {
                lessons.put(JSONObject().put("number", it.number).put("time", it.time).put("details", it.details))
            }
            d.put("lessons", lessons)
            array.put(d)
        }
        return array.toString()
    }

    fun fromJson(json: String): List<DaySchedule> {
        val array = JSONArray(json)
        return (0 until array.length()).map { i ->
            val d = array.getJSONObject(i)
            val a = d.getJSONArray("lessons")
            DaySchedule(d.optString("date"), d.optString("title"), (0 until a.length()).map { j ->
                val l = a.getJSONObject(j)
                Lesson(l.optString("number"), l.optString("time"), l.optString("details"))
            })
        }
    }
}
