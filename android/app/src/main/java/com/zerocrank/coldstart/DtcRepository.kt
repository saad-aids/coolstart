package com.zerocrank.coldstart

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class DtcEntry(
    val code: String,
    val titleEn: String,
    val titleHi: String,
    val severity: String,
    val actionEn: String,
    val actionHi: String,
    val isKnown: Boolean = true,
    val brand: String? = null,
) {
    fun title(hindi: Boolean): String = if (hindi) titleHi else titleEn
    fun action(hindi: Boolean): String = if (hindi) actionHi else actionEn
}

data class DtcCorrelation(
    val titleEn: String,
    val titleHi: String,
    val summaryEn: String,
    val summaryHi: String,
    val checkFirstCode: String,
)

object DtcRepository {
    val supportedBrands: List<String> = listOf(
        "Generic",
        "Maruti Suzuki",
        "Hyundai",
        "Tata",
        "Mahindra",
        "Honda",
        "Toyota",
        "VW/Skoda",
        "Ford",
        "BMW",
    )

    @Volatile
    private var cache: Map<String, DtcEntry>? = null

    @Volatile
    private var oemCache: Map<String, Map<String, DtcEntry>>? = null

    private fun parseEntry(o: JSONObject, brand: String? = null): DtcEntry {
        val code = o.getString("code").uppercase()
        return DtcEntry(
            code = code,
            titleEn = o.getString("title_en"),
            titleHi = o.getString("title_hi"),
            severity = o.optString("severity", "MEDIUM").uppercase(),
            actionEn = o.getString("action_en"),
            actionHi = o.getString("action_hi"),
            isKnown = true,
            brand = brand,
        )
    }

    private fun entries(context: Context): Map<String, DtcEntry> {
        cache?.let { return it }
        return synchronized(this) {
            cache?.let { return it }
            val loaded = runCatching {
                val json = context.applicationContext.assets
                    .open("dtc_codes.json")
                    .bufferedReader()
                    .use { it.readText() }
                val arr = JSONArray(json)
                buildMap(arr.length()) {
                    for (i in 0 until arr.length()) {
                        val e = parseEntry(arr.getJSONObject(i))
                        put(e.code, e)
                    }
                }
            }.getOrDefault(emptyMap())
            cache = loaded
            loaded
        }
    }

    private fun oemEntries(context: Context): Map<String, Map<String, DtcEntry>> {
        oemCache?.let { return it }
        return synchronized(this) {
            oemCache?.let { return it }
            val loaded = runCatching {
                val json = context.applicationContext.assets
                    .open("dtc_oem.json")
                    .bufferedReader()
                    .use { it.readText() }
                val root = JSONObject(json)
                buildMap<String, Map<String, DtcEntry>> {
                    val keys = root.keys()
                    while (keys.hasNext()) {
                        val brand = keys.next()
                        val arr = root.getJSONArray(brand)
                        put(
                            brand,
                            buildMap(arr.length()) {
                                for (i in 0 until arr.length()) {
                                    val e = parseEntry(arr.getJSONObject(i), brand)
                                    put(e.code, e)
                                }
                            },
                        )
                    }
                }
            }.getOrDefault(emptyMap())
            oemCache = loaded
            loaded
        }
    }

    fun lookup(context: Context, rawCode: String, brand: String = "Generic"): DtcEntry {
        val code = rawCode.trim().uppercase()
        if (brand != "Generic") {
            oemEntries(context)[brand]?.get(code)?.let { return it }
        }
        entries(context)[code]?.let { return it }

        val (sysEn, sysHi) = when (code.firstOrNull()) {
            'P' -> "Powertrain / Engine" to "पावरट्रेन / इंजन"
            'C' -> "Chassis / ABS" to "चेसिस / ABS"
            'B' -> "Body / Electrical" to "बॉडी / इलेक्ट्रिकल"
            'U' -> "Network / CAN Bus" to "नेटवर्क / CAN बस"
            else -> "OBD2 System" to "OBD2 सिस्टम"
        }

        val brandPrefix = if (brand != "Generic") "$brand " else ""
        return DtcEntry(
            code = code,
            titleEn = "$brandPrefix$sysEn fault ($code) — not in offline dictionary",
            titleHi = "$brandPrefix$sysHi त्रुटि ($code) — ऑफ़लाइन सूची में नहीं",
            severity = "MEDIUM",
            actionEn = "Querying AI Mechanic if online for tailored guidance, or get a workshop scan.",
            actionHi = "ऑनलाइन होने पर AI मैकेनिक से पूछ रहे हैं, या वर्कशॉप पर स्कैन कराएँ।",
            isKnown = false,
            brand = brand.takeIf { it != "Generic" },
        )
    }

