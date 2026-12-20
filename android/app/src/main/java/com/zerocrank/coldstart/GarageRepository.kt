package com.zerocrank.coldstart

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*

data class Garage(
    val name: String,
    val area: String,
    val phone: String,
    val lat: Double,
    val lon: Double,
    val supportsJumpStart: Boolean,
    val supportsFuel: Boolean,
    val active: Boolean = true,
    val id: String = "",
)

data class NearbyGarage(
    val garage: Garage,
    val distanceKm: Double,
)

object GarageRepository {
    private const val EARTH_RADIUS_KM = 6371.0
    private const val PREFS_NAME = "coldstart_garages"
    private const val KEY_GARAGES = "garages_json"
    private const val ASSET_DISTRICT = "pune_district_garages.json"

    @Volatile
    private var districtCache: List<Garage>? = null

    val puneGarages: List<Garage> = listOf(
        Garage("JM Road QuickCrank", "Shivajinagar", "+919800011001", 18.5204, 73.8467, supportsJumpStart = true, supportsFuel = true),
        Garage("Deccan Auto Rescue", "Deccan Gymkhana", "+919800011002", 18.5158, 73.8415, supportsJumpStart = true, supportsFuel = false),
        Garage("Kothrud Battery & Assist", "Kothrud", "+919800011003", 18.5074, 73.8077, supportsJumpStart = true, supportsFuel = true),
        Garage("KP Roadside Garage", "Koregaon Park", "+919800011004", 18.5362, 73.8939, supportsJumpStart = true, supportsFuel = true),
        Garage("Baner Highway Pitstop", "Baner", "+919800011005", 18.5590, 73.7868, supportsJumpStart = true, supportsFuel = true),
        Garage("Viman Nagar Auto Care", "Viman Nagar", "+919800011006", 18.5679, 73.9143, supportsJumpStart = true, supportsFuel = false),
        Garage("Hinjewadi Phase 1 Rescue", "Hinjewadi", "+919800011007", 18.5913, 73.7389, supportsJumpStart = true, supportsFuel = true),
        Garage("Hadapsar Express Garage", "Hadapsar", "+919800011008", 18.5089, 73.9259, supportsJumpStart = true, supportsFuel = true),
    )

    fun load(context: Context): List<Garage> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_GARAGES, null)
        if (raw.isNullOrBlank()) {
            save(context, puneGarages)
            return puneGarages
        }
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Garage(
                    name = o.getString("name"),
                    area = o.optString("area"),
                    phone = o.optString("phone"),
                    lat = o.getDouble("lat"),
                    lon = o.getDouble("lon"),
                    supportsJumpStart = o.optBoolean("supportsJumpStart", true),
                    supportsFuel = o.optBoolean("supportsFuel", false),
                    active = o.optBoolean("active", true),
                    id = o.optString("id"),
                )
            }
        } catch (_: Exception) {
            puneGarages
        }
    }

    suspend fun loadDistrictGarages(context: Context): List<Garage> {
        districtCache?.let { return it }
        return withContext(Dispatchers.IO) {
            districtCache?.let { return@withContext it }
            val loaded = runCatching {
                val raw = context.applicationContext.assets
                    .open(ASSET_DISTRICT)
                    .bufferedReader()
                    .use { it.readText() }
                val arr = JSONArray(raw)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    Garage(
                        id = o.optString("id"),
                        name = o.getString("name"),
                        area = o.optString("area"),
                        phone = o.optString("phone"),
                        lat = o.getDouble("lat"),
                        lon = o.getDouble("lng"),
                        supportsJumpStart = true,
                        supportsFuel = o.optBoolean("supportsFuel", false),
                        active = o.optBoolean("isActive", true),
                    )
                }
            }.getOrDefault(emptyList())
            districtCache = loaded
            loaded
        }
    }

    fun mergeGarages(primary: List<Garage>, district: List<Garage>): List<Garage> {
        if (district.isEmpty()) return primary
        val seenIds = primary.mapNotNull { it.id.takeIf { id -> id.isNotBlank() } }.toMutableSet()
        val result = primary.toMutableList()
        for (d in district) {
            if (d.id.isNotBlank() && d.id in seenIds) continue
            val dup = result.any { existing ->
                existing.name.equals(d.name, ignoreCase = true) ||
                    haversineKm(existing.lat, existing.lon, d.lat, d.lon) < 0.03
            }
            if (!dup) {
                if (d.id.isNotBlank()) seenIds.add(d.id)
                result.add(d)
            }
        }
        return result
    }

    fun save(context: Context, garages: List<Garage>) {
        val arr = JSONArray()
        garages.forEach { g ->
            arr.put(
                JSONObject()
                    .put("id", g.id)
                    .put("name", g.name)
                    .put("area", g.area)
                    .put("phone", g.phone)
                    .put("lat", g.lat)
                    .put("lon", g.lon)
                    .put("supportsJumpStart", g.supportsJumpStart)
                    .put("supportsFuel", g.supportsFuel)
                    .put("active", g.active),
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GARAGES, arr.toString())
            .apply()
    }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun nearestGarages(
        lat: Double,
        lon: Double,
        garages: List<Garage> = puneGarages,
        maxDistanceKm: Double = 10.0,
        limit: Int = 3,
        requireFuel: Boolean = false,
    ): List<NearbyGarage> = garages
        .filter { it.active && (!requireFuel || it.supportsFuel) }
        .map { garage -> NearbyGarage(garage, haversineKm(lat, lon, garage.lat, garage.lon)) }
        .filter { it.distanceKm <= maxDistanceKm }
        .sortedWith(
            compareByDescending<NearbyGarage> { it.garage.phone.isNotBlank() }
                .thenBy { it.distanceKm },
        )
        .take(limit)
}
