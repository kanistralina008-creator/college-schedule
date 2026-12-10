package ru.mycollege.schedule

object BellSchedule {
    private val times = mapOf(
        0 to ("08:00" to "08:15"),
        1 to ("08:15" to "09:35"),
        2 to ("09:45" to "11:05"),
        3 to ("11:35" to "12:55"),
        4 to ("13:05" to "14:25"),
        5 to ("14:40" to "16:00"),
        6 to ("16:10" to "17:10"),
        7 to ("17:15" to "18:15")
    )
    fun time(number: String): String? {
        val n = number.trim().toIntOrNull() ?: return null
        val pair = times[n] ?: return null
        return "${pair.first} – ${pair.second}"
    }
    fun start(number: String): String? {
        val n = number.trim().toIntOrNull() ?: return null
        return times[n]?.first
    }
}
