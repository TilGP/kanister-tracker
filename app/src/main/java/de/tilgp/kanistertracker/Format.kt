package de.tilgp.kanistertracker

import android.content.Context
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private val dateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")

fun LocalDate.de(): String = format(dateFmt)

/** "heute", "vor 3 Tagen", "in 1 Tag"; with [due] a past date reads as overdue. */
fun Context.relative(date: LocalDate, due: Boolean = false): String {
    val n = ChronoUnit.DAYS.between(LocalDate.now(), date).toInt()
    return when {
        n == 0 -> getString(R.string.today)
        n > 0 -> resources.getQuantityString(R.plurals.in_days, n, n)
        else -> resources.getQuantityString(if (due) R.plurals.overdue else R.plurals.ago, -n, -n)
    }
}
