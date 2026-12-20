package com.zerocrank.coldstart

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class MechanicChatRequest(
    val userMessage: String,
    val dtcCode: String,
    val dtcMeaning: String,
    val vehicleStatus: String,
    val location: String,
    val triggerSos: Boolean,
)

data class MechanicChatResponse(
    val reply: String,
    val severity: String,
    val snsStatus: String,
    val garageStatus: String,
    val timestamp: String,
)

object MechanicChatClient {
    // Single easy-to-replace endpoint constant for AWS API Gateway (/mechanic-chat)
    const val MECHANIC_CHAT_URL = "https://u4yhmuoevg.execute-api.ap-south-1.amazonaws.com/prod/mechanic-chat"

    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    suspend fun send(req: MechanicChatRequest): MechanicChatResponse = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("userMessage", req.userMessage)
            .put("dtcCode", req.dtcCode)
            .put("dtcMeaning", req.dtcMeaning)
            .put("vehicleStatus", req.vehicleStatus)
            .put("location", req.location)
            .put("triggerSos", req.triggerSos)
            .toString()

        val builder = Request.Builder()
            .url(MECHANIC_CHAT_URL)
            .post(payload.toRequestBody(JSON_MEDIA))
        if (BuildConfig.API_KEY.isNotBlank()) {
            builder.addHeader("x-api-key", BuildConfig.API_KEY)
        }

        client.newCall(builder.build()).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}: ${raw.take(140)}")
            }
            val j = JSONObject(raw)
            MechanicChatResponse(
                reply = j.optString("reply").ifBlank { "Received response with empty reply." },
                severity = j.optString("severity", "MEDIUM").uppercase(),
                snsStatus = j.optString("snsStatus", "Standby"),
                garageStatus = j.optString("garageStatus", "Waiting"),
                timestamp = j.optString("timestamp"),
            )
        }
    }
}