    fun correlate(context: Context, rawCodes: Collection<String>, brand: String = "Generic"): DtcCorrelation? {
        val codes = rawCodes.map { it.trim().uppercase() }.filter { it.isNotBlank() }.distinct()
        if (codes.size < 2) return null

        val hasLowVolt = "P0562" in codes
        val commCode = codes.firstOrNull { it.startsWith("U0") || it.startsWith("U1") }
        if (hasLowVolt && commCode != null) {
            return DtcCorrelation(
                titleEn = "Combined Diagnosis · Check P0562 First",
                titleHi = "संयुक्त निदान · पहले P0562 जाँचें",
                summaryEn = "Low battery voltage (P0562) is likely causing CAN communication dropout ($commCode). Fix/charge the battery before replacing modules.",
                summaryHi = "कम बैटरी वोल्टेज (P0562) के कारण CAN नेटवर्क त्रुटि ($commCode) आ रही है। पहले बैटरी चार्ज या जाँच कराएँ।",
                checkFirstCode = "P0562",
            )
        }

        val misfire = codes.firstOrNull { it.startsWith("P030") }
        val fuelLean = codes.firstOrNull { it in setOf("P0171", "P0174", "P0087") }
        if (misfire != null && fuelLean != null) {
            return DtcCorrelation(
                titleEn = "Combined Diagnosis · Check $fuelLean First",
                titleHi = "संयुक्त निदान · पहले $fuelLean जाँचें",
                summaryEn = "Lean fuel mixture or low fuel pressure ($fuelLean) can trigger cylinder misfires ($misfire). Check fuel level, pump pressure, and air leaks first.",
                summaryHi = "कमज़ोर फ्यूल मिक्सचर या कम प्रेशर ($fuelLean) से मिसफायर ($misfire) हो सकता है। पहले ईंधन स्तर और एयर पाइप जाँचें।",
                checkFirstCode = fuelLean,
            )
        }

        val coolantSensor = codes.firstOrNull { it in setOf("P0115", "P0116", "P0117", "P0118") }
        val thermal = codes.firstOrNull { it in setOf("P0217", "P0125", "P0128") }
        if (coolantSensor != null && thermal != null) {
            val first = if ("P0217" in codes) "P0217" else coolantSensor
            return DtcCorrelation(
                titleEn = "Combined Diagnosis · Check $first First",
                titleHi = "संयुक्त निदान · पहले $first जाँचें",
                summaryEn = "Coolant sensor ($coolantSensor) and thermal condition ($thermal) are linked. Verify coolant level and sensor connector before driving.",
                summaryHi = "कूलेंट सेंसर ($coolantSensor) और तापमान कोड ($thermal) जुड़े हैं। चलाने से पहले कूलेंट स्तर और सेंसर प्लग जाँचें।",
                checkFirstCode = first,
            )
        }

        val o2 = codes.firstOrNull { it in setOf("P0130", "P0131", "P0133", "P0135") }
        val cat = codes.firstOrNull { it in setOf("P0420", "P0430") }
        if (o2 != null && cat != null) {
            return DtcCorrelation(
                titleEn = "Combined Diagnosis · Check $o2 First",
                titleHi = "संयुक्त निदान · पहले $o2 जाँचें",
                summaryEn = "A faulty upstream O2 sensor ($o2) often triggers catalyst efficiency warnings ($cat). Repair the O2 sensor first.",
                summaryHi = "खराब O2 सेंसर ($o2) के कारण कैटेलिटिक कन्वर्टर कोड ($cat) आ सकता है। पहले O2 सेंसर ठीक कराएँ।",
                checkFirstCode = o2,
            )
        }

        val rank = mapOf("HIGH" to 3, "MEDIUM" to 2, "LOW" to 1)
        val sorted = codes.map { lookup(context, it, brand) }
            .sortedByDescending { rank[it.severity] ?: 2 }
        val top = sorted.first()
        return DtcCorrelation(
            titleEn = "Combined Diagnosis · Check ${top.code} First",
            titleHi = "संयुक्त निदान · पहले ${top.code} जाँचें",
            summaryEn = "${codes.size} active codes detected (${codes.joinToString(", ")}). Start with highest-severity ${top.code}: ${top.titleEn}.",
            summaryHi = "${codes.size} सक्रिय कोड मिले (${codes.joinToString(", ")})। सबसे गंभीर ${top.code} से शुरू करें: ${top.titleHi}।",
            checkFirstCode = top.code,
        )
    }
}
