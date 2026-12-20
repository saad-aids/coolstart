package com.zerocrank.coldstart

import android.annotation.SuppressLint
import android.bluetooth.*
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.os.Build
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.Closeable
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID

interface ObdTransport : Closeable {
    val label: String
    suspend fun connect()
    suspend fun sendCommand(cmd: String, timeoutMs: Long = 900L): String
}

class ClassicSppTransport(private val device: BluetoothDevice) : ObdTransport {
    private var socket: BluetoothSocket? = null

    @SuppressLint("MissingPermission")
    override val label: String = device.name?.takeIf { it.isNotBlank() } ?: device.address

    @SuppressLint("MissingPermission")
    override suspend fun connect() {
        withContext(Dispatchers.IO) {
            val s = device.createRfcommSocketToServiceRecord(Obd2BluetoothClient.SPP_UUID)
            try {
                s.connect()
                socket = s
            } catch (e: Exception) {
                runCatching { s.close() }
                throw e
            }
        }
    }

    override suspend fun sendCommand(cmd: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val s = socket ?: throw IOException("Classic SPP socket not connected")
        Obd2BluetoothClient.exchangeStream(s.outputStream, s.inputStream, cmd, timeoutMs)
    }

    override fun close() {
        runCatching { socket?.close() }
        socket = null
    }
}

class WifiTcpTransport(private val host: String, private val port: Int) : ObdTransport {
    private var socket: Socket? = null
    override val label: String = "Wi-Fi $host:$port"

    override suspend fun connect() {
        withContext(Dispatchers.IO) {
            val s = Socket()
            try {
                s.connect(InetSocketAddress(host, port), 3500)
                s.soTimeout = 1500
                socket = s
            } catch (e: Exception) {
                runCatching { s.close() }
                throw e
            }
        }
    }

    override suspend fun sendCommand(cmd: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val s = socket ?: throw IOException("Wi-Fi TCP socket not connected")
        Obd2BluetoothClient.exchangeStream(s.getOutputStream(), s.getInputStream(), cmd, timeoutMs)
    }

    override fun close() {
        runCatching { socket?.close() }
        socket = null
    }
}

