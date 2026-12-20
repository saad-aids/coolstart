package com.zerocrank.coldstart

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class Bi(val en: String, val hi: String) {
    fun get(hindi: Boolean) = if (hindi) hi else en
}

data class ScoreItem(val reason: String, val points: Int)

data class Telemetry(val voltage: Double, val coolantTemp: Int, val faultCodes: List<String>) {
    fun toJson(): JSONObject = JSONObject()
        .put("vehicleId", "demo-car-1")
        .put("voltage", voltage)
        .put("coolantTemp", coolantTemp)
        .put("faultCodes", JSONArray(faultCodes))
        .put("engineRunning", false)
}

data class Analysis(
    val score: Int,
    val level: String,
    val cause: String,
    val breakdown: List<ScoreItem>,
    val summary: Bi,
    val steps: List<Bi>,
    val source: String,
)

data class SosResult(
    val sosId: String,
    val mechanicMessage: String,
    val delayNote: String,
    val notified: Boolean,
    val source: String,
)

data class SosStatus(val confirmed: Boolean, val eta: String)

object Api {
    private val base = BuildConfig.API_BASE_URL.trimEnd('/')

    suspend fun analyze(t: Telemetry): Analysis {
        val j = call("POST", "/analyze", t.toJson())
        val items = j.optJSONArray("breakdown") ?: JSONArray()
        val steps = j.getJSONArray("steps")
        return Analysis(
            score = j.getInt("riskScore"),
            level = j.getString("riskLevel"),
            cause = j.getString("cause"),
            breakdown = (0 until items.length()).map {
                val o = items.getJSONObject(it)
                ScoreItem(o.optString("reason"), o.optInt("points"))
            },
            summary = bi(j.getJSONObject("summary")),
            steps = (0 until steps.length()).map { bi(steps.getJSONObject(it)) },
            source = j.getString("source"),
        )
    }

    suspend fun sos(t: Telemetry, lat: Double?, lon: Double?, emergencyEmail: String? = null): SosResult {
        val body = t.toJson().put("driverName", "Saad").put("vehicleName", "car")
        if (lat != null && lon != null) body.put("lat", lat).put("lon", lon)
        if (!emergencyEmail.isNullOrBlank()) body.put("emergencyEmail", emergencyEmail.trim())
        val j = call("POST", "/sos", body)
        return SosResult(
            sosId = j.getString("sosId"),
            mechanicMessage = j.getString("mechanicMessage"),
            delayNote = j.getString("delayNote"),
            notified = j.optBoolean("notified"),
            source = j.optString("source"),
        )
    }

    suspend fun status(sosId: String): SosStatus {
        val j = call("GET", "/sos/status?sosId=" + URLEncoder.encode(sosId, "UTF-8"), null)
        return SosStatus(j.optString("status") == "confirmed", j.optString("eta"))
    }

    private fun bi(o: JSONObject) = Bi(o.getString("en"), o.getString("hi"))

    private suspend fun call(method: String, path: String, body: JSONObject?): JSONObject =
        withContext(Dispatchers.IO) {
            check(base.startsWith("https://") && BuildConfig.API_KEY.isNotBlank()) {
                "Add coldstart.baseUrl and coldstart.apiKey to local.properties, then rebuild."
            }
            val c = URL(base + path).openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.connectTimeout = 8_000
                c.readTimeout = 30_000
                c.setRequestProperty("x-api-key", BuildConfig.API_KEY)
                if (body != null) {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    c.outputStream.use { it.write(body.toString().toByteArray()) }
                }
                val ok = c.responseCode in 200..299
                val stream = if (ok) c.inputStream else c.errorStream
                val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
                check(ok) { "Server error ${c.responseCode}: ${text.take(150)}" }
                JSONObject(text)
            } finally {
                c.disconnect()
            }
        }
}
