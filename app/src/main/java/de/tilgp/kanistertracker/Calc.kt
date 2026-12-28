package de.tilgp.kanistertracker

import java.time.LocalDate

/** [code] is what gets written to tags and prefs; never change existing ones. */
enum class Fuel(val code: String) {
    SUPER_PLUS("Super+"), SUPER("Super"), E10("E10"), MIX("1:50");

    companion object {
        fun of(code: String) = entries.first { it.code == code }
    }
}

/** What is stored on the tag. */
data class Fill(val date: LocalDate, val fuel: Fuel) {
    fun encode() = "1;$date;${fuel.code}"
    fun due(months: Int): LocalDate = date.plusMonths(months.toLong())

    companion object {
        /** Null for anything that is not a valid format 1 payload. */
        fun parse(s: String): Fill? = runCatching {
            val (v, date, fuel) = s.split(';')
            require(v == "1")
            Fill(LocalDate.parse(date), Fuel.of(fuel))
        }.getOrNull()
    }
}

/**
 * True if a reminder day (due minus one of [daysBefore]) has been reached that is newer than [notified].
 * Days missed while the phone was off are caught up, as one notification.
 */
fun reminderPending(due: LocalDate, daysBefore: List<Int>, notified: LocalDate?, today: LocalDate) =
    daysBefore.map { due.minusDays(it.toLong()) }.any { it <= today && (notified == null || it > notified) }

/** "30, 7, 0" -> [30, 7, 0]; empty = no reminders; throws on anything else. */
fun parseDays(s: String): List<Int> = s.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    .map { it.toInt().also { d -> require(d in 0..3650) } }.distinct().sortedDescending()