class BleObdTransport(
    private val context: Context,
    private val device: BluetoothDevice,
) : ObdTransport {
    private var gatt: BluetoothGatt? = null
    private var writeChar: BluetoothGattCharacteristic? = null
    private var notifyChar: BluetoothGattCharacteristic? = null
    private val responseLock = Any()
    private val responseBuf = StringBuilder()
    @Volatile
    private var promptWaiter: CompletableDeferred<String>? = null

    @SuppressLint("MissingPermission")
    override val label: String = "${device.name?.takeIf { it.isNotBlank() } ?: device.address} (BLE)"

    @SuppressLint("MissingPermission")
    override suspend fun connect() {
        val ready = CompletableDeferred<Unit>()
        val cb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    ready.completeExceptionally(IOException("BLE GATT status $status"))
                    return
                }
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    g.discoverServices()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    ready.completeExceptionally(IOException("BLE disconnected"))
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) {
                    ready.completeExceptionally(IOException("BLE service discovery failed"))
                    return
                }
                val pair = findUartCharacteristics(g)
                if (pair == null) {
                    ready.completeExceptionally(IOException("No ELM327 BLE UART characteristic found"))
                    return
                }
                writeChar = pair.first
                notifyChar = pair.second
                g.setCharacteristicNotification(pair.second, true)
                val cccd = pair.second.getDescriptor(CCCD_UUID)
                if (cccd != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    } else {
                        @Suppress("DEPRECATION")
                        cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        @Suppress("DEPRECATION")
                        g.writeDescriptor(cccd)
                    }
                }
                ready.complete(Unit)
            }

            @Deprecated("Deprecated in Java")
            override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                @Suppress("DEPRECATION")
                handleIncoming(characteristic.value)
            }

            override fun onCharacteristicChanged(
                g: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
            ) {
                handleIncoming(value)
            }
        }

        gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            device.connectGatt(context.applicationContext, false, cb, BluetoothDevice.TRANSPORT_LE)
        } else {
            device.connectGatt(context.applicationContext, false, cb)
        }

        val ok = withTimeoutOrNull(6000L) { ready.await(); true }
        if (ok != true) {
            close()
            throw IOException("BLE connection timed out")
        }
        delay(250)
    }

    private fun handleIncoming(bytes: ByteArray?) {
        if (bytes == null || bytes.isEmpty()) return
        val chunk = String(bytes, Charsets.US_ASCII)
        synchronized(responseLock) {
            responseBuf.append(chunk)
            if ('>' in chunk) {
                promptWaiter?.complete(responseBuf.toString())
            }
        }
    }

    @SuppressLint("MissingPermission")
    override suspend fun sendCommand(cmd: String, timeoutMs: Long): String {
        val g = gatt ?: throw IOException("BLE GATT not connected")
        val wc = writeChar ?: throw IOException("BLE write characteristic missing")
        val waiter = CompletableDeferred<String>()
        synchronized(responseLock) {
            responseBuf.clear()
            promptWaiter = waiter
        }
        val payload = "$cmd\r".toByteArray(Charsets.US_ASCII)
        val ok = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            g.writeCharacteristic(wc, payload, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
        } else {
            @Suppress("DEPRECATION")
            wc.value = payload
            @Suppress("DEPRECATION")
            g.writeCharacteristic(wc)
        }
        if (!ok) throw IOException("BLE write failed for $cmd")

        return withTimeoutOrNull(timeoutMs) { waiter.await() }
            ?: synchronized(responseLock) { responseBuf.toString() }
    }

    @SuppressLint("MissingPermission")
    override fun close() {
        runCatching {
            gatt?.disconnect()
            gatt?.close()
        }
        gatt = null
    }

    private fun findUartCharacteristics(g: BluetoothGatt): Pair<BluetoothGattCharacteristic, BluetoothGattCharacteristic>? {
        for ((svcId, writeId, notifyId) in UART_PROFILES) {
            val svc = g.getService(svcId) ?: continue
            val w = svc.getCharacteristic(writeId)
            val n = svc.getCharacteristic(notifyId)
            if (w != null && n != null) return w to n
        }
        return null
    }

    companion object {
        private val CCCD_UUID = UUID.fromString("00002902-0000-1000-8000-00805F9B34FB")
        private val UART_PROFILES = listOf(
            Triple(
                UUID.fromString("0000FFF0-0000-1000-8000-00805F9B34FB"),
                UUID.fromString("0000FFF2-0000-1000-8000-00805F9B34FB"),
                UUID.fromString("0000FFF1-0000-1000-8000-00805F9B34FB"),
            ),
            Triple(
                UUID.fromString("0000FFE0-0000-1000-8000-00805F9B34FB"),
                UUID.fromString("0000FFE1-0000-1000-8000-00805F9B34FB"),
                UUID.fromString("0000FFE1-0000-1000-8000-00805F9B34FB"),
            ),
            Triple(
                UUID.fromString("6E400001-B5A3-F393-E0A9-E50E24DCCA9E"),
                UUID.fromString("6E400002-B5A3-F393-E0A9-E50E24DCCA9E"),
                UUID.fromString("6E400003-B5A3-F393-E0A9-E50E24DCCA9E"),
            ),
        )
    }
}

enum class PidCategory(val label: String) {
    ENGINE("Engine"),
    FUEL("Fuel"),
    TEMP("Temp"),
    ELECTRICAL("Electrical"),
}

data class ObdPid(
    val pidHex: String,
    val name: String,
    val unit: String,
    val category: PidCategory,
    val min: Float,
    val max: Float,
    val decode: (List<Int>) -> Float?,
)

object ObdPidRegistry {
    private fun b0(b: List<Int>, fn: (Int) -> Float): Float? = b.getOrNull(0)?.let(fn)
    private fun b16(b: List<Int>, fn: (Int, Int) -> Float): Float? =
        if (b.size >= 2) fn(b[0], b[1]) else null

