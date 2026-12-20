package com.zerocrank.coldstart

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ObdConnectionMode(val label: String) {
    AUTO_CLASSIC("Auto / BT Classic"),
    BLE("BLE"),
    WIFI("Wi-Fi"),
    SIMULATOR("Simulator"),
}

data class ChatMessage(
    val isUser: Boolean,
    val text: String,
    val timestamp: String,
)

class MainViewModel : ViewModel() {
    var voltage by mutableStateOf(11.3f)
        private set
    var temp by mutableStateOf(4f)
        private set
    var codes by mutableStateOf(setOf("P0562"))
        private set
    var hindi by mutableStateOf(false)
    var simulatedMode by mutableStateOf(true)
    var fuelEmptyMode by mutableStateOf(false)
    var tab by mutableStateOf(0)

    var emergencyContact by mutableStateOf(EmergencyContact())
        private set
    var lastLocation by mutableStateOf<Pair<Double, Double>?>(null)
        private set
    var garages by mutableStateOf(GarageRepository.puneGarages)
        private set
    var districtGarages by mutableStateOf<List<Garage>>(emptyList())
        private set
    val allAvailableGarages: List<Garage>
        get() = GarageRepository.mergeGarages(garages, districtGarages)
    var sosHistory by mutableStateOf<List<LocalSosEvent>>(emptyList())
        private set

    var adminUnlocked by mutableStateOf(false)
        private set
    var showAdminLogin by mutableStateOf(false)

    var obdStatus by mutableStateOf<String?>(null)
    var obdConnectedDevice by mutableStateOf<String?>(null)
        private set
    var adapterBadge by mutableStateOf("Simulator Mode")
        private set
    var vin by mutableStateOf<String?>(null)
        private set
    var clearDtcMessage by mutableStateOf<String?>(null)
    var showClearDtcDialog by mutableStateOf(false)
    var showObdPicker by mutableStateOf(false)
    var obdPairedDevices by mutableStateOf<List<BluetoothDevice>>(emptyList())
        private set
    var obdPickerIsBle by mutableStateOf(false)
        private set
    var connectionMode by mutableStateOf(ObdConnectionMode.SIMULATOR)
        private set
    var showWifiDialog by mutableStateOf(false)
    var wifiHost by mutableStateOf("192.168.0.10")
    var wifiPort by mutableStateOf("35000")
    var showImportReportDialog by mutableStateOf(false)

    var livePidValues by mutableStateOf<Map<String, Float?>>(emptyMap())
        private set
    var pidHistory by mutableStateOf<Map<String, List<Float>>>(emptyMap())
        private set
    var selectedBrand by mutableStateOf("Generic")
    var aiDtcExplanations by mutableStateOf<Map<String, Analysis>>(emptyMap())
        private set
    var aiDtcLoading by mutableStateOf(false)
        private set

    var parkingSpot by mutableStateOf<ParkingSpot?>(null)
        private set
    var serviceReminders by mutableStateOf<List<ServiceReminder>>(emptyList())
        private set
    var morningLogs by mutableStateOf<List<MorningLogEntry>>(emptyList())
        private set

    var chatMessages by mutableStateOf<List<ChatMessage>>(emptyList())
        private set
    var chatLoading by mutableStateOf(false)
        private set
    var chatSeverity by mutableStateOf("MEDIUM")
        private set
    var chatSnsStatus by mutableStateOf("Standby")
        private set
    var chatGarageStatus by mutableStateOf("Waiting")
        private set
    var chatLiveActive by mutableStateOf(false)
        private set
    var chatSnsSent by mutableStateOf(false)
        private set

    private var localStoresLoaded = false
    private var appContext: Context? = null
    private var obdJob: Job? = null
    private var obdTransport: ObdTransport? = null

    var analysis by mutableStateOf<Analysis?>(null)
        private set
    var sos by mutableStateOf<SosResult?>(null)
        private set
    var status by mutableStateOf<SosStatus?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var polling by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    private var pollJob: Job? = null

