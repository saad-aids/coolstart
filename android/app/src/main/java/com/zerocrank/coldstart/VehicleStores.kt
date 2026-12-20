package com.zerocrank.coldstart

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class ParkingSpot(
    val lat: Double,
    val lon: Double,
    val timestamp: String,
    val note: String = "",
    val accuracyMeters: Float = 0f,
)

object ParkingSpotStore {
    private const val PREFS_NAME = "coldstart_parking"
    private const val KEY_SPOT = "spot_json"

    fun load(context: Context): ParkingSpot? {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_SPOT, null) ?: return null
        return runCatching {
            val o = JSONObject(raw)
            ParkingSpot(
                lat = o.getDouble("lat"),
                lon = o.getDouble("lon"),
                timestamp = o.optString("timestamp"),
                note = o.optString("note"),
                accuracyMeters = o.optDouble("accuracyMeters", 0.0).toFloat(),
            )
        }.getOrNull()
    }

    fun save(context: Context, spot: ParkingSpot?) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (spot == null) {
            prefs.edit().remove(KEY_SPOT).apply()
            return
        }
        val json = JSONObject()
            .put("lat", spot.lat)
            .put("lon", spot.lon)
            .put("timestamp", spot.timestamp)
            .put("note", spot.note.trim())
            .put("accuracyMeters", spot.accuracyMeters.toDouble())
            .toString()
        prefs.edit().putString(KEY_SPOT, json).apply()
    }
}

data class ServiceReminder(
    val id: String,
    val name: String,
    val intervalDays: Int,
    val intervalKm: Int,
    val lastDate: String,
    val lastKm: Int,
    val currentKm: Int,
) {
    fun status(): String {
        val kmElapsed = (currentKm - lastKm).coerceAtLeast(0)
        val daysElapsed = runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val past = sdf.parse(lastDate) ?: return@runCatching 0L
            TimeUnit.MILLISECONDS.toDays((Date().time - past.time).coerceAtLeast(0L))
        }.getOrDefault(0L)

        return when {
            kmElapsed >= intervalKm || daysElapsed >= intervalDays -> "Overdue"
            kmElapsed >= (intervalKm * 0.85) || daysElapsed >= (intervalDays * 0.85) -> "Due Soon"
            else -> "OK"
        }
    }
}

object ServiceReminderStore {
    private const val PREFS_NAME = "coldstart_service_reminders"
    private const val KEY_LIST = "reminders_json"

    private fun defaults(): List<ServiceReminder> {
        val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
        return listOf(
            ServiceReminder("battery", "Battery Check", 180, 10000, today, 25000, 26500),
            ServiceReminder("oil", "Engine Oil", 365, 10000, today, 25000, 26500),
            ServiceReminder("coolant", "Coolant Flush", 730, 30000, today, 20000, 26500),
            ServiceReminder("brakes", "Brake Pads", 365, 20000, today, 22000, 26500),
        )
    }

    fun load(context: Context): List<ServiceReminder> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null)
        if (raw.isNullOrBlank()) {
            val d = defaults()
            save(context, d)
            return d
        }
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ServiceReminder(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    intervalDays = o.optInt("intervalDays", 365),
                    intervalKm = o.optInt("intervalKm", 10000),
                    lastDate = o.optString("lastDate"),
                    lastKm = o.optInt("lastKm"),
                    currentKm = o.optInt("currentKm"),
                )
            }
        }.getOrElse { defaults() }
    }

    fun save(context: Context, items: List<ServiceReminder>) {
        val arr = JSONArray()
        items.forEach { r ->
            arr.put(
                JSONObject()
                    .put("id", r.id)
                    .put("name", r.name)
                    .put("intervalDays", r.intervalDays)
                    .put("intervalKm", r.intervalKm)
                    .put("lastDate", r.lastDate)
                    .put("lastKm", r.lastKm)
                    .put("currentKm", r.currentKm),
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, arr.toString())
            .apply()
    }
}

data class MorningLogEntry(
    val timestamp: String,
    val voltage: Double,
    val coolantTemp: Int,
    val riskScore: Int,
    val faultCodes: String,
)

object MorningLogStore {
    private const val PREFS_NAME = "coldstart_morning_logs"
    private const val KEY_LOGS = "morning_logs_json"
    private const val MAX_ENTRIES = 50

    fun load(context: Context): List<MorningLogEntry> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LOGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                MorningLogEntry(
                    timestamp = o.getString("timestamp"),
                    voltage = o.getDouble("voltage"),
                    coolantTemp = o.getInt("coolantTemp"),
                    riskScore = o.getInt("riskScore"),
                    faultCodes = o.optString("faultCodes"),
                )
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, items: List<MorningLogEntry>) {
        val arr = JSONArray()
        items.take(MAX_ENTRIES).forEach { m ->
            arr.put(
                JSONObject()
                    .put("timestamp", m.timestamp)
                    .put("voltage", m.voltage)
                    .put("coolantTemp", m.coolantTemp)
                    .put("riskScore", m.riskScore)
                    .put("faultCodes", m.faultCodes),
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOGS, arr.toString())
            .apply()
    }
}