    val all: List<ObdPid> = listOf(
        // ENGINE (15)
        ObdPid("0104", "Engine Load", "%", PidCategory.ENGINE, 0f, 100f) { b0(it) { a -> a * 100f / 255f } },
        ObdPid("010C", "Engine RPM", "rpm", PidCategory.ENGINE, 0f, 7000f) { b16(it) { a, b -> ((a * 256) + b) / 4f } },
        ObdPid("010D", "Vehicle Speed", "km/h", PidCategory.ENGINE, 0f, 220f) { b0(it) { a -> a.toFloat() } },
        ObdPid("010E", "Timing Advance", "°", PidCategory.ENGINE, -64f, 63.5f) { b0(it) { a -> (a / 2f) - 64f } },
        ObdPid("0111", "Throttle Position", "%", PidCategory.ENGINE, 0f, 100f) { b0(it) { a -> a * 100f / 255f } },
        ObdPid("011F", "Engine Run Time", "s", PidCategory.ENGINE, 0f, 3600f) { b16(it) { a, b -> (a * 256 + b).toFloat() } },
        ObdPid("0121", "Distance w/ MIL", "km", PidCategory.ENGINE, 0f, 65535f) { b16(it) { a, b -> (a * 256 + b).toFloat() } },
        ObdPid("012C", "Commanded EGR", "%", PidCategory.ENGINE, 0f, 100f) { b0(it) { a -> a * 100f / 255f } },
        ObdPid("012D", "EGR Error", "%", PidCategory.ENGINE, -100f, 99.2f) { b0(it) { a -> (a - 128) * 100f / 128f } },
        ObdPid("0131", "Dist Since Clear", "km", PidCategory.ENGINE, 0f, 65535f) { b16(it) { a, b -> (a * 256 + b).toFloat() } },
        ObdPid("0145", "Rel. Throttle Pos", "%", PidCategory.ENGINE, 0f, 100f) { b0(it) { a -> a * 100f / 255f } },
        ObdPid("0147", "Abs. Throttle B", "%", PidCategory.ENGINE, 0f, 100f) { b0(it) { a -> a * 100f / 255f } },
        ObdPid("0149", "Accel Pedal D", "%", PidCategory.ENGINE, 0f, 100f) { b0(it) { a -> a * 100f / 255f } },
        ObdPid("014A", "Accel Pedal E", "%", PidCategory.ENGINE, 0f, 100f) { b0(it) { a -> a * 100f / 255f } },
        ObdPid("014C", "Throttle Actuator", "%", PidCategory.ENGINE, 0f, 100f) { b0(it) { a -> a * 100f / 255f } },

        // FUEL (13)
        ObdPid("0106", "ST Fuel Trim B1", "%", PidCategory.FUEL, -100f, 99.2f) { b0(it) { a -> (a - 128) * 100f / 128f } },
        ObdPid("0107", "LT Fuel Trim B1", "%", PidCategory.FUEL, -100f, 99.2f) { b0(it) { a -> (a - 128) * 100f / 128f } },
        ObdPid("0108", "ST Fuel Trim B2", "%", PidCategory.FUEL, -100f, 99.2f) { b0(it) { a -> (a - 128) * 100f / 128f } },
        ObdPid("0109", "LT Fuel Trim B2", "%", PidCategory.FUEL, -100f, 99.2f) { b0(it) { a -> (a - 128) * 100f / 128f } },
        ObdPid("010A", "Fuel Pressure", "kPa", PidCategory.FUEL, 0f, 765f) { b0(it) { a -> a * 3f } },
        ObdPid("0110", "MAF Air Flow", "g/s", PidCategory.FUEL, 0f, 655.35f) { b16(it) { a, b -> (a * 256 + b) / 100f } },
        ObdPid("0122", "Fuel Rail Rel.", "kPa", PidCategory.FUEL, 0f, 5177f) { b16(it) { a, b -> (a * 256 + b) * 0.079f } },
        ObdPid("0123", "Fuel Rail Gauge", "kPa", PidCategory.FUEL, 0f, 655350f) { b16(it) { a, b -> (a * 256 + b) * 10f } },
        ObdPid("012E", "EVAP Purge", "%", PidCategory.FUEL, 0f, 100f) { b0(it) { a -> a * 100f / 255f } },
        ObdPid("012F", "Fuel Tank Level", "%", PidCategory.FUEL, 0f, 100f) { b0(it) { a -> a * 100f / 255f } },
        ObdPid("0144", "Air-Fuel Ratio", "λ", PidCategory.FUEL, 0f, 2f) { b16(it) { a, b -> (a * 256 + b) * 2f / 65536f } },
        ObdPid("0159", "Fuel Rail Abs.", "kPa", PidCategory.FUEL, 0f, 655350f) { b16(it) { a, b -> (a * 256 + b) * 10f } },
        ObdPid("015E", "Fuel Rate", "L/h", PidCategory.FUEL, 0f, 3212f) { b16(it) { a, b -> (a * 256 + b) / 20f } },

        // TEMP (7)
        ObdPid("0105", "Coolant Temp", "°C", PidCategory.TEMP, -40f, 150f) { b0(it) { a -> a - 40f } },
        ObdPid("010F", "Intake Air Temp", "°C", PidCategory.TEMP, -40f, 150f) { b0(it) { a -> a - 40f } },
        ObdPid("013C", "Catalyst B1S1", "°C", PidCategory.TEMP, -40f, 1000f) { b16(it) { a, b -> (a * 256 + b) / 10f - 40f } },
        ObdPid("013D", "Catalyst B2S1", "°C", PidCategory.TEMP, -40f, 1000f) { b16(it) { a, b -> (a * 256 + b) / 10f - 40f } },
        ObdPid("013E", "Catalyst B1S2", "°C", PidCategory.TEMP, -40f, 1000f) { b16(it) { a, b -> (a * 256 + b) / 10f - 40f } },
        ObdPid("0146", "Ambient Air Temp", "°C", PidCategory.TEMP, -40f, 80f) { b0(it) { a -> a - 40f } },
        ObdPid("015C", "Engine Oil Temp", "°C", PidCategory.TEMP, -40f, 160f) { b0(it) { a -> a - 40f } },

        // ELECTRICAL & PRESSURE (9)
        ObdPid("0142", "Control Module V", "V", PidCategory.ELECTRICAL, 0f, 18f) { b16(it) { a, b -> (a * 256 + b) / 1000f } },
        ObdPid("0114", "O2 Sensor B1S1", "V", PidCategory.ELECTRICAL, 0f, 1.28f) { b0(it) { a -> a / 200f } },
        ObdPid("0115", "O2 Sensor B1S2", "V", PidCategory.ELECTRICAL, 0f, 1.28f) { b0(it) { a -> a / 200f } },
        ObdPid("0118", "O2 Sensor B2S1", "V", PidCategory.ELECTRICAL, 0f, 1.28f) { b0(it) { a -> a / 200f } },
        ObdPid("0119", "O2 Sensor B2S2", "V", PidCategory.ELECTRICAL, 0f, 1.28f) { b0(it) { a -> a / 200f } },
        ObdPid("010B", "Intake MAP", "kPa", PidCategory.ELECTRICAL, 0f, 255f) { b0(it) { a -> a.toFloat() } },
        ObdPid("0133", "Barometric Press", "kPa", PidCategory.ELECTRICAL, 0f, 255f) { b0(it) { a -> a.toFloat() } },
        ObdPid("014D", "MIL Run Time", "min", PidCategory.ELECTRICAL, 0f, 65535f) { b16(it) { a, b -> (a * 256 + b).toFloat() } },
        ObdPid("014E", "Time Since Clear", "min", PidCategory.ELECTRICAL, 0f, 65535f) { b16(it) { a, b -> (a * 256 + b).toFloat() } },
    )