    fun ensureLocalStores(context: Context) {
        if (localStoresLoaded) return
        localStoresLoaded = true
        val app = context.applicationContext
        appContext = app
        emergencyContact = EmergencyContactStore(app).load()
        garages = GarageRepository.load(app)
        sosHistory = SosLogStore.load(app)
        parkingSpot = ParkingSpotStore.load(app)
        serviceReminders = ServiceReminderStore.load(app)
        morningLogs = MorningLogStore.load(app)
        viewModelScope.launch {
            districtGarages = GarageRepository.loadDistrictGarages(app)
        }
    }

    fun saveParkingSpot(context: Context, lat: Double, lon: Double, accuracyMeters: Float, note: String) {
        val ts = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date())
        val spot = ParkingSpot(lat, lon, ts, note.trim(), accuracyMeters)
        ParkingSpotStore.save(context, spot)
        parkingSpot = spot
    }

    fun clearParkingSpot(context: Context) {
        ParkingSpotStore.save(context, null)
        parkingSpot = null
    }

    fun updateServiceReminder(context: Context, id: String, lastDate: String, lastKm: Int, currentKm: Int) {
        val updated = serviceReminders.map {
            if (it.id == id) it.copy(lastDate = lastDate.trim(), lastKm = lastKm, currentKm = currentKm)
            else it.copy(currentKm = currentKm)
        }
        ServiceReminderStore.save(context, updated)
        serviceReminders = updated
    }

    fun saveEmergencyContact(context: Context, contact: EmergencyContact) {
        val clean = EmergencyContact(contact.name.trim(), contact.email.trim(), contact.phone.trim())
        EmergencyContactStore(context).save(clean)
        emergencyContact = clean
    }

    fun addGarage(context: Context, garage: Garage) {
        val updated = listOf(garage) + garages
        GarageRepository.save(context, updated)
        garages = updated
    }

    fun toggleGarageActive(context: Context, index: Int) {
        val updated = garages.mapIndexed { i, g -> if (i == index) g.copy(active = !g.active) else g }
        GarageRepository.save(context, updated)
        garages = updated
    }

    fun deleteGarage(context: Context, index: Int) {
        val updated = garages.filterIndexed { i, _ -> i != index }
        GarageRepository.save(context, updated)
        garages = updated
    }

    fun tryAdminLogin(pin: String): Boolean {
        val ok = pin.trim() == BuildConfig.ADMIN_PIN
        if (ok) {
            adminUnlocked = true
            showAdminLogin = false
            tab = 5
        }
        return ok
    }

    fun logoutAdmin() {
        adminUnlocked = false
        if (tab == 5) tab = 0
    }

    fun updateLocation(lat: Double?, lon: Double?) {
        if (lat != null && lon != null) lastLocation = lat to lon
    }

    fun setReadings(v: Float = voltage, t: Float = temp, c: Set<String> = codes) {
        voltage = v
        temp = t
        codes = c
        analysis = null // old result no longer matches the readings
    }

    fun switchToSimulator(reason: String? = null) {
        obdJob?.cancel()
        obdJob = null
        Obd2BluetoothClient.closeQuietly(obdTransport)
        obdTransport = null
        obdConnectedDevice = null
        adapterBadge = "Simulator Mode"
        vin = null
        showObdPicker = false
        showWifiDialog = false
        showClearDtcDialog = false
        connectionMode = ObdConnectionMode.SIMULATOR
        simulatedMode = true
        obdStatus = reason
    }

    @SuppressLint("MissingPermission")
    fun onSelectLiveObd2(context: Context) {
        val adapter = Obd2BluetoothClient.adapter(context)
        if (adapter == null || !adapter.isEnabled) {
            switchToSimulator("Bluetooth is off or unavailable — using Cold Simulator.")
            return
        }
        val allPaired = try {
            Obd2BluetoothClient.bondedDevices(context)
        } catch (_: SecurityException) {
            switchToSimulator("Bluetooth permission denied — using Cold Simulator.")
            return
        }
        if (allPaired.isEmpty()) {
            switchToSimulator("No paired Bluetooth adapters found — using Cold Simulator.")
            return
        }
        val matches = Obd2BluetoothClient.matchingAdapters(allPaired)
        if (matches.size == 1) {
            connectObdDevice(matches.first(), isBle = false, context = context)
        } else {
            obdPairedDevices = matches.ifEmpty { allPaired }
            obdPickerIsBle = false
            showObdPicker = true
            obdStatus = if (matches.isEmpty()) {
                "No OBD/ELM/V-LINK name matched — pick a paired device or use Cold Simulator."
            } else {
                "Multiple OBD2 adapters found — select one to connect."
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun onSelectBle(context: Context) {
        val adapter = Obd2BluetoothClient.adapter(context)
        if (adapter == null || !adapter.isEnabled) {
            switchToSimulator("Bluetooth is off or unavailable — using Cold Simulator.")
            return
        }
        connectionMode = ObdConnectionMode.BLE
        simulatedMode = false
        obdStatus = "Scanning for BLE OBD2 adapters..."
        obdJob?.cancel()
        obdJob = viewModelScope.launch {
            val found = try {
                Obd2BluetoothClient.scanBleAdapters(context)
            } catch (_: SecurityException) {
                switchToSimulator("Bluetooth scan permission denied — using Cold Simulator.")
                return@launch
            }
            when {
                found.isEmpty() -> switchToSimulator("No BLE OBD2 adapters found — using Cold Simulator.")
                found.size == 1 -> connectObdDevice(found.first(), isBle = true, context = context)
                else -> {
                    obdPairedDevices = found
                    obdPickerIsBle = true
                    showObdPicker = true
                    obdStatus = "Select a BLE OBD2 adapter."
                }
            }
        }
    }

    fun connectWifi(host: String, portText: String) {
        val cleanHost = host.trim()
        val port = portText.trim().toIntOrNull()
        if (cleanHost.isBlank() || port == null || port !in 1..65535) {
            obdStatus = "Invalid Wi-Fi IP or port."
            return
        }
        wifiHost = cleanHost
        wifiPort = port.toString()
        showWifiDialog = false
        connectionMode = ObdConnectionMode.WIFI
        connectTransport(WifiTcpTransport(cleanHost, port))
    }

    @SuppressLint("MissingPermission")
    fun connectObdDevice(device: BluetoothDevice, isBle: Boolean = obdPickerIsBle, context: Context? = appContext) {
        showObdPicker = false
        val transport = if (isBle && context != null) {
            connectionMode = ObdConnectionMode.BLE
            BleObdTransport(context, device)
        } else {
            connectionMode = ObdConnectionMode.AUTO_CLASSIC
            ClassicSppTransport(device)
        }
        connectTransport(transport)
    }

    private fun connectTransport(transport: ObdTransport) {
        obdJob?.cancel()
        Obd2BluetoothClient.closeQuietly(obdTransport)
        obdTransport = transport

        val label = transport.label
        simulatedMode = false
        obdConnectedDevice = null
        obdStatus = "Connecting to $label..."

        obdJob = viewModelScope.launch {
            try {
                val quality = Obd2BluetoothClient.initTransport(transport)
                obdConnectedDevice = label
                adapterBadge = quality
                obdStatus = "Connected to $label"
                vin = runCatching { Obd2BluetoothClient.readVin(transport) }.getOrNull()
                var cycle = 0
                while (isActive && !simulatedMode) {
                    val (v, t) = Obd2BluetoothClient.pollReadings(transport)
                    if (v != null) {
                        voltage = v.coerceIn(10f, 13.2f)
                        recordPidSample("0142", v)
                    }
                    if (t != null) {
                        temp = t.coerceIn(-10f, 120f)
                        recordPidSample("0105", t)
                    }
                    val dash = ObdPidRegistry.dashboardPids
                    val batch = listOf(dash[cycle % dash.size], dash[(cycle + 1) % dash.size])
                    for (pid in batch) {
                        val pv = Obd2BluetoothClient.pollPid(transport, pid)
                        recordPidSample(pid.pidHex, pv)
                    }
                    if (cycle % 4 == 0) {
                        val dtcs = Obd2BluetoothClient.pollDtcs(transport)
                        codes = dtcs.toSet()
                    }
                    cycle++
                    delay(1_500)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                switchToSimulator("OBD2 connection failed (${e.message ?: "dropped"}) — using Cold Simulator.")
            }
        }
    }

    fun clearFaultCodes() {
        val t = obdTransport
        if (simulatedMode || t == null) {
            clearDtcMessage = "Connect a live OBD2 adapter to clear ECU fault codes."
            showClearDtcDialog = false
            return
        }
        showClearDtcDialog = false
        viewModelScope.launch {
            val ok = runCatching { Obd2BluetoothClient.clearDtcs(t) }.getOrDefault(false)
            if (ok) {
                codes = emptySet()
                analysis = null
                clearDtcMessage = "Fault codes cleared (Mode 04)."
            } else {
                clearDtcMessage = "Could not clear fault codes — ECU did not confirm Mode 04."
            }
        }
    }

    fun importProReport(rawText: String, voltageOverride: Float?, tempOverride: Float?): Int {
        val extracted = Regex("""\b[PCBU][0-9A-Fa-f]{4}\b""")
            .findAll(rawText)
            .map { it.value.uppercase() }
            .distinct()
            .take(8)
            .toSet()
        codes = extracted
        if (voltageOverride != null) voltage = voltageOverride.coerceIn(10f, 13.2f)
        if (tempOverride != null) temp = tempOverride.coerceIn(-10f, 120f)
        analysis = null
        showImportReportDialog = false
        tab = 1
        return extracted.size
    }

    fun sendMechanicChat(
        context: Context,
        userMessage: String,
        triggerSos: Boolean = false,
        onOfflineError: (String) -> Unit = {},
        onReply: (String) -> Unit = {},
    ) {
        val clean = userMessage.trim()
        if (clean.isBlank() || chatLoading) return
        val now = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        chatMessages = chatMessages + ChatMessage(isUser = true, text = clean, timestamp = now)
        chatLoading = true

        val activeCode = codes.sorted().firstOrNull() ?: "NONE"
        val dtcMeaning = if (activeCode == "NONE") "No active fault code" else DtcRepository.lookup(context, activeCode, selectedBrand).title(hindi)
        val vehicleStatus = "Battery %.1fV, Coolant ${Math.round(temp)}C, Mode ${connectionMode.label}".format(voltage)
        val locStr = lastLocation?.let { "%.5f,%.5f".format(it.first, it.second) } ?: "Unavailable"

        viewModelScope.launch {
            try {
                val res = MechanicChatClient.send(
                    MechanicChatRequest(
                        userMessage = clean,
                        dtcCode = activeCode,
                        dtcMeaning = dtcMeaning,
                        vehicleStatus = vehicleStatus,
                        location = locStr,
                        triggerSos = triggerSos,
                    ),
                )
                val replyTs = res.timestamp.ifBlank { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date()) }
                chatMessages = chatMessages + ChatMessage(isUser = false, text = res.reply, timestamp = replyTs)
                chatSeverity = res.severity
                chatSnsStatus = res.snsStatus
                chatGarageStatus = res.garageStatus
                chatLiveActive = true
                if (triggerSos || "sent" in res.snsStatus.lowercase()) {
                    chatSnsSent = true
                }
                onReply(res.reply)
            } catch (e: Exception) {
                val fallbackMsg = if (hindi) {
                    "ऑफ़लाइन फ़ॉलबैक: /mechanic-chat अभी उपलब्ध नहीं है। ऊपर दिए गए ऑफ़लाइन कदम अपनाएँ या SOS भेजें।"
                } else {
                    "Offline fallback: /mechanic-chat unreachable (${e.message ?: "network error"}). Use the offline steps above or trigger SOS."
                }
                val errTs = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
                chatMessages = chatMessages + ChatMessage(isUser = false, text = fallbackMsg, timestamp = errTs)
                onOfflineError("Offline or /mechanic-chat unreachable")
            } finally {
                chatLoading = false
            }
        }
    }

    fun recordPidSample(pidHex: String, value: Float?) {
        livePidValues = livePidValues + (pidHex to value)
        if (value != null) {
            val prev = pidHistory[pidHex].orEmpty()
            pidHistory = pidHistory + (pidHex to (prev + value).takeLast(24))
        }
    }

    fun simulateTelemetryTick(tick: Int) {
        if (!simulatedMode) return
        val phase = tick * 0.45
        val rpm = (820f + 420f * kotlin.math.sin(phase).toFloat()).coerceIn(650f, 3500f)
        val speed = (0f + 28f * kotlin.math.abs(kotlin.math.sin(phase * 0.6)).toFloat())
        val load = (22f + 18f * kotlin.math.abs(kotlin.math.cos(phase)).toFloat())
        val throttle = (14f + 12f * kotlin.math.abs(kotlin.math.sin(phase)).toFloat())
        val maf = (3.2f + 4.5f * kotlin.math.abs(kotlin.math.sin(phase)).toFloat())
        val fuelPress = (310f + 25f * kotlin.math.sin(phase).toFloat())
        val iat = (temp + 3f + kotlin.math.sin(phase * 0.3).toFloat())
        val o2 = (0.45f + 0.35f * kotlin.math.sin(phase * 1.4).toFloat()).coerceIn(0.05f, 0.95f)

        recordPidSample("010C", rpm)
        recordPidSample("010D", speed)
        recordPidSample("0104", load)
        recordPidSample("0111", throttle)
        recordPidSample("0105", temp)
        recordPidSample("010F", iat)
        recordPidSample("0110", maf)
        recordPidSample("010A", fuelPress)
        recordPidSample("012F", 48f)
        recordPidSample("0142", voltage)
        recordPidSample("0133", 95f)
        recordPidSample("0114", o2)
    }

    fun lookupDtcWithAi(code: String) {
        val clean = code.trim().uppercase()
        if (!Regex("[PCBU][0-9A-F]{4}").matches(clean)) return
        if (clean in aiDtcExplanations || aiDtcLoading) return
        aiDtcLoading = true
        viewModelScope.launch {
            try {
                val res = Api.analyze(
                    Telemetry(
                        Math.round(voltage * 10) / 10.0,
                        Math.round(temp),
                        listOf(clean),
                    ),
                )
                aiDtcExplanations = aiDtcExplanations + (clean to res)
            } catch (_: Exception) {
                // Keep offline prefix fallback silently if offline/throttled
            } finally {
                aiDtcLoading = false
            }
        }
    }

    override fun onCleared() {
        obdJob?.cancel()
        Obd2BluetoothClient.closeQuietly(obdTransport)
        super.onCleared()
    }

    private fun telemetry() =
        Telemetry(Math.round(voltage * 10) / 10.0, Math.round(temp), codes.sorted())

    fun analyze() = run {
        val t = telemetry()
        val res = Api.analyze(t)
        analysis = res
        appContext?.let { ctx ->
            ColdStartSosWidget.saveLastRisk(ctx, res.score, res.level)
            val ts = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())
            val entry = MorningLogEntry(ts, t.voltage, t.coolantTemp, res.score, t.faultCodes.joinToString(";"))
            val updated = listOf(entry) + morningLogs
            morningLogs = updated
            MorningLogStore.save(ctx, updated)
        }
        tab = 1
    }

    fun sendSos(lat: Double?, lon: Double?) = run {
        updateLocation(lat, lon)
        pollJob?.cancel()
        status = null
        sos = null
        val res = Api.sos(telemetry(), lat, lon, emergencyContact.email.takeIf { it.isNotBlank() })
        sos = res
        recordSosEvent(res.sosId)
        startPolling()
    }

    private fun recordSosEvent(sosId: String) {
        val ts = SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date())
        val entry = LocalSosEvent(
            sosId = sosId,
            timestamp = ts,
            riskScore = analysis?.score ?: 78,
            status = "Waiting",
        )
        val updated = listOf(entry) + sosHistory
        sosHistory = updated
        appContext?.let { SosLogStore.save(it, updated) }
    }

    private fun markSosConfirmed(sosId: String, eta: String) {
        val updated = sosHistory.map {
            if (it.sosId == sosId) it.copy(status = "Confirmed", eta = eta) else it
        }
        sosHistory = updated
        appContext?.let { SosLogStore.save(it, updated) }
    }

    /** Checks every 5 seconds for 5 minutes, which stays inside the API quota. */
    fun startPolling() {
        val id = sos?.sosId ?: return
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            polling = true
            for (i in 1..60) {
                delay(5_000)
                try {
                    val st = Api.status(id)
                    status = st
                    error = null
                    if (st.confirmed) markSosConfirmed(id, st.eta)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    error = e.message
                }
                if (status?.confirmed == true) break
            }
            polling = false
        }
    }

    private fun run(block: suspend () -> Unit) {
        if (loading) return
        loading = true
        error = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                error = e.message ?: "Something went wrong"
            } finally {
                loading = false
            }
        }
    }
}
