package com.zerocrank.coldstart

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class LocalSosEvent(
    val sosId: String,
    val timestamp: String,
    val riskScore: Int,
    val status: String,
    val eta: String = "",
)

object SosLogStore {
    private const val PREFS_NAME = "coldstart_sos_logs"
    private const val KEY_LOGS = "sos_logs_json"
    private const val MAX_LOGS = 20

    fun load(context: Context): List<LocalSosEvent> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LOGS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                LocalSosEvent(
                    sosId = o.getString("sosId"),
                    timestamp = o.optString("timestamp"),
                    riskScore = o.optInt("riskScore"),
                    status = o.optString("status", "Waiting"),
                    eta = o.optString("eta", ""),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, items: List<LocalSosEvent>) {
        val arr = JSONArray()
        items.take(MAX_LOGS).forEach { e ->
            arr.put(
                JSONObject()
                    .put("sosId", e.sosId)
                    .put("timestamp", e.timestamp)
                    .put("riskScore", e.riskScore)
                    .put("status", e.status)
                    .put("eta", e.eta),
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOGS, arr.toString())
            .apply()
    }
}