    val dashboardPids: List<ObdPid> = all.filter {
        it.pidHex in setOf("010C", "010D", "0104", "0111", "0105", "010F", "0110", "010A", "012F", "0142", "0133", "0114")
    }
}

object Obd2BluetoothClient {
    val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    private val ADAPTER_KEYWORDS = listOf("OBD", "ELM", "V-LINK", "VEEPEAK", "CARISTA")

    fun adapter(context: Context): BluetoothAdapter? =
        (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    @SuppressLint("MissingPermission")
    fun bondedDevices(context: Context): List<BluetoothDevice> =
        adapter(context)?.bondedDevices?.toList().orEmpty().sortedBy { it.name ?: it.address }

    @SuppressLint("MissingPermission")
    fun matchingAdapters(devices: List<BluetoothDevice>): List<BluetoothDevice> =
        devices.filter { d ->
            val name = d.name.orEmpty().uppercase()
            ADAPTER_KEYWORDS.any { kw -> kw in name }
        }

    @SuppressLint("MissingPermission")
    suspend fun scanBleAdapters(context: Context, durationMs: Long = 3500L): List<BluetoothDevice> {
        val scanner = adapter(context)?.bluetoothLeScanner ?: return emptyList()
        val found = LinkedHashMap<String, BluetoothDevice>()
        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val dev = result.device ?: return
                val name = dev.name.orEmpty().uppercase()
                val hasName = ADAPTER_KEYWORDS.any { it in name }
                val hasUuid = result.scanRecord?.serviceUuids?.any {
                    val u = it.uuid.toString().uppercase()
                    "FFF0" in u || "FFE0" in u || "6E400001" in u
                } == true
                if (hasName || hasUuid) {
                    found[dev.address] = dev
                }
            }
        }
        runCatching { scanner.startScan(cb) }
        delay(durationMs)
        runCatching { scanner.stopScan(cb) }
        return found.values.toList()
    }

    suspend fun initTransport(transport: ObdTransport): String {
        transport.connect()
        transport.sendCommand("ATZ", 1200)
        transport.sendCommand("ATE0", 600)
        transport.sendCommand("ATSP0", 800)
        val ati = transport.sendCommand("ATI", 700)
        return parseAdapterQuality(ati)
    }

    suspend fun clearDtcs(transport: ObdTransport): Boolean {
        val resp = transport.sendCommand("04", 1200).uppercase()
        return ("44" in resp || "OK" in resp) && "ERROR" !in resp && "?" !in resp
    }

    suspend fun readVin(transport: ObdTransport): String? =
        parseVin(transport.sendCommand("0902", 1600))

    suspend fun pollPid(transport: ObdTransport, pid: ObdPid): Float? =
        parsePidResponse(transport.sendCommand(pid.pidHex, 650), pid)

    suspend fun pollReadings(transport: ObdTransport): Pair<Float?, Float?> {
        val vResp = transport.sendCommand("ATRV", 900)
        val tResp = transport.sendCommand("0105", 900)
        return parseVoltage(vResp) to parseCoolantTemp(tResp)
    }

    suspend fun pollDtcs(transport: ObdTransport): List<String> =
        parseDtcs(transport.sendCommand("03", 1000))

    fun exchangeStream(out: OutputStream, input: InputStream, cmd: String, timeoutMs: Long): String {
        out.write("$cmd\r".toByteArray(Charsets.US_ASCII))
        out.flush()
        val sb = StringBuilder()
        val deadline = System.currentTimeMillis() + timeoutMs
        val buf = ByteArray(128)
        while (System.currentTimeMillis() < deadline) {
            if (input.available() > 0) {
                val n = input.read(buf)
                if (n < 0) throw IOException("OBD2 stream closed")
                val chunk = String(buf, 0, n, Charsets.US_ASCII)
                sb.append(chunk)
                if ('>' in chunk) break
            } else {
                Thread.sleep(40)
            }
        }
        return sb.toString()
    }

    fun parsePidResponse(raw: String, pid: ObdPid): Float? {
        val upper = raw.uppercase()
        if ("NO DATA" in upper || "ERROR" in upper || "?" in upper || upper.isBlank()) return null
        val clean = upper.replace(Regex("""[^0-9A-F]"""), "")
        val header = "41" + pid.pidHex.substring(2)
        val idx = clean.indexOf(header)
        if (idx < 0) return null
        val dataHex = clean.substring(idx + header.length)
        val bytes = dataHex.chunked(2).mapNotNull { if (it.length == 2) it.toIntOrNull(16) else null }
        if (bytes.isEmpty()) return null
        return pid.decode(bytes)
    }

    fun parseVoltage(raw: String): Float? {
        val match = Regex("""(\d{1,2}\.\d{1,2})\s*V?""", RegexOption.IGNORE_CASE).find(raw) ?: return null
        val v = match.groupValues[1].toFloatOrNull() ?: return null
        return if (v in 5f..18f) v else null
    }

    fun parseCoolantTemp(raw: String): Float? {
        val clean = raw.uppercase().replace(Regex("""[^0-9A-F]"""), "")
        val idx = clean.indexOf("4105")
        if (idx < 0 || idx + 6 > clean.length) return null
        val byteVal = clean.substring(idx + 4, idx + 6).toIntOrNull(16) ?: return null
        val tempC = (byteVal - 40).toFloat()
        return if (tempC in -40f..150f) tempC else null
    }

    fun parseDtcs(raw: String): List<String> {
        val upper = raw.uppercase()
        if ("NO DATA" in upper || upper.isBlank()) return emptyList()
        val clean = upper.replace(Regex("""[^0-9A-F]"""), "")
        val idx = clean.indexOf("43")
        if (idx < 0) return emptyList()
        val payload = clean.substring(idx + 2)
        val bytes = payload.chunked(2).mapNotNull { if (it.length == 2) it.toIntOrNull(16) else null }
        if (bytes.size < 2) return emptyList()

        val dtcBytes = if (bytes.size % 2 == 1 || (bytes[0] in 1..8 && bytes[0] * 2 == bytes.size - 1)) {
            bytes.drop(1)
        } else {
            bytes
        }

        val prefixes = charArrayOf('P', 'C', 'B', 'U')
        return dtcBytes.chunked(2).mapNotNull { pair ->
            if (pair.size < 2) return@mapNotNull null
            val b1 = pair[0]
            val b2 = pair[1]
            if (b1 == 0 && b2 == 0) return@mapNotNull null
            val prefix = prefixes[(b1 shr 6) and 0x03]
            val d1 = (b1 shr 4) and 0x03
            val d2 = b1 and 0x0F
            "%c%d%X%02X".format(prefix, d1, d2, b2)
        }.distinct().take(8)
    }

    fun parseAdapterQuality(atiResp: String): String {
        val u = atiResp.uppercase()
        return when {
            "V1.5" in u || "1.5" in u || "V1.4" in u || "V1.3" in u -> "Genuine V1.5 (Full Support)"
            else -> "V2.1 Clone (Limited PIDs)"
        }
    }

    fun parseVin(raw: String): String? {
        val upper = raw.uppercase()
        if ("NO DATA" in upper || "ERROR" in upper || upper.isBlank()) return null
        val clean = upper.replace(Regex("""[^0-9A-F]"""), "")
        val idx = clean.indexOf("4902")
        if (idx < 0) return null
        var payload = clean.substring(idx + 4)
        if (payload.startsWith("01") && payload.length >= 36) {
            payload = payload.substring(2)
        }
        val chars = payload.chunked(2).mapNotNull { hex ->
            if (hex.length != 2) return@mapNotNull null
            val code = hex.toIntOrNull(16) ?: return@mapNotNull null
            val ch = code.toChar()
            if (ch in 'A'..'Z' || ch in '0'..'9') ch else null
        }.joinToString("")
        return if (chars.length >= 17) chars.take(17) else null
    }

    fun closeQuietly(transport: Closeable?) {
        runCatching { transport?.close() }
    }
}
