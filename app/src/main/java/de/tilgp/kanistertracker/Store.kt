package de.tilgp.kanistertracker

import android.content.Context
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

data class Canister(val id: String, val fill: Fill, val label: String = "", val notified: LocalDate? = null)

/**
 * Everything lives in one prefs file: "c:<tag uid>" (JSON) per canister, "m:<fuel code>" (Int, shelf life in months),
 * days (reminder days before due, "30,7,0") and time (reminder time, "09:00").
 */
object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("data", Context.MODE_PRIVATE)

    fun all(c: Context) = prefs(c).all.keys.filter { it.startsWith("c:") }.mapNotNull { get(c, it.drop(2)) }
        .sortedBy { due(c, it.fill) }

    fun get(c: Context, id: String): Canister? = prefs(c).getString("c:$id", null)?.let { s ->
        val j = JSONObject(s)
        Canister(id, Fill.parse(j.getString("f")) ?: return null, j.optString("l"),
            j.optString("n").ifEmpty { null }?.let(LocalDate::parse))
    }

    fun save(c: Context, k: Canister) = prefs(c).edit().putString("c:${k.id}",
        JSONObject().put("f", k.fill.encode()).put("l", k.label).put("n", k.notified?.toString() ?: "").toString()).apply()

    /** Takes over what was read from or written to a tag. A changed fill starts its reminders over. */
    fun update(c: Context, id: String, fill: Fill, label: String? = null) {
        val old = get(c, id)
        save(c, Canister(id, fill, label ?: old?.label ?: "", old?.notified.takeIf { old?.fill == fill }))
    }

    fun delete(c: Context, id: String) = prefs(c).edit().remove("c:$id").apply()

    fun months(c: Context, f: Fuel) = prefs(c).getInt("m:${f.code}", 6)
    fun due(c: Context, f: Fill) = f.due(months(c, f.fuel))
    fun days(c: Context) = parseDays(prefs(c).getString("days", "30,7,0")!!)
    fun time(c: Context): LocalTime = LocalTime.parse(prefs(c).getString("time", "09:00"))

    fun saveSettings(c: Context, months: Map<Fuel, Int>, days: List<Int>, time: LocalTime) = prefs(c).edit().apply {
        months.forEach { (f, m) -> putInt("m:${f.code}", m) }
        putString("days", days.joinToString(","))
        putString("time", time.toString())
    }.apply()
}
