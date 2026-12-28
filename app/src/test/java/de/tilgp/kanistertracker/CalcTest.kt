package de.tilgp.kanistertracker

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalcTest {
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun payloadRoundTrip() = Fuel.entries.forEach {
        val f = Fill(d("2026-12-28"), it)
        assertEquals(f, Fill.parse(f.encode()))
    }

    @Test fun invalidPayload() = listOf("", "hello", "2;2026-12-28;E10", "1;2026-13-01;E10", "1;2026-12-28;Diesel")
        .forEach { assertNull(it, Fill.parse(it)) }

    @Test fun dueClampsToMonthEnd() = assertEquals(d("2027-02-28"), Fill(d("2026-08-31"), Fuel.E10).due(6))

    @Test fun reminders() {
        val due = d("2027-06-30")
        val days = listOf(30, 7, 0)
        assertFalse(reminderPending(due, days, null, d("2027-05-30")))
        assertTrue(reminderPending(due, days, null, d("2027-05-31")))
        assertFalse(reminderPending(due, days, d("2027-05-31"), d("2027-06-01")))
        assertTrue(reminderPending(due, days, d("2027-05-31"), d("2027-06-25"))) // missed the 23rd
        assertTrue(reminderPending(due, days, d("2027-06-25"), d("2027-06-30")))
        assertFalse(reminderPending(due, days, d("2027-06-30"), d("2027-08-01")))
        assertFalse(reminderPending(due, emptyList(), null, d("2027-08-01")))
    }

    @Test fun days() {
        assertEquals(listOf(30, 7, 0), parseDays(" 0, 30,7, 7,"))
        assertEquals(emptyList<Int>(), parseDays(""))
        assertThrows(Exception::class.java) { parseDays("-1") }
        assertThrows(Exception::class.java) { parseDays("a") }
    }
}
